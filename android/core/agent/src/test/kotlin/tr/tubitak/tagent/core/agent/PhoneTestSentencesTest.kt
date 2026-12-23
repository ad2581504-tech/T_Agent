package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import java.time.LocalDateTime

/** 22 Aralık 2026 telefon denemesinde başarısız olan cümleler ve yakın söyleyişleri. */
class PhoneTestSentencesTest {
    private fun action(goal: String) = FastPath.match(goal)?.action

    @Test
    fun `chrome sentences open the site or search in chrome`() {
        for (g in listOf("Chrome'da TÜBİTAK sitesini aç", "chrome’da tübitak sitesine gir", "Chrome'u aç ve TÜBİTAK sitesine gir")) {
            assertWithMessage(g).that(action(g)).isEqualTo(FastAction.OpenUrl("https://tubitak.gov.tr", inChrome = true))
        }
        assertThat(action("TÜBİTAK sitesini aç")).isEqualTo(FastAction.OpenUrl("https://tubitak.gov.tr"))
        assertThat(action("Chrome aç, TÜBİTAK araması yap")).isEqualTo(FastAction.WebSearch("TÜBİTAK", inChrome = true))
        assertThat(action("Chrome'da Kadıköy hava durumu ara")).isEqualTo(FastAction.WebSearch("Kadıköy hava durumu", inChrome = true))
        assertThat(action("Chrome'da belediye sitesini aç")).isEqualTo(FastAction.WebSearch("belediye", inChrome = true))
        assertThat(action("tarayıcıda hurriyet.com.tr aç")).isEqualTo(FastAction.OpenUrl("https://hurriyet.com.tr"))
        assertThat(action("Chrome'u aç")).isEqualTo(FastAction.OpenApp("chrome"))
        assertThat(action("Chrome'da yeni sekme aç")).isNull()
        assertThat(action("Chrome'da TÜBİTAK sitesini aç ve başvuru sayfasını bul")).isNull()
    }

    @Test
    fun `apostrophes in the middle never crash`() {
        for (g in listOf("WhatsApp'ta son sohbeti aç", "Ali'nin fotoğrafını aç", "a'b c aç", "' aç", "'aç", "x' y' aç", "Galeri'de dünkü resmi göster")) {
            FastPath.match(g) // hata fırlatmamalı
        }
        assertThat(action("Galeri'de dünkü resmi göster")).isNull()
    }

    @Test
    fun `calculator sentences`() {
        val calc = FastAction.Calculate("125×8", "125 × 8 = 1.000", "1000")
        for (g in listOf(
            "Hesap makinesinde 125x8 işlemini yap", "hesap makinesinde 125 çarpı 8 yap", "Hesap makinesini aç ve 125 x 8 hesapla",
            "hesap makinesinde 125*8 kaç eder", "Hesap makinesinde 125×8'i hesapla".replace("'i", ""),
        )) assertWithMessage(g).that(action(g)).isEqualTo(calc)
        assertThat(action("125x8")).isEqualTo(FastAction.Say("125 × 8 = 1.000"))
        assertThat(action("12,5 + 3 kaç eder")).isEqualTo(FastAction.Say("12,5 + 3 = 15,5"))
        assertThat(action("hesap makinesinde 10/4 yap")).isEqualTo(FastAction.Calculate("10÷4", "10 ÷ 4 = 2,5", "2.5"))
        assertThat(action("Hesap makinesini aç")).isEqualTo(FastAction.OpenApp("calculator"))
        assertThat(action("0532-123-45-67")).isNull()
        assertThat(action("hesap makinesinde maaşımı hesapla")).isNull()
    }

    @Test
    fun `note sentences`() {
        val note = FastAction.NewNote("süt, ekmek, yumurta")
        for (g in listOf(
            "Notes uygulamasına \"süt, ekmek, yumurta\" yaz", "Notes uygulamasına süt, ekmek, yumurta yaz", "Notes'a süt, ekmek, yumurta yaz",
            "notlara süt, ekmek, yumurta yaz", "notlara 'süt, ekmek, yumurta' yaz ve kaydet", "Notlar uygulamasını aç ve 'süt, ekmek, yumurta' yaz",
            "not defterine süt, ekmek, yumurta yaz, kaydet",
        )) assertWithMessage(g).that(action(g)).isEqualTo(note)
        assertThat(action("notlara gir ve süt yaz")).isNull()
        assertThat(action("notlara süt yaz ve Ahmet'e gönder")).isNull()
        assertThat(action("not ortalamamı yaz")).isNull()
        assertThat(action("Notes uygulamasını aç")).isNotNull()
    }

