package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState

class FastPathAgentSessionTest {

    private class RecordingExecutor(private val outcome: FastOutcome) : FastActionExecutor {
        val executed = mutableListOf<FastAction>()
        override suspend fun execute(action: FastAction): FastOutcome {
            executed += action
            return outcome
        }
    }

    private fun session(executor: FastActionExecutor) =
        FastPathAgentSession(executor, fallback = ScriptedAgentSession(stepDelayMs = 0), clock = { 0L })

    private fun List<AgentEvent>.finished() = filterIsInstance<AgentEvent.Finished>().single()

    @Test
    fun `fast command runs without the model and reports verified result`() = runTest {
        val executor = RecordingExecutor(FastOutcome(true, verified = true, detailTr = "Fener açık."))
        val events = session(executor).start("feneri aç").toList()

        assertThat(executor.executed).containsExactly(FastAction.Torch(true))
        assertThat(events.none { it == AgentEvent.StateChanged(AgentState.Planning) }).isTrue()
        val step = events.filterIsInstance<AgentEvent.StepStarted>().single().step
        assertThat(step.action).isInstanceOf(Action.SystemCommand::class.java)
        val done = events.finished()
        assertThat(done.state).isEqualTo(AgentState.Done)
        assertThat(done.result.verified).isTrue()
        assertThat(done.result.evidenceTr).isEqualTo("Fener açık.")
        assertThat(done.result.summaryTr).contains("modele sorulmadı")
    }

    @Test
    fun `unverifiable command is done but not claimed as verified`() = runTest {
        val executor = RecordingExecutor(FastOutcome(true, verified = false, detailTr = "Anahtara dokunarak açın."))
        val done = session(executor).start("Wi-Fi'yi aç").toList().finished()

        assertThat(done.state).isEqualTo(AgentState.Done)
        assertThat(done.result.verified).isFalse()
        assertThat(done.result.evidenceTr).isNull()
        assertThat(done.result.summaryTr).contains("Anahtara dokunarak açın.")
    }

    @Test
    fun `open app step uses the allowlist key`() = runTest {
        val executor = RecordingExecutor(FastOutcome(true))
        val events = session(executor).start("WhatsApp'ı aç").toList()
        assertThat(events.filterIsInstance<AgentEvent.StepStarted>().single().step.action).isEqualTo(Action.OpenApp("whatsapp"))
    }

    @Test
    fun `failure is reported as failed with the reason`() = runTest {
        val executor = RecordingExecutor(FastOutcome(false, detailTr = "Bu telefonda fener yok."))
        val done = session(executor).start("feneri aç").toList().finished()
        assertThat(done.state).isEqualTo(AgentState.Failed)
        assertThat(done.result.summaryTr).isEqualTo("Bu telefonda fener yok.")
    }

    @Test
    fun `executor exception becomes a failure instead of a crash`() = runTest {
        val done = session { error("kamera meşgul") }.start("feneri aç").toList().finished()
        assertThat(done.state).isEqualTo(AgentState.Failed)
    }

    @Test
    fun `other goals go to the fallback agent`() = runTest {
        val executor = RecordingExecutor(FastOutcome(true))
        val events = session(executor).start("WhatsApp'ı aç ve Ahmet'e yaz").toList()
        assertThat(executor.executed).isEmpty()
        assertThat(events.first()).isEqualTo(AgentEvent.StateChanged(AgentState.Planning))
    }

    @Test
    fun `an unknown name of several words goes to the model, one word is told at once`() = runTest {
        val missing = RecordingExecutor(FastOutcome(false, detailTr = "bulamadım"))
        val handed = session(missing).start("sınıf listesini aç").toList()
        assertThat(handed.filterIsInstance<AgentEvent.StepStarted>().size).isGreaterThan(1)
        assertThat(session(missing).start("instagramı aç").toList().finished().result.summaryTr).isEqualTo("bulamadım")
    }
}
