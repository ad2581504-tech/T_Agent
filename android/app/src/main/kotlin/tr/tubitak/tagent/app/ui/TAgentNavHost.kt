package tr.tubitak.tagent.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import tr.tubitak.tagent.app.AppContainer
import tr.tubitak.tagent.app.ui.home.AgentViewModel
import tr.tubitak.tagent.app.ui.home.HomeActions
import tr.tubitak.tagent.app.ui.home.HomeScreen
import tr.tubitak.tagent.app.ui.onboarding.OnboardingActions
import tr.tubitak.tagent.app.ui.onboarding.OnboardingScreen
import tr.tubitak.tagent.app.ui.onboarding.OnboardingViewModel
import tr.tubitak.tagent.app.ui.settings.SettingsActions
import tr.tubitak.tagent.app.ui.settings.SettingsScreen
import tr.tubitak.tagent.app.ui.settings.SettingsViewModel
import tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService

/** NVIDIA'nın API anahtarı sayfası (ücretsiz hesapla anahtar oluşturulur). */
private const val NVIDIA_KEY_URL = "https://build.nvidia.com/settings/api-keys"

/** Google AI Studio API anahtarı sayfası (Google hesabıyla ücretsiz). */
private const val GEMINI_KEY_URL = "https://aistudio.google.com/apikey"

private object Routes {
    const val ONBOARDING = "kurulum"
    const val HOME = "gorev"
    const val SETTINGS = "ayarlar"
}

/** Kullanıcı Ayarlar'dan döndüğünde hizmet durumunu yeniden okur. */
@Composable
private fun rememberAccessibilityEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(TAgentAccessibilityService.isEnabledInSettings(context)) }
    LifecycleResumeEffect(Unit) {
        enabled = TAgentAccessibilityService.isEnabledInSettings(context)
        onPauseOrDispose { }
    }
    return enabled
}

