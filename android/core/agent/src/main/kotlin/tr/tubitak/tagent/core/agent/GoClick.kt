package tr.tubitak.tagent.core.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.regex.Pattern

/**
 * Telefonda çalışan konumlandırıcı (GoClick-TR, Windows'taki `agent-goclick` ile aynı model).
 * Ekran görüntüsünde [target] tarifinin merkezini 0-1 aralığında (x, y) döndürür; bulamazsa `null`.
 */
fun interface LocalGrounder {
    suspend fun locate(target: String, screenshotJpegB64: String): Pair<Double, Double>?
}

/** GoClick istemi ve çıktı çözümü (`ml/goclick/model.py` ile aynı). */
object GoClickText {
    /** İnce ayarda Türkçe tarifler için kullanılan kalıp ("tr"). */
    fun prompt(target: String) = "Hedefi bul: ${target.trim()} (Output the center coordinates of the target)"

    /** İlk iki `<loc_N>` belirtecinden 0-1 aralığında nokta. */
    fun parseLocs(tokens: List<String>): Pair<Double, Double>? {
        val v = tokens.mapNotNull { t -> t.removePrefix("<loc_").takeIf { t.startsWith("<loc_") && t.endsWith(">") }?.dropLast(1)?.toIntOrNull() }
        if (v.size < 2) return null
        return (v[0].coerceAtMost(999) / 1000.0 + 0.0005) to (v[1].coerceAtMost(999) / 1000.0 + 0.0005)
    }
}

/**
 * Florence-2/BART belirteçleyicisi (byte düzeyinde BPE, `tokenizer.json`). Yalnız kodlama ve
 * kimlik → belirteç çevirisi; normalleştirici yok, `<s> … </s>` eklenir (RobertaProcessing).
 */
class ByteLevelBpe(tokenizerJson: String) {
    private val vocab: Map<String, Int>
    private val ranks: Map<String, Int>
    private val idToToken: Map<Int, String>
    private val cache = HashMap<String, List<Int>>()

    init {
        val root = Json.parseToJsonElement(tokenizerJson).jsonObject
        val model = root.getValue("model").jsonObject
        vocab = model.getValue("vocab").jsonObject.mapValues { it.value.jsonPrimitive.int }
        ranks = model.getValue("merges").jsonArray.withIndex().associate { (i, m) ->
            // Eski biçim "a b", yeni biçim ["a","b"].
            val key = if (m is JsonArray) m[0].jsonPrimitive.content + " " + m[1].jsonPrimitive.content else m.jsonPrimitive.content
            key to i
        }
        val added = (root["added_tokens"] as? JsonArray).orEmpty().associate {
            val o = it as JsonObject
            o.getValue("id").jsonPrimitive.int to o.getValue("content").jsonPrimitive.content
        }
        idToToken = vocab.entries.associate { it.value to it.key } + added
    }

    fun token(id: Int): String? = idToToken[id]

    /** `<s>` + belirteçler + `</s>`. */
    fun encode(text: String): IntArray {
        val out = ArrayList<Int>()
        out += BOS
        val m = PRE.matcher(text)
        while (m.find()) {
            val word = m.group().toByteArray(Charsets.UTF_8).joinToString("") { BYTE_TO_CHAR[it.toInt() and 0xff].toString() }
            out += cache.getOrPut(word) { bpe(word) }
        }
        out += EOS
        return out.toIntArray()
    }

    private fun bpe(word: String): List<Int> {
        var parts = word.map { it.toString() }
        while (parts.size > 1) {
            var best = -1
            var bestRank = Int.MAX_VALUE
            for (i in 0 until parts.size - 1) {
                val r = ranks[parts[i] + " " + parts[i + 1]] ?: continue
                if (r < bestRank) { bestRank = r; best = i }
            }
            if (best < 0) break
            val a = parts[best]
            val b = parts[best + 1]
            val merged = ArrayList<String>(parts.size)
            var i = 0
            while (i < parts.size) {
                if (i < parts.size - 1 && parts[i] == a && parts[i + 1] == b) { merged += a + b; i += 2 } else { merged += parts[i]; i++ }
            }
            parts = merged
        }
        return parts.mapNotNull { vocab[it] }
    }

    companion object {
        const val BOS = 0
        const val EOS = 2

        /** Rust'taki `\s` (Unicode boşlukları). Açıkça yazılır: UNICODE_CHARACTER_CLASS Android'de güvenilir değil. */
        private const val WS = "\\t-\\r\\x85\\p{Z}"

        /** GPT-2 ön belirteçleme deseni. */
        private val PRE: Pattern = Pattern.compile(
            "'s|'t|'re|'ve|'m|'ll|'d| ?\\p{L}+| ?\\p{N}+| ?[^$WS\\p{L}\\p{N}]+|[$WS]+(?![^$WS])|[$WS]+",
        )

        /** GPT-2 `bytes_to_unicode`: her bayt görünür bir karaktere eşlenir. */
        private val BYTE_TO_CHAR: CharArray = run {
            val bs = ArrayList<Int>()
            bs += ('!'.code..'~'.code); bs += ('¡'.code..'¬'.code); bs += ('®'.code..'ÿ'.code)
            val map = CharArray(256)
            bs.forEach { map[it] = it.toChar() }
            var n = 0
            for (b in 0 until 256) if (b !in bs) { map[b] = (256 + n).toChar(); n++ }
            map
        }
    }
}
