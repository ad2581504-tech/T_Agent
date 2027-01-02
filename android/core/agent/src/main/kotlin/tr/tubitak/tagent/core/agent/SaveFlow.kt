package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel
import tr.tubitak.tagent.core.model.ScrollDirection
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.core.model.TaskResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Alarm, takvim, not ve hesap makinesi: yapay zekâ olmadan, işi **sonuna kadar** götüren akışlar.
 *
 * Bazı telefonlarda (Xiaomi) sistem komutu yalnızca dolu bir düzenleme ekranı açar; Kaydet'e (✓) basılmadan
 * alarm da randevu da oluşmaz. Bu akış ekranı bekler, onay alır, kaydeder ve sonucu yeniden okur. Sonuç
 * görülmediyse "kuruldu / kaydedildi" denmez.
 *
 * Güvenlik kuralı değişmez: başka bir uygulamada düğmeye basmadan önce kullanıcıya sorulur.
 */
class SaveFlow(
    private val executor: FastActionExecutor,
    private val device: DeviceController,
    /** Telefonun sıradaki alarmı bu saatte mi (sistemden okunur)? */
    private val nextAlarmIs: (hour: Int, minute: Int) -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val consentTimeoutMs: Long = 180_000,
    private val pollMs: Long = 250,
    private val log: (String) -> Unit = {},
    /** Rehber kaydında bu ad ve numara var mı? Rehber izni yoksa `null`. */
    private val contactSaved: suspend (name: String, phone: String) -> Boolean? = { _, _ -> null },
    /** Uygulamada bu izin açık mı (sistem kaydından)? Uygulama bulunamadıysa `null`. */
    private val permissionOn: suspend (FastAction.RevokePermission) -> Boolean? = { null },
    /** Ayar şu an açık mı, telefonun kendi kaydından (izin gerekmeden okunabiliyorsa)? Bilinmiyorsa `null`. */
    private val settingOn: (FastAction) -> Boolean? = { null },
) {
    private val pending = ConcurrentHashMap<String, CompletableDeferred<ConsentDecision>>()
    private val ids = AtomicInteger(0)

    private class Stop(val state: AgentState, val reason: String) : Exception(reason)

    /** Görevin sonucu. [verified] yalnızca sonuç telefondan geri okunduysa. */
    private class Outcome(val verified: Boolean, val summary: String, val evidence: String? = null)

    fun handles(action: FastAction): Boolean =
        action is FastAction.SetAlarm || action is FastAction.CalendarEvent || action is FastAction.NewNote || action is FastAction.Calculate ||
            action is FastAction.AddContact || action is FastAction.ChangeAlarm || action is FastAction.RevokePermission || action is FastAction.DeleteFile ||
            action is FastAction.Wifi || action is FastAction.Brightness || action is FastAction.ScreenTimeout || action is FastAction.Panel && action.feature in SettingSwitch.NAMES

    /** [handOff]: akış hiçbir şey kaydetmeden ilerleyemezse görev yapay zekâya bırakılır. */
    fun run(command: FastCommand, killSwitch: KillSwitch, handOff: suspend FlowCollector<AgentEvent>.(doneSteps: Int) -> Unit): Flow<AgentEvent> = flow {
        val started = clock()
        val run = Run(this, killSwitch)
        emit(AgentEvent.StateChanged(AgentState.Acting))
        emit(AgentEvent.Notice("Hazır komut: modele sormadan hemen yapıyorum."))
        try {
            val out = when (val a = command.action) {
                is FastAction.SetAlarm -> run.alarm(a, command)
                is FastAction.CalendarEvent -> run.calendar(a, command)
                is FastAction.NewNote -> run.note(a)
                is FastAction.Calculate -> run.calculate(a, command)
                is FastAction.AddContact -> run.contact(a, command)
                is FastAction.ChangeAlarm -> run.changeAlarm(a, command)
                is FastAction.RevokePermission -> run.revoke(a, command)
                is FastAction.DeleteFile -> run.deleteFile(a, command)
                is FastAction.Wifi -> run.toggle(a, a.on, "Wi-Fi", SettingSwitch.WIFI, command)
                is FastAction.Panel -> run.toggle(a, a.on, a.feature.labelTr, SettingSwitch.NAMES.getValue(a.feature), command)
                is FastAction.Brightness -> run.brightness(a, command)
                is FastAction.ScreenTimeout -> run.screenTimeout(a, command)
                else -> error("desteklenmeyen akış")
            }
            if (out == null) {
                run.end(StepStatus.Skipped)
                handOff(run.step)
                return@flow
            }
            run.end(StepStatus.Succeeded)
            log("hazır akış ${command.id.substringBefore(':')}: bitti (doğrulandı=${out.verified})")
            emit(AgentEvent.StateChanged(AgentState.Done))
            emit(
                AgentEvent.Finished(
                    AgentState.Done,
                    TaskResult(out.verified, "${out.summary} (Hazır komut; modele sorulmadı.)", out.evidence.takeIf { out.verified }, run.step, clock() - started),
                ),
            )
        } catch (s: Stop) {
            log("hazır akış ${command.id.substringBefore(':')}: ${s.state.name}: ${logSafe(s.reason)}")
            run.end(if (s.state == AgentState.Stopped) StepStatus.Skipped else StepStatus.Failed)
            emit(AgentEvent.StateChanged(s.state))
            emit(AgentEvent.Finished(s.state, TaskResult(false, s.reason, null, run.step, clock() - started)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Beklenmeyen bir telefon hatası uygulamayı ve yardımcı hizmeti çökertmesin.
            log("hazır akış ${command.id.substringBefore(':')}: beklenmeyen hata ${e::class.simpleName}")
            run.end(StepStatus.Failed)
            emit(AgentEvent.StateChanged(AgentState.Failed))
            emit(AgentEvent.Finished(AgentState.Failed, TaskResult(false, "Telefon bu komutu uygulayamadı. Lütfen yeniden deneyin.", null, run.step, clock() - started)))
        }
    }

    private inner class Run(private val out: FlowCollector<AgentEvent>, private val killSwitch: KillSwitch) {
        var step = 0
            private set
        private var open = false

        suspend fun begin(label: String, action: Action = Action.SystemCommand("save-flow", label)) {
            checkStop()
            end(StepStatus.Succeeded)
            step++
            open = true
            out.emit(AgentEvent.StepStarted(StepInfo(step, action, label)))
        }

        suspend fun end(status: StepStatus) {
            if (open) out.emit(AgentEvent.StepFinished(step, status))
            open = false
        }

        private fun checkStop() {
            if (killSwitch.isActive) throw Stop(AgentState.Stopped, "Görevi siz durdurdunuz.")
        }

        private suspend fun execute(action: FastAction): FastOutcome {
            val r = executor.execute(action)
            if (!r.success) throw Stop(AgentState.Failed, r.detailTr ?: "Telefon bu komutu uygulayamadı.")
            return r
        }

        /** Yalnızca bakmak için ekran açar: açılamazsa yapılmış iş başarısız sayılmaz. */
        private suspend fun show(action: FastAction) { executor.execute(action) }

        // ---- Alarm ----

        suspend fun alarm(a: FastAction.SetAlarm, c: FastCommand): Outcome? {
            val time = "%02d:%02d".format(a.hour, a.minute)
            // Gece yarısından sonra "yarın sabah" zaten birkaç saat sonrasıdır; gündüz söylenen "yarın" ise bugün çalmamalı.
            val now = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalTime()
            if (a.tomorrow && !a.daily && now.hour >= 5 && now < LocalTime.of(a.hour, a.minute)) {
                throw Stop(AgentState.Failed, "Alarmı kurmadım: saat $time henüz geçmediği için telefon yarın değil bugün çaldırırdı. Bugün $time geçince tekrar isteyin ya da \"takvime yarın saat $time … ekle\" deyin.")
            }
            begin(c.intentTr)
            val alreadySet = nextAlarmIs(a.hour, a.minute)
            val first = execute(a)
            // Her gün tekrarlanan alarm: aynı saatte zaten başka bir alarm varsa bu kanıt yetmez, listeye bakılır.
            // Ekranda göremediğimiz alarmı telefonun "sıradaki alarm" kaydı gösteriyorsa kurulmuştur; istekten önce de orada duruyorsa kanıt değildir.
            fun inSystem() = !alreadySet && nextAlarmIs(a.hour, a.minute)
            if (first.verified && !(a.daily && alreadySet)) {
                // Etiketli alarmda "sıradaki alarm" kaydı yetmedi: kurulmuş görünüp listede olmayan alarm ölçüldü. Listeye de bakılır.
                if (a.label == null && !alreadySet || !device.isReady) return Outcome(true, c.summaryTr, first.detailTr)
                begin("Alarm listesinde kontrol et")
                return when (inAlarmList { it.isClock() && AlarmRows.isOn(it, a.hour, a.minute) && (!a.daily || AlarmRows.repeats(it, a.hour, a.minute)) }) {
                    true -> listed(c, time)
                    // Liste okunamadı: telefonun kaydı tek kanıttır.
                    null -> if (alreadySet) Outcome(false, NOT_SEEN_ALARM.format(time)) else Outcome(true, c.summaryTr, first.detailTr)
                    false -> Outcome(false, NOT_SEEN_ALARM.format(time))
                }
            }
            if (!device.isReady) {
                execute(a.copy(showUi = true))
                return Outcome(false, "Saat uygulamasını $time için açtım. Ekranda Kaydet ya da ✓ varsa ona dokunun; alarm ancak o zaman kurulur.")
            }
            begin("Alarmın kurulduğunu kontrol et")
            // Alarm listesindeki köşe simgeleri (ayarlar, menü) Kaydet sanılmasın.
            fun editor(s: ScreenObservation) = s.isClock() && !AlarmRows.isList(s) && SaveButtonFinder.find(s, allowUnlabelled = true) != null
            // Aynı saatte eskiden kalma tek seferlik alarm, "her gün" isteğinin kanıtı değildir.
            fun isSet(s: ScreenObservation) = s.isClock() && AlarmRows.isOn(s, a.hour, a.minute) && (!a.daily || AlarmRows.repeats(s, a.hour, a.minute))
            var screen = waitFor(1_200) { editor(it) }
            if (screen == null) {
                // Telefon alarmı çoğu kez sessizce kurmuştur. Listenin tamamına bakılmadan "kaydedeyim mi?" diye sorulmaz:
                // Xiaomi'de yeni alarm ilk ekranda görünmüyordu, kurulmuş alarm için onay istenip ikincisi kaydediliyordu.
                when (inAlarmList { isSet(it) }) {
                    true -> return listed(c, time)
                    null -> return if (inSystem()) listed(c, time) else Outcome(false, NOT_SEEN_ALARM.format(time))
                    false -> Unit
                }
                // Alarm listede yok: düzenleme ekranını göstererek yeniden iste.
                execute(a.copy(showUi = true))
                screen = waitFor(4_000) { editor(it) || isSet(it) }
                    ?: return if (inSystem()) listed(c, time) else Outcome(false, "Saat uygulamasını $time için açtım ama alarmın kurulduğunu göremedim. Lütfen ekrandan kontrol edin.")
                if (isSet(screen)) return listed(c, time)
            }
            // Açık kalmış başka bir alarmın ekranı olabilir.
            fun requireApproved(s: ScreenObservation?) {
                if (s == null || AlarmRows.editsOther(s, a.hour, a.minute)) {
                    throw Stop(AgentState.Failed, "Alarmı kaydetmedim: açık olan alarm ekranında $time yazmıyor. Daha önceden açık kalmış bir alarm olabilir. Onu kaydedip ya da kapatıp yeniden isteyin.")
                }
            }
            requireApproved(screen)
            consent("$time alarmını kaydedeyim mi?", "Saat uygulamasında Kaydet (✓) düğmesine basacağım.", "Alarmı kaydetmedim. Düzenleme ekranı açık duruyor.")
            begin("Alarmı kaydet")
            requireApproved(waitFor(6_000) { editor(it) })
            pressSave(allowUnlabelled = true) { editor(it) && !AlarmRows.editsOther(it, a.hour, a.minute) }
            if (waitFor(2_500) { !(a.daily && alreadySet) && nextAlarmIs(a.hour, a.minute) || isSet(it) } == null) {
                if (inAlarmList { isSet(it) } != true && !inSystem()) {
                    return Outcome(false, "Kaydet'e bastım ama ${if (a.daily) "her gün tekrarlanan " else ""}$time alarmını listede göremedim. Lütfen alarm listesine bakın.")
                }
            }
            return listed(c, time)
        }

        /** Alarm listesinin tamamında [ok] var mı? Liste okunamadıysa ya da sonuna varılamadıysa `null`. */
        private suspend fun inAlarmList(ok: (ScreenObservation) -> Boolean): Boolean? {
            show(FastAction.OpenApp("clock"))
            if (waitFor(3_000, ok) != null) return true
            var s = waitFor(0) { it.isClock() && AlarmRows.isList(it) } ?: return null
            // Önce aşağı, sonra (liste ortasından açıldıysa) yukarı; ekran değişmeyince o uca varılmıştır.
            for (direction in listOf(ScrollDirection.Down, ScrollDirection.Up)) {
                var moves = 0
                while (true) {
                    if (++moves > MAX_LIST_MOVES) return null
                    checkStop()
                    device.perform(Action.Scroll(direction))
                    delay(SCROLL_SETTLE_MS)
                    val next = device.observeDeep()?.takeIf { it.isClock() } ?: return null
                    if (ok(next)) return true
                    if (next.sameList(s)) break
                    s = next
                }
            }
            return false
        }

        private fun listed(c: FastCommand, time: String) = Outcome(true, c.summaryTr, "$time alarmı telefonda açık görünüyor.")

        private fun ScreenObservation.isClock() = isOther() && packageName?.contains("clock") == true

        // ---- Takvim ----

        suspend fun calendar(a: FastAction.CalendarEvent, c: FastCommand): Outcome? {
            begin(c.intentTr)
            val opened = execute(a)
            val manual = Outcome(false, "Takvim \"${a.title}\" etkinliğiyle açıldı. Kaydetmek için Kaydet'e (✓) dokunun.")
            if (!device.isReady) return manual
            // Başlık kaydırılıp görünmez olabilir (Android 8 takvimi): takvim uygulamasında yazı alanı + Kaydet de yeter.
            fun editor(s: ScreenObservation) = s.isOther() && s.elements.any { it.editable } &&
                (s.elements.any { it.editable && MessageText.contains(it.text, a.title) } ||
                    s.packageName!!.contains("calendar") && SaveButtonFinder.find(s, allowUnlabelled = true) != null)
            val screen = waitFor(6_000) { editor(it) }
            if (screen == null) {
                log("takvim: düzenleme ekranı görülmedi (${opened.detailTr.orEmpty().take(40)})")
                if (waitFor(0) { s -> s.isOther() && s.elements.any { e -> ADD_ACCOUNT.containsMatchIn(MessageText.fold("${e.text} ${e.hint.orEmpty()}")) } } != null) {
                    throw Stop(AgentState.Failed, "Takviminizde hesap yok; önce hesap ekleyin. Etkinliği kaydetmedim.")
                }
                return Outcome(false, "Takvimi açtım ama \"${a.title}\" etkinliğinin formunu göremedim; kaydetmedim. Takviminizde hesap yoksa önce hesap ekleyin. Form ekrandaysa Kaydet'e (✓) dokunun.")
            }
            // Açık kalmış eski bir form öne gelebilir: ekrandaki başlık, gün ve saat onaylanacak olanla aynı olmalı.
            val day = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(a.dayOffset.toLong())
            fun approved(s: ScreenObservation) = s.packageName == screen.packageName && editor(s) && EventForm.matches(s, a.title, day, a.hour, a.minute)
            suspend fun requireApproved() {
                if (waitFor(2_500) { approved(it) } != null) return
                // Klavye açılınca başlık yukarı kaymış olabilir.
                device.perform(Action.Scroll(ScrollDirection.Up))
                if (waitFor(1_500) { approved(it) } != null) return
                log("takvim: form istenenle aynı değil ya da okunamadı")
                throw Stop(
                    AgentState.Failed,
                    "Takvime kaydetmedim: açık olan etkinlik formunda \"${c.intentTr.removePrefix("Takvime ekle: ")}\" yazdığını göremedim. " +
                        "Daha önceden açık kalmış bir form olabilir. O formu kaydedip ya da kapatıp yeniden isteyin.",
                )
            }
            requireApproved()
            consent("Takvime kaydedeyim mi?", c.intentTr.removePrefix("Takvime ekle: "), "Takvime kaydetmedim. Düzenleme ekranı açık duruyor.")
            begin("Etkinliği kaydet")
            requireApproved()
            pressSave(allowUnlabelled = true) { approved(it) }
            if (waitFor(5_000) { !editor(it) } == null) {
                throw Stop(AgentState.Failed, "Kaydet'e bastım ama düzenleme ekranı kapanmadı; etkinlik kaydedilmemiş olabilir. Ekrana bakıp Kaydet'e (✓) kendiniz dokunun.")
            }
            begin("Takvimde kontrol et")
            show(FastAction.ShowCalendarDay(a.dayOffset, a.hour, a.minute, screen.packageName.orEmpty()))
            val seen = waitFor(5_000) { s -> s.isOther() && s.elements.any { !it.editable && MessageText.contains("${it.text} ${it.hint.orEmpty()}", a.title) } }
            return if (seen != null) {
                Outcome(true, c.summaryTr, "\"${a.title}\" takvimde görünüyor.")
            } else {
                // Bazı takvimler etkinlikleri resim gibi çizer, yazısı okunamaz: kaydın kabul edildiği söylenir, "göründü" denmez.
                Outcome(false, "\"${a.title}\" için Kaydet'e bastım, takvim düzenleme ekranını kapattı. O günü açtım ama yazısını okuyamadım; lütfen bir göz atın.")
            }
        }

        // ---- Not ----

        suspend fun note(a: FastAction.NewNote): Outcome? {
            begin("Not uygulamasını yazınızla aç")
            val opened = execute(a)
            if (!device.isReady) return Outcome(false, "Not uygulaması yazınızla açıldı. ${opened.detailTr.orEmpty()}".trim())
            // Uzun ya da çok satırlı notta ilk satır yeterli kanıttır.
            val probe = a.text.lineSequence().first().take(60)
            fun open(s: ScreenObservation) = s.isOther() && s.elements.any { it.editable && MessageText.contains(it.text, probe) }
            // Açık kalmış başka bir notun içinde bu söz geçebilir: yazı alanı istenenin aynısı olmalı.
            fun editing(s: ScreenObservation) = s.isOther() && s.elements.any { it.editable && MessageText.fold(it.text) == MessageText.fold(a.text) }
            fun listed(s: ScreenObservation) = s.isOther() && !open(s) && s.elements.any { MessageText.contains(it.text, probe) } && SaveButtonFinder.find(s, allowUnlabelled = false) == null
            val editor = waitFor(5_000) { editing(it) }
            if (editor == null) {
                // Hiçbir şey yazılmadı: uygulama açık, işi yapay zekâ sürdürsün.
                log("not: yazı ekranda görülmedi, yapay zekâya bırakıldı")
                checkStop()
                return null
            }
            consent("Bu notu kaydedeyim mi?", a.text.take(300), "Notu kaydetmedim. Yazınız not uygulamasında açık duruyor.")
            begin("Notu kaydet")
            val now = waitFor(6_000) { it.packageName == editor.packageName && editing(it) } ?: throw Stop(AgentState.Failed, "Not ekranı kapandı; not kaydedilmemiş olabilir.")
            val save = SaveButtonFinder.find(now, allowUnlabelled = false)
            val seen = if (save != null) {
                pressSave(allowUnlabelled = false) { it.packageName == editor.packageName && editing(it) }
                // Bastığımız düğme kalktı ve yazı aynı uygulamada duruyor: kaydedildi (yazı alanı açık kalabilir).
                waitFor(2_000) { listed(it) || it.packageName == editor.packageName && editing(it) && SaveButtonFinder.find(it, allowUnlabelled = false) == null }
            } else {
                // Düğme yoksa uygulama notu çıkarken kendisi kaydeder (Keep, Xiaomi Notlar). İlk geri yalnızca klavyeyi kapatabilir.
                var presses = 0
                while (presses < 2 && (presses == 0 || waitFor(1_200) { !editing(it) } == null)) {
                    checkStop()
                    if (!device.perform(Action.Back).success) throw Stop(AgentState.Failed, "Notu kaydedemedim. Yazınız ekranda duruyor; Kaydet'e (✓) kendiniz dokunun.")
                    presses++
                }
                waitFor(1_500) { listed(it) }
            }
            if (seen == null) {
                show(FastAction.OpenApp("notes"))
                if (waitFor(2_500) { listed(it) } == null && !inAllNotes { listed(it) }) return Outcome(false, "Notu yazıp ${if (save != null) "Kaydet'e bastım" else "kaydedilsin diye geri çıktım"} ama not listesinde göremedim. Lütfen ekrandan kontrol edin.")
            }
            return Outcome(true, "Notunuz kaydedildi.", "Not ekranda görünüyor: \"${probe.take(40)}\"")
        }

        /** Not uygulaması başka bir klasörde açıldıysa "Tümü"ne geçip bakar, sonra önceki klasöre döner: özel klasörlerdeki notlar ekranda kalmasın. */
        private suspend fun inAllNotes(ok: (ScreenObservation) -> Boolean): Boolean {
            val before = waitFor(0) { it.isOther() } ?: return false
            val all = before.elements.firstOrNull { !it.editable && MessageText.fold(it.text) in ALL_NOTES } ?: return false
            // Hangi klasörden gelindiği bilinmiyorsa geri dönülemez: "Tümü"ne hiç geçilmez.
            val folder = before.elements.firstOrNull { it.selected && !it.editable && it.text.isNotBlank() }?.text ?: return false
            if (folder == all.text) return false
            val seen = device.perform(Action.Tap(elementId = all.id.toString())).success && waitFor(2_500, ok) != null
            waitFor(500) { s -> s.elements.any { it.text == folder && it.clickable } }?.let { s ->
                device.perform(Action.Tap(elementId = s.elements.first { it.text == folder && it.clickable }.id.toString()))
            }
            // Geri dönülemediyse özel notlar ekranda kalmasın.
            if (waitFor(1_500) { s -> s.elements.any { it.selected && it.text == folder } } == null) device.perform(Action.Home)
            return seen
        }

        // ---- Hesap makinesi ----

        suspend fun calculate(a: FastAction.Calculate, c: FastCommand): Outcome? {
            begin("Hesap makinesini aç", Action.OpenApp("calculator"))
            val answer = Outcome(true, "${a.text}. Sonucu telefonda hesapladım; hesap makinesinin tuşlarını kullanamadım.", a.text)
            if (!device.isReady || !executor.execute(FastAction.OpenApp("calculator")).success) return answer
            val screen = waitFor(4_000) { s -> s.isOther() && a.keys.all { CalculatorKeys.find(s.elements, it) != null } && CalculatorKeys.find(s.elements, '=') != null }
                ?: return answer
            consent("${screen.appLabel ?: "Hesap Makinesi"} uygulamasında işlem yapayım mı?", "${a.keys} için tuşlara basacağım.", "Hesap makinesinde işlem yapmadım.")
            begin(c.intentTr)
            // Onay sırasında ekran değişmiş olabilir: tuşları yeniden bul.
            val keys = waitFor(6_000) { s -> s.packageName == screen.packageName && a.keys.all { CalculatorKeys.find(s.elements, it) != null } } ?: return answer
            val taps = listOfNotNull(CalculatorKeys.clear(keys.elements)) + (a.keys + "=").map { CalculatorKeys.find(keys.elements, it) ?: return answer }
            for (key in taps) {
                checkStop()
                if (!device.perform(Action.Tap(elementId = key.id.toString())).success) return answer
                delay(KEY_GAP_MS)
            }
            begin("Sonucu ekranda kontrol et")
            return if (waitFor(2_500) { s -> s.packageName == screen.packageName && CalculatorKeys.shows(s.elements, a.result) } != null) {
                Outcome(true, "${a.text}.", "Hesap makinesinde sonuç görünüyor.")
            } else {
                Outcome(false, "${a.text}. Bu sonucu telefonda hesapladım; hesap makinesinin ekranında aynı sonucu göremedim.")
            }
        }

        // ---- Rehber ----

        suspend fun contact(a: FastAction.AddContact, c: FastCommand): Outcome? {
            begin(c.intentTr)
            if (contactSaved(a.name, a.phone) == true) return Outcome(true, "${a.name} bu numarayla zaten rehberde.", "Kişi telefonun rehber kaydında var.")
            execute(a)
            if (!device.isReady) return Outcome(false, "Rehber \"${a.name}\" bilgileriyle açıldı. Kaydet'e dokunun.")
            val words = MessageText.fold(a.name).split(' ')
            fun digits(s: String) = s.filter(Char::isDigit)
            fun sameNumber(s: String) = digits(s).takeLast(10) == digits(a.phone).takeLast(10)
            // Açık kalmış başka bir form kaydedilmesin: ad formda olmalı, görünen numara da istenen numara olmalı.
            // Google Kişiler ad kutularını yardımcı uygulamalardan gizleyebiliyor: formda yalnızca istenen numara okunuyorsa da o formdur.
            fun editor(s: ScreenObservation): Boolean {
                if (!s.isOther()) return false
                val fields = s.elements.filter { it.editable && it.text.isNotBlank() }
                val typed = fields.flatMap { MessageText.fold(it.text).split(' ') }
                return (words.all { it in typed } || fields.isNotEmpty() && fields.all { sameNumber(it.text) }) && fields.none { digits(it.text).length >= 7 && !sameNumber(it.text) }
            }
            // Kapalı duran rehber yavaş telefonda 5-6 saniyede açılıyor.
            if (waitFor(12_000) { editor(it) && SaveButtonFinder.find(it, allowUnlabelled = true) != null } == null) {
                // Tanılama: yalnızca kutu sayısı ve yazı uzunlukları (kişisel içerik değil).
                val s = device.observeDeep()
                log(
                    "rehber: dolu form görülmedi, yapay zekâya bırakıldı · ${s?.packageName} · kaydet ${s?.let { SaveButtonFinder.find(it, allowUnlabelled = true) } != null} · " +
                        s?.elements.orEmpty().take(30).joinToString(" ") { "${it.role.take(4)}${if (it.editable) "*" else ""}${it.text.length}/${it.hint?.length ?: 0}" },
                )
                checkStop()
                return null
            }
            fixDoubledName(a.name) { editor(it) }
            consent("Rehbere kaydedeyim mi?", "${a.name} · ${a.phone}", "Rehbere kaydetmedim. Form açık duruyor.")
            begin("Kişiyi kaydet")
            pressSave(allowUnlabelled = true) { editor(it) }
            val closed = waitFor(5_000) { !editor(it) } != null
            begin("Rehberde kontrol et")
            repeat(6) {
                checkStop()
                if (contactSaved(a.name, a.phone) == true) return Outcome(true, c.summaryTr, "Kişi telefonun rehber kaydında görünüyor.")
                delay(500)
            }
            if (!closed) throw Stop(AgentState.Failed, "Kaydet'e bastım ama form kapanmadı; kişi kaydedilmemiş olabilir. Lütfen ekrana bakın.")
            val seen = waitFor(1_500) { s -> s.isOther() && s.elements.any { !it.editable && MessageText.contains(it.text, a.name) && !ContactNames.doubled(listOf(it.text), a.name) } } != null
            return if (seen) Outcome(true, c.summaryTr, "\"${a.name}\" rehber uygulamasında görünüyor.")
            else Outcome(false, "Kaydet'e bastım, form kapandı ama \"${a.name}\" kişisini ekranda göremedim. Lütfen rehbere bakın.")
        }

        /**
         * Bazı rehberler (MIUI 14) tam adı ad kutusuna yazıp soyadını bir de kendi kutusuna koyuyor: "Ayşe Deneme Deneme" kaydoluyordu.
         * Ad formda fazladan geçiyorsa kaydetmeden önce kutular düzeltilir; düzelmezse kaydedilmez.
         */
        private suspend fun fixDoubledName(name: String, editor: (ScreenObservation) -> Boolean) {
            val s = waitFor(0, editor) ?: return
            val boxes = ContactNames.boxes(s, name)
            if (!ContactNames.doubled(boxes.map { it.text }, name)) return
            begin("İki kez yazılmış adı düzelt")
            ContactNames.fixes(boxes, name).forEach { (box, text) -> device.perform(Action.TypeText(text, box.id.toString())) }
            if (waitFor(2_500) { editor(it) && !ContactNames.doubled(ContactNames.boxes(it, name).map { b -> b.text }, name) } == null) {
                throw Stop(AgentState.Failed, "Rehbere kaydetmedim: rehber formu adı iki kez yazdı ve düzeltemedim. Form açık duruyor; adı düzeltip Kaydet'e siz dokunun.")
            }
        }

        // ---- Kurulu alarmı kapat / saatini değiştir ----

        suspend fun changeAlarm(a: FastAction.ChangeAlarm, c: FastCommand): Outcome? {
            val time = "%02d:%02d".format(a.hour, a.minute)
            begin("Alarm listesinde $time alarmını bul")
            if (!device.isReady) throw Stop(AgentState.Failed, device.notReadyReasonTr)
            when (inAlarmList { AlarmRows.switches(it, a.hour, a.minute).isNotEmpty() }) {
                null -> return null
                false -> throw Stop(AgentState.Failed, "Alarm listesinin tamamına baktım, $time alarmı yok. Hiçbir alarmı değiştirmedim.")
                true -> Unit
            }
            val list = waitFor(1_500) { AlarmRows.switches(it, a.hour, a.minute).size == 1 }
            // Aynı saatte birden çok alarm ya da yalnızca bazı günler çalan alarm: hangisi olduğuna tahminle karar verilmez.
            if (list == null || a.to != null && AlarmRows.someDays(list, a.hour, a.minute)) return null
            val wasOn = AlarmRows.switches(list, a.hour, a.minute).single().checked == true
            if (a.to == null && !wasOn) return Outcome(true, "$time alarmı zaten kapalı.", "Alarm listesinde $time kapalı görünüyor.")
            if (a.to == null) {
                consent("$time alarmını kapatayım mı?", "Alarm silinmez, listede kapalı durur.", "Alarmı kapatmadım.")
            } else {
                val new = "%02d:%02d".format(a.to.first, a.to.second)
                consent("$time alarmını $new yapayım mı?", "$new için alarm kurup $time alarmını kapatacağım. Eski alarm silinmez, listede kapalı durur.", "Alarmı değiştirmedim.")
                // Önce yenisi kurulur: bir aksilikte kullanıcı alarmsız kalmasın.
                val set = alarm(FastAction.SetAlarm(a.to.first, a.to.second, daily = AlarmRows.everyDay(list, a.hour, a.minute)), c)
                if (set?.verified != true) return Outcome(false, "${set?.summary ?: "$new alarmını kuramadım."} $time alarmına dokunmadım.")
            }
            if (wasOn) {
                begin("$time alarmını kapat")
                if (inAlarmList { AlarmRows.switches(it, a.hour, a.minute).size == 1 } != true) return Outcome(false, "$time alarmını listede yeniden bulamadım; açık kalmış olabilir. Lütfen alarm listesine bakın.")
                val now = waitFor(2_000) { AlarmRows.switches(it, a.hour, a.minute).size == 1 }
                val switch = now?.let { AlarmRows.switches(it, a.hour, a.minute).single() }
                if (switch?.checked == true) device.perform(Action.Tap(elementId = switch.id.toString()))
                if (waitFor(3_000) { s -> AlarmRows.switches(s, a.hour, a.minute).let { it.isNotEmpty() && it.none { e -> e.checked == true } } } == null) {
                    return Outcome(false, "$time alarmının anahtarına dokundum ama kapandığını göremedim. Lütfen alarm listesine bakın.")
                }
            }
            return Outcome(true, c.summaryTr, "Alarm listesinde $time kapalı görünüyor.")
        }

        // ---- Ayar anahtarı (Wi-Fi, Bluetooth …) ----

        /** Android bu ayarları uygulamalara değiştirtmez: ayarın sayfası açılır, anahtarına dokunulur, son durumu ekrandan okunur. */
        suspend fun toggle(a: FastAction, on: Boolean, label: String, names: List<String>, c: FastCommand): Outcome {
            begin(c.intentTr)
            val opened = execute(a)
            if (opened.verified) return Outcome(true, opened.sayTr ?: opened.detailTr.orEmpty(), opened.detailTr)
            val yours = Outcome(false, listOfNotNull(c.summaryTr, opened.detailTr).joinToString(" "))
            val state = if (on) "açık" else "kapalı"
            val already = Outcome(true, "$label zaten $state.", "Telefonun kaydında $state görünüyor.")
            if (settingOn(a) == on) return already
            if (!device.isReady) return yours
            fun switch(s: ScreenObservation) = if (s.isOther()) SettingSwitch.find(s, names) else null
            val changed = "$label ${if (on) "açıldı" else "kapatıldı"}."
            val s = waitFor(4_000) { switch(it) != null }
            if (s != null) {
                if (settingOn(a) == null && switch(s)!!.checked == on) return Outcome(true, "$label zaten $state.", "Ayar sayfasında $state görünüyor.")
                begin("$label anahtarına dokun")
                checkStop()
                val tapped = device.perform(Action.Tap(elementId = switch(s)!!.id.toString())).success
                if (reads(a, on, 6_000) { device.observeDeep()?.let { switch(it)?.checked } }) return Outcome(true, changed, "Telefonda $state görünüyor.")
                log("ayar anahtarı $label: bulundu, dokunma ${if (tapped) "gitti" else "gitmedi"}, $state okunmadı")
            } else {
                log("ayar anahtarı $label: sayfada bulunamadı")
            }
            return when (tile(a, on, label, names)) {
                true -> Outcome(true, changed, "Telefonda $state görünüyor.")
                false -> Outcome(false, "$label anahtarına dokundum ama $state olduğunu göremedim. Lütfen ekrana bakın.")
                null -> if (s == null) yours else Outcome(false, "$label anahtarına dokundum ama $state olduğunu göremedim. Lütfen ekrana bakın.")
            }
        }

        /** Ayar [on] oldu mu: telefonun kendi kaydı biliniyorsa o, bilinmiyorsa ekrandaki anahtar ([shown]) sayılır. */
        private suspend fun reads(a: FastAction, on: Boolean, timeoutMs: Long, shown: suspend () -> Boolean?): Boolean {
            for (i in 0..timeoutMs / pollMs) {
                checkStop()
                if ((settingOn(a) ?: shown()) == on) return true
                delay(pollMs)
            }
            return false
        }

        /** Yedek yol: hızlı ayarlar panelindeki kutucuk. Dokunulup durumu okunduysa `true`, okunamadıysa `false`; kutucuğa dokunulmadıysa `null`. */
        private suspend fun tile(a: FastAction, on: Boolean, label: String, names: List<String>): Boolean? {
            suspend fun look() = device.observe(includeScreenshot = false)?.takeIf { it.packageName.orEmpty().contains("systemui") }?.let { SettingSwitch.tile(it, names) }
            var found: UiElement? = null
            // Bazı telefonlarda ilk istek paneli yarım açar, kutucuk ikinci istekte görünür.
            repeat(2) {
                if (found != null || !executor.execute(FastAction.Global(FastPath.GlobalKind.QuickSettings)).success) return@repeat
                for (i in 0..TILE_WAIT_MS / pollMs) {
                    checkStop()
                    found = look()
                    if (found != null) break
                    delay(pollMs)
                }
            }
            val tile = found
            log("ayar kutucuğu $label: ${if (tile == null) "bulunamadı" else "bulundu"}")
            val result = when {
                tile == null -> null
                settingOn(a) ?: tile.checked == on -> true
                else -> {
                    begin("Hızlı ayarlarda $label kutucuğuna dokun")
                    device.perform(Action.Tap(elementId = tile.id.toString()))
                    reads(a, on, 6_000) { look()?.checked }
                }
            }
            show(FastAction.Global(FastPath.GlobalKind.CloseShade))
            return result
        }

        // ---- Ekran zaman aşımı ----

        /** "Ekran 5 dakika sonra kapansın": Ekran sayfasında, orada yoksa (HyperOS) Kilit ekranı sayfasında. Süre geri okunmadan "oldu" denmez. */
        suspend fun screenTimeout(a: FastAction.ScreenTimeout, c: FastCommand): Outcome {
            val want = FastPath.describeDuration(a.seconds)
            begin(c.intentTr)
            val opened = execute(a)
            val yours = Outcome(false, listOfNotNull("Ekranın kapanma süresini değiştiremedim.", opened.detailTr).joinToString(" "))
            if (!device.isReady) return yours
            fun settings(s: ScreenObservation) = s.isOther() && "settings" in s.packageName!!
            suspend fun search(find: (ScreenObservation) -> UiElement?): ScreenObservation? {
                var s = waitFor(3_000) { settings(it) && find(it) != null } ?: waitFor(0) { settings(it) } ?: return null
                var moves = 0
                while (find(s) == null) {
                    checkStop()
                    if (++moves > MAX_LIST_MOVES) return null
                    device.perform(Action.Scroll(ScrollDirection.Down))
                    delay(SCROLL_SETTLE_MS)
                    val next = waitFor(1_000) { settings(it) } ?: return null
                    if (next.sameList(s)) return null
                    s = next
                }
                return s
            }
            var page = search(ScreenTimeout::row)
            if (page == null) {
                show(FastAction.OpenApp("settings"))
                val main = search(ScreenTimeout::lockScreen) ?: return yours
                device.perform(Action.Tap(elementId = ScreenTimeout.lockScreen(main)!!.id.toString()))
                page = search(ScreenTimeout::row) ?: return yours
            }
            if (ScreenTimeout.shown(page) == a.seconds) return Outcome(true, "Ekran zaten $want sonra kapanıyor.", "Ayar sayfasında $want yazıyor.")
            begin("Ekranın kapanma süresini $want yap")
            checkStop()
            device.perform(Action.Tap(elementId = ScreenTimeout.row(page)!!.id.toString()))
            val list = waitFor(3_000) { settings(it) && ScreenTimeout.options(it).size > 1 } ?: return yours
            val option = ScreenTimeout.option(list, a.seconds)
            if (option == null) {
                device.perform(Action.Back)
                return Outcome(false, "Bu telefonda $want seçeneğini göremedim. Ekranın kapanma süresini değiştirmedim.")
            }
            checkStop()
            device.perform(Action.Tap(elementId = option.id.toString()))
            val seen = waitFor(4_000) { settings(it) && (ScreenTimeout.chosen(it, a.seconds) || ScreenTimeout.shown(it) == a.seconds) }
            return if (seen != null) Outcome(true, c.summaryTr, "Ayar sayfasında $want seçili görünüyor.")
            else Outcome(false, "$want seçeneğine dokundum ama seçildiğini göremedim. Lütfen ekrana bakın.")
        }

        // ---- Ekran parlaklığı ----

        suspend fun brightness(a: FastAction.Brightness, c: FastCommand): Outcome {
            begin(c.intentTr)
            val opened = execute(a)
            val yours = Outcome(false, listOfNotNull("Parlaklık ayarı açıldı.", opened.detailTr).joinToString(" "))
            if (!device.isReady) return yours
            var before = 0f
            var target: Float? = null
            var after: Float? = null
            for (attempt in 1..10) {
                checkStop()
                delay(pollMs * 2)
                after = device.setBrightness { now ->
                    target ?: (a.percent?.let { (it / 100f).coerceAtLeast(0.01f) } ?: (now + if (a.up) BRIGHTNESS_STEP else -BRIGHTNESS_STEP).coerceIn(0.05f, 1f))
                        .also { before = now; target = it }
                } ?: after
                // Panel açılırken yapılan ilk ayar tutmayabiliyor: tutana kadar aynı yere yeniden çekilir.
                if (after != null && Math.abs(after - target!!) <= 0.03f) break
                // Bazı telefonlarda ilk istek paneli yarım açar, çubuk ikinci istekte görünür.
                if (attempt == 3 && after == null) show(FastAction.Global(FastPath.GlobalKind.QuickSettings))
            }
            val now = after
            if (now == null) {
                // Panelde çubuk yok ya da oynamadı: çubuğun her telefonda bulunduğu Ekran ayarları açık bırakılır.
                show(FastAction.Global(FastPath.GlobalKind.CloseShade))
                show(FastAction.OpenApp("settings:display"))
                return Outcome(false, "Parlaklığı değiştiremedim; Ekran ayarlarını açtım. Parlaklık çubuğunu ${if (a.up) "sağa" else "sola"} çekin.")
            }
            val seen = "Parlaklık çubuğu yüzde ${Math.round(now * 100)}."
            val ok = if (a.percent != null) Math.abs(now * 100 - a.percent) <= 3 else if (a.up) now > before || before >= 0.99f else now < before
            show(FastAction.Global(FastPath.GlobalKind.CloseShade))
            return if (ok) Outcome(true, c.summaryTr, seen) else Outcome(false, "Parlaklık istediğiniz gibi değişmedi. $seen")
        }

        // ---- Uygulama izni ----

        suspend fun revoke(a: FastAction.RevokePermission, c: FastCommand): Outcome {
            val name = a.permission.labelTr
            begin("Uygulamanın ayar sayfasını aç")
            val on = permissionOn(a) ?: throw Stop(AgentState.Failed, "Telefonda \"${a.names.first()}\" adında bir uygulama bulamadım. Adını ana ekranda göründüğü gibi yazmayı deneyin.")
            if (!on) return Outcome(true, "$name izni zaten kapalı.", "Telefonun izin kaydında kapalı görünüyor.")
            execute(a)
            begin("Ekranda İzinler > $name > \"İzin verme\" seçeneğine dokunun, bekliyorum")
            val until = clock() + PERMISSION_WAIT_MS
            while (clock() < until) {
                checkStop()
                if (permissionOn(a) == false) return Outcome(true, c.summaryTr, "Telefonun izin kaydında kapalı görünüyor.")
                delay(1_000)
            }
            return Outcome(false, "Uygulamanın ayar sayfasını açtım. Android izin düğmelerine başka bir uygulamanın dokunmasına izin vermiyor: İzinler > $name > \"İzin verme\" seçeneğine siz dokunun.")
        }

        // ---- Dosya silme ----

        suspend fun deleteFile(a: FastAction.DeleteFile, c: FastCommand): Outcome? {
            begin("${a.folder.labelTr} klasörünü aç")
            if (!device.isReady) throw Stop(AgentState.Failed, device.notReadyReasonTr)
            if (!executor.execute(FastAction.ShowFolder(a.folder)).success) return null
            fun files(s: ScreenObservation) = s.isOther() && s.packageName!!.contains("documentsui")
            if (waitFor(5_000) { files(it) && it.elements.isNotEmpty() } == null) return null
            var s = waitFor(2_500) { files(it) && FileRows.find(it, a.name) != null } ?: waitFor(0) { files(it) } ?: return null
            var moves = 0
            while (FileRows.find(s, a.name) == null) {
                checkStop()
                if (++moves > MAX_LIST_MOVES) return null
                device.perform(Action.Scroll(ScrollDirection.Down))
                delay(SCROLL_SETTLE_MS)
                val next = waitFor(1_000) { files(it) } ?: return null
                if (next.sameList(s)) throw Stop(AgentState.Failed, "${a.folder.labelTr} klasöründe \"${a.name}\" adında bir dosya görmedim. Hiçbir dosya silmedim.")
                s = next
            }
            begin("\"${a.name}\" dosyasını seç")
            val row = FileRows.find(s, a.name) ?: return null
            device.perform(Action.LongPress(elementId = row.id.toString()))
            fun selected(o: ScreenObservation) = files(o) && FileRows.oneSelected(o) && FileRows.find(o, a.name) != null && FileRows.deleteButton(o) != null
            if (waitFor(3_000) { selected(it) } == null) {
                log("dosya: seçim kipi görülmedi")
                checkStop()
                return null
            }
            consent(
                "\"${a.name}\" dosyasını sileyim mi?",
                "${a.folder.labelTr} klasöründen silinecek. Bu işlem geri alınamaz.",
                "Dosyayı silmedim.",
                RiskLevel.High,
            )
            begin("Dosyayı sil")
            val now = waitFor(6_000) { selected(it) } ?: throw Stop(AgentState.Failed, "Onay beklerken ekran değişti. Dosyayı silmedim.")
            device.perform(Action.Tap(elementId = FileRows.deleteButton(now)!!.id.toString()))
            // Telefonun kendi sorusu: içinde bu dosyanın adı yazmıyorsa basılmaz.
            val ask = waitFor(3_000) { FileRows.confirmButton(it, a.name) != null }
            if (ask != null) {
                checkStop()
                device.perform(Action.Tap(elementId = FileRows.confirmButton(ask, a.name)!!.id.toString()))
            }
            begin("Klasörde kontrol et")
            delay(SCROLL_SETTLE_MS)
            show(FastAction.ShowFolder(a.folder))
            val gone = waitFor(5_000) { files(it) && FileRows.find(it, a.name) == null && !FileRows.oneSelected(it) && FileRows.confirmButton(it, a.name) == null }
            return if (gone != null) Outcome(true, c.summaryTr, "\"${a.name}\" artık ${a.folder.labelTr} klasöründe görünmüyor.")
            else Outcome(false, "Sil düğmesine bastım ama \"${a.name}\" hâlâ listede görünüyor olabilir. Lütfen klasöre bakın.")
        }

        private fun ScreenObservation.sameList(o: ScreenObservation) = elements.map { it.text to it.top } == o.elements.map { it.text to it.top }

        // ---- Ortak ----

        /** Başka bir uygulamanın kendi ekranı; "hangi uygulamayla açılsın" penceresi değil. */
        private fun ScreenObservation.isOther() = packageName != null && packageName != device.ownPackageName && packageName != "android" && "intentresolver" !in packageName

        private suspend fun waitFor(timeoutMs: Long, ok: (ScreenObservation) -> Boolean): ScreenObservation? {
            // Süre, okuma süresinden bağımsız sayılır; en az bir kez bakılır.
            val until = clock() + timeoutMs
            var polls = 0
            while (true) {
                checkStop()
                device.observeDeep()?.takeIf(ok)?.let { return it }
                if (clock() >= until || ++polls > timeoutMs / pollMs) return null
                delay(pollMs)
            }
        }

        private suspend fun pressSave(allowUnlabelled: Boolean, onEditor: (ScreenObservation) -> Boolean) {
            // Ekran tam o anda yenilendiyse dokunma geri çevrilir: düğme bir kez daha bulunup denenir.
            repeat(2) {
                val s = waitFor(6_000) { onEditor(it) && SaveButtonFinder.find(it, allowUnlabelled) != null }
                val button = s?.let { SaveButtonFinder.find(it, allowUnlabelled) }
                if (button == null) {
                    log("kaydet düğmesi bulunamadı · ${device.observeDeep()?.let(SaveButtonFinder::describeTop)}")
                    throw Stop(AgentState.Failed, "Kaydet düğmesini bulamadım. Bilgiler ekranda dolu duruyor; Kaydet'e (✓) kendiniz dokunun.")
                }
                log("kaydet düğmesi: ${button.viewId ?: button.text.ifEmpty { button.hint ?: "adsız" }}")
                checkStop()
                if (device.perform(Action.Tap(elementId = button.id.toString())).success) return
            }
            throw Stop(AgentState.Failed, "Kaydet düğmesine basamadım. Bilgiler ekranda dolu duruyor; Kaydet'e (✓) kendiniz dokunun.")
        }

        private suspend fun consent(question: String, detail: String, denied: String, risk: RiskLevel = RiskLevel.Medium) {
            checkStop()
            end(StepStatus.Succeeded)
            val id = "kaydet-${ids.incrementAndGet()}"
            val answer = CompletableDeferred<ConsentDecision>()
            pending[id] = answer
            out.emit(AgentEvent.StateChanged(AgentState.AwaitingConsent))
            out.emit(AgentEvent.ConsentRequested(ConsentRequest(id, question, detail, risk, (consentTimeoutMs / 1000).toInt())))
            val decision = try {
                withTimeoutOrNull(consentTimeoutMs) { answer.await() } ?: ConsentDecision.Deny
            } finally {
                pending.remove(id)
            }
            out.emit(AgentEvent.ConsentResolved(id, decision))
            checkStop()
            if (decision != ConsentDecision.Approve) throw Stop(AgentState.Stopped, denied)
            out.emit(AgentEvent.StateChanged(AgentState.Acting))
        }
    }

    fun resolveConsent(id: String, decision: ConsentDecision): Boolean = pending[id]?.complete(decision) ?: false

    fun stop() = pending.values.forEach { it.complete(ConsentDecision.Deny) }

    private companion object {
        /** Tuşlar arası bekleme: hızlı basınca bazı hesap makineleri tuş kaçırır. */
        const val KEY_GAP_MS = 80L
        const val SCROLL_SETTLE_MS = 500L
        const val MAX_LIST_MOVES = 15
        const val TILE_WAIT_MS = 2_500L
        const val NOT_SEEN_ALARM = "Saat uygulamasından %s alarmını istedim ama alarm listesinde göremedim. Lütfen listeye bakın."
        /** Takvim form yerine hesap istiyor. */
        val ADD_ACCOUNT = Regex("hesa[bp]\\p{L}* ekle|add (?:an? |your )?(?:\\w+ )?account|oturum ac|sign in")
        /** Kullanıcının izin sayfasında seçim yapması için beklenen süre. */
        const val BRIGHTNESS_STEP = 0.25f
        const val PERMISSION_WAIT_MS = 90_000L
        /** Not uygulamalarında bütün klasörleri gösteren düğme. */
        val ALL_NOTES = setOf("tumu", "tum notlar", "hepsi", "all", "all notes")
    }
}

/** Düzenleme ekranındaki Kaydet / Tamam / ✓ düğmesi. */
object SaveButtonFinder {
    private val LABELS = setOf("kaydet", "save", "tamam", "ok", "bitti", "done", "onayla", "confirm", "✓", "✔")
    private val CANCEL = setOf("iptal", "vazgec", "cancel", "kapat", "close", "discard", "x", "✕", "✖", "×")
    private val IDS = Regex("^(?:(?:action|menu|btn|button|toolbar|title)_?)?(?:save|done|ok|confirm)(?:_?(?:button|btn|action|menu))?$")

    /**
     * Önce adı, sonra kimliği Kaydet olan düğme. [allowUnlabelled]: adsız düğmelerde ekranın üst köşelerine bakılır
     * (solda ✕, sağda ✓: Xiaomi). Bu yalnızca düzenleme ekranı olduğu bilinen yerlerde kullanılmalıdır.
     */
    fun find(s: ScreenObservation, allowUnlabelled: Boolean): UiElement? {
        val buttons = s.elements.filter { !it.editable && it.checked == null }
        fun labels(e: UiElement) = listOfNotNull(e.text, e.hint).map(MessageText::fold).filter { it.isNotEmpty() }
        val named = buttons.filter { e -> labels(e).any { it in LABELS } }
        (named.firstOrNull { it.clickable } ?: named.firstOrNull())?.let { return it }
        buttons.firstOrNull { e -> e.clickable && e.viewId?.substringAfter(":id/")?.lowercase()?.let(IDS::matches) == true }?.let { return it }

        val top = buttons.filter { it.clickable && (it.top + it.bottom) / 2 < s.screenHeight * 0.18 }
        val left = top.filter { (it.left + it.right) / 2 < s.screenWidth * 0.2 }.minByOrNull { it.left } ?: return null
        val right = top.filter { (it.left + it.right) / 2 > s.screenWidth * 0.8 }.maxByOrNull { it.right } ?: return null
        val cancels = labels(left).any { it in CANCEL }
        val nameless = labels(left).isEmpty() && labels(right).isEmpty()
        return right.takeIf { labels(right).isEmpty() && (cancels || nameless && allowUnlabelled) }
    }

    /** Tanılama: üst sıradaki düğmelerin adları (kişisel içerik değil). */
    fun describeTop(s: ScreenObservation): String = s.elements
        .filter { it.clickable && !it.editable && (it.top + it.bottom) / 2 < s.screenHeight * 0.18 }
        .take(6).joinToString { "${it.viewId?.substringAfter(":id/") ?: "-"}/${it.text.ifEmpty { it.hint ?: "adsız" }.take(20)}" }
}

/** Takvimdeki etkinlik formu, kullanıcının onayladığı etkinlik mi? Okunamayan form "aynı" sayılmaz. */
object EventForm {
    /** Ocak'tan Aralık'a: Türkçe ve İngilizce, kısa ve uzun ([MessageText.fold] yazımıyla). */
    private val MONTHS = listOf(
        "ocak|oca|january|jan", "subat|sub|february|feb", "mart|march|mar", "nisan|nis|april|apr", "mayis|may", "haziran|haz|june|jun",
        "temmuz|tem|july|jul", "agustos|agu|august|aug", "eylul|eyl|september|sept|sep", "ekim|eki|october|oct", "kasim|kas|november|nov", "aralik|ara|december|dec",
    )
    private val MONTH = MONTHS.joinToString("|")
    private val DAY_MONTH = Regex("(?<![\\d:.])(\\d{1,2})(?:\\.|st|nd|rd|th)? ($MONTH)(?![a-z])\\.?(?:,? (\\d{4}))?")
    private val MONTH_DAY = Regex("(?<![a-z])($MONTH)\\.? (\\d{1,2})(?![\\d:.])(?:,? (\\d{4}))?")
    private val NUMERIC = Regex("(?<![\\d./-])(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})(?!\\d)")
    private val ISO = Regex("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")

    /** Başlangıç satırı bitişten önce gelir: formdaki ilk tarih ve ilk saat karşılaştırılır. [hour] yoksa tüm gün. */
    fun matches(s: ScreenObservation, title: String, day: LocalDate, hour: Int?, minute: Int): Boolean {
        if (s.elements.none { it.editable && MessageText.fold(it.text) == MessageText.fold(title) }) return false
        val texts = s.elements.filter { !it.editable }.sortedWith(compareBy({ it.top }, { it.left })).flatMap { listOf(it.text, it.hint.orEmpty()) }
        if (texts.firstNotNullOfOrNull { isDay(it, day) } != true) return false
        return hour == null || texts.firstNotNullOfOrNull { AlarmRows.times(it).firstOrNull() } == hour to minute
    }

    /** Yazıdaki ilk tarih [day] mi; yazıda tarih yoksa `null`. */
    internal fun isDay(text: String, day: LocalDate): Boolean? {
        val t = MessageText.fold(text)
        fun month(name: String) = MONTHS.indexOfFirst { name in it.split('|') } + 1
        fun same(d: String, m: Int, y: String) = d.toInt() == day.dayOfMonth && m == day.monthValue && (y.isEmpty() || y.toInt() == day.year)
        return listOfNotNull(
            DAY_MONTH.find(t)?.let { it.range.first to same(it.groupValues[1], month(it.groupValues[2]), it.groupValues[3]) },
            MONTH_DAY.find(t)?.let { it.range.first to same(it.groupValues[2], month(it.groupValues[1]), it.groupValues[3]) },
            ISO.find(t)?.let { it.range.first to same(it.groupValues[3], it.groupValues[2].toInt(), it.groupValues[1]) },
            // 25/12/2026 ya da 12/25/2026
            NUMERIC.find(t)?.let { m ->
                val (a, b, y) = m.destructured
                m.range.first to (same(a, b.toInt(), y) || '/' in m.value && same(b, a.toInt(), y))
            },
        ).minByOrNull { it.first }?.second
    }
}

/** Dosyalar uygulamasının (DocumentsUI) listesi ve seçim çubuğu. */
object FileRows {
    private val DELETE = setOf("sil", "delete")
    private val CONFIRM = setOf("tamam", "ok", "sil", "delete")
    private val ONE = Regex("^1 (?:selected|secili|secildi|oge secildi|dosya secildi|item selected|file selected)")

    /** Adı tam olarak [name] olan tek satır; aynı adda iki satır varsa `null`. Satır "eski.txt · 5 B · 12:36" biçiminde okunabilir. */
    fun find(s: ScreenObservation, name: String): UiElement? {
        val hits = s.elements.filter { !it.editable && (it.text == name || it.text.startsWith("$name · ")) }
        val row = hits.maxByOrNull { (it.right - it.left).toLong() * (it.bottom - it.top) } ?: return null
        return row.takeIf { hits.all { h -> (h.top + h.bottom) / 2 in row.top..row.bottom } }
    }

    fun oneSelected(s: ScreenObservation) = s.elements.any { ONE.containsMatchIn(MessageText.fold(it.text)) }

    private fun button(s: ScreenObservation, names: Set<String>) =
        s.elements.filter { !it.editable && it.clickable && (MessageText.fold(it.text) in names || MessageText.fold(it.hint.orEmpty()) in names) }

    fun deleteButton(s: ScreenObservation): UiElement? = button(s, DELETE).singleOrNull()

    /** "eski.txt silinsin mi?" penceresinin onay düğmesi: [name] soruda geçmeli. */
    fun confirmButton(s: ScreenObservation, name: String): UiElement? {
        val asks = s.elements.any { !it.clickable && it.text != name && !it.text.startsWith("$name · ") && name in it.text }
        return if (asks && !oneSelected(s)) button(s, CONFIRM).singleOrNull() else null
    }
}

/** Alarm listesinde bir saatin alarmı açık mı. */
object AlarmRows {
    private val PM = Regex("(?:^|[^a-z])(?:pm|p\\.m\\.|os|ös)(?:$|[^a-z])")
    private val AM = Regex("(?:^|[^a-z])(?:am|a\\.m\\.|oo|öö)(?:$|[^a-z])")

    private val DAILY = Regex("her ?gun|gunluk|every ?day|daily")
    private val ANY_TIME = Regex("(?<![\\d:.])\\d{1,2}[:.]\\d{2}(?!\\d)")

    fun isOn(s: ScreenObservation, hour: Int, minute: Int): Boolean = rows(s, hour, minute).any { near -> near.any { it.checked == true } }

    /** Bu saatin alarm anahtarları (açık ya da kapalı). */
    fun switches(s: ScreenObservation, hour: Int, minute: Int): List<UiElement> = rows(s, hour, minute).flatten().filter { it.checked != null }.distinctBy { it.id }

    private val SOME_DAYS = Regex("(?:^|[^a-z])(?:pzt|sal|car|per|cum|cmt|paz|mon|tue|wed|thu|fri|sat|sun|hafta ici|hafta sonu|weekdays?|weekends?)(?:$|[^a-z])")

    /** Satırın altındaki tekrar yazısı ("Pzt, Çar", "Her gün"): bir sonraki saate kadar olan yazılar. */
    private fun schedule(s: ScreenObservation, hour: Int, minute: Int): String {
        val times = s.elements.filter { !it.editable && ANY_TIME.containsMatchIn("${it.text} ${it.hint.orEmpty()}") }
        val row = times.firstOrNull { t -> rows(s, hour, minute).any { t in it } } ?: return ""
        val next = times.filter { it.top >= row.bottom }.minOfOrNull { it.top } ?: Int.MAX_VALUE
        val below = s.elements.filter { it.top >= row.top && it.top < next && it.top <= row.bottom + 2 * (row.bottom - row.top) }
        return MessageText.fold(below.joinToString(" ") { "${it.text} ${it.hint.orEmpty()}" })
    }

    /** Açık ya da kapalı bu alarm her gün mü tekrarlanıyor? */
    fun everyDay(s: ScreenObservation, hour: Int, minute: Int): Boolean = repeats(s, hour, minute) || DAILY.containsMatchIn(schedule(s, hour, minute))

    /** Alarm yalnızca bazı günler mi tekrarlanıyor ("Pzt, Çar", "Weekdays")? */
    fun someDays(s: ScreenObservation, hour: Int, minute: Int): Boolean = !everyDay(s, hour, minute) && SOME_DAYS.containsMatchIn(schedule(s, hour, minute))

    /** Bu saatin açık alarmı her gün tekrarlanıyor mu ("Her gün", "Every day" ya da yedi günün adı)? */
    fun repeats(s: ScreenObservation, hour: Int, minute: Int): Boolean = rows(s, hour, minute).any { near ->
        val t = MessageText.fold(near.joinToString(" ") { "${it.text} ${it.hint.orEmpty()}" })
        near.any { it.checked == true } && (DAILY.containsMatchIn(t) || "pzt" in t && "paz" in t.replace("pazartesi", "") || "mon" in t && "sun" in t && "wed" in t)
    }

    /** Düzenleme ekranında okunan saat bu değil mi? Hiç saat okunamıyorsa `false`: sonuç kayıttan sonra listeden denetlenir. */
    fun editsOther(s: ScreenObservation, hour: Int, minute: Int): Boolean {
        val h12 = (hour + 11) % 12 + 1
        val times = s.elements.map { it.text }.filter { times(it).isNotEmpty() }
        // ÖÖ/ÖS ayrı bir öğede olabilir: 12 saatlik yazım, yanında açıkça "ÖÖ" yazmıyorsa kabul edilir.
        if (times.isNotEmpty()) return times.none { shows(it, hour, minute) || shows(it, h12, minute) && !AM.containsMatchIn(MessageText.fold(it)) }
        // Saat ve dakika tekerlekleri ayrı sayılardır; komşu değerler de görünebilir.
        val numbers = s.elements.mapNotNull { it.text.takeIf { t -> t.length <= 2 }?.toIntOrNull() }
        return numbers.size >= 2 && (minute !in numbers || hour !in numbers && h12 !in numbers)
    }

    /** Alarm listesi mi (saat yazan satırda anahtar var); düzenleme ekranı değil. */
    fun isList(s: ScreenObservation): Boolean = s.elements.any { row ->
        ANY_TIME.containsMatchIn("${row.text} ${row.hint.orEmpty()}") && near(s, row).any { it.checked != null }
    }

    /** Dokunulabilir satır kendi sınırıyla, tek başına duran yazı yarım boy payla: komşu alarmın anahtarı sayılmasın. */
    private fun near(s: ScreenObservation, row: UiElement): List<UiElement> {
        val slack = if (row.clickable) 0 else (row.bottom - row.top) / 2
        return s.elements.filter { (it.top + it.bottom) / 2 in (row.top - slack)..(row.bottom + slack) }
    }

    /** [hour]:[minute] yazan satırlar, yanındakilerle. 12 saatlik yazımda ÖÖ/ÖS ayrı bir öğe olabilir. */
    private fun rows(s: ScreenObservation, hour: Int, minute: Int): List<List<UiElement>> = s.elements.filter { !it.editable }.mapNotNull { row ->
        val texts = listOf(row.text, row.hint.orEmpty())
        val near = near(s, row)
        val halves = near.map { MessageText.fold(it.text) }.filter { it.length <= 5 }
        val pm = halves.any(PM::containsMatchIn)
        val am = halves.any(AM::containsMatchIn)
        val h12 = (hour + 11) % 12 + 1
        val matches = when {
            pm == am -> texts.any { shows(it, hour, minute) }
            texts.any { t -> MessageText.fold(t).let { PM.containsMatchIn(it) || AM.containsMatchIn(it) } } -> texts.any { shows(it, hour, minute) }
            else -> pm == (hour >= 12) && texts.any { shows(it, h12, minute) }
        }
        near.takeIf { matches }
    }

    /** "07:00", "7:00", "7:00 AM", "07.00" → 7:00. 12 saatlik yazımda öğleden önce/sonra ayrılır. */
    internal fun shows(text: String, hour: Int, minute: Int): Boolean = (hour to minute) in times(text)

    /** Yazıdaki saatler, sırasıyla (24 saatlik). */
    internal fun times(text: String): List<Pair<Int, Int>> {
        val t = MessageText.fold(text)
        return Regex("(?<![\\d:.])(\\d{1,2})[:.](\\d{2})(?![\\d:.]?\\d)").findAll(t).map { m ->
            val h = m.groupValues[1].toInt()
            val rest = t.substring(m.range.last + 1).take(6)
            val h24 = when {
                PM.containsMatchIn(rest) && h < 12 -> h + 12
                AM.containsMatchIn(rest) && h == 12 -> 0
                else -> h
            }
            h24 to m.groupValues[2].toInt()
        }.toList()
    }
}

/** Hesap makinesi tuşları: işaretin kendisi ya da ekran okuyucu adı (Türkçe/İngilizce). */
object CalculatorKeys {
    private val NAMES: Map<Char, Set<String>> = mapOf(
        '×' to setOf("×", "x", "*", "✕", "carpi", "carp", "carpma", "multiply", "times", "multiplication"),
        '÷' to setOf("÷", "/", "∕", "bolu", "bol", "bolme", "divide", "divided by", "division"),
        '+' to setOf("+", "arti", "topla", "toplama", "plus", "add", "addition"),
        '−' to setOf("−", "-", "–", "eksi", "cikar", "cikarma", "minus", "subtract", "subtraction"),
        '.' to setOf(".", ",", "nokta", "virgul", "ondalik", "ondalik ayirici", "point", "decimal", "decimal point", "dot", "comma"),
        '=' to setOf("=", "esittir", "esit", "equals", "equal"),
        '0' to setOf("0", "sifir", "zero"), '1' to setOf("1", "bir", "one"), '2' to setOf("2", "iki", "two"), '3' to setOf("3", "uc", "three"),
        '4' to setOf("4", "dort", "four"), '5' to setOf("5", "bes", "five"), '6' to setOf("6", "alti", "six"), '7' to setOf("7", "yedi", "seven"),
        '8' to setOf("8", "sekiz", "eight"), '9' to setOf("9", "dokuz", "nine"),
    )
    private val CLEAR = setOf("ac", "c", "temizle", "tumunu temizle", "hepsini temizle", "clear", "all clear", "clear all")

    private fun UiElement.named(names: Set<String>) = !editable && (MessageText.fold(text) in names || MessageText.fold(hint.orEmpty()) in names)

    /** Yalnızca dokunulabilir öğeler: ekrandaki "0" sonucu tuş sanılmasın. */
    private fun pick(elements: List<UiElement>, names: Set<String>): UiElement? =
        elements.filter { it.clickable && it.named(names) }.maxByOrNull { it.top }

    fun find(elements: List<UiElement>, key: Char): UiElement? = NAMES[key]?.let { pick(elements, it) }

    fun clear(elements: List<UiElement>): UiElement? = pick(elements, CLEAR)

    /** Ekranda sonuç var mı: "1000", "1.000", "= 1,000". [result] sade yazımdır ("12.5"). Tuşların kendisi sayılmaz. */
    fun shows(elements: List<UiElement>, result: String): Boolean {
        val top = NAMES.keys.mapNotNull { find(elements, it)?.top }.minOrNull() ?: Int.MAX_VALUE
        return elements.any { e -> e.top < top && listOf(e.text, e.hint.orEmpty()).any { sameNumber(it.substringAfterLast('='), result) } }
    }

    internal fun sameNumber(shown: String, result: String): Boolean {
        val t = shown.trim().replace('−', '-').replace(Regex("[\\s\\u00A0\\u202F'’]"), "")
        if (!Regex("-?\\d[\\d.,]*").matches(t)) return false
        val fraction = result.substringAfter('.', "")
        val whole = result.substringBefore('.')
        if (fraction.isEmpty()) return t.replace(Regex("[.,]"), "") == whole && Regex("-?\\d{1,3}(?:[.,]\\d{3})*|-?\\d+").matches(t)
        // Ondalıklı sonuç: son ayırıcıdan sonrası kesirdir; bölmede ekran daha çok ya da az basamak gösterebilir.
        val cut = t.indexOfLast { it == '.' || it == ',' }
        if (cut < 0) return false
        val shownWhole = t.substring(0, cut).replace(Regex("[.,]"), "")
        val shownFraction = t.substring(cut + 1)
        val common = minOf(shownFraction.length, fraction.length, 4)
        return shownWhole == whole && common > 0 && shownFraction.take(common) == fraction.take(common) &&
            (common >= 4 || shownFraction.length == fraction.length)
    }
}

/** Kişi formundaki ad kutuları. */
internal object ContactNames {
    private fun words(s: String) = MessageText.fold(s).split(' ').filter { it.isNotEmpty() }

    /** Yalnızca istenen adın sözcükleri yazan kutular (numara, şirket gibi alanlar değil), ekrandaki sırayla. */
    fun boxes(s: ScreenObservation, name: String): List<UiElement> {
        val own = words(name).toSet()
        return s.elements.filter { e -> e.editable && words(e.text).let { it.isNotEmpty() && own.containsAll(it) } }
    }

    /** Bir sözcük istenen addakinden çok mu geçiyor ("Ali Ali" gibi adlar bozulmasın)? */
    fun doubled(texts: List<String>, name: String): Boolean {
        val all = texts.flatMap(::words)
        return words(name).groupingBy { it }.eachCount().any { (w, n) -> all.count { it == w } > n }
    }

    /** Değişecek kutular ve yeni yazıları: son kutular (soyadı) olduğu gibi kalır, fazlalık ilk kutudan çıkar. */
    fun fixes(boxes: List<UiElement>, name: String): List<Pair<UiElement, String>> {
        val first = boxes.firstOrNull() ?: return emptyList()
        val rest = boxes.drop(1).flatMap { words(it.text) }
        val parts = name.split(' ').filter { it.isNotEmpty() }
        // Öteki kutular adın sonuyla birebir aynıysa onlar doğrudur; değilse ad tek kutuya yazılır, ötekiler boşaltılır.
        if (rest.size < parts.size && words(name).takeLast(rest.size) == rest) return listOf(first to parts.dropLast(rest.size).joinToString(" "))
        return listOf(first to name) + boxes.drop(1).map { it to "" }
    }
}

/** Ekranın kapanma süresi: ayar satırı ve süre seçenekleri (Türkçe/İngilizce). */
internal object ScreenTimeout {
    private val NAMES = setOf("uyku", "sleep", "ekran zaman asimi", "screen timeout", "ekran zaman asimi suresi", "ekran kapanma suresi", "otomatik ekran kapatma")
    private val DURATION = Regex("(\\d+) (saniye|second|sec|sn|dakika|minute|min|dk|saat|hour)")
    private val EXACT = Regex("(\\d+) (?:saniye|seconds?|secs?|sn|dakika|minutes?|mins?|dk|saat|hours?)\\.?")

    private fun title(e: UiElement) = MessageText.fold(e.text).substringBefore(" · ")

    fun row(s: ScreenObservation): UiElement? = s.elements.firstOrNull { !it.editable && title(it) in NAMES && options(s).size < 2 }

    fun lockScreen(s: ScreenObservation): UiElement? =
        s.elements.firstOrNull { !it.editable && title(it).let { t -> t.length <= 40 && ("kilit ekrani" in t || "lock screen" in t) } }

    private fun seconds(text: String): Int? = DURATION.findAll(MessageText.fold(text)).toList().singleOrNull()?.let { m ->
        val n = m.groupValues[1].toIntOrNull() ?: return null
        when (m.groupValues[2]) { "saniye", "second", "sec", "sn" -> n; "saat", "hour" -> n * 3600; else -> n * 60 }
    }

    /** Yalnızca süre yazan öğeler ("5 dakika"). */
    fun options(s: ScreenObservation): List<UiElement> = s.elements.filter { !it.editable && EXACT.matches(MessageText.fold(it.text)) }.distinctBy { it.text }

    fun option(s: ScreenObservation, seconds: Int): UiElement? = options(s).firstOrNull { seconds(it.text) == seconds }

    fun chosen(s: ScreenObservation, seconds: Int): Boolean {
        val o = option(s, seconds) ?: return false
        return s.elements.any { (it.checked == true || it.selected) && (it.top + it.bottom) / 2 in o.top..o.bottom }
    }

    /** Satırda yazan şimdiki süre: satırın içinde ya da hemen altında. Seçenek listesi açıkken okunmaz. */
    fun shown(s: ScreenObservation): Int? {
        val row = row(s) ?: return null
        seconds("${row.text} ${row.hint.orEmpty()}")?.let { return it }
        val below = s.elements.filter { it.id != row.id && it.top >= row.top && it.top <= row.bottom + (row.bottom - row.top) }.minByOrNull { it.top }
        return below?.let { seconds(it.text) }
    }
}

/** Ayar sayfasında adı verilen özelliğin anahtarı. Aynı adla birden çok satır varsa `null`: tahminle dokunulmaz. */
internal object SettingSwitch {
    // Türkçe Android bu sayfada "Wi-Fi" demez, "Kablosuz" yazar; "… kullan" satırlarında da ad ek alır.
    val WIFI = listOf("wi-fi", "wifi", "wlan", "kablosuz", "kablosuz baglantiyi")
    val NAMES = mapOf(
        FastPath.Feature.Bluetooth to listOf("bluetooth"),
        FastPath.Feature.Location to listOf("konum", "konum bilgisi", "location", "konum erisimi", "konumu"),
        FastPath.Feature.Airplane to listOf("ucak modu", "airplane mode"),
        FastPath.Feature.DarkMode to listOf("karanlik mod", "karanlik tema", "koyu tema", "koyu mod", "dark theme", "dark mode", "koyu temayi"),
        FastPath.Feature.BatterySaver to listOf("pil tasarrufu", "guc tasarrufu", "battery saver", "pil tasarrufunu"),
        FastPath.Feature.Nfc to listOf("nfc"),
        FastPath.Feature.Rotation to listOf("otomatik dondur", "otomatik dondurme", "ekrani otomatik dondur", "auto-rotate screen", "auto-rotate", "otomatik dondurmeyi"),
    )

    private fun named(e: UiElement, names: List<String>) = listOfNotNull(e.text, e.hint).any { raw ->
        // Satırın alt yazısı ("Wi-Fi · Bağlı") ve "Wi-Fi kullan" / "Use Wi-Fi" biçimleri aynı ayardır.
        // Android "Wi‑Fi" adını bölünmez tireyle (U+2011) yazar.
        MessageText.fold(raw.replace('\u2011', '-')).substringBefore(" · ").removePrefix("use ").removeSuffix(" kullan").removeSuffix("'i").removeSuffix("'yi").removeSuffix("'u").removeSuffix("'nu").trim() in names
    }

    /** Hızlı ayarlar panelindeki kutucuk ("Bluetooth, Kapalı"). Durumu okunmayan ya da birden çok olan kutucuk `null`: tahminle dokunulmaz. */
    fun tile(s: ScreenObservation, names: List<String>): UiElement? = s.elements.filter { e ->
        e.checked != null && !e.editable && listOfNotNull(e.text, e.hint).any { MessageText.fold(it.replace('\u2011', '-')).split(',', '·', '.').first().trim() in names }
    }.singleOrNull()

    fun find(s: ScreenObservation, names: List<String>): UiElement? {
        val labels = s.elements.filter { !it.editable && named(it, names) }
        val hits = s.elements.filter { sw ->
            sw.checked != null && labels.any { l -> l.id == sw.id || (l.top + l.bottom) / 2 in sw.top..sw.bottom || (sw.top + sw.bottom) / 2 in l.top..l.bottom }
        }
        // İç içe düğümler (satır ve içindeki anahtar) tek anahtardır: en içteki alınır.
        val inner = hits.lastOrNull() ?: return null
        val y = (inner.top + inner.bottom) / 2
        return inner.takeIf { hits.all { y in it.top..it.bottom } }
    }
}
