package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Bir yapay zekâ servisi: istemci, model adı ve anahtarı var mı. */
data class ModelRoute(
    val name: String,
    val model: ChatModel,
    /** Kullanılacak model adı; `null` ise ajanın istediği model (NVIDIA planlayıcı/doğrulayıcı) kullanılır. */
    val modelOverride: String?,
    val hasKey: Boolean,
)

/**
 * Ana servis + yedek (Windows `FailoverProvider` karşılığı). Ana servis hata verirse hemen, [hedgeMs] içinde
 * yanıt vermezse onu beklemeyi bırakmadan yedek de sorulur; ilk gelen yanıt kullanılır, diğeri iptal edilir.
 * Kullanıcı hiçbir zaman [deadlineMs]'den uzun beklemez. Hepsi başarısızsa ana servisin hatası döner.
 */
class ProviderRouter(
    /** Yedek model görevleri daha sık yarım bıraktı (Windows ölçümü): yalnızca ana servis gerçekten geciktiğinde sorulur. */
    private val hedgeMs: Long = 12_000,
    private val deadlineMs: Long = 45_000,
    private val log: (String) -> Unit = {},
    private val routes: suspend () -> List<ModelRoute>,
) : ChatModel {

    override suspend fun complete(model: String, messages: List<ChatMessage>, maxTokens: Int): String {
        val usable = routes().filter { it.hasKey }
        if (usable.isEmpty()) {
            throw ModelException("Bu kurulumda yapay zekâ anahtarı yok. Uygulamanın güncel sürümünü indirin.")
        }
        return withTimeoutOrNull(deadlineMs) { race(usable) { it.model.complete(it.modelOverride ?: model, messages, maxTokens) } }
            ?: throw ModelException("Yapay zekâ ${deadlineMs / 1000} saniyedir yanıt vermiyor. İnterneti kontrol edip tekrar deneyin.", retryable = true)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun race(usable: List<ModelRoute>, ask: suspend (ModelRoute) -> String): String = coroutineScope {
        val answers = Channel<Pair<Int, Result<String>>>(Channel.UNLIMITED)
        val errors = arrayOfNulls<ModelException>(usable.size)
        var started = 0
        fun startNext() {
            val i = started++
            launch {
                val result = try {
                    Result.success(ask(usable[i]))
                } catch (e: ModelException) {
                    Result.failure(e)
                }
                answers.send(i to result)
            }
        }
        startNext()
        while (true) {
            val (i, result) = select<Pair<Int, Result<String>>?> {
                answers.onReceive { it }
                if (started < usable.size) onTimeout(hedgeMs) { null }
            } ?: run {
                log("  ${usable[started - 1].name} ${hedgeMs / 1000} sn'de yanıt vermedi, ${usable[started].name} de soruldu")
                startNext()
                continue
            }
            result.onSuccess {
                if (i > 0) log("  yanıt ${usable[i].name} servisinden geldi")
                coroutineContext.cancelChildren() // Geç kalan istek iptal: boşuna kredi ve bağlantı harcanmaz.
                return@coroutineScope it
            }
            errors[i] = result.exceptionOrNull() as ModelException
            if (started < usable.size) {
                startNext()
            } else if (errors.all { it != null }) {
                val err = errors[0]!!
                throw if (usable.size > 1) ModelException("${err.messageTr} (Yedek servis de yanıt vermedi.)", err.retryable) else err
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("ulaşılmaz")
    }
}
