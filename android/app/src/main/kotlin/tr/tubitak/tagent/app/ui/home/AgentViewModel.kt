package tr.tubitak.tagent.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tr.tubitak.tagent.core.agent.AgentSession
import tr.tubitak.tagent.core.model.ConsentDecision

/**
 * Görev ekranının durum sahibi. Olaylar aşağıdan yukarı (on… fonksiyonları),
 * durum yukarıdan aşağı ([uiState]) akar.
 */
class AgentViewModel(private val session: AgentSession) : ViewModel() {

    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private var run: Job? = null

    fun onGoalChange(goal: String) = _uiState.update { it.copy(goal = goal) }

    fun onStart() {
        val goal = _uiState.value.goal.trim()
        if (goal.isEmpty() || _uiState.value.state.isRunning) return
        _uiState.update { AgentUiState(goal = goal) }
        run = viewModelScope.launch {
            session.start(goal).collect { event -> _uiState.update { it.reduce(event) } }
        }
    }

    fun onStop() = session.stop("uygulama")

    fun onConsent(approve: Boolean) {
        val request = _uiState.value.consent ?: return
        session.resolveConsent(request.id, if (approve) ConsentDecision.Approve else ConsentDecision.Deny)
    }

    fun onNewTask() {
        if (_uiState.value.state.isRunning) return
        run = null
        _uiState.value = AgentUiState()
    }

    override fun onCleared() {
        session.stop("ekran kapandı")
        super.onCleared()
    }
}
