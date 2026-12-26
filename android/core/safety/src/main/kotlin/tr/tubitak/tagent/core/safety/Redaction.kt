package tr.tubitak.tagent.core.safety

/**
 * KVKK / PII maskeleme. API'ye gönderilen metin, loglara yazılan metin ve
 * denetim kayıtları bu nesne üzerinden geçirilir.
 *
 * Windows sürümündeki `agent-core/src/redaction.rs` kurallarının birebir
 * Kotlin karşılığıdır: TCKN (checksum doğrulamalı), IBAN (TR), kredi kartı
 * (Luhn doğrulamalı), e-posta, cep telefonu, API anahtarı / parola eşleri.
 * Doğrulamalı kurallar yanlış pozitifi önler: her 11 haneli sayı TCKN değildir.
 */
object Redaction {

    private class Rule(val kind: String, val regex: Regex, val replacement: String)

    private val UNICODE = setOf(RegexOption.IGNORE_CASE)
    private const val WORD = """[\p{L}\p{N}_]"""

    private fun re(pattern: String, ignoreCase: Boolean = false): Regex =
        // Desenler \b yazar; burada Unicode harfleri de sayan (Rust regex ile aynı) sınırlara çevrilir. (?U) kullanılmaz:
        // Android'in regex motoru (ICU) onu tanımaz, bu nesneye ilk dokunan görev hatayla takılırdı.
        Regex(
            (if (pattern.startsWith("\\b")) "(?<!$WORD)" + pattern.drop(2) else pattern).replace("\\b", "(?!$WORD)"),
            if (ignoreCase) UNICODE else emptySet(),
        )

    private val rules: List<Rule> = listOf(
        Rule("api_key", re("""\bnvapi-[A-Za-z0-9_-]{8,}\b""", ignoreCase = true), "[MASKELİ:API_ANAHTARI]"),
        Rule("api_key", re("""\b(sk|pk|ghp|gho|xoxb|AKIA)[-_][A-Za-z0-9_-]{16,}\b""", ignoreCase = true), "[MASKELİ:API_ANAHTARI]"),
        Rule(
            "api_key",
            re("""\b(api[_-]?key|apikey|token|secret|password|parola|şifre)\s*[:=]\s*["']?[^\s"',;]{6,}""", ignoreCase = true),
            "$1=[MASKELİ]",
        ),
        Rule("iban", re("""\bTR\d{2}(?: ?\d{4}){5} ?\d{2}\b"""), "[MASKELİ:IBAN]"),
        Rule("email", re("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""), "[MASKELİ:EPOSTA]"),
        Rule("phone", re("""(?:(?:\+|\b00)90[\s.-]?|\b0[\s.-]?|\b)\(?5\d{2}\)?[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}\b"""), "[MASKELİ:TELEFON]"),
        Rule("card", re("""\b(?:\d[ -]?){12,15}\d\b"""), "[MASKELİ:KART]"),
        Rule("tckn", re("""\b\d{11}\b"""), "[MASKELİ:TCKN]"),
    )

    /** TCKN algoritmik doğrulaması (1. hane ≠ 0, 10. ve 11. hane checksum). */
    fun isValidTckn(digits: String): Boolean {
        if (digits.length != 11 || digits[0] == '0' || !digits.all { it in '0'..'9' }) return false
        val d = digits.map { it - '0' }
        val sumOdd = d[0] + d[2] + d[4] + d[6] + d[8]
        val sumEven = d[1] + d[3] + d[5] + d[7]
        val d9 = Math.floorMod(sumOdd * 7 - sumEven, 10)
        if (d9 != d[9]) return false
        return d.take(10).sum() % 10 == d[10]
    }

    /** Luhn doğrulaması (kredi kartı). Boşluk ve tireler yok sayılır. */
    fun luhnCheck(input: String): Boolean {
        val nums = input.filter { it in '0'..'9' }.map { it - '0' }
        if (nums.size < 13) return false
        val sum = nums.reversed().withIndex().sumOf { (i, n) ->
            if (i % 2 == 1) (n * 2).let { if (it > 9) it - 9 else it } else n
        }
        return sum % 10 == 0
    }

    /** Metindeki PII'yi maskeler. Loglara ve API'ye gitmeden önce çağrılır. */
    fun mask(input: String): String = rules.fold(input) { text, rule ->
        rule.regex.replace(text) { m ->
            when {
                rule.kind == "tckn" && !isValidTckn(m.value) -> m.value
                rule.kind == "card" && !luhnCheck(m.value) -> m.value
                rule.replacement.contains("$1") -> rule.replacement.replace("$1", m.groupValues.getOrElse(1) { "" })
                else -> rule.replacement
            }
        }
    }

    /** Maskelenmiş metin ve hangi PII türlerinin bulunduğu (denetim kaydı için). */
    fun maskWithReport(input: String): Pair<String, Set<String>> {
        val kinds = linkedSetOf<String>()
        for (rule in rules) {
            val hits = rule.regex.findAll(input).map { it.value }.toList()
            if (hits.isEmpty()) continue
            val counts = when (rule.kind) {
                "tckn" -> hits.any(::isValidTckn)
                "card" -> hits.any(::luhnCheck)
                else -> true
            }
            if (counts) kinds += rule.kind
        }
        return mask(input) to kinds
    }
}
