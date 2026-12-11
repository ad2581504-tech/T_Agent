package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class AppAllowlistTest {

    @Test
    fun `aliases resolve regardless of turkish casing`() {
        assertThat(AppAllowlist.resolve("WI-FI")?.key).isEqualTo("settings:wifi")
        assertThat(AppAllowlist.resolve("Wi-Fi")?.key).isEqualTo("settings:wifi")
        assertThat(AppAllowlist.resolve("SAAT")?.key).isEqualTo("clock")
        assertThat(AppAllowlist.resolve("Hesap Makinesi")?.key).isEqualTo("calculator")
        assertThat(AppAllowlist.resolve("TARAYICI")?.key).isEqualTo("browser")
    }

    @Test
    fun `unknown names and raw packages are refused`() {
        assertThat(AppAllowlist.resolve("com.evil.app")).isNull()
        assertThat(AppAllowlist.resolve("intent://x")).isNull()
        assertThat(AppAllowlist.resolve("   ")).isNull()
    }

    @Test
    fun `every alias points to exactly one app`() {
        val seen = mutableMapOf<String, String>()
        for (app in AppAllowlist.apps) {
            for (name in app.aliases + app.labelTr + app.key) {
                val norm = AppAllowlist.normalize(name)
                val previous = seen.put(norm, app.key)
                assertWithMessage("$name: $previous / ${app.key}").that(previous == null || previous == app.key).isTrue()
            }
        }
    }

    @Test
    fun `settings pages are marked so open verbs do not toggle features`() {
        assertThat(AppAllowlist.resolve("bluetooth")?.isSettingsPage).isTrue()
        assertThat(AppAllowlist.resolve("saat")?.isSettingsPage).isFalse()
        assertThat(AppAllowlist.packageNames).containsAtLeast("com.whatsapp", "com.google.android.youtube", "com.android.chrome")
    }
}
