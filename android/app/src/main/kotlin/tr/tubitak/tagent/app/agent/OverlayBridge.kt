package tr.tubitak.tagent.app.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.platform.accessibility.IslandMode
import tr.tubitak.tagent.platform.accessibility.IslandStep
import tr.tubitak.tagent.platform.accessibility.IslandStepState
import tr.tubitak.tagent.platform.accessibility.OverlayState
import tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService

/**
 * T-Agent ekranı görünmezken (ajan başka uygulamadayken) görevin durumunu ekranın üstündeki
 * adada gösterir: şu anki adım, Durdur, Evet/Hayır onayları ve sonuç.
 */
class OverlayBridge(
    private val controller: AgentController,
    scope: CoroutineScope,
    /** T-Agent ekranını öne getirir ("Uygulamaya dön"). */
    private val openApp: () -> Unit = {},
) {

    /** T-Agent ekranı şu an görünüyor mu (MainActivity onStart/onStop). */
    val appVisible = MutableStateFlow(false)

    private var startedAt = 0L

    init {
        scope.launch {
            combine(controller.state, appVisible, TAgentAccessibilityService.connected) { s, visible, _ -> s to visible }
                .collectLatest { (s, visible) ->
                    val overlay = TAgentAccessibilityService.instance?.overlay ?: return@collectLatest
                    overlay.onStop = { controller.stop("ekran paneli") }
                    overlay.onConsent = { id, approve -> controller.consent(id, approve) }
                    overlay.onOpenApp = openApp
                    // Görev başlangıcı: adadaki "· 8 sn" süresi buradan sayılır.
                    if (!s.state.isRunning) startedAt = 0L else if (startedAt == 0L) startedAt = System.currentTimeMillis()
                    when {
                        visible || s.state == AgentState.Idle -> overlay.hide()
                        s.state.isRunning -> {
                            val c = s.consent
                            val last = s.currentStep?.descriptionTr
                            val status = when {
                                c != null -> "Onayınızı bekliyorum"
                                s.state == AgentState.Planning && last != null -> "Düşünüyorum. Son adım: $last"
                                s.state == AgentState.Planning -> "Düşünüyorum…"
                                s.state == AgentState.Verifying -> "Sonucu ekranda kontrol ediyorum…"
                                last != null -> last
                                else -> "${s.state.labelTr}…"
                            }
                            val mode = when {
                                c != null -> IslandMode.Waiting
                                s.state == AgentState.Acting -> IslandMode.Acting
                                else -> IslandMode.Thinking
                            }
                            val steps = s.steps.takeLast(4).map {
                                IslandStep(
                                    it.descriptionTr,
                                    when (it.status) {
                                        StepStatus.Running -> IslandStepState.Running
                                        StepStatus.Failed -> IslandStepState.Failed
                                        else -> IslandStepState.Done
                                    },
                                )
                            }
                            overlay.show(OverlayState(status, c?.id, c?.questionTr, c?.detailTr, mode = mode, startedAtMs = startedAt, steps = steps))
                        }
                        s.result != null -> {
                            // Sonuç ekranda doğrulanmadıysa "Tamamlandı" denmez (uygulamadaki kartla aynı).
                            val title = if (s.state == AgentState.Done && !s.result.verified) "Yapıldı" else s.state.labelTr
                            overlay.show(OverlayState("$title. ${s.result.summaryTr}", finished = true, mode = IslandMode.Done))
                            delay(30_000)
                            overlay.hide()
                        }
                        else -> overlay.hide()
                    }
                }
        }
    }
}
