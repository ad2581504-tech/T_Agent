package tr.tubitak.tagent.app

import android.app.Application
import android.content.Intent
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
        // Kaydedilmeden açık kalmış form öne gelmesin.
        assertThat(first.flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK).isNotEqualTo(0)
    }

    /** İki takvim uygulaması olan telefonda "hangisiyle açılsın" penceresi çıkmasın. */
    @Test
    fun savedDayOpensInTheSameCalendarApp() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AndroidFastActionExecutor(app).execute(FastPath.FastAction.ShowCalendarDay(2, 15, 0, "com.xiaomi.calendar"))
        assertThat(shadowOf(app).nextStartedActivity.`package`).isEqualTo("com.xiaomi.calendar")
    }
}
