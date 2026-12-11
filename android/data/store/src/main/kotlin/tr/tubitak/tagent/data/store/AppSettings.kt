package tr.tubitak.tagent.data.store

/** Kullanıcı ayarları. Varsayılanlar güvenli tarafta: gizlilik modu açık, doğrulama her zaman açık. */
data class AppSettings(
    val onboardingDone: Boolean = false,
    val disclosureAccepted: Boolean = false,
    val plannerModel: String = DEFAULT_PLANNER,
    val verifierModel: String = "",
    val grounderModel: String = DEFAULT_GROUNDER,
    val privacyMode: Boolean = true,
    val dailyBudgetUsd: Double = 1.0,
) {
    companion object {
        /** Windows testlerinde hızlı ve kararlı çıkan görsel dil modeli. */
        const val DEFAULT_PLANNER = "nvidia/nemotron-3.5-super-vl-120b-a12b"
        const val DEFAULT_GROUNDER = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning"
    }
}

/** Ayarların tek kaynağı. Arayüz yalnızca bu arabirimi görür (test için sahtesi yazılabilir). */
interface SettingsRepository {
    val settings: kotlinx.coroutines.flow.Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
