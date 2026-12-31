package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.ScrollDirection
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus

/** Xiaomi (HyperOS 3) ekranlarını taklit eder: düzenleme ekranı dolu açılır, ✓'e basılmadan hiçbir şey kaydedilmez. */
@OptIn(ExperimentalCoroutinesApi::class)
class SaveFlowTest {
    private val own = "tr.tubitak.tagent"
    private val NOON = 12 * 3_600_000L

    private fun screen(pkg: String, vararg e: UiElement) = ScreenObservation(pkg, pkg, e.toList(), 1080, 2400)
    private val home = screen(own)
    private fun button(id: Int, text: String, x: Int, y: Int, hint: String? = null, viewId: String? = null) =
        UiElement(id, "Düğme", text, hint, clickable = true, left = x - 40, right = x + 40, top = y - 40, bottom = y + 40, viewId = viewId)
    private fun label(id: Int, text: String, y: Int = 700) = UiElement(id, "Metin", text, left = 60, right = 500, top = y - 40, bottom = y + 40)

    private inner class Phone(var front: ScreenObservation = home, val ready: Boolean = true) : DeviceController, FastActionExecutor {
        override val ownPackageName get() = own
        override val isReady get() = ready
        val executed = mutableListOf<FastAction>()
        val performed = mutableListOf<Action>()
        var alarmOn = false
        var onExecute: (FastAction) -> FastOutcome = { FastOutcome(true) }
        var onPerform: (Action) -> Unit = {}
        var slider: Float? = null
        var switches: ScreenObservation? = null
        override suspend fun observeSwitches() = switches ?: front
        override suspend fun setBrightness(change: (Float) -> Float) = slider?.let(change)?.also { slider = it }
        override suspend fun observe(includeScreenshot: Boolean) = front
        override suspend fun perform(action: Action): ActionOutcome { performed += action; onPerform(action); return ActionOutcome(true) }
        override suspend fun execute(action: FastAction): FastOutcome { executed += action; return onExecute(action) }
    }

