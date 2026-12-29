package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction

class FastPathMoreTest {

    private fun action(goal: String) = FastPath.match(goal)?.action
    private fun id(goal: String) = FastPath.match(goal)?.id

    @Test
    fun `flexible alarm sentences`() {
        assertThat(action("Saat 7'ye alarm kur")).isEqualTo(FastAction.SetAlarm(7, 0))
        assertThat(action("alarm kur saat 7")).isEqualTo(FastAction.SetAlarm(7, 0))
        assertThat(action("sabah yediye alarm kur")).isEqualTo(FastAction.SetAlarm(7, 0))
        assertThat(action("yarın sabah 6:45'e alarm kur")).isEqualTo(FastAction.SetAlarm(6, 45, tomorrow = true))
        assertThat(action("akşam dokuz buçuğa alarm kur")).isEqualTo(FastAction.SetAlarm(21, 30))
        assertThat(action("alarm kurar mısın saat 8'e")).isEqualTo(FastAction.SetAlarm(8, 0))
        assertThat(action("yarın sabah 7'de beni uyandır")).isEqualTo(FastAction.SetAlarm(7, 0, tomorrow = true))
        assertThat(action("on bire alarm kur")).isEqualTo(FastAction.SetAlarm(11, 0))
    }

    @Test
    fun `medicine reminders repeat every day`() {
        assertThat(action("Her gün saat 9'da ilacımı hatırlat")).isEqualTo(FastAction.SetAlarm(9, 0, "İlaç zamanı", daily = true))
        assertThat(action("akşam 8'de hapımı hatırlat")).isEqualTo(FastAction.SetAlarm(20, 0, "İlaç zamanı", daily = false))
        val doctor = action("yarın 10'da doktor randevusu hatırlat") as FastAction.SetAlarm
        assertThat(doctor.hour).isEqualTo(10)
        assertThat(doctor.label).isEqualTo("Doktor randevusu")
        assertThat(action("ilacımı hatırlat")).isNull() // saat yok: modele gider
    }

    @Test
    fun `emergency always dials 112`() {
        assertThat(action("ambulans çağır")).isEqualTo(FastAction.Dial("112"))
        assertThat(action("Acil yardım")).isEqualTo(FastAction.Dial("112"))
        assertThat(action("polisi ara")).isEqualTo(FastAction.Dial("112"))
        assertThat(action("112'yi ara")).isEqualTo(FastAction.Dial("112"))
    }

    @Test
    fun `calls contacts by name`() {
        val kizim = action("kızımı ara") as FastAction.CallContact
        assertThat(kizim.display).isEqualTo("kızım")
        assertThat(kizim.candidates).contains("kız")
        assertThat((action("Ahmet'i ara") as FastAction.CallContact).display).isEqualTo("Ahmet")
        assertThat((action("annemi arar mısın") as FastAction.CallContact).candidates).contains("anne")
        assertThat((action("Ayşe teyzeyi ara") as FastAction.CallContact).display).isEqualTo("Ayşe teyze")
        val mehmet = action("Mehmet ara") as FastAction.CallContact
        assertThat(mehmet.searchIfMissing).isTrue()
        // Kişi olmayanlar
        assertThat(action("hava durumu ara")).isNotInstanceOf(FastAction.CallContact::class.java)
        assertThat(action("Eczane ara")).isNotInstanceOf(FastAction.CallContact::class.java)
    }

    @Test
    fun `youtube music and video`() {
        assertThat(action("YouTube'da Neşet Ertaş şarkısı aç")).isEqualTo(FastAction.YouTube("Neşet Ertaş şarkısı"))
        assertThat(action("Barış Manço dinle")).isEqualTo(FastAction.YouTube("Barış Manço"))
        assertThat(action("Neşet Ertaş türküsü çal")).isEqualTo(FastAction.YouTube("Neşet Ertaş türküsü"))
        assertThat(action("müzik çal")).isEqualTo(FastAction.OpenApp("music"))
        assertThat(id("WhatsApp'ı aç")).isEqualTo("open:whatsapp")
        assertThat(id("YouTube'u aç")).isEqualTo("open:youtube")
    }

    @Test
    fun `maps and directions`() {
        assertThat(action("Eve yol tarifi")).isEqualTo(FastAction.Navigate("Ev"))
        assertThat(action("hastaneye nasıl giderim")).isEqualTo(FastAction.Navigate("hastane"))
        // Başlangıç yeri ya da uygulama adı hedefe karışmasın: modele gider.
        assertThat(action("Haritalarda işten eve nasıl giderim")).isNull()
        assertThat(action("işten hastaneye nasıl giderim")).isNull()
        assertThat(action("Kadıköy'e yol tarifi")).isEqualTo(FastAction.Navigate("Kadıköy"))
        assertThat(action("Neredeyim?")).isEqualTo(FastAction.ShowMap(null))
        assertThat(action("Haritada Taksim'i göster")).isEqualTo(FastAction.ShowMap("Taksim'i"))
        assertThat(id("ana ekrana dön")).isEqualTo("global:home")
    }

