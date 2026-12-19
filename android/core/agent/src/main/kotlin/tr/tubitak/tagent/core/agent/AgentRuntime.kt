package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.AgentEvent
import tr.tubitak.tagent.core.model.AgentJson
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.ConsentDecision
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel
import tr.tubitak.tagent.core.model.ScrollDirection
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus
import tr.tubitak.tagent.core.model.TaskResult
import tr.tubitak.tagent.core.model.describeTr
import tr.tubitak.tagent.core.safety.JsonExtract
import tr.tubitak.tagent.core.safety.SensitiveApps
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Çalışma anında okunan ayarlar. */
data class RuntimeConfig(
    val plannerModel: String,
    val verifierModel: String,
    /** Açıksa ekrandaki kişisel bilgiler modele gitmeden maskelenir, ekran görüntüsü yalnızca gerektiğinde gönderilir. */
    val privacy: Boolean = true,
)

/**
 * Gerçek ajan döngüsü: ekranı oku → modele sor → (gerekirse onay al) → uygula → tekrar.
 *
 * Windows sürümünden taşınan dersler:
 * - "Tamamlandı" yalnızca bağımsız doğrulayıcı sonucu ekranda gördüyse; iki ret sonrası görev başarısız.
 * - Model yanıtı birleşik/bozuk JSON olsa da [JsonExtract] ile çözülür; çözülemezse bir kez daha sorulur.
 * - Ekrandaki kişisel bilgiler (TCKN, IBAN, kart, telefon, e-posta) modele gitmeden maskelenir.
 * - Durdur her adım arasında ve model beklerken çalışır; onay zaman aşımı = ret.
 *
 * Bu sürümün güvenlik kuralları (kullanıcı kararı):
 * - Banka/ödeme uygulamaları yalnızca **açılır**; içlerinde hiçbir eylem yapılmaz.
 * - Diğer uygulamalarda ilk eylemden önce kullanıcıya bir kez sorulur ("WhatsApp'ta işlem yapayım mı?").
 * - Gönder, sil, ara, öde gibi yüksek riskli adımlar her seferinde ayrıca sorulur.
 */
