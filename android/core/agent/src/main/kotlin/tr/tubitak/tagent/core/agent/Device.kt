package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.model.Action

/** Ekrandaki bir öğe (erişilebilirlik düğümü). [id] modelin `element_id` olarak kullandığı numaradır. */
data class UiElement(
    val id: Int,
    /** Kısa tür adı: Düğme, Metin, Yazı alanı, Anahtar, Resim, Liste… */
    val role: String,
    val text: String,
    val hint: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checked: Boolean? = null,
    val selected: Boolean = false,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
    /** Android görünüm kimliği (ör. `com.whatsapp:id/send`); modele gönderilmez. */
    val viewId: String? = null,
)

/** Bir turdaki ekran gözlemi. */
data class ScreenObservation(
    /** Öndeki uygulamanın paket adı. */
    val packageName: String?,
    /** Öndeki uygulamanın görünen adı. */
    val appLabel: String?,
    val elements: List<UiElement>,
    val screenWidth: Int,
    val screenHeight: Int,
    /** İsteğe bağlı küçültülmüş JPEG (base64). */
    val screenshotJpegB64: String? = null,
)

data class ActionOutcome(val success: Boolean, val detailTr: String? = null)

/** Ajanın telefonu gördüğü ve kullandığı yüz (Android karşılığı erişilebilirlik hizmetidir). */
interface DeviceController {
    /** Erişilebilirlik hizmeti bağlı mı. */
    val isReady: Boolean

    /** Hazır değilse kullanıcıya gösterilecek neden ve çözüm. */
    val notReadyReasonTr: String
        get() = "Bu görev için erişilebilirlik hizmeti gerekli. Ayarlar'dan T-Agent Yardımcı hizmetini açın."

    /** Ajanın kendi uygulamasının paket adı (uygulama açma denetimi için); bilinmiyorsa `null`. */
    val ownPackageName: String? get() = null

    /** Ekranı okur; hizmet yoksa `null`. */
    suspend fun observe(includeScreenshot: Boolean): ScreenObservation?

    /**
     * Kesin akışlar (mesaj gönderme) için ayrıntılı okuma: öndeki tüm uygulama pencereleri, yüksek öğe sınırı.
     * Varsayılanı [observe].
     */
    suspend fun observeDeep(): ScreenObservation? = observe(includeScreenshot = false)

    /**
     * Ayar sayfasındaki anahtarı aramak için: Android'in "önemsiz" sayıp gizlediği görünümler de okunur.
     * Liste satırındaki anahtar (ör. "Uçak modu") böyledir. Varsayılanı [observeDeep].
     */
    suspend fun observeSwitches(): ScreenObservation? = observeDeep()

    /**
     * Açık hızlı ayarlar panelindeki parlaklık çubuğunu ayarlar. [change] şimdiki yeri (0..1) alıp istenen yeri verir.
     * Dönen: dokunduktan sonra çubuktan okunan yer; çubuk bulunamadıysa ya da oynamadıysa `null`.
     */
    suspend fun setBrightness(change: (Float) -> Float): Float? = null

    /** Dokunma, yazma, kaydırma, geri, ana ekran. `open_app` bu yüzden değil, uygulama açıcıdan geçer. */
    suspend fun perform(action: Action): ActionOutcome
}

/** Uygulama açıcı: önce izin listesi, sonra kurulu uygulamalar (yanlış yazılmış adlar dahil). */
fun interface AppOpener {
    suspend fun open(name: String): FastOutcome
}
