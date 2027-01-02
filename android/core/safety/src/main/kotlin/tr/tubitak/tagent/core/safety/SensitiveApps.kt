package tr.tubitak.tagent.core.safety

/**
 * Banka, ödeme ve cüzdan uygulamaları. Bu sürümde ajan bunları yalnızca **açabilir**;
 * içlerinde dokunma, yazma veya kaydırma yapmaz (para ve kimlik bilgisi riski).
 *
 * Tanıma iki yolla yapılır: bilinen paketler listesi ve paket adındaki işaretler
 * ("bank", "wallet", "pay" gibi bir paket bölümü). Bilinmeyen bir banka uygulaması da
 * çoğunlukla ikinci yolla yakalanır; yanlışlıkla engellemek, yanlışlıkla izin vermekten iyidir.
 */
object SensitiveApps {

    private val KNOWN = setOf(
        "com.ziraat.ziraatmobil", "com.garanti.cepsubesi", "com.garantibbva.cepsubesi", "com.akbank.android.apps.akbank_direkt",
        "com.ykb.android", "com.pozitron.iscep", "com.vakifbank.mobile", "com.tmobtech.halkbank", "com.teb",
        "finansbank.enpara", "com.finansbank.mobile.cepsube", "com.denizbank.mobildeniz", "com.kuveytturk.mobil",
        "com.ingbanktr.ingmobil", "tr.com.hsbc.hsbcturkey", "com.albarakaturk", "com.magiclick.odeabank",
        "com.fibabanka.mobile", "com.sekerbank.mobile", "tr.com.turkiyefinans.mobile", "com.vakifkatilim.mobil",
        "com.ziraatkatilim.mobilenew", "com.mobillium.papara", "com.papara.app", "com.ininal.wallet", "com.tosla.app",
        "com.google.android.apps.walletnfcrel", "com.paypal.android.p2pmobile", "com.revolut.revolut", "com.wise.android",
        "com.binance.dev", "tr.gov.turkiye.edevlet.kapisi", "com.btcturk", "com.paribu.app",
        "com.turkcell.paycell", "com.samsung.android.spay", "com.samsung.android.spaylite",
    )

    private val PACKAGE_MARKERS = listOf("bank", "banka", "wallet", "cuzdan", "papara", "crypto", "kripto", "borsa", "edevlet")
    private val PACKAGE_SEGMENTS = setOf("pay", "payment", "odeme", "finans", "finance", "cepsube", "iscep", "mobilsube")

    /** Adında "bank" geçmeyen banka ve ödeme siteleri. */
    private val SITES = setOf(
        "garantibbva.com.tr", "garanti.com.tr", "enpara.com", "qnb.com.tr", "teb.com.tr", "ing.com.tr", "hsbc.com.tr", "kuveytturk.com.tr", "albaraka.com.tr",
        "turkiyefinans.com.tr", "vakifkatilim.com.tr", "ziraatkatilim.com.tr", "emlakkatilim.com.tr", "yapikredi.com.tr", "papara.com", "tosla.com", "ininal.com",
        "paycell.com.tr", "iyzico.com", "paytr.com", "paypal.com", "wise.com", "revolut.com", "btcturk.com", "paribu.com", "binance.com",
    )

    fun isSensitiveSite(host: String?): Boolean {
        val h = host?.lowercase()?.removeSuffix(".") ?: return false
        return SITES.any { h == it || h.endsWith(".$it") } || h.split('.').any { it.endsWith("bank") || it.startsWith("bank") || it.endsWith("bankasi") }
    }

    private val MONEY_BUTTONS = listOf("bakiye|balance", "para (gönder|transfer|yatır|çek|iste)|(send|transfer) money", "havale|(?<!\\p{L})eft(?!\\p{L})", "(?<!\\p{L})[iı]ban(?!\\p{L})", "hesap hareket|hesaplarım|kartlarım", "fatura öde|kart borc")
        .map { Regex(it) }

    /** Adından tanınmayan banka/ödeme uygulaması: ekranında en az iki ayrı para işi düğmesi var. Uzun yazılar (banka SMS'i gibi) sayılmaz. */
    fun looksLikeMoneyScreen(buttons: List<String>): Boolean {
        val names = buttons.filter { it.length <= 30 }.map { it.lowercase(java.util.Locale.forLanguageTag("tr")) }
        return MONEY_BUTTONS.count { r -> names.any(r::containsMatchIn) } >= 2
    }

    fun isSensitive(packageName: String?): Boolean {
        val pkg = packageName?.lowercase() ?: return false
        if (pkg in KNOWN) return true
        val segments = pkg.split('.', '_')
        return segments.any { seg -> seg in PACKAGE_SEGMENTS || PACKAGE_MARKERS.any { it in seg } }
    }
}
