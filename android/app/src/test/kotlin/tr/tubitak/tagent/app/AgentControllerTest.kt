package tr.tubitak.tagent.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import tr.tubitak.tagent.app.agent.AgentController
import tr.tubitak.tagent.app.ui.speakable
import tr.tubitak.tagent.core.agent.AgentSession
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision

/** Görevdeki beklenmeyen bir hata uygulamayı (ve onunla yardımcı hizmeti) çökertmemeli. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AgentControllerTest {

    private class ThrowingSession : AgentSession {
        override fun start(goal: String): Flow<AgentEvent> = flow {
            emit(AgentEvent.StateChanged(AgentState.Planning))
            throw IllegalStateException("düğüm geçersiz")
        }
        override fun stop(source: String) = Unit
        override fun resolveConsent(id: String, decision: ConsentDecision) = false
    }

    @Test
    fun unexpectedErrorEndsTaskAsFailedInsteadOfCrashing() {
        val scope = TestScope(UnconfinedTestDispatcher())
        val controller = AgentController(ThrowingSession(), scope)
        controller.start("WhatsApp'ta bir şey yap")
        val state = controller.state.value
        assertThat(state.state).isEqualTo(AgentState.Failed)
        assertThat(state.result?.summaryTr).contains("Beklenmeyen")
        // Yeni görev başlatılabilir.
        controller.newTask()
        assertThat(controller.state.value.state).isEqualTo(AgentState.Idle)
    }

    @Test
    fun speechSkipsTechnicalNotes() {
        assertThat(speakable("Fener açıldı. (Hazır komut; modele sorulmadı.)")).isEqualTo("Fener açıldı.")
        assertThat(speakable("Pil yüzde 80.")).isEqualTo("Pil yüzde 80.")
    }
}
