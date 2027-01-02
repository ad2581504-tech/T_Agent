package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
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
import tr.tubitak.tagent.core.safety.Redaction
import tr.tubitak.tagent.core.safety.SensitiveApps
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Görev kaydına yazılacak metin: tırnak içindeki adlar/yazılar ve iki noktadan sonraki listeler çıkarılır. */
internal fun logSafe(s: String): String =
    Redaction.mask(s.replace(Regex("[\"“][^\"”]*[\"”]"), "\"…\"").replace(Regex(": .*"), "…")).take(120)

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
    /** (görev, yapay zekânın çevirdiği hazır komut) → komutun akışı; komut kurallara uymuyorsa `null`. */
    private val ready: (String, String) -> Flow<AgentEvent>? = { _, _ -> null },
) : AgentSession {

    private val pending = ConcurrentHashMap<String, CompletableDeferred<ConsentDecision>>()
    private val consentIds = AtomicInteger(0)

    /** Aynı yanıttaki sonraki adım ve model karar verirken dokunacağı öğe. */
    private class Planned(private val action: Action, private val element: UiElement, private val packageName: String?) {
        /** Öğe [now] ekranında tek ve aynıysa eylem yeni numarasıyla; değilse `null`. */
        fun on(now: ScreenObservation): Action? {
            if (now.packageName != packageName) return null
            val same = now.elements.filter {
                it.role == element.role && it.viewId == element.viewId && it.editable == element.editable &&
                    (element.editable || it.text == element.text && it.hint == element.hint)
            }
            val e = same.singleOrNull()
                // İç içe iki öğe aynı ad ve sınırda olabilir: ikisi de aynı hedeftir.
                ?: same.firstOrNull { it.left == element.left && it.top == element.top && it.right == element.right && it.bottom == element.bottom }
                ?: return null
            val id = e.id.toString()
            return when (action) {
                is Action.TypeText -> action.copy(elementId = id)
                is Action.LongPress -> action.copy(elementId = id)
                is Action.Scroll -> action.copy(elementId = id)
                else -> Action.Tap(elementId = id)
            }
        }
    }

    private class Stop(val state: AgentState, val summary: String, val fromModel: Boolean = false) : Exception(summary)

    override fun start(goal: String): Flow<AgentEvent> = flow {
        killSwitch.reset()
        val started = clock()
        val steps = IntArray(1)
        log("görev başladı (${goal.length} harf)")
        try {
            loop(goal, started, steps)
            log("görev bitti: tamamlandı")
        } catch (s: Stop) {
            log("görev bitti: ${s.state} · ${if (s.fromModel) "yapay zekâ yapılamaz dedi" else logSafe(s.summary)}")
            emit(AgentEvent.StateChanged(s.state))
            emit(AgentEvent.Finished(s.state, TaskResult(false, Redaction.restore(s.summary), null, steps[0], clock() - started)))
        } catch (e: ModelException) {
            log("yapay zekâ hatası: ${e.messageTr.take(120)}")
            emit(AgentEvent.StateChanged(AgentState.Failed))
            emit(AgentEvent.Finished(AgentState.Failed, TaskResult(false, e.messageTr, null, steps[0], clock() - started)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) { // Error da: sınıf yüklenemezse görev "düşünüyorum"da asılı kalmasın.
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
        val tried = HashMap<String, Int>() // (ekran, eylem) → kaç kez
        val doneHere = HashMap<String, MutableSet<String>>() // ekran → orada yapılmış dokunma ve kaydırmalar
        val queue = ArrayDeque<Planned>()
        var queuedThought = ""
        var typed = false
        var typeReminder = false
        var turn = 0
        var lastOpened: String? = null
        var openedPackage: String? = null // lastOpened açılınca önde görülen uygulama
        var lastTyped: Pair<String, String?>? = null // (yazılan metin, uygulama)
        var unknownScreens = 0
        /** Tarayıcıda en son okunan alan adı: sayfa kaydırılınca adres çubuğu gizlenir, site değişmez. */
        var site: Pair<String, String>? = null
        var unreadable = 0
        var blank = 0
        var idleReminder = false
        var toggled: UiElement? = null // son dokunulan anahtar, dokunmadan önceki durumuyla

        while (true) {
            checkStop()
            if (queue.isEmpty()) {
                if (++turn > maxTurns) break
                emit(AgentEvent.StateChanged(AgentState.Planning))
            }
            var obs = device.observe(includeScreenshot = false)
                ?: throw Stop(AgentState.Failed, "Ekran okunamadı. Erişilebilirlik hizmeti kapanmış olabilir.")
            // Uygulama yeni açıldıysa ekranı bir an boş görünebilir: biraz bekleyip yeniden oku.
            var emptyRetries = 0
            while ((obs.elements.isEmpty() || obs.packageName == null) && obs.packageName != ownPackage && emptyRetries < 3) {
                delay(700)
                checkStop()
                obs = device.observe(includeScreenshot = false) ?: break
                emptyRetries++
            }
            if (lastOpened != null && openedPackage == null && obs.packageName != ownPackage) openedPackage = obs.packageName
            log("tur $turn: önde ${obs.packageName ?: "?"} · ${obs.elements.size} öğe")
            // Android izin ve güvenlik sayfalarını yardımcı uygulamalara kapatır: beklemekle açılmaz.
            unreadable = if (obs.packageName == null && obs.elements.isEmpty()) unreadable + 1 else 0
            if (unreadable >= 3) {
                throw Stop(
                    AgentState.Failed,
                    "Açılan sayfayı okuyamıyorum. Android, izin ve güvenlik sayfalarını başka uygulamalara kapatıyor; ekrandaki son adımı sizin yapmanız gerekiyor.",
                )
            }
            // Açılan sayfa boş okunuyor (ör. Google yardım sayfası): model beklemeyi seçip takılıyordu. Bir kez beklenir, sonra geri dönülür.
            blank = if (obs.packageName != null && obs.packageName != ownPackage && obs.elements.isEmpty()) blank + 1 else 0
            if (blank >= 2) {
                blank = 0
                queue.clear()
                log("  ekran boş kaldı, geri dönüldü")
                device.perform(Action.Back)
                delay(settleMs)
                history += "Açılan sayfa okunamadı, geri dönüldü"
                note = "Az önceki sayfa okunamıyordu, geri döndüm. Oraya yeniden girme; başka bir yol seç."
                continue
            }
            // Anahtara dokunduktan sonra durumunu bilmeyen model aynı anahtarı açıp kapatıyordu.
            toggled?.let { before ->
                val after = obs.elements.firstOrNull { it.role == before.role && it.viewId == before.viewId && it.text == before.text && it.hint == before.hint }
                if (after?.checked != null && history.isNotEmpty()) {
                    history[history.lastIndex] += if (after.checked == before.checked) " (durumu değişmedi)" else " (şimdi ${if (after.checked) "açık" else "kapalı"})"
                }
            }
            toggled = null
            val observation: ScreenObservation
            val thought: String
            val action: Action
            if (queue.isNotEmpty()) {
                // Aynı yanıtın sıradaki adımı: öğe güncel ekranda yeniden bulunur, bulunamazsa kalan adımlar bırakılır.
                val next = queue.removeFirst().on(obs)
                if (next == null) {
                    log("  ekran değişti, kalan ${queue.size + 1} adım yeniden planlanacak")
                    queue.clear()
                    continue
                }
                observation = obs
                thought = queuedThought
                action = next
            } else {
                val withImage = needsScreenshot(obs, cfg)
                observation = if (withImage) device.observe(includeScreenshot = true) ?: obs else obs
                val screen = Prompts.describeScreen(observation, cfg.privacy, ownPackage)
                // Menüye girip geri dönen model aynı menüyü yeniden seçiyordu: uyarı, dönülen ekranda verilmeli.
                doneHere[screenKey(obs)]?.let {
                    note = listOfNotNull(note, "Bu ekranda şunları zaten yaptın ve yine buradasın: ${it.joinToString("; ")}. Görev bitmediyse başka bir öğe seç.").joinToString(" ")
                }

                val askedAt = clock()
                val raw = ask(
                    cfg.plannerModel,
                    listOf(
                        ChatMessage("system", Prompts.PLANNER_SYSTEM),
                        ChatMessage("user", Prompts.plannerUser(goal, history, screen, note), observation.screenshotJpegB64),
                    ),
                    // Kısa şema: 256 jeton yeter; yanıt bozuk geldiyse (uzun yazı yarıda kaldıysa) 600.
                    maxTokens = if (parseFailures > 0) 600 else 256,
                )
                checkStop()
                note = null
                val decision = parseDecision(raw)
                log("  yapay zekâ ${(clock() - askedAt) / 1000} sn: ${decision?.second?.joinToString("+") { it::class.simpleName.orEmpty() } ?: "anlaşılamadı"}")
                if (decision == null) {
                    parseFailures++
                    if (parseFailures >= 3) throw Stop(AgentState.Failed, "Yapay zekânın yanıtı üç kez anlaşılamadı; görevi durdurdum.")
                    note = "Önceki yanıtın JSON olarak çözülemedi. Yalnızca {\"a\":[{...}],\"msg\":\"...\"} biçiminde yanıt ver."
                    continue
                }
                parseFailures = 0
                thought = decision.first
                action = decision.second.first()
                queuedThought = thought
                queue += plan(decision.second.drop(1), observation)
            }

            when (action) {
                is Action.Done -> {
                    // Yazma görevinde hiçbir şey yazılmadıysa ekrandaki eski yazı "sonuç" sanılmasın (bir kez hatırlatılır).
                    if (!typed && !typeReminder && asksToWrite(goal)) {
                        typeReminder = true
                        log("  yazmadan bitti dendi, hatırlatıldı")
                        history += "Bitti dendi ama bu görevde henüz hiçbir şey yazılmadı"
                        note = "Bu görevde henüz hiçbir şey yazmadın. Ekrandaki yazı eskiden kalmış olabilir; istenen metni type ile yaz."
                        continue
                    }
                    // Hiçbir adım atmadan "bitti": ekran görevden önceki hâlinde. Bir kez sorulur.
                    if (steps[0] == 0 && !idleReminder) {
                        idleReminder = true
                        log("  adım atmadan bitti dendi, hatırlatıldı")
                        history += "Bitti dendi ama bu görevde henüz hiçbir adım atılmadı"
                        note = "Bu görevde henüz hiçbir şey yapmadın. Gereken eylemi yap; istenen zaten ekrandaysa neyin göründüğünü yazıp yeniden bitir."
                        continue
                    }
                    emit(AgentEvent.StateChanged(AgentState.Verifying))
                    delay(settleMs)
                    checkStop()
                    val verdict = verify(goal, action.summary, history, cfg)
                    checkStop()
                    if (verdict.verified) {
                        emit(AgentEvent.StateChanged(AgentState.Done))
                        emit(
                            AgentEvent.Finished(
                                AgentState.Done,
                                // Model numarayı görmez, etiketini yazar; kullanıcı kendi telefonundaki gerçek değeri görür.
                                TaskResult(true, Redaction.restore(action.summary).ifBlank { "Görev tamamlandı." }, Redaction.restore(verdict.evidence).ifBlank { null }, steps[0], clock() - started),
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
                is Action.Fail -> throw Stop(AgentState.Failed, action.reason.ifBlank { "Bu görevi yapamadım." }, fromModel = true)
                is Action.SystemCommand -> {
                    val flow = if (action.command == READY && steps[0] == 0) ready(goal, Redaction.restore(action.labelTr)) else null
                    log("  hazır komut önerisi: ${if (flow != null) "uygulanıyor" else if (FastPath.match(Redaction.restore(action.labelTr)) == null) "komut tanınmadı" else "cümleyle uyuşmuyor"}")
                    if (flow != null) {
                        emitAll(flow)
                        return
                    }
                    queue.clear()
                    if (action.command == READY) {
                        note = "Bu görev hazır komuta uymadı; hazir kullanma, işi ekrandan kendin yap."
                        continue
                    }
                    note = "system_command kullanılamaz; listedeki eylemlerden birini seç."
                    continue
                }
                else -> Unit
            }

            // Aynı eylem aynı ekranda yeniden seçiliyorsa (arada başka ekranlara gidip dönülse de) ilerlenemiyor demektir.
            val actionKey = "${screenKey(obs)}|$action"
            val repeats = tried.merge(actionKey, 1, Int::plus)!! - 1
            // Bekleme, yavaş açılan ekranda doğrudur: daha uzun süre izin verilir.
            if (repeats >= if (action is Action.Wait) 6 else 3) {
                throw Stop(
                    AgentState.Failed,
                    "Aynı adımı (${action.tellTr(elementOf(action, observation), false)}) tekrar tekrar denedim ama ilerleyemedim; görevi durdurdum. " +
                        "Daha kısa bir görevle tekrar deneyin veya bu adımı kendiniz yapın.",
                )
            }
            if (repeats >= 1 && action !is Action.Wait) {
                note = "Bu eylemi bu ekranda ${repeats + 1} kez yaptın, işe yaramadı. Tekrarlama; ekrandaki öğelerden farklı bir yol seç."
                queue.clear()
            }

            // Uygulama zaten açıksa yeniden açmaya çalışma: modele ekranda olduğunu söyle.
            if (action is Action.OpenApp && lastOpened.equals(action.app, ignoreCase = true) &&
                obs.packageName != null && obs.packageName == openedPackage
            ) {
                log("  ${action.app} zaten açık, yeniden açılmadı")
                history += "${action.app} zaten açık (önde: ${obs.appLabel ?: obs.packageName}) → tekrar açmaya gerek yok"
                note = "${action.app} zaten açık ve ekranda (önde: ${obs.appLabel ?: obs.packageName}). " +
                    "open_app kullanma; ekrandaki öğelerden birine dokunarak devam et."
                if (repeats >= 2) throw Stop(AgentState.Failed, "Uygulama açıldı ama içinde ilerleyemedim. Lütfen görevi daha ayrıntılı yazın.")
                continue
            }

            // Banka ve izin denetimi uygulamanın adına bakar: adı okunamayan ekranda hiçbir şeye dokunulmaz.
            val acting = action !is Action.OpenApp && action !is Action.Back && action !is Action.Home && action !is Action.Wait
            if (acting && observation.packageName == null) {
                if (++unknownScreens >= 3) throw Stop(AgentState.Failed, "Ekranda hangi uygulamanın açık olduğunu okuyamadım; güvenliğiniz için bir şeye dokunmadım.")
                queue.clear()
                note = "Öndeki uygulama okunamadı, eylem yapılmadı. Gereken uygulamayı open ile aç."
                continue
            }

            // Güvenlik: banka/ödeme uygulamasında yalnızca açma, geri ve ana ekran serbest.
            val pkg = observation.packageName
            if (acting && pkg != null && pkg != ownPackage && (SensitiveApps.isSensitive(pkg) ||
                    !WebGuard.isBrowser(pkg) && SensitiveApps.looksLikeMoneyScreen(observation.elements.filter { it.clickable }.map { it.text }))) {
                throw Stop(
                    AgentState.Stopped,
                    "${observation.appLabel ?: "Bu uygulama"} bir banka veya ödeme uygulaması. Güvenliğiniz için bu sürümde yalnızca açıyorum; içinde işlem yapmıyorum.",
                )
            }

            val address = WebGuard.host(observation)
            if (pkg != null && address != null) site = pkg to address
            // Adres çubuğu serbesttir: kullanıcı açık kalmış bir banka sayfasından başka bir siteye gidebilsin.
            val bank = site?.takeIf { it.first == pkg && WebGuard.isSensitive(it.second) }
            if (acting && bank != null && !WebGuard.isAddressBar(elementOf(action, observation))) {
                throw Stop(
                    AgentState.Stopped,
                    "${bank.second} bir banka veya ödeme sitesi. Güvenliğiniz için bu sürümde bu sitede işlem yapmıyorum; sayfa açık, siz devam edebilirsiniz.",
                )
            }

            // Model kişisel bilgiyi yalnızca etiketiyle bilir: gerçeği burada, telefonda yerine konur.
            val typing = (action as? Action.TypeText)?.let { if (cfg.privacy) Redaction.restore(it.text) else it.text }
            if (typing != null && Redaction.hasTag(typing)) {
                queue.clear()
                note = "Bu yazıda gizli bir bilgi var ([MASKELİ…]); telefon onu yazmaz. Bilgiyi kullanıcı kendisi yazmalı."
                history += "Yazma yapılmadı: gizli bilgi içeriyor"
                continue
            }
            // Yedek model bazen istemdeki örneği ({"type":"metin"}) olduğu gibi yazıyordu.
            if (typing in EXAMPLE_TEXTS && !goal.contains(typing!!, ignoreCase = true)) {
                queue.clear()
                note = "\"$typing\" istemdeki örnektir. Alana yazılacak gerçek yazıyı type içine koy."
                history += "Yazma yapılmadı: örnek yazı verildi"
                continue
            }
            val target = elementOf(action, observation)
            val point = pointOf(action, observation)
            val risk = Risk.classify(action, target, pkg, listOfNotNull(action.targetName(), point?.text, point?.hint).joinToString(" ").trim())
            var asked = false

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
                asked = true
                checkStop()
            }
            if (risk == RiskLevel.High) {
                val what = (action as? Action.TypeText)?.let { "Yaz ve gönder: ${typing.orEmpty().take(80)}" } ?: target?.label() ?: action.targetName() ?: point?.label() ?: action.describeTr()
                val d = askConsent(
                    "\"$what\" adımını yapayım mı?",
                    thought.ifBlank { "Bu adım geri alınamayabilir (gönderme, arama, silme, ödeme gibi)." } +
                        titleOf(observation).singleOrNull()?.let { "\nEkranda: ${it.take(60)}" }.orEmpty(),
                    RiskLevel.High,
                )
                if (d != ConsentDecision.Approve) {
                    // Bu görevde bir alana yazı yazdıysak (ör. mesaj kutusu) onu da sil: ekranda gönderilmemiş metin kalmasın.
                    val mine = lastTyped
                    val now = device.observe(includeScreenshot = false)?.takeIf { mine != null && it.packageName == pkg && pkg == mine.second }
                    val field = now?.elements?.firstOrNull { it.editable && MessageText.contains(it.text, mine!!.first) }
                    val cleared = field != null && runCatching { device.perform(Action.TypeText("", field.id.toString())).success }.getOrDefault(false)
                    throw Stop(
                        AgentState.Stopped,
                        "Onay verilmediği için durdum. Bu adım yapılmadı." + if (cleared) " Yazdığım metni de sildim." else "",
                    )
                }
                asked = true
                checkStop()
            }

            // Model düşünürken ya da onay beklenirken ekran değişmiş olabilir: eylem ancak aynı uygulamada, aynı öğe hâlâ oradaysa yapılır.
            val ready = if (acting) stillValid(action, target, point, observation, asked, sending = risk == RiskLevel.High) else action
            if (ready == null) {
                log("  ekran değişti, ${action::class.simpleName} yapılmadı")
                queue.clear()
                note = "Sen karar verirken ekran değişti, son eylem yapılmadı. Yeni ekrana göre karar ver."
                continue
            }

            val step = ++steps[0]
            emit(AgentEvent.StateChanged(AgentState.Acting))
            emit(AgentEvent.StepStarted(StepInfo(step, action, thought.ifBlank { action.tellTr(target, false) }, risk)))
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
                is Action.Tap, is Action.LongPress -> device.perform(grounded(ready, observation))
                is Action.TypeText -> device.perform((ready as Action.TypeText).copy(text = typing.orEmpty()))
                else -> device.perform(ready)
            }
            if (action is Action.OpenApp && outcome.success) {
                lastOpened = action.app
                openedPackage = null
            }
            // Ara tuşuna basılamadıysa da yazı alana yazılmış olabilir.
            if (action is Action.TypeText && (outcome.success || action.submit) && action.text.isNotEmpty()) {
                lastTyped = typing.orEmpty() to pkg
                typed = true
            }
            if (!outcome.success) queue.clear()
            if (action is Action.Tap || action is Action.Scroll) doneHere.getOrPut(screenKey(obs)) { linkedSetOf() } += action.tellTr(target, cfg.privacy)
            log("  adım $step: ${action::class.simpleName} → ${if (outcome.success) "oldu" else "olmadı: ${outcome.detailTr?.let(::logSafe)}"}")
            emit(AgentEvent.StepFinished(step, if (outcome.success) StepStatus.Succeeded else StepStatus.Failed))
            history += "${action.tellTr(target, cfg.privacy)} → " + if (outcome.success) "yapıldı" else "olmadı: ${(outcome.detailTr ?: "bilinmeyen hata").let { if (cfg.privacy) Redaction.mask(it) else it }}"
            toggled = target?.takeIf { action is Action.Tap && outcome.success && it.checked != null }
            settle(observation)
        }
        throw Stop(AgentState.Failed, "$maxTurns adımda bitiremedim; görevi durdurdum. Daha kısa bir görevle tekrar deneyin.")
    }

    private fun screenKey(s: ScreenObservation) = "${s.packageName}|${s.elements.joinToString("|") { "${it.text}${it.checked ?: ""}" }.hashCode()}"

    /**
     * Eylemden sonra ekranın oturmasını bekler: ekran değişip iki okumada aynı kaldıysa hemen, hiç değişmediyse
     * [settleMs] sonra, hareketliyse en geç [SETTLE_MAX_MS] sonra devam edilir.
     */
    private suspend fun settle(before: ScreenObservation) {
        if (settleMs <= 0) return
        delay(SETTLE_STEP_MS)
        var waited = SETTLE_STEP_MS
        var last: ScreenObservation? = null
        while (waited < SETTLE_MAX_MS) {
            checkStop()
            val now = device.observe(includeScreenshot = false)
            val changed = now != null && !now.sameAs(before)
            if (now != null && now.elements.isNotEmpty() && now.sameAs(last) && (changed || waited >= settleMs)) return
            last = now
            delay(SETTLE_STEP_MS)
            waited += SETTLE_STEP_MS
        }
    }

    private fun ScreenObservation.sameAs(other: ScreenObservation?) = packageName == other?.packageName && elements == other?.elements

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

    /** Koordinatla dokunmada o noktadaki en küçük adlı öğe. */
    private fun pointOf(action: Action, obs: ScreenObservation): UiElement? {
        val (id, x, y) = when (action) {
            is Action.Tap -> Triple(action.elementId, action.x, action.y)
            is Action.LongPress -> Triple(action.elementId, action.x, action.y)
            else -> return null
        }
        if (id != null || x == null || y == null) return null
        return obs.elements.filter { x.toInt() in it.left..it.right && y.toInt() in it.top..it.bottom && it.label() != null }
            .minByOrNull { (it.right - it.left).toLong() * (it.bottom - it.top) }
    }

    /**
     * [action] hâlâ yapılabilir mi: önde aynı uygulama var ve dokunulacak öğe yerinde. Öğe numarası güncellenmiş eylem ya da `null`.
     * [asked]: onay T-Agent ekranından verildiyse uygulamanın yeniden öne gelmesi kısa süre beklenir.
     */
    private suspend fun stillValid(action: Action, target: UiElement?, point: UiElement?, before: ScreenObservation, asked: Boolean, sending: Boolean): Action? {
        var now = device.observe(includeScreenshot = false)
        var waited = 0L
        while (asked && now?.packageName != before.packageName && waited < OPEN_WAIT_MS) {
            delay(300)
            waited += 300
            checkStop()
            now = device.observe(includeScreenshot = false)
        }
        if (now == null || now.packageName != before.packageName) return null
        // Gönderme gibi adımda aynı uygulama yetmez: aynı sohbet ve onaylanan metin de yerinde olmalı.
        if (sending && !(titleOf(before).all { it in titleOf(now, all = true) } && filled(before) == filled(now))) return null
        if (target != null) return Planned(action, target, before.packageName).on(now)
        return action.takeIf { pointOf(action, now)?.label() == point?.label() }
    }

    /** Ekranın başlığı (sohbette kişinin adı): üst bölümdeki ilk düz yazı; yoksa oradaki tüm adlar. */
    private fun titleOf(s: ScreenObservation, all: Boolean = false): List<String> {
        val top = s.elements.filter { !it.editable && (it.top + it.bottom) / 2 <= s.screenHeight * 0.2 && it.label() != null }
        return (top.firstOrNull { it.role == "Metin" }?.takeIf { !all }?.let(::listOf) ?: top).mapNotNull { it.label() }
    }

    private fun filled(s: ScreenObservation) = s.elements.filter { it.editable && it.text.isNotBlank() }.map { it.text }

    /** Model çağrısı; Durdur'a basılınca yanıt beklenmeden bırakılır. */
    private suspend fun ask(modelName: String, messages: List<ChatMessage>, maxTokens: Int): String = coroutineScope {
        val call = async { model.complete(modelName, messages, maxTokens = maxTokens) }
        while (!call.isCompleted) {
            if (killSwitch.isActive) {
                call.cancel()
                checkStop()
            }
            withTimeoutOrNull(100) { call.join() }
        }
        call.await()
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

    private suspend fun verify(goal: String, claim: String, history: List<String>, cfg: RuntimeConfig): Verdict {
        val plain = device.observe(includeScreenshot = false) ?: return Verdict(false, "", "Ekran okunamadı.")
        val obs = if (needsScreenshot(plain, cfg)) device.observe(includeScreenshot = true) ?: plain else plain
        log("  son kontrol: ekran okundu")
        val raw = ask(
            cfg.verifierModel.ifBlank { cfg.plannerModel },
            listOf(
                ChatMessage("system", Prompts.VERIFIER_SYSTEM),
                ChatMessage("user", Prompts.verifierUser(goal, claim, history, Prompts.describeScreen(obs, cfg.privacy, ownPackage)), obs.screenshotJpegB64),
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
        // Onay T-Agent ekranından verildiyse ekran bu durumu görünce uygulamayı yeniden öne getirir.
        if (decision == ConsentDecision.Approve) emit(AgentEvent.StateChanged(AgentState.Acting))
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
        /** İstemdeki örnek yazılar (Prompts: {"type":"metin","in":ID}). */
        private val EXAMPLE_TEXTS = setOf("metin", "type")

        /** Uygulama açıldıktan sonra ekrana gelmesi için beklenecek en uzun süre. */
        const val OPEN_WAIT_MS = 3_000L

        /** Uygulama iki kez açılamadığında gösterilen neden ve çözüm. */
        const val OPEN_BLOCKED_TR = "Uygulama açılamadı: telefon, T-Agent'ın başka bir uygulamayı açmasını engelliyor olabilir. " +
            "Xiaomi/Redmi/POCO'da: Ayarlar > Uygulamalar > T-Agent > Diğer izinler > \"Arka planda çalışırken açılır pencereleri göster\" iznini açın."

        /** Görev başında hizmet hazır değilse beklenecek en uzun süre. */
        const val SERVICE_WAIT_MS = 5_000L

        private const val SETTLE_STEP_MS = 200L
        private const val SETTLE_MAX_MS = 1_600L

        /** Modelin görevi hazır komuta çevirdiği eylem (bkz. [ReadyRewrite]). */
        private const val READY = "hazir"

        /** Bir yanıttan en çok bu kadar adım alınır. */
        private const val MAX_STEPS = 6

        /** "… yaz", "… yazar mısın": görev bir metin yazmayı istiyor. "Üzerinde süt yazan not" istemiyor. */
        private val WRITE = Regex("(?:^|\\s)yaz(?:ın|ınız|ar mısın|ar mısınız|ıver)?\\s*[.!?]*\\s*$", RegexOption.IGNORE_CASE)

        internal fun asksToWrite(goal: String) = WRITE.containsMatchIn(goal)

        /** Sıradaki adımlar: yalnızca numarası bu ekranda olan dokunma ve yazmalar; ilk uymayanda kesilir. */
        private fun plan(actions: List<Action>, obs: ScreenObservation): List<Planned> = actions.map { a ->
            val id = (a as? Action.Tap)?.elementId ?: (a as? Action.TypeText)?.elementId
            obs.elements.firstOrNull { it.id == id?.toIntOrNull() }?.let { Planned(a, it, obs.packageName) }
        }.takeWhile { it != null }.filterNotNull()

        private fun Action.targetName(): String? = when (this) {
            is Action.Tap -> target
            is Action.LongPress -> target
            else -> null
        }?.ifBlank { null }

        private fun UiElement.label(): String? = text.ifBlank { null } ?: hint?.ifBlank { null }

        /** Adım özeti, dokunulan öğenin adıyla: model (ve kullanıcı) "12 numaralı öğe"nin ne olduğunu bilsin. */
        private fun Action.tellTr(target: UiElement?, mask: Boolean): String {
            val name = target?.label()?.replace('\n', ' ')?.take(40)?.let { if (mask) Redaction.mask(it) else it } ?: return describeTr()
            return when (this) {
                is Action.Tap -> "\"$name\" öğesine dokunuyorum"
                is Action.LongPress -> "\"$name\" öğesine uzun basıyorum"
                else -> describeTr()
            }
        }

        /**
         * `{"thought":"…","action":{…}}` ya da yalnızca eylem nesnesi. Sayı olarak gelen `element_id` dizgeye çevrilir.
         * Kısa şemada birden çok adım olabilir; liste hiçbir zaman boş değildir.
         */
        fun parseDecision(raw: String): Pair<String, List<Action>>? {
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
                return thought to listOf(action)
            }
            return null
        }

        /** Kısa şema: {"a":[{"tap":7}],"msg":"…"} · {"a":[],"end":true,"msg":"özet"} · {"a":[],"fail":"neden"}. */
        private fun parseShort(obj: JsonObject): Pair<String, List<Action>>? {
            val msg = obj.str("msg").orEmpty()
            val items = (obj["a"] as? JsonArray)?.take(MAX_STEPS)?.ifEmpty { null } ?: listOf(obj).filter { o -> SHORT_VERBS.any { it in o } }
            // "fail": false ya da "" vazgeçmek değildir; eylem varsa eylem geçerlidir.
            val fail = obj.str("fail")?.trim().orEmpty()
            if (items.isEmpty() && fail.isNotEmpty() && fail != "false") return msg to listOf(Action.Fail(if (fail == "true") msg else fail))
            if (items.isEmpty()) {
                val end = (obj["end"] as? JsonPrimitive)?.booleanOrNull == true
                return if (end) msg to listOf(Action.Done(msg)) else null
            }
            val actions = items.map { (it as? JsonObject)?.let(::parseStep) }.takeWhile { it != null }.filterNotNull()
            return if (actions.isEmpty()) null else msg to actions
        }

        private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.id(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

        private fun parseStep(first: JsonObject): Action? {
            val target = first.str("target")
            fun point(k: String): Pair<Double, Double>? = (first[k] as? JsonObject)?.let { p ->
                val x = (p["x"] as? JsonPrimitive)?.doubleOrNull
                val y = (p["y"] as? JsonPrimitive)?.doubleOrNull
                if (x != null && y != null) x to y else null
            }
            return when {
                "tap" in first -> point("tap")?.let { Action.Tap(x = it.first, y = it.second, target = target) }
                    ?: Action.Tap(elementId = first.id("tap"))
                "long" in first -> point("long")?.let { Action.LongPress(x = it.first, y = it.second, target = target) }
                    ?: Action.LongPress(elementId = first.id("long"))
                "type" in first -> Action.TypeText(first.str("type") ?: return null, first.id("in"), submit = (first["enter"] as? JsonPrimitive)?.contentOrNull in setOf("1", "true"))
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
                READY in first -> Action.SystemCommand(READY, first.str(READY) ?: return null)
                "wait" in first -> Action.Wait((first["wait"] as? JsonPrimitive)?.longOrNull ?: 1500L)
                else -> null
            }
        }

        private val SHORT_VERBS = listOf("tap", "long", "type", "scroll", "back", "home", "open", "wait", "hazir")

        private fun parseVerdict(raw: String): Verdict {
            val obj = JsonExtract.objects(raw).firstOrNull { "verified" in it }
                ?: return Verdict(false, "", "Doğrulayıcının yanıtı anlaşılamadı.")
            fun str(k: String) = (obj[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val verified = (obj["verified"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.content == "true") } ?: false
            return Verdict(verified, str("evidence"), str("missing"))
        }
    }
}
