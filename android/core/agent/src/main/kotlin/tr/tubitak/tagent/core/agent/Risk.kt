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
        "yolla", "submit", "checkout", "başvur", "yorum yap", "rezervasyon yap", "bağış yap", "teklif ver", "oy ver", "alışverişi tamamla",
        "tweet", "place order", "book now", "purchase", "kesinleştir", "cevapla", "yanıtla", "yayımla", "imzala",
    ).map(::fold)

    /** "Ara" Türkçede hem "arama yap" hem "telefon et" demektir; yalnızca arama uygulamalarında ve çağrı düğmelerinde yüksek risk. */
    private val CALL_WORDS = listOf("sesli ara", "görüntülü ara", "voice call", "video call", "call", "aramayı başlat", "ara").map(::fold)
    private val SEARCH = Regex("(^|[^\\p{L}])(ara|arama|arayin|aratin|search\\p{L}*|url)(?!\\p{L})")
    private val CALL_PACKAGES = listOf("dialer", "phone", "contacts", "telecom", "incallui")

    /** Web sayfasında bir şeyi bitirmediği adından belli düğmeler; ötekiler sorulur (Windows `unclear_page_button` karşılığı). */
    private val HARMLESS = setOf(
        "iptal", "vazgeç", "kapat", "geri", "dön", "taslak", "ekle", "emoji", "kalın", "italik", "menü", "menu", "ara", "arama", "adres", "sekme", "yenile",
        "cancel", "close", "back", "draft", "search", "tab", "refresh", "oynat", "duraklat", "geç", "play", "pause", "skip", "sonraki", "önceki", "next", "previous",
        "daha", "devamını", "more", "göster", "gizle", "show", "hide", "aç", "open", "oku", "filtrele", "sırala", "ana", "sayfa", "home",
    ).map(::fold).toSet()
    /** "Hesabı kapat" gibi: zararsız sözcüğün yanında bunlardan biri varsa yine sorulur. */
    private val ACCOUNT_WORDS = listOf("hesab", "üyeli", "kayd", "account", "sepet").map(::fold)

    private fun unclearPageButton(target: UiElement?, label: String, packageName: String?): Boolean {
        if (!WebGuard.isBrowser(packageName)) return false
        // Sayfada yalnızca noktayla gösterilen yer: altında ne olduğu bilinmiyor.
        if (target == null) return true
        if (target.viewId?.startsWith("$packageName:id/") == true || !target.clickable || target.editable || target.scrollable || target.checked != null) return false
        if (label.isEmpty()) return true
        if (target.role != "Düğme" || target.plainClickable) return false
        val words = label.split(Regex("[^\\p{L}\\d]+")).filter { it.isNotEmpty() }
        return words.none { it in HARMLESS } || words.any { w -> ACCOUNT_WORDS.any { w.startsWith(it) } }
    }

    /** Türkçe küçültme "CONFIRM"ü "confırm" yapar: ı ile i aynı sayılır. */
    private fun fold(s: String) = s.lowercase(TR).replace('ı', 'i')

    /** [named]: koordinatla dokunmada modelin söylediği hedef ve o noktadaki öğe; hiçbiri yoksa neye basıldığı bilinmiyor demektir. */
    fun classify(action: Action, target: UiElement?, packageName: String?, named: String = ""): RiskLevel = when (action) {
        is Action.Tap, is Action.LongPress -> {
            val label = fold(listOfNotNull(target?.text, target?.hint, named).joinToString(" ").trim())
                // Adsız simge: kodda verilen adına bakılır ("btn_send" → "btn send").
                .ifEmpty { target?.viewId?.substringAfter(":id/")?.lowercase(Locale.ROOT)?.replace('_', ' ').orEmpty() }
            when {
                unclearPageButton(target, fold(listOfNotNull(target?.text, target?.hint).joinToString(" ").trim()), packageName) -> RiskLevel.High
                label.isEmpty() -> if (target == null) RiskLevel.High else RiskLevel.Medium
                HIGH_WORDS.any { containsWord(label, it) } -> RiskLevel.High
                isCall(label, packageName) -> RiskLevel.High
                else -> RiskLevel.Low
            }
        }
        // Klavyenin tuşu arama alanında aratır; başka alanda (sohbet, form) gönderebilir: orada her seferinde sorulur.
        is Action.TypeText -> if (action.submit && !isSearch(target)) RiskLevel.High else RiskLevel.Medium
        else -> RiskLevel.Low
    }

    private fun isSearch(target: UiElement?): Boolean {
        val label = fold(listOfNotNull(target?.hint, target?.viewId?.substringAfter(":id/")?.replace('_', ' ')).joinToString(" "))
        return SEARCH.containsMatchIn(label)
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
