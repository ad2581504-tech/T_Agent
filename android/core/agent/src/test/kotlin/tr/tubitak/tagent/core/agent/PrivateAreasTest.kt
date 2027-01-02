package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PrivateAreasTest {
    /** A-20: yazısı maskelenen öğe ve parola alanı görüntüde de karartılır. */
    @Test
    fun `masked texts and password fields are hidden in the screenshot`() {
        val elements = listOf(
            UiElement(1, "Metin", "Merhaba"),
            UiElement(2, "Yazı alanı", PrivateAreas.PASSWORD, editable = true),
            UiElement(3, "Metin", "ornek.kisi@example.com"),
            UiElement(4, "Yazı alanı", "", hint = "TR00 0000 0000 0000 0000 0000 00", editable = true),
        )
        assertThat(PrivateAreas.of(elements).map { it.id }).containsAtLeast(2, 3)
        assertThat(PrivateAreas.of(elements).map { it.id }).doesNotContain(1)
    }

    /** A-02: çubuk sürüklenirken uçlar taşmaz, dikey çubukta yukarısı daha parlaktır. */
    @Test
    fun `slider is dragged along its longer side`() {
        val flat = SliderDrag.line(100, 400, 1100, 500, now = 0.5f, target = 1f)
        assertThat(listOf(flat.x1, flat.y1, flat.x2, flat.y2)).containsExactly(600f, 450f, 1080f, 450f).inOrder()
        val tall = SliderDrag.line(100, 400, 200, 1400, now = 0.5f, target = 0.75f)
        assertThat(tall.x1).isEqualTo(tall.x2)
        assertThat(tall.y2).isLessThan(tall.y1)
    }
}
