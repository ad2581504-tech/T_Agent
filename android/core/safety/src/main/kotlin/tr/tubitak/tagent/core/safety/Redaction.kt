package tr.tubitak.tagent.core.safety

/**
 * KVKK / PII maskeleme. API'ye gönderilen metin, loglara yazılan metin ve
 * denetim kayıtları bu nesne üzerinden geçirilir.
 *
 * Windows sürümündeki `agent-core/src/redaction.rs` kurallarının Kotlin
 * karşılığıdır: TCKN (checksum doğrulamalı), IBAN (TR), kredi kartı (Luhn
 * doğrulamalı), e-posta, cep ve sabit telefon, sokak adresi, etiketli ad soyad ve
 * doğum tarihi, plaka,
 * API anahtarı / parola eşleri. Doğrulamalı kurallar yanlış pozitifi önler:
 * her 11 haneli sayı TCKN değildir.
 *
 * E-posta, telefon, adres ve ad numaralı bir etiketle değişir ("[MASKELİ:ADRES-2]").
 * Model değeri görmez; etiketi bir kutuya yazarsa gerçeği telefonda yerine konur
 * ([restore]). Kimlik, kart, IBAN ve parola hiçbir zaman geri konmaz.
 */
object Redaction {

    private class Rule(val kind: String, val regex: Regex, val replacement: String)

    private const val WORD = """[\p{L}\p{N}_]"""

    /**
     * Desenlerdeki `<<` ve `>>` sözcük sınırıdır (Unicode harfleri de sayar, Rust regex ile aynı). (?U) kullanılmaz:
     * Android'in regex motoru (ICU) onu tanımaz, bu nesneye ilk dokunan görev hatayla takılırdı.
     */
    private fun re(pattern: String, ignoreCase: Boolean = false): Regex =
        Regex(pattern.replace("<<", "(?<!$WORD)").replace(">>", "(?!$WORD)"), if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())

    private val rules: List<Rule> = listOf(
        Rule("api_key", re("""<<nvapi-[A-Za-z0-9_-]{8,}>>""", ignoreCase = true), "[MASKELİ:API_ANAHTARI]"),
        Rule("api_key", re("""<<(sk|pk|ghp|gho|xoxb|AKIA)[-_][A-Za-z0-9_-]{16,}>>""", ignoreCase = true), "[MASKELİ:API_ANAHTARI]"),
        Rule(
            "api_key",
            re("""<<(api[_-]?key|apikey|token|secret|password|parola|şifre)\s*[:=]\s*["']?[^\s"',;]{6,}""", ignoreCase = true),
            "$1=[MASKELİ]",
        ),
        Rule("iban", re("""<<TR\d{2}(?: ?\d{4}){5} ?\d{2}>>"""), "[MASKELİ:IBAN]"),
        Rule("email", re("""<<[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}>>"""), "EPOSTA"),
        Rule("phone", re("""(?:(?:\+|<<00)90[\s.-]?|<<0[\s.-]?|<<)\(?5\d{2}\)?[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}>>"""), "TELEFON"),
        // Sabit telefon: 0212 555 11 22, (0312) 555 11 22, +90 232 …
        Rule(
            "phone",
            re("""(?:\(0[2348]\d{2}\)|(?:\+|<<00)90[\s.-]?\(?[2348]\d{2}\)?|<<0[\s.-]?\(?[2348]\d{2}\)?)[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}>>"""),
            "TELEFON",
        ),
        // Sokak adresi: "Lale Mah. Karanfil Sokak No: 12 Daire 3".
        Rule(
            "address",
            re(
                """(?:\p{Lu}[\p{L}\d.]*[ \t]+|\d+\.?[ \t]+){1,4}(?i:mahalles[iİ]|mah|sokak|soka[ğĞ][ıI]|sok|sk|caddes[iİ]|cadde|cad|cd|bulvar[ıI]|blv)>>\.?""" +
                    """[^\n|]{0,60}?<<(?i:no)\s*[:.]?\s*\d+[A-Za-z]?(?:\s*[/,-]?\s*(?i:da[iİ]re|d|kat|k|[iİ][çÇ] kap[ıI] no)\s*[:.]?\s*\d+|\s*/\s*\d+)*""",
            ),
            "ADRES",
        ),
        // Etiketli ad: yalnızca etiketin ardındaki sözcükler maskelenir.
        Rule(
            "name",
            re(
                """((?i:ad[ıiIİ]?\s*(?:ve\s+)?soyad[ıiIİ]?|[iİ]s[iİ]m\s+soy[iİ]s[iİ]m|m[üÜ][şŞ]ter[iİ](?:\s+ad[ıiIİ])?|hasta(?:\s+ad[ıiIİ])?|al[ıI]c[ıI](?:\s+ad[ıiIİ])?|g[öÖ]nderen)\s*:\s*|<<(?i:say[ıI]n)\s+)""" +
                    """(\p{Lu}[\p{L}.]+(?:[ \t]+\p{Lu}[\p{L}.]+){1,3})""",
            ),
            "AD",
        ),
        Rule("card", re("""<<(?:\d[ -]?){12,15}\d>>"""), "[MASKELİ:KART]"),
        Rule("tckn", re("""<<(?:\d{11}|\d{3} \d{3} \d{3} \d{2})>>"""), "[MASKELİ:TCKN]"),
        // Etiketli doğum tarihi: "Doğum Tarihi: 12.03.1950", "doğum tarihim 12 Mart 1950".
        Rule(
            "birth",
            re(
                """((?i:do[ğĞ]um\s+(?:tar[iİ]h[iİ]|g[üÜ]n[üÜ])\p{L}{0,3}|<<d\.\s*tar[iİ]h[iİ])\s*[:\-]?\s*)""" +
                    """(\d{1,2}[./-]\d{1,2}[./-]\d{4}|\d{1,2}[ \t]+\p{L}{3,7}[ \t]+\d{4}|\d{4}-\d{2}-\d{2})>>""",
            ),
            "DOGUM",
        ),
        // Plaka (il kodu, harf ve rakam sayısı ayrıca doğrulanır).
        Rule("plate", re("""<<(?:0[1-9]|[1-7]\d|8[01])[ -]?([A-Z]{1,3})[ -]?(\d{2,5})>>"""), "PLAKA"),
    )

