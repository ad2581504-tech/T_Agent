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
    /** Ana yapay zekâ servisi: [PROVIDER_NVIDIA] veya [PROVIDER_GEMINI]. */
    val provider: String = PROVIDER_NVIDIA,
    val geminiModel: String = DEFAULT_GEMINI,
    /** Ana servis yanıt vermezse (anahtarı varsa) diğerine geç. */
    val useBackup: Boolean = true,
    /** Görev sonucunu (ör. "Pil yüzde 80") sesli oku. */
    val speakResults: Boolean = false,
    /** Ayarlar ekranı: `false` sade görünüm (yaşlı kullanıcı), `true` gelişmiş (modeller, iki anahtar, bütçe). */
    val advancedSettings: Boolean = false,
    /** Bildirim izni bir kez soruldu mu (Android 13+). */
    val notificationsAsked: Boolean = false,
    /** Son başarıyla yapılan görevler (en yeni başta); ana ekranda tek dokunuşla tekrar edilir. */
    val recentGoals: List<String> = emptyList(),
) {
    companion object {
        /** Windows testlerinde hızlı ve kararlı çıkan görsel dil modeli. */
        const val DEFAULT_PLANNER = "nvidia/nemotron-3.5-super-vl-120b-a12b"
        const val DEFAULT_GROUNDER = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning"
        const val DEFAULT_GEMINI = "gemini-3.8-flash"
        const val PROVIDER_NVIDIA = "nvidia"
        const val PROVIDER_GEMINI = "gemini"
    }
}

/** Ayarların tek kaynağı. Arayüz yalnızca bu arabirimi görür (test için sahtesi yazılabilir). */
interface SettingsRepository {
    val settings: kotlinx.coroutines.flow.Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
