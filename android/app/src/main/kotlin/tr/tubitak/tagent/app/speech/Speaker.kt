package tr.tubitak.tagent.app.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Hangi sesle konuşulacağı (her cümlede ayarlardan okunur). */
data class VoiceConfig(
    /** "device", "gemini" ya da "elevenlabs" (bkz. AppSettings). */
    val engine: String = "device",
    /** Gizlilik modu açıkken okunan metin hiçbir servise gönderilmez: yalnızca telefonun sesi. */
    val privacy: Boolean = true,
    /** Yaşlı modunda biraz daha yavaş. */
    val slow: Boolean = false,
    val geminiKey: String? = null,
    val geminiModel: String = "",
    val geminiVoice: String = "Kore",
    val elevenKey: String? = null,
    val elevenVoice: String = "",
)

/**
 * Türkçe sesli okuma. Varsayılan telefonun kendi metin okuma motoru (internet gerekmez); ayarlarda seçilirse
 * Gemini ya da ElevenLabs'in doğal sesi. Doğal ses alınamazsa (internet yok, anahtar yok, kota bitti) aynı cümle
 * telefonun sesiyle okunur: kullanıcı hiçbir zaman sessiz kalmaz.
 */
class Speaker(
    context: Context,
    private val cloud: CloudVoice = CloudVoice(),
    private val config: suspend () -> VoiceConfig = { VoiceConfig() },
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var current: Job? = null

    private var tts: TextToSpeech? = null
    private var ttsReady: CompletableDeferred<Boolean>? = null
    private val ids = AtomicInteger()
    private val done = HashMap<String, CompletableDeferred<Unit>>()
    private var player: MediaPlayer? = null
    private var track: AudioTrack? = null

    private val _speaking = MutableStateFlow(false)
    /** Konuşurken mikrofon dinlenmez (T-Agent kendi sesini "evet" diye duymasın). */
    val speaking: StateFlow<Boolean> = _speaking

    /** Eski davranış: söyle ve bekleme (öncekini keser). */
    fun speak(text: String) {
        if (text.isBlank()) return
        current?.cancel()
        current = scope.launch { say(text, flush = true) }
    }

    /** Sıraya ekle: adımlar birbirini kesmeden okunur. */
    fun enqueue(text: String) {
        if (text.isBlank()) return
        scope.launch { say(text, flush = false) }
    }

    /** Cümle bitene kadar bekler. */
    suspend fun say(text: String, flush: Boolean = true) {
        if (text.isBlank()) return
        if (flush) stopPlayback()
        lock.withLock {
            _speaking.value = true
            try {
                val cfg = config()
                val clip = if (cfg.privacy) null else when (cfg.engine) {
                    "gemini" -> cfg.geminiKey?.let { cloud.gemini(text, it, cfg.geminiModel, cfg.geminiVoice) }
                    "elevenlabs" -> cfg.elevenKey?.let { cloud.elevenLabs(text, it, cfg.elevenVoice) }
                    else -> null
                }
                val played = clip != null && runCatching { play(clip) }.isSuccess
                if (!played) device(text, cfg.slow)
            } finally {
                _speaking.value = false
            }
        }
    }

    fun stop() {
        current?.cancel()
        stopPlayback()
    }

    private fun stopPlayback() {
        tts?.stop()
        runCatching { player?.stop() }
        runCatching { track?.stop() }
        synchronized(done) {
            done.values.forEach { it.complete(Unit) }
            done.clear()
        }
    }

    private suspend fun device(text: String, slow: Boolean) {
        val engine = engine() ?: return
        engine.setSpeechRate(if (slow) 0.82f else 0.95f)
        val id = "tagent-${ids.incrementAndGet()}"
        val finished = CompletableDeferred<Unit>()
        synchronized(done) { done[id] = finished }
        engine.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), id)
        // En uzun cümle bile bir dakikayı geçmez; motor hiç haber vermezse takılı kalınmaz.
        withTimeoutOrNull(60_000) { finished.await() }
        synchronized(done) { done.remove(id) }
    }

    private suspend fun engine(): TextToSpeech? {
        tts?.let { t -> return if (ttsReady?.await() == true) t else null }
        val ready = CompletableDeferred<Boolean>()
        ttsReady = ready
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext) { status ->
            val t = created
            val ok = t != null && status == TextToSpeech.SUCCESS &&
                t.setLanguage(TURKISH).let { it != TextToSpeech.LANG_MISSING_DATA && it != TextToSpeech.LANG_NOT_SUPPORTED }
            ready.complete(ok)
        }
        created.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
        })
        tts = created
        return if (withTimeoutOrNull(5_000) { ready.await() } == true) created else null
    }

    private fun finish(id: String?) {
        synchronized(done) { done.remove(id) }?.complete(Unit)
    }

    private suspend fun play(clip: AudioClip) {
        when (clip) {
            is AudioClip.Mp3 -> {
                val file = File(appContext.cacheDir, "ses.mp3").apply { writeBytes(clip.bytes) }
                val finished = CompletableDeferred<Unit>()
                val p = MediaPlayer().apply {
                    setAudioAttributes(ATTRS)
                    setDataSource(file.absolutePath)
                    setOnCompletionListener { finished.complete(Unit) }
                    setOnErrorListener { _, _, _ -> finished.complete(Unit); true }
                    prepare()
                    start()
                }
                player = p
                try {
                    withTimeoutOrNull(90_000) { finished.await() }
                } finally {
                    p.release()
                    player = null
                }
            }
            is AudioClip.Pcm16 -> {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(ATTRS)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(clip.sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(clip.bytes.size)
                    .build()
                track = t
                try {
                    t.write(clip.bytes, 0, clip.bytes.size)
                    t.play()
                    val ms = clip.bytes.size / 2 * 1000L / clip.sampleRate
                    var waited = 0L
                    while (waited < ms + 200 && t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        delay(100)
                        waited += 100
                    }
                } finally {
                    runCatching { t.stop() }
                    t.release()
                    track = null
                }
            }
        }
    }

    private companion object {
        val TURKISH: Locale = Locale.forLanguageTag("tr-TR")
        val ATTRS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
