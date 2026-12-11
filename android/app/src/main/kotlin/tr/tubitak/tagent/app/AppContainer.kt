package tr.tubitak.tagent.app

import android.content.Context
import tr.tubitak.tagent.core.agent.AgentSession
import tr.tubitak.tagent.core.agent.ScriptedAgentSession
import tr.tubitak.tagent.data.store.DataStoreSettingsRepository
import tr.tubitak.tagent.data.store.KeystoreSecretStore
import tr.tubitak.tagent.data.store.SecretStore
import tr.tubitak.tagent.data.store.SettingsRepository

/**
 * Elle bağımlılık enjeksiyonu (constructor injection). Proje büyüdükçe
 * (Faz 2+: servis, ağ, denetim kaydı) Hilt'e geçilebilir; şimdilik tek dosya yeterli.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings: SettingsRepository = DataStoreSettingsRepository(appContext)
    val secrets: SecretStore = KeystoreSecretStore(appContext)

    /** Faz 1: senaryolu (sahte) ajan. Faz 2'de gerçek AgentRuntime ile değişir. */
    fun newAgentSession(): AgentSession = ScriptedAgentSession()
}
