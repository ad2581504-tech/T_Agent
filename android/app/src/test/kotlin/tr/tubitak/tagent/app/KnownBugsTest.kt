package tr.tubitak.tagent.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tr.tubitak.tagent.app.fastpath.AndroidFastActionExecutor
import tr.tubitak.tagent.core.agent.FastPath
import tr.tubitak.tagent.core.agent.FastPath.FastAction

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
}
