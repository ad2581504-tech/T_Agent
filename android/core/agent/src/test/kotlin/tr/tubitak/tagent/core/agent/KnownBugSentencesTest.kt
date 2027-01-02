package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction

/** Bilinen hatalar: A-03 (ekran zaman aşımı), A-04 (boş alan), A-18 (bilinmeyen site), A-19 (tarih, kronometre). */
class KnownBugSentencesTest {
    private fun a(goal: String) = FastPath.match(goal)?.action
    private fun check(want: FastAction, yes: List<String>, no: List<String>) {
        for (g in yes) assertWithMessage(g).that(a(g)).isEqualTo(want)
        for (g in no) assertWithMessage(g).that(a(g)).isNotEqualTo(want)
    }

    @Test
    fun `screen timeout sentences`() {
        check(
            FastAction.ScreenTimeout(300),
            listOf("Ekran 5 dakika sonra kapansın", "Ekran beş dakika sonra kendiliğinden kapansın", "Ekran zaman aşımını 5 dakika yap", "Ekranın kapanma süresini 5 dakika olarak ayarla"),
            emptyList(),
        )
        assertThat(a("Ekran 30 saniye sonra sönsün")).isEqualTo(FastAction.ScreenTimeout(30))
        for (g in listOf("5 dakika sonra ekranı kapat", "Ekran kapansın", "5 dakika sonra müzik kapansın", "Ekran 5 dakika sonra kapansın ve alarm kur", "5 dakika sonra ekran görüntüsü al")) {
            assertWithMessage(g).that(a(g)).isNotInstanceOf(FastAction.ScreenTimeout::class.java)
        }
    }

    @Test
    fun `free space is read from the phone`() {
        check(
            FastAction.PhoneInfo(FastAction.InfoKind.Storage),
            listOf("Telefonda ne kadar yer var", "Depolamam doldu mu", "Telefonumun hafızası ne kadar dolu", "Telefonda kaç GB boş alan kaldı", "Depolama durumu", "Hafızamda ne kadar yer kaldı", "Ne kadar boş yerim var"),
            listOf("yer imi ekle", "buraya yakın yerler", "ne kadar yer kapladı bu uygulama", "hafıza kartı fiyatı ne kadar", "boş yer var mı otoparkta", "Hafıza oyunu aç", "telefonda yer var"),
        )
        for (g in listOf("Depolama ayarlarını aç", "Depolama sayfasını aç")) assertWithMessage(g).that(a(g)).isEqualTo(FastAction.OpenApp("settings:storage"))
    }

    @Test
    fun `date questions in other words`() {
        check(
            FastAction.TellTime(date = true),
            listOf("Bugünkü tarih", "Hangi gündeyiz", "Ayın kaçındayız", "Hangi yıldayız", "Bugünkü tarihi söyler misin", "Bugün günlerden ne", "Hangi aydayız"),
            listOf("yarınki toplantının tarihi ne", "bugünkü toplantı ne zaman", "maç hangi gün", "doğum günü ne zaman", "bugün ne pişirsem", "fatura tarihi ne", "ne söyle"),
        )
    }

    @Test
    fun `an unknown site is searched, never guessed, and that is said`() {
        val c = FastPath.match("trt haber sitesini aç")!!
        assertThat(c.action).isEqualTo(FastAction.WebSearch("trt haber"))
        assertThat(c.summaryTr).contains("adresini bilmiyorum")
        assertThat(FastPath.match("Google'da kahve tarifi ara")!!.summaryTr).doesNotContain("bilmiyorum")
    }

    @Test
    fun `hundredths on a stopwatch are not read as seconds`() {
        fun seen(pkg: String, text: String) = Prompts.describeScreen(ScreenObservation(pkg, "Saat", listOf(UiElement(1, "Metin", text)), 1080, 2400), privacy = false)
        assertThat(seen("com.android.deskclock", "02:15,37")).contains("2 dakika 15 saniye 37 salise")
        assertThat(seen("com.android.deskclock", "07:00")).doesNotContain("salise")
        assertThat(seen("com.example.notes", "02:15,37")).doesNotContain("salise")
    }
}
