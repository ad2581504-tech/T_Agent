package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.core.model.TaskResult

/** Hazır komutun sonucu. */
data class FastOutcome(
    val success: Boolean,
    /** Sistem, sonucu kendisi doğruladıysa `true` (ör. fener durumu, ses seviyesi geri okundu). */
    val verified: Boolean = false,
    /** Doğrulandıysa kanıt; başarısızsa nedeni; kullanıcıya gösterilecek ek bilgi. */
    val detailTr: String? = null,
    /** Eksik izin (ör. `"contacts"`): arayüz "izin ver" düğmesi gösterir. */
    val needsPermission: String? = null,
    /** Komutun "yapıldı" özeti yerine söylenecek söz (iş kullanıcıya kaldıysa ya da sonuç özetten farklıysa). */
    val sayTr: String? = null,
)

/** Hazır komutları telefonda uygulayan taraf (Android karşılığı `:app` modülünde). */
fun interface FastActionExecutor {
    suspend fun execute(action: FastAction): FastOutcome
}

/**
 * Önce hazır komutlara bakar; eşleşirse modele sormadan [executor] ile uygular,
 * eşleşmezse görevi [fallback] ajana verir. Windows'taki `run_fast_command` karşılığı.
 *
 * Doğruluk kuralı korunur: sonuç yalnızca sistem onu geri okuyabildiyse
 * "doğrulandı" sayılır. Panel veya uygulama açmak gibi işlerde sonuç
 * "uygulandı" olarak gösterilir, "tamamlandı ve kontrol edildi" denmez.
 */
class FastPathAgentSession(
    private val executor: FastActionExecutor,
    private val fallback: AgentSession,
    private val clock: () -> Long = System::currentTimeMillis,
    private val killSwitch: KillSwitch = KillSwitch(),
    /** Mesaj gönderme akışı; yoksa mesaj görevleri yapay zekâya gider. */
    private val messages: MessageFlow? = null,
    /** Alarm, takvim, not ve hesap makinesi akışı; yoksa yalnızca ilgili ekran açılır. */
    private val saves: SaveFlow? = null,
) : AgentSession {

    /** Bu görev zaten hazır komut olarak denendi: yapay zekâ onu yeniden buraya gönderip döngü kuramasın. */
    @Volatile private var triedReady = false

    override fun start(goal: String): Flow<AgentEvent> {
        val command = FastPath.match(goal)
        triedReady = command != null
        return command?.let { execute(it, goal) } ?: fallback.start(goal)
    }

    /** Yapay zekâ [goal] görevini [text] hazır komutuna çevirdi; kurallara uyuyorsa komutun akışı, uymuyorsa `null`. */
    fun runRewritten(goal: String, text: String): Flow<AgentEvent>? {
        if (triedReady) return null
        val command = ReadyRewrite.command(goal, text) ?: return null
        if (command.action is FastAction.SendMessage && messages == null) return null
        triedReady = true
        return execute(command, goal).map { e ->
            when (e) {
                is AgentEvent.Notice -> if (e.messageTr.startsWith("Hazır komut:")) e.copy(messageTr = "Cümlenizi hazır komuta çevirdim: ${command.intentTr}") else e
                is AgentEvent.Finished -> e.copy(result = e.result.copy(summaryTr = e.result.summaryTr.replace("(Hazır komut; modele sorulmadı.)", "(Yapay zekâ cümlenizi hazır komuta çevirdi.)")))
                else -> e
            }
        }
    }

    private fun execute(command: FastPath.FastCommand, goal: String): Flow<AgentEvent> {
        val action = command.action
        if (action is FastAction.SendMessage) {
            if (messages == null) return fallback.start(goal)
            killSwitch.reset()
            return messages.run(action, killSwitch)
        }
        if (saves?.handles(action) == true) {
            killSwitch.reset()
            return saves.run(command, killSwitch, handOff = { done -> emitAll(continueWithModel(goal, done)) })
        }
        return run(command, goal)
    }

    /** Adım numaraları kaldığı yerden sürsün: ekrandaki liste numaraya göre güncellenir. */
    private fun continueWithModel(goal: String, done: Int): Flow<AgentEvent> = fallback.start(goal).map { e ->
        when (e) {
            is AgentEvent.StepStarted -> e.copy(step = e.step.copy(index = e.step.index + done))
            is AgentEvent.StepFinished -> e.copy(index = e.index + done)
            else -> e
        }
    }

    private fun run(command: FastPath.FastCommand, goal: String): Flow<AgentEvent> = flow {
        killSwitch.reset()
        val started = clock()
        val action = when (val a = command.action) {
            is FastAction.OpenApp -> Action.OpenApp(a.key)
            else -> Action.SystemCommand(command.id, command.intentTr)
        }
        emit(AgentEvent.StateChanged(AgentState.Acting))
        emit(AgentEvent.Notice("Hazır komut: modele sormadan hemen yapıyorum."))
        emit(AgentEvent.StepStarted(StepInfo(1, action, command.intentTr)))

        val outcome = try {
            executor.execute(command.action)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            FastOutcome(success = false, detailTr = "Telefon bu komutu uygulayamadı.")
        }

        // Birkaç sözcüklü ad hiçbir uygulamaya uymadıysa cümle büyük olasılıkla "uygulamayı aç" değildi: yapay zekâ baksın.
        if (!outcome.success && (command.action as? FastAction.OpenInstalledApp)?.names?.first()?.contains(' ') == true && !killSwitch.isActive) {
            emit(AgentEvent.StepFinished(1, StepStatus.Skipped))
            emitAll(continueWithModel(goal, 1))
            return@flow
        }
        if (!outcome.success) {
            emit(AgentEvent.StepFinished(1, StepStatus.Failed))
            emit(AgentEvent.StateChanged(AgentState.Failed))
            val reason = outcome.detailTr ?: "Telefon bu komutu uygulayamadı."
            emit(AgentEvent.Finished(AgentState.Failed, TaskResult(false, reason, null, 1, clock() - started, needsPermission = outcome.needsPermission)))
            return@flow
        }
        emit(AgentEvent.StepFinished(1, StepStatus.Succeeded))
        if (killSwitch.isActive) {
            emit(AgentEvent.StateChanged(AgentState.Stopped))
            emit(AgentEvent.Finished(AgentState.Stopped, TaskResult(false, "Görevi siz durdurdunuz.", null, 1, clock() - started)))
            return@flow
        }
        val answer = command.summaryTr.isEmpty()
        val summary = when {
            answer -> outcome.detailTr.orEmpty()
            outcome.sayTr != null -> outcome.sayTr
            outcome.verified || outcome.detailTr == null -> command.summaryTr
            else -> "${command.summaryTr} ${outcome.detailTr}"
        }
        emit(AgentEvent.StateChanged(AgentState.Done))
        emit(
            AgentEvent.Finished(
                AgentState.Done,
                TaskResult(
                    verified = outcome.verified,
                    summaryTr = "$summary (Hazır komut; modele sorulmadı.)",
                    evidenceTr = outcome.detailTr.takeIf { outcome.verified && !answer },
                    turns = 1,
                    durationMs = clock() - started,
                ),
            ),
        )
    }

    override fun stop(source: String) {
        killSwitch.trigger(source)
        messages?.stop()
        saves?.stop()
        fallback.stop(source)
    }

    override fun resolveConsent(id: String, decision: ConsentDecision): Boolean =
        messages?.resolveConsent(id, decision) == true || saves?.resolveConsent(id, decision) == true || fallback.resolveConsent(id, decision)
}
