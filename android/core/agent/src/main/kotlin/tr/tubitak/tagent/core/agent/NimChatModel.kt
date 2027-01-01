package tr.tubitak.tagent.core.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/** Modele giden bir mesaj. */
data class ChatMessage(val role: String, val text: String, val imageJpegB64: String? = null)

/** Kullanıcıya gösterilebilecek Türkçe açıklamalı model hatası. */
class ModelException(val messageTr: String, val retryable: Boolean = false, val offline: Boolean = false) : Exception(messageTr)

/** Sohbet modeli. Testlerde sahtesi kullanılır. */
fun interface ChatModel {
    suspend fun complete(model: String, messages: List<ChatMessage>, maxTokens: Int): String
}

/**
 * NVIDIA NIM (OpenAI uyumlu `chat/completions`) istemcisi. Windows `agent-providers-nim`
 * karşılığı: geçici hatalarda (429, 5xx, bağlantı) artan beklemeyle yeniden dener, toplam
 * bekleme [retryBudgetMs] ile sınırlıdır; anahtar asla loglanmaz.
 */
class NimChatModel(
    private val apiKey: suspend () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultClient(),
    private val retryBudgetMs: Long = 45_000,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Hata metinlerinde görünen ad ("NVIDIA", "Google Gemini"). */
    private val providerName: String = "NVIDIA",
    /** NIM'e özgü alanlar (`chat_template_kwargs`) gönderilsin mi? Gemini bunları tanımaz. */
    private val nimExtensions: Boolean = true,
    /** `response_format: json_object` istensin mi (EVREN: tüm görsel modeller destekler). */
    private val jsonMode: Boolean = false,
) : ChatModel {

    override suspend fun complete(model: String, messages: List<ChatMessage>, maxTokens: Int): String {
        val key = apiKey()?.takeIf { it.isNotBlank() }
            ?: throw ModelException("$providerName anahtarı girilmemiş. Ayarlar'dan anahtarınızı girin.")
        val body = buildBody(model, messages, maxTokens, nimExtensions, jsonMode).toString().toRequestBody(JSON)
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Accept", "application/json")
            .post(body)
            .build()

        val started = clock()
        var attempt = 0
        while (true) {
            try {
                return parseContent(execute(request))
            } catch (e: ModelException) {
                val wait = 1_000L shl attempt.coerceAtMost(4)
                // İnternet yokken uzun uzun denenmez; kısa bir kopma için birkaç saniye yeter.
                val budget = if (e.offline) minOf(retryBudgetMs, 8_000) else retryBudgetMs
                if (!e.retryable || clock() - started + wait > budget) throw e
                attempt++
                delay(wait)
            }
        }
    }

    private suspend fun execute(request: Request): String = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() } // Durdur: takılan istek hemen kesilir.
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isActive) return
                // Adres çözülemiyor ya da ağ yok: telefon internete bağlı değil.
                val offline = e is java.net.UnknownHostException || e is java.net.ConnectException
                cont.resumeWithException(ModelException(if (offline) OFFLINE else "İnternet bağlantısı kurulamadı veya yanıt gelmedi.", retryable = true, offline = offline))
            }

            override fun onResponse(call: Call, response: Response) {
                // Gövde okunurken bağlantı koparsa OkHttp onFailure çağırmaz: burada yakalanmazsa görev sonsuza dek bekler.
                val result = runCatching {
                    response.use {
                        val text = it.body.string()
                        if (!it.isSuccessful) throw errorFor(it.code, text, providerName)
                        text
                    }
                }.recoverCatching { e ->
                    throw e as? ModelException ?: ModelException("Yapay zekânın yanıtı yarıda kesildi.", retryable = true)
                }
                cont.resumeWith(result)
            }
        })
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://evren-llmapi.ssyz.org.tr/v1"
        /**
         * Ana model: Windows görev ölçümünde (kısa şema) en hızlı ve en başarılı model.
         * "mimo-v2.6-pro" EVREN'de bu modele yönlenen bir takma addır. Qwen3-VL-30B tek
         * tıklamada hızlı ama çok adımlı görevlerde zayıf kaldı.
         */
        const val EVREN_MODEL = "deepseek-v4.1-flash"
        const val OFFLINE = "Yapay zekâ servisine ulaşılamıyor. İnternet bağlantınızı kontrol edip tekrar deneyin. " +
            "Fener ve alarm gibi hazır komutlar internetsiz de çalışır."
        /** Ana model yanıt vermezse: ölçümde 20/20 doğru, ~3,3 sn. */
        const val EVREN_BACKUP_MODEL = "gemma-4-31b"
        /** Google Gemini'nin OpenAI uyumlu adresi. */
        const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/openai"
        private val JSON = "application/json".toMediaType()
        private val parser = Json { ignoreUnknownKeys = true }

        /**
         * Yanıt en çok birkaç yüz jeton: 20 sn'de gelmediyse bağlantı ölmüştür (telefon ağ değiştirdiğinde olur).
         * Ping, ölü HTTP/2 bağlantısını erken fark ettirir; yeniden deneme yeni bağlantıdan gider.
         */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .pingInterval(10, TimeUnit.SECONDS)
            .build()

        /** İstek gövdesi. Görsel varsa OpenAI biçiminde `image_url` parçası eklenir. */
        fun buildBody(
            model: String,
            messages: List<ChatMessage>,
            maxTokens: Int,
            nimExtensions: Boolean = true,
            jsonMode: Boolean = false,
        ): JsonObject = buildJsonObject {
            put("model", model)
            put(
                "messages",
                buildJsonArray {
                    for (m in messages) {
                        add(
                            buildJsonObject {
                                put("role", m.role)
                                if (m.imageJpegB64 == null) {
                                    put("content", m.text)
                                } else {
                                    put(
                                        "content",
                                        buildJsonArray {
                                            add(buildJsonObject { put("type", "text"); put("text", m.text) })
                                            add(
                                                buildJsonObject {
                                                    put("type", "image_url")
                                                    put("image_url", buildJsonObject { put("url", "data:image/jpeg;base64,${m.imageJpegB64}") })
                                                },
                                            )
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
            // 0: aynı ekranda aynı karar; kısa JSON için en kararlı ayar.
            put("temperature", 0.0)
            put("max_tokens", maxTokens)
            put("stream", false)
            if (jsonMode) put("response_format", buildJsonObject { put("type", "json_object") })
            if (nimExtensions) {
                put("top_p", 0.9)
                // Nemotron/Qwen: düşünme kapalı (hız). Kimi bu alanı yok sayar.
                put("chat_template_kwargs", buildJsonObject { put("enable_thinking", false) })
            }
        }

        /** `choices[0].message.content` metnini çıkarır. */
        fun parseContent(raw: String): String {
            val root = try {
                parser.parseToJsonElement(raw).jsonObject
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                throw ModelException("Yapay zekâ servisinden anlaşılmayan bir yanıt geldi.", retryable = true)
            }
            val message = (root["choices"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.get("message") as? JsonObject }
                ?: throw ModelException("Yapay zekâ servisi boş yanıt verdi.", retryable = true)
            return when (val content = message["content"]) {
                is JsonPrimitive -> content.contentOrNull.orEmpty()
                is JsonArray -> content.joinToString("") { part -> ((part as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
                else -> ""
            }.ifBlank { throw ModelException("Yapay zekâ servisi boş yanıt verdi.", retryable = true) }
        }

        fun errorFor(code: Int, body: String, provider: String = "NVIDIA"): ModelException = when {
            code == 401 || code == 403 || (code == 400 && "API key" in body) ->
                ModelException("$provider anahtarı kabul edilmedi. Uygulamanın güncel sürümünü indirin.")
            code == 404 -> ModelException("$provider: model bulunamadı. Uygulamanın güncel sürümünü indirin.")
            // Hesabın aynı anda açabileceği istek sayısı doldu: günlük sınır değildir, saniyeler içinde açılır.
            code == 429 && "fair_share" in body -> ModelException("$provider şu an çok yoğun. Birkaç saniye sonra tekrar deneyin.", retryable = true)
            code == 429 -> ModelException("$provider şu an çok yoğun ya da günlük kullanım sınırı doldu (her gece 03.00'te yenilenir). Biraz sonra tekrar deneyin.", retryable = true)
            code in 500..599 -> ModelException("$provider şu an yanıt vermiyor ($code). Biraz sonra tekrar deneyin.", retryable = true)
            else -> ModelException("$provider isteği başarısız oldu ($code).")
        }
    }
}
