package tr.tubitak.tagent.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tr.tubitak.tagent.app.ui.home.AgentUiState
import tr.tubitak.tagent.app.ui.home.HomeActions
import tr.tubitak.tagent.app.ui.home.HomeScreen
import tr.tubitak.tagent.app.ui.onboarding.OnboardingActions
import tr.tubitak.tagent.app.ui.onboarding.OnboardingPage
import tr.tubitak.tagent.app.ui.onboarding.OnboardingScreen
import tr.tubitak.tagent.app.ui.onboarding.OnboardingState
import tr.tubitak.tagent.app.ui.settings.SettingsActions
import tr.tubitak.tagent.app.ui.settings.SettingsScreen
import tr.tubitak.tagent.app.ui.settings.SettingsUiState
import tr.tubitak.tagent.app.ui.theme.TAgentTheme

/**
 * Ekranların görüntüsünü alır (Roborazzi). `recordRoborazziDebug` görevi
 * PNG'leri `app/build/outputs/roborazzi/` altına yazar; CI bunları Release'e ekler.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    /** Thinking Orb her karede yeniden çizer; animasyonlar kapalıyken durur, test beklemesi takılmaz. */
    @org.junit.Before fun stillOrbs() {
        android.provider.Settings.Global.putFloat(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    private fun shot(name: String, dark: Boolean = false, fontScale: Float? = null, elder: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            TAgentTheme(darkTheme = dark, elder = elder) {
                if (fontScale == null) {
                    content()
                } else {
                    val d = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("$DIR/$name.png")
    }

    /** Gerçek telefondaki gibi: sesle söyleme ve sesli okuma düğmeleri görünür. */
    private val phoneActions = HomeActions(onVoice = {}, onSpeak = {}, onOpenMiuiPermissions = {})

    private fun home(
        state: AgentUiState,
        a11y: Boolean = true,
        key: Boolean = true,
        broken: Boolean = false,
        recent: List<String> = emptyList(),
        voice: String? = null,
    ) = @Composable {
        HomeScreen(
            state = state, accessibilityEnabled = a11y, actions = phoneActions, apiKeySet = key,
            serviceBroken = broken, recentGoals = recent, voiceStatus = voice,
        )
    }

    private val recent = listOf("Yarın sabah 7'ye alarm kur", "Annemi ara", "Feneri aç")

    @Test fun home_result_next_task() = shot("20_sonuc_ve_yeni_komut", content = home(SampleStates.verified, recent = recent))
    @Test fun home_quick_categories() = shot("21_hazir_komut_kategorileri", content = home(SampleStates.idle, recent = recent))
    @Test fun home_fix_wizard() = shot("22_adim_adim_duzelt") {
        tr.tubitak.tagent.app.ui.home.FixWizard(
            steps = listOf(
                tr.tubitak.tagent.app.ui.home.FixStep(R.string.fix_battery_t, R.string.fix_battery_b) {},
                tr.tubitak.tagent.app.ui.home.FixStep(R.string.fix_autostart_t, R.string.fix_autostart_b) {},
                tr.tubitak.tagent.app.ui.home.FixStep(R.string.fix_service_t, R.string.fix_service_b) {},
            ),
            onClose = {},
        )
    }
    @Test fun settings_simple() = shot("23_ayarlar_sade") {
        SettingsScreen(SettingsUiState(hasApiKey = true, accessibilityEnabled = true, versionName = "0.3.0-faz3"), SettingsActions())
    }
    @Test fun settings_advanced() = shot("24_ayarlar_gelismis") {
        SettingsScreen(
            SettingsUiState(
                settings = tr.tubitak.tagent.data.store.AppSettings(advancedSettings = true),
                hasApiKey = true, accessibilityEnabled = true, versionName = "0.3.0-faz3",
            ),
            SettingsActions(),
        )
    }

    // Yerel konumlandırıcı (GoClick-TR): Ayarlar > Gelişmiş'in alt bölümü.
    private fun local(state: SettingsUiState) = @Composable {
        androidx.compose.material3.Surface {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
            ) { tr.tubitak.tagent.app.ui.settings.LocalModelSection(state, SettingsActions()) }
        }
    }
    private val advancedOn = tr.tubitak.tagent.data.store.AppSettings(advancedSettings = true, localGrounder = true)
    @Test fun local_missing() = shot("40_yerel_model_indirilmedi", content = local(SettingsUiState()))
    @Test fun local_downloading() = shot("41_yerel_model_iniyor", content = local(SettingsUiState(localModelPercent = 42)))
    @Test fun local_ready() = shot("42_yerel_model_hazir_acik", content = local(SettingsUiState(settings = advancedOn, localModelReady = true)))
    @Test fun local_ready_dark() = shot("43_yerel_model_hazir_koyu", dark = true, content = local(SettingsUiState(settings = advancedOn, localModelReady = true)))

    // 0.4.0: yaşlı modu ve sesli kullanım.
    @Test fun elder_home() = shot("25_yasli_modu_ana_ekran", elder = true, content = home(SampleStates.idle, recent = recent))
    @Test fun elder_running_hands_free() = shot(
        "26_yasli_modu_eller_serbest", elder = true,
        content = home(SampleStates.running, voice = "Durdurmak için “dur” deyin."),
    )
    @Test fun elder_result() = shot("27_yasli_modu_sonuc", elder = true, content = home(SampleStates.verified))
    @Test fun home_wake_word() = shot("28_uyandirma_sozu", content = home(SampleStates.idle, voice = "“Merhaba asistan” deyince dinlemeye başlarım."))
    @Test fun settings_voice() = shot("29_ayarlar_gorunum_ve_ses", elder = true) {
        SettingsScreen(
            SettingsUiState(
                settings = tr.tubitak.tagent.data.store.AppSettings(
                    elderMode = true, handsFree = true, wakeWord = true, privacyMode = false,
                    voice = tr.tubitak.tagent.data.store.AppSettings.VOICE_GEMINI,
                ),
                hasApiKey = true, hasGeminiKey = true, accessibilityEnabled = true, micGranted = true,
                voiceModelStatus = "Ses modeli hazır. İnternetsiz çalışır.", versionName = "0.4.0-faz3",
            ),
            SettingsActions(),
        )
    }
    @Test fun onboarding_elder_question() = shot("30_kurulum_yazi_buyuklugu", elder = true) {
        OnboardingScreen(OnboardingState(OnboardingPage.Welcome), OnboardingActions())
    }

    @Test fun home_suggestions() = shot("39_yazarken_oneriler", content = home(SampleStates.idle.copy(goal = "whatsapp")))
    @Test fun home_idle() = shot("01_gorev_bos", content = home(SampleStates.idle))
    @Test fun home_idle_setup_needed() = shot("14_kurulum_eksik_anahtar_yok", content = home(SampleStates.idle, a11y = false, key = false))
    @Test fun home_fast_verified() = shot("15_hazir_komut_dogrulandi", content = home(SampleStates.fastVerified))
    @Test fun home_fast_applied() = shot("16_hazir_komut_uygulandi", content = home(SampleStates.fastApplied))
    @Test fun home_idle_dark() {
        shot("17_gorev_bos_koyu", dark = true, content = home(SampleStates.idle))
        // Tüm pencere: açık temalı pencere zemini arkadan görünmesin (0.9.0'daki beyaz zemin hatası).
        captureScreenRoboImage("$DIR/17b_gorev_bos_koyu_tam_ekran.png")
    }
    @Test fun home_service_broken() = shot("18_hizmet_calismiyor", content = home(SampleStates.idle, broken = true))
    @Test fun home_typed() = shot("02_gorev_yazildi", content = home(SampleStates.typed))
    @Test fun home_running() = shot("03_canli_adim", content = home(SampleStates.running))
    @Test fun home_verified() = shot("05_sonuc_dogrulandi", content = home(SampleStates.verified))
    @Test fun home_stopped() = shot("06_sonuc_durduruldu", content = home(SampleStates.stopped))
    @Test fun home_running_dark() = shot("07_canli_adim_koyu", dark = true, content = home(SampleStates.running))
    @Test fun home_verified_font200() = shot("08_sonuc_yazi_200", fontScale = 2f, content = home(SampleStates.verified))

    @Test
    fun home_consent() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.consent, true, HomeActions()) } }
        compose.waitForIdle()
        captureScreenRoboImage("$DIR/04_onay_penceresi.png")
    }

    @Test fun onboarding_welcome() = shot("09_kurulum_hosgeldiniz") {
        OnboardingScreen(OnboardingState(OnboardingPage.Welcome), OnboardingActions())
    }

    @Test fun onboarding_disclosure() = shot("10_kurulum_aciklama_onay") {
        OnboardingScreen(OnboardingState(OnboardingPage.Disclosure, disclosureChecked = true), OnboardingActions())
    }

    @Test fun onboarding_accessibility() = shot("11_kurulum_erisilebilirlik") {
        OnboardingScreen(OnboardingState(OnboardingPage.Accessibility), OnboardingActions())
    }

    @Test fun onboarding_xiaomi() = shot("19_kurulum_xiaomi_ayarlari") {
        OnboardingScreen(
            OnboardingState(OnboardingPage.Accessibility),
            OnboardingActions(xiaomi = tr.tubitak.tagent.app.ui.onboarding.XiaomiSetupActions()),
        )
    }

    @Test fun settings() = shot("12_ayarlar") {
        SettingsScreen(SettingsUiState(hasApiKey = true, accessibilityEnabled = true, versionName = "0.1.0-faz1"), SettingsActions())
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp-land-xhdpi")
    fun home_tablet() = shot("13_tablet_iki_bolme", content = home(SampleStates.running))

    private companion object {
        const val DIR = "build/outputs/roborazzi"
    }
}