@Composable
fun TAgentNavHost(container: AppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val loaded = settings ?: return // İlk okuma birkaç milisaniye sürer.
    val nav = rememberNavController()
    val context = LocalContext.current
    val a11yEnabled = rememberAccessibilityEnabled()

    // Başlangıç ekranı yalnızca ilk açılışta belirlenir; sonraki ayar değişiklikleri grafiği sıfırlamaz.
    val start = remember { if (loaded.onboardingDone) Routes.HOME else Routes.ONBOARDING }

    // Ana ekran kısayolu ("Anahtar gir") ayarlar ekranını açar.
    val pending by container.pendingRoute.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        if (pending == Routes.SETTINGS && loaded.onboardingDone) nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
        if (pending != null) container.pendingRoute.value = null
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            val vm: OnboardingViewModel = viewModel(factory = viewModelFactory { initializer { OnboardingViewModel(container.settings) } })
            LaunchedEffect(a11yEnabled) { vm.setAccessibilityEnabled(a11yEnabled) }
            val state by vm.state.collectAsStateWithLifecycle()
            val goHome = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            }
            OnboardingScreen(
                state = state,
                actions = OnboardingActions(
                    onNext = vm::onNext,
                    onCheckDisclosure = vm::onCheckDisclosure,
                    onAccept = vm::onAccept,
                    onDecline = { vm.onDecline(goHome) },
                    onOpenAccessibilitySettings = { context.openAccessibilitySettings() },
                    onOpenAppInfo = { context.openAppInfo() },
                    onFinish = { vm.onFinish(goHome) },
                    xiaomi = if (isXiaomiFamily) {
                        tr.tubitak.tagent.app.ui.onboarding.XiaomiSetupActions(
                            onAutostart = { context.openAutostartSettings() },
                            onBattery = { context.openBatterySettings() },
                            onOtherPermissions = { context.openMiuiOtherPermissions() },
                        )
                    } else {
                        null
                    },
                ),
            )
        }
        composable(Routes.HOME) {
            val vm: AgentViewModel = viewModel(factory = viewModelFactory { initializer { AgentViewModel(container.agent) } })
            val state by vm.uiState.collectAsStateWithLifecycle()
            val hasNvidiaKey by container.secrets.hasApiKey.collectAsStateWithLifecycle(initialValue = true)
            val hasGeminiKey by container.secrets.hasGeminiKey.collectAsStateWithLifecycle(initialValue = true)
            val hasKey = hasNvidiaKey || hasGeminiKey
            val connected by TAgentAccessibilityService.connected.collectAsStateWithLifecycle()
            // Sesle görev: telefonun konuşma tanıma ekranı (mikrofon izni o uygulamada; T-Agent ses kaydetmez).
            val voicePrompt = androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.voice_prompt)
            val voiceIntent = remember(voicePrompt) {
                android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                    .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, voicePrompt)
            }
            val voiceAvailable = remember { voiceIntent.resolveActivity(context.packageManager) != null }
            val voiceLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            ) { res ->
                val spoken = res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
                if (!spoken.isNullOrEmpty()) {
                    vm.onGoalChange(spoken)
                    vm.onStart()
                }
            }
            // Onay sorusu gelince (ayar açıksa) sesli sor: ajan başka uygulamadayken de duyulur.
            val consent = state.consent
            LaunchedEffect(consent?.id) {
                if (consent != null && loaded.speakResults) container.speaker.speak(speakable(consent.questionTr))
            }
            // Sonuç gelince (ayar açıksa) sesli oku.
            val result = state.result
            LaunchedEffect(result) {
                if (result != null && loaded.speakResults) container.speaker.speak(speakable(result.summaryTr))
            }
            // Uygulama yeni açıldığında hizmetin bağlanması bir-iki saniye sürebilir: kartı hemen gösterme.
            var broken by remember { mutableStateOf(false) }
            LaunchedEffect(a11yEnabled, connected) {
                broken = false
                if (a11yEnabled && !connected) {
                    kotlinx.coroutines.delay(3_000)
                    broken = true
                }
            }
            HomeScreen(
                state = state,
                accessibilityEnabled = a11yEnabled,
                apiKeySet = hasKey,
                serviceBroken = broken,
                actions = HomeActions(
                    onGoalChange = vm::onGoalChange,
                    onStart = vm::onStart,
                    onStop = vm::onStop,
                    onConsent = vm::onConsent,
                    onNewTask = vm::onNewTask,
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onQuickCommand = vm::onQuickCommand,
                    onOpenApiKey = { nav.navigate(Routes.SETTINGS) },
                    onOpenAutostart = { context.openAutostartSettings() },
                    onOpenBattery = { context.openBatterySettings() },
                    onOpenAccessibilitySettings = { context.openAccessibilitySettings() },
                    onVoice = if (voiceAvailable) {
                        { runCatching { voiceLauncher.launch(voiceIntent) } }
                    } else {
                        null
                    },
                    onSpeak = { state.result?.let { container.speaker.speak(speakable(it.summaryTr)) } },
                    onOpenMiuiPermissions = if (isXiaomiFamily) {
                        { context.openMiuiOtherPermissions() }
                    } else {
                        null
                    },
                    onCopyDiagnostics = {
                        buildDiagnostics(context, a11yEnabled, connected, force = true)?.let { context.copyToClipboard(it) }
                    },
                    onOpenSetup = {
                        nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.HOME) { inclusive = true } }
                    },
                ),
            )
        }
        composable(Routes.SETTINGS) {
            val versionName = remember {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            }
            val vm: SettingsViewModel = viewModel(
                factory = viewModelFactory { initializer { SettingsViewModel(container.settings, container.secrets, versionName) } },
            )
            LaunchedEffect(a11yEnabled) { vm.setAccessibilityEnabled(a11yEnabled) }
            val state by vm.uiState.collectAsStateWithLifecycle()
            val connectedNow by TAgentAccessibilityService.connected.collectAsStateWithLifecycle()
            val diagnostics = remember(a11yEnabled, connectedNow) { buildDiagnostics(context, a11yEnabled, connectedNow) }
            SettingsScreen(
                state = state,
                diagnostics = diagnostics,
                actions = SettingsActions(
                    onBack = { nav.popBackStack() },
                    onApiKeyDraft = vm::onApiKeyDraft,
                    onSaveApiKey = vm::onSaveApiKey,
                    onClearApiKey = vm::onClearApiKey,
                    onPlanner = vm::onPlanner,
                    onVerifier = vm::onVerifier,
                    onGrounder = vm::onGrounder,
                    onPrivacy = vm::onPrivacy,
                    onSpeakResults = vm::onSpeakResults,
                    onBudgetDraft = vm::onBudgetDraft,
                    onOpenAccessibilitySettings = { context.openAccessibilitySettings() },
                    onOpenKeyWebsite = { context.openWebPage(NVIDIA_KEY_URL) },
                    onProvider = vm::onProvider,
                    onUseBackup = vm::onUseBackup,
                    onGeminiKeyDraft = vm::onGeminiKeyDraft,
                    onSaveGeminiKey = vm::onSaveGeminiKey,
                    onClearGeminiKey = vm::onClearGeminiKey,
                    onGeminiModel = vm::onGeminiModel,
                    onOpenGeminiWebsite = { context.openWebPage(GEMINI_KEY_URL) },
                    onPasteGeminiKey = { context.clipboardText()?.let { vm.onGeminiKeyDraft(it.trim()) } },
                    onCopyDiagnostics = { diagnostics?.let { context.copyToClipboard(it) } },
                    onPasteKey = { context.clipboardText()?.let { vm.onApiKeyDraft(it.trim()) } },
                    onRerunOnboarding = {
                        vm.onRerunOnboarding()
                        nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.HOME) { inclusive = true } }
                    },
                ),
            )
        }
    }
}

