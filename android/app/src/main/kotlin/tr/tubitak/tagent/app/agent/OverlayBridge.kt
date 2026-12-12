package tr.tubitak.tagent.app.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.platform.accessibility.OverlayState
import tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService

/**
 * T-Agent ekranı görünmezken (ajan başka uygulamadayken) görevin durumunu ekranın üstündeki
 * panelde gösterir: şu anki adım, Durdur, Evet/Hayır onayları ve sonuç.
 */
class OverlayBridge(
    private val controller: AgentController,
    scope: CoroutineScope,
    /** T-Agent ekranını öne getirir ("Uygulamaya dön"). */
    private val openApp: () -> Unit = {},
) {

    /** T-Agent ekranı şu an görünüyor mu (MainActivity onStart/onStop). */
    val appVisible = MutableStateFlow(false)

    init {
        scope.launch {
            combine(controller.state, appVisible, TAgentAccessibilityService.connected) { s, visible, _ -> s to visible }
                .collectLatest { (s, visible) ->
                    val overlay = TAgentAccessibilityService.instance?.overlay ?: return@collectLatest
                    overlay.onStop = { controller.stop("ekran paneli") }
                    overlay.onConsent = { id, approve -> controller.consent(id, approve) }
                    overlay.onOpenApp = openApp
                    when {
                        visible || s.state == AgentState.Idle -> overlay.hide()
                        s.state.isRunning -> {
                            val c = s.consent
                            val last = s.currentStep?.descriptionTr
                            val status = when {
                                s.state == AgentState.Planning && last != null -> "T-Agent düşünüyor…\nSon adım: $last"
                                s.state == AgentState.Planning -> "T-Agent düşünüyor…"
                                s.state == AgentState.Verifying -> "T-Agent sonucu ekranda kontrol ediyor…"
                                last != null -> "T-Agent: $last"
                                else -> "T-Agent: ${s.state.labelTr}…"
                            }
                            overlay.show(OverlayState(status, c?.id, c?.questionTr, c?.detailTr))
                        }
                        s.result != null -> {
                            overlay.show(OverlayState("T-Agent: ${s.state.labelTr}. ${s.result.summaryTr}", finished = true))
                            delay(30_000)
                            overlay.hide()
                        }
                        else -> overlay.hide()
                    }
                }
        }
    }
}