    @Test
    fun `android version is read from the phone`() {
        assertThat(action("Ayarlardan telefonun Android sürümünü bul")).isEqualTo(FastAction.DeviceVersion)
        assertThat(action("Android sürümüm kaç?")).isEqualTo(FastAction.DeviceVersion)
        assertThat(action("Android sürümünü güncelle")).isNull()
    }

    // ---- Takvim (22 Aralık 2026 Salı, 21:28) ----
    private val now = LocalDateTime.of(2026, 12, 22, 21, 28)
    private fun cal(goal: String, at: LocalDateTime = now) = CalendarParser.parse(goal, at)?.action

    @Test
    fun `calendar understands weekdays and dates`() {
        assertThat(cal("Takvime cuma günü saat 15'e doktor randevusu ekle")).isEqualTo(FastAction.CalendarEvent("doktor randevusu", 3, 15, 0))
        assertThat(cal("cuma 15.00 doktor randevusu takvime ekle")).isEqualTo(FastAction.CalendarEvent("doktor randevusu", 3, 15, 0))
        assertThat(cal("takvime 14:30 toplantı ekle")).isEqualTo(FastAction.CalendarEvent("toplantı", 1, 14, 30)) // 14:30 geçti
        assertThat(cal("takvime cumartesi pazar alışverişi ekle")).isEqualTo(FastAction.CalendarEvent("pazar alışverişi", 4, null, 0))
        assertThat(cal("takvime öbür gün saat 3'te doktor ekle")).isEqualTo(FastAction.CalendarEvent("doktor", 2, 15, 0))
        assertThat(cal("takvime 5 Ocak saat 10 buçukta diş hekimi ekle")).isEqualTo(FastAction.CalendarEvent("diş hekimi", 14, 10, 30))
        assertThat(cal("takvime haftaya pazartesi sabah 9'da kan tahlili ekle")).isEqualTo(FastAction.CalendarEvent("kan tahlili", 6, 9, 0))
        assertThat(cal("takvime yarın akşam 8'de akşam yemeği ekle")).isEqualTo(FastAction.CalendarEvent("akşam yemeği", 1, 20, 0))
        assertThat(cal("takvime 3 gün sonra saat on birde kontrol ekle")).isEqualTo(FastAction.CalendarEvent("kontrol", 3, 11, 0))
        assertThat(cal("takvime 31 Şubat doktor ekle")).isNull()
        assertThat(cal("takvimi aç")).isNull()
    }

    @Test
    fun `today's weekday means today only if the hour is still ahead`() {
        val morning = LocalDateTime.of(2026, 12, 22, 9, 0)
        assertThat(cal("takvime salı saat 15'te toplantı ekle", morning)).isEqualTo(FastAction.CalendarEvent("toplantı", 0, 15, 0))
        assertThat(cal("takvime salı saat 15'te toplantı ekle")).isEqualTo(FastAction.CalendarEvent("toplantı", 7, 15, 0))
        assertThat(CalendarParser.parse("takvime cuma saat 15'te doktor ekle", now)?.intentTr).contains("25 Aralık Cuma, 15:00")
    }

