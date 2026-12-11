package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppAllowlistTest {

    @Test
    fun `aliases resolve regardless of turkish casing`() {
        assertThat(AppAllowlist.resolve("WI-FI")?.key).isEqualTo("settings:wifi")
        assertThat(AppAllowlist.resolve("Wi-Fi")?.key).isEqualTo("settings:wifi")
        assertThat(AppAllowlist.resolve("SAAT")?.key).isEqualTo("clock")
        assertThat(AppAllowlist.resolve("Hesap Makinesi")?.key).isEqualTo("calculator")
        assertThat(AppAllowlist.resolve("TARAYICI")?.key).isEqualTo("chrome")
    }

    @Test
    fun `unknown names and raw packages are refused`() {
        assertThat(AppAllowlist.resolve("com.evil.app")).isNull()
        assertThat(AppAllowlist.resolve("intent://x")).isNull()
        assertThat(AppAllowlist.resolve("   ")).isNull()
    }
}
