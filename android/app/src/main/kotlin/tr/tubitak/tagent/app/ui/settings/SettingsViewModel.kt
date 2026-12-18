package tr.tubitak.tagent.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tr.tubitak.tagent.data.store.AppSettings
import tr.tubitak.tagent.data.store.SecretStore
import tr.tubitak.tagent.data.store.SettingsRepository

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val secrets: SecretStore,
    private val versionName: String,
) : ViewModel() {

    private data class Drafts(
        val apiKey: String = "",
        val geminiKey: String = "",
        val budget: String? = null,
        val a11y: Boolean = false,
        val elevenKey: String = "",
    )

    private val drafts = MutableStateFlow(Drafts())

    val uiState: StateFlow<SettingsUiState> =
        combine(repository.settings, secrets.hasApiKey, secrets.hasGeminiKey, secrets.hasElevenKey, drafts) { settings, hasKey, hasGemini, hasEleven, d ->
            SettingsUiState(
                hasElevenKey = hasEleven,
                elevenKeyDraft = d.elevenKey,
                settings = settings,
                hasApiKey = hasKey,
                apiKeyDraft = d.apiKey,
                hasGeminiKey = hasGemini,
                geminiKeyDraft = d.geminiKey,
                budgetDraft = d.budget ?: settings.dailyBudgetUsd.toString(),
                accessibilityEnabled = d.a11y,
                versionName = versionName,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(versionName = versionName))

    fun setAccessibilityEnabled(enabled: Boolean) = drafts.update { it.copy(a11y = enabled) }

    fun onApiKeyDraft(value: String) = drafts.update { it.copy(apiKey = value) }

    fun onSaveApiKey() {
        val key = drafts.value.apiKey
        viewModelScope.launch {
            runCatching { secrets.saveApiKey(key) }.onFailure { android.util.Log.w("TAgent", "anahtar kaydedilemedi", it) }
            drafts.update { it.copy(apiKey = "") } // Anahtar ekranda tutulmaz.
        }
    }

    fun onClearApiKey() = viewModelScope.launch { secrets.clearApiKey() }

    fun onGeminiKeyDraft(value: String) = drafts.update { it.copy(geminiKey = value) }

    fun onSaveGeminiKey() {
        val key = drafts.value.geminiKey
        viewModelScope.launch {
            runCatching { secrets.saveGeminiKey(key) }.onFailure { android.util.Log.w("TAgent", "anahtar kaydedilemedi", it) }
            drafts.update { it.copy(geminiKey = "") }
        }
    }

    fun onClearGeminiKey() = viewModelScope.launch { secrets.clearGeminiKey() }
    fun onProvider(v: String) = edit { it.copy(provider = v) }
    fun onGeminiModel(v: String) = edit { it.copy(geminiModel = v.trim()) }
    fun onUseBackup(v: Boolean) = edit { it.copy(useBackup = v) }

    fun onPlanner(v: String) = edit { it.copy(plannerModel = v.trim()) }
    fun onVerifier(v: String) = edit { it.copy(verifierModel = v.trim()) }
    fun onGrounder(v: String) = edit { it.copy(grounderModel = v.trim()) }
    fun onPrivacy(v: Boolean) = edit { it.copy(privacyMode = v) }
    fun onSpeakResults(v: Boolean) = edit { it.copy(speakResults = v) }

    /** Yalnızca geçerli, pozitif bir sayı kaydedilir; yazım sırasında taslak tutulur. */
    fun onBudgetDraft(v: String) {
        drafts.update { it.copy(budget = v) }
        v.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { amount -> edit { it.copy(dailyBudgetUsd = amount) } }
    }

    fun onRerunOnboarding() = edit { it.copy(onboardingDone = false) }

    fun onElderMode(v: Boolean) = edit { it.copy(elderMode = v) }
    fun onHandsFree(v: Boolean) = edit { it.copy(handsFree = v) }
    fun onWakeWord(v: Boolean) = edit { it.copy(wakeWord = v) }
    fun onVoice(v: String) = edit { it.copy(voice = v) }
    fun onElevenVoice(v: String) = edit { it.copy(elevenVoiceId = v.trim()) }
    fun onLocalGrounder(v: Boolean) = edit { it.copy(localGrounder = v) }
    fun onGeminiTts(v: String) = edit { it.copy(geminiTtsModel = v.trim()) }
    fun onElevenKeyDraft(value: String) = drafts.update { it.copy(elevenKey = value) }

    fun onSaveElevenKey() {
        val key = drafts.value.elevenKey
        viewModelScope.launch {
            runCatching { secrets.saveElevenKey(key) }.onFailure { android.util.Log.w("TAgent", "anahtar kaydedilemedi", it) }
            drafts.update { it.copy(elevenKey = "") }
        }
    }

    fun onClearElevenKey() = viewModelScope.launch { secrets.clearElevenKey() }

    /** Sade (yaşlı kullanıcı) ↔ gelişmiş görünüm. */
    fun onAdvanced(v: Boolean) = edit { it.copy(advancedSettings = v) }

    private fun edit(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }
}
