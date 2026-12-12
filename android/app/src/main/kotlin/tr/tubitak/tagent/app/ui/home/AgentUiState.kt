package tr.tubitak.tagent.app.ui.home

import androidx.compose.runtime.Immutable
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.TaskResult

/**
 * Görev ekranının tek durum nesnesi (değişmez). ViewModel ajan olaylarını
 * [reduce] ile bu nesneye indirger; arayüz yalnızca bunu çizer.
 */
@Immutable
data class AgentUiState(
    val goal: String = "",
    val state: AgentState = AgentState.Idle,
    val steps: List<StepInfo> = emptyList(),
    val consent: ConsentRequest? = null,
    val result: TaskResult? = null,
    val notice: String? = null,
    /** Biten görevin metni (kutu yeni görev için boşaltılır; "Tekrar dene" bunu kullanır). */
    val lastGoal: String = "",
) {
    val currentStep: StepInfo? get() = steps.lastOrNull()
    val canStart: Boolean get() = goal.isNotBlank() && !state.isRunning
    val showResult: Boolean get() = result != null && state.isFinished
}

/** Saf indirgeme fonksiyonu: (durum, olay) → yeni durum. Birim testlerle doğrulanır. */
fun AgentUiState.reduce(event: AgentEvent): AgentUiState = when (event) {
    is AgentEvent.StateChanged -> copy(state = event.state)
    is AgentEvent.StepStarted -> copy(steps = steps + event.step)
    is AgentEvent.StepFinished -> copy(
        steps = steps.map { if (it.index == event.index) it.copy(status = event.status) else it },
    )
    is AgentEvent.ConsentRequested -> copy(consent = event.request)
    is AgentEvent.ConsentResolved -> if (consent?.id == event.id) copy(consent = null) else this
    is AgentEvent.VerificationRejected -> copy(notice = event.missingTr)
    is AgentEvent.Notice -> copy(notice = event.messageTr)
    // Görev bitince yazı kutusu boşalır: kullanıcı "Yeni görev"e basmadan hemen yeni bir şey yazabilir.
    is AgentEvent.Finished -> copy(state = event.state, result = event.result, consent = null, lastGoal = goal, goal = "")
}
