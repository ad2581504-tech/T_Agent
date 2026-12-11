package tr.tubitak.tagent.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Sonuçları Türkçe sesli okur (telefonun kendi metin okuma motoru; internet gerekmez).
 * Motor ilk kullanımda başlatılır; Türkçe ses yoksa sessizce okumaz.
 */
class Speaker(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(text: String) {
        if (text.isBlank()) return
        val engine = tts
        if (engine == null) {
            pending = text
            tts = TextToSpeech(appContext) { status ->
                val t = tts ?: return@TextToSpeech
                ready = status == TextToSpeech.SUCCESS &&
                    t.setLanguage(TURKISH).let { it != TextToSpeech.LANG_MISSING_DATA && it != TextToSpeech.LANG_NOT_SUPPORTED }
                if (ready) {
                    t.setSpeechRate(0.9f) // biraz yavaş: yaşlı kullanıcılar için daha anlaşılır
                    pending?.let { say(t, it) }
                }
                pending = null
            }
        } else if (ready) {
            say(engine, text)
        } else {
            pending = text
        }
    }

    fun stop() {
        tts?.stop()
    }

    private fun say(t: TextToSpeech, text: String) {
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tagent-result")
    }

    private companion object {
        val TURKISH: Locale = Locale.forLanguageTag("tr-TR")
    }
}
