package tr.tubitak.tagent.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tr.tubitak.tagent.app.fastpath.AndroidFastActionExecutor
import tr.tubitak.tagent.core.agent.FastPath

/** Art arda iki takvim etkinliği: Android ikinci isteği ilkiyle aynı sayarsa düzenleme ekranını hiç açmaz. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class FastActionIntentTest {

    @Test
    fun secondCalendarEventIsNotTakenForTheFirst() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val executor = AndroidFastActionExecutor(app)
        for (goal in listOf("Takvime cuma günü saat 15'e doktor randevusu ekle", "Takvime cuma günü saat 17'ye toplantı ekle")) {
            executor.execute(FastPath.match(goal)!!.action)
        }
        val (first, second) = shadowOf(app).nextStartedActivity to shadowOf(app).nextStartedActivity
        assertThat(first.action).isEqualTo(second.action)
        assertThat(first.filterEquals(second)).isFalse()
    }
}
