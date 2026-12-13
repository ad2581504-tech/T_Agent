package tr.tubitak.tagent.app.agent

import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import org.json.JSONObject
import tr.tubitak.tagent.app.R

/**
 * Xiaomi HyperOS odak bildirimi / Süper Ada (HyperIsland). Görev bildirimine Xiaomi'nin `miui.focus.param`
 * verisini ekler; sistem bu veriyi görürse görevin durumunu ekranın üstündeki adada canlı gösterir.
 *
 * Sınırlar (bkz. dev.mi.com/xiaomihyperos/documentation/detail?pId=2131):
 * - HyperOS odak bildirimini yalnızca Xiaomi'nin izin verdiği (beyaz listedeki) uygulamalara gösterir. İzin
 *   yoksa `filterWhenNoPermission=false` sayesinde aynı bildirim normal bildirim olarak görünür; yani bu
 *   veri hiçbir telefonda bir şeyi bozmaz, Xiaomi olmayan telefonlar ek veriyi yok sayar.
 * - Android 16'da aynı bildirim ayrıca "canlı güncelleme" (promoted ongoing) olarak istenir (AgentTaskService).
 * Uygulama içindeki Thinking Orb her durumda çalışır.
 */
object FocusNotification {

    private const val PIC_LOGO = "miui.focus.pic_logo"

    /** Odak bildirimi protokolü: 0 = yok (Xiaomi değil), 1-2 = HyperOS 1-2 odak bildirimi, 3 = Süper Ada. */
    fun protocol(context: Context): Int =
        runCatching { Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0) }.getOrDefault(0)

    /** Xiaomi bu uygulamaya odak bildirimi izni vermiş mi (Tanılama için; IPC çağrısı, sık çağırmayın). */
    fun hasPermission(context: Context): Boolean = runCatching {
        val result = context.contentResolver.call(
            Uri.parse("content://miui.statusbar.notification.public"),
            "canShowFocus",
            null,
            Bundle().apply { putString("package", context.packageName) },
        )
        result?.getBoolean("canShowFocus", false) == true
    }.getOrDefault(false)

    /**
     * Bildirime eklenecek Xiaomi verisi; telefon Xiaomi değilse `null`.
     * @param state kısa durum ("Düşünüyor", "Uyguluyor"…), adanın sağında görünür.
     * @param now şu an yapılan iş, genişletilmiş kartta görünür.
     */
    fun extras(context: Context, protocol: Int, state: String, now: String): Bundle? {
        if (protocol <= 0) return null
        return Bundle().apply {
            putString("miui.focus.param", param(protocol, state, now).toString())
            putBundle("miui.focus.pics", Bundle().apply {
                putParcelable(PIC_LOGO, Icon.createWithResource(context, R.drawable.ic_bolt))
            })
        }
    }

    /** Xiaomi'nin `param_v2` şablonu. Uzun metinler kısaltılır: Xiaomi verinin toplamını 3 KB ile sınırlıyor. */
    internal fun param(protocol: Int, state: String, now: String): JSONObject {
        val text = now.take(80)
        val p = JSONObject()
            .put("business", "tagent_task")
            .put("updatable", true)
            .put("enableFloat", false)
            .put("filterWhenNoPermission", false)
            .put("timeout", 60)
            .put("ticker", "T-Agent: $state")
            .put("tickerPic", PIC_LOGO)
            .put("aodTitle", "T-Agent: $state")
            .put("baseInfo", JSONObject().put("type", 1).put("title", "T-Agent · $state").put("content", text))
        if (protocol >= 3) {
            p.put("isShowNotification", true)
            p.put(
                "param_island",
                JSONObject()
                    .put("islandProperty", 1)
                    .put(
                        "bigIslandArea",
                        JSONObject()
                            .put("imageTextInfoLeft", JSONObject().put("type", 1).put("picInfo", JSONObject().put("type", 1).put("pic", PIC_LOGO)))
                            .put("imageTextInfoRight", JSONObject().put("type", 2).put("textInfo", JSONObject().put("title", state))),
                    )
                    .put("smallIslandArea", JSONObject().put("picInfo", JSONObject().put("type", 1).put("pic", PIC_LOGO))),
            )
        }
        return JSONObject().put("param_v2", p)
    }
}
