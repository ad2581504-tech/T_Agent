package tr.tubitak.tagent.core.agent

/** Bir yapay zekâ servisi: istemci, model adı ve anahtarı var mı. */
data class ModelRoute(
    val name: String,
    val model: ChatModel,
    /** Kullanılacak model adı; `null` ise ajanın istediği model (NVIDIA planlayıcı/doğrulayıcı) kullanılır. */
    val modelOverride: String?,
    val hasKey: Boolean,
)

/**
 * Ana servis + yedek (Windows `FailoverProvider` karşılığı). Ana servis geçici bir hata
 * verirse (yoğunluk, 5xx, bağlantı) ya da anahtarı yoksa sıradaki servise geçilir.
 * Anahtar geçersiz gibi kalıcı hatalarda da yedek denenir; hepsi başarısızsa ana servisin hatası döner.
 */
class ProviderRouter(private val routes: suspend () -> List<ModelRoute>) : ChatModel {

    override suspend fun complete(model: String, messages: List<ChatMessage>, maxTokens: Int): String {
        val usable = routes().filter { it.hasKey }
        if (usable.isEmpty()) {
            throw ModelException("Yapay zekâ anahtarı girilmemiş. Ayarlar'dan NVIDIA veya Google Gemini anahtarı girin.")
        }
        var first: ModelException? = null
        for (route in usable) {
            try {
                return route.model.complete(route.modelOverride ?: model, messages, maxTokens)
            } catch (e: ModelException) {
                if (first == null) first = e
            }
        }
        val err = first!!
        throw if (usable.size > 1) ModelException("${err.messageTr} (Yedek servis de yanıt vermedi.)", err.retryable) else err
    }
}
