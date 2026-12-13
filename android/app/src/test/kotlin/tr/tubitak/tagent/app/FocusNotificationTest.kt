package tr.tubitak.tagent.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import tr.tubitak.tagent.app.agent.FocusNotification

/** Xiaomi odak bildirimi verisi: doğru anahtarlar, boyut sınırı, Xiaomi olmayan telefonda hiç veri yok. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FocusNotificationTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun notXiaomi_noExtras() {
        assertThat(FocusNotification.protocol(context)).isEqualTo(0)
        assertThat(FocusNotification.extras(context, 0, "Düşünüyor", "Ne yapacağını düşünüyor…")).isNull()
    }

    @Test fun hyperOs3_hasIslandAndFallsBackWithoutPermission() {
        val extras = FocusNotification.extras(context, 3, "Uyguluyor", "WhatsApp'ı açıyorum")!!
        val json = extras.getString("miui.focus.param")!!
        val p = org.json.JSONObject(json).getJSONObject("param_v2")
        assertThat(p.getBoolean("filterWhenNoPermission")).isFalse()
        assertThat(p.getJSONObject("param_island").getJSONObject("bigIslandArea").toString()).contains("Uyguluyor")
        assertThat(extras.getBundle("miui.focus.pics")!!.containsKey("miui.focus.pic_logo")).isTrue()
    }

    @Test fun hyperOs2_noIsland_andLongTextStaysUnderLimit() {
        val json = FocusNotification.param(2, "Uyguluyor", "x".repeat(5000)).toString()
        assertThat(json).doesNotContain("param_island")
        assertThat(json.toByteArray().size).isLessThan(3072)
    }
}
