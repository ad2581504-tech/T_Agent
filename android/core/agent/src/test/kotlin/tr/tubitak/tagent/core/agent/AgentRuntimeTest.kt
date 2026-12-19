package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.RiskLevel

class AgentRuntimeTest {

    private class FakeDevice(var obs: ScreenObservation, var ready: Boolean = true, val own: String? = null) : DeviceController {
        override val ownPackageName get() = own
        val performed = mutableListOf<Action>()
        var onPerform: (Action) -> Unit = {}
        var onObserve: () -> Unit = {}
        override val isReady get() = ready
        override suspend fun observe(includeScreenshot: Boolean): ScreenObservation {
            onObserve()
            return obs
        }
        override suspend fun perform(action: Action): ActionOutcome {
            performed += action
            onPerform(action)
            return ActionOutcome(true)
        }
    }

    /** Sırayla yanıt veren sahte model; gelen mesajları kaydeder. */
    private class ScriptedModel(vararg replies: String) : ChatModel {
        private val queue = ArrayDeque(replies.toList())
        val prompts = mutableListOf<List<ChatMessage>>()
        override suspend fun complete(model: String, messages: List<ChatMessage>, maxTokens: Int): String {
            prompts += messages
            return queue.removeFirstOrNull() ?: """{"thought":"","action":{"type":"fail","reason":"bitti"}}"""
        }
    }

    private val chat = ScreenObservation(
        packageName = "com.whatsapp", appLabel = "WhatsApp", screenWidth = 1080, screenHeight = 2400,
        elements = listOf(
            UiElement(1, "Yazı alanı", "", hint = "Mesaj", editable = true, clickable = true),
            UiElement(2, "Düğme", "Gönder", clickable = true),
            UiElement(3, "Metin", "Ahmet: TC 10000000146 numaram"),
        ),
    )

    private fun runtime(device: DeviceController, model: ChatModel, opened: MutableList<String> = mutableListOf()) = AgentRuntime(
        device = device,
        model = model,
        opener = { name -> opened += name; FastOutcome(true) },
        config = { RuntimeConfig("planner", "verifier") },
        settleMs = 0,
        consentTimeoutMs = 5_000,
        clock = { 0L },
    )

    @Test
    fun `asks once per app, asks again for send, verifies before done`() = runTest {
        val device = FakeDevice(chat)
        val model = ScriptedModel(
            """{"thought":"Mesajı yazıyorum","action":{"type":"type_text","element_id":1,"text":"Geliyorum"}}""",
            """{"thought":"Gönderiyorum","action":{"type":"tap","element_id":"2"}}""",
            """{"thought":"Gönderildi","action":{"type":"done","summary":"Mesaj gönderildi."}}""",
            """{"verified":true,"evidence":"Sohbette Geliyorum görünüyor"}""",
        )
        val rt = runtime(device, model)
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            rt.start("Ahmet'e geliyorum yaz").collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        job.join()

        val consents = events.filterIsInstance<AgentEvent.ConsentRequested>().map { it.request }
        assertThat(consents.map { it.risk }).containsExactly(RiskLevel.Medium, RiskLevel.High).inOrder()
        assertThat(consents[0].questionTr).contains("WhatsApp")
        assertThat(device.performed).containsExactly(Action.TypeText("Geliyorum", "1"), Action.Tap(elementId = "2")).inOrder()
        val done = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(done.state).isEqualTo(AgentState.Done)
        assertThat(done.result.verified).isTrue()
        // Hız ölçümü: her aşama kaydedildi.
        assertThat(rt.lastStageTimings.keys).containsAtLeast("capture", "mask", "model", "action", "verify")
        assertThat(done.result.turns).isEqualTo(2)
        // Kişisel bilgi modele gitmeden maskelendi.
        assertThat(model.prompts.first().last().text).doesNotContain("10000000146")
    }

