package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** `agent-core/src/redaction.rs` testlerinin Kotlin karşılıkları + Android'e özgü vakalar. */
class RedactionTest {

    @Test
    fun `tckn checksum validates a known test number`() {
        assertThat(Redaction.isValidTckn("10000000146")).isTrue()
        assertThat(Redaction.isValidTckn("10000000147")).isFalse()
        assertThat(Redaction.isValidTckn("00000000146")).isFalse()
    }

    @Test
    fun `only valid tckn is masked`() {
        val masked = Redaction.mask("TCKN 10000000146 kişiye ait")
        assertThat(masked).contains("[MASKELİ:TCKN]")
        assertThat(masked).doesNotContain("10000000146")
        // Geçersiz 11 haneli sayı maskelenmez (yanlış pozitif önlenir).
        assertThat(Redaction.mask("sipariş 12345678901")).contains("12345678901")
    }

    @Test
    fun `email iban and phone are masked`() {
        val m = Redaction.mask("a.b@example.com TR330006100519786457841323 532 123 45 67")
        assertThat(m).contains("[MASKELİ:EPOSTA]")
        assertThat(m).contains("[MASKELİ:IBAN]")
        assertThat(m).contains("[MASKELİ:TELEFON]")
    }

    @Test
    fun `phone with country code is masked`() {
        assertThat(Redaction.mask("Ara: +90 532 123 45 67")).isEqualTo("Ara: [MASKELİ:TELEFON]")
    }

    @Test
    fun `api keys are masked`() {
        val m = Redaction.mask("anahtar nvapi-XXXXXXXXXXXXXXXXXXXXXXXX-ÖRNEK")
        assertThat(m).contains("[MASKELİ:API_ANAHTARI]")
        assertThat(m).doesNotContain("nvapi-XXXXXX")
    }

    @Test
    fun `password pairs keep the key name`() {
        assertThat(Redaction.mask("şifre: gizli123")).isEqualTo("şifre=[MASKELİ]")
    }

    @Test
    fun `turkish letters count as part of the word`() {
        assertThat(Redaction.mask("Şifre=gizli123")).isEqualTo("Şifre=[MASKELİ]")
        assertThat(Redaction.mask("şTR330006100519786457841323")).contains("TR330006100519786457841323")
        assertThat(Redaction.mask("TR330006100519786457841323ş")).contains("TR330006100519786457841323")
    }

    @Test
    fun `luhn check`() {
        assertThat(Redaction.luhnCheck("4111111111111111")).isTrue()
        assertThat(Redaction.luhnCheck("4111111111111112")).isFalse()
    }

    @Test
    fun `valid card with spaces is masked, invalid number is kept`() {
        assertThat(Redaction.mask("Kart 4111 1111 1111 1111")).isEqualTo("Kart [MASKELİ:KART]")
        assertThat(Redaction.mask("Kod 4111 1111 1111 1112")).contains("4111 1111 1111 1112")
    }

    @Test
    fun `report lists found kinds`() {
        val (masked, kinds) = Redaction.maskWithReport("Mail: a@b.co, TCKN 10000000146")
        assertThat(kinds).containsExactly("email", "tckn")
        assertThat(masked).isEqualTo("Mail: [MASKELİ:EPOSTA], TCKN [MASKELİ:TCKN]")
    }

    @Test
    fun `plain text is untouched`() {
        val text = "Alarmı yarın sabah 7'ye kur ve Wi-Fi'yi aç."
        assertThat(Redaction.mask(text)).isEqualTo(text)
    }
}
