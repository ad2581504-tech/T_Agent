package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision

class MessagingTest {

    @After fun unlock() { MessageGuard.lock = null }

    private fun msg(goal: String) = FastPath.match(goal)?.action as? FastAction.SendMessage

    // ---- Cümleyi anlama ----

    @Test
    fun `whatsapp with quotes, colon and plain text`() {
        val expected = FastAction.SendMessage(MessageApp.WhatsApp, "Aziz", listOf("Aziz"), "bu bir test mesajıdır")
        assertThat(msg("Aziz'e WhatsApp'tan 'bu bir test mesajıdır' yaz")).isEqualTo(expected)
        assertThat(msg("Aziz'e WhatsApp'tan \"bu bir test mesajıdır\" mesajını gönder")).isEqualTo(expected)
        assertThat(msg("Aziz'e WhatsApp'tan bu bir test mesajıdır yaz")).isEqualTo(expected)
        assertThat(msg("Aziz'e whatsapptan bu bir test mesajıdır diye mesaj at")).isEqualTo(expected)
        assertThat(msg("WhatsApp'tan Aziz'e yaz: bu bir test mesajıdır")).isEqualTo(expected)
        assertThat(msg("Aziz'e WhatsApp mesajı gönder: bu bir test mesajıdır")).isEqualTo(expected)
        assertThat(msg("lütfen Aziz'e WhatsApp'tan 'bu bir test mesajıdır' yazar mısın")).isEqualTo(expected)
        assertThat(msg("Aziz’e WhatsApp’tan ‘bu bir test mesajıdır’ yaz")).isEqualTo(expected)
    }

    @Test
    fun `everyday phrasings without apostrophes or capitals`() {
        val wa = msg("Whatsapptan aziz adlı kişiye uygulama çalıştı yaz")!!
        assertThat(wa.app).isEqualTo(MessageApp.WhatsApp)
        assertThat(wa.display).isEqualTo("Aziz")
        assertThat(wa.text).isEqualTo("uygulama çalıştı")
        assertThat(msg("whatsapptan Aziz isimli kişiye 'bu bir test mesajıdır' gönder")?.text).isEqualTo("bu bir test mesajıdır")
        assertThat(msg("Ayşe Yılmaz adlı kişiye SMS at: geliyorum")?.display).isEqualTo("Ayşe Yılmaz")
        assertThat(msg("aziz'e whatsapptan bu bir test mesajıdır yaz")?.display).isEqualTo("Aziz")
        val bare = msg("whatsapptan azize bu bir test mesajıdır yaz")!!
        assertThat(bare.candidates).containsAtLeast("Aziz", "Azize")
        assertThat(bare.text).isEqualTo("bu bir test mesajıdır")
        assertThat(msg("aziz adlı kişiye mesaj at")).isNull()
    }

    @Test
    fun `sms by default, with relations and names`() {
        assertThat(msg("Aziz'e SMS at: bu bir test mesajıdır")?.app).isEqualTo(MessageApp.Sms)
        assertThat(msg("Aziz'e 'bu bir test mesajıdır' diye mesaj gönder")?.app).isEqualTo(MessageApp.Sms)
        assertThat(msg("Aziz'e bu bir test mesajıdır mesajını yolla")?.text).isEqualTo("bu bir test mesajıdır")
        val mom = msg("anneme mesaj at: eve geldim")!!
        assertThat(mom.display).isEqualTo("annem")
        assertThat(mom.candidates).containsAtLeast("annem", "anne", "annecim")
        assertThat(mom.text).isEqualTo("eve geldim")
        assertThat(msg("kızıma WhatsApp'tan geliyorum yaz")?.display).isEqualTo("kızım")
        assertThat(msg("Ayşe teyzeye 'iyi bayramlar' yaz")?.display).isEqualTo("Ayşe teyze")
        assertThat(msg("Ali'ye 'Saat 7:30'da oradayım.' yaz")?.text).isEqualTo("Saat 7:30'da oradayım.")
        assertThat(msg("Ahmet'e \"Geliyorum\" mesajı gönder")?.text).isEqualTo("Geliyorum")
    }

