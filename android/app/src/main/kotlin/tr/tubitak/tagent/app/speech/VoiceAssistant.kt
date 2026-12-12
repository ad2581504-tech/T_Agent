package tr.tubitak.tagent.app.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tr.tubitak.tagent.app.agent.AgentController
import tr.tubitak.tagent.core.agent.VoiceCommands
import tr.tubitak.tagent.core.agent.VoiceCommands.Reply
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.data.store.AppSettings

/**
 * Eller serbest kullanım ve uyandırma sözü.
 *
 * - Görev sürerken her yeni adım kısa bir cümleyle söylenir; "dur" / "iptal" denince görev durur.
 * - Onay sorusu sesli sorulur, "evet" / "hayır" ile cevaplanır. Mesaj göndermek gibi yüksek riskli adımda
 *   "evet gönder" gerekir. Anlaşılmazsa iki kez sorulur, sonra ekrandaki düğmeler beklenir (onay asla
 *   kendiliğinden verilmez).
 * - Uygulama ekrandayken ve görev yokken "Merhaba asistan" dinlenir; duyulunca [wake] olayı gelir ve ekran
 *   telefonun konuşma tanıma penceresini açar (görev serbest cümleyle söylenir).
 * - T-Agent konuşurken mikrofon dinlenmez.
 */
class VoiceAssistant(
    private val agent: AgentController,
    settings: Flow<AppSettings>,
    appVisible: StateFlow<Boolean>,
    private val speaker: Speaker,
    private val listener: Listener,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) {
    private val _status = MutableStateFlow<String?>(null)
    /** Ekranda gösterilecek kısa durum ("“Merhaba asistan” deyin", "Dinliyorum: evet ya da hayır"). */
    val status: StateFlow<String?> = _status

    private val _wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val wake: SharedFlow<Unit> = _wake

    /** Uyandırma sözünden sonra telefonun konuşma penceresi açıkken uyandırma dinlenmez. */
    private val awaitingCommand = MutableStateFlow(false)

    /** Mikrofon izni verilince yeniden değerlendirmek için. */
    private val tick = MutableStateFlow(0)

    fun refresh() {
        tick.value++
    }

    private sealed interface Mode {
        data object Off : Mode
        data object Wake : Mode
        data object Running : Mode
        data class Consent(val request: ConsentRequest) : Mode
    }

    init {
        // Adımları sesli söyle.
        scope.launch {
            var spokenIndex = -1
            combine(agent.state, settings) { s, st -> s to st.handsFree }.collect { (s, on) ->
                if (!s.state.isRunning) {
                    spokenIndex = -1
                    return@collect
                }
                val step = s.currentStep ?: return@collect
                if (on && step.index > spokenIndex && s.consent == null) {
                    spokenIndex = step.index
                    speaker.enqueue(VoiceCommands.speakable(step.descriptionTr))
                }
            }
        }
        // Sonucu ve (eller serbest kapalıyken) onay sorusunu sesli oku: ekran arka plandayken de çalışır.
        scope.launch {
            var lastResult: Any? = null
            var lastConsent: String? = null
            combine(agent.state, settings) { s, st -> s to st }.collect { (s, st) ->
                val r = s.result
                if (r != null && r !== lastResult) {
                    lastResult = r
                    if (st.handsFree || st.speakResults) speaker.speak(VoiceCommands.speakable(r.summaryTr))
                }
                val c = s.consent
                if (c != null && c.id != lastConsent) {
                    lastConsent = c.id
                    // Eller serbestte soru, dinleme kipinde (cevap beklenerek) sorulur.
                    if (st.speakResults && !st.handsFree) speaker.speak(VoiceCommands.speakable(c.questionTr))
                }
            }
        }
        // Dinleme kipi: durum değişince öncekini bırak, yenisine geç.
        scope.launch {
            val waitingOrTick = combine(awaitingCommand, tick) { w, _ -> w }
            combine(agent.state, settings, appVisible, waitingOrTick, listener.modelState) { s, st, visible, waiting, model ->
                val ready = model is Listener.ModelState.Ready && listener.micGranted()
                when {
                    !ready -> Mode.Off
                    st.handsFree && s.state.isRunning && s.consent != null -> Mode.Consent(s.consent!!)
                    st.handsFree && s.state.isRunning -> Mode.Running
                    st.wakeWord && visible && !s.state.isRunning && !waiting -> Mode.Wake
                    else -> Mode.Off
                }
            }.distinctUntilChanged().collectLatest { mode ->
                try {
                    run(mode)
                } finally {
                    listener.stopListening()
                    _status.value = null
                }
            }
        }
    }

    /** Ekran, uyandırma sonrası konuşma penceresi kapanınca çağırır. */
    fun commandFinished() {
        awaitingCommand.value = false
    }

    private suspend fun run(mode: Mode) {
        when (mode) {
            Mode.Off -> Unit
            Mode.Wake -> {
                _status.value = "“Merhaba asistan” deyince dinlemeye başlarım."
                listenWhileQuiet(VoiceCommands.wakeGrammar) { heard ->
                    if (VoiceCommands.isWake(heard)) {
                        log("uyandırma sözü duyuldu")
                        awaitingCommand.value = true
                        _wake.tryEmit(Unit)
                        scope.launch {
                            // Pencere hiç açılmazsa ya da kapanış haber verilmezse dinleme bir süre sonra yeniden başlar.
                            delay(30_000)
                            awaitingCommand.value = false
                        }
                    }
                }
            }
            Mode.Running -> {
                _status.value = "Durdurmak için “dur” deyin."
                listenWhileQuiet(VoiceCommands.stopGrammar) { heard ->
                    if (VoiceCommands.isStop(heard)) {
                        log("sesle durduruldu")
                        agent.stop("ses")
                    }
                }
            }
            is Mode.Consent -> consent(mode.request)
        }
    }

    /** Konuşma bitince sürekli dinle; T-Agent yeniden konuşmaya başlayınca dinlemeyi bırak. */
    private suspend fun listenWhileQuiet(words: List<String>, onText: (String) -> Unit) {
        speaker.speaking.collectLatest { talking ->
            if (talking) {
                listener.stopListening()
            } else {
                delay(250)
                listener.listenContinuously(words, onText)
            }
        }
    }

    private suspend fun consent(request: ConsentRequest) {
        val prompt = VoiceCommands.consentPrompt(request)
        speaker.say(VoiceCommands.speakable(prompt))
        repeat(2) { attempt ->
            _status.value = "Dinliyorum: " + if (request.risk == tr.tubitak.tagent.core.model.RiskLevel.High) "“evet gönder” ya da “hayır”" else "“evet” ya da “hayır”"
            val heard = listener.listenOnce(VoiceCommands.consentGrammar, timeoutMs = 9_000)
            when (heard?.let { VoiceCommands.parseConsent(it, request.risk) } ?: Reply.Unknown) {
                Reply.Yes -> {
                    log("sesle onaylandı")
                    agent.consent(request.id, true)
                    return
                }
                Reply.No -> {
                    log("sesle reddedildi")
                    agent.consent(request.id, false)
                    return
                }
                Reply.Stop -> {
                    agent.stop("ses")
                    return
                }
                Reply.Unknown -> {
                    _status.value = null
                    if (attempt == 0) speaker.say("Anlayamadım. " + VoiceCommands.speakable(prompt))
                }
            }
        }
        _status.value = null
        speaker.say("Ekrandaki düğmeye dokunarak cevap verebilirsiniz.")
    }

    /** Ayar ekranı için: model ve mikrofon durumu. */
    val ready: Flow<Boolean> = listener.modelState.map { it is Listener.ModelState.Ready }
}
