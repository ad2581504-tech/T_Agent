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
        // Özellik adı uygulama gibi açılmaz; özelliğin paneli açılır.
        assertThat(action("bluetooth'u aç")).isEqualTo(FastAction.Panel(FastPath.Feature.Bluetooth, true))
        assertThat(action("konumu aç")).isEqualTo(FastAction.Panel(FastPath.Feature.Location, true))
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
        assertThat(action("yarın 6:45'e alarm kur")).isEqualTo(FastAction.SetAlarm(6, 45, tomorrow = true))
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
            "annemi ara ve geleceğimi söyle",
            "alarm kur",
            "saat 25'e alarm kur",
            "saat 7'ye ve 8'e alarm kur",
            "7'ye alarm kur sonra sesi aç",
            "kapıyı aç",
            "aç",
            "settings:wifi aç",
            "com.whatsapp aç",
            "intent://evil aç",
            "telefonumdaki bütün fotoğrafları silmek için uygulamayı aç ve onayla lütfen",
        )) {
            assertWithMessage(goal).that(FastPath.match(goal)).isNull()
        }
    }

    @Test
    fun `new commands - battery time ringer and panels`() {
        assertThat(action("Şarjım kaç?")).isEqualTo(FastAction.Battery)
        assertThat(action("pil durumu")).isEqualTo(FastAction.Battery)
        assertThat(action("Pil yüzdesi ne kadar")).isEqualTo(FastAction.Battery)
        assertThat(action("Saat kaç?")).isEqualTo(FastAction.TellTime(false))
        assertThat(action("Bugün ayın kaçı?")).isEqualTo(FastAction.TellTime(true))
        assertThat(action("bugünün tarihi ne")).isEqualTo(FastAction.TellTime(true))
        assertThat(action("Titreşime al")).isEqualTo(FastAction.Ringer(true))
        assertThat(action("zil sesini aç")).isEqualTo(FastAction.Ringer(false))
        assertThat(action("uçak modunu aç")).isEqualTo(FastAction.Panel(FastPath.Feature.Airplane, true))
        assertThat(action("mobil veriyi kapat")).isEqualTo(FastAction.Panel(FastPath.Feature.MobileData, false))
        assertThat(action("bluetooth'u kapat")).isEqualTo(FastAction.Panel(FastPath.Feature.Bluetooth, false))
        // "Saat 7'ye alarm kur" hâlâ alarm.
        assertThat(action("Saat 7'ye alarm kur")).isEqualTo(FastAction.SetAlarm(7, 0))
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

    @Test
    fun `notes keep the text exactly as written`() {
        assertThat(action("Not Defteri'ne 'Süt ve Ekmek al' yaz")).isEqualTo(FastAction.NewNote("Süt ve Ekmek al"))
        assertThat(action("notlara \"İlaç saat 9'da\" yaz")).isEqualTo(FastAction.NewNote("İlaç saat 9'da"))
        assertThat(action("“Ahmet'in doğum günü, 12 Mart” diye not al")).isEqualTo(FastAction.NewNote("Ahmet'in doğum günü, 12 Mart"))
        assertThat(action("not al: ilaç saat 9")).isEqualTo(FastAction.NewNote("ilaç saat 9"))
        assertThat(action("ekmek al diye not al")).isEqualTo(FastAction.NewNote("ekmek al"))
        assertThat(action("Not Defteri'ni aç ve merhaba yaz")).isEqualTo(FastAction.NewNote("merhaba"))
        assertThat(action("'süt al'ı not defterine yaz")).isEqualTo(FastAction.NewNote("süt al"))
    }

    @Test
    fun `web search and weather`() {
        assertThat(action("Google'da kahve tarifi ara")).isEqualTo(FastAction.WebSearch("kahve tarifi"))
        assertThat(action("'Ankara nöbetçi eczane' internette ara")).isEqualTo(FastAction.WebSearch("Ankara nöbetçi eczane"))
        assertThat(action("hava nasıl?")).isEqualTo(FastAction.WebSearch("hava durumu"))
        assertThat(action("Bugün hava nasıl?")).isEqualTo(FastAction.WebSearch("hava durumu"))
        assertThat(action("yarın hava nasıl olacak")).isEqualTo(FastAction.WebSearch("yarın hava durumu"))
        assertThat(action("hava kirliliği nedir")).isNull()
        assertThat(action("Nöbetçi eczane nerede?")).isEqualTo(FastAction.WebSearch("nöbetçi eczane"))
        assertThat(action("Kadıköy nöbetçi eczaneleri göster")).isEqualTo(FastAction.WebSearch("kadıköy nöbetçi eczane"))
        assertThat(action("akşam ezanı ne zaman")).isEqualTo(FastAction.WebSearch("namaz vakitleri"))
        assertThat(action("namaz vakitlerini göster")).isEqualTo(FastAction.WebSearch("namaz vakitleri"))
        assertThat(action("hava durumu yarın")).isEqualTo(FastAction.WebSearch("yarın hava durumu"))
    }

    @Test
    fun `the word diye before the search verb is not searched`() {
        assertThat(action("Google'da hava durumu diye ara")).isEqualTo(FastAction.WebSearch("hava durumu"))
        assertThat(action("internette kahve tarifi diye arat")).isEqualTo(FastAction.WebSearch("kahve tarifi"))
        assertThat(action("Google'da 'kahve tarifi' diye ara")).isEqualTo(FastAction.WebSearch("kahve tarifi"))
        assertThat(action("Chrome'da kahve tarifi diye ara")).isEqualTo(FastAction.WebSearch("kahve tarifi", inChrome = true))
        assertThat(action("Kadıköy nöbetçi eczane diye ara")).isEqualTo(FastAction.WebSearch("kadıköy nöbetçi eczane"))
        assertThat(action("YouTube'da Neşet Ertaş diye ara")).isEqualTo(FastAction.YouTube("Neşet Ertaş"))
        assertThat(action("YouTube'da 'Neşet Ertaş' diye ara")).isEqualTo(FastAction.YouTube("Neşet Ertaş"))
        assertThat(action("Haritada Kadıköy diye ara")).isEqualTo(FastAction.ShowMap("Kadıköy"))
        // Cümle ortasındaki "diye" aranan sözün parçasıdır.
        assertThat(action("Google'da ne diye bağırdı ara")).isEqualTo(FastAction.WebSearch("ne diye bağırdı"))
    }

    @Test
    fun `messages to people and other apps still go to the model`() {
        assertThat(id("Ahmet'e WhatsApp'tan 'geliyorum' yaz")).isEqualTo("message:whatsapp")
        assertThat(id("'merhaba' yaz")).isNull()
        assertThat(id("annemi ara ve geleceğimi söyle")).isNull()
        assertThat(action("annemi ara")).isInstanceOf(FastAction.CallContact::class.java)
        assertThat(id("not defterini aç ve Ahmet'e mesaj at")).isNull()
        assertThat(id("Google'ı aç")).isEqualTo("open:installed")
    }

    @Test
    fun `new panels and phone buttons`() {
        assertThat(action("parlaklığı artır")).isEqualTo(FastAction.Brightness(up = true))
        assertThat(action("ekranı karart")).isEqualTo(FastAction.Brightness(up = false))
        assertThat(action("karanlık modu aç")).isEqualTo(FastAction.Panel(FastPath.Feature.DarkMode, true))
        assertThat(action("rahatsız etmeyini aç")).isEqualTo(FastAction.Panel(FastPath.Feature.DoNotDisturb, true))
        assertThat(action("bildirimleri göster")).isEqualTo(FastAction.Global(FastPath.GlobalKind.Notifications))
        assertThat(action("telefonu kilitle")).isEqualTo(FastAction.Global(FastPath.GlobalKind.Lock))
        assertThat(action("hotspotu aç")).isEqualTo(FastAction.Panel(FastPath.Feature.Hotspot, true))
    }

    @Test
    fun `sound mode, brightness percent, told time and labelled alarm`() {
        assertThat(action("Ses modunu titreşime al")).isEqualTo(FastAction.Ringer(true))
        assertThat(action("Ses modunu sessize al")).isEqualTo(FastAction.Ringer(true))
        assertThat(action("Ses modunu normale al")).isEqualTo(FastAction.Ringer(false))
        assertThat(action("Ekran parlaklığını azalt")).isEqualTo(FastAction.Brightness(up = false))
        assertThat(action("Ekran parlaklığını yüzde 20'ye düşür")).isEqualTo(FastAction.Brightness(up = false, percent = 20))
        assertThat(action("parlaklığı %80 yap")).isEqualTo(FastAction.Brightness(up = true, percent = 80))
        assertThat(FastPath.match("parlaklığı %180 yap")).isNull()
        assertThat(action("Saati söyle")).isEqualTo(FastAction.TellTime(date = false))
        assertThat(action("Bugünün tarihini ve gününü söyle")).isEqualTo(FastAction.TellTime(date = true))
        assertThat(action("Yarın sabah 7:30'a 'Spor' etiketli alarm kur")).isEqualTo(FastAction.SetAlarm(7, 30, label = "Spor", tomorrow = true))
        assertThat(FastPath.match("Rehbere 'Spor' adlı grup ekle")).isNull()
    }

    @Test
    fun `work inside an app is not mistaken for an app name`() {
        assertThat(FastPath.match("Saat uygulamasında kronometreyi başlat")).isNull()
        assertThat(FastPath.match("Takvim uygulamasından bugünü göster")).isNull()
    }
}
