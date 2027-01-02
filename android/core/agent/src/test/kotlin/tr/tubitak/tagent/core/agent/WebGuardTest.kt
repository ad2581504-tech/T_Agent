package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.RiskLevel
import tr.tubitak.tagent.core.safety.SensitiveApps

class WebGuardTest {
    private val chrome = "com.android.chrome"
    private fun button(name: String, id: String? = null) = UiElement(1, "Düğme", name, clickable = true, viewId = id)
    private fun risk(e: UiElement?, pkg: String = chrome) = Risk.classify(Action.Tap(if (e == null) null else "1", 5.0, 5.0), e, pkg, if (e == null) "kutu" else "")

    @Test
    fun `page buttons whose name does not tell what they do are asked`() {
        for (n in listOf("Devam et", "Hemen al", "Bitir", "49,99 TL", "Hesabı kapat", "", "Korumayı aç", "Bağlan", "Tamam", "Ben robot değilim")) assertThat(risk(button(n))).isEqualTo(RiskLevel.High)
        for (n in listOf("Geri", "Menüyü aç", "Sonraki", "Daha fazla")) assertThat(risk(button(n))).isEqualTo(RiskLevel.Low)
        assertThat(risk(null)).isEqualTo(RiskLevel.High)
        // Bağlantı, tarayıcının kendi düğmesi, yazı alanı ve başka uygulamalar eskisi gibi kalır.
        assertThat(risk(button("Bugünün haberi").copy(plainClickable = true))).isEqualTo(RiskLevel.Low)
        assertThat(risk(button("Yer işaretleri", "$chrome:id/bookmark"))).isEqualTo(RiskLevel.Low)
        assertThat(risk(button("", null).copy(role = "Yazı alanı", editable = true))).isNotEqualTo(RiskLevel.High)
        assertThat(risk(button("Devam et"), "com.ornek")).isEqualTo(RiskLevel.Low)
    }

    @Test
    fun `an unknown money app is recognised by its buttons`() {
        assertThat(SensitiveApps.looksLikeMoneyScreen(listOf("Bakiyeyi göster", "Para gönder"))).isTrue()
        assertThat(SensitiveApps.looksLikeMoneyScreen(listOf("IBAN ile gönder", "Hesaplarım", "Ayarlar"))).isTrue()
        for (l in listOf(listOf("Bakiye yükle", "Ayarlar"), listOf("Hesap 1.250,00 TL EFT geldi, bakiyeniz 3.400,00 TL. Bankanız"), listOf("Defter", "Leftovers"), emptyList()))
            assertThat(SensitiveApps.looksLikeMoneyScreen(l)).isFalse()
    }

    @Test
    fun `bank sites are recognised by their address`() {
        for (h in listOf("www.isbank.com.tr", "sube.garantibbva.com.tr", "enpara.com", "www.ziraatbank.com.tr")) assertThat(SensitiveApps.isSensitiveSite(h)).isTrue()
        for (h in listOf("www.trt.net.tr", "embankment.org", "notenpara.com", null)) assertThat(SensitiveApps.isSensitiveSite(h)).isFalse()
        fun page(text: String) = ScreenObservation(chrome, "Chrome", listOf(UiElement(1, "Yazı alanı", text, editable = true, viewId = "$chrome:id/url_bar")), 720, 1600)
        assertThat(WebGuard.host(page("isbank.com.tr/bireysel"))).isEqualTo("isbank.com.tr")
        assertThat(WebGuard.host(page("https://www.akbank.com"))).isEqualTo("www.akbank.com")
        assertThat(WebGuard.host(page("hava durumu"))).isNull()
    }
}
