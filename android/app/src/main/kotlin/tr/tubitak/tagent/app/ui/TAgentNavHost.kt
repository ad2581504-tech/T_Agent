package tr.tubitak.tagent.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import tr.tubitak.tagent.app.ui.components.EaseOutStrong
import tr.tubitak.tagent.app.ui.components.animationsOff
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

/** ElevenLabs API anahtarı sayfası. */
private const val ELEVEN_KEY_URL = "https://elevenlabs.io/app/settings/api-keys"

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

    // Ekran geçişleri: yeni ekran sağdan biraz kayarak gelir, geri dönüşte tersi; çıkış girişten hızlı.
    val off = animationsOff()
    val enter = if (off) 0 else 260
    val exit = if (off) 0 else 160
    NavHost(
        navController = nav,
        startDestination = start,
        enterTransition = { fadeIn(tween(enter, easing = EaseOutStrong)) + slideInHorizontally(tween(enter, easing = EaseOutStrong)) { it / 12 } },
        exitTransition = { fadeOut(tween(exit)) },
        popEnterTransition = { fadeIn(tween(enter, easing = EaseOutStrong)) + slideInHorizontally(tween(enter, easing = EaseOutStrong)) { -it / 12 } },
        popExitTransition = { fadeOut(tween(exit)) + slideOutHorizontally(tween(exit)) { it / 12 } },
    ) {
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
                    onElderMode = vm::onElderMode,
                    onCheckDisclosure = vm::onCheckDisclosure,
                    onAccept = vm::onAccept,
                    onDecline = { vm.onDecline(goHome) },
                    onOpenAccessibilitySettings = { context.openAccessibilitySettings() },
                    onOpenAppInfo = { context.openAppInfo() },
                    onFinish = { vm.onFinish(goHome) },
                    onAllowBackground = if (context.isIgnoringBatteryOptimizations()) null else {
                        { context.requestIgnoreBatteryOptimizations() }
                    },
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
            val hasKey = tr.tubitak.tagent.app.BuildConfig.EVREN_API_KEY.isNotBlank()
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
                container.voice.commandFinished()
                val spoken = res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
                if (!spoken.isNullOrEmpty()) {
                    vm.onGoalChange(spoken)
                    vm.onStart()
                }
            }
            // Sonuç ve onay sorusu sesli okuması VoiceAssistant'ta (uygulama arka plandayken de çalışır).
            // "Merhaba asistan" duyulunca görevi söylemek için konuşma penceresini aç.
            LaunchedEffect(voiceAvailable) {
                container.voice.wake.collect {
                    if (voiceAvailable) runCatching { voiceLauncher.launch(voiceIntent) }.onFailure { container.voice.commandFinished() }
                    else container.voice.commandFinished()
                }
            }
            val voiceStatus by container.voice.status.collectAsStateWithLifecycle()
            // Uygulama yeni açıldığında hizmetin bağlanması bir-iki saniye sürebilir: kartı hemen gösterme.
            var broken by remember { mutableStateOf(false) }
            LaunchedEffect(a11yEnabled, connected) {
                broken = false
                if (a11yEnabled && !connected) {
                    kotlinx.coroutines.delay(3_000)
                    broken = true
                }
            }
            // Android 13+: görev bildirimi ve onay soruları için bildirim izni (bir kez sorulur).
            val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { }
            LaunchedEffect(Unit) {
                if (android.os.Build.VERSION.SDK_INT >= 33 && !loaded.notificationsAsked) {
                    container.settings.update { it.copy(notificationsAsked = true) }
                    runCatching { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                }
            }
            // "Kızımı ara": rehber izni verilirse görev hemen yeniden denenir.
            val contactsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { granted -> if (granted) vm.onRetry() }
            val fixSteps = remember(broken) { fixStepsFor(context) }
            HomeScreen(
                state = state,
                accessibilityEnabled = a11yEnabled,
                apiKeySet = hasKey,
                serviceBroken = broken,
                recentGoals = loaded.recentGoals,
                voiceStatus = voiceStatus,
                actions = HomeActions(
                    onGoalChange = vm::onGoalChange,
                    onStart = vm::onStart,
                    onStop = vm::onStop,
                    onConsent = vm::onConsent,
                    onNewTask = vm::onNewTask,
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onQuickCommand = vm::onQuickCommand,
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
                        buildDiagnostics(context, a11yEnabled, connected, force = true, taskLog = container.taskLog.read())?.let { context.copyToClipboard(it) }
                    },
                    onOpenSetup = {
                        nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.HOME) { inclusive = true } }
                    },
                    onRetry = vm::onRetry,
                    onGrantPermission = { p ->
                        if (p == "contacts") runCatching { contactsLauncher.launch(android.Manifest.permission.READ_CONTACTS) }
                    },
                    fixSteps = fixSteps,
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
            val diagnostics = remember(a11yEnabled, connectedNow, loaded.advancedSettings) {
                buildDiagnostics(context, a11yEnabled, connectedNow, force = loaded.advancedSettings, taskLog = container.taskLog.read())
            }
            var contactsGranted by remember {
                mutableStateOf(
                    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED,
                )
            }
            val contactsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { granted -> contactsGranted = granted }
            val fixSteps = remember { fixStepsFor(context) }
            // Mikrofon: eller serbest ve uyandırma sözü için (ses telefonda işlenir).
            var micGranted by remember { mutableStateOf(container.listener.micGranted()) }
            var pendingMic by remember { mutableStateOf<(() -> Unit)?>(null) }
            val micLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { granted ->
                micGranted = granted
                if (granted) pendingMic?.invoke()
                pendingMic = null
                container.voice.refresh()
            }
            fun withMic(enable: Boolean, apply: (Boolean) -> Unit) {
                if (!enable) {
                    apply(false)
                    return
                }
                apply(true)
                container.prepareVoiceModel()
                if (!container.listener.micGranted()) {
                    pendingMic = { container.voice.refresh() }
                    runCatching { micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }
                }
            }
            val modelState by container.listener.modelState.collectAsStateWithLifecycle()
            val modelText = when (val m = modelState) {
                tr.tubitak.tagent.app.speech.Listener.ModelState.Missing -> androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.settings_voice_model_missing)
                is tr.tubitak.tagent.app.speech.Listener.ModelState.Downloading -> androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.settings_voice_model_downloading, m.percent)
                tr.tubitak.tagent.app.speech.Listener.ModelState.Ready -> androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.settings_voice_model_ready)
                is tr.tubitak.tagent.app.speech.Listener.ModelState.Failed -> androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.settings_voice_model_failed)
            }
            val sample = androidx.compose.ui.res.stringResource(tr.tubitak.tagent.app.R.string.voice_sample)
            val localState by container.localModel.state.collectAsStateWithLifecycle()
            SettingsScreen(
                state = state.copy(
                    contactsGranted = contactsGranted,
                    micGranted = micGranted,
                    voiceModelStatus = modelText,
                    voiceModelFailed = modelState is tr.tubitak.tagent.app.speech.Listener.ModelState.Failed,
                    localModelPercent = (localState as? tr.tubitak.tagent.app.agent.LocalModel.State.Downloading)?.percent,
                    localModelReady = localState is tr.tubitak.tagent.app.agent.LocalModel.State.Ready,
                    localModelFailed = localState is tr.tubitak.tagent.app.agent.LocalModel.State.Failed,
                ),
                diagnostics = diagnostics,
                fixSteps = fixSteps,
                actions = SettingsActions(
                    onElderMode = vm::onElderMode,
                    onHandsFree = { v -> withMic(v, vm::onHandsFree) },
                    onWakeWord = { v -> withMic(v, vm::onWakeWord) },
                    onVoice = vm::onVoice,
                    onTestVoice = { container.speaker.speak(sample) },
                    onRetryVoiceModel = { container.prepareVoiceModel() },
                    onElevenKeyDraft = vm::onElevenKeyDraft,
                    onSaveElevenKey = vm::onSaveElevenKey,
                    onClearElevenKey = vm::onClearElevenKey,
                    onPasteElevenKey = { context.clipboardText()?.let { vm.onElevenKeyDraft(it.trim()) } },
                    onOpenElevenWebsite = { context.openWebPage(ELEVEN_KEY_URL) },
                    onElevenVoice = vm::onElevenVoice,
                    onGeminiTts = vm::onGeminiTts,
                    onDownloadLocalModel = { container.downloadLocalModel() },
                    onLocalGrounder = vm::onLocalGrounder,
                    onAdvanced = vm::onAdvanced,
                    onGrantContacts = { runCatching { contactsLauncher.launch(android.Manifest.permission.READ_CONTACTS) } },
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

/** Markaya göre "Yardımcı hizmet durdu" düzeltme adımları (her ekranda tek iş). */
internal fun fixStepsFor(context: android.content.Context): List<tr.tubitak.tagent.app.ui.home.FixStep> {
    fun step(t: Int, b: Int, open: (() -> Unit)?) = tr.tubitak.tagent.app.ui.home.FixStep(t, b, open)
    val battery = step(tr.tubitak.tagent.app.R.string.fix_battery_t, tr.tubitak.tagent.app.R.string.fix_battery_b) { context.requestIgnoreBatteryOptimizations() }
    val service = step(tr.tubitak.tagent.app.R.string.fix_service_t, tr.tubitak.tagent.app.R.string.fix_service_b) { context.openAccessibilitySettings() }
    val lock = step(tr.tubitak.tagent.app.R.string.fix_lock_t, tr.tubitak.tagent.app.R.string.fix_lock_b, null)
    val notify = if (android.os.Build.VERSION.SDK_INT >= 33 &&
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        step(tr.tubitak.tagent.app.R.string.fix_notify_t, tr.tubitak.tagent.app.R.string.fix_notify_b) { context.openNotificationSettings() }
    } else {
        null
    }
    val brand = when (phoneBrand) {
        PhoneBrand.Xiaomi -> listOf(
            step(tr.tubitak.tagent.app.R.string.fix_autostart_t, tr.tubitak.tagent.app.R.string.fix_autostart_b) { context.openAutostartSettings() },
            step(tr.tubitak.tagent.app.R.string.fix_popups_t, tr.tubitak.tagent.app.R.string.fix_popups_b) { context.openMiuiOtherPermissions() },
            lock,
        )
        PhoneBrand.Samsung -> listOf(step(tr.tubitak.tagent.app.R.string.fix_samsung_t, tr.tubitak.tagent.app.R.string.fix_samsung_b) { context.openAppInfo() })
        PhoneBrand.Oppo, PhoneBrand.Vivo -> listOf(step(tr.tubitak.tagent.app.R.string.fix_oppo_t, tr.tubitak.tagent.app.R.string.fix_oppo_b) { context.openAppInfo() }, lock)
        PhoneBrand.Huawei -> listOf(step(tr.tubitak.tagent.app.R.string.fix_huawei_t, tr.tubitak.tagent.app.R.string.fix_huawei_b) { context.openAppInfo() }, lock)
        PhoneBrand.Other -> emptyList()
    }
    return listOfNotNull(battery) + brand + listOfNotNull(notify) + service
}

/** Sesli okumada parantez içi teknik notlar ("(Hazır komut; modele sorulmadı.)") okunmaz. */
internal fun speakable(text: String): String = text.replace(Regex("\\s*\\([^)]*\\)"), "").trim()

/** Hizmet durumu, hizmet günlüğü, son kapanma nedenleri ve son çökme kaydı; sorun yoksa `null` (bölüm gizlenir). */
internal fun buildDiagnostics(
    context: android.content.Context,
    enabled: Boolean,
    connected: Boolean,
    force: Boolean = false,
    taskLog: String? = null,
): String? {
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
        taskLog?.let { append("\nSon görev kaydı:\n").append(it.lines().takeLast(25).joinToString("\n")).append('\n') }
        append("Pil optimizasyonu: ").append(if (context.isIgnoringBatteryOptimizations()) "kapalı (iyi)" else "açık").append('\n')
        crash?.let { append("\nSon çökme:\n").append(it) }
    }
}
