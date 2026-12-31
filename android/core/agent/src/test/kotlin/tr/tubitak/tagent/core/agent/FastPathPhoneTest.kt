package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction

class FastPathPhoneTest {
    private fun a(goal: String) = FastPath.match(goal)?.action

    @Test
    fun `contacts are recognised in several word orders`() {
        val want = FastAction.AddContact("Zeynep Kaya", "02120000099")
        for (g in listOf(
            "Rehbere Zeynep Kaya adıyla 0212 000 00 99 numarasını kaydet",
            "Rehbere Zeynep Kaya adiyla 02120000099 numarasini kaydet",
            "02120000099 numarasını Zeynep Kaya olarak rehbere ekle",
            "Zeynep Kaya'yı rehbere ekle, numarası 0212 000 00 99",
            "Rehbere 'Zeynep Kaya' ismiyle 02120000099 numarasını ekler misin?",
        )) assertWithMessage(g).that(a(g)).isEqualTo(want)
        for (g in listOf(
            "Rehberden Zeynep Kaya 02120000099 sil", "Rehbere Zeynep Kaya ekle", "Rehbere Zeynep 02120000099 ekle ve ara",
            "Zeynep Kaya'nın numarasını 02120000099 yap",
        )) assertWithMessage(g).that(a(g)).isNotInstanceOf(FastAction.AddContact::class.java)
    }

    @Test
    fun `alarms are turned off or moved, never guessed`() {
        assertThat(a("06:45 alarmını kapat")).isEqualTo(FastAction.ChangeAlarm(6, 45))
        assertThat(a("Saat uygulamasinda 06:45 alarmini iptal et")).isEqualTo(FastAction.ChangeAlarm(6, 45))
        assertThat(a("06:45 alarmını 7:15 yap")).isEqualTo(FastAction.ChangeAlarm(6, 45, 7 to 15))
        assertThat(a("Saat 6 alarmını 7 buçuğa al")).isEqualTo(FastAction.ChangeAlarm(6, 0, 7 to 30))
        assertThat(a("Akşam 8 alarmını 9 yap")).isEqualTo(FastAction.ChangeAlarm(20, 0, 21 to 0))
        for (g in listOf("Tüm alarmları kapat", "06:45 alarmını sil", "Alarmı kapat", "06:45 alarmını pazartesi 7:15 yap", "06:45 alarmını 06:45 yap")) {
            assertWithMessage(g).that(a(g)).isNotInstanceOf(FastAction.ChangeAlarm::class.java)
        }
        // Eski komut bozulmadı.
        assertThat(a("Saat 7'ye alarm kur")).isEqualTo(FastAction.SetAlarm(7, 0))
    }

    @Test
    fun `an app permission is named exactly`() {
        assertThat(a("Haritalar uygulamasının kamera iznini kapat")).isEqualTo(FastAction.RevokePermission(listOf("haritalar"), PhonePermission.Camera))
        assertThat(a("Ayarlardan YouTube'un bildirim iznini kaldır")).isEqualTo(FastAction.RevokePermission(listOf("youtube"), PhonePermission.Notifications))
        assertThat(a("Kamera iznini kapat")).isNull()
        assertThat(a("Firefox tarayıcısının kamera iznini aç")).isNull()
    }

    @Test
    fun `only one named file in a known folder is deleted`() {
        assertThat(a("İndirilenler klasöründeki fatura.pdf dosyasını sil")).isEqualTo(FastAction.DeleteFile("fatura.pdf", PhoneFolder.Download))
        assertThat(a("Belgeler klasöründen \"Eski liste.docx\" dosyasını sil")).isEqualTo(FastAction.DeleteFile("Eski liste.docx", PhoneFolder.Documents))
        for (g in listOf(
            "fatura.pdf dosyasını sil", "İndirilenler klasöründeki her şeyi sil", "İndirilenler klasöründeki a.pdf ve b.pdf dosyalarını sil",
            "İndirilenler klasöründeki fatura.pdf dışındaki dosyaları sil", "İndirilenler klasöründeki fatura.pdf dosyasını aç",
        )) assertWithMessage(g).that(a(g)).isNotInstanceOf(FastAction.DeleteFile::class.java)
    }
}
