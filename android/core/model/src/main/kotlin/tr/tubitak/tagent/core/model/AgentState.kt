package tr.tubitak.tagent.core.model

import kotlinx.serialization.Serializable

/** Ajan oturumunun anlık durumu. */
@Serializable
enum class AgentState(val labelTr: String) {
    Idle("Hazır"),
    Planning("Düşünüyor"),
    Acting("Uyguluyor"),
    Verifying("Kontrol ediyor"),
    AwaitingConsent("Onayınızı bekliyor"),
    Done("Tamamlandı"),
    Failed("Yapılamadı"),
    Stopped("Durduruldu"),
    ;

    val isRunning: Boolean
        get() = this == Planning || this == Acting || this == Verifying || this == AwaitingConsent

    val isFinished: Boolean
        get() = this == Done || this == Failed || this == Stopped
}

@Serializable
enum class StepStatus { Running, Succeeded, Failed, Skipped }

/** Ajanın attığı bir adım. */
@Serializable
data class StepInfo(
    val index: Int,
    val action: Action,
    val descriptionTr: String,
    val risk: RiskLevel = RiskLevel.Low,
    val status: StepStatus = StepStatus.Running,
)

/** Kullanıcıdan istenen onay. */
@Serializable
data class ConsentRequest(
    val id: String,
    val questionTr: String,
    val detailTr: String,
    val risk: RiskLevel,
    val timeoutSeconds: Int = 180,
)

/**
 * Görev sonucu. [verified] yalnızca doğrulayıcı sonucu ekranda gördüyse
 * `true` olur; ajanın "bitti" demesi tek başına yeterli değildir.
 */
@Serializable
data class TaskResult(
    val verified: Boolean,
    val summaryTr: String,
    val evidenceTr: String?,
    val turns: Int,
    val durationMs: Long,
    val costUsd: Double = 0.0,
    /** Görev bir izin eksik olduğu için yapılamadıysa izin adı (ör. `"contacts"`); arayüz izin düğmesi gösterir. */
    val needsPermission: String? = null,
)

/** Ajan çalışma zamanının yaydığı olaylar (Windows `AgentEvent` karşılığı). */
@Serializable
sealed interface AgentEvent {
    @Serializable data class StateChanged(val state: AgentState) : AgentEvent
    @Serializable data class StepStarted(val step: StepInfo) : AgentEvent
    @Serializable data class StepFinished(val index: Int, val status: StepStatus) : AgentEvent
    @Serializable data class ConsentRequested(val request: ConsentRequest) : AgentEvent
    @Serializable data class ConsentResolved(val id: String, val decision: ConsentDecision) : AgentEvent
    @Serializable data class VerificationRejected(val missingTr: String) : AgentEvent
    @Serializable data class Notice(val messageTr: String) : AgentEvent
    @Serializable data class Finished(val state: AgentState, val result: TaskResult) : AgentEvent
}
