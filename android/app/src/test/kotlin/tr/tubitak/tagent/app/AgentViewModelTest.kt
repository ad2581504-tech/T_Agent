package tr.tubitak.tagent.app

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import tr.tubitak.tagent.app.ui.home.AgentUiState
import tr.tubitak.tagent.app.ui.home.AgentViewModel
import tr.tubitak.tagent.app.ui.home.reduce
import tr.tubitak.tagent.core.agent.ScriptedAgentSession
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus

@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = AgentViewModel(ScriptedAgentSession(stepDelayMs = 100, clock = { 0 }))

    @Test
    fun `start is disabled for an empty goal`() {
        val vm = vm()
        assertThat(vm.uiState.value.canStart).isFalse()
        vm.onGoalChange("  ")
        assertThat(vm.uiState.value.canStart).isFalse()
        vm.onGoalChange("Wi-Fi'yi aç")
        assertThat(vm.uiState.value.canStart).isTrue()
    }

    @Test
    fun `a task ends with a verified result`() = runTest(dispatcher) {
        val vm = vm()
        vm.onGoalChange("Wi-Fi'yi aç")
        vm.onStart()
        advanceUntilIdle()
        val s = vm.uiState.value
        assertThat(s.state).isEqualTo(AgentState.Done)
        assertThat(s.result?.verified).isTrue()
        assertThat(s.steps.map { it.status }).containsExactly(StepStatus.Succeeded, StepStatus.Succeeded)
        assertThat(s.showResult).isTrue()
    }

    @Test
    fun `consent dialog appears and denial stops the task`() = runTest(dispatcher) {
        val vm = vm()
        vm.onGoalChange("Ahmet'e mesaj gönder")
        vm.onStart()
        advanceTimeBy(1_000)
        assertThat(vm.uiState.value.consent).isNotNull()
        assertThat(vm.uiState.value.state).isEqualTo(AgentState.AwaitingConsent)
        vm.onConsent(approve = false)
        advanceUntilIdle()
        assertThat(vm.uiState.value.consent).isNull()
        assertThat(vm.uiState.value.state).isEqualTo(AgentState.Stopped)
        assertThat(vm.uiState.value.result?.verified).isFalse()
    }

    @Test
    fun `stop button stops a running task`() = runTest(dispatcher) {
        val vm = vm()
        vm.onGoalChange("alarm kur")
        vm.onStart()
        advanceTimeBy(250)
        vm.onStop()
        advanceUntilIdle()
        assertThat(vm.uiState.value.state).isEqualTo(AgentState.Stopped)
    }

    @Test
    fun `new task resets the screen`() = runTest(dispatcher) {
        val vm = vm()
        vm.onGoalChange("Wi-Fi'yi aç")
        vm.onStart()
        advanceUntilIdle()
        vm.onNewTask()
        assertThat(vm.uiState.value).isEqualTo(AgentUiState())
    }

    @Test
    fun `step finished updates only the matching step`() {
        val s = AgentUiState()
            .reduce(AgentEvent.StepStarted(StepInfo(1, Action.Back, "Geri")))
            .reduce(AgentEvent.StepStarted(StepInfo(2, Action.Home, "Ana ekran")))
            .reduce(AgentEvent.StepFinished(1, StepStatus.Failed))
        assertThat(s.steps.map { it.status }).containsExactly(StepStatus.Failed, StepStatus.Running).inOrder()
        assertThat(s.currentStep?.index).isEqualTo(2)
    }
}
