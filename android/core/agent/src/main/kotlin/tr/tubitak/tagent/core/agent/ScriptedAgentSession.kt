package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.core.model.TaskResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Faz 1 için senaryolu (sahte) ajan: gerçek ekran ve model olmadan arayüzün
 * tüm durumlarını (düşünme, adım, onay, doğrulama, sonuç, durdurma) üretir.
 *
 * Gerçek ajanla aynı kuralları uygular: "Tamamlandı" yalnızca doğrulama
 * adımından sonra gelir, riskli adımda onay beklenir, zaman aşımında ve
 * retde görev durur, Durdur her adım arasında kontrol edilir.
 */
class ScriptedAgentSession(
    private val stepDelayMs: Long = 900,
    private val consentTimeoutMs: Long = 180_000,
    private val clock: () -> Long = System::currentTimeMillis,
    private val killSwitch: KillSwitch = KillSwitch(),
) : AgentSession {

    private val pending = ConcurrentHashMap<String, CompletableDeferred<ConsentDecision>>()
    private val consentIds = AtomicInteger(0)

    override fun start(goal: String): Flow<AgentEvent> = flow {
        killSwitch.reset()
        val started = clock()
        val script = scriptFor(goal)

        emit(AgentEvent.StateChanged(AgentState.Planning))
        delay(stepDelayMs)

        for ((i, planned) in script.steps.withIndex()) {
            if (stopIfRequested(i, started)) return@flow

            if (planned.consent != null) {
                val decision = askConsent(planned.consent)
                if (decision != ConsentDecision.Approve) {
                    finish(AgentState.Stopped, started, i, verified = false, summary = "Onay verilmediği için durdum. Hiçbir şey gönderilmedi.")
                    return@flow
                }
                if (stopIfRequested(i, started)) return@flow
            }

            emit(AgentEvent.StateChanged(AgentState.Acting))
            emit(AgentEvent.StepStarted(StepInfo(i + 1, planned.action, planned.descriptionTr, planned.risk)))
            delay(stepDelayMs)
            emit(AgentEvent.StepFinished(i + 1, StepStatus.Succeeded))
        }

        if (stopIfRequested(script.steps.size, started)) return@flow

        // Ajan "bitti" dedi; kullanıcıya göstermeden önce doğrula.
        emit(AgentEvent.StateChanged(AgentState.Verifying))
        delay(stepDelayMs)
        if (stopIfRequested(script.steps.size, started)) return@flow
        finish(
            AgentState.Done, started, script.steps.size,
            verified = true, summary = script.summaryTr, evidence = script.evidenceTr,
        )
    }

    override fun stop(source: String) {
        killSwitch.trigger(source)
        pending.values.forEach { it.complete(ConsentDecision.Deny) }
    }

    override fun resolveConsent(id: String, decision: ConsentDecision): Boolean =
        pending[id]?.complete(decision) ?: false

    private suspend fun FlowCollector<AgentEvent>.askConsent(request: ConsentTemplate): ConsentDecision {
        val id = "onay-${consentIds.incrementAndGet()}"
        val deferred = CompletableDeferred<ConsentDecision>()
        pending[id] = deferred
        emit(AgentEvent.StateChanged(AgentState.AwaitingConsent))
        emit(
            AgentEvent.ConsentRequested(
                ConsentRequest(id, request.questionTr, request.detailTr, RiskLevel.High, (consentTimeoutMs / 1000).toInt()),
            ),
        )
        val decision = try {
            withTimeout(consentTimeoutMs) { deferred.await() }
        } catch (_: TimeoutCancellationException) {
            ConsentDecision.Deny // Zaman aşımı = ret.
        } finally {
            pending.remove(id)
        }
        emit(AgentEvent.ConsentResolved(id, decision))
        return decision
    }

    private suspend fun FlowCollector<AgentEvent>.stopIfRequested(turns: Int, started: Long): Boolean {
        if (!killSwitch.isActive) return false
        finish(AgentState.Stopped, started, turns, verified = false, summary = "Görevi siz durdurdunuz.")
        return true
    }

    private suspend fun FlowCollector<AgentEvent>.finish(
        state: AgentState,
        started: Long,
        turns: Int,
        verified: Boolean,
        summary: String,
        evidence: String? = null,
    ) {
        emit(AgentEvent.StateChanged(state))
        emit(AgentEvent.Finished(state, TaskResult(verified, summary, evidence, turns, clock() - started)))
    }

    private class ConsentTemplate(val questionTr: String, val detailTr: String)

    private class PlannedStep(
        val action: Action,
        val descriptionTr: String,
        val risk: RiskLevel = RiskLevel.Low,
        val consent: ConsentTemplate? = null,
    )

    private class Script(val steps: List<PlannedStep>, val summaryTr: String, val evidenceTr: String)

    private fun scriptFor(goal: String): Script {
        val g = goal.lowercase(java.util.Locale.forLanguageTag("tr-TR"))
        return when {
            "mesaj" in g || "gönder" in g -> Script(
                steps = listOf(
                    PlannedStep(Action.OpenApp("WhatsApp"), "WhatsApp'ı açıyorum"),
                    PlannedStep(Action.Tap(elementId = "3"), "Ahmet ile sohbeti açıyorum"),
                    PlannedStep(Action.TypeText("Geliyorum", elementId = "12"), "\"Geliyorum\" yazıyorum", RiskLevel.Medium),
                    PlannedStep(
                        Action.Tap(elementId = "14"), "Gönder düğmesine dokunuyorum", RiskLevel.High,
                        consent = ConsentTemplate("Ahmet'e \"Geliyorum\" mesajı gönderilsin mi?", "Mesaj gönderildikten sonra geri alınamayabilir."),
                    ),
                ),
                summaryTr = "Mesaj gönderildi.",
                evidenceTr = "Sohbette son mesaj \"Geliyorum\" ve gönderildi işareti görünüyor.",
            )
            "alarm" in g -> Script(
                steps = listOf(
                    PlannedStep(Action.OpenApp("Saat"), "Saat uygulamasını açıyorum"),
                    PlannedStep(Action.Tap(elementId = "2"), "Alarm sekmesine geçiyorum"),
                    PlannedStep(Action.Tap(elementId = "9"), "Yeni alarm ekliyorum"),
                    PlannedStep(Action.Tap(elementId = "21"), "Saati 07:00 olarak seçiyorum"),
                ),
                summaryTr = "Alarm 07:00'ye kuruldu.",
                evidenceTr = "Alarm listesinde 07:00 açık olarak görünüyor.",
            )
            else -> Script(
                steps = listOf(
                    PlannedStep(Action.OpenApp("Wi-Fi ayarları"), "Wi-Fi ayarlarını açıyorum"),
                    PlannedStep(Action.Tap(elementId = "4"), "Wi-Fi anahtarına dokunuyorum"),
                ),
                summaryTr = "Wi-Fi açıldı.",
                evidenceTr = "Ekranda \"Wi-Fi: Açık\" yazıyor ve anahtar açık konumda.",
            )
        }
    }
}
