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
    }

    override val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            onboardingDone = p[Keys.onboardingDone] ?: d.onboardingDone,
            disclosureAccepted = p[Keys.disclosureAccepted] ?: d.disclosureAccepted,
            plannerModel = p[Keys.plannerModel] ?: d.plannerModel,
            verifierModel = p[Keys.verifierModel] ?: d.verifierModel,
            grounderModel = p[Keys.grounderModel] ?: d.grounderModel,
            privacyMode = p[Keys.privacyMode] ?: d.privacyMode,
            dailyBudgetUsd = p[Keys.dailyBudgetUsd] ?: d.dailyBudgetUsd,
        )
    }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsStore.edit { p ->
            val current = AppSettings(
                onboardingDone = p[Keys.onboardingDone] ?: false,
                disclosureAccepted = p[Keys.disclosureAccepted] ?: false,
                plannerModel = p[Keys.plannerModel] ?: AppSettings.DEFAULT_PLANNER,
                verifierModel = p[Keys.verifierModel] ?: "",
                grounderModel = p[Keys.grounderModel] ?: AppSettings.DEFAULT_GROUNDER,
                privacyMode = p[Keys.privacyMode] ?: true,
                dailyBudgetUsd = p[Keys.dailyBudgetUsd] ?: 1.0,
            )
            val next = transform(current)
            p[Keys.onboardingDone] = next.onboardingDone
            p[Keys.disclosureAccepted] = next.disclosureAccepted
            p[Keys.plannerModel] = next.plannerModel
            p[Keys.verifierModel] = next.verifierModel
            p[Keys.grounderModel] = next.grounderModel
            p[Keys.privacyMode] = next.privacyMode
            p[Keys.dailyBudgetUsd] = next.dailyBudgetUsd
        }
    }
}
