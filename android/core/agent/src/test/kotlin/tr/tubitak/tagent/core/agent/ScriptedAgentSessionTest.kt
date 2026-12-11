package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision

@OptIn(ExperimentalCoroutinesApi::class)
class ScriptedAgentSessionTest {

    private fun List<AgentEvent>.finished() = filterIsInstance<AgentEvent.Finished>().single()
    private fun List<AgentEvent>.states() = filterIsInstance<AgentEvent.StateChanged>().map { it.state }

    @Test
    fun `done is reported only after verification`() = runTest {
        val events = ScriptedAgentSession(clock = { 0 }).start("Wi-Fi'yi aç").toList()
        val states = events.states()
        assertThat(states.indexOf(AgentState.Verifying)).isLessThan(states.indexOf(AgentState.Done))
        assertThat(events.finished().result.verified).isTrue()
        assertThat(events.finished().result.evidenceTr).isNotEmpty()
    }

    @Test
    fun `risky step waits for consent and approval continues`() = runTest {
        val session = ScriptedAgentSession(clock = { 0 })
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            session.start("Ahmet'e mesaj gönder").collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) session.resolveConsent(e.request.id, ConsentDecision.Approve)
            }
        }
        advanceUntilIdle()
        job.join()
        assertThat(events.finished().state).isEqualTo(AgentState.Done)
    }

    @Test
    fun `denied consent stops without claiming success`() = runTest {
        val session = ScriptedAgentSession(clock = { 0 })
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            session.start("Ahmet'e mesaj gönder").collect { e ->
                events += e
                if (e is AgentEvent.ConsentRequested) session.resolveConsent(e.request.id, ConsentDecision.Deny)
            }
        }
        advanceUntilIdle()
        job.join()
        assertThat(events.finished().state).isEqualTo(AgentState.Stopped)
        assertThat(events.finished().result.verified).isFalse()
    }

    @Test
    fun `consent timeout counts as deny`() = runTest {
        val events = ScriptedAgentSession(consentTimeoutMs = 5_000, clock = { 0 }).start("mesaj gönder").toList()
        assertThat(events.filterIsInstance<AgentEvent.ConsentResolved>().single().decision).isEqualTo(ConsentDecision.Deny)
        assertThat(events.finished().state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `stop ends the task between steps`() = runTest {
        val session = ScriptedAgentSession(clock = { 0 })
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            session.start("alarm kur").collect { e ->
                events += e
                if (e is AgentEvent.StepStarted && e.step.index == 1) session.stop("test")
            }
        }
        advanceUntilIdle()
        job.join()
        assertThat(events.finished().state).isEqualTo(AgentState.Stopped)
        assertThat(events.filterIsInstance<AgentEvent.StepStarted>()).hasSize(1)
    }

    @Test
    fun `stop during verification is not reported as done`() = runTest {
        val session = ScriptedAgentSession(clock = { 0 })
        val events = mutableListOf<AgentEvent>()
        val job = launch {
            session.start("Wi-Fi'yi aç").collect { e ->
                events += e
                if (e is AgentEvent.StateChanged && e.state == AgentState.Verifying) session.stop("test")
            }
        }
        advanceUntilIdle()
        job.join()
        assertThat(events.finished().state).isEqualTo(AgentState.Stopped)
        assertThat(events.finished().result.verified).isFalse()
    }

    @Test
    fun `unknown consent id is rejected`() {
        assertThat(ScriptedAgentSession().resolveConsent("yok", ConsentDecision.Approve)).isFalse()
    }
}