    @Test
    fun `calculations are answered on the phone`() {
        assertThat(action("125 çarpı 48")).isEqualTo(FastAction.Say("125 × 48 = 6.000"))
        assertThat(action("15 artı 27 kaç eder")).isEqualTo(FastAction.Say("15 + 27 = 42"))
        assertThat(action("100 bölü 8")).isEqualTo(FastAction.Say("100 ÷ 8 = 12,5"))
        assertThat(action("2 artı 3 çarpı 4")).isEqualTo(FastAction.Say("2 + 3 × 4 = 14"))
        assertThat((action("250'nin yüzde 18'i") as FastAction.Say).text).endsWith("= 45")
        assertThat(id("şarjım yüzde kaç")).isEqualTo("battery")
    }

    @Test
    fun `information searches and translation`() {
        assertThat(action("Dolar kaç?")).isEqualTo(FastAction.WebSearch("dolar kuru"))
        assertThat(action("gram altın ne kadar")).isEqualTo(FastAction.WebSearch("gram altın fiyatı"))
        assertThat(action("haberleri göster")).isEqualTo(FastAction.WebSearch("son dakika haberleri"))
        assertThat(action("Ahmet'e haber ver")).isNull()
        assertThat(action("son depremler")).isEqualTo(FastAction.WebSearch("son depremler"))
        assertThat(action("vefa ne demek")).isEqualTo(FastAction.WebSearch("vefa ne demek"))
        val tr = action("'Günaydın'ı İngilizceye çevir") as FastAction.Translate
        assertThat(tr.text).isEqualTo("Günaydın")
        assertThat(tr.language).isEqualTo("en")
    }

    @Test
    fun `phone controls`() {
        assertThat(id("ekran görüntüsü al")).isEqualTo("global:screenshot")
        assertThat(id("geri git")).isEqualTo("global:back")
        assertThat(id("pil tasarrufunu aç")).isEqualTo("battery:saver:on")
        assertThat(id("telefonu sessize al")).isEqualTo("ringer:silent")
        assertThat(id("sesi sonuna kadar aç")).isEqualTo("volume:max")
        assertThat(id("ekranı büyüt")).isEqualTo("display:size")
        assertThat(id("bugün hangi gün")).isEqualTo("date")
    }

    @Test
    fun `multi step tasks still go to the model`() {
        // Mesajlar artık kendi akışıyla (onaylı) gönderilir; başka bir işle birleşen cümleler modele gider.
        assertThat(FastPath.match("WhatsApp'ı aç ve Ahmet'e merhaba yaz")?.id).isEqualTo("message:whatsapp")
        assertThat(FastPath.match("Ayarlardan ekran parlaklığını artır")).isNull()
    }
}

class FastPathExtraTest {
    private fun a(goal: String) = FastPath.match(goal)?.action

    @org.junit.Test
    fun `media, websites, calendar, contacts`() {
        com.google.common.truth.Truth.assertThat(a("müziği durdur")).isEqualTo(FastPath.FastAction.Media(FastPath.FastAction.MediaKind.Pause))
        com.google.common.truth.Truth.assertThat(a("sonraki şarkıya geç")).isEqualTo(FastPath.FastAction.Media(FastPath.FastAction.MediaKind.Next))
        com.google.common.truth.Truth.assertThat(a("hurriyet.com.tr'yi aç")).isEqualTo(FastPath.FastAction.OpenUrl("https://hurriyet.com.tr"))
        com.google.common.truth.Truth.assertThat(a("e-devlet sitesini aç")).isEqualTo(FastPath.FastAction.OpenUrl("https://www.turkiye.gov.tr"))
        com.google.common.truth.Truth.assertThat(a("e-Devlet'e gir")).isEqualTo(FastPath.FastAction.OpenUrl("https://www.turkiye.gov.tr"))
        com.google.common.truth.Truth.assertThat(a("MHRS'yi aç")).isEqualTo(FastPath.FastAction.OpenUrl("https://www.mhrs.gov.tr"))
        com.google.common.truth.Truth.assertThat(a("youtube'a gir")).isEqualTo(FastPath.FastAction.OpenUrl("https://www.youtube.com"))
        com.google.common.truth.Truth.assertThat(a("takvime ekle: yarın saat 10'da doktor")).isEqualTo(FastPath.FastAction.CalendarEvent("doktor", 1, 10, 0))
        com.google.common.truth.Truth.assertThat(a("rehbere ekle: Ahmet Yılmaz 0532 123 45 67")).isEqualTo(FastPath.FastAction.AddContact("Ahmet Yılmaz", "05321234567"))
        com.google.common.truth.Truth.assertThat(a("video çek")).isEqualTo(FastPath.FastAction.VideoCapture)
        // Eski komutlar bozulmaz.
        com.google.common.truth.Truth.assertThat(a("müzik aç")).isEqualTo(FastPath.FastAction.OpenApp("music"))
        com.google.common.truth.Truth.assertThat(a("ayarları aç ve wifi'yi kapat")).isNull()
    }
}
