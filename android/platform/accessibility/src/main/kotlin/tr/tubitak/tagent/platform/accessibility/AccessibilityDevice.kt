package tr.tubitak.tagent.platform.accessibility

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.tubitak.tagent.core.agent.ActionOutcome
import tr.tubitak.tagent.core.agent.DeviceController
import tr.tubitak.tagent.core.agent.ScreenObservation
import tr.tubitak.tagent.core.model.Action

/** Ajan çekirdeğinin [DeviceController] arabirimini erişilebilirlik hizmetine bağlar. */
object AccessibilityDevice : DeviceController {

    override val isReady: Boolean get() = TAgentAccessibilityService.instance != null

    override suspend fun observe(includeScreenshot: Boolean): ScreenObservation? {
        val service = TAgentAccessibilityService.instance ?: return null
        // Düğüm ağacı okuma çok sayıda süreçler arası çağrı yapar: ana iş parçacığını (arayüzü) bekletmesin.
        return withContext(Dispatchers.Default) { service.reader.observe(includeScreenshot) }
    }

    override suspend fun perform(action: Action): ActionOutcome {
        val service = TAgentAccessibilityService.instance ?: return ActionOutcome(false, "Erişilebilirlik hizmeti kapalı.")
        return withContext(Dispatchers.Default) { service.performer.perform(action) }
    }
}