    @Test
    fun `unclear calendar dates are not guessed as today`() {
        for (g in listOf(
            "takvime bu hafta sonu piknik ekle", "takvime 15.01.2027 saat 10'da doktor ekle", "takvime 15/01 doktor ekle", "takvime bir hafta sonra kontrol ekle",
            "takvime ayın 15'inde fatura ekle", "takvime ayın 15'ine doktor ekle", "takvime gelecek ay 5'inde doktor ekle", "takvime önümüzdeki ayın 5'i doktor ekle",
            "takvime saat 3'e çeyrek kala doktor ekle", "takvime saat 9'u 15 geçe doktor ekle",
        )) assertThat(cal(g)).isNull()
        assertThat(cal("takvime haftaya bugün doktor ekle")).isEqualTo(FastAction.CalendarEvent("doktor", 7, null, 0))
        assertThat(cal("takvime iki gün sonra doktor ekle")).isEqualTo(FastAction.CalendarEvent("doktor", 2, null, 0))
        assertThat(cal("takvime yarın akşam yedide yemek ekle")).isEqualTo(FastAction.CalendarEvent("yemek", 1, 19, 0))
        assertThat(cal("takvime yarın gece 12'de ilaç ekle")).isEqualTo(FastAction.CalendarEvent("ilaç", 2, 0, 0))
        assertThat(cal("takvime yarın akşam on birde ilaç ekle")).isEqualTo(FastAction.CalendarEvent("ilaç", 1, 23, 0))
        assertThat(cal("takvime yarın gece on ikide ilaç ekle")).isEqualTo(FastAction.CalendarEvent("ilaç", 2, 0, 0))
        assertThat(cal("takvime salı gece 12'de yola çıkış ekle", LocalDateTime.of(2026, 12, 22, 9, 0))).isEqualTo(FastAction.CalendarEvent("yola çıkış", 1, 0, 0))
        assertThat(cal("takvime saat 10'da doktor ekle")).isEqualTo(FastAction.CalendarEvent("doktor", 1, 10, 0))
        assertThat(cal("takvime bugün saat 23'te film ekle")).isEqualTo(FastAction.CalendarEvent("film", 0, 23, 0))
    }

    @Test
    fun `calendar title keeps its day word when it belongs to the title`() {
        assertThat(cal("takvime cuma namazı ekle")).isEqualTo(FastAction.CalendarEvent("cuma namazı", 3, null, 0))
        assertThat(cal("takvime yarın sabah sporu ekle")).isEqualTo(FastAction.CalendarEvent("sabah sporu", 1, null, 0))
        assertThat(cal("takvime 15 Ocak Cuma saat 10'da doktor ekle")).isEqualTo(FastAction.CalendarEvent("doktor", 24, 10, 0))
    }

    @Test
    fun `alarms are never set at a wrong time`() {
        for (g in listOf(
            "Cuma günü saat 10'da doktora gideceğimi hatırlat", "Salı günü 3'te beni uyandır", "Haftaya 10'da randevumu hatırlat", "Her pazartesi saat 9'da ilacımı hatırlat",
            "10 dakikaya çayı hatırlat", "2 saate beni uyandır", "Her 8 saatte ilacımı hatırlat", "Günde 3 ilacımı hatırlat", "Yarın 2 ilacımı hatırlat",
        )) assertThat(action(g)).isNotInstanceOf(FastAction.SetAlarm::class.java)
        assertThat(action("10 dakika sonrasına alarm kur")).isNotInstanceOf(FastAction.WebSearch::class.java)
        assertThat(action("Gece 12'ye alarm kur")).isEqualTo(FastAction.SetAlarm(0, 0))
        assertThat(action("Gece 12 buçukta beni uyandır")).isEqualTo(FastAction.SetAlarm(0, 30))
        assertThat(action("Her gece 12'de ilacımı hatırlat")).isEqualTo(FastAction.SetAlarm(0, 0, "İlaç zamanı", daily = true))
        assertThat(action("Saat 3'te ilacımı hatırlat")).isEqualTo(FastAction.SetAlarm(15, 0, "İlaç zamanı"))
        assertThat(action("Saat 5'e alarm kur")).isEqualTo(FastAction.SetAlarm(5, 0))
        assertThat(action("Sabah 6 buçukta namaza uyandır")).isEqualTo(FastAction.SetAlarm(6, 30, "Namaza"))
        assertThat(action("555-1234")).isNull()
        assertThat(action("22-12-2026")).isNull()
    }

    @Test
    fun `capital first word is not part of the contact name`() {
        fun to(g: String) = (action(g) as? FastAction.SendMessage)?.let { it.display to it.text }
        assertThat(to("WhatsApp'tan anneme iyiyim yaz")).isEqualTo("annem" to "iyiyim")
        assertThat(to("Lütfen anneme mesaj at: iyi geceler")).isEqualTo("annem" to "iyi geceler")
        assertThat(to("Ayşe teyzeye 'iyi bayramlar' yaz")).isEqualTo("Ayşe teyze" to "iyi bayramlar")
        assertThat(action("Notlara doktora git yaz")).isNotInstanceOf(FastAction.SendMessage::class.java)
    }
}
