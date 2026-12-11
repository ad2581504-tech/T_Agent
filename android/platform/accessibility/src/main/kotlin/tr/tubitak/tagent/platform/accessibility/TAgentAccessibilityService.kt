package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * T-Agent erişilebilirlik hizmeti: ajanın telefonu gördüğü ve kullandığı tek yer.
 *
 * - Ekranı okuma: [ScreenReader] (düğüm ağacı + API 30+ ekran görüntüsü).
 * - Eylemler: [ActionPerformer] (önce düğüm eylemleri, olmazsa dokunma hareketi).
 * - Başka uygulamadayken görünen Durdur/onay paneli: [AgentOverlay].
 *
 * Hizmet yalnızca ajan çalışırken eylem yapar; kendi başına hiçbir şey başlatmaz.
 * Olay akışını dinlemez (`onAccessibilityEvent` boş): ekran yalnızca ajan sorduğunda okunur.
 */
class TAgentAccessibilityService : AccessibilityService() {

    internal val reader by lazy { ScreenReader(this) }
    internal val performer by lazy { ActionPerformer(this, reader) }
    val overlay by lazy { AgentOverlay(this) }

    override fun onCreate() {
        super.onCreate()
        ServiceHealth.record(this, "hizmet oluşturuldu")
    }

    override fun onServiceConnected() {
        // Bağlanırken hiçbir hata hizmeti düşürmesin: sistem çöken hizmeti "düzgün çalışmıyor"
        // diye işaretler ve kullanıcı kapatıp açana kadar yeniden bağlamaz.
        try {
            super.onServiceConnected()
            instanceRef = this
            connectedState.value = true
            lastErrorRef = null
            Log.i(TAG, "hizmet bağlandı")
            ServiceHealth.record(this, "hizmet bağlandı")
        } catch (t: Throwable) {
            lastErrorRef = t.toString()
            ServiceHealth.record(this, "bağlanırken hata: $t")
            Log.e(TAG, "hizmet bağlanırken hata", t)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        ServiceHealth.record(this, "sistem hizmeti ayırdı")
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ServiceHealth.record(this, "hizmet kapandı")
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        overlay.hide()
        if (instanceRef === this) instanceRef = null
        connectedState.value = false
    }

    companion object {
        private val connectedState = MutableStateFlow(false)

        @Volatile private var instanceRef: TAgentAccessibilityService? = null
        @Volatile private var lastErrorRef: String? = null
        private const val TAG = "TAgent"

        /** Hizmet bağlanırken oluşan son hata (tanılama ekranı için). */
        val lastError: String? get() = lastErrorRef

        /** Bağlı hizmet (yoksa `null`). */
        val instance: TAgentAccessibilityService? get() = instanceRef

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
