package tr.tubitak.tagent.app.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import tr.tubitak.tagent.core.agent.VoiceCommands
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.coroutines.resume

/**
 * Telefonda, internetsiz çalışan Türkçe konuşma tanıma (Vosk, Apache 2.0).
 *
 * Model (~35 MB) ilk kullanımda bir kez indirilir ve uygulamanın kendi klasöründe saklanır; ses hiçbir yere
 * gönderilmez. Tanıyıcıya her seferinde dar bir sözcük listesi verilir ("evet", "hayır", "dur", "merhaba
 * asistan"): model yalnızca bunlardan birini ya da "bilinmeyen" döndürür.
 */
class Listener(context: Context, private val log: (String) -> Unit = {}) {

    sealed interface ModelState {
        data object Missing : ModelState
        data class Downloading(val percent: Int) : ModelState
        data object Ready : ModelState
        data class Failed(val reason: String) : ModelState
    }

    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "vosk")
    private val modelDir = File(root, MODEL_NAME)

    private val _state = MutableStateFlow<ModelState>(if (installed()) ModelState.Ready else ModelState.Missing)
    val modelState: StateFlow<ModelState> = _state

    private val downloadLock = Mutex()
    private var model: Model? = null
    private var service: SpeechService? = null
    private var recognizer: Recognizer? = null

    fun micGranted(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun installed() = File(modelDir, "am").isDirectory && File(modelDir, "conf").isDirectory

    /** Model yoksa indirir (iki kez çağrılırsa ikincisi bekler). */
    suspend fun ensureModel(): Boolean = downloadLock.withLock {
        if (installed()) {
            _state.value = ModelState.Ready
            return true
        }
        withContext(Dispatchers.IO) {
            runCatching { download() }
                .onSuccess { _state.value = ModelState.Ready }
                .onFailure {
                    log("ses modeli indirilemedi: ${it.javaClass.simpleName}")
                    _state.value = ModelState.Failed(it.javaClass.simpleName)
                    root.listFiles()?.filter { f -> f.name.endsWith(".part") }?.forEach { f -> f.delete() }
                }
        }
        installed()
    }

    private fun download() {
        root.mkdirs()
        val zip = File(root, "$MODEL_NAME.zip.part")
        val c = URL(MODEL_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: 36_000_000L
            c.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        _state.value = ModelState.Downloading(((read * 100) / total).toInt().coerceIn(0, 99))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val tmp = File(root, "acilis.part").apply { deleteRecursively(); mkdirs() }
        val base = tmp.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val out = File(tmp, e.name)
                // Zip içindeki "../" yollarıyla klasör dışına yazılamaz.
                require(out.canonicalPath.startsWith(base)) { "geçersiz dosya yolu" }
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { z.copyTo(it) }
                }
            }
        }
        zip.delete()
        val unpacked = File(tmp, MODEL_NAME).takeIf { it.isDirectory } ?: tmp
        modelDir.deleteRecursively()
        check(unpacked.renameTo(modelDir)) { "model taşınamadı" }
        tmp.deleteRecursively()
    }

    private suspend fun loadModel(): Model? {
        model?.let { return it }
        if (!installed()) return null
        return withContext(Dispatchers.IO) {
            runCatching { Model(modelDir.absolutePath) }
                .onFailure { log("ses modeli açılamadı: ${it.javaClass.simpleName}") }
                .getOrNull()
        }?.also { model = it }
    }

    /**
     * Bir cümle dinler: [words] dışındaki her şey "[unk]" sayılır. Süre dolarsa ya da mikrofon açılamazsa `null`.
     */
    suspend fun listenOnce(words: List<String>, timeoutMs: Int): String? {
        if (!micGranted()) return null
        val m = loadModel() ?: return null
        stopListening()
        return suspendCancellableCoroutine { cont ->
            val s = open(m, words)
            if (s == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            fun finish(text: String?) {
                if (!cont.isActive) return
                stopListening()
                cont.resume(text)
            }
            s.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String?) = Unit
                override fun onResult(hypothesis: String?) {
                    val t = text(hypothesis)
                    if (t.isNotBlank() && t != "[unk]") finish(t)
                }
                override fun onFinalResult(hypothesis: String?) = finish(text(hypothesis).takeIf { it.isNotBlank() })
                override fun onError(exception: Exception?) = finish(null)
                override fun onTimeout() = finish(null)
            }, timeoutMs)
            cont.invokeOnCancellation { stopListening() }
        }
    }

    /** Sürekli dinler; her anlaşılan cümle [onText]'e gelir. [stopListening] ile biter. */
    suspend fun listenContinuously(words: List<String>, onText: (String) -> Unit): Boolean {
        if (!micGranted()) return false
        val m = loadModel() ?: return false
        stopListening()
        val s = open(m, words) ?: return false
        s.startListening(object : RecognitionListener {
            override fun onPartialResult(hypothesis: String?) = Unit
            override fun onResult(hypothesis: String?) {
                val t = text(hypothesis)
                if (t.isNotBlank() && t != "[unk]") onText(t)
            }
            override fun onFinalResult(hypothesis: String?) = Unit
            override fun onError(exception: Exception?) = Unit
            override fun onTimeout() = Unit
        })
        return true
    }

    private fun open(m: Model, words: List<String>): SpeechService? = runCatching {
        val r = Recognizer(m, SAMPLE_RATE, VoiceCommands.grammarJson(words))
        recognizer = r
        SpeechService(r, SAMPLE_RATE).also { service = it }
    }.onFailure {
        log("mikrofon açılamadı: ${it.javaClass.simpleName}")
        stopListening()
    }.getOrNull()

    fun stopListening() {
        val s = service
        val r = recognizer
        service = null
        recognizer = null
        s?.let {
            runCatching { it.stop() }
            runCatching { it.shutdown() }
        }
        r?.let { runCatching { it.close() } }
    }

    private fun text(hypothesis: String?): String =
        runCatching { JSONObject(hypothesis ?: "{}").optString("text") }.getOrDefault("").trim()


    companion object {
        const val MODEL_NAME = "vosk-model-small-tr-0.3"
        const val MODEL_URL = "https://alphacephei.com/vosk/models/$MODEL_NAME.zip"
        const val MODEL_MB = 35
        private const val SAMPLE_RATE = 16_000f
    }
}
