package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.RiskLevel
import java.util.Locale

/**
 * Eylem risk sınıflandırması (Windows `risk.rs` karşılığı, sade sürüm).
 * Yüksek riskli adımlar her seferinde kullanıcıya sorulur.
 */
object Risk {
    private val TR = Locale.forLanguageTag("tr-TR")

    /** Geri alınamayan veya dışarıya giden işler. */
    private val HIGH_WORDS = listOf(
        "gönder", "send", "sil", "delete", "kaldır", "remove", "uninstall", "öde", "ödeme", "pay", "satın", "buy", "sipariş",
        "order", "onayla", "confirm", "paylaş", "share", "yayınla", "post", "transfer", "havale", "eft", "sıfırla", "reset",
        "biçimlendir", "format", "engelle", "block", "şikayet", "report", "abonelik", "subscribe", "çıkış yap", "log out",
    )

    /** "Ara" Türkçede hem "arama yap" hem "telefon et" demektir; yalnızca arama uygulamalarında ve çağrı düğmelerinde yüksek risk. */
    private val CALL_WORDS = listOf("sesli arama", "görüntülü arama", "call", "aramayı başlat", "ara")
    private val CALL_PACKAGES = listOf("dialer", "phone", "contacts", "telecom", "incallui")

    fun classify(action: Action, target: UiElement?, packageName: String?): RiskLevel = when (action) {
        is Action.Tap, is Action.LongPress -> {
            val label = listOfNotNull(target?.text, target?.hint).joinToString(" ").trim().lowercase(TR)
                // Adsız simge: kodda verilen adına bakılır ("btn_send" → "btn send").
                .ifEmpty { target?.viewId?.substringAfter(":id/")?.lowercase(Locale.ROOT)?.replace('_', ' ').orEmpty() }
            when {
                label.isEmpty() -> RiskLevel.Medium
                HIGH_WORDS.any { containsWord(label, it) } -> RiskLevel.High
                isCall(label, packageName) -> RiskLevel.High
                else -> RiskLevel.Low
            }
        }
        is Action.TypeText -> RiskLevel.Medium
        else -> RiskLevel.Low
    }

    private fun isCall(label: String, packageName: String?): Boolean {
        val pkg = packageName?.lowercase().orEmpty()
        val callApp = CALL_PACKAGES.any { it in pkg }
        // "Sesli arama" / "Görüntülü arama" her uygulamada çağrı başlatır; tek başına "Ara" / "Call" yalnızca telefon uygulamasında.
        return CALL_WORDS.any { w -> containsWord(label, w) && (callApp || (w != "ara" && w != "call")) }
    }

    /** Sözcük başında eşleşme: "gönder" → "Gönder", "Gönderilsin"; ama "silgi" değil "sil" için ayrı kontrol yok (fazladan sormak güvenlidir). */
    private fun containsWord(text: String, word: String): Boolean =
        Regex("(^|[^\\p{L}])" + Regex.escape(word)).containsMatchIn(text)
}