    private val NOT_PLATE = (
        "TL USD EUR TRY GHZ MHZ " +
            "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC OCA NIS HAZ TEM EYL EKI KAS ARA"
        ).split(" ").toSet()

    /** Plakada harf arttıkça rakam azalır; "16 GB 512" ve "31 DEC 2026" plaka değildir. */
    private fun isPlate(m: MatchResult): Boolean {
        val (letters, digits) = m.destructured
        val count = when (letters.length) { 1 -> 4..5; 2 -> 3..5; else -> 2..4 }
        val memory = letters in setOf("GB", "MB", "KB", "TB") && digits in setOf("128", "256", "512", "1024", "2048")
        return digits.length in count && !memory && letters !in NOT_PLATE
    }

    /** 12 haneli kargo numarası ve ardından gelen kısa sayı kart değildir. */
    private fun isCard(digits: String): Boolean {
        val groups = digits.split(' ', '-').map { it.length }
        val parcel = groups.size == 2 && (groups[0] == 12 && groups[1] <= 2 || groups[0] <= 2 && groups[1] == 12)
        return !parcel && luhnCheck(digits)
    }

    /** Eşleşmenin hemen ardında para birimi var mı? ("25 KG 150 TL" plaka değildir.) */
    private fun isPrice(text: String, m: MatchResult): Boolean {
        val rest = text.substring(m.range.last + 1).trimStart(' ', '\u00a0')
        return rest.startsWith("₺") || rest.startsWith("TL") && rest.getOrNull(2)?.isLetterOrDigit() != true
    }

    /** Geri konabilen değerler: (tür, değer). Yalnızca bellekte durur, diske ve modele gitmez. */
    private val hidden = mutableListOf<Pair<String, String>>()
    /** Sınıra gelince yeni değerler numarasız maskelenir. */
    private const val MAX_HIDDEN = 2000
    private val TAG = Regex("""\[MASKELİ:(EPOSTA|TELEFON|ADRES|AD|DOGUM|PLAKA)-(\d{1,6})\]""")

    private fun hide(kind: String, value: String): String = synchronized(hidden) {
        var i = hidden.indexOf(kind to value)
        if (i < 0 && hidden.size < MAX_HIDDEN) {
            hidden += kind to value
            i = hidden.lastIndex
        }
        if (i < 0) "[MASKELİ:$kind]" else "[MASKELİ:$kind-${i + 1}]"
    }

    /** "[MASKELİ:ADRES-2]" etiketlerinin yerine gerçek değeri koyar. Bilinmeyen etiket olduğu gibi kalır. */
    fun restore(text: String): String = TAG.replace(text) { m ->
        val (kind, number) = m.destructured
        synchronized(hidden) { hidden.getOrNull(number.toInt() - 1) }?.takeIf { it.first == kind }?.second ?: m.value
    }

    /** Metinde yerine konamamış bir maske etiketi kaldı mı? Böyle bir metin hiçbir yere yazılmaz. */
    fun hasTag(text: String): Boolean = "[MASKELİ" in text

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
                rule.kind == "tckn" && !isValidTckn(m.value.replace(" ", "")) -> m.value
                rule.kind == "card" && !isCard(m.value) -> m.value
                rule.kind == "plate" -> if (isPlate(m) && !isPrice(text, m)) hide(rule.replacement, m.value) else m.value
                rule.kind == "name" || rule.kind == "birth" -> m.groupValues[1] + hide(rule.replacement, m.groupValues[2])
                rule.kind == "phone" || rule.kind == "email" || rule.kind == "address" -> hide(rule.replacement, m.value)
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
                "tckn" -> hits.any { isValidTckn(it.replace(" ", "")) }
                "card" -> hits.any(::isCard)
                "plate" -> rule.regex.findAll(input).any { isPlate(it) && !isPrice(input, it) }
                else -> true
            }
            if (counts) kinds += rule.kind
        }
        return mask(input) to kinds
    }
}
