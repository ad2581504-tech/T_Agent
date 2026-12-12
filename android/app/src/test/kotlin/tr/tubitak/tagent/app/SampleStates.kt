package tr.tubitak.tagent.app

import tr.tubitak.tagent.app.ui.home.AgentUiState
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.core.model.TaskResult

/** Ekran görüntüsü ve erişilebilirlik testlerinde kullanılan örnek durumlar. */
object SampleStates {
    private val wifiSteps = listOf(
        StepInfo(1, Action.OpenApp("Wi-Fi ayarları"), "Wi-Fi ayarlarını açıyorum", status = StepStatus.Succeeded),
        StepInfo(2, Action.Tap(elementId = "4"), "Wi-Fi anahtarına dokunuyorum", status = StepStatus.Running),
    )

    val idle = AgentUiState(goal = "")
    val typed = AgentUiState(goal = "Wi-Fi'yi aç")
    val running = AgentUiState(goal = "Wi-Fi'yi aç", state = AgentState.Acting, steps = wifiSteps)
    val consent = AgentUiState(
        goal = "Ahmet'e \"Geliyorum\" mesajı gönder",
        state = AgentState.AwaitingConsent,
        steps = listOf(
            StepInfo(1, Action.OpenApp("WhatsApp"), "WhatsApp'ı açıyorum", status = StepStatus.Succeeded),
            StepInfo(2, Action.Tap(elementId = "3"), "Ahmet ile sohbeti açıyorum", status = StepStatus.Succeeded),
            StepInfo(3, Action.TypeText("Geliyorum", "12"), "\"Geliyorum\" yazıyorum", RiskLevel.Medium, StepStatus.Succeeded),
        ),
        consent = ConsentRequest(
            id = "onay-1",
            questionTr = "Ahmet'e \"Geliyorum\" mesajı gönderilsin mi?",
            detailTr = "Mesaj gönderildikten sonra geri alınamayabilir.",
            risk = RiskLevel.High,
        ),
    )
    val verified = AgentUiState(
        goal = "", lastGoal = "Wi-Fi'yi aç",
        state = AgentState.Done,
        steps = wifiSteps.map { it.copy(status = StepStatus.Succeeded) },
        result = TaskResult(
            verified = true,
            summaryTr = "Wi-Fi açıldı.",
            evidenceTr = "Ekranda \"Wi-Fi: Açık\" yazıyor ve anahtar açık konumda.",
            turns = 2,
            durationMs = 6_400,
        ),
    )
    val stopped = AgentUiState(
        goal = "", lastGoal = "Ahmet'e mesaj gönder",
        state = AgentState.Stopped,
        steps = consent.steps,
        result = TaskResult(false, "Onay verilmediği için durdum. Hiçbir şey gönderilmedi.", null, 3, 9_000),
    )

    val fastVerified = AgentUiState(
        goal = "", lastGoal = "Feneri aç",
        state = AgentState.Done,
        steps = listOf(StepInfo(1, Action.SystemCommand("torch:on", "Feneri aç"), "Feneri aç", status = StepStatus.Succeeded)),
        result = TaskResult(true, "Fener açıldı. (Hazır komut; modele sorulmadı.)", "Fener açık.", 1, 120),
    )
    val fastApplied = AgentUiState(
        goal = "", lastGoal = "Wi-Fi'yi aç",
        state = AgentState.Done,
        steps = listOf(StepInfo(1, Action.SystemCommand("wifi:on", "Wi-Fi'yi aç"), "Wi-Fi'yi aç", status = StepStatus.Succeeded)),
        result = TaskResult(false, "Wi-Fi paneli açıldı. Açmak için Wi-Fi anahtarına dokunun. (Hazır komut; modele sorulmadı.)", null, 1, 300),
    )
}
