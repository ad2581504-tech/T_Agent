package tr.tubitak.tagent.platform.accessibility

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.tubitak.tagent.core.agent.ActionOutcome
import tr.tubitak.tagent.core.agent.DeviceController
import tr.tubitak.tagent.core.agent.ScreenObservation
import tr.tubitak.tagent.core.model.Action

/** Ajan çekirdeğinin [DeviceController] arabirimini erişilebilirlik hizmetine bağlar. */
object AccessibilityDevice : DeviceController {

    @Volatile private var appContext: android.content.Context? = null

    /** Uygulama açılırken bir kez çağrılır (hizmetin ayarlarda açık olup olmadığını okumak için). */
    fun init(context: android.content.Context) {
        appContext = context.applicationContext
    }

    override val isReady: Boolean get() = TAgentAccessibilityService.instance != null

    override val ownPackageName: String? get() = appContext?.packageName

    override val notReadyReasonTr: String
        get() {
            val enabled = appContext?.let { TAgentAccessibilityService.isEnabledInSettings(it) } ?: false
            return if (enabled) {
                "T-Agent Yardımcı ayarlarda açık görünüyor ama çalışmıyor (telefon hizmeti durdurmuş). " +
                    "Ana ekrandaki \"Hizmet çalışmıyor\" kartındaki adımları izleyin: otomatik başlatmayı açın, " +
                    "pil kısıtlamasını kaldırın, sonra hizmeti kapatıp yeniden açın."
            } else {
                "Bu görev için erişilebilirlik hizmeti gerekli. Ayarlar'dan T-Agent Yardımcı hizmetini açın."
            }
        }

    override suspend fun observe(includeScreenshot: Boolean): ScreenObservation? {
        val service = TAgentAccessibilityService.instance ?: return null
        // Düğüm ağacı okuma çok sayıda süreçler arası çağrı yapar: ana iş parçacığını (arayüzü) bekletmesin.
        return withContext(Dispatchers.Default) {
            try {
                service.reader.observe(includeScreenshot)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Telefonun erişilebilirlik ağacı okunurken hata: bu adımda ekran okunamadı say.
                android.util.Log.w("TAgent", "ekran okunamadı", e)
                null
            }
        }
    }

    override suspend fun observeDeep(): ScreenObservation? = read { it.observeDeep() }

    override suspend fun observeSwitches(): ScreenObservation? = read { it.observeSwitches() }

    private suspend fun read(look: (ScreenReader) -> ScreenObservation): ScreenObservation? {
        val service = TAgentAccessibilityService.instance ?: return null
        return withContext(Dispatchers.Default) {
            try {
                look(service.reader)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("TAgent", "ekran okunamadı", e)
                null
            }
        }
    }

    override suspend fun setBrightness(change: (Float) -> Float): Float? {
        val service = TAgentAccessibilityService.instance ?: return null
        return withContext(Dispatchers.Default) {
            try {
                service.performer.setBrightness(change)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("TAgent", "parlaklık ayarlanamadı", e)
                null
            }
        }
    }

    override suspend fun perform(action: Action): ActionOutcome {
        val service = TAgentAccessibilityService.instance ?: return ActionOutcome(false, "Erişilebilirlik hizmeti kapalı.")
        return withContext(Dispatchers.Default) {
            try {
                service.performer.perform(action)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("TAgent", "eylem uygulanamadı", e)
                ActionOutcome(false, "Eylem uygulanamadı (${e::class.simpleName}).")
            }
        }
    }
}
