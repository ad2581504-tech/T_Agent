package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel
import java.util.Locale

/**
 * Eller serbest kullanım ve uyandırma sözü için sözcük kuralları (Android ve Windows aynı kuralları kullanır).
 *
 * Konuşma tanıma cihazda, küçük bir Türkçe modelle ve **dar bir sözcük listesiyle** (grammar) yapılır:
 * model yalnızca bu sözcüklerden birini ya da "[unk]" (bilinmeyen) döndürür. Böylece "evet" yanlışlıkla
 * duyulmaz; anlaşılmayan her şey [Reply.Unknown] sayılır ve ekrandaki düğmeler yine çalışır.
 */
object VoiceCommands {

    /** Uyandırma sözü. Yalnızca uygulama ekrandayken dinlenir. */
    const val WAKE_PHRASE = "merhaba asistan"

    private val YES = setOf("evet", "tamam", "olur", "onaylıyorum", "yap")
    private val NO = setOf("hayır", "istemiyorum", "vazgeç", "yapma")
    private val STOP = setOf("dur", "durdur", "iptal", "kapat")

    /** Sesli onay cevabı. */
    enum class Reply { Yes, No, Stop, Unknown }

    /** Onay sorusu sırasında tanıyıcıya verilen sözcük listesi (Vosk grammar). */
    val consentGrammar: List<String> = listOf(
        "evet", "evet gönder", "evet yap", "gönder", "tamam", "olur", "onaylıyorum",
        "hayır", "istemiyorum", "vazgeç", "yapma", "dur", "durdur", "iptal", "[unk]",
    )

    /** Görev sürerken yalnızca durdurma sözcükleri dinlenir. */
    val stopGrammar: List<String> = listOf("dur", "durdur", "iptal", "[unk]")

    /** Uyandırma sözü dinlenirken. */
    val wakeGrammar: List<String> = listOf(WAKE_PHRASE, "merhaba", "asistan", "[unk]")

    /** Vosk'un beklediği JSON dizisi. */
    fun grammarJson(words: List<String>): String = words.joinToString(",", "[", "]") { "\"$it\"" }

    /**
     * Yüksek riskli adımda (ör. mesaj gönderme) tek başına "evet" yetmez: "evet gönder" / "evet yap" gibi
     * iki sözcük gerekir. Böylece arka plandaki bir konuşmada geçen "evet" mesajı göndermez.
     */
    fun parseConsent(heard: String, risk: RiskLevel): Reply {
        val words = normalize(heard).split(' ').filter { it.isNotBlank() && it != "[unk]" }
        if (words.isEmpty()) return Reply.Unknown
        if (words.any { it in STOP }) return Reply.Stop
        if (words.any { it in NO }) return Reply.No
        val yes = words.any { it in YES } || words.contains("gönder")
        if (!yes) return Reply.Unknown
        if (risk == RiskLevel.High) {
            val confirmed = words.contains("evet") && (words.contains("gönder") || words.contains("yap")) ||
                words.contains("onaylıyorum")
            return if (confirmed) Reply.Yes else Reply.Unknown
        }
        return Reply.Yes
    }

    /** Görev sürerken duyulan söz durdurma isteği mi. */
    fun isStop(heard: String): Boolean = normalize(heard).split(' ').any { it in STOP }

    /** Uyandırma sözü duyuldu mu ("merhaba asistan"; tanıyıcı iki sözcüğü ayrı da verebilir). */
    fun isWake(heard: String): Boolean {
        val t = normalize(heard)
        return t.contains(WAKE_PHRASE) || (t.contains("merhaba") && t.contains("asistan"))
    }

    /** Onay sorusunun sesli hâli ve kullanıcının ne demesi gerektiği. */
    fun consentPrompt(request: ConsentRequest): String {
        val q = request.questionTr.trim().trimEnd('?', '.') + "?"
        val how = when {
            request.risk != RiskLevel.High -> "Evet ya da hayır deyin."
            normalize(request.questionTr).contains("gönder") -> "Onaylıyorsanız evet gönder deyin, istemiyorsanız hayır deyin."
            else -> "Onaylıyorsanız evet yap deyin, istemiyorsanız hayır deyin."
        }
        return "$q $how"
    }

    /** Ekranda ve seste kısa tutulur: parantez içi ayrıntılar okunmaz. */
    fun speakable(text: String): String = text.replace(Regex("\\s*\\([^)]*\\)"), "").replace(Regex("\\s+"), " ").trim()

    private val TR = Locale.forLanguageTag("tr-TR")

    private fun normalize(s: String): String =
        s.lowercase(TR).replace(Regex("[^a-zçğıöşü\\[\\] ]"), " ").replace(Regex("\\s+"), " ").trim()
}