    @Test
    fun `unclear or compound sentences go to the model`() {
        for (goal in listOf(
            "Aziz'e mesaj at",
            
            "Aziz'e mesaj at ve Ali'yi ara",
            "Mesajlar uygulamasında açık olan konuşmaya Yarın geliyorum yaz ve gönder",
            "Aziz'e 'merhaba' yaz, Ali'ye 'selam' yaz",
            "Not Defteri'ne 'süt al' yaz",
            "Google'a 'hava durumu' yaz",
            "'merhaba' yaz",
            "WhatsApp'ı aç",
            "Aziz'e WhatsApp'tan yaz",
            "not defterini aç ve Ahmet'e mesaj at",
        )) {
            assertThat(msg(goal)).isNull()
        }
        // Not alma hâlâ çalışır.
        assertThat(FastPath.match("Not Defteri'ne 'süt al' yaz")?.action).isInstanceOf(FastAction.NewNote::class.java)
    }

    @Test
    fun `whatsapp numbers become international`() {
        assertThat(MessageText.whatsAppNumber("0532 123 45 67")).isEqualTo("905321234567")
        assertThat(MessageText.whatsAppNumber("532 123 4567")).isEqualTo("905321234567")
        assertThat(MessageText.whatsAppNumber("+90 (532) 123-45-67")).isEqualTo("905321234567")
        assertThat(MessageText.whatsAppNumber("0049 151 1234567")).isEqualTo("491511234567")
        assertThat(MessageText.whatsAppNumber("abc")).isNull()
    }

    @Test
    fun `send button is found by id, then by label, never the microphone`() {
        val els = listOf(
            UiElement(1, "Yazı alanı", "merhaba", editable = true),
            UiElement(2, "Düğme", "", hint = "Sesli mesaj", clickable = true, viewId = "com.whatsapp:id/voice_note_btn"),
            UiElement(3, "Düğme", "", hint = "Gönder", clickable = true, viewId = "com.whatsapp:id/send"),
        )
        assertThat(SendButtonFinder.find(els)?.id).isEqualTo(3)
        val google = listOf(
            UiElement(1, "Yazı alanı", "merhaba", editable = true),
            UiElement(2, "Düğme", "", hint = "Ek ekle", clickable = true),
            UiElement(4, "Düğme", "", hint = "SMS gönder", clickable = true, bottom = 2300, right = 1060),
        )
        assertThat(SendButtonFinder.find(google)?.id).isEqualTo(4)
        val english = listOf(UiElement(5, "Düğme", "", hint = "Send SMS", clickable = true))
        assertThat(SendButtonFinder.find(english)?.id).isEqualTo(5)
        val onlyMic = listOf(UiElement(6, "Düğme", "", hint = "Sesli mesaj gönder", clickable = true))
        assertThat(SendButtonFinder.find(onlyMic)).isNull()
    }

    @Test
    fun `test lock allows only the given person and text`() {
        MessageGuard.lock = MessageGuard.Lock("Aziz", "bu bir test mesajıdır")
        assertThat(MessageGuard.check("Aziz", "bu bir test mesajıdır")).isNull()
        assertThat(MessageGuard.check("Aziz Yılmaz", "Bu bir test mesajıdır")).isNull()
        assertThat(MessageGuard.check("Ali", "bu bir test mesajıdır")).isNotNull()
        assertThat(MessageGuard.check("Aziz", "merhaba")).isNotNull()
        MessageGuard.lock = null
        assertThat(MessageGuard.check("Ali", "merhaba")).isNull()
    }

    // ---- Akış ----

    private class FakePort(var lookup: ContactLookup = ContactLookup.Found("Aziz", "0532 123 45 67")) : MessagingPort {
        val opened = mutableListOf<Triple<MessageApp, String, String>>()
        var onOpen: () -> Unit = {}
        override suspend fun findContact(candidates: List<String>) = lookup
        override suspend fun openChat(app: MessageApp, number: String, text: String): FastOutcome {
            opened += Triple(app, number, text)
            onOpen()
            return FastOutcome(true)
        }
    }

