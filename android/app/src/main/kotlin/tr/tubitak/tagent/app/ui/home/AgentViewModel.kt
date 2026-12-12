package tr.tubitak.tagent.app.ui.home

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import tr.tubitak.tagent.app.agent.AgentController
import tr.tubitak.tagent.core.agent.AgentSession

/**
 * Görev ekranının ince yüzü. Olaylar aşağıdan yukarı (on… fonksiyonları), durum yukarıdan
 * aşağı ([uiState]) akar. Görevin kendisi uygulama düzeyindeki [AgentController]'da yaşar.
 */
class AgentViewModel(private val controller: AgentController) : ViewModel() {

    /** Testler için: kendi denetleyicisiyle. */
    constructor(session: AgentSession) : this(AgentController(session, CoroutineScope(SupervisorJob() + Dispatchers.Main)))

    val uiState: StateFlow<AgentUiState> = controller.state

    fun onGoalChange(goal: String) = controller.setGoal(goal)

    fun onStart() = controller.start()

    /** Hazır komut düğmesi: yazıp hemen başlatır. */
    fun onQuickCommand(command: String) {
        controller.setGoal(command)
        controller.start(command)
    }

    fun onStop() = controller.stop("uygulama")

    fun onConsent(approve: Boolean) {
        val request = uiState.value.consent ?: return
        controller.consent(request.id, approve)
    }

    fun onNewTask() = controller.newTask()

    /** Biten görevi aynı metinle yeniden başlat. */
    fun onRetry() {
        val goal = uiState.value.lastGoal
        if (goal.isNotBlank()) controller.start(goal)
    }
}