class AgentRuntime(
    private val device: DeviceController,
    private val model: ChatModel,
    private val opener: AppOpener,
    private val config: suspend () -> RuntimeConfig,
    private val ownPackage: String = "tr.tubitak.tagent",
    private val maxTurns: Int = 25,
    private val settleMs: Long = 900,
    private val consentTimeoutMs: Long = 180_000,
    private val clock: () -> Long = System::currentTimeMillis,
    private val killSwitch: KillSwitch = KillSwitch(),
    /** Görev günlüğü (Tanılama'da gösterilir): her turda önde ne vardı, model ne dedi, ne oldu. Kişisel bilgi yazılmaz. */
    private val log: (String) -> Unit = {},
    /** Telefonda çalışan konumlandırıcı (GoClick-TR); ayarda kapalı ya da model yoksa `null`. */
    private val localGrounder: suspend () -> LocalGrounder? = { null },
) : AgentSession {

    private val pending = ConcurrentHashMap<String, CompletableDeferred<ConsentDecision>>()
    private val consentIds = AtomicInteger(0)

    private class Stop(val state: AgentState, val summary: String) : Exception(summary)

    override fun start(goal: String): Flow<AgentEvent> = flow {
        killSwitch.reset()
        val started = clock()
        val steps = IntArray(1)
        log("görev başladı (${goal.length} harf)")
        try {
            loop(goal, started, steps)
            log("görev bitti: tamamlandı")
        } catch (s: Stop) {
            log("görev bitti: ${s.state} · ${s.summary.take(120)}")
            emit(AgentEvent.StateChanged(s.state))
            emit(AgentEvent.Finished(s.state, TaskResult(false, s.summary, null, steps[0], clock() - started)))
        } catch (e: ModelException) {
            log("yapay zekâ hatası: ${e.messageTr.take(120)}")
            emit(AgentEvent.StateChanged(AgentState.Failed))
            emit(AgentEvent.Finished(AgentState.Failed, TaskResult(false, e.messageTr, null, steps[0], clock() - started)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("beklenmeyen hata: ${e::class.simpleName}: ${e.message?.take(100)}")
            // Beklenmeyen bir hata (ör. telefonun erişilebilirlik ağacı okunurken) uygulamayı ve onunla birlikte
            // yardımcı hizmeti çökertmesin: görev "başarısız" olarak biter, hizmet çalışmaya devam eder.
            emit(AgentEvent.StateChanged(AgentState.Failed))
            emit(
                AgentEvent.Finished(
                    AgentState.Failed,
                    TaskResult(false, "Beklenmeyen bir sorun oldu, görev durduruldu (${e::class.simpleName}). Lütfen yeniden deneyin.", null, steps[0], clock() - started),
                ),
            )
        }
    }

    /** Döngü; başarıyla biterse sonuç olaylarını kendisi yayar. [steps] atılan adım sayısını tutar. */
    private suspend fun FlowCollector<AgentEvent>.loop(goal: String, started: Long, steps: IntArray) {
        if (!device.isReady) {
            // Uygulama süreci yeni başladıysa sistem hizmeti birkaç saniye içinde bağlar: hemen vazgeçme.
            withTimeoutOrNull(SERVICE_WAIT_MS) { while (!device.isReady) delay(200) }
            if (!device.isReady) throw Stop(AgentState.Failed, device.notReadyReasonTr)
        }
        val cfg = config()
        val history = mutableListOf<String>()
        val approvedApps = mutableSetOf<String>()
        var note: String? = null
        var parseFailures = 0
        var rejections = 0
        var failedOpens = 0
        var lastActionKey: String? = null
        var repeats = 0
        var lastOpened: String? = null
        var lastTyped: Pair<String?, String?>? = null // (öğe, uygulama)

        for (turn in 1..maxTurns) {
            checkStop()
            emit(AgentEvent.StateChanged(AgentState.Planning))
            var obs = device.observe(includeScreenshot = false)
                ?: throw Stop(AgentState.Failed, "Ekran okunamadı. Erişilebilirlik hizmeti kapanmış olabilir.")
            // Uygulama yeni açıldıysa ekranı bir an boş görünebilir: biraz bekleyip yeniden oku.
            var emptyRetries = 0
            while (obs.elements.isEmpty() && obs.packageName != ownPackage && emptyRetries < 3) {
                delay(700)
                checkStop()
                obs = device.observe(includeScreenshot = false) ?: break
                emptyRetries++
            }
            log("tur $turn: önde ${obs.packageName ?: "?"} · ${obs.elements.size} öğe")
            val withImage = needsScreenshot(obs, cfg)
            val observation = if (withImage) device.observe(includeScreenshot = true) ?: obs else obs
            val screen = Prompts.describeScreen(observation, cfg.privacy)

            val askedAt = clock()
            val raw = model.complete(
                cfg.plannerModel,
                listOf(
                    ChatMessage("system", Prompts.PLANNER_SYSTEM),
                    ChatMessage("user", Prompts.plannerUser(goal, history, screen, note), observation.screenshotJpegB64),
                ),
                // Kısa şema: 160 jeton yeter; yanıt bozuk geldiyse bir kez 300.
                maxTokens = if (parseFailures > 0) 300 else 160,
            )
            checkStop()
            note = null
            val decision = parseDecision(raw)
            log("  yapay zekâ ${(clock() - askedAt) / 1000} sn: ${decision?.second?.let { it::class.simpleName } ?: "anlaşılamadı"}")
            if (decision == null) {
                parseFailures++
                if (parseFailures >= 3) throw Stop(AgentState.Failed, "Yapay zekânın yanıtı üç kez anlaşılamadı; görevi durdurdum.")
                note = "Önceki yanıtın JSON olarak çözülemedi. Yalnızca {\"a\":[{...}],\"msg\":\"...\"} biçiminde yanıt ver."
                continue
            }
            val (thought, action) = decision

            when (action) {
                is Action.Done -> {
                    emit(AgentEvent.StateChanged(AgentState.Verifying))
                    delay(settleMs)
                    checkStop()
                    val verdict = verify(goal, action.summary, cfg)
                    checkStop()
                    if (verdict.verified) {
                        emit(AgentEvent.StateChanged(AgentState.Done))
                        emit(
                            AgentEvent.Finished(
                                AgentState.Done,
                                TaskResult(true, action.summary.ifBlank { "Görev tamamlandı." }, verdict.evidence.ifBlank { null }, steps[0], clock() - started),
                            ),
                        )
                        return
                    }
                    rejections++
                    val missing = verdict.missing.ifBlank { "Sonuç ekranda görünmüyor." }
                    emit(AgentEvent.VerificationRejected(missing))
                    if (rejections >= 2) {
                        throw Stop(AgentState.Failed, "İşin bittiğini ekranda doğrulayamadım: $missing")
                    }
                    history += "Bitti dendi ama kontrol reddetti: $missing"
                    note = "Doğrulayıcı reddetti: $missing. Eksik olanı tamamla."
                    continue
                }
                is Action.Fail -> throw Stop(AgentState.Failed, action.reason.ifBlank { "Bu görevi yapamadım." })
                is Action.SystemCommand -> {
                    note = "system_command kullanılamaz; listedeki eylemlerden birini seç."
                    continue
                }
                else -> Unit
            }

            // Aynı eylem, aynı ekranda tekrar tekrar seçiliyorsa ilerlenemiyor demektir.
            val actionKey = "${obs.packageName}|${obs.elements.joinToString("|") { it.text }.hashCode()}|$action"
            repeats = if (actionKey == lastActionKey) repeats + 1 else 0
            lastActionKey = actionKey
            if (repeats >= 3) {
                throw Stop(
                    AgentState.Failed,
                    "Aynı adımı (${action.describeTr()}) tekrar tekrar denedim ama ekran değişmedi; görevi durdurdum. " +
                        "Daha kısa bir görevle tekrar deneyin veya bu adımı kendiniz yapın.",
                )
            }
            if (repeats >= 1) {
                note = "Bu eylemi az önce yaptın ve ekran değişmedi. Aynı şeyi tekrarlama; ekrandaki öğelerden farklı bir yol seç."
            }

            // Uygulama zaten açıksa yeniden açmaya çalışma: modele ekranda olduğunu söyle.
            if (action is Action.OpenApp && lastOpened.equals(action.app, ignoreCase = true) &&
                obs.packageName != null && obs.packageName != ownPackage
            ) {
                log("  ${action.app} zaten açık, yeniden açılmadı")
                history += "${action.app} zaten açık (önde: ${obs.appLabel ?: obs.packageName}) → tekrar açmaya gerek yok"
                note = "${action.app} zaten açık ve ekranda (önde: ${obs.appLabel ?: obs.packageName}). " +
                    "open_app kullanma; ekrandaki öğelerden birine dokunarak devam et."
                if (repeats >= 2) throw Stop(AgentState.Failed, "Uygulama açıldı ama içinde ilerleyemedim. Lütfen görevi daha ayrıntılı yazın.")
                continue
            }

            // Güvenlik: banka/ödeme uygulamasında yalnızca açma, geri ve ana ekran serbest.
            val pkg = observation.packageName
            val acting = action !is Action.OpenApp && action !is Action.Back && action !is Action.Home && action !is Action.Wait
            if (acting && pkg != null && pkg != ownPackage && SensitiveApps.isSensitive(pkg)) {
                throw Stop(
                    AgentState.Stopped,
                    "${observation.appLabel ?: "Bu uygulama"} bir banka veya ödeme uygulaması. Güvenliğiniz için bu sürümde yalnızca açıyorum; içinde işlem yapmıyorum.",
                )
            }

            val target = elementOf(action, observation)
            val risk = Risk.classify(action, target, pkg)

            // Her uygulamada ilk eylemden önce bir kez sor.
            if (acting && pkg != null && pkg != ownPackage && pkg !in approvedApps) {
                val app = observation.appLabel ?: pkg
                val decisionApp = askConsent(
                    "$app uygulamasında işlem yapayım mı?",
                    "Görev için $app içinde dokunma, yazma ve kaydırma yapacağım. Mesaj gönderme, arama, silme gibi adımlar için ayrıca sorarım.",
                    RiskLevel.Medium,
                )
                if (decisionApp != ConsentDecision.Approve) throw Stop(AgentState.Stopped, "İzin vermediğiniz için durdum. Hiçbir şey yapılmadı.")
                approvedApps += pkg
                checkStop()
            }
            if (risk == RiskLevel.High) {
                val what = target?.text?.ifBlank { null } ?: target?.hint ?: action.describeTr()
                val d = askConsent(
                    "\"$what\" adımını yapayım mı?",
                    thought.ifBlank { "Bu adım geri alınamayabilir (gönderme, arama, silme, ödeme gibi)." },
                    RiskLevel.High,
                )
                if (d != ConsentDecision.Approve) {
                    // Bu görevde bir alana yazı yazdıysak (ör. mesaj kutusu) onu da sil: ekranda gönderilmemiş metin kalmasın.
                    val typed = lastTyped
                    val cleared = typed != null && typed.second == pkg &&
                        runCatching { device.perform(Action.TypeText("", typed.first)).success }.getOrDefault(false)
                    throw Stop(
                        AgentState.Stopped,
                        "Onay verilmediği için durdum. Bu adım yapılmadı." + if (cleared) " Yazdığım metni de sildim." else "",
                    )
                }
                checkStop()
            }

            val step = ++steps[0]
            emit(AgentEvent.StateChanged(AgentState.Acting))
            emit(AgentEvent.StepStarted(StepInfo(step, action, thought.ifBlank { action.describeTr() }, risk)))
            val outcome = when (action) {
                is Action.OpenApp -> {
                    val opened = opener.open(action.app)
                    val own = device.ownPackageName
                    if (opened.success && own != null) {
                        // Telefon (ör. Xiaomi'de "arka planda açılır pencere" izni kapalıyken) açmayı sessizce
                        // engelleyebilir: ekranda hâlâ T-Agent varsa açılmamış sayılır.
                        // Açılış animasyonu sürebilir: en çok 3 sn, T-Agent ekrandan gidene kadar bekle.
                        var waited = 0L
                        var front = device.observe(includeScreenshot = false)?.packageName
                        while (front == own && waited < OPEN_WAIT_MS) {
                            delay(300)
                            waited += 300
                            front = device.observe(includeScreenshot = false)?.packageName
                        }
                        if (front == own) {
                            if (++failedOpens >= 2) throw Stop(AgentState.Failed, OPEN_BLOCKED_TR)
                            ActionOutcome(false, "Uygulama ekrana gelmedi.")
                        } else {
                            ActionOutcome(true, opened.detailTr)
                        }
                    } else {
                        ActionOutcome(opened.success, opened.detailTr)
                    }
                }
                is Action.Wait -> {
                    delay(action.ms.coerceIn(200, 5_000))
                    ActionOutcome(true)
                }
                is Action.Tap, is Action.LongPress -> device.perform(grounded(action, observation))
                else -> device.perform(action)
            }
            if (action is Action.OpenApp && outcome.success) lastOpened = action.app
            if (action is Action.TypeText && outcome.success && action.text.isNotEmpty()) lastTyped = action.elementId to pkg
            log("  adım $step: ${action::class.simpleName} → ${if (outcome.success) "oldu" else "olmadı: ${outcome.detailTr?.take(80)}"}")
            emit(AgentEvent.StepFinished(step, if (outcome.success) StepStatus.Succeeded else StepStatus.Failed))
            history += "${action.describeTr()} → " + if (outcome.success) "yapıldı" else "olmadı: ${outcome.detailTr ?: "bilinmeyen hata"}"
            delay(settleMs)
        }
        throw Stop(AgentState.Failed, "$maxTurns adımda bitiremedim; görevi durdurdum. Daha kısa bir görevle tekrar deneyin.")
    }

    /**
     * Ekran görüntüsü yalnızca gizlilik modu kapalıyken gönderilir (Ayarlar'daki söz). Kapalıyken de
     * öğe listesi zenginse görüntü atlanır: jeton ve süre tasarrufu.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun needsScreenshot(obs: ScreenObservation, cfg: RuntimeConfig): Boolean =
        !cfg.privacy && obs.elements.size < 40

    private fun elementOf(action: Action, obs: ScreenObservation): UiElement? {
        val id = when (action) {
            is Action.Tap -> action.elementId
            is Action.LongPress -> action.elementId
            is Action.TypeText -> action.elementId
            is Action.Scroll -> action.elementId
            else -> null
        }?.toIntOrNull() ?: return null
        return obs.elements.firstOrNull { it.id == id }
    }

    private data class Verdict(val verified: Boolean, val evidence: String, val missing: String)

    /** Öğe kimliği olmayan dokunuşta noktayı yerel modele sorar; model yoksa ya da bulamazsa planlayıcının noktası kalır. */
    private suspend fun grounded(action: Action, obs: ScreenObservation): Action {
        val (id, target) = when (action) {
            is Action.Tap -> action.elementId to action.target
            is Action.LongPress -> action.elementId to action.target
            else -> return action
        }
        if (id != null || target.isNullOrBlank()) return action
        val grounder = localGrounder() ?: return action
        val shot = obs.screenshotJpegB64 ?: device.observe(includeScreenshot = true)?.screenshotJpegB64 ?: return action
        val started = clock()
        val p = runCatching { grounder.locate(target, shot) }
            .onFailure { if (it is CancellationException) throw it; log("  yerel konumlandırıcı hatası: ${it.javaClass.simpleName}") }
            .getOrNull() ?: return action
        val (x, y) = p.first * obs.screenWidth to p.second * obs.screenHeight
        log("  yerel konumlandırıcı ${clock() - started} ms")
        return when (action) {
            is Action.Tap -> action.copy(x = x, y = y)
            is Action.LongPress -> action.copy(x = x, y = y)
            else -> action
        }
    }

    private suspend fun verify(goal: String, claim: String, cfg: RuntimeConfig): Verdict {
        val plain = device.observe(includeScreenshot = false) ?: return Verdict(false, "", "Ekran okunamadı.")
        val obs = if (needsScreenshot(plain, cfg)) device.observe(includeScreenshot = true) ?: plain else plain
        val raw = model.complete(
            cfg.verifierModel.ifBlank { cfg.plannerModel },
            listOf(
                ChatMessage("system", Prompts.VERIFIER_SYSTEM),
                ChatMessage("user", Prompts.verifierUser(goal, claim, Prompts.describeScreen(obs, cfg.privacy)), obs.screenshotJpegB64),
            ),
            maxTokens = 160,
        )
        return parseVerdict(raw)
    }

    private suspend fun FlowCollector<AgentEvent>.askConsent(question: String, detail: String, risk: RiskLevel): ConsentDecision {
        val id = "onay-${consentIds.incrementAndGet()}"
        val deferred = CompletableDeferred<ConsentDecision>()
        pending[id] = deferred
        emit(AgentEvent.StateChanged(AgentState.AwaitingConsent))
        emit(AgentEvent.ConsentRequested(ConsentRequest(id, question, detail, risk, (consentTimeoutMs / 1000).toInt())))
        val decision = try {
            withTimeout(consentTimeoutMs) { deferred.await() }
        } catch (_: TimeoutCancellationException) {
            ConsentDecision.Deny
        } finally {
            pending.remove(id)
        }
        emit(AgentEvent.ConsentResolved(id, decision))
        return decision
    }

    private fun checkStop() {
        if (killSwitch.isActive) throw Stop(AgentState.Stopped, "Görevi siz durdurdunuz.")
    }

    override fun stop(source: String) {
        killSwitch.trigger(source)
        pending.values.forEach { it.complete(ConsentDecision.Deny) }
    }

    override fun resolveConsent(id: String, decision: ConsentDecision): Boolean = pending[id]?.complete(decision) ?: false

    companion object {
        /** Uygulama açıldıktan sonra ekrana gelmesi için beklenecek en uzun süre. */
        const val OPEN_WAIT_MS = 3_000L

        /** Uygulama iki kez açılamadığında gösterilen neden ve çözüm. */
        const val OPEN_BLOCKED_TR = "Uygulama açılamadı: telefon, T-Agent'ın başka bir uygulamayı açmasını engelliyor olabilir. " +
            "Xiaomi/Redmi/POCO'da: Ayarlar > Uygulamalar > T-Agent > Diğer izinler > \"Arka planda çalışırken açılır pencereleri göster\" iznini açın."

        /** Görev başında hizmet hazır değilse beklenecek en uzun süre. */
        const val SERVICE_WAIT_MS = 5_000L

        /** `{"thought":"…","action":{…}}` ya da yalnızca eylem nesnesi. Sayı olarak gelen `element_id` dizgeye çevrilir. */
        fun parseDecision(raw: String): Pair<String, Action>? {
            for (obj in JsonExtract.objects(raw)) {
                val short = "a" in obj || "end" in obj || "fail" in obj ||
                    ("type" !in obj && "action" !in obj && SHORT_VERBS.any { it in obj })
                if (short) {
                    parseShort(obj)?.let { return it }
                    continue
                }
                val actionObj = (obj["action"] as? JsonObject) ?: obj.takeIf { "type" in it } ?: continue
                val thought = (obj["thought"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val fixed = JsonObject(
                    actionObj.mapValues { (k, v) ->
                        if (k == "element_id" && v is JsonPrimitive && !v.isString) JsonPrimitive(v.content) else v
                    },
                )
                val action = try {
                    AgentJson.decodeFromJsonElement(Action.serializer(), fixed)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    null
                } ?: continue
                return thought to action
            }
            return null
        }

        /** Kısa şema: {"a":[{"tap":7}],"msg":"…"} · {"a":[],"end":true,"msg":"özet"} · {"a":[],"fail":"neden"}. */
        private fun parseShort(obj: JsonObject): Pair<String, Action>? {
            fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
            fun JsonObject.id(k: String) = (this[k] as? JsonPrimitive)?.content
            val msg = obj.str("msg").orEmpty()
            obj.str("fail")?.let { return msg to Action.Fail(it) }
            val first = ((obj["a"] as? JsonArray)?.firstOrNull() as? JsonObject)
                ?: obj.takeIf { o -> SHORT_VERBS.any { it in o } }
            if (first == null) {
                val end = (obj["end"] as? JsonPrimitive)?.booleanOrNull == true
                return if (end) msg to Action.Done(msg) else null
            }
            val target = first.str("target")
            fun point(k: String): Pair<Double, Double>? = (first[k] as? JsonObject)?.let { p ->
                val x = (p["x"] as? JsonPrimitive)?.doubleOrNull
                val y = (p["y"] as? JsonPrimitive)?.doubleOrNull
                if (x != null && y != null) x to y else null
            }
            val action: Action = when {
                "tap" in first -> point("tap")?.let { Action.Tap(x = it.first, y = it.second, target = target) }
                    ?: Action.Tap(elementId = first.id("tap"))
                "long" in first -> point("long")?.let { Action.LongPress(x = it.first, y = it.second, target = target) }
                    ?: Action.LongPress(elementId = first.id("long"))
                "type" in first -> Action.TypeText(first.str("type") ?: return null, first.id("in"))
                "scroll" in first -> Action.Scroll(
                    when (first.str("scroll")) {
                        "up" -> ScrollDirection.Up
                        "left" -> ScrollDirection.Left
                        "right" -> ScrollDirection.Right
                        else -> ScrollDirection.Down
                    },
                    first.id("at"),
                )
                "back" in first -> Action.Back
                "home" in first -> Action.Home
                "open" in first -> Action.OpenApp(first.str("open") ?: return null)
                "wait" in first -> Action.Wait((first["wait"] as? JsonPrimitive)?.longOrNull ?: 1500L)
                else -> return null
            }
            return msg to action
        }

        private val SHORT_VERBS = listOf("tap", "long", "type", "scroll", "back", "home", "open", "wait")

        private fun parseVerdict(raw: String): Verdict {
            val obj = JsonExtract.objects(raw).firstOrNull { "verified" in it }
                ?: return Verdict(false, "", "Doğrulayıcının yanıtı anlaşılamadı.")
            fun str(k: String) = (obj[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val verified = (obj["verified"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.content == "true") } ?: false
            return Verdict(verified, str("evidence"), str("missing"))
        }
    }
}
