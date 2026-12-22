package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tr.tubitak.tagent.core.safety.AppNameMatcher.Candidate

class AppNameMatcherTest {

    private val installed = listOf(
        "WhatsApp", "Instagram", "YouTube", "Google Haritalar", "Mi Galeri", "Spotify", "Ziraat Mobil", "Hepsiburada",
        "Trendyol", "e-Devlet", "Facebook", "Telegram", "Hesap Makinesi", "Saat", "Ayarlar", "Not Defteri", "TikTok", "Netflix",
    ).map { Candidate(it, it) }

    private fun find(q: String) = AppNameMatcher.best(q, installed)?.candidate?.value

    @Test
    fun `exact and turkish keyboard spellings`() {
        assertThat(find("whatsapp")).isEqualTo("WhatsApp")
        assertThat(find("İNSTAGRAM")).isEqualTo("Instagram")
        assertThat(find("hesap makinesi")).isEqualTo("Hesap Makinesi")
        assertThat(find("e devlet")).isEqualTo("e-Devlet")
    }

    @Test
    fun `misspellings still find the app`() {
        for ((q, expected) in listOf(
            "watsap" to "WhatsApp", "vatsap" to "WhatsApp", "whatsap" to "WhatsApp", "instegram" to "Instagram",
            "instgram" to "Instagram", "youtub" to "YouTube", "spotfy" to "Spotify", "trendyl" to "Trendyol",
            "hepsiburda" to "Hepsiburada", "telgram" to "Telegram", "tiktok" to "TikTok", "netflik" to "Netflix",
            "haritalar" to "Google Haritalar", "galeri" to "Mi Galeri", "ziraat" to "Ziraat Mobil", "insta" to "Instagram",
        )) {
            assertWithMessage(q).that(find(q)).isEqualTo(expected)
        }
    }

    @Test
    fun `turkish names map to english labels`() {
        assertThat(AppNameMatcher.englishNames("Hava Durumu")).contains("Weather")
        assertThat(AppNameMatcher.englishNames("DOSYALAR")).contains("Files")
        assertThat(AppNameMatcher.englishNames("whatsapp")).isEmpty()
    }

    @Test
    fun `unrelated names are not opened`() {
        for (q in listOf("bankamatik", "xyz", "a", "kamera", "facebok messenger lite plus")) {
            assertWithMessage(q).that(find(q)).isNull()
        }
    }

    @Test
    fun `sensitive apps are recognised by list and package markers`() {
        assertThat(SensitiveApps.isSensitive("com.ziraat.ziraatmobil")).isTrue()
        assertThat(SensitiveApps.isSensitive("com.example.mybank.mobile")).isTrue()
        assertThat(SensitiveApps.isSensitive("com.shop.pay")).isTrue()
        assertThat(SensitiveApps.isSensitive("com.whatsapp")).isFalse()
        assertThat(SensitiveApps.isSensitive("com.android.settings")).isFalse()
        assertThat(SensitiveApps.isSensitive("com.google.android.apps.maps")).isFalse()
    }
}
