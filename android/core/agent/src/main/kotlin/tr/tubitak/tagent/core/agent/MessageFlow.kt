package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import tr.tubitak.tagent.core.agent.FastPath.FastAction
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
 * Mesaj gönderme akışı: yapay zekâ tahmini olmadan, her adımı ekrandan denetleyerek.
 *
 * 1. Kişiyi rehberde bul (birden çok eşleşme varsa sor, yoksa dur).
 * 2. Sohbeti mesaj yazılmış hâlde aç (`smsto:` / WhatsApp gönderme bağlantısı) ve yazı alanında metni gör.
 * 3. Kullanıcıya sor: "Aziz'e WhatsApp'tan şu mesaj gönderilsin mi?"
 * 4. Gönder düğmesine bas (bilinen düğme kimlikleri, sonra "Gönder"/"Send").
 * 5. Yazı alanı boşaldı ve mesaj sohbette göründü mü, kontrol et.
 */
class MessageFlow(
    private val port: MessagingPort,
    private val device: DeviceController,
    private val clock: () -> Long = System::currentTimeMillis,
    private val consentTimeoutMs: Long = 180_000,
    private val pollMs: Long = 400,
    private val log: (String) -> Unit = {},
) {
    private val pending = ConcurrentHashMap<String, CompletableDeferred<ConsentDecision>>()
    private val ids = AtomicInteger(0)

    /** Son okunan ekran: bir adım olmazsa görev kaydına ne görüldüğü yazılır (tanılama için). */
    @Volatile private var lastSeen: ScreenObservation? = null

    private fun describe(s: ScreenObservation?): String {
        if (s == null) return "ekran okunamadı"
        val editable = s.elements.filter { it.editable }
        val ids = s.elements.mapNotNull { it.viewId?.substringAfter(":id/") }.filter { "send" in it || "entry" in it || "compose" in it }
        return "paket=${s.packageName} öğe=${s.elements.size} yazıAlanı=${editable.size} doluAlan=${editable.count { it.text.isNotBlank() }} kimlikler=${ids.take(6)}"
    }

    private class Stop(val state: AgentState, val reason: String, val needsPermission: String? = null) : Exception(reason)

    fun run(cmd: FastAction.SendMessage, killSwitch: KillSwitch): Flow<AgentEvent> = flow {
        try {
            runInner(cmd, killSwitch)
        } finally {
            // Test kilidi tek kullanımlıktır: bir mesaj denemesinden sonra kendiliğinden kalkar.
            MessageGuard.lock = null
        }
    }

    private suspend fun FlowCollector<AgentEvent>.runInner(cmd: FastAction.SendMessage, killSwitch: KillSwitch) {
        val started = clock()
        var step = 0
        var sendTapped = false
        val checkStop = {
            if (killSwitch.isActive) {
                throw Stop(
                    AgentState.Stopped,
                    if (sendTapped) "Görevi siz durdurdunuz. Gönder'e basılmıştı; mesaj gitmiş olabilir, ekrandan kontrol edin."
                    else "Görevi siz durdurdunuz. Hiçbir şey gönderilmedi.",
                )
            }
        }
        suspend fun FlowCollector<AgentEvent>.begin(label: String, risk: RiskLevel = RiskLevel.Low) {
            checkStop()
            step++
            emit(AgentEvent.StepStarted(StepInfo(step, Action.SystemCommand("message", label), label, risk)))
        }
        suspend fun FlowCollector<AgentEvent>.ok() = emit(AgentEvent.StepFinished(step, StepStatus.Succeeded))

        emit(AgentEvent.StateChanged(AgentState.Acting))
        emit(AgentEvent.Notice("Mesaj: yapay zekâya sormadan, her adımı ekrandan kontrol ederek yapıyorum."))
        try {
            if (!device.isReady) throw Stop(AgentState.Failed, device.notReadyReasonTr)

            // 1) Kişi
            begin("Rehberde \"${cmd.display}\" kişisini bul")
            val contact = when (val found = port.findContact(cmd.candidates)) {
                is ContactLookup.Found -> found
                ContactLookup.NoPermission -> throw Stop(AgentState.Failed, "Rehbere bakmak için izin gerekiyor.", needsPermission = "contacts")
                ContactLookup.NotFound -> throw Stop(AgentState.Failed, "Rehberde \"${cmd.display}\" adında biri yok. Kişinin rehberdeki adını yazın.")
                is ContactLookup.Many -> throw Stop(
                    AgentState.Failed,
                    "Rehberde \"${cmd.display}\" adına uyan birden çok kişi var: ${found.names.take(5).joinToString(", ")}. Hangisi olduğunu tam adıyla yazın.",
                )
            }
            MessageGuard.check(contact.name, cmd.text)?.let { throw Stop(AgentState.Failed, it) }
            log("mesaj: kişi bulundu (${cmd.app.name})")
            ok()

            // 2) Sohbeti mesaj yazılı aç
            begin("${cmd.app.labelTr} sohbetini mesaj yazılı hâlde aç")
            val opened = port.openChat(cmd.app, contact.number, cmd.text)
            if (!opened.success) throw Stop(AgentState.Failed, opened.detailTr ?: "${cmd.app.labelTr} açılamadı.")
            // WhatsApp metni her zaman kendisi yazar, yalnızca geç açılabilir: başka bir yere yazmamak için beklenir.
            var screen = waitFor(if (cmd.app == MessageApp.WhatsApp) 12_000 else 8_000, checkStop) { s -> s.isOther() && composeHasText(s, cmd.text) }
            if (screen == null) {
                if (cmd.app == MessageApp.WhatsApp) throw Stop(AgentState.Failed, notOpenedReason(cmd.app))
                // Bazı mesaj uygulamaları metni alana koymaz: doğru kişinin sohbeti açıksa alanı bulup biz yazarız.
                val now = waitFor(3_000, checkStop) { s -> s.isOther() && s.elements.any { it.editable } && isChatWith(s, contact) }
                    ?: throw Stop(
                        AgentState.Failed,
                        // Google Mesajlar yazı alanını yardımcı hizmetlerden gizliyor: metni göremeden Gönder'e basılmaz.
                        if (lastSeen?.let { it.isOther() && isChatWith(it, contact) } == true) {
                            "${contact.name} ile sohbeti açtım ama bu mesaj uygulaması yazı alanını bana göstermiyor. Göndermedim; mesajı kontrol edip Gönder'e kendiniz basın."
                        } else {
                            notOpenedReason(cmd.app)
                        },
                    )
                val field = SendButtonFinder.composeField(now.elements, cmd.text) ?: throw Stop(AgentState.Failed, notOpenedReason(cmd.app))
                checkStop()
                device.perform(Action.TypeText(cmd.text, field.id.toString()))
                screen = waitFor(3_000, checkStop) { s -> s.packageName == now.packageName && composeHasText(s, cmd.text) }
                    ?: throw Stop(AgentState.Failed, "Mesajı yazı alanına yazamadım. Hiçbir şey gönderilmedi.")
            }
            val chat = screen.packageName
            val before = bubbles(screen, cmd.text)
            log("mesaj: sohbet açıldı, metin alanda (${screen.packageName})")
            ok()

            // 3) Onay
            val decision = askConsent(
                "\"${contact.name}\" kişisine ${cmd.app.viaTr} bu mesaj gönderilsin mi?",
                "Kişi: ${contact.name} (${contact.number})\nMesaj: ${cmd.text}",
            )
            if (decision != ConsentDecision.Approve) {
                throw Stop(AgentState.Stopped, "Göndermedim. Mesaj yazı alanında duruyor; isterseniz silebilir ya da kendiniz gönderebilirsiniz.")
            }

            // 4) Gönder
            begin("Gönder düğmesine bas", RiskLevel.High)
            // Onay sürerken başka uygulama öne gelmiş ya da metin değişmiş olabilir: onaylanan ekran yeniden görülmeden basılmaz.
            suspend fun pressSend(): Boolean {
                val now = waitFor(6_000, checkStop) { s -> s.packageName == chat && composeHasText(s, cmd.text) && SendButtonFinder.find(s.elements) != null }
                    ?: throw Stop(AgentState.Failed, "Mesajın yazılı olduğu sohbeti ya da Gönder düğmesini ekranda bulamadım. Göndermedim; sohbeti açıp Gönder'e kendiniz basabilirsiniz.")
                val button = SendButtonFinder.find(now.elements)!!
                log("mesaj: gönder düğmesi ${button.viewId ?: button.text.ifEmpty { button.hint.orEmpty() }}")
                checkStop()
                return device.perform(Action.Tap(elementId = button.id.toString())).success
            }
            // Ekran tam o anda yenilendiyse dokunma geri çevrilir; bir kez daha bulunup denenir.
            sendTapped = pressSend() || pressSend()
            if (!sendTapped) throw Stop(AgentState.Failed, "Gönder düğmesine basamadım. Mesaj yazılı duruyor; Gönder'e kendiniz basabilirsiniz.")
            ok()

            // 5) Kontrol
            begin("Mesajın gittiğini kontrol et")
            val after = waitFor(5_000, checkStop) { s -> s.packageName == chat && !composeHasText(s, cmd.text) && bubbles(s, cmd.text) > before }
            val verified = after != null
            val cleared = verified || waitFor(1_000, checkStop) { s -> s.packageName == chat && !composeHasText(s, cmd.text) } != null
            if (!cleared) throw Stop(AgentState.Failed, "Mesaj hâlâ yazı alanında duruyor; gönderilmemiş olabilir. Ekrana bakıp Gönder'e kendiniz basın.")
            log("mesaj: gönderildi (doğrulandı=$verified)")
            ok()

            val summary = "\"${contact.name}\" kişisine ${cmd.app.viaTr} mesaj gönderildi."
            emit(AgentEvent.StateChanged(AgentState.Done))
            emit(
                AgentEvent.Finished(
                    AgentState.Done,
                    TaskResult(
                        verified = verified,
                        summaryTr = if (verified) summary else "$summary Yazı alanı boşaldı ama mesajı sohbette göremedim; ekrandan kontrol edin.",
                        evidenceTr = if (verified) "Mesaj sohbette görünüyor: \"${cmd.text.take(80)}\"" else null,
                        turns = step,
                        durationMs = clock() - started,
                    ),
                ),
            )
        } catch (s: Stop) {
            log("mesaj: durdu (${s.state.name}): ${logSafe(s.reason)} | son ekran: ${describe(lastSeen)}")
            if (step > 0) emit(AgentEvent.StepFinished(step, if (s.state == AgentState.Stopped) StepStatus.Skipped else StepStatus.Failed))
            emit(AgentEvent.StateChanged(s.state))
            emit(AgentEvent.Finished(s.state, TaskResult(false, s.reason, null, step, clock() - started, needsPermission = s.needsPermission)))
        }
    }

    private fun ScreenObservation.isOther() = packageName != null && packageName != device.ownPackageName

    private fun composeHasText(s: ScreenObservation, text: String) = s.elements.any { it.editable && MessageText.contains(it.text, text) }

    /** Açık sohbet bu kişinin mi: başlıkta adı ya da numarasının son 7 hanesi görünüyor. */
    private fun isChatWith(s: ScreenObservation, contact: ContactLookup.Found): Boolean {
        val tail = contact.number.filter(Char::isDigit).takeLast(7)
        return s.elements.any { e ->
            !e.editable && listOf(e.text, e.hint.orEmpty()).any { t ->
                MessageText.contains(t, contact.name) || tail.length == 7 && tail in t.filter(Char::isDigit)
            }
        }
    }

    /** Sohbetteki (yazı alanı dışındaki) metni içeren öğe sayısı. */
    private fun bubbles(s: ScreenObservation, text: String) = s.elements.count { !it.editable && MessageText.contains(it.text, text) }

    private fun notOpenedReason(app: MessageApp) = when (app) {
        MessageApp.WhatsApp -> "WhatsApp sohbeti açılmadı. Bu numara WhatsApp kullanmıyor olabilir. Hiçbir şey gönderilmedi."
        MessageApp.Sms -> "Mesajlar uygulamasında sohbet açılmadı. Hiçbir şey gönderilmedi."
    }

    private suspend fun waitFor(timeoutMs: Long, checkStop: () -> Unit, ok: (ScreenObservation) -> Boolean): ScreenObservation? {
        val until = clock() + timeoutMs
        while (true) {
            checkStop()
            val s = device.observeDeep()
            lastSeen = s
            if (s != null && ok(s)) return s
            if (clock() >= until) return null
            delay(pollMs)
        }
    }

    private suspend fun FlowCollector<AgentEvent>.askConsent(question: String, detail: String): ConsentDecision {
        val id = "mesaj-${ids.incrementAndGet()}"
        val deferred = CompletableDeferred<ConsentDecision>()
        pending[id] = deferred
        emit(AgentEvent.StateChanged(AgentState.AwaitingConsent))
        emit(AgentEvent.ConsentRequested(ConsentRequest(id, question, detail, RiskLevel.High, (consentTimeoutMs / 1000).toInt())))
        val decision = try {
            withTimeout(consentTimeoutMs) { deferred.await() }
        } catch (_: TimeoutCancellationException) {
            ConsentDecision.Deny
        } finally {
            pending.remove(id)
        }
        emit(AgentEvent.ConsentResolved(id, decision))
        if (decision == ConsentDecision.Approve) emit(AgentEvent.StateChanged(AgentState.Acting))
        return decision
    }

    fun resolveConsent(id: String, decision: ConsentDecision): Boolean = pending[id]?.complete(decision) ?: false

    fun stop() {
        pending.values.forEach { it.complete(ConsentDecision.Deny) }
    }
}
