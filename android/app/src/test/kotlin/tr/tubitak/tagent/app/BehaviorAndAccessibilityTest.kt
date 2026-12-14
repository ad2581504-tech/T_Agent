package tr.tubitak.tagent.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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

/** Ekran davranışı + Compose erişilebilirlik kontrolleri (dokunma hedefi, etiket, kontrast). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BehaviorAndAccessibilityTest {

    @get:Rule val compose = createComposeRule()

    /** Thinking Orb her karede yeniden çizer; animasyonlar kapalıyken durur, test beklemesi takılmaz. */
    @org.junit.Before fun stillOrbs() {
        android.provider.Settings.Global.putFloat(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    @Test
    fun startButtonIsDisabledUntilAGoalIsTyped() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions()) } }
        compose.onNodeWithContentDescription("Başlat").assertIsNotEnabled()
    }

    @Test
    fun exampleChipFillsTheGoal() {
        var goal = ""
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions(onGoalChange = { goal = it })) } }
        compose.onNodeWithText("WhatsApp'tan mesaj yaz").performScrollTo().performClick()
        assertThat(goal).isEqualTo("WhatsApp'tan mesaj yaz")
    }

    @Test
    fun quickCommandRunsImmediately() {
        var command = ""
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions(onQuickCommand = { command = it })) } }
        compose.onNodeWithText("Feneri aç").performScrollTo().performClick()
        assertThat(command).isEqualTo("Feneri aç")
    }

    @Test
    fun micAppearsWhenBoxIsEmptyAndSendWhenTyped() {
        var spoke = false
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions(onVoice = { spoke = true })) } }
        compose.onNodeWithContentDescription("Sesle söyle").performClick()
        assertThat(spoke).isTrue()
    }

    @Test
    fun typedGoalShowsSendInsteadOfMic() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.typed, true, HomeActions(onVoice = {})) } }
        compose.onNodeWithContentDescription("Başlat").assertExists()
        compose.onNodeWithContentDescription("Sesle söyle").assertDoesNotExist()
    }

    @Test
    fun brokenServiceCardCopiesDiagnostics() {
        var copied = false
        compose.setContent {
            TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions(onCopyDiagnostics = { copied = true }), serviceBroken = true) }
        }
        compose.onNodeWithText("Tanılama bilgisini kopyala").performScrollTo().performClick()
        assertThat(copied).isTrue()
    }

    @Test
    fun missingApiKeyShowsTheHelpCard() {
        compose.setContent {
            TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions(), apiKeySet = false) }
        }
        compose.onNodeWithText("Yapay zekâ bağlantısı yok").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun stopIsAlwaysVisibleWhileRunning() {
        var stopped = false
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.running, true, HomeActions(onStop = { stopped = true })) } }
        compose.onNodeWithText("Durdur").performScrollTo().assertIsDisplayed().performClick()
        assertThat(stopped).isTrue()
    }

    @Test
    fun typingShowsInstantSuggestions() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle.copy(goal = "whats"), true, HomeActions()) } }
        compose.onNodeWithText("WhatsApp'ı aç").assertIsDisplayed()
        compose.onAllNodesWithText("anında")[0].assertIsDisplayed()
    }

    @Test
    fun suggestionsMatchAllWords() {
        val s = tr.tubitak.tagent.app.ui.home.suggestFor("alarm 7", listOf("Saat 7'ye alarm kur", "Feneri aç"), listOf("Alarm listesini aç"))
        assertThat(s.map { it.first }).containsExactly("Saat 7'ye alarm kur")
        assertThat(tr.tubitak.tagent.app.ui.home.suggestFor("a", listOf("Feneri aç"), emptyList())).isEmpty()
    }

    @Test
    fun consentDenyCallsBackWithFalse() {
        var decision: Boolean? = null
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.consent, true, HomeActions(onConsent = { decision = it })) } }
        compose.onNodeWithText("Hayır, durdur").performClick()
        assertThat(decision).isFalse()
    }

    @Test
    fun verifiedResultShowsEvidence() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.verified, true, HomeActions()) } }
        compose.onNodeWithText("Tamamlandı").assertIsDisplayed()
        compose.onNodeWithText("Kontrol ettim:", substring = true).assertIsDisplayed()
    }

    @Test
    fun stoppedResultNeverSaysCompleted() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.stopped, true, HomeActions()) } }
        compose.onNodeWithText("Durduruldu").assertIsDisplayed()
        assertThat(compose.onAllNodesWithTextCount("Tamamlandı")).isEqualTo(0)
    }

    @Test
    fun acceptNeedsTheCheckbox() {
        compose.setContent {
            TAgentTheme { OnboardingScreen(OnboardingState(OnboardingPage.Disclosure, disclosureChecked = false), OnboardingActions()) }
        }
        compose.onNodeWithText("Kabul ediyorum").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun acceptEnabledWhenChecked() {
        compose.setContent {
            TAgentTheme { OnboardingScreen(OnboardingState(OnboardingPage.Disclosure, disclosureChecked = true), OnboardingActions()) }
        }
        compose.onNodeWithText("Kabul ediyorum").performScrollTo().assertIsEnabled()
    }

    @Test
    fun settingsIconHasALabel() {
        compose.setContent { TAgentTheme { HomeScreen(SampleStates.idle, true, HomeActions()) } }
        compose.onNodeWithContentDescription("Ayarlar").assertIsDisplayed()
    }

    // --- Compose erişilebilirlik kontrolleri (Accessibility Test Framework) ---

    @Test
    fun a11yChecksHomeIdle() = checks { HomeScreen(SampleStates.typed, false, HomeActions()) }

    @Test
    fun a11yChecksHomeRunning() = checks { HomeScreen(SampleStates.running, true, HomeActions()) }

    @Test
    fun a11yChecksResult() = checks { HomeScreen(SampleStates.verified, true, HomeActions()) }

    @Test
    fun a11yChecksOnboarding() = checks {
        OnboardingScreen(OnboardingState(OnboardingPage.Disclosure, disclosureChecked = true), OnboardingActions())
    }

    @Test
    fun a11yChecksSettings() = checks {
        SettingsScreen(SettingsUiState(hasApiKey = true, accessibilityEnabled = false, versionName = "test"), SettingsActions())
    }

    // Koyu tema ve yaşlı modu da aynı kontrastı ve dokunma alanını sağlamalı.
    @Test
    fun a11yChecksHomeIdleDarkElder() = checks(dark = true, elder = true) {
        HomeScreen(SampleStates.idle, true, HomeActions(onVoice = {}), recentGoals = listOf("Feneri aç"))
    }

    @Test
    fun a11yChecksHomeRunningElder() = checks(elder = true) {
        HomeScreen(SampleStates.running, true, HomeActions(), voiceStatus = "Durdurmak için “dur” deyin.")
    }

    @Test
    fun a11yChecksSettingsDark() = checks(dark = true) {
        SettingsScreen(SettingsUiState(hasApiKey = true, accessibilityEnabled = true, versionName = "test"), SettingsActions())
    }

    @Test
    fun a11yChecksIslandCollapsed() = checks {
        tr.tubitak.tagent.platform.accessibility.AgentIsland(
            tr.tubitak.tagent.platform.accessibility.OverlayState("Wi-Fi anahtarına dokunuyorum", mode = tr.tubitak.tagent.platform.accessibility.IslandMode.Acting),
            expanded = false, onToggle = {}, onStop = {}, onConsent = { _, _ -> }, onOpenApp = {}, onClose = {},
        )
    }

    @Test
    fun a11yChecksIslandConsent() = checks {
        tr.tubitak.tagent.platform.accessibility.AgentIsland(
            tr.tubitak.tagent.platform.accessibility.OverlayState("Onayınızı bekliyorum", "c1", "Mesaj göndereyim mi?", "Aziz", mode = tr.tubitak.tagent.platform.accessibility.IslandMode.Waiting),
            expanded = false, onToggle = {}, onStop = {}, onConsent = { _, _ -> }, onOpenApp = {}, onClose = {},
        )
    }

    /** Kapalı adada Durdur her zaman görünür ve tek dokunuşla görevi durdurur. */
    @Test
    fun islandStopAlwaysReachable() {
        var stopped = false
        compose.setContent {
            tr.tubitak.tagent.platform.accessibility.AgentIsland(
                tr.tubitak.tagent.platform.accessibility.OverlayState("Düşünüyorum…"),
                expanded = false, onToggle = {}, onStop = { stopped = true }, onConsent = { _, _ -> }, onOpenApp = {}, onClose = {},
            )
        }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Durdur")).performClick()
        org.junit.Assert.assertTrue(stopped)
    }

    private fun checks(dark: Boolean = false, elder: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { TAgentTheme(darkTheme = dark, elder = elder) { content() } }
        compose.enableAccessibilityChecks()
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