    @Test
    fun `denied app consent stops without acting`() = runTest {
        val device = FakeDevice(chat)
        val rt = runtime(device, ScriptedModel("""{"thought":"","action":{"type":"tap","element_id":"1"}}"""))
        val events = mutableListOf<AgentEvent>()
        rt.start("x").collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Deny)
        }
        assertThat(device.performed).isEmpty()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `banking apps can be opened but nothing is done inside`() = runTest {
        val bank = chat.copy(packageName = "com.ziraat.ziraatmobil", appLabel = "Ziraat Mobil")
        val device = FakeDevice(bank)
        val opened = mutableListOf<String>()
        val model = ScriptedModel(
            """{"thought":"Açıyorum","action":{"type":"open_app","app":"Ziraat"}}""",
            """{"thought":"Giriş","action":{"type":"tap","element_id":"2"}}""",
        )
        val events = runtime(device, model, opened).start("bakiyemi göster").toList()
        assertThat(opened).containsExactly("Ziraat")
        assertThat(device.performed).isEmpty()
        val end = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(end.state).isEqualTo(AgentState.Stopped)
        assertThat(end.result.summaryTr).contains("banka")
        assertThat(events.none { it is AgentEvent.ConsentRequested }).isTrue()
    }

    @Test
    fun `rejected verification twice fails instead of claiming success`() = runTest {
        val device = FakeDevice(chat.copy(packageName = null))
        val no = """{"verified":false,"missing":"mesaj görünmüyor"}"""
        val claim = """{"action":{"type":"done","summary":"oldu"}}"""
        val events = runtime(device, ScriptedModel(claim, no, claim, no)).start("x").toList()
        assertThat(events.filterIsInstance<AgentEvent.VerificationRejected>()).hasSize(2)
        val end = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(end.state).isEqualTo(AgentState.Failed)
        assertThat(end.result.verified).isFalse()
    }

    @Test
    fun `concatenated and think-wrapped json is still parsed`() {
        val raw = """<think>hmm {x}</think>{"thought":"a"}{"thought":"Geri","action":{"type":"back"}}"""
        assertThat(AgentRuntime.parseDecision(raw)).isEqualTo("Geri" to Action.Back)
        assertThat(AgentRuntime.parseDecision("""{"type":"tap","element_id":5}""")?.second).isEqualTo(Action.Tap(elementId = "5"))
        assertThat(AgentRuntime.parseDecision("tamam")).isNull()
    }

    @Test
    fun `missing accessibility service fails with a clear message`() = runTest {
        val events = runtime(FakeDevice(chat, ready = false), ScriptedModel()).start("x").toList()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).contains("erişilebilirlik")
    }

    @Test
    fun `model errors end the task with the friendly text`() = runTest {
        val failing = ChatModel { _, _, _ -> throw ModelException("NVIDIA servisi şu an çok yoğun") }
        val events = runtime(FakeDevice(chat), failing).start("x").toList()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).contains("yoğun")
    }

    @Test
    fun `stop during consent ends as stopped`() = runTest {
        val device = FakeDevice(chat)
        val rt = runtime(device, ScriptedModel("""{"action":{"type":"tap","element_id":"1"}}"""))
        val events = mutableListOf<AgentEvent>()
        rt.start("x").collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) rt.stop("test")
        }
        assertThat(device.performed).isEmpty()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `risk words`() {
        val send = UiElement(1, "Düğme", "Gönder")
        val search = UiElement(2, "Düğme", "", hint = "Ara")
        assertThat(Risk.classify(Action.Tap("1"), send, "com.whatsapp")).isEqualTo(RiskLevel.High)
        assertThat(Risk.classify(Action.Tap("2"), search, "com.whatsapp")).isEqualTo(RiskLevel.Low)
        assertThat(Risk.classify(Action.Tap("2"), search, "com.google.android.dialer")).isEqualTo(RiskLevel.High)
        assertThat(Risk.classify(Action.Tap("3"), UiElement(3, "Düğme", "Sesli arama"), "com.whatsapp")).isEqualTo(RiskLevel.High)
        assertThat(Risk.classify(Action.TypeText("a", "1"), null, null)).isEqualTo(RiskLevel.Medium)
    }

    @Test
    fun `nim request body and response parsing`() {
        val body = NimChatModel.buildBody("m", listOf(ChatMessage("user", "merhaba", imageJpegB64 = "QUJD")), 100).toString()
        assertThat(body).contains("\"image_url\"")
        assertThat(body).contains("data:image/jpeg;base64,QUJD")
        assertThat(body).contains("\"enable_thinking\":false")
        assertThat(NimChatModel.parseContent("""{"choices":[{"message":{"content":"tamam"}}]}""")).isEqualTo("tamam")
        assertThat(NimChatModel.errorFor(401, "").messageTr).contains("anahtar")
        assertThat(NimChatModel.errorFor(503, "").retryable).isTrue()
    }

    @Test
    fun `waits for the service to connect instead of failing at once`() = runTest {
        val device = FakeDevice(chat, ready = false)
        launch {
            kotlinx.coroutines.delay(1_500)
            device.ready = true
        }
        val model = ScriptedModel("""{"thought":"","action":{"type":"fail","reason":"deneme"}}""")
        val events = runtime(device, model).start("WhatsApp'ta bir şey yap").toList()
        assertThat(model.prompts).hasSize(1)
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).doesNotContain("erişilebilirlik")
    }

    @Test
    fun `unexpected device error ends the task instead of crashing`() = runTest {
        val device = FakeDevice(chat).apply { onObserve = { throw IllegalStateException("düğüm geçersiz") } }
        val events = runtime(device, ScriptedModel()).start("WhatsApp'ta bir şey yap").toList()
        val done = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(done.state).isEqualTo(AgentState.Failed)
        assertThat(done.result.summaryTr).contains("Beklenmeyen")
    }

    @Test
    fun `blocked app opening stops with a clear hint`() = runTest {
        val home = chat.copy(packageName = "tr.tubitak.tagent", appLabel = "T-Agent", elements = emptyList())
        val device = FakeDevice(home, own = "tr.tubitak.tagent")
        val model = ScriptedModel(
            """{"thought":"","action":{"type":"open_app","app":"WhatsApp"}}""",
            """{"thought":"","action":{"type":"open_app","app":"WhatsApp"}}""",
        )
        val events = runtime(device, model).start("WhatsApp'ta son sohbeti göster").toList()
        val done = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(done.state).isEqualTo(AgentState.Failed)
        assertThat(done.result.summaryTr).contains("Arka planda")
    }

    @Test
    fun `app opening counts as done when the app comes to the screen`() = runTest {
        val home = chat.copy(packageName = "tr.tubitak.tagent", appLabel = "T-Agent", elements = emptyList())
        val device = FakeDevice(home, own = "tr.tubitak.tagent")
        val model = ScriptedModel(
            """{"thought":"","action":{"type":"open_app","app":"WhatsApp"}}""",
            """{"thought":"","action":{"type":"fail","reason":"deneme"}}""",
        )
        val opened = mutableListOf<String>()
        val rt = AgentRuntime(
            device = device, model = model,
            opener = { name -> opened += name; device.obs = chat; FastOutcome(true) },
            config = { RuntimeConfig("planner", "verifier") }, settleMs = 0, consentTimeoutMs = 5_000, clock = { 0L },
        )
        val events = rt.start("WhatsApp'ta son sohbeti göster").toList()
        assertThat(opened).containsExactly("WhatsApp")
        assertThat(events.filterIsInstance<AgentEvent.StepFinished>().first().status).isEqualTo(tr.tubitak.tagent.core.model.StepStatus.Succeeded)
    }

    @Test
    fun `local grounder moves a coordinate tap to the model's point`() = runTest {
        val device = FakeDevice(chat.copy(screenshotJpegB64 = "aGVsbG8="))
        val model = ScriptedModel(
            """{"thought":"Resme dokunuyorum","action":{"type":"tap","x":10,"y":20,"target":"kedi fotoğrafı"}}""",
        )
        val asked = mutableListOf<String>()
        val rt = AgentRuntime(
            device = device, model = model, opener = { FastOutcome(true) },
            config = { RuntimeConfig("planner", "verifier") }, settleMs = 0, consentTimeoutMs = 5_000, clock = { 0L },
            localGrounder = { LocalGrounder { target, _ -> asked += target; 0.5 to 0.25 } },
        )
        rt.start("x").collect { e -> if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Approve) }
        assertThat(asked).containsExactly("kedi fotoğrafı")
        assertThat(device.performed.first()).isEqualTo(Action.Tap(x = 540.0, y = 600.0, target = "kedi fotoğrafı"))
    }

    @Test
    fun `planned next steps run without asking the model again`() = runTest {
        val device = FakeDevice(chat)
        val model = ScriptedModel(
            """{"thought":"Yazıp gönderiyorum","action":{"type":"type_text","element_id":1,"text":"Geliyorum"},
               "next":[{"type":"tap","target":"Gönder düğmesi"},{"type":"done","summary":"Gönderildi."}]}""",
            """{"verified":true,"evidence":"Geliyorum görünüyor"}""",
        )
        val rt = runtime(device, model)
        val job = launch {
            rt.start("Ahmet'e geliyorum yaz").collect { e ->
                if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        job.join()
        assertThat(model.prompts).hasSize(2) // plan + doğrulama
        assertThat(device.performed).containsExactly(
            Action.TypeText("Geliyorum", "1"),
            Action.Tap(elementId = "2", target = "Gönder düğmesi"),
        ).inOrder()
    }

    @Test
    fun `planned step missing on screen goes back to the model`() = runTest {
        val device = FakeDevice(chat)
        val model = ScriptedModel(
            """{"thought":"","action":{"type":"back"},"next":[{"type":"tap","target":"Ayarlar"}]}""",
            """{"thought":"","action":{"type":"fail","reason":"yok"}}""",
        )
        runtime(device, model).start("ayarlar").toList()
        assertThat(model.prompts).hasSize(2)
        assertThat(model.prompts[1][1].text).contains("bulunamadı")
        assertThat(device.performed).containsExactly(Action.Back)
    }

    @Test
    fun `target matching refuses ambiguity and old element ids are dropped`() {
        val els = listOf(
            UiElement(1, "Düğme", "Tamam", left = 0, right = 10, top = 0, bottom = 10),
            UiElement(2, "Düğme", "Tamam", left = 50, right = 60, top = 0, bottom = 10),
            UiElement(3, "Düğme", "Gönder", left = 100, right = 110, top = 0, bottom = 10),
        )
        assertThat(TargetMatch.find("Tamam", els)).isNull()
        assertThat(TargetMatch.find("gönder düğmesi", els)?.id).isEqualTo(3)
        val next = AgentRuntime.parseNext("""{"action":{"type":"back"},"next":[{"type":"tap","element_id":9,"target":"Gönder"}]}""")
        assertThat(next).containsExactly(Action.Tap(target = "Gönder"))
    }
}
