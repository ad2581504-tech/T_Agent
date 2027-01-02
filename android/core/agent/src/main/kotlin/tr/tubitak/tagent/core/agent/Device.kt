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
    /** Dokunulabilir ama düğme olarak tanıtılmamış (web sayfasında çoğunlukla bağlantı). */
    val plainClickable: Boolean = false,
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
     * Açık hızlı ayarlar panelindeki parlaklık çubuğunu ayarlar. [change] şimdiki yeri (0..1) alıp istenen yeri verir.
     * Dönen: dokunduktan sonra çubuktan okunan yer; çubuk bulunamadıysa ya da oynamadıysa `null`.
     */
    suspend fun setBrightness(change: (Float) -> Float): Float? = null

    /** Dokunma, yazma, kaydırma, geri, ana ekran. `open_app` bu yüzden değil, uygulama açıcıdan geçer. */
    suspend fun perform(action: Action): ActionOutcome
}

/** Ekran görüntüsünde karartılacak yerler: parola alanları ve yazısında kişisel bilgi maskelenen öğeler. */
object PrivateAreas {
    /** [ScreenObservation] içinde parola alanının yazısı yerine konan işaret. */
    const val PASSWORD = "••••"

    fun of(elements: List<UiElement>): List<UiElement> = elements.filter { e ->
        e.text == PASSWORD || listOfNotNull(e.text, e.hint).any { tr.tubitak.tagent.core.safety.Redaction.mask(it) != it }
    }
}

/** Ayar çubuğunu parmakla sürükleme çizgisi. Uçlardan biraz içeride kalınır; boyu eninden uzun çubuk dikeydir (üst uç en yüksek). */
object SliderDrag {
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

    fun line(left: Int, top: Int, right: Int, bottom: Int, now: Float, target: Float): Line {
        fun at(from: Int, to: Int, part: Float) = from + (to - from) * part.coerceIn(0.02f, 0.98f)
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        return if (bottom - top > right - left) Line(cx, at(bottom, top, now), cx, at(bottom, top, target)) else Line(at(left, right, now), cy, at(left, right, target), cy)
    }
}

/** Uygulama açıcı: önce izin listesi, sonra kurulu uygulamalar (yanlış yazılmış adlar dahil). */
fun interface AppOpener {
    suspend fun open(name: String): FastOutcome
}
