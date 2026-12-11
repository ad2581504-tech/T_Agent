package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * T-Agent erişilebilirlik hizmeti.
 *
 * Faz 1: yalnızca bağlandığını bildirir. Faz 2'de düğüm ağacı okuma,
 * `takeScreenshot`, `ACTION_CLICK` / `ACTION_SET_TEXT` eylemleri buraya eklenir.
 */
class TAgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        connectedState.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        connectedState.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        connectedState.value = false
        super.onDestroy()
    }

    companion object {
        private val connectedState = MutableStateFlow(false)

        /** Hizmet şu an bu süreçte bağlı mı. */
        val connected: StateFlow<Boolean> = connectedState.asStateFlow()

        /** Kullanıcı hizmeti Ayarlar'dan açmış mı (süreç başlamadan da okunabilir). */
        fun isEnabledInSettings(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = ComponentName(context, TAgentAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