/** Sesli okumada parantez içi teknik notlar ("(Hazır komut; modele sorulmadı.)") okunmaz. */
internal fun speakable(text: String): String = text.replace(Regex("\\s*\\([^)]*\\)"), "").trim()

/** Hizmet durumu, hizmet günlüğü, son kapanma nedenleri ve son çökme kaydı; sorun yoksa `null` (bölüm gizlenir). */
internal fun buildDiagnostics(context: android.content.Context, enabled: Boolean, connected: Boolean, force: Boolean = false): String? {
    val crash = tr.tubitak.tagent.app.CrashLog.read(context)
    val serviceError = TAgentAccessibilityService.lastError
    val broken = enabled && !connected
    if (!force && crash == null && serviceError == null && !broken) return null
    val health = tr.tubitak.tagent.platform.accessibility.ServiceHealth
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    return buildString {
        append("T-Agent ").append(version.orEmpty()).append('\n')
        append("Yardımcı hizmet: ").append(
            when {
                connected -> "çalışıyor"
                enabled -> "ayarlarda açık ama bağlı değil"
                else -> "kapalı"
            },
        ).append('\n')
        append("Sistem hizmeti bağlı görüyor mu: ").append(if (runCatching { health.boundBySystem(context) }.getOrDefault(false)) "evet" else "hayır").append('\n')
        append("Uygulama süreci: pid ").append(android.os.Process.myPid()).append('\n')
        append("Telefon: ").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
            .append(" · Android ").append(android.os.Build.VERSION.RELEASE)
            .append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n")
        serviceError?.let { append("Hizmet hatası: ").append(it).append('\n') }
        health.recentExits(context).takeIf { it.isNotEmpty() }?.let {
            append("\nSon kapanmalar:\n").append(it.joinToString("\n")).append('\n')
        }
        health.log(context)?.let { append("\nHizmet günlüğü:\n").append(it.lines().takeLast(15).joinToString("\n")).append('\n') }
        crash?.let { append("\nSon çökme:\n").append(it) }
    }
}
