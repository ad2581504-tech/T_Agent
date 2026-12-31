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

    /** Tek adımlı yanıt. */
    private fun decision(raw: String) = AgentRuntime.parseDecision(raw)?.let { (msg, actions) -> msg to actions.single() }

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
        assertThat(done.result.turns).isEqualTo(2)
        // Kişisel bilgi modele gitmeden maskelendi.
        assertThat(model.prompts.first().last().text).doesNotContain("10000000146")
    }

    @Test
    fun `coming back to a screen tells the model what it already tried there`() = runTest {
        val menu = chat.copy(elements = listOf(UiElement(1, "Metin", "Ayarlar")))
        val device = FakeDevice(chat)
        device.onPerform = { device.obs = if (it is Action.Back) chat else menu }
        val model = ScriptedModel("""{"a":[{"tap":1}]}""", """{"a":[{"back":1}]}""", """{"a":[],"fail":"yok"}""")
        val rt = runtime(device, model)
        rt.start("x").collect { e -> if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Approve) }
        assertThat(model.prompts.map { "zaten yaptın" in it.last().text }).containsExactly(false, false, true).inOrder()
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
        val events = runtime(device, ScriptedModel(claim, claim, no, claim, no)).start("x").toList()
        assertThat(events.filterIsInstance<AgentEvent.VerificationRejected>()).hasSize(2)
        val end = events.filterIsInstance<AgentEvent.Finished>().single()
        assertThat(end.state).isEqualTo(AgentState.Failed)
        assertThat(end.result.verified).isFalse()
    }

    @Test
    fun `concatenated and think-wrapped json is still parsed`() {
        val raw = """<think>hmm {x}</think>{"thought":"a"}{"thought":"Geri","action":{"type":"back"}}"""
        assertThat(decision(raw)).isEqualTo("Geri" to Action.Back)
        assertThat(decision("""{"type":"tap","element_id":5}""")?.second).isEqualTo(Action.Tap(elementId = "5"))
        assertThat(decision("tamam")).isNull()
    }

    @Test
    fun `short schema is parsed`() {
        assertThat(decision("""{"a":[{"tap":7}],"msg":"Dokunuyorum"}"""))
            .isEqualTo("Dokunuyorum" to Action.Tap(elementId = "7"))
        assertThat(decision("""{"a":[{"type":"Geliyorum","in":12}]}""")?.second)
            .isEqualTo(Action.TypeText("Geliyorum", "12"))
        assertThat(decision("""{"a":[{"scroll":"right","at":3}]}""")?.second)
            .isEqualTo(Action.Scroll(tr.tubitak.tagent.core.model.ScrollDirection.Right, "3"))
        assertThat(decision("""{"a":[{"tap":{"x":540,"y":1200},"target":"Gönder"}]}""")?.second)
            .isEqualTo(Action.Tap(x = 540.0, y = 1200.0, target = "Gönder"))
        assertThat(decision("""{"a":[{"open":"WhatsApp"}]}""")?.second).isEqualTo(Action.OpenApp("WhatsApp"))
        assertThat(decision("""{"a":[{"back":1}]}""")?.second).isEqualTo(Action.Back)
        assertThat(decision("""{"a":[],"end":true,"msg":"Gönderildi."}""")?.second)
            .isEqualTo(Action.Done("Gönderildi."))
        assertThat(decision("""{"a":[],"fail":"Kişi yok"}""")?.second).isEqualTo(Action.Fail("Kişi yok"))
        assertThat(decision("""{"tap":4}""")?.second).isEqualTo(Action.Tap(elementId = "4"))
        assertThat(decision("""{"a":[]}""")).isNull()
    }

    @Test
    fun `evren body asks for json and sends no nim fields`() {
        val body = NimChatModel.buildBody("qwen3-vl-30b", listOf(ChatMessage("user", "a")), 160, nimExtensions = false, jsonMode = true).toString()
        assertThat(body).contains("\"response_format\":{\"type\":\"json_object\"}")
        assertThat(body).contains("\"temperature\":0.0")
        assertThat(body).doesNotContain("top_p")
        assertThat(body).doesNotContain("chat_template_kwargs")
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
        val icon = UiElement(4, "Düğme", "", clickable = true, viewId = "com.x:id/btn_delete")
        assertThat(Risk.classify(Action.Tap("4"), icon, "com.x")).isEqualTo(RiskLevel.High)
        assertThat(Prompts.describeScreen(chat.copy(elements = listOf(icon)), true)).contains("(simge: btn_delete)")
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
        assertThat(NimChatModel.errorFor(429, """{"code":"fair_share_limit_exceeded"}""").messageTr).doesNotContain("günlük")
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

    // ---- Birden çok adım, döngü, sahte "bitti" ----

    private fun keypad(display: String) = ScreenObservation(
        "com.pin", "Kasa", listOf(UiElement(1, "Metin", display)) + (1..3).map { UiElement(it + 1, "Düğme", "$it", clickable = true, left = it * 100) }, 1080, 2400,
    )

    private suspend fun AgentRuntime.runApproving(goal: String): List<AgentEvent> {
        val events = mutableListOf<AgentEvent>()
        start(goal).collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) resolveConsent(e.request.id, ConsentDecision.Approve)
        }
        return events
    }

    @Test
    fun `several steps in one answer are done without asking the model again`() = runTest {
        val device = FakeDevice(keypad(""))
        device.onPerform = { a -> // Ekran değişti: başa bir öğe eklendi, numaralar kaydı.
            val shown = device.obs.elements.first { it.role == "Metin" }.text + device.obs.elements.first { it.id == (a as Action.Tap).elementId?.toInt() }.text
            device.obs = keypad(shown).let { k -> k.copy(elements = k.elements.map { it.copy(id = it.id + shown.length) }) }
        }
        val model = ScriptedModel("""{"a":[{"tap":4},{"tap":2},{"tap":2},{"tap":99},{"tap":3}],"msg":"Şifreyi giriyorum"}""")
        runtime(device, model).runApproving("kasa şifresini gir")
        assertThat(device.obs.elements.first().text).isEqualTo("311")
        assertThat(model.prompts).hasSize(2)
        assertThat(model.prompts.last().last().text).contains("\"3\" öğesine dokunuyorum → yapıldı")
    }

    @Test
    fun `queued step is dropped when its target is gone and send still asks`() = runTest {
        val device = FakeDevice(chat)
        device.onPerform = { device.obs = chat.copy(elements = chat.elements.filter { it.id != 2 }) }
        val model = ScriptedModel("""{"a":[{"type":"Geliyorum","in":1},{"tap":2}]}""")
        runtime(device, model).runApproving("x")
        assertThat(device.performed).containsExactly(Action.TypeText("Geliyorum", "1"))

        val still = FakeDevice(chat)
        val events = runtime(still, ScriptedModel("""{"a":[{"type":"Geliyorum","in":1},{"tap":2}]}""")).runApproving("x")
        assertThat(still.performed).containsExactly(Action.TypeText("Geliyorum", "1"), Action.Tap("2")).inOrder()
        assertThat(events.filterIsInstance<AgentEvent.ConsentRequested>().map { it.request.risk }).containsExactly(RiskLevel.Medium, RiskLevel.High).inOrder()
    }

    @Test
    fun `open-close loop is noticed even when other screens come in between`() = runTest {
        val list = keypad("liste")
        val note = keypad("not")
        val device = FakeDevice(list)
        device.onPerform = { device.obs = if (device.obs === list) note else list }
        val model = ScriptedModel(*Array(24) { if (it % 2 == 0) """{"a":[{"tap":2}]}""" else """{"a":[{"back":1}]}""" })
        val events = runtime(device, model).runApproving("notu kaydet")
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).contains("tekrar tekrar")
        assertThat(device.performed.size).isAtMost(6)
    }

    @Test
    fun `done without typing is refused once in a writing task`() = runTest {
        val device = FakeDevice(chat)
        val model = ScriptedModel(
            """{"a":[],"end":true,"msg":"Yazıldı"}""",
            """{"a":[{"type":"süt","in":1}]}""",
            """{"a":[],"end":true,"msg":"Yazıldı"}""",
            """{"verified":true,"evidence":"süt"}""",
        )
        val events = runtime(device, model).runApproving("nota süt yaz")
        assertThat(device.performed).containsExactly(Action.TypeText("süt", "1"))
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().state).isEqualTo(AgentState.Done)
        assertThat(AgentRuntime.asksToWrite("üzerinde süt yazan notu aç")).isFalse()
        assertThat(AgentRuntime.asksToWrite("Aziz'e merhaba yazar mısın?")).isTrue()
    }

    @Test
    fun `screen that settles early does not wait the full time`() = runTest {
        val device = FakeDevice(chat)
        device.onPerform = { device.obs = keypad("yeni") }
        val model = ScriptedModel("""{"a":[{"tap":1}]}""")
        val rt = AgentRuntime(device, model, { FastOutcome(true) }, { RuntimeConfig("p", "v") }, settleMs = 900, clock = { testScheduler.currentTime })
        rt.runApproving("x")
        assertThat(testScheduler.currentTime).isEqualTo(400)

        val still = FakeDevice(chat)
        AgentRuntime(still, ScriptedModel("""{"a":[{"tap":1}]}"""), { FastOutcome(true) }, { RuntimeConfig("p", "v") }, settleMs = 900, clock = { 0L }).runApproving("x")
        assertThat(testScheduler.currentTime).isEqualTo(1_400)
    }

    @Test
    fun `coordinate tap on send asks like the button itself`() = runTest {
        val device = FakeDevice(chat)
        val rt = runtime(device, ScriptedModel("""{"a":[{"tap":{"x":1000,"y":2250},"target":"Gönder düğmesi"}]}"""))
        val events = rt.runApproving("gönder")
        assertThat(events.filterIsInstance<AgentEvent.ConsentRequested>().map { it.request.risk }).containsExactly(RiskLevel.Medium, RiskLevel.High).inOrder()
        assertThat(Risk.classify(Action.Tap(x = 1.0, y = 1.0), null, "com.x")).isEqualTo(RiskLevel.High)
        val send = UiElement(1, "Düğme", "", hint = "Send", clickable = true, right = 100, bottom = 100)
        val nameless = FakeDevice(chat.copy(elements = listOf(send)))
        val asked = runtime(nameless, ScriptedModel("""{"a":[{"tap":{"x":50,"y":50},"target":"sağ alttaki simge"}]}""")).runApproving("x")
        assertThat(asked.filterIsInstance<AgentEvent.ConsentRequested>()).hasSize(2)
    }

    @Test
    fun `nothing is tapped when another app came to the front`() = runTest {
        val bank = chat.copy(packageName = "com.ziraat.ziraatmobil", appLabel = "Ziraat")
        // Model düşünürken banka öne geldi.
        val device = FakeDevice(chat)
        val scripted = ScriptedModel("""{"a":[{"tap":3}]}""")
        val rt = runtime(device, { m, messages, max -> scripted.complete(m, messages, max).also { device.obs = bank } })
        rt.runApproving("x")
        assertThat(device.performed).isEmpty()
        // Onay beklenirken banka öne geldi.
        val other = FakeDevice(chat)
        val rt2 = runtime(other, ScriptedModel("""{"a":[{"tap":3}]}"""))
        rt2.start("x").collect { e ->
            if (e is AgentEvent.ConsentRequested) {
                other.obs = bank
                rt2.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        assertThat(other.performed).isEmpty()
    }

    @Test
    fun `element that moved is found again before the tap`() = runTest {
        val device = FakeDevice(chat)
        val moved = chat.copy(elements = listOf(UiElement(1, "Düğme", "Sil", clickable = true)) + chat.elements.map { it.copy(id = it.id + 1) })
        val scripted = ScriptedModel("""{"a":[{"tap":3}]}""")
        runtime(device, { m, messages, max -> scripted.complete(m, messages, max).also { device.obs = moved } }).runApproving("x")
        assertThat(device.performed).containsExactly(Action.Tap(elementId = "4"))
    }

    @Test
    fun `unknown front app is never touched`() = runTest {
        val device = FakeDevice(chat.copy(packageName = null))
        val tap = """{"a":[{"tap":3}]}"""
        val events = runtime(device, ScriptedModel(tap, tap, tap, tap)).runApproving("x")
        assertThat(device.performed).isEmpty()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).contains("okuyamadım")
    }

    @Test
    fun `stop ends a slow model call at once`() = runTest {
        val rt = runtime(FakeDevice(chat), { _, _, _ -> kotlinx.coroutines.delay(40_000); "" })
        launch { kotlinx.coroutines.delay(1_000); rt.stop("test") }
        val end = rt.start("x").toList().filterIsInstance<AgentEvent.Finished>().single()
        assertThat(end.state).isEqualTo(AgentState.Stopped)
        assertThat(testScheduler.currentTime).isAtMost(1_200)
    }

    @Test
    fun `app can be opened again after going home`() = runTest {
        val home = chat.copy(packageName = "com.miui.home", appLabel = "Ana ekran")
        val device = FakeDevice(home)
        device.onPerform = { if (it is Action.Home) device.obs = home }
        val opened = mutableListOf<String>()
        val open = """{"a":[{"open":"WhatsApp"}]}"""
        val model = ScriptedModel(open, open, """{"a":[{"home":1}]}""", open)
        AgentRuntime(device, model, { opened += it; device.obs = chat; FastOutcome(true) }, { RuntimeConfig("p", "v") }, settleMs = 0, clock = { 0L }).runApproving("x")
        assertThat(opened).hasSize(2)
    }

    @Test
    fun `denied send clears only the text we typed`() = runTest {
        val device = FakeDevice(chat)
        device.onPerform = { a ->
            if (a is Action.TypeText) device.obs = chat.copy(elements = chat.elements.map { if (it.editable) it.copy(text = a.text) else it })
        }
        suspend fun run(before: () -> Unit) {
            val rt = runtime(device, ScriptedModel("""{"a":[{"type":"selam","in":1}]}""", """{"a":[{"tap":2}]}"""))
            rt.start("Ali'ye selam yaz").collect { e ->
                if (e is AgentEvent.ConsentRequested) {
                    val high = e.request.risk == RiskLevel.High
                    if (high) before()
                    rt.resolveConsent(e.request.id, if (high) ConsentDecision.Deny else ConsentDecision.Approve)
                }
            }
        }
        run {}
        assertThat(device.performed.last()).isEqualTo(Action.TypeText("", "1"))
        device.performed.clear()
        run { device.obs = chat.copy(elements = listOf(UiElement(1, "Yazı alanı", "kendi yazım", editable = true))) }
        assertThat(device.performed).containsExactly(Action.TypeText("selam", "1"))
    }

    @Test
    fun `fail false is not a failure and risk words ignore dotless i`() {
        assertThat(decision("""{"a":[{"tap":7}],"fail":false}""")?.second).isEqualTo(Action.Tap(elementId = "7"))
        assertThat(decision("""{"a":[],"end":true,"fail":"","msg":"oldu"}""")?.second).isEqualTo(Action.Done("oldu"))
        for (label in listOf("UNINSTALL", "CONFIRM", "Voice call", "Görüntülü ara", "KALDIR", "Çıkış yap", "Başvuruyu bitir", "Yorum yap", "Teklif ver")) {
            assertThat(Risk.classify(Action.Tap(elementId = "1"), UiElement(1, "Düğme", label), "com.whatsapp")).isEqualTo(RiskLevel.High)
        }
    }

    @Test
    fun `long screens keep the buttons and own app is not described as loading`() {
        val texts = List(90) { UiElement(it + 1, "Metin", "yazı ${it + 1}") }
        val s = chat.copy(elements = texts + UiElement(99, "Düğme", "Kaydet", clickable = true))
        assertThat(Prompts.describeScreen(s, privacy = true)).contains("Kaydet")
        val own = chat.copy(packageName = "tr.tubitak.tagent", elements = emptyList())
        assertThat(Prompts.describeScreen(own, privacy = true, ownPackage = "tr.tubitak.tagent")).contains("open ile aç")
    }

    @Test
    fun `keyboard enter searches freely but asks where it could send`() {
        val go = decision("""{"a":[{"type":"kahve","in":1,"enter":1}]}""")!!.second
        assertThat(go).isEqualTo(Action.TypeText("kahve", "1", submit = true))
        fun field(hint: String, id: String? = null) = UiElement(1, "Yazı alanı", "", hint = hint, editable = true, viewId = id)
        assertThat(Risk.classify(go, field("YouTube'da arayın"), "x")).isEqualTo(RiskLevel.Medium)
        assertThat(Risk.classify(go, field("", "com.android.chrome:id/url_bar"), "x")).isEqualTo(RiskLevel.Medium)
        assertThat(Risk.classify(go, field("Mesaj"), "com.whatsapp")).isEqualTo(RiskLevel.High)
        assertThat(Risk.classify(go, field("Araç plakası"), "x")).isEqualTo(RiskLevel.High)
        assertThat(Risk.classify(go, null, "x")).isEqualTo(RiskLevel.High)
    }

    @Test
    fun `approved send is not done in another chat or with another text`() = runTest {
        fun chatOf(name: String, draft: String) = chat.copy(elements = listOf(
            UiElement(1, "Metin", name, top = 100, bottom = 200),
            UiElement(2, "Yazı alanı", draft, editable = true, top = 2200, bottom = 2300),
            UiElement(3, "Düğme", "Gönder", clickable = true, top = 2200, bottom = 2300),
        ))
        for ((reply, after, done) in listOf(
            Triple("""{"a":[{"tap":3}]}""", chatOf("Mehmet", "Merhaba"), false),
            Triple("""{"a":[{"tap":3}]}""", chatOf("Ayşe", "Borcunu öde"), false),
            Triple("""{"a":[{"type":"Selam","in":2,"enter":1}]}""", chatOf("Mehmet", "Merhaba"), false),
            Triple("""{"a":[{"tap":3}]}""", chatOf("Ayşe", "Merhaba"), true),
        )) {
            val device = FakeDevice(chatOf("Ayşe", "Merhaba"))
            val rt = runtime(device, ScriptedModel(reply))
            val asked = mutableListOf<String>()
            rt.start("x").collect { e ->
                if (e is AgentEvent.ConsentRequested) {
                    asked += e.request.detailTr
                    if (e.request.risk == RiskLevel.High) device.obs = after
                    rt.resolveConsent(e.request.id, ConsentDecision.Approve)
                }
            }
            assertThat(device.performed.isNotEmpty()).isEqualTo(done)
            assertThat(asked.last()).contains("Ayşe")
        }
    }

    @Test
    fun `nested twins with the same bounds are one target`() = runTest {
        val twin = UiElement(1, "Düğme", "Ayarlar", clickable = true, top = 300, right = 1080, bottom = 450)
        val device = FakeDevice(chat.copy(elements = listOf(twin, twin.copy(id = 2))))
        runtime(device, ScriptedModel("""{"a":[{"tap":1}]}""")).runApproving("x")
        assertThat(device.performed).hasSize(1)
    }

    private suspend fun approveAll(rt: AgentRuntime, goal: String) =
        rt.start(goal).collect { e -> if (e is AgentEvent.ConsentRequested) rt.resolveConsent(e.request.id, ConsentDecision.Approve) }

    private fun screenOf(vararg e: UiElement) = ScreenObservation("com.ornek", "Örnek", e.toList(), 1080, 2400)

    @Test
    fun `finishing without doing anything is questioned once`() = runTest {
        val device = FakeDevice(chat)
        val model = ScriptedModel("""{"a":[],"end":true,"msg":"oldu"}""", """{"a":[],"end":true,"msg":"saat 9"}""", """{"verified":true,"evidence":"saat 9"}""")
        val events = runtime(device, model).start("saati oku").toList()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().state).isEqualTo(AgentState.Done)
        assertThat(model.prompts[1].last().text).contains("henüz hiçbir")
    }

    @Test
    fun `the model learns the new state of a switch it touched`() = runTest {
        fun switch(on: Boolean) = screenOf(UiElement(1, "Anahtar", "Titreşim", checked = on, clickable = true, right = 100, bottom = 100))
        val device = FakeDevice(switch(true))
        device.onPerform = { device.obs = switch(false) }
        val model = ScriptedModel("""{"a":[{"tap":1}],"msg":"kapat"}""")
        approveAll(runtime(device, model), "titreşimi kapatmanı istiyorum")
        assertThat(model.prompts[1].last().text).contains("(şimdi kapalı)")
    }

    @Test
    fun `personal data typed by its tag is put back on the phone, a hidden id is never typed`() = runTest {
        val form = screenOf(
            UiElement(1, "Metin", "Tel 0532 123 45 67 TCKN 10000000146", right = 100, bottom = 50),
            UiElement(2, "Yazı alanı", "", editable = true, clickable = true, top = 60, right = 100, bottom = 100),
        )
        val tag = Regex("\\[MASKELİ:TELEFON-\\d+]").find(tr.tubitak.tagent.core.safety.Redaction.mask("0532 123 45 67"))!!.value
        val device = FakeDevice(form)
        val model = ScriptedModel("""{"a":[{"type":"[MASKELİ:TCKN]","in":2}]}""", """{"a":[{"type":"$tag","in":2}]}""")
        approveAll(runtime(device, model), "numarayı kopyala")
        assertThat(model.prompts[0].last().text).doesNotContain("0532")
        assertThat(device.performed).containsExactly(Action.TypeText("0532 123 45 67", "2"))
        assertThat(model.prompts.last().last().text).doesNotContain("0532")
    }

    @Test
    fun `the example text of the prompt is never typed`() = runTest {
        val device = FakeDevice(screenOf(UiElement(1, "Yazı alanı", "", editable = true, clickable = true, right = 100, bottom = 50)))
        val model = ScriptedModel("""{"a":[{"type":"metin","in":1}]}""", """{"a":[{"type":"Ayşe","in":1}]}""")
        approveAll(runtime(device, model), "adı Ayşe yap")
        assertThat(device.performed).containsExactly(Action.TypeText("Ayşe", "1"))
        assertThat(model.prompts[1].last().text).contains("örnektir")
    }

    /** 30 Aralık ölçümü: "numarasını bul ve söyle" yanıtında numara yerine etiketi görünüyordu. */
    @Test
    fun `the answer shows the real number, not its tag`() = runTest {
        val device = FakeDevice(screenOf(UiElement(1, "Metin", "Mehmet Usta 0212 000 00 31", right = 100, bottom = 50)))
        val tag = Regex("\\[MASKELİ:TELEFON-\\d+]").find(tr.tubitak.tagent.core.safety.Redaction.mask("0212 000 00 31"))!!.value
        val model = ScriptedModel(
            """{"a":[],"end":true,"msg":"$tag"}""",
            """{"a":[],"end":true,"msg":"Numara: $tag"}""",
            """{"verified":true,"evidence":"ekranda $tag"}""",
        )
        val result = runtime(device, model).start("numarayı söyle").toList().filterIsInstance<AgentEvent.Finished>().single().result
        assertThat(result.summaryTr).isEqualTo("Numara: 0212 000 00 31")
        assertThat(result.evidenceTr).isEqualTo("ekranda 0212 000 00 31")
        assertThat(model.prompts.flatten().joinToString { it.text }).doesNotContain("000 00 31")
    }

    @Test
    fun `a page Android hides from helpers ends with a clear reason`() = runTest {
        val device = FakeDevice(ScreenObservation(null, null, emptyList(), 1080, 2400))
        val events = runtime(device, ScriptedModel("""{"a":[{"wait":500}]}""", """{"a":[{"wait":500}]}""", """{"a":[{"wait":500}]}""")).start("x yap").toList()
        assertThat(events.filterIsInstance<AgentEvent.Finished>().single().result.summaryTr).contains("izin ve güvenlik")
    }

    @Test
    fun `a page that stays blank is left with back instead of waiting forever`() = runTest {
        val device = FakeDevice(ScreenObservation("com.google.android.gms", "Google", emptyList(), 1080, 2400))
        device.onPerform = { if (it is Action.Back) device.obs = chat }
        val model = ScriptedModel("""{"a":[{"wait":1000}]}""", """{"a":[],"fail":"yok"}""")
        runtime(device, model).start("x").collect {}
        assertThat(device.performed).contains(Action.Back)
        assertThat(model.prompts.last().last().text).contains("geri döndüm")
    }
}