    /** Sahte WhatsApp: açılınca metin yazı alanında; Gönder'e basılınca balon olur. */
    private class FakePhone(private val text: String) : DeviceController {
        var screen: List<UiElement> = listOf(UiElement(1, "Metin", "T-Agent"))
        var pkg = "tr.tubitak.tagent"
        var sendWorks = true
        var onTap: () -> Unit = {}
        val performed = mutableListOf<Action>()
        override val isReady = true
        override val ownPackageName = "tr.tubitak.tagent"
        fun openChat(old: Boolean = false) {
            pkg = "com.whatsapp"
            screen = buildList {
                if (old) add(UiElement(10, "Metin", text))
                add(UiElement(1, "Yazı alanı", text, editable = true))
                add(UiElement(2, "Düğme", "", hint = "Gönder", clickable = true, viewId = "com.whatsapp:id/send"))
            }
        }
        override suspend fun observe(includeScreenshot: Boolean) = ScreenObservation(pkg, "WhatsApp", screen, 1080, 2400)
        override suspend fun perform(action: Action): ActionOutcome {
            performed += action
            if (action is Action.Tap) onTap()
            if (action is Action.Tap && action.elementId == "2" && sendWorks) {
                screen = screen.filter { !it.editable && it.id != 2 } + listOf(
                    UiElement(11, "Metin", text),
                    UiElement(1, "Yazı alanı", "", hint = "Mesaj", editable = true),
                    UiElement(3, "Düğme", "", hint = "Sesli mesaj", clickable = true),
                )
            }
            return ActionOutcome(true)
        }
    }

    private val cmd = FastAction.SendMessage(MessageApp.WhatsApp, "Aziz", listOf("Aziz"), "bu bir test mesajıdır")

