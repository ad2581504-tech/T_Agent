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
    /** Yaşlı modu: daha büyük ve okunaklı yazı (Atkinson Hyperlegible), daha sade ana ekran. Kapalıyken Gemini ölçeği. */
    val elderMode: Boolean = false,
    /** Eller serbest: adımlar sesli söylenir, onay soruları "evet / hayır" diye sesle cevaplanır, "dur" görevi durdurur. */
    val handsFree: Boolean = false,
    /** Uygulama ekrandayken "Merhaba asistan" denince dinlemeye başla (internetsiz, telefonda çalışan model). */
    val wakeWord: Boolean = false,
    /** Konuşan ses: [VOICE_DEVICE] (telefonun sesi), [VOICE_GEMINI] ya da [VOICE_ELEVEN]. */
    val voice: String = VOICE_DEVICE,
    val elevenVoiceId: String = DEFAULT_ELEVEN_VOICE,
    val geminiTtsModel: String = DEFAULT_GEMINI_TTS,
    /** Tıklanacak yeri telefonda çalışan GoClick-TR modeline sor (model indirilmişse). */
    val localGrounder: Boolean = false,
) {
    companion object {
        /** Windows testlerinde hızlı ve kararlı çıkan görsel dil modeli. */
        const val DEFAULT_PLANNER = "nvidia/nemotron-3.5-super-vl-120b-a12b"
        const val DEFAULT_GROUNDER = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning"
        const val DEFAULT_GEMINI = "gemini-3.8-flash"
        const val PROVIDER_NVIDIA = "nvidia"
        const val PROVIDER_GEMINI = "gemini"
        const val VOICE_DEVICE = "device"
        const val VOICE_GEMINI = "gemini"
        const val VOICE_ELEVEN = "elevenlabs"
        /** ElevenLabs'in hazır, çok dilli seslerinden biri; Ayarlar > Gelişmiş'ten değiştirilebilir. */
        const val DEFAULT_ELEVEN_VOICE = "EXAVITQu4vr4xnSDxMaL"
        const val DEFAULT_GEMINI_TTS = "gemini-3.8-flash-lite-tts"
        /** Gemini sesi: sakin, net bir hazır ses. */
        const val GEMINI_TTS_VOICE = "Kore"
    }
}

/** Ayarların tek kaynağı. Arayüz yalnızca bu arabirimi görür (test için sahtesi yazılabilir). */
interface SettingsRepository {
    val settings: kotlinx.coroutines.flow.Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
