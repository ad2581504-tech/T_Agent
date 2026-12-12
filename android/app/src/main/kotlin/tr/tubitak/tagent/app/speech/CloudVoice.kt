package tr.tubitak.tagent.app.speech

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** İnternetten gelen ses: MP3 (ElevenLabs) ya da ham 16 bit PCM (Gemini). */
sealed interface AudioClip {
    class Mp3(val bytes: ByteArray) : AudioClip
    class Pcm16(val bytes: ByteArray, val sampleRate: Int) : AudioClip
}

/**
 * Doğal ses servisleri. Anahtar yoksa, internet yoksa ya da servis hata verirse `null` döner;
 * [Speaker] o zaman telefonun kendi sesine geçer. Okunan metin servise gönderilir (gizlilik modunda kullanılmaz).
 */
class CloudVoice(private val log: (String) -> Unit = {}) {

    /** Aynı cümleler (ör. "Evet ya da hayır deyin") tekrar tekrar ücretlendirilmesin diye küçük bir önbellek. */
    private val cache = object : LinkedHashMap<String, AudioClip>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AudioClip>?) = size > 24
    }

    suspend fun gemini(text: String, apiKey: String, model: String, voice: String): AudioClip? =
        cached("g|$model|$voice|$text") {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))),
                        ),
                )
            val url = "https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(model, "UTF-8")}:generateContent"
            val bytes = post(url, mapOf("x-goog-api-key" to apiKey), body.toString(), "application/json") ?: return@cached null
            val part = JSONObject(String(bytes, Charsets.UTF_8))
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                .getJSONObject("inlineData")
            val rate = Regex("rate=(\\d+)").find(part.optString("mimeType"))?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
            AudioClip.Pcm16(Base64.decode(part.getString("data"), Base64.DEFAULT), rate)
        }

    suspend fun elevenLabs(text: String, apiKey: String, voiceId: String): AudioClip? =
        cached("e|$voiceId|$text") {
            val body = JSONObject()
                .put("text", text)
                .put("model_id", "eleven_flash_v2_5")
                .put("language_code", "tr")
            val url = "https://api.elevenlabs.io/v1/text-to-speech/${URLEncoder.encode(voiceId, "UTF-8")}?output_format=mp3_44100_128"
            post(url, mapOf("xi-api-key" to apiKey), body.toString(), "audio/mpeg")?.let { AudioClip.Mp3(it) }
        }

    private suspend fun cached(key: String, fetch: suspend () -> AudioClip?): AudioClip? {
        synchronized(cache) { cache[key] }?.let { return it }
        val clip = runCatching { withContext(Dispatchers.IO) { fetch() } }
            .onFailure { log("doğal ses alınamadı: ${it.javaClass.simpleName}") }
            .getOrNull() ?: return null
        synchronized(cache) { cache[key] = clip }
        return clip
    }

    private fun post(url: String, headers: Map<String, String>, json: String, accept: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 6_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", accept)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) {
                log("doğal ses servisi HTTP $code")
                return null
            }
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
