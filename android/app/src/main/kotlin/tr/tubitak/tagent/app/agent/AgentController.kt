package tr.tubitak.tagent.app.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tr.tubitak.tagent.app.ui.home.AgentUiState
import tr.tubitak.tagent.app.ui.home.reduce
import tr.tubitak.tagent.core.agent.AgentSession
import tr.tubitak.tagent.core.model.ConsentDecision

/**
 * Görevin tek sahibi. Uygulama düzeyinde yaşar: ajan başka bir uygulamayı açıp T-Agent
 * ekranı arka plana düştüğünde (hatta ekran kapatılıp yeniden oluşturulduğunda) görev sürer.
 * Ekran ([tr.tubitak.tagent.app.ui.home.AgentViewModel]) ve ekran üstü panel aynı durumu izler.
 */
class AgentController(
    private val session: AgentSession,
    private val scope: CoroutineScope,
    /** Görev başlarken (ör. ön plan hizmetini başlatmak için). */
    private val onStarted: (goal: String) -> Unit = {},
) {

    private val _state = MutableStateFlow(AgentUiState())
    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    private var run: Job? = null

    fun setGoal(goal: String) = _state.update { it.copy(goal = goal) }

    fun start(goal: String = _state.value.goal) {
        val g = goal.trim()
        if (g.isEmpty() || _state.value.state.isRunning) return
        _state.value = AgentUiState(goal = g, state = tr.tubitak.tagent.core.model.AgentState.Planning)
        runCatching { onStarted(g) }
        run = scope.launch {
            try {
                session.start(g).collect { event -> _state.update { it.reduce(event) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Son güvenlik ağı: görevdeki bir hata uygulamayı (ve yardımcı hizmeti) asla çökertmesin.
                android.util.Log.e("TAgent", "görev hatası", e)
                val msg = "Beklenmeyen bir sorun oldu, görev durduruldu. Lütfen yeniden deneyin."
                _state.update {
                    it.copy(
                        state = tr.tubitak.tagent.core.model.AgentState.Failed,
                        consent = null,
                        lastGoal = it.goal.ifBlank { it.lastGoal },
                        goal = "",
                        result = tr.tubitak.tagent.core.model.TaskResult(false, msg, null, it.steps.size, 0),
                    )
                }
            }
        }
    }

    fun stop(source: String) = session.stop(source)

    fun consent(id: String, approve: Boolean) {
        session.resolveConsent(id, if (approve) ConsentDecision.Approve else ConsentDecision.Deny)
    }

    fun newTask() {
        if (_state.value.state.isRunning) return
        run = null
        _state.value = AgentUiState()
    }
}
