package tr.tubitak.tagent.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.provider.Settings
import android.view.Gravity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tr.tubitak.tagent.app.agent.AgentTaskService
import tr.tubitak.tagent.app.fastpath.AndroidFastActionExecutor
import tr.tubitak.tagent.core.agent.FastPath
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.platform.accessibility.AgentOverlay
import tr.tubitak.tagent.platform.accessibility.OverlayState
import tr.tubitak.tagent.platform.accessibility.blackOut

/** Bilinen hatalar: A-05 (arama seçim ekranı), A-08 (ayar kaydı), A-09 (onay adada), A-20 (görüntü karartma). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class KnownBugsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun install(pkg: String, filter: IntentFilter) {
        val name = ComponentName(pkg, "$pkg.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(name)
            addIntentFilterForActivity(name, filter.apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    /** İki arama uygulaması varken sistem seçim ekranı açıyor, hava durumu orada kalıyordu. */
    @Test
    fun webSearchNeverOpensTheChooser() = runTest {
        shadowOf(app.packageManager).setShouldShowActivityChooser(true)
        install("com.example.arama1", IntentFilter(Intent.ACTION_WEB_SEARCH))
        install("com.example.arama2", IntentFilter(Intent.ACTION_WEB_SEARCH))
        install("com.example.tarayici", IntentFilter(Intent.ACTION_VIEW).apply { addDataScheme("https"); addCategory(Intent.CATEGORY_BROWSABLE) })
        AndroidFastActionExecutor(app).execute(FastPath.match("Hava durumu nasıl")!!.action)
        val started = shadowOf(app).nextStartedActivity
        assertThat(started.`package`).isEqualTo("com.example.tarayici")
        assertThat(started.data.toString()).startsWith("https://www.google.com/search?q=hava")
    }

    @Test
    fun theOnlySearchAppIsUsedByName() = runTest {
        install("com.example.arama1", IntentFilter(Intent.ACTION_WEB_SEARCH))
        AndroidFastActionExecutor(app).execute(FastAction.WebSearch("hava durumu"))
        val started = shadowOf(app).nextStartedActivity
        assertThat(started.action).isEqualTo(Intent.ACTION_WEB_SEARCH)
        assertThat(started.`package`).isEqualTo("com.example.arama1")
    }

    @Test
    fun settingsAreReadFromThePhoneItself() {
        val executor = AndroidFastActionExecutor(app)
        val airplane = FastAction.Panel(FastPath.Feature.Airplane, on = true)
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        assertThat(executor.settingOn(airplane)).isFalse()
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        assertThat(executor.settingOn(airplane)).isTrue()
        // Kaydı okunamayan ayar "kapalı" sayılmaz.
        assertThat(executor.settingOn(FastAction.Panel(FastPath.Feature.Nfc, on = true))).isNull()
    }

    @Test
    fun theQuestionPopsUpAsANotificationOnlyWhenTheIslandCannotShowIt() {
        fun channel(quiet: Boolean) = AgentTaskService.buildConsentNotification(app, "c1", "Kaydedeyim mi?", "Ayrıntı", quiet).channelId
        assertThat(channel(quiet = true)).isEqualTo("gorev")
        assertThat(channel(quiet = false)).isEqualTo("onay")
    }

    /** Formların Kaydet düğmesi üst köşede: soru varken ada altta durur. */
    @Test
    fun theQuestionDoesNotCoverTheTopOfTheForm() {
        assertThat(AgentOverlay.gravityFor(OverlayState("Bekliyorum", "c1", "Kaydedeyim mi?")) and Gravity.VERTICAL_GRAVITY_MASK).isEqualTo(Gravity.BOTTOM)
        assertThat(AgentOverlay.gravityFor(OverlayState("Çalışıyorum")) and Gravity.VERTICAL_GRAVITY_MASK).isEqualTo(Gravity.TOP)
    }

    /** Bildirim, yalnızca ada o soruyu gerçekten gösteriyorsa sessiz kalır. */
    @Test
    fun theIslandReportsTheQuestionItIsShowing() {
        val overlay = org.robolectric.Robolectric.setupService(tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService::class.java).overlay
        // Adanın animasyonu hiç bitmez: kuyruk boşalana dek değil, birkaç adım ilerletilir.
        val idle = { repeat(20) { shadowOf(android.os.Looper.getMainLooper()).runOneTask() } }
        assertThat(overlay.isAsking("c1")).isFalse()
        overlay.show(OverlayState("Çalışıyorum")); idle()
        assertThat(overlay.isAsking("c1")).isFalse()
        overlay.show(OverlayState("Onayınızı bekliyorum", "c1", "Kaydedeyim mi?")); idle()
        assertThat(overlay.isAsking("c1")).isTrue()
        assertThat(overlay.isAsking("c2")).isFalse()
        overlay.hide(); idle()
        assertThat(overlay.isAsking("c1")).isFalse()
    }

    @Test
    fun hiddenAreasAreBlackInTheScreenshot() {
        val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        blackOut(b, listOf(Rect(40, 60, 120, 90)))
        for ((x, y) in listOf(40 to 60, 119 to 89, 80 to 75)) assertThat(b.getPixel(x, y)).isEqualTo(Color.BLACK)
        for ((x, y) in listOf(20 to 75, 80 to 40, 150 to 150)) assertThat(b.getPixel(x, y)).isEqualTo(Color.WHITE)
    }
}
