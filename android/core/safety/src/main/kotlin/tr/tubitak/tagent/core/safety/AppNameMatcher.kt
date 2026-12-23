package tr.tubitak.tagent.core.safety

/**
 * Telefonda kurulu uygulamalar arasında ada göre bulanık arama.
 *
 * "watsap", "İnstegram", "yutub" gibi hatalı ya da Türkçe klavyeyle yazılmış adlar da
 * doğru uygulamaya düşer. Model kullanılmaz; birkaç yüz uygulamada bile milisaniyeler sürer:
 * önce sade bir "anahtar" biçime çevrilir (Türkçe harfler → Latin, tekrar eden harfler tek,
 * w → v gibi okunuş eşleri), sonra Damerau-Levenshtein uzaklığıyla puanlanır.
 */
object AppNameMatcher {

    data class Candidate<T>(val label: String, val value: T)
    data class Match<T>(val candidate: Candidate<T>, val score: Double)

    /** Bu puanın altındaki eşleşmeler "bulunamadı" sayılır (yanlış uygulamayı açmaktansa sormak iyi). */
    const val MIN_SCORE = 0.74

    fun <T> best(query: String, candidates: List<Candidate<T>>): Match<T>? {
        val q = key(query)
        if (q.length < 2) return null
        return candidates.asSequence()
            .map { Match(it, score(q, key(it.label))) }
            .filter { it.score >= MIN_SCORE }
            .maxWithOrNull(compareBy<Match<T>> { it.score }.thenBy { -it.candidate.label.length })
    }

    /** Telefonun dili İngilizceyse Türkçe söylenen sistem uygulamasının ekrandaki adları. */
    fun englishNames(query: String): List<String> = ENGLISH[key(query)].orEmpty()

    private val ENGLISH: Map<String, List<String>> by lazy {
        mapOf(
            "hava durumu" to listOf("Weather"),
            "dosyalar" to listOf("Files", "My Files", "File Manager"),
            "dosya yöneticisi" to listOf("File Manager", "Files", "My Files"),
            "ses kaydedici" to listOf("Recorder", "Voice Recorder", "Sound Recorder"),
            "ekran kaydedici" to listOf("Screen Recorder"),
            "güvenlik" to listOf("Security"),
            "temalar" to listOf("Themes"),
            "pusula" to listOf("Compass"),
            "indirilenler" to listOf("Downloads"),
            "çeviri" to listOf("Translate", "Google Translate"),
            "fotoğraflar" to listOf("Photos", "Gallery"),
            "galeri" to listOf("Gallery", "Photos"),
            "müzik" to listOf("Music", "Mi Music"),
            "haritalar" to listOf("Maps", "Google Maps"),
            "takvim" to listOf("Calendar"),
            "saat" to listOf("Clock"),
            "hesap makinesi" to listOf("Calculator"),
            "rehber" to listOf("Contacts"),
            "mesajlar" to listOf("Messages", "Messaging"),
            "ayarlar" to listOf("Settings"),
            "notlar" to listOf("Notes", "Keep Notes"),
            "sağlık" to listOf("Health", "Samsung Health", "Mi Fitness"),
            "yapılacaklar" to listOf("Tasks", "To Do"),
            "radyo" to listOf("FM Radio", "Radio"),
        ).mapKeys { key(it.key) }
    }

    /** 0..1 arası benzerlik. Sorgu ve ad önceden [key] ile sadeleştirilmiş olmalı. */
    internal fun score(q: String, label: String): Double {
        if (label.isEmpty()) return 0.0
        if (q == label) return 1.0
        // "Google Haritalar" için "haritalar", "Mi Galeri" için "galeri": ad sözcüklerinden biri tam tutarsa.
        val qWords = q.split(' ')
        val words = label.split(' ')
        if (qWords.size == 1 && words.size > 1 && q in words && q.length >= 3) return 0.93
        // Önek: "insta" → "instagram" (en az 4 harf ve adın yarısı).
        val qJoined = q.replace(" ", "")
        val lJoined = label.replace(" ", "")
        if (qJoined.length >= 4 && lJoined.startsWith(qJoined) && qJoined.length * 2 >= lJoined.length) return 0.9
        val d = distance(qJoined, lJoined)
        val maxLen = maxOf(qJoined.length, lJoined.length)
        // Kısa adlarda tek harf bile büyük fark: 4 harfe kadar en fazla 1 hata.
        if (maxLen <= 4 && d > 1) return 0.0
        return 1.0 - d.toDouble() / maxLen
    }

    /** Arama anahtarı: küçük harf, Türkçe harfler Latin karşılığına, okunuş eşleri, tekrar eden harfler teke. */
    fun key(text: String): String {
        val folded = buildString {
            for (c in text.lowercase(TURKISH)) {
                append(
                    when (c) {
                        'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'
                        'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; 'é' -> 'e'
                        else -> if (c.isLetterOrDigit()) c else ' '
                    },
                )
            }
        }
            .replace("̇", "")
            .replace("wh", "v").replace('w', 'v')
            .replace("ph", "f").replace('q', 'k').replace("x", "ks")
            .replace("ou", "u").replace("ee", "i")
        val collapsed = StringBuilder()
        for (c in folded) if (collapsed.isEmpty() || collapsed.last() != c || c == ' ') collapsed.append(c)
        return collapsed.toString().trim().split(Regex("\\s+")).joinToString(" ")
    }

    /** Damerau-Levenshtein (bitişik harf yer değiştirmesi tek hata sayılır: "whatsapp" / "whatsapp"). */
    internal fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
                }
            }
        }
        return d[a.length][b.length]
    }

    private val TURKISH = java.util.Locale.forLanguageTag("tr-TR")
}
