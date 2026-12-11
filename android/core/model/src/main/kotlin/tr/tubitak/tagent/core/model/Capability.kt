package tr.tubitak.tagent.core.model

import kotlinx.serialization.Serializable

/** Kullanıcının ayrı ayrı açıp kapatabildiği ajan yetenekleri. Varsayılan: hepsi kapalı. */
@Serializable
enum class Capability(val labelTr: String, val risk: RiskLevel) {
    ScreenRead("Ekranı okuma", RiskLevel.Medium),
    Gestures("Dokunma ve kaydırma", RiskLevel.Medium),
    TextInput("Metin yazma", RiskLevel.Medium),
    OpenApps("Uygulama açma", RiskLevel.Low),
}

@Serializable
enum class RiskLevel(val labelTr: String) {
    Low("Düşük"),
    Medium("Orta"),
    High("Yüksek"),
}

/** Onay penceresindeki karar. Zaman aşımında varsayılan [Deny]. */
@Serializable
enum class ConsentDecision { Approve, Deny }
