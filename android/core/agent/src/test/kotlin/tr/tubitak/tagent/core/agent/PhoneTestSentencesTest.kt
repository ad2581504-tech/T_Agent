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
        assertThat(cal("takvime 14:30 toplantı ekle")).isEqualTo(FastAction.CalendarEvent("toplantı", 0, 14, 30))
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
}
