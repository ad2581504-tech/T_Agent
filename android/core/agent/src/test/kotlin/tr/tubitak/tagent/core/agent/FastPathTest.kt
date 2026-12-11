package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.VolumeChange

class FastPathTest {

    private fun id(goal: String) = FastPath.match(goal)?.id
    private fun action(goal: String) = FastPath.match(goal)?.action

    @Test
    fun `opens apps with turkish suffixes and politeness`() {
        assertThat(id("WhatsApp'ı aç")).isEqualTo("open:whatsapp")
        assertThat(id("whatsappı aç")).isEqualTo("open:whatsapp")
        assertThat(id("Lütfen hesap makinesini açar mısın?")).isEqualTo("open:calculator")
        assertThat(id("HESAP MAKİNESİNİ AÇ")).isEqualTo("open:calculator")
        assertThat(id("kamerayı aç")).isEqualTo("open:camera")
        assertThat(id("galeriyi aç")).isEqualTo("open:gallery")
        assertThat(id("YouTube’u başlat")).isEqualTo("open:youtube")
        assertThat(id("ayarları aç")).isEqualTo("open:settings")
        assertThat(id("rehberi aç")).isEqualTo("open:contacts")
        assertThat(id("alarmları göster")).isEqualTo("open:clock")
    }

    @Test
    fun `settings pages only match the explicit ayarlari form`() {
        assertThat(id("ekran ayarlarını aç")).isEqualTo("open:settings:display")
        assertThat(id("Wi-Fi ayarlarını aç")).isEqualTo("open:settings:wifi")
        assertThat(id("bluetooth ayarlarını aç")).isEqualTo("open:settings:bluetooth")
        assertThat(id("ses ayarlarını aç")).isEqualTo("open:settings:sound")
        // Özelliği açmak isteniyor olabilir: modele gider.
        assertThat(id("bluetooth'u aç")).isNull()
        assertThat(id("konumu aç")).isNull()
    }

    @Test
    fun `torch volume wifi text size and camera`() {
        assertThat(action("Feneri aç")).isEqualTo(FastAction.Torch(true))
        assertThat(action("el fenerini yak")).isEqualTo(FastAction.Torch(true))
        assertThat(action("flaşı kapat")).isEqualTo(FastAction.Torch(false))
        assertThat(action("sesi aç")).isEqualTo(FastAction.Volume(VolumeChange.Up))
        assertThat(action("sesi biraz kıs")).isEqualTo(FastAction.Volume(VolumeChange.Down))
        assertThat(action("sessize al")).isEqualTo(FastAction.Volume(VolumeChange.Mute))
        assertThat(action("Wi-Fi'yi aç")).isEqualTo(FastAction.Wifi(true))
        assertThat(action("WIFI'YI AÇ")).isEqualTo(FastAction.Wifi(true))
        assertThat(action("wifiyi kapatır mısın")).isEqualTo(FastAction.Wifi(false))
        assertThat(action("yazıları büyüt")).isEqualTo(FastAction.TextSize)
        assertThat(action("yazı boyutunu artır")).isEqualTo(FastAction.TextSize)
        assertThat(action("bir fotoğraf çek")).isEqualTo(FastAction.Camera)
    }

    @Test
    fun `alarms parse hour minute and part of day`() {
        assertThat(action("Saat 7'ye alarm kur")).isEqualTo(FastAction.SetAlarm(7, 0))
        assertThat(action("alarmı sabah 7'ye kur")).isEqualTo(FastAction.SetAlarm(7, 0))
        assertThat(action("yarın 6:45'e alarm kur")).isEqualTo(FastAction.SetAlarm(6, 45))
        assertThat(action("07.30 alarm kur")).isEqualTo(FastAction.SetAlarm(7, 30))
        assertThat(action("akşam 9 buçuğa alarm kur")).isEqualTo(FastAction.SetAlarm(21, 30))
        assertThat(action("öğleden sonra 3'e alarm ayarla")).isEqualTo(FastAction.SetAlarm(15, 0))
        assertThat(action("gece 11'e alarm kur")).isEqualTo(FastAction.SetAlarm(23, 0))
        assertThat(action("gece 2'ye alarm kur")).isEqualTo(FastAction.SetAlarm(2, 0))
        assertThat(FastPath.match("Saat 7'ye alarm kur")?.summaryTr).isEqualTo("Alarm 07:00 için kuruldu.")
    }

    @Test
    fun `timers and dialing`() {
        assertThat(action("5 dakikalık zamanlayıcı kur")).isEqualTo(FastAction.SetTimer(300))
        assertThat(action("1 saat 30 dakika sayaç kur")).isEqualTo(FastAction.SetTimer(5400))
        assertThat(action("0555 123 45 67'yi ara")).isEqualTo(FastAction.Dial("05551234567"))
        assertThat(action("+90 555 123 4567 numarasını ara")).isNull()
        assertThat(action("112'yi ara")).isEqualTo(FastAction.Dial("112"))
    }

    @Test
    fun `anything else goes to the model`() {
        for (goal in listOf(
            "WhatsApp'ı aç ve Ahmet'e yaz",
            "whatsappı aç, merhaba yaz",
            "Ahmet'e \"Geliyorum\" mesajı gönder",
            "annemi ara",
            "alarm kur",
            "saat 25'e alarm kur",
            "saat 7'ye ve 8'e alarm kur",
            "7'ye alarm kur sonra sesi aç",
            "uçak modunu aç",
            "karanlık modu aç",
            "kapıyı aç",
            "aç",
            "settings:wifi aç",
            "com.whatsapp aç",
            "intent://evil aç",
            "Bugün hava nasıl?",
            "telefonumdaki bütün fotoğrafları silmek için uygulamayı aç ve onayla lütfen",
        )) {
            assertWithMessage(goal).that(FastPath.match(goal)).isNull()
        }
    }

    @Test
    fun `unknown names become installed app lookups`() {
        assertThat(action("Spotify'ı aç")).isEqualTo(FastAction.OpenInstalledApp(listOf("spotify")))
        assertThat(action("instagramı aç")).isEqualTo(FastAction.OpenInstalledApp(listOf("instagram", "instagramı")))
        assertThat(FastPath.match("Ziraat Mobil'i aç")?.action).isEqualTo(FastAction.OpenInstalledApp(listOf("ziraat mobil")))
        assertThat(FastPath.match("Spotify'ı aç")?.intentTr).isEqualTo("Spotify uygulamasını aç")
    }

    @Test
    fun `normalize keeps turkish letters and times`() {
        assertThat(FastPath.normalize("  İSTANBUL’u   AÇ!! ")).isEqualTo("istanbul'u aç")
        assertThat(FastPath.normalize("Saat 7.30'da")).isEqualTo("saat 7:30'da")
    }
}
