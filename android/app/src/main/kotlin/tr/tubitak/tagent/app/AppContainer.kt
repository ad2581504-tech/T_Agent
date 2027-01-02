package tr.tubitak.tagent.app

import android.content.Context
import tr.tubitak.tagent.app.fastpath.AndroidFastActionExecutor
import tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService
import tr.tubitak.tagent.core.agent.FastPathAgentSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tr.tubitak.tagent.app.agent.AgentController
import tr.tubitak.tagent.app.agent.OverlayBridge
import tr.tubitak.tagent.core.agent.AgentRuntime
import tr.tubitak.tagent.core.agent.NimChatModel
import tr.tubitak.tagent.core.agent.ModelRoute
import tr.tubitak.tagent.core.agent.ProviderRouter
import tr.tubitak.tagent.core.agent.RuntimeConfig
import tr.tubitak.tagent.data.store.AppSettings
import tr.tubitak.tagent.platform.accessibility.AccessibilityDevice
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
    /** Son görevlerin adım adım kaydı (Tanılama). */
    val taskLog = TaskLog(appContext)

    /** Sesli okuma: telefonun sesi ya da (ayarlarda seçilirse) Gemini / ElevenLabs. */
    val speaker = tr.tubitak.tagent.app.speech.Speaker(
        appContext,
        cloud = tr.tubitak.tagent.app.speech.CloudVoice(log = { taskLog.add(it) }),
        config = {
            val s = settings.settings.first()
            tr.tubitak.tagent.app.speech.VoiceConfig(
                engine = AppSettings.VOICE_DEVICE, // bulut sesleri anahtar ayarı gerektirdiği için kaldırıldı
                privacy = s.privacyMode,
                slow = s.elderMode,
                geminiKey = null,
                geminiModel = s.geminiTtsModel.ifBlank { AppSettings.DEFAULT_GEMINI_TTS },
                geminiVoice = AppSettings.GEMINI_TTS_VOICE,
                elevenKey = null,
                elevenVoice = s.elevenVoiceId.ifBlank { AppSettings.DEFAULT_ELEVEN_VOICE },
            )
        },
    )

    /** Telefonda çalışan Türkçe konuşma tanıma (eller serbest, uyandırma sözü). */
    val listener = tr.tubitak.tagent.app.speech.Listener(appContext, log = { taskLog.add(it) })

    init {
        AccessibilityDevice.init(appContext)
    }

    private val fast = AndroidFastActionExecutor(
        appContext,
        globalAction = { code -> TAgentAccessibilityService.instance?.performGlobalAction(code) },
    )

    // Tüm kurulumlar aynı EVREN adresini ve derlemede gömülü anahtarı kullanır; ayar yoktur.
    // Ana model 12 sn'de yanıt vermezse yedek model de sorulur, ilk gelen yanıt kullanılır.
    private val evrenKey: String? = BuildConfig.EVREN_API_KEY.ifBlank { null }
    // EVREN: NIM'e özgü alanlar (top_p, chat_template_kwargs) gönderilmez; yanıt JSON nesnesi istenir.
    // Her model kendi istemcisini (bağlantısını) kullanır: ölü bir bağlantı ikisini birden bekletmesin.
    private fun evrenModel(retryBudgetMs: Long) = NimChatModel(
        apiKey = { evrenKey },
        retryBudgetMs = retryBudgetMs,
        providerName = "EVREN",
        nimExtensions = false,
        jsonMode = true,
    )
    private val evrenRoutes = listOf(
        // Meşgulse bir kez dener, sonra hemen yedeğe geçilir; yedek daha sabırlıdır.
        ModelRoute("EVREN", evrenModel(3_000), NimChatModel.EVREN_MODEL, evrenKey != null),
        ModelRoute("EVREN yedek", evrenModel(30_000), NimChatModel.EVREN_BACKUP_MODEL, evrenKey != null),
    )
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("TAgent", "arka plan hatası", e) },
    )

    /** Telefonda çalışan konumlandırıcı (GoClick-TR); Ayarlar > Gelişmiş'ten indirilir, varsayılan kapalı. */
    val localModel = tr.tubitak.tagent.app.agent.LocalModel(appContext, log = { taskLog.add(it) })

    fun downloadLocalModel() {
        appScope.launch { localModel.download() }
    }

    private val runtime = AgentRuntime(
        device = AccessibilityDevice,
        model = ProviderRouter(log = { taskLog.add(it) }) { evrenRoutes },
        opener = { name -> fast.openByName(name) },
        config = {
            val s = settings.settings.first()
            // Kurulumdaki söz: bilgilendirme kabul edilmeden ekran bilgisi yapay zekâya gitmez.
            if (!s.disclosureAccepted) {
                throw tr.tubitak.tagent.core.agent.ModelException(
                    "Yapay zekâ görevleri için önce bilgilendirmeyi kabul etmeniz gerekiyor: Ayarlar > \"${appContext.getString(R.string.settings_rerun_onboarding)}\".",
                )
            }
            RuntimeConfig(plannerModel = NimChatModel.EVREN_MODEL, verifierModel = "", privacy = s.privacyMode)
        },
        ownPackage = appContext.packageName,
        log = { taskLog.add(it) },
        localGrounder = { if (settings.settings.first().localGrounder) localModel.grounder() else null },
        ready = { goal, text -> session.runRewritten(goal, text) },
    )

    /** Tembel: [runtime] hazır komuta çevirdiği görevi buraya geri verir, ikisi birbirini tanır. */
    private val session: FastPathAgentSession by lazy {
        FastPathAgentSession(
            fast,
            fallback = runtime,
            messages = tr.tubitak.tagent.core.agent.MessageFlow(
                port = tr.tubitak.tagent.app.fastpath.AndroidMessaging(appContext),
                device = AccessibilityDevice,
                log = { taskLog.add(it) },
            ),
            saves = tr.tubitak.tagent.core.agent.SaveFlow(
                executor = fast,
                device = AccessibilityDevice,
                nextAlarmIs = fast::nextAlarmIs,
                log = { taskLog.add(it) },
                contactSaved = fast::contactSaved,
                permissionOn = fast::permissionOn,
                settingOn = fast::settingOn,
            ),
        )
    }

    /** Uygulama boyunca tek görev denetleyicisi: önce hazır komutlar, sonra gerçek ajan. */
    val agent = AgentController(
        session,
        appScope,
        // Yapay zekâ görevi sürerken ön plan hizmeti: telefon T-Agent'ı arka planda dondurmasın.
        onStarted = { goal ->
            val fastCmd = tr.tubitak.tagent.core.agent.FastPath.match(goal)
            // Mesaj, takvim, not ve hesap makinesi akışları da başka uygulamada sürer: telefon T-Agent'ı dondurmasın.
            if (fastCmd == null || fastCmd.worksInOtherApp) {
                tr.tubitak.tagent.app.agent.AgentTaskService.start(appContext)
            }
        },
    )

    init {
        // Başarıyla biten görevler "Son kullandıklarınız" listesine eklenir (en yeni başta, en çok 6).
        appScope.launch {
            var seen: tr.tubitak.tagent.core.model.TaskResult? = null
            agent.state.collect { s ->
                val r = s.result ?: return@collect
                if (r === seen) return@collect
                seen = r
                // Mesaj metinleri (kişisel) son kullanılanlara kaydedilmez.
                val isMessage = tr.tubitak.tagent.core.agent.FastPath.match(s.lastGoal)?.action is tr.tubitak.tagent.core.agent.FastPath.FastAction.SendMessage
                if (!isMessage && s.state == tr.tubitak.tagent.core.model.AgentState.Done && s.lastGoal.isNotBlank() && r.summaryTr.isNotBlank()) {
                    val goal = s.lastGoal.trim()
                    settings.update { st -> st.copy(recentGoals = (listOf(goal) + st.recentGoals.filterNot { it.equals(goal, ignoreCase = true) }).take(6)) }
                }
            }
        }
    }

    /** Eller serbest ve uyandırma sözü (ekran üstü panel ile aynı "uygulama ekranda mı" bilgisini kullanır). */
    val voice by lazy {
        tr.tubitak.tagent.app.speech.VoiceAssistant(
            agent = agent,
            settings = settings.settings,
            appVisible = overlay.appVisible,
            speaker = speaker,
            listener = listener,
            scope = appScope,
            log = { taskLog.add(it) },
        )
    }

    /** Ses modeli gerekiyorsa (eller serbest ya da uyandırma sözü açıksa) arka planda indir. */
    fun prepareVoiceModel() {
        appScope.launch { listener.ensureModel() }
    }

    init {
        appScope.launch {
            val s = settings.settings.first()
            if (s.handsFree || s.wakeWord) listener.ensureModel()
        }
    }

    /** Kısayoldan açılacak ekran (ör. "ayarlar"). */
    val pendingRoute = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Ajan başka uygulamadayken ekran üstü Durdur/onay paneli. */
    val overlay = OverlayBridge(agent, appScope, openApp = {
        runCatching {
            appContext.startActivity(
                android.content.Intent(appContext, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }
    })
}
