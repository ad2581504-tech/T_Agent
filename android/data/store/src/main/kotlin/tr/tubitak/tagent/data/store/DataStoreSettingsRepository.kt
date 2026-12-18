package tr.tubitak.tagent.data.store

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** Ayarları Jetpack DataStore'da saklar. API anahtarı burada değil, [SecretStore]'dadır. */
class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {

    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val disclosureAccepted = booleanPreferencesKey("disclosure_accepted")
        val plannerModel = stringPreferencesKey("planner_model")
        val verifierModel = stringPreferencesKey("verifier_model")
        val grounderModel = stringPreferencesKey("grounder_model")
        val privacyMode = booleanPreferencesKey("privacy_mode")
        val dailyBudgetUsd = doublePreferencesKey("daily_budget_usd")
        val provider = stringPreferencesKey("provider")
        val geminiModel = stringPreferencesKey("gemini_model")
        val useBackup = booleanPreferencesKey("use_backup")
        val speakResults = booleanPreferencesKey("speak_results")
        val advancedSettings = booleanPreferencesKey("advanced_settings")
        val notificationsAsked = booleanPreferencesKey("notifications_asked")
        val recentGoals = stringPreferencesKey("recent_goals")
        val elderMode = booleanPreferencesKey("elder_mode")
        val handsFree = booleanPreferencesKey("hands_free")
        val wakeWord = booleanPreferencesKey("wake_word")
        val voice = stringPreferencesKey("voice")
        val elevenVoiceId = stringPreferencesKey("eleven_voice_id")
        val geminiTtsModel = stringPreferencesKey("gemini_tts_model")
        val localGrounder = booleanPreferencesKey("local_grounder")
    }

    private fun read(p: androidx.datastore.preferences.core.Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            onboardingDone = p[Keys.onboardingDone] ?: d.onboardingDone,
            disclosureAccepted = p[Keys.disclosureAccepted] ?: d.disclosureAccepted,
            plannerModel = p[Keys.plannerModel] ?: d.plannerModel,
            verifierModel = p[Keys.verifierModel] ?: d.verifierModel,
            grounderModel = p[Keys.grounderModel] ?: d.grounderModel,
            privacyMode = p[Keys.privacyMode] ?: d.privacyMode,
            dailyBudgetUsd = p[Keys.dailyBudgetUsd] ?: d.dailyBudgetUsd,
            provider = p[Keys.provider] ?: d.provider,
            geminiModel = p[Keys.geminiModel] ?: d.geminiModel,
            useBackup = p[Keys.useBackup] ?: d.useBackup,
            speakResults = p[Keys.speakResults] ?: d.speakResults,
            advancedSettings = p[Keys.advancedSettings] ?: d.advancedSettings,
            notificationsAsked = p[Keys.notificationsAsked] ?: d.notificationsAsked,
            recentGoals = p[Keys.recentGoals]?.split(SEP)?.filter { it.isNotBlank() } ?: d.recentGoals,
            elderMode = p[Keys.elderMode] ?: d.elderMode,
            handsFree = p[Keys.handsFree] ?: d.handsFree,
            wakeWord = p[Keys.wakeWord] ?: d.wakeWord,
            voice = p[Keys.voice] ?: d.voice,
            elevenVoiceId = p[Keys.elevenVoiceId] ?: d.elevenVoiceId,
            geminiTtsModel = p[Keys.geminiTtsModel] ?: d.geminiTtsModel,
            localGrounder = p[Keys.localGrounder] ?: d.localGrounder,
        )
    }

    override val settings: Flow<AppSettings> = context.settingsStore.data.map(::read)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsStore.edit { p ->
            val current = read(p)
            val next = transform(current)
            p[Keys.onboardingDone] = next.onboardingDone
            p[Keys.disclosureAccepted] = next.disclosureAccepted
            p[Keys.plannerModel] = next.plannerModel
            p[Keys.verifierModel] = next.verifierModel
            p[Keys.grounderModel] = next.grounderModel
            p[Keys.privacyMode] = next.privacyMode
            p[Keys.dailyBudgetUsd] = next.dailyBudgetUsd
            p[Keys.provider] = next.provider
            p[Keys.geminiModel] = next.geminiModel
            p[Keys.useBackup] = next.useBackup
            p[Keys.speakResults] = next.speakResults
            p[Keys.advancedSettings] = next.advancedSettings
            p[Keys.notificationsAsked] = next.notificationsAsked
            p[Keys.recentGoals] = next.recentGoals.joinToString(SEP)
            p[Keys.elderMode] = next.elderMode
            p[Keys.handsFree] = next.handsFree
            p[Keys.wakeWord] = next.wakeWord
            p[Keys.voice] = next.voice
            p[Keys.elevenVoiceId] = next.elevenVoiceId
            p[Keys.geminiTtsModel] = next.geminiTtsModel
            p[Keys.localGrounder] = next.localGrounder
        }
    }

    private companion object {
        /** Görev metinlerinde geçmeyen ayırıcı (birim ayırıcı karakteri). */
        const val SEP = "\u001F"
    }
}
