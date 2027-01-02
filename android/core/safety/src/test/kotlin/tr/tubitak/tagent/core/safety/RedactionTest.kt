package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** `agent-core/src/redaction.rs` testlerinin Kotlin karşılıkları + Android'e özgü vakalar. */
class RedactionTest {
    @Test
    fun `plates and labelled birth dates are hidden and come back`() {
        for (t in listOf("Araç 34 ABC 123 geldi", "06 A 1234", "35BC4567", "Doğum Tarihi: 12.03.1950", "DOĞUM TARİHİ 1950-03-12", "doğum tarihim 12 Mart 1950")) {
            val masked = Redaction.mask(t)
            assertThat(masked).containsMatch("\\[MASKELİ:(PLAKA|DOGUM)-")
            assertThat(Redaction.restore(masked)).isEqualTo(t)
        }
        for (t in listOf("16 GB 512 GB", "31 DEC 2026", "50 TL 250", "Tarih: 12.03.2026", "34 ABC 12345", "90 ABC 123")) assertThat(Redaction.mask(t)).isEqualTo(t)
    }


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
        assertThat(m).contains("[MASKELİ:EPOSTA-")
        assertThat(m).contains("[MASKELİ:IBAN]")
        assertThat(m).contains("[MASKELİ:TELEFON-")
    }

    @Test
    fun `phone with country code is masked`() {
        assertThat(Redaction.mask("Ara: +90 532 123 45 67")).matches("Ara: \\[MASKELİ:TELEFON-\\d+]")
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
        assertThat(masked).matches("Mail: \\[MASKELİ:EPOSTA-\\d+], TCKN \\[MASKELİ:TCKN]")
    }

    @Test
    fun `plain text is untouched`() {
        val text = "Alarmı yarın sabah 7'ye kur ve Wi-Fi'yi aç."
        assertThat(Redaction.mask(text)).isEqualTo(text)
    }

    @Test
    fun `landline, address, labelled name and spaced tckn are masked`() {
        for (t in listOf("0212 555 11 22", "(0312) 555 11 22", "+90 232 555 11 22", "02125551122", "0 532 123 45 67", "532 123 45 67")) {
            assertThat(Redaction.mask("Tel $t.")).matches("Tel \\[MASKELİ:TELEFON-\\d+]\\.")
        }
        for (t in listOf("Lale Mah. Karanfil Sokak No: 12 Daire 3", "Gül Caddesi No 5/7", "LALE MAHALLESİ 14. SOKAK NO:3", "Çınar Sokağı No: 9")) {
            assertThat(Redaction.mask("Adres: $t")).matches("Adres: \\[MASKELİ:ADRES-\\d+]")
        }
        assertThat(Redaction.mask("Ad Soyad: Ayşe Yılmaz")).matches("Ad Soyad: \\[MASKELİ:AD-\\d+]")
        assertThat(Redaction.mask("Sayın Ali Veli, hoş geldiniz")).matches("Sayın \\[MASKELİ:AD-\\d+], hoş geldiniz")
        assertThat(Redaction.mask("100 000 001 46")).isEqualTo("[MASKELİ:TCKN]")
        for (t in listOf("Toplantı 3. katta, no 5", "Sipariş 0212 no", "Kargo 12345678901234567890", "Sayın müşterimiz")) {
            assertThat(Redaction.mask(t)).isEqualTo(t)
        }
    }

    @Test
    fun `only personal tags are put back, never id, card or password`() {
        val masked = Redaction.mask("Tel 0532 123 45 67, TCKN 10000000146")
        val tag = Regex("\\[MASKELİ:TELEFON-\\d+]").find(masked)!!.value
        assertThat(Redaction.restore("Numaram $tag")).isEqualTo("Numaram 0532 123 45 67")
        assertThat(Redaction.restore(masked)).contains("[MASKELİ:TCKN]")
        assertThat(Redaction.restore("[MASKELİ:TELEFON-99999]")).isEqualTo("[MASKELİ:TELEFON-99999]")
    }

    @Test
    fun `prices and parcel numbers are not personal`() {
        val twelve = "411111111111"
        val last = (0..9).first { Redaction.luhnCheck("$twelve$it") }
        for (t in listOf("Kargo $twelve $last adet", "25 KG 150 TL", "40 AD 250₺")) {
            assertThat(Redaction.mask(t)).isEqualTo(t)
            assertThat(Redaction.maskWithReport(t).second).isEmpty()
        }
        for (t in listOf("34 ABC 123 TLF", "Kart 4111 1111 1111 1111", "Kart 411111111111 1111")) {
            assertThat(Redaction.mask(t)).contains("[MASKELİ")
        }
    }
}
