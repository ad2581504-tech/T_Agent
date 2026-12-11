package tr.tubitak.tagent.core.safety

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import tr.tubitak.tagent.core.model.AgentJson

/**
 * Model çıktısından JSON nesnelerini dayanıklı biçimde çıkarma.
 *
 * Görsel dil modelleri "yalnızca JSON üret" talimatına rağmen `<think>` bloğu
 * ekleyebilir, JSON'u kod bloğuna sarabilir, önüne/arkasına açıklama yazabilir
 * veya **iki nesneyi art arda** döndürebilir (`{…}{…}`). Windows sürümünün
 * canlı testinde sonuncusu görevi "trailing characters" hatasıyla bitirdi.
 * Bu nesne metindeki üst düzey JSON nesnelerini sırayla bulur; çağıran taraf
 * ilk işe yarayanı seçer (`agent-core/src/json_extract.rs` karşılığı).
 */
object JsonExtract {

    /** `<think>…</think>` bloğunu atar (kapanmamış blok varsa metni olduğu gibi bırakır). */
    fun stripThink(raw: String): String {
        val i = raw.lastIndexOf("</think>")
        return if (i >= 0) raw.substring(i + "</think>".length) else raw
    }

    /** Metindeki üst düzey JSON nesnelerini sırayla döndürür. */
    fun objects(raw: String, json: Json = AgentJson): List<JsonObject> {
        val text = stripThink(raw)
        val out = mutableListOf<JsonObject>()
        var pos = 0
        while (pos < text.length) {
            val start = text.indexOf('{', pos)
            if (start < 0) break
            val end = matchingBrace(text, start)
            val parsed = end?.let {
                runCatching { json.parseToJsonElement(text.substring(start, it + 1)) }.getOrNull()
            }
            if (parsed is JsonObject) {
                out += parsed
                pos = end + 1
            } else {
                pos = start + 1
            }
        }
        return out
    }

    /** İlk JSON nesnesini [strategy] ile çözen değeri döndürür; hiçbiri uymazsa `null`. */
    fun <T> firstAs(raw: String, strategy: DeserializationStrategy<T>, json: Json = AgentJson): T? =
        objects(raw, json).firstNotNullOfOrNull { obj ->
            runCatching { json.decodeFromJsonElement(strategy, obj) }.getOrNull()
        }

    /** [start] konumundaki `{` için eşleşen `}` konumu; dizge içindeki parantezler sayılmaz. */
    private fun matchingBrace(text: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return i
            }
        }
        return null
    }
}
