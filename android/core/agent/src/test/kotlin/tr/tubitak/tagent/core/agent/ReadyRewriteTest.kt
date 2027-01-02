package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.model.AgentEvent

class ReadyRewriteTest {
    private fun rewrite(goal: String, text: String) = ReadyRewrite.command(goal, text)?.action

    @Test
    fun `user example becomes a message to Ahmet`() {
        val goal = "ben yarın işe gideceğim diye yaz ahmete"
        val a = rewrite(goal, "Ahmet'e \"Ben yarın işe gideceğim\" yaz") as FastAction.SendMessage
        assertThat(a.display).isEqualTo("Ahmet")
        assertThat(a.text).isEqualTo("Ben yarın işe gideceğim")
        assertThat(a.app).isNotEqualTo(MessageApp.WhatsApp)
    }

    @Test
    fun `free sentences in the known kinds are accepted`() {
        listOf(
            "ayşeyi bi arasana ya" to "Ayşe'yi ara",
            "whatsapptan geç kalacağım diye söyle mehmete" to "WhatsApp'tan Mehmet'e \"geç kalacağım\" yaz",
            "beni yarım saat sonra uyar" to "30 dakikalık zamanlayıcı kur",
            "burası çok karanlık biraz ışık lazım" to "feneri aç",
            "telefonda daha kaç gigabayt yer kalmış acaba" to "ne kadar boş yerim var",
            "müziğin sesi yarı yarıya olsun" to "sesi %50 yap",
        ).forEach { (goal, text) -> assertWithMessage("$goal -> $text").that(rewrite(goal, text)).isNotNull() }
    }

    @Test
    fun `invented or lost content is refused`() {
        listOf(
            "ben yarın işe gideceğim diye yaz ahmete" to "Mehmet'e \"ben yarın işe gideceğim\" yaz",
            "ben yarın işe gideceğim diye yaz ahmete" to "Ahmet'e \"yarın hastaneye gideceğim\" yaz",
            "ben yarın işe gitmeyeceğim diye yaz ahmete" to "Ahmet'e \"ben yarın işe gideceğim\" yaz",
            "yarın gelmem mümkün değil diye yaz ahmete" to "Ahmet'e \"yarın gelmem mümkün\" yaz",
            "feneri yak ve annemi ara" to "Annemi ara",
            "ışığı yak sonra kapat" to "feneri aç",
            "chrome uygulamasını açıp habere bak" to "Chrome'u aç",
            "ahmetin numarasını rehberden kaldır" to "Ahmet'i rehberden sil",
            "telefonu ayarla" to "bir şeyler yap",
        ).forEach { (goal, text) -> assertWithMessage("$goal -> $text").that(rewrite(goal, text)).isNull() }
    }

    @Test
    fun `new ready commands`() {
        fun action(s: String) = FastPath.match(s)?.action
        assertThat(action("Sesi yüzde 50 yap")).isEqualTo(FastAction.VolumeLevel(50))
        assertThat(action("sesi %30'a getir")).isEqualTo(FastAction.VolumeLevel(30))
        assertThat(action("Ne kadar boş yerim var?")).isEqualTo(FastAction.PhoneInfo(FastAction.InfoKind.Storage))
        assertThat(action("Sıradaki alarmım kaçta?")).isEqualTo(FastAction.PhoneInfo(FastAction.InfoKind.NextAlarm))
        assertThat(action("İnternetim var mı?")).isEqualTo(FastAction.PhoneInfo(FastAction.InfoKind.Network))
        listOf("sesi yüzde 150 yap", "buzdolabında ne kadar yer var", "internette ne var", "alarm kur", "internet geçmişim var mı")
            .forEach { assertWithMessage(it).that(action(it)).let { s -> s.isNotInstanceOf(FastAction.PhoneInfo::class.java); s.isNotInstanceOf(FastAction.VolumeLevel::class.java) } }
    }

    @Test
    fun `rewritten command runs once and says who decided`() = runTest {
        val done = mutableListOf<FastAction>()
        val s = FastPathAgentSession({ done += it; FastOutcome(true) }, ScriptedAgentSession())
        s.start("burası çok karanlık") // yapay zekâya gider
        val events = s.runRewritten("burası çok karanlık", "feneri aç")!!.toList()
        assertThat(done).containsExactly(FastAction.Torch(true))
        assertThat(events.filterIsInstance<AgentEvent.Notice>().map { it.messageTr }.none { "modele sormadan" in it }).isTrue()
        assertThat((events.last() as AgentEvent.Finished).result.summaryTr).doesNotContain("modele sorulmadı")
        assertThat(s.runRewritten("burası çok karanlık", "feneri aç")).isNull()
    }

    @Test
    fun `a goal already tried as a ready command is not rewritten`() {
        val s = FastPathAgentSession({ FastOutcome(true) }, ScriptedAgentSession())
        s.start("feneri aç")
        val again: Flow<AgentEvent>? = s.runRewritten("feneri aç", "feneri aç")
        assertThat(again).isNull()
    }

    @Test
    fun `ready list is offered only on the first turn and its examples pass the checks`() {
        assertThat(Prompts.plannerUser("g", emptyList(), "", null)).contains("hazir")
        assertThat(Prompts.plannerUser("g", listOf("WhatsApp açıldı"), "", null)).doesNotContain("hazir")
        assertThat(rewrite("ekmek alıver diye ali beye haber et", "Ali Bey adlı kişiye “ekmek alıver” yaz")).isInstanceOf(FastAction.SendMessage::class.java)
        assertThat(rewrite("çayı 5 dakika sonra hatırlat", "5 dakikalık zamanlayıcı kur")).isInstanceOf(FastAction.SetTimer::class.java)
        "feneri kapat|sesi kıs|parlaklığı artır|Wi-Fi'yi aç|müziği durdur|fotoğraf çek|pil durumu|06:45'e alarm kur|10 dakikalık zamanlayıcı kur".split('|')
            .forEach { assertWithMessage(it).that(rewrite("bir şey", it)).isNotNull() }
    }

    @Test
    fun `model slips in form are repaired, the app comes from the user sentence`() {
        val goal = "ben yarın işe gideceğim diye yaz ahmete"
        listOf("ahmete “ben yarın işe gideceğim” yaz", "Ahmet'e “yarın işe gideceğim” yaz", "WhatsApp'tan Ahmet'e “ben yarın işe gideceğim” yaz").forEach {
            val a = rewrite(goal, it) as FastAction.SendMessage
            assertThat(a.display).isEqualTo("Ahmet")
            assertThat(a.app).isEqualTo(MessageApp.Sms)
        }
        val w = rewrite("whatsapptan geldim diye yaz ayşeye", "Ayşeye “geldim” yaz") as FastAction.SendMessage
        assertThat(w.app).isEqualTo(MessageApp.WhatsApp)
        assertThat(w.display).isEqualTo("Ayşe")
    }
}