    @Test
    fun `asks before sending, presses send, verifies the bubble`() = runTest {
        val phone = FakePhone(cmd.text)
        val port = FakePort().apply { onOpen = { phone.openChat(old = true) } }
        val flow = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10)
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            flow.run(cmd, KillSwitch()).collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) {
                    assertThat(phone.performed.filterIsInstance<Action.Tap>()).isEmpty()
                    assertThat(e.request.detailTr).contains("bu bir test mesajıdır")
                    flow.resolveConsent(e.request.id, ConsentDecision.Approve)
                }
            }
        }
        job.join()
        assertThat(port.opened.single()).isEqualTo(Triple(MessageApp.WhatsApp, "0532 123 45 67", "bu bir test mesajıdır"))
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "2"))
        val done = events.last() as AgentEvent.Finished
        assertThat(done.state).isEqualTo(AgentState.Done)
        assertThat(done.result.verified).isTrue()
    }

    @Test
    fun `saying no sends nothing`() = runTest {
        val phone = FakePhone(cmd.text)
        val port = FakePort().apply { onOpen = { phone.openChat() } }
        val flow = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10)
        val events = mutableListOf<AgentEvent>()
        launch {
            flow.run(cmd, KillSwitch()).collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) flow.resolveConsent(e.request.id, ConsentDecision.Deny)
            }
        }.join()
        assertThat(phone.performed).isEmpty()
        assertThat((events.last() as AgentEvent.Finished).state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `test lock stops before opening anything`() = runTest {
        MessageGuard.lock = MessageGuard.Lock("Aziz", "bu bir test mesajıdır")
        val phone = FakePhone("merhaba")
        val port = FakePort(ContactLookup.Found("Ali", "05320000000"))
        val events = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10)
            .run(cmd.copy(display = "Ali", candidates = listOf("Ali"), text = "merhaba"), KillSwitch()).toList()
        assertThat(port.opened).isEmpty()
        assertThat(phone.performed).isEmpty()
        assertThat((events.last() as AgentEvent.Finished).result.summaryTr).contains("Test kilidi")
    }

    @Test
    fun `several matching contacts or none stop with a clear message`() = runTest {
        val phone = FakePhone(cmd.text)
        val many = MessageFlow(FakePort(ContactLookup.Many(listOf("Aziz Yılmaz", "Aziz Demir"))), phone, clock = { testScheduler.currentTime }, pollMs = 10)
            .run(cmd, KillSwitch()).toList().last() as AgentEvent.Finished
        assertThat(many.result.summaryTr).contains("Aziz Demir")
        val none = MessageFlow(FakePort(ContactLookup.NoPermission), phone, clock = { testScheduler.currentTime }, pollMs = 10)
            .run(cmd, KillSwitch()).toList().last() as AgentEvent.Finished
        assertThat(none.result.needsPermission).isEqualTo("contacts")
        assertThat(phone.performed).isEmpty()
    }

    @Test
    fun `send that does not go through is reported as failed`() = runTest {
        val phone = FakePhone(cmd.text).apply { sendWorks = false }
        val port = FakePort().apply { onOpen = { phone.openChat() } }
        val flow = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10)
        val events = mutableListOf<AgentEvent>()
        launch {
            flow.run(cmd, KillSwitch()).collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) flow.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }.join()
        val done = events.last() as AgentEvent.Finished
        assertThat(done.state).isEqualTo(AgentState.Failed)
        assertThat(done.result.summaryTr).contains("yazı alanında")
    }

    @Test
    fun `a chat that hides its text field is reported and nothing is pressed`() = runTest {
        // Google Mesajlar (Android 16): sohbet açık, Gönder görünüyor ama yazı alanı ekran okuyucuya verilmiyor.
        val phone = FakePhone(cmd.text)
        val port = FakePort().apply {
            onOpen = {
                phone.pkg = "com.google.android.apps.messaging"
                phone.screen = listOf(UiElement(1, "Metin", "Aziz"), UiElement(2, "Düğme", "", hint = "Send SMS", clickable = true))
            }
        }
        val done = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10).run(cmd.copy(app = MessageApp.Sms), KillSwitch()).toList().last() as AgentEvent.Finished
        assertThat(done.state).isEqualTo(AgentState.Failed)
        assertThat(done.result.summaryTr).contains("bana göstermiyor")
        assertThat(phone.performed).isEmpty()
    }

    /** Onay anında [onAsk], sonra onay. */
    private suspend fun MessageFlow.approve(c: FastAction.SendMessage, kill: KillSwitch = KillSwitch(), onAsk: () -> Unit = {}): AgentEvent.Finished {
        val events = mutableListOf<AgentEvent>()
        run(c, kill).collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) {
                onAsk()
                resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        return events.last() as AgentEvent.Finished
    }

    @Test
    fun `stop after approval sends nothing, stop after the tap says it may be sent`() = runTest {
        val phone = FakePhone(cmd.text)
        val port = FakePort().apply { onOpen = { phone.openChat() } }
        val kill = KillSwitch()
        val end = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10).approve(cmd, kill) { kill.trigger("test") }
        assertThat(phone.performed).isEmpty()
        assertThat(end.result.summaryTr).contains("Hiçbir şey gönderilmedi")

        val phone2 = FakePhone(cmd.text).apply { onTap = { kill.trigger("test") } }
        kill.reset()
        val late = MessageFlow(FakePort().apply { onOpen = { phone2.openChat() } }, phone2, clock = { testScheduler.currentTime }, pollMs = 10).approve(cmd, kill)
        assertThat(late.result.summaryTr).contains("gitmiş olabilir")
    }

    @Test
    fun `send is pressed only in the approved chat with the approved text`() = runTest {
        for (change in listOf<(FakePhone) -> Unit>({ it.pkg = "com.baska.uygulama" }, { p -> p.screen = p.screen.map { if (it.editable) it.copy(text = "başka") else it } })) {
            val phone = FakePhone(cmd.text)
            val port = FakePort().apply { onOpen = { phone.openChat() } }
            val end = MessageFlow(port, phone, clock = { testScheduler.currentTime }, pollMs = 10).approve(cmd) { change(phone) }
            assertThat(phone.performed).isEmpty()
            assertThat(end.state).isEqualTo(AgentState.Failed)
        }
    }

    @Test
    fun `text is typed only into the right person's sms chat`() = runTest {
        val sms = cmd.copy(app = MessageApp.Sms)
        fun phoneWith(title: String) = FakePhone(cmd.text).apply {
            pkg = "com.android.mms"
            screen = listOf(UiElement(5, "Metin", title), UiElement(1, "Yazı alanı", "", editable = true))
        }
        val wrong = phoneWith("Ali")
        MessageFlow(FakePort(), wrong, clock = { testScheduler.currentTime }, pollMs = 10).approve(sms)
        assertThat(wrong.performed).isEmpty()
        val right = phoneWith("0532 123 45 67")
        MessageFlow(FakePort(), right, clock = { testScheduler.currentTime }, pollMs = 10).approve(sms)
        assertThat(right.performed).containsExactly(Action.TypeText(cmd.text, "1"))
    }
}