    private suspend fun TestScope.run(
        phone: Phone,
        goal: String,
        answer: ConsentDecision = ConsentDecision.Approve,
        contactSaved: suspend (String, String) -> Boolean? = { _, _ -> null },
        permissionOn: suspend (FastAction.RevokePermission) -> Boolean? = { null },
    ): Pair<List<AgentEvent>, Boolean> {
        var handedOff = false
        val fallback = object : AgentSession {
            override fun start(goal: String) = flow<AgentEvent> {
                handedOff = true
                emit(AgentEvent.StepStarted(StepInfo(1, Action.Back, "ai")))
                emit(AgentEvent.StepFinished(1, StepStatus.Succeeded))
            }
            override fun stop(source: String) = Unit
            override fun resolveConsent(id: String, decision: ConsentDecision) = false
        }
        val session = FastPathAgentSession(phone, fallback, saves = SaveFlow(phone, phone, { _, _ -> phone.alarmOn }, clock = { NOON + currentTime }, contactSaved = contactSaved, permissionOn = permissionOn), clock = { currentTime })
        val events = mutableListOf<AgentEvent>()
        session.start(goal).collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) session.resolveConsent(e.request.id, answer)
        }
        return events to handedOff
    }

    private fun List<AgentEvent>.end() = filterIsInstance<AgentEvent.Finished>().single()
    private fun List<AgentEvent>.asked() = filterIsInstance<AgentEvent.ConsentRequested>().map { it.request.questionTr }

    // ---- Alarm ----
    private val clockApp = "com.android.deskclock"
    private val alarmEditor = screen(clockApp, button(1, "", 110, 320), button(2, "", 980, 320), label(3, "07"), label(4, "00"))
    private fun alarmList(on: Boolean) = screen(clockApp, label(1, "07:00"), UiElement(2, "Anahtar", "", checked = on, clickable = true, left = 900, right = 1000, top = 670, bottom = 730))

    @Test
    fun `alarm confirmed by the phone needs no tapping and no question`() = runTest {
        val phone = Phone().apply { onExecute = { FastOutcome(true, verified = true, detailTr = "Telefonun sıradaki alarmı yarın 07:00.") } }
        val (events, _) = run(phone, "Yarın sabah 7'ye alarm kur")
        assertThat(events.end().result.verified).isTrue()
        assertThat(events.asked()).isEmpty()
        assertThat(phone.performed).isEmpty()
    }

    @Test
    fun `xiaomi alarm editor is saved after consent and checked`() = runTest {
        val phone = Phone().apply { onExecute = { if (it is FastAction.SetAlarm) front = alarmEditor; FastOutcome(true) } }
        phone.onPerform = { if (it == Action.Tap(elementId = "2")) phone.front = alarmList(on = true) }
        val (events, _) = run(phone, "Yarın sabah 7'ye alarm kur")
        assertThat(events.asked()).containsExactly("07:00 alarmını kaydedeyim mi?")
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "2"))
        assertThat(events.end().result.verified).isTrue()
        assertThat(events.end().result.summaryTr).contains("kuruldu")
    }

    private fun oneAlarm(time: String) = screen(clockApp, label(1, time), UiElement(2, "Anahtar", "", checked = true, clickable = true, left = 900, right = 1000, top = 670, bottom = 730))

    /** 23 Aralık telefon testi: telefon alarmı sessizce kurdu, liste ilk ekranda göstermedi; onay sorulup ikincisi kaydedildi. */
    @Test
    fun `an alarm already set below the first screen is found without asking to save it again`() = runTest {
        val phone = Phone().apply { onExecute = { if (it is FastAction.OpenApp) front = oneAlarm("05:00"); FastOutcome(true) } }
        phone.onPerform = { if (it == Action.Scroll(ScrollDirection.Down)) phone.front = alarmList(on = true) }
        val (events, _) = run(phone, "Yarın sabah 7'ye alarm kur")
        assertThat(events.asked()).isEmpty()
        assertThat(phone.executed.filterIsInstance<FastAction.SetAlarm>()).hasSize(1)
        assertThat(events.end().result.verified).isTrue()
    }

    @Test
    fun `the question is asked only when the whole list has no such alarm`() = runTest {
        fun phone(list: ScreenObservation) = Phone().apply {
            onExecute = { front = if (it is FastAction.SetAlarm && it.showUi) alarmEditor else list; FastOutcome(true) }
            onPerform = { if (it is Action.Tap) front = alarmList(on = true) }
        }
        val absent = phone(oneAlarm("05:00"))
        val (events, _) = run(absent, "Yarın sabah 7'ye alarm kur")
        assertThat(events.asked()).containsExactly("07:00 alarmını kaydedeyim mi?")
        assertThat(events.end().result.verified).isTrue()
        // Liste okunamadı: alarm kurulmuş olabilir, sorulmaz.
        val unreadable = phone(screen(clockApp, label(1, "Alarm")))
        val (events2, _) = run(unreadable, "Yarın sabah 7'ye alarm kur")
        assertThat(events2.asked()).isEmpty()
        assertThat(events2.end().result.verified).isFalse()
    }

    @Test
    fun `an old alarm editor left open is never saved`() = runTest {
        val old = screen(clockApp, button(1, "", 110, 320), button(2, "", 980, 320), label(3, "06"), label(4, "30"))
        val phone = Phone().apply { onExecute = { front = old; FastOutcome(true) } }
        val (events, _) = run(phone, "Yarın sabah 7'ye alarm kur")
        assertThat(events.asked()).isEmpty()
        assertThat(phone.performed).isEmpty()
        assertThat(events.end().state).isEqualTo(AgentState.Failed)
        assertThat(AlarmRows.editsOther(alarmEditor, 7, 0)).isFalse()
        assertThat(AlarmRows.editsOther(screen(clockApp, label(1, "7:00 AM")), 19, 0)).isTrue()
        assertThat(AlarmRows.editsOther(screen(clockApp, label(1, "Alarm in 11 hours 23 minutes")), 7, 0)).isFalse()
    }

    @Test
    fun `alarm that never shows up is not claimed`() = runTest {
        val (events, _) = run(Phone(), "Yarın sabah 7'ye alarm kur")
        assertThat(events.end().result.verified).isFalse()
        assertThat(events.end().result.summaryTr).doesNotContain("kuruldu.")
        assertThat(events.end().result.summaryTr).contains("göremedim")
    }

    @Test
    fun `switched off alarm in the list is not a success`() {
        assertThat(AlarmRows.isOn(alarmList(on = true), 7, 0)).isTrue()
        assertThat(AlarmRows.isOn(alarmList(on = false), 7, 0)).isFalse()
        assertThat(AlarmRows.isOn(alarmList(on = true), 19, 0)).isFalse()
        assertThat(AlarmRows.shows("7:00 PM", 19, 0)).isTrue()
        assertThat(AlarmRows.shows("7:00 PM", 7, 0)).isFalse()
        assertThat(AlarmRows.shows("ÖS 7:00", 7, 30)).isFalse()
        assertThat(AlarmRows.shows("17:00", 7, 0)).isFalse()
        assertThat(AlarmRows.shows("12:30 AM", 0, 30)).isTrue()
    }

    // ---- Takvim ----
    private val goalCal = "Takvime cuma günü saat 15'e doktor randevusu ekle"
    /** Test saati 1 Ocak 1970; "cuma"nın kaç gün sonra olduğu ise testin çalıştığı güne bağlıdır. */
    private val eventDay = LocalDate.of(1970, 1, 1).plusDays((FastPath.match(goalCal)!!.action as FastAction.CalendarEvent).dayOffset.toLong())
    private fun at(day: LocalDate, time: String) = day.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)) + " " + time
    private fun calForm(title: String, date: String) = screen(
        "com.xiaomi.calendar", button(1, "", 110, 190, hint = "Cancel"), button(2, "", 980, 190, hint = "OK"),
        UiElement(3, "Yazı alanı", title, editable = true, clickable = true, top = 600, bottom = 700, right = 900),
        label(4, "From", 1100), label(5, date, 1101), label(6, "To", 1200), label(7, at(eventDay, "16:00"), 1201), label(8, "(GMT+3:00) Istanbul", 2000),
    )
    private val calEditor = calForm("doktor randevusu", at(eventDay, "15:00"))

    @Test
    fun `calendar event is saved after consent and seen in the calendar`() = runTest {
        val phone = Phone()
        phone.onExecute = { a ->
            if (a is FastAction.CalendarEvent) phone.front = calEditor
            if (a is FastAction.ShowCalendarDay) phone.front = screen("com.xiaomi.calendar", label(1, "doktor randevusu 15:00"))
            FastOutcome(true)
        }
        phone.onPerform = { phone.front = home }
        val (events, _) = run(phone, goalCal)
        assertThat(events.asked()).containsExactly("Takvime kaydedeyim mi?")
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "2"))
        assertThat(events.end().result.verified).isTrue()
    }

    @Test
    fun `calendar editor scrolled past its title is scrolled back before saving`() = runTest {
        val phone = Phone()
        phone.onExecute = { a ->
            phone.front = if (a is FastAction.CalendarEvent) calEditor.copy(elements = calEditor.elements.map { if (it.id == 3) it.copy(text = "", hint = "Guests") else it }) else screen("com.xiaomi.calendar", label(1, "doktor randevusu, 3 PM"))
            FastOutcome(true)
        }
        phone.onPerform = { phone.front = if (it is Action.Scroll) calEditor else home }
        val (events, _) = run(phone, goalCal)
        assertThat(phone.performed).containsExactly(Action.Scroll(ScrollDirection.Up), Action.Tap(elementId = "2")).inOrder()
        assertThat(events.end().result.verified).isTrue()
    }

    /** 23 Aralık telefon testi: dünden açık kalan form öne geldi; kart 25 Aralık dedi, 22 Aralık'a kaydedildi. */
    @Test
    fun `an old calendar form left open is never saved`() = runTest {
        val forms = listOf(
            calForm("cuma günü doktor randevusunu", at(eventDay.minusDays(3), "15:00")), // telefondaki durum
            calForm("doktor randevusu", at(eventDay.minusDays(3), "15:00")),
            calForm("doktor randevusu", at(eventDay, "17:00")),
            calForm("cuma günü doktor randevusunu", at(eventDay, "15:00")),
            calForm("doktor randevusu", "okunamayan tarih"),
        )
        for (form in forms) {
            val phone = Phone().apply { onExecute = { front = form; FastOutcome(true) } }
            val (events, _) = run(phone, goalCal)
            assertThat(events.asked()).isEmpty()
            assertThat(phone.performed.filterIsInstance<Action.Tap>()).isEmpty()
            assertThat(events.end().state).isEqualTo(AgentState.Failed)
            assertThat(events.end().result.summaryTr).contains("Takvime kaydetmedim")
        }
    }

    @Test
    fun `a calendar form that changes while the question is open is not saved`() = runTest {
        val phone = Phone().apply { onExecute = { front = calEditor; FastOutcome(true) } }
        val events = mutableListOf<AgentEvent>()
        val flow = SaveFlow(phone, phone, { _, _ -> false }, clock = { NOON + currentTime })
        flow.run(FastPath.match(goalCal)!!, KillSwitch()) { }.collect { e ->
            events += e
            if (e is AgentEvent.ConsentRequested) {
                phone.front = calForm("doktor randevusu", at(eventDay.plusDays(1), "15:00"))
                flow.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        assertThat(phone.performed.filterIsInstance<Action.Tap>()).isEmpty()
        assertThat(events.end().state).isEqualTo(AgentState.Failed)
    }

    @Test
    fun `dates of calendar forms are read in turkish and english`() {
        val day = LocalDate.of(2026, 12, 25)
        for (t in listOf("Fri, Dec 25, 2026 15:00", "Fri, Dec 25", "25 Ara 2026 Cum 15:00", "25 Aralık 2026 Cuma", "Cum, 25 Ara", "25.12.2026", "12/25/2026", "25/12/2026", "2026-12-25", "Başlangıç: 25 Aralık 15:00 – 26 Aralık 16:00")) {
            assertThat(EventForm.isDay(t, day)).isTrue()
        }
        for (t in listOf("Tue, Dec 22, 2026 15:00", "25 Kasım 2026", "25 Ara 2025", "22.12.2026", "24 Aralık – 25 Aralık")) assertThat(EventForm.isDay(t, day)).isFalse()
        for (t in listOf("From", "10 mins before", "15:00", "December 2026", "")) assertThat(EventForm.isDay(t, day)).isNull()
    }

    @Test
    fun `unexpected phone error ends the task instead of crashing`() = runTest {
        val (events, _) = run(Phone().apply { onExecute = { throw IllegalStateException("x") } }, goalCal)
        assertThat(events.end().state).isEqualTo(AgentState.Failed)
    }

    @Test
    fun `denied calendar consent saves nothing`() = runTest {
        val phone = Phone().apply { onExecute = { front = calEditor; FastOutcome(true) } }
        val (events, _) = run(phone, goalCal, ConsentDecision.Deny)
        assertThat(phone.performed).isEmpty()
        assertThat(events.end().state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `calendar editor that stays open is a failure`() = runTest {
        val phone = Phone().apply { onExecute = { front = calEditor; FastOutcome(true) } }
        val (events, _) = run(phone, goalCal)
        assertThat(events.end().state).isEqualTo(AgentState.Failed)
    }

    @Test
    fun `without the helper service the user is told to save`() = runTest {
        val (events, _) = run(Phone(ready = false), goalCal)
        assertThat(events.end().result.verified).isFalse()
        assertThat(events.end().result.summaryTr).contains("Kaydet")
        assertThat(events.end().result.summaryTr).doesNotContain("eklendi")
    }

    // ---- Not ----
    @Test
    fun `note is saved, or handed to the ai when the text never appears`() = runTest {
        val phone = Phone()
        val text = UiElement(3, "Yazı alanı", "süt, ekmek, yumurta", editable = true, top = 400, bottom = 600, right = 900)
        phone.onExecute = { phone.front = screen("com.miui.notes", button(1, "", 100, 190, hint = "Back"), button(2, "", 980, 190, hint = "Done"), text); FastOutcome(true) }
        phone.onPerform = { phone.front = screen("com.miui.notes", text) }
        val (events, off) = run(phone, "Notes uygulamasına \"süt, ekmek, yumurta\" yaz")
        assertThat(off).isFalse()
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "2"))
        assertThat(events.end().result.verified).isTrue()

        // Eski bir not açık kaldı: yazı görünmüyor, "kaydedildi" denmez.
        val old = Phone().apply { onExecute = { front = screen("com.miui.notes", label(1, "eski not")); FastOutcome(true) } }
        val (events2, off2) = run(old, "notlara süt, ekmek, yumurta yaz")
        assertThat(off2).isTrue()
        assertThat(events2.filterIsInstance<AgentEvent.Finished>()).isEmpty()
        assertThat(events2.filterIsInstance<AgentEvent.StepStarted>().map { it.step.index }).containsExactly(1, 2).inOrder()
        assertThat(old.performed).isEmpty()
    }

    // ---- Hesap makinesi ----
    private val keys = "789×456−123+0.=÷".mapIndexed { i, c -> button(10 + i, "$c", 150 + (i % 4) * 250, 1400 + (i / 4) * 200) } + button(9, "AC", 150, 1200)

    @Test
    fun `calculator keys are pressed in order and the display is checked`() = runTest {
        val phone = Phone()
        var display = "7"
        fun calc() = screen("com.miui.calculator", *(listOf(label(1, display, 500)) + keys).toTypedArray())
        phone.onExecute = { phone.front = calc(); FastOutcome(true) }
        phone.onPerform = { a ->
            val k = keys.first { it.id.toString() == (a as Action.Tap).elementId }.text
            display = when (k) { "AC" -> "0"; "=" -> if (display == "125×8") "= 1,000" else "hata"; else -> if (display == "0") k else display + k }
            phone.front = calc()
        }
        val (events, _) = run(phone, "Hesap makinesinde 125x8 işlemini yap")
        assertThat(display).isEqualTo("= 1,000")
        assertThat(events.end().result.verified).isTrue()
        assertThat(events.end().result.summaryTr).contains("125 × 8 = 1.000")
        assertThat(events.asked()).hasSize(1)
    }

    @Test
    fun `calculator without readable keys still gives the answer honestly`() = runTest {
        val phone = Phone().apply { onExecute = { front = screen("com.miui.calculator", label(1, "0")); FastOutcome(true) } }
        val (events, _) = run(phone, "Hesap makinesinde 125x8 işlemini yap")
        assertThat(phone.performed).isEmpty()
        assertThat(events.end().result.summaryTr).contains("tuşlarını kullanamadım")
    }

    @Test
    fun `result numbers in different styles`() {
        for (t in listOf("1000", "1.000", "1,000", "1 000")) assertThat(CalculatorKeys.sameNumber(t, "1000")).isTrue()
        assertThat(CalculatorKeys.sameNumber("125×8", "1000")).isFalse()
        assertThat(CalculatorKeys.sameNumber("100", "1000")).isFalse()
        assertThat(CalculatorKeys.sameNumber("12,5", "12.5")).isTrue()
        assertThat(CalculatorKeys.sameNumber("0.333333333", "0.333333")).isTrue()
        assertThat(CalculatorKeys.sameNumber("125", "12.5")).isFalse()
    }

    @Test
    fun `save button is never cancel, share or delete`() {
        fun find(vararg e: UiElement, loose: Boolean = false) = SaveButtonFinder.find(screen("x", *e), loose)?.id
        assertThat(find(button(1, "İptal", 100, 200), button(2, "KAYDET", 980, 200))).isEqualTo(2)
        assertThat(find(button(1, "", 100, 200, "Geri"), button(2, "", 980, 200, "Diğer seçenekler"))).isNull()
        assertThat(find(button(1, "", 100, 200, "Geri"), button(2, "", 980, 200, "Sil"), loose = true)).isNull()
        assertThat(find(button(1, "", 100, 200), button(2, "", 980, 200))).isNull()
        assertThat(find(button(1, "", 100, 200), button(2, "", 980, 200), loose = true)).isEqualTo(2)
        assertThat(find(button(1, "", 500, 900, viewId = "com.x:id/save_button"))).isEqualTo(1)
    }

    // ---- Hata avında bulunanlar ----
    private fun row(id: Int, time: String, on: Boolean, y: Int, extra: String = "") = listOf(
        UiElement(id, "Düğme", "$time $extra".trim(), clickable = true, left = 0, right = 1080, top = y, bottom = y + 200),
        UiElement(id + 1, "Anahtar", "", checked = on, clickable = true, left = 900, right = 1000, top = y + 60, bottom = y + 140),
    )

    @Test
    fun `switch of the next alarm row is not ours`() {
        val list = ScreenObservation(clockApp, null, row(1, "07:00", false, 400) + row(3, "08:00", true, 600), 1080, 2400)
        assertThat(AlarmRows.isOn(list, 7, 0)).isFalse()
        assertThat(AlarmRows.isOn(list, 8, 0)).isTrue()
        assertThat(AlarmRows.isList(list)).isTrue()
        assertThat(AlarmRows.isList(alarmEditor)).isFalse()
        // 12 saatlik yazımda ÖÖ/ÖS ayrı öğe.
        fun half(t: String) = screen(clockApp, label(1, "7:00"), label(2, t), UiElement(3, "Anahtar", "", checked = true, top = 670, bottom = 730))
        assertThat(AlarmRows.isOn(half("PM"), 19, 0)).isTrue()
        assertThat(AlarmRows.isOn(half("PM"), 7, 0)).isFalse()
        assertThat(AlarmRows.isOn(half("ÖÖ"), 7, 0)).isTrue()
    }

    @Test
    fun `old one-time alarm does not prove a daily one`() = runTest {
        fun list(extra: String) = ScreenObservation(clockApp, null, row(1, "09:00", true, 400, extra), 1080, 2400)
        val phone = Phone().apply { alarmOn = true; onExecute = { front = list("Bir kez"); FastOutcome(true, verified = it is FastAction.SetAlarm) } }
        val (events, _) = run(phone, "Her gün saat 9'da ilacımı hatırlat")
        assertThat(events.end().result.verified).isFalse()
        val good = Phone().apply { alarmOn = true; onExecute = { front = list("Her gün"); FastOutcome(true) } }
        assertThat(run(good, "Her gün saat 9'da ilacımı hatırlat").first.end().result.verified).isTrue()
    }

    @Test
    fun `corner icons of the alarm list are never pressed as save`() = runTest {
        val corners = arrayOf(button(20, "", 110, 320), button(21, "", 980, 320))
        val list = ScreenObservation(clockApp, null, row(1, "06:00", true, 600) + corners, 1080, 2400)
        val phone = Phone().apply { onExecute = { front = list; FastOutcome(true) } }
        val (events, _) = run(phone, "Saat 7'ye alarm kur")
        assertThat(phone.performed.filterIsInstance<Action.Tap>()).isEmpty()
        assertThat(events.end().result.verified).isFalse()
    }

    @Test
    fun `alarm for tomorrow is not set when it would ring today`() = runTest {
        val phone = Phone()
        val (events, _) = run(phone, "yarın 23:30'a alarm kur")
        assertThat(phone.executed).isEmpty()
        assertThat(events.end().result.summaryTr).contains("bugün")
    }

    @Test
    fun `note counts as saved only when the editor is left`() = runTest {
        val text = "süt al"
        val editor = screen("com.miui.notes", UiElement(3, "Yazı alanı", text, editable = true, top = 400, bottom = 600, right = 900))
        // Geri tuşu hiçbir şeyi değiştirmedi: "kaydedildi" denmez.
        val stuck = Phone().apply { onExecute = { front = editor; FastOutcome(true) } }
        assertThat(run(stuck, "notlara '$text' yaz").first.end().result.verified).isFalse()
        assertThat(stuck.performed).containsExactly(Action.Back, Action.Back)
        // İlk geri klavyeyi, ikincisi düzenleyiciyi kapattı; not listede.
        val good = Phone().apply { onExecute = { front = editor; FastOutcome(true) } }
        good.onPerform = { if (good.performed.size == 2) good.front = screen("com.miui.notes", label(1, text)) }
        assertThat(run(good, "notlara '$text' yaz").first.end().result.verified).isTrue()
        // Liste başka bir klasörde açıldı: "All"a geçilince not görünür (23 Aralık telefon testi).
        val folder = Phone()
        folder.onExecute = { folder.front = if (it is FastAction.NewNote) editor else screen("com.miui.notes", button(5, "All", 100, 300), label(6, "No notes here yet")); FastOutcome(true) }
        folder.onPerform = { folder.front = if (it is Action.Tap) screen("com.miui.notes", button(5, "All", 100, 300), label(1, text)) else home }
        assertThat(run(folder, "notlara '$text' yaz").first.end().result.verified).isTrue()
        assertThat(folder.performed).containsExactly(Action.Back, Action.Tap(elementId = "5")).inOrder()
        // Açık kalmış eski bir notun içinde aynı söz geçiyor: o not kaydedilmez.
        val old = Phone().apply { onExecute = { front = editor.copy(elements = editor.elements.map { it.copy(text = "pazar: süt al, çay al") }); FastOutcome(true) } }
        val (oldEvents, oldHandedOff) = run(old, "notlara '$text' yaz")
        assertThat(oldEvents.asked()).isEmpty()
        assertThat(oldHandedOff).isTrue()
        // Uygulama seçme penceresi not ekranı değildir.
        val chooser = Phone().apply { onExecute = { front = editor.copy(packageName = "com.android.intentresolver"); FastOutcome(true) } }
        val (events, handedOff) = run(chooser, "notlara '$text' yaz")
        assertThat(events.asked()).isEmpty()
        assertThat(handedOff).isTrue()
    }

    // ---- Rehber, alarm değiştirme, izin, dosya silme ----

    private fun field(id: Int, text: String, y: Int) = UiElement(id, "Yazı alanı", text, editable = true, left = 60, right = 900, top = y - 40, bottom = y + 40)
    private fun contactForm(name: String, phone: String) =
        screen("com.google.android.contacts", button(1, "Save", 950, 150), field(2, name.substringBefore(' '), 600), field(3, name.substringAfter(' '), 750), field(4, phone, 900))

    @Test
    fun `a contact is saved after consent and read back from the phone book`() = runTest {
        var saved = false
        val phone = Phone().apply { onExecute = { front = contactForm("Zeynep Kaya", "0212 000 00 99"); FastOutcome(true) } }
        phone.onPerform = { saved = true; phone.front = screen("com.google.android.contacts", label(1, "Kişi")) }
        val (events, _) = run(phone, "Rehbere Zeynep Kaya adıyla 02120000099 numarasını kaydet", contactSaved = { _, _ -> saved })
        assertThat(events.asked()).containsExactly("Rehbere kaydedeyim mi?")
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "1"))
        assertThat(events.end().result.verified).isTrue()
    }

    /** Emülatörde görüldü: Google Kişiler ad kutularını yardımcı uygulamalara vermiyor. */
    @Test
    fun `a form whose name boxes are hidden from helpers is recognised by its number`() = runTest {
        var saved = false
        val form = screen("com.google.android.contacts", button(1, "Save", 950, 150), field(4, "02120000099", 900))
        val phone = Phone().apply { onExecute = { front = form; FastOutcome(true) } }
        phone.onPerform = { saved = true; phone.front = screen("com.google.android.contacts", label(1, "Kişi")) }
        val (events, _) = run(phone, "Rehbere Zeynep Kaya adıyla 02120000099 numarasını kaydet", contactSaved = { _, _ -> saved })
        assertThat(events.asked()).containsExactly("Rehbere kaydedeyim mi?")
        assertThat((events.last() as AgentEvent.Finished).state).isEqualTo(AgentState.Done)
    }

    @Test
    fun `another contact's open form is never saved`() = runTest {
        for (form in listOf(contactForm("Ali Kaya", "0212 000 00 99"), contactForm("Zeynep Kaya", "0212 111 11 11"))) {
            val phone = Phone().apply { onExecute = { front = form; FastOutcome(true) } }
            val (events, handedOff) = run(phone, "Rehbere Zeynep Kaya adıyla 02120000099 numarasını kaydet")
            assertThat(handedOff).isTrue()
            assertThat(events.asked()).isEmpty()
            assertThat(phone.performed).isEmpty()
        }
    }

    private fun alarmRow(id: Int, time: String, on: Boolean, y: Int, days: String = "") = listOfNotNull(
        UiElement(id, "Metin", time, left = 60, right = 500, top = y - 40, bottom = y + 40),
        UiElement(id + 1, "Anahtar", "", checked = on, clickable = true, left = 900, right = 1000, top = y - 30, bottom = y + 30),
        days.takeIf { it.isNotEmpty() }?.let { UiElement(id + 2, "Metin", it, left = 60, right = 500, top = y + 50, bottom = y + 90) },
    )

    @Test
    fun `an alarm is moved by setting the new one first`() = runTest {
        var old = true
        val new = mutableListOf<FastAction.SetAlarm>()
        fun list() = screen(clockApp, *(alarmRow(1, "06:45", old, 700) + (if (new.isEmpty()) emptyList() else alarmRow(11, "07:15", true, 1000))).toTypedArray())
        val phone = Phone()
        phone.onExecute = {
            if (it is FastAction.SetAlarm) new += it
            phone.front = list()
            FastOutcome(true, verified = it is FastAction.SetAlarm)
        }
        phone.onPerform = { if (it == Action.Tap(elementId = "2")) { assertThat(new).hasSize(1); old = false; phone.front = list() } }
        val (events, _) = run(phone, "06:45 alarmını 7:15 yap")
        assertThat(events.asked()).containsExactly("06:45 alarmını 07:15 yapayım mı?")
        assertThat(new.single().hour to new.single().minute).isEqualTo(7 to 15)
        assertThat(old).isFalse()
        assertThat(events.end().result.verified).isTrue()
    }

    @Test
    fun `an alarm that rings on some days or does not exist is not touched`() = runTest {
        val weekly = Phone().apply { onExecute = { front = screen(clockApp, *alarmRow(1, "06:45", true, 700, "Pzt, Çar").toTypedArray()); FastOutcome(true) } }
        assertThat(run(weekly, "06:45 alarmını 7:15 yap").second).isTrue()
        assertThat(weekly.performed).isEmpty()
        val absent = Phone().apply { onExecute = { front = screen(clockApp, *alarmRow(1, "05:00", true, 700).toTypedArray()); FastOutcome(true) } }
        val (events, _) = run(absent, "06:45 alarmını kapat")
        assertThat(events.end().result.verified).isFalse()
        assertThat(absent.performed.filterIsInstance<Action.Tap>()).isEmpty()
    }

    @Test
    fun `a permission counts as off only when the system says so`() = runTest {
        var asked = 0
        val (events, _) = run(Phone(), "YouTube'un kamera iznini kapat", permissionOn = { ++asked < 5 })
        assertThat(events.end().result.verified).isTrue()
        val (events2, _) = run(Phone(), "YouTube'un kamera iznini kapat", permissionOn = { true })
        assertThat(events2.end().result.verified).isFalse()
        assertThat(events2.end().result.summaryTr).contains("siz dokunun")
    }

    private val files = "com.google.android.documentsui"
    private fun file(id: Int, name: String, y: Int) = UiElement(id, "Düğme", "$name · 5 B", clickable = true, left = 0, right = 1080, top = y - 60, bottom = y + 60)
    private val folder = screen(files, label(1, "Download", 150), file(2, "eski.txt", 700), file(3, "yeni.txt", 900))
    private fun picked(count: String = "1 selected") = screen(files, label(1, count, 150), button(4, "", 900, 150, hint = "Delete"), file(2, "eski.txt", 700), file(3, "yeni.txt", 900))
    private fun question(name: String) = screen(files, label(1, "Delete \"$name\"?", 1000), button(5, "Cancel", 500, 1200), button(6, "OK", 800, 1200))

    private fun deleting(asks: String = "eski.txt", count: String = "1 selected") = Phone().apply {
        onExecute = { if (executed.size == 1) front = folder; FastOutcome(true) }
        onPerform = {
            front = when (it) {
                Action.LongPress(elementId = "2") -> picked(count)
                Action.Tap(elementId = "4") -> question(asks)
                Action.Tap(elementId = "6") -> screen(files, label(1, "Download", 150), file(3, "yeni.txt", 700))
                else -> front
            }
        }
    }

    @Test
    fun `one file is deleted after consent and the folder is read again`() = runTest {
        val phone = deleting()
        val (events, _) = run(phone, "İndirilenler klasöründeki eski.txt dosyasını sil")
        assertThat(events.asked()).containsExactly("\"eski.txt\" dosyasını sileyim mi?")
        assertThat(events.end().result.verified).isTrue()
        assertThat(phone.performed).containsExactly(Action.LongPress(elementId = "2"), Action.Tap(elementId = "4"), Action.Tap(elementId = "6")).inOrder()
    }

    @Test
    fun `no file is deleted without consent, with two files picked or when the phone asks about another file`() = runTest {
        val denied = deleting()
        run(denied, "İndirilenler klasöründeki eski.txt dosyasını sil", ConsentDecision.Deny)
        assertThat(denied.performed.filterIsInstance<Action.Tap>()).isEmpty()
        val two = deleting(count = "2 selected")
        run(two, "İndirilenler klasöründeki eski.txt dosyasını sil")
        assertThat(two.performed.filterIsInstance<Action.Tap>()).isEmpty()
        val other = deleting(asks = "yeni.txt")
        run(other, "İndirilenler klasöründeki eski.txt dosyasını sil")
        assertThat(other.performed).doesNotContain(Action.Tap(elementId = "6"))
        val missing = deleting()
        val (events, _) = run(missing, "İndirilenler klasöründeki yok.txt dosyasını sil")
        assertThat(missing.performed.filterNot { it is Action.Scroll }).isEmpty()
        assertThat(events.end().result.summaryTr).contains("Hiçbir dosya silmedim")
    }

    // ---- Ayar anahtarı ve parlaklık ----
    private fun wifiPanel(on: Boolean, vararg more: UiElement) = screen(
        "com.android.settings", label(1, "Wi\u2011Fi", 300),
        UiElement(2, "Düğme", "Wi\u2011Fi · Bağlı", clickable = true, left = 0, right = 1080, top = 640, bottom = 760),
        UiElement(3, "Anahtar", "", clickable = true, checked = on, left = 900, right = 1000, top = 670, bottom = 730), *more,
    )

    @Test
    fun `wifi switch is tapped on the settings page and read back`() = runTest {
        val phone = Phone().apply { onExecute = { front = wifiPanel(true); FastOutcome(true, detailTr = "Kapatmak için Wi-Fi anahtarına dokunun.") } }
        phone.onPerform = { phone.front = wifiPanel(false) }
        val (events, _) = run(phone, "Wi-Fi’yi kapat")
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "3"))
        assertThat(events.end().result.verified).isTrue()
        assertThat(events.end().result.summaryTr).contains("Wi-Fi kapatıldı.")
    }

    @Test
    fun `a switch that is already right is not tapped and a switch that does not move is not claimed`() = runTest {
        val already = Phone().apply { onExecute = { front = wifiPanel(false); FastOutcome(true) } }
        assertThat(run(already, "Wi-Fi'yi kapat").first.end().result.summaryTr).contains("zaten kapalı")
        assertThat(already.performed).isEmpty()
        val stuck = Phone().apply { onExecute = { front = wifiPanel(true); FastOutcome(true) } }
        assertThat(run(stuck, "Wi-Fi'yi kapat").first.end().result.verified).isFalse()
        assertThat(stuck.performed).hasSize(1)
    }

    @Test
    fun `a switch android hides as unimportant is still found and read back`() = runTest {
        // Liste satırındaki anahtar olağan okumada yoktur (Android onu önemsiz sayar).
        val row = label(1, "Uçak modu", 300)
        fun full(on: Boolean) = screen("com.android.settings", row, UiElement(2, "Anahtar", "", checked = on, left = 900, right = 1000, top = 270, bottom = 330))
        val phone = Phone().apply { onExecute = { front = screen("com.android.settings", row); switches = full(false); FastOutcome(true) } }
        phone.onPerform = { phone.switches = full(true) }
        val end = run(phone, "Uçak modunu aç").first.end()
        assertThat(phone.performed).containsExactly(Action.Tap(elementId = "2"))
        assertThat(end.result.verified).isTrue()
    }

    @Test
    fun `switches are found under the names android uses in turkish`() {
        // Adlar Android'in kendi Türkçe metinleridir (Settings, values-tr).
        val names = SettingSwitch.NAMES + (null to SettingSwitch.WIFI)
        mapOf(
            null to listOf("Kablosuz", "Kablosuz bağlantıyı kullan"),
            FastPath.Feature.Bluetooth to listOf("Bluetooth", "Bluetooth'u kullan"),
            FastPath.Feature.Location to listOf("Konumu kullan"),
            FastPath.Feature.Airplane to listOf("Uçak modu"),
            FastPath.Feature.DarkMode to listOf("Koyu tema", "Koyu temayı kullan"),
            FastPath.Feature.BatterySaver to listOf("Pil Tasarrufu", "Pil Tasarrufu'nu kullan", "Pil tasarrufunu kullan"),
            FastPath.Feature.Nfc to listOf("NFC", "NFC'yi kullan"),
            FastPath.Feature.Rotation to listOf("Ekranı otomatik döndür", "Otomatik döndürmeyi kullan"),
        ).forEach { (feature, texts) ->
            texts.forEach { t ->
                val s = screen("com.android.settings", label(1, t, 700), UiElement(3, "Anahtar", "", clickable = true, checked = true, left = 900, right = 1000, top = 670, bottom = 730))
                assertThat(SettingSwitch.find(s, names.getValue(feature))?.id to t).isEqualTo(3 to t)
            }
        }
        val other = screen("com.android.settings", label(1, "Kablosuz hotspot'u kullan", 700), UiElement(3, "Anahtar", "", clickable = true, checked = true, left = 900, right = 1000, top = 670, bottom = 730))
        assertThat(SettingSwitch.find(other, SettingSwitch.WIFI)).isNull()
    }

    @Test
    fun `two switches with the same name are left to the user`() = runTest {
        val two = wifiPanel(true, UiElement(4, "Anahtar", "Wi-Fi", clickable = true, checked = true, left = 900, right = 1000, top = 1270, bottom = 1330))
        val phone = Phone().apply { onExecute = { front = two; FastOutcome(true, detailTr = "Kapatmak için Wi-Fi anahtarına dokunun.") } }
        val end = run(phone, "Wi-Fi'yi kapat").first.end()
        assertThat(phone.performed).isEmpty()
        assertThat(end.result.verified).isFalse()
        assertThat(end.result.summaryTr).contains("anahtarına dokunun")
    }

    @Test
    fun `brightness goes to the asked percent and is not claimed without a slider`() = runTest {
        val phone = Phone().apply { slider = 0.87f }
        assertThat(run(phone, "Ekran parlaklığını yüzde 20'ye düşür").first.end().result.verified).isTrue()
        assertThat(phone.slider).isWithin(0.001f).of(0.2f)
        assertThat(run(phone, "Ekran parlaklığını artır").first.end().result.verified).isTrue()
        assertThat(phone.slider).isWithin(0.001f).of(0.45f)
        assertThat(run(Phone(), "Ekran parlaklığını azalt").first.end().result.verified).isFalse()
    }
}
