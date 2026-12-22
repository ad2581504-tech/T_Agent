package tr.tubitak.tagent.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Ajanın telefonda uygulayabileceği eylemler.
 *
 * Model çıktısı `{"type": "tap", "element_id": "7"}` biçimindeki düz bir JSON
 * nesnesidir; `type` alanı hangi eylem olduğunu belirtir. Windows sürümünden
 * farklı olarak eylemler önce **erişilebilirlik düğümü** (`element_id`,
 * Set-of-Marks numarası) üzerinden yapılır; koordinat yalnızca düğümü olmayan
 * içerik (WebView, oyun, harita) için yedektir.
 */
@Serializable
sealed interface Action {

    /** Bir öğeye dokun. */
    @Serializable
    @SerialName("tap")
    data class Tap(
        @SerialName("element_id") val elementId: String? = null,
        val x: Double? = null,
        val y: Double? = null,
        /** Koordinatla dokunurken hedefin kısa tarifi; yerel konumlandırıcı noktayı bundan bulur. */
        val target: String? = null,
    ) : Action

    /** Bir öğeye uzun bas. */
    @Serializable
    @SerialName("long_press")
    data class LongPress(
        @SerialName("element_id") val elementId: String? = null,
        val x: Double? = null,
        val y: Double? = null,
        /** Koordinatla dokunurken hedefin kısa tarifi; yerel konumlandırıcı noktayı bundan bulur. */
        val target: String? = null,
    ) : Action

    /**
     * Düzenlenebilir alana metin yaz. Android'de sentetik tuş vuruşu yerine
     * `ACTION_SET_TEXT` ile yazılır ve ardından alanın metni geri okunur
     * (Windows'ta tuş vuruşlarının Not Defteri'ne ulaşmaması dersi).
     */
    @Serializable
    @SerialName("type_text")
    data class TypeText(
        val text: String,
        @SerialName("element_id") val elementId: String? = null,
        /** Yazdıktan sonra klavyenin Ara/Git tuşuna bas (arama ve adres alanları). */
        val submit: Boolean = false,
    ) : Action

    /** Kaydır: `up`, `down`, `left`, `right`. */
    @Serializable
    @SerialName("scroll")
    data class Scroll(
        val direction: ScrollDirection,
        @SerialName("element_id") val elementId: String? = null,
    ) : Action

    /** Sistem geri tuşu. */
    @Serializable
    @SerialName("back")
    data object Back : Action

    /** Ana ekrana dön. */
    @Serializable
    @SerialName("home")
    data object Home : Action

    /**
     * İzin listesindeki bir uygulamayı aç. Model yalnızca anahtar verir
     * ("saat", "ayarlar:wifi"); açılacak hedef her zaman tablodan gelir.
     */
    @Serializable
    @SerialName("open_app")
    data class OpenApp(val app: String) : Action

    /**
     * Hazır komutun doğrudan uyguladığı sistem işlemi (fener, ses, alarm…).
     * Yalnızca kullanıcının yazdığı komuttan üretilir; model çıktısında kabul edilmez.
     */
    @Serializable
    @SerialName("system_command")
    data class SystemCommand(val command: String, val labelTr: String) : Action

    /** Ekranın oturması için bekle (en fazla birkaç saniye). */
    @Serializable
    @SerialName("wait")
    data class Wait(val ms: Long) : Action

    /** Görev bitti iddiası. Doğrulayıcı onaylamadan kullanıcıya "Tamamlandı" gösterilmez. */
    @Serializable
    @SerialName("done")
    data class Done(val summary: String) : Action

    /** Görev yapılamıyor. */
    @Serializable
    @SerialName("fail")
    data class Fail(val reason: String) : Action
}

@Serializable
enum class ScrollDirection {
    @SerialName("up") Up,
    @SerialName("down") Down,
    @SerialName("left") Left,
    @SerialName("right") Right,
}

/** Görevi bitiren eylem mi? */
val Action.isTerminal: Boolean
    get() = this is Action.Done || this is Action.Fail

/** Bu eylemin gerektirdiği yetenek (gerekirse). */
val Action.requiredCapability: Capability?
    get() = when (this) {
        is Action.Tap, is Action.LongPress, is Action.Scroll,
        Action.Back, Action.Home -> Capability.Gestures
        is Action.TypeText -> Capability.TextInput
        is Action.OpenApp -> Capability.OpenApps
        is Action.Wait, is Action.Done, is Action.Fail, is Action.SystemCommand -> null
    }

/** Türkçe, yaşlı kullanıcının da anlayacağı sade eylem özeti. */
fun Action.describeTr(): String = when (this) {
    is Action.Tap -> if (elementId != null) "$elementId numaralı öğeye dokunuyorum" else "Ekrana dokunuyorum"
    is Action.LongPress -> if (elementId != null) "$elementId numaralı öğeye uzun basıyorum" else "Ekrana uzun basıyorum"
    is Action.TypeText -> "\"$text\" yazıyorum" + if (submit) " ve Ara'ya basıyorum" else ""
    is Action.Scroll -> when (direction) {
        ScrollDirection.Up -> "Yukarı kaydırıyorum"
        ScrollDirection.Down -> "Aşağı kaydırıyorum"
        ScrollDirection.Left -> "Sola kaydırıyorum"
        ScrollDirection.Right -> "Sağa kaydırıyorum"
    }
    Action.Back -> "Geri dönüyorum"
    Action.Home -> "Ana ekrana dönüyorum"
    is Action.OpenApp -> "$app uygulamasını açıyorum"
    is Action.SystemCommand -> labelTr
    is Action.Wait -> "Ekranın yüklenmesini bekliyorum"
    is Action.Done -> "Bitti olarak işaretliyorum, kontrol ediyorum"
    is Action.Fail -> "Görevi yapamıyorum: $reason"
}
