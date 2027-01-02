package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand
import tr.tubitak.tagent.core.agent.FastPath.withoutDiye
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/**
 * Yaşlı kullanıcıların günlük işleri için ek hazır komutlar: isimle arama, ilaç hatırlatma,
 * acil arama, YouTube, yol tarifi, hesap, döviz/haber araması, çeviri ve esnek alarm cümleleri.
 *
 * [FastPath] ile aynı ilke: eşleşme tutucudur; emin olunmayan her cümle modele gider.
 */
internal object FastPathMore {

    private val T = FastPath.TURKISH

    fun match(goal: String): FastCommand? {
        val raw = goal.trim().trimEnd('.', '!', '?', ' ')
        if (raw.isEmpty() || raw.length > 120 || '\n' in raw) return null
        val words = FastPath.normalize(raw).split(' ').filter { it.isNotEmpty() && it !in FastPath.FILLER }.toMutableList()
        while (words.isNotEmpty() && words.last() in FastPath.QUESTION) words.removeAt(words.lastIndex)
        if (words.isEmpty()) return null
        calculate(raw)?.let { return it }
        screenTimeout(words)?.let { return it }
        // "ve", "sonra" birden fazla iş demektir: modele gider.
        if ("ve" in words || ("sonra" in words && "öğleden" !in words)) return null
        return emergency(words)
            ?: phoneInfo(words)
            ?: timeIntent(words)
            ?: youtube(raw, words)
            ?: navigate(raw, words)
            ?: infoSearch(words)
            ?: translate(raw, words)
            ?: callContact(raw, words)
            ?: music(words)
    }

    // ---- Telefondan okunan bilgiler ----

    private val STORAGE = setOf("telefonda", "telefonumda", "telefonun", "telefonumun", "hafızada", "hafızasında", "depolamada", "depolama", "alanı", "alanım", "alan", "ne", "kadar", "kaç", "gb", "boş", "yer", "yerim", "var", "kaldı", "kalmış",
        "telefonumun", "cihazda", "cihazımda", "depolamam", "depolamamda", "hafıza", "hafızam", "hafızamda", "hafızası", "depolaması", "yeri", "dolu", "doldu", "durumu", "kullanılabilir", "boşta", "gigabayt", "mi", "mı", "mu")
    private val MEMORY = listOf("depolama", "hafıza")
    private val NEXT_ALARM = setOf("sıradaki", "sonraki", "ilk", "alarm", "alarmı", "alarmım", "kaçta", "kaça", "ne", "zaman", "zamana", "saat", "hangi", "saatte", "kurulu", "var")
    internal val DATE = setOf("bugün", "bugünün", "bugünkü", "tarih", "tarihi", "tarihini", "gün", "günü", "gününü", "günlerden", "ayın", "kaçı", "kaçıncı", "kaç", "kaçında", "kaçındayız", "hangi", "ne", "nedir",
        "ay", "ayda", "aydayız", "yıl", "yılda", "yıldayız", "gündeyiz", "söyle", "söyler", "göster", "neydi", "günde")
    private val NETWORK = setOf("internet", "internetim", "internete", "bağlı", "bağlıyım", "mıyım", "var", "bağlantım", "bağlantısı", "telefon", "telefonum", "çalışıyor")

    /** "Ne kadar boş yerim var", "sıradaki alarmım kaçta", "internetim var mı": bütün sözcükler tanınmalı. */
    private fun phoneInfo(words: List<String>): FastCommand? {
        fun cmd(kind: FastAction.InfoKind, intent: String) = FastCommand("info:${kind.name.lowercase()}", FastAction.PhoneInfo(kind), intent, "")
        return when {
            words.size < 2 -> null
            words.all { it in STORAGE } && words.any { it in setOf("yer", "yerim", "alan", "alanı", "alanım") } && words.any { it == "boş" || it == "kaldı" || it == "kalmış" } ->
                cmd(FastAction.InfoKind.Storage, "Boş yeri oku")
            // "Depolamam doldu mu", "telefonun hafızası ne kadar", "telefonda ne kadar yer var".
            words.all { it in STORAGE } && words.any { w -> MEMORY.any(w::startsWith) || w.startsWith("telefon") && words.any { it == "yer" || it == "yerim" || it == "alan" } } &&
                (words.zipWithNext().any { (a, b) -> a == "ne" && b == "kadar" } || words.any { it == "kaç" || it == "boş" || it == "doldu" || it == "dolu" || it == "durumu" }) ->
                cmd(FastAction.InfoKind.Storage, "Boş yeri oku")
            words.size in 3..4 && MEMORY.any(words[0]::startsWith) && words.last() in setOf("aç", "açar", "göster", "git") &&
                words.subList(1, words.size - 1).all { w -> listOf("ayar", "sayfa", "ekran", "alan").any(w::startsWith) } ->
                FastCommand("open:settings:storage", FastAction.OpenApp("settings:storage"), "Depolama ayarlarını aç", "Depolama ayarları açıldı.")
            words.all { it in NEXT_ALARM } && words.any { it.startsWith("alarm") } && words.any { it in setOf("kaçta", "kaça", "zaman", "zamana", "saatte") } ->
                cmd(FastAction.InfoKind.NextAlarm, "Sıradaki alarmı oku")
            words.all { it in NETWORK } && words[0].startsWith("internet") && words.any { it in setOf("var", "bağlı", "bağlıyım", "çalışıyor") } ->
                cmd(FastAction.InfoKind.Network, "İnternet bağlantısını oku")
            // "Hangi gündeyiz", "bugünkü tarih", "ayın kaçındayız", "hangi yıldayız": bütün sözcükler tarihle ilgili olmalı.
            words.size <= 6 && words.all { it in DATE } && (
                words.any { it.startsWith("bugün") } && words.any { it.startsWith("tarih") || it.startsWith("gün") || it == "ayın" } && words.size > 1 ||
                    words.any { it.endsWith("yız") || it.endsWith("yiz") } ||
                    words.any { it.startsWith("tarih") } && words.any { it == "ne" || it == "nedir" || it == "kaç" || it.startsWith("söyle") || it == "göster" }
                ) ->
                FastCommand("date", FastAction.TellTime(date = true), "Tarihi söyle", "")
            else -> null
        }
    }

    // ---- Ekranın kapanma süresi ----

    private val TIMEOUT_WORDS = setOf("ekran", "ekranı", "ekranım", "ekranın", "telefonun", "telefonumun", "sonra", "kendiliğinden", "otomatik", "olarak", "olsun", "yap", "ayarla", "kapansın", "kararsın", "sönsün",
        "zaman", "aşımı", "aşımını", "kapanma", "süresi", "süresini", "uyku")

    /** "Ekran 5 dakika sonra kapansın", "ekran zaman aşımını 2 dakika yap". "10 dakika sonra ekranı kapat" bir kerelik iştir, eşleşmez. */
    private fun screenTimeout(words: List<String>): FastCommand? {
        if (words.size !in 4..8 || words.none { it.startsWith("ekran") }) return null
        val asks = words.any { it in setOf("kapansın", "kararsın", "sönsün") } ||
            words.any { it.startsWith("aşımı") || it.startsWith("süresi") } && words.last() in setOf("yap", "ayarla", "olsun")
        if (!asks) return null
        var seconds: Int? = null
        var i = 0
        while (i < words.size) {
            val unit = words.getOrNull(i + 1)?.let { u -> if (u.startsWith("dakika") || u == "dk") 60 else if (u.startsWith("saniye") || u == "sn") 1 else null }
            val n = if (words[i] == "yarım" && unit == 60) 30 else unit?.let { (words[i].toIntOrNull() ?: UNITS_WORDS[words[i]])?.times(it) }
            if (n != null) {
                if (seconds != null) return null
                seconds = n
                i += 2
            } else {
                if (words[i] !in TIMEOUT_WORDS) return null
                i++
            }
        }
        val s = seconds?.takeIf { it in 5..3_600 } ?: return null
        val t = FastPath.describeDuration(s)
        return FastCommand("timeout:$s", FastAction.ScreenTimeout(s), "Ekranın kapanma süresini $t yap", "Ekran artık $t sonra kapanacak.")
    }

    // ---- Acil durum ----

    private val CALL_OR_SUMMON = FastPath.CALL_VERBS + listOf("çağır", "çağırır", "çağırsana", "çağırın", "lazım", "gerek", "yardım")

    /** "Ambulans çağır", "acil yardım", "polisi ara" → 112 tuşlanır (aramayı kullanıcı başlatır). */
    private fun emergency(words: List<String>): FastCommand? {
        if (words.size > 4) return null
        val ambulance = words.any { it.startsWith("ambulans") }
        val acil = words.firstOrNull() == "acil" && (words.size == 1 || words.drop(1).all { it.startsWith("yardım") || it.startsWith("durum") || it in CALL_OR_SUMMON })
        val service = words.any { w -> listOf("polis", "itfaiye", "jandarma").any { w.startsWith(it) } } && words.last() in CALL_OR_SUMMON
        if (!ambulance && !acil && !service) return null
        if (ambulance && words.size > 1 && words.last() !in CALL_OR_SUMMON) return null
        return FastCommand("dial:112", FastAction.Dial("112"), "Acil çağrı merkezini (112) tuşla", "112 tuşlandı. Aramak için yeşil düğmeye dokunun.")
    }

    // ---- Hesap ----

    private val OPS = mapOf(
        "artı" to '+', "+" to '+', "eksi" to '-', "-" to '-', "çarpı" to '*', "x" to '*', "*" to '*', "kere" to '*', "kez" to '*',
        "bölü" to '/', "/" to '/', "÷" to '/',
    )
    private val CALC_TAIL = setOf(
        "kaç", "eder", "ediyor", "yapar", "yapıyor", "nedir", "ne", "hesapla", "hesaplar", "sonuç", "sonucu",
        "sonucunu", "işlemini", "işlemi", "hesabını", "yap", "bul", "söyle", "çöz",
    )
    private val CALC_APP = Regex("^hesap\\s*makine(?:si)?(?:nde|nden|yle|ni|\\s+ile)?\\s+(?:(?:aç|açıp|açar)\\s+)?(?:ve\\s+|sonra\\s+)?")

    /** İşaretleri sözcüğe çevirir: "125x8", "125 * 8", "12,5+3" → "125 çarpı 8" … */
    private fun spellOperators(raw: String): String = raw
        .replace(Regex("(?<=\\d),(?=\\d)"), ".")
        .replace(Regex("(?<=\\d)\\s*[xX×*]\\s*(?=\\d)"), " çarpı ")
        .replace(Regex("(?<=\\d)\\s*[/÷]\\s*(?=\\d)"), " bölü ")
        .replace(Regex("(?<=\\d)\\s*\\+\\s*(?=\\d)"), " artı ")
        .replace(Regex("(?<=\\d)\\s*[-−–]\\s*(?=\\d)"), " eksi ")
        .replace('=', ' ')

    /**
     * "125 çarpı 48", "125x8", "15 artı 27 kaç eder", "250'nin yüzde 18'i". Sonuç telefonda hesaplanır.
     * "Hesap makinesinde 125x8 yap" denirse aynı işlem hesap makinesinin tuşlarıyla da yapılır.
     */
    private fun calculate(raw: String): FastCommand? {
        if (Regex("\\d:\\d|(?:^|\\D)0\\d").containsMatchIn(raw)) return null // saat ya da telefon numarası
        val norm = FastPath.normalize(spellOperators(raw))
        val inCalculator = CALC_APP.containsMatchIn(norm)
        val w = norm.replace(CALC_APP, "").split(' ')
            .filter { it.isNotEmpty() && it !in FastPath.FILLER && it !in FastPath.QUESTION }
            .dropWhile { it == "hesapla" || it == "hesap" }.dropLastWhile { it in CALC_TAIL }
        // "555-1234", "22-12-2026": telefon numarası ya da tarih, çıkarma değil.
        if (!inCalculator && Regex("(?<!\\d)(?:\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}|\\d{3}-\\d{4})(?!\\d)").containsMatchIn(raw)) return null
        if (w.isEmpty() || w.size > 9) return null
        percent(w)?.let { return it }
        if (w.size < 3 || w.size % 2 == 0) return null
        val nums = mutableListOf<BigDecimal>()
        val ops = mutableListOf<Char>()
        w.forEachIndexed { i, token ->
            if (i % 2 == 0) nums += number(token) ?: return null
            else ops += OPS[token] ?: return null
        }
        // Önce çarpma/bölme, sonra toplama/çıkarma.
        val n = nums.toMutableList()
        val o = ops.toMutableList()
        var i = 0
        while (i < o.size) {
            if (o[i] == '*' || o[i] == '/') {
                if (o[i] == '/' && n[i + 1].signum() == 0) return say("Sıfıra bölme yapılamaz.", "calc")
                n[i] = if (o[i] == '*') n[i] * n[i + 1] else n[i].divide(n[i + 1], 6, RoundingMode.HALF_UP)
                n.removeAt(i + 1)
                o.removeAt(i)
            } else {
                i++
            }
        }
        var result = n[0]
        o.forEachIndexed { k, op -> result = if (op == '+') result + n[k + 1] else result - n[k + 1] }
        val expr = buildString {
            append(fmt(nums[0]))
            ops.forEachIndexed { k, op -> append(' ').append(SYMBOL[op]).append(' ').append(fmt(nums[k + 1])) }
        }
        val text = "$expr = ${fmt(result)}"
        if (!inCalculator) return say(text, "calc")
        val keys = buildString {
            append(plain(nums[0]))
            ops.forEachIndexed { k, op -> append(SYMBOL[op]).append(plain(nums[k + 1])) }
        }
        return FastCommand("calc:app", FastAction.Calculate(keys, text, plain(result)), "Hesap makinesinde $expr işlemini yap", "$text.")
    }

    private fun plain(v: BigDecimal): String = v.stripTrailingZeros().toPlainString()

    private val SYMBOL = mapOf('+' to "+", '-' to "−", '*' to "×", '/' to "÷")

    private fun percent(w: List<String>): FastCommand? {
        // "250'nin yüzde 18'i" / "yüzde 18'i 250" / "250 yüzde 18"
        val idx = w.indexOf("yüzde")
        if (idx < 0 || idx + 1 >= w.size) return null
        val pct = number(w[idx + 1]) ?: return null
        val others = w.filterIndexed { i, _ -> i != idx && i != idx + 1 }
        if (others.size != 1) return null
        val base = number(others[0]) ?: return null
        val result = base * pct / BigDecimal(100)
        return say("${fmt(base)} sayısının yüzde ${fmt(pct)}'i = ${fmt(result)}", "calc")
    }

    /** "125", "1.250", "2,5", "250'nin", "18'i" → sayı. */
    private fun number(token: String): BigDecimal? {
        val t = token.substringBefore('\'')
        val cleaned = when {
            Regex("^\\d{1,3}([.:]\\d{3})+$").matches(t) -> t.replace(".", "").replace(":", "")
            else -> t.replace(',', '.').replace(':', '.') // normalize() "2.5"i "2:5" yapar
        }
        if (!Regex("^-?\\d+(\\.\\d+)?$").matches(cleaned)) return numberWord(token)?.let { BigDecimal(it) }
        return cleaned.toBigDecimalOrNull()
    }

    private fun fmt(v: BigDecimal): String {
        val f = DecimalFormat("#,##0.##", DecimalFormatSymbols(T))
        return f.format(v.setScale(2, RoundingMode.HALF_UP))
    }

    private fun say(text: String, id: String) = FastCommand(id, FastAction.Say(text), "Hesapla", "")

    // ---- Saat: alarm, hatırlatma, uyandırma ----

    private val REMIND_VERBS = setOf("hatırlat", "hatırlatır", "hatırlatsana", "hatırlatın", "hatırlatabilir", "hatırlatıver")
    private val WAKE_VERBS = setOf("uyandır", "uyandırır", "uyandırsana", "uyandırın", "uyandırabilir")
    private val ALARM_VERBS = setOf("kur", "kurun", "kurar", "kurabilir", "kursana", "ayarla", "ayarlar", "ayarlayabilir", "koy", "koyar", "ekle", "ekler")
    private val NOT_CLOCK = setOf("dk", "saate", "saatte", "saatlik", "günde", "ay", "ayın", "aya", "ayda", "gelecek", "önümüzdeki", "öbür", "ertesi")
    private val NOT_CLOCK_START = listOf("dakika", "saniye", "hafta")
    private val PART_WORDS = setOf("saat", "sabah", "akşam", "gece", "öğle", "öğlen", "sonra")
    private val TIME_MARKERS = setOf(
        "saat", "sabah", "akşam", "öğle", "öğlen", "öğleden", "sonra", "gece", "yarın", "bugün", "her", "gün", "günü", "hergün",
        "buçuk", "buçukta", "buçuğa", "de", "da", "te", "ta", "beni", "bana", "alarm", "alarmı", "alarmını", "için", "olarak", "diye",
    )

    /**
     * "Her gün saat 9'da ilacımı hatırlat", "yarın sabah 7'de beni uyandır", "alarm kur saat 7",
     * "sabah yediye alarm kur", "akşam 8 buçukta ilaç alarmı kur".
     */
    private fun timeIntent(words: List<String>): FastCommand? {
        val remind = words.any { it in REMIND_VERBS }
        val wake = words.any { it in WAKE_VERBS }
        val alarm = words.any { w -> w.startsWith("alarm") || w == "çalar" } && words.any { it in ALARM_VERBS }
        if (!remind && !wake && !alarm) return null
        if (words.size > 10) return null
        // Alarm gün, tarih ve süre bilmez: "cuma günü", "haftaya", "10 dakikaya", "8 saatte bir" yanlış saate kurulurdu.
        if (words.any { w -> CalendarParser.isWeekday(w) || w in NOT_CLOCK || NOT_CLOCK_START.any(w::startsWith) }) return null
        val tokens = joinNumberWords(words.filter { it !in FastPath.QUESTION })
        var hour: Int? = null
        var minute = 0
        val label = mutableListOf<String>()
        for ((i, w) in tokens.withIndex()) {
            val m = FastPath.TIME.matchEntire(w)
            val nw = numberWord(w)
            // "Yarın 2 ilacımı hatırlat": eksiz ve saat sözcüksüz sayı saat değildir.
            if (remind && hour == null && (w.all(Char::isDigit) || w in UNITS_WORDS) && tokens.getOrNull(i - 1) !in PART_WORDS && tokens.getOrNull(i + 1)?.startsWith("buçu") != true) return null
            when {
                m != null -> {
                    if (hour != null) return null
                    hour = m.groupValues[1].toInt()
                    minute = m.groupValues[2].ifEmpty { "0" }.toInt()
                }
                nw != null && hour == null && nw in 0..23 -> hour = nw
                w.startsWith("buçu") -> minute = 30
                w in TIME_MARKERS || w in REMIND_VERBS || w in WAKE_VERBS || w in ALARM_VERBS || w.startsWith("alarm") || w == "çalar" -> Unit
                else -> label += w
            }
        }
        var h = hour ?: return null
        if (h > 23 || minute > 59 || label.size > 4) return null
        val evening = "akşam" in tokens || ("öğleden" in tokens && "sonra" in tokens) || ("gece" in tokens && h in 6..11)
        if (evening && h < 12) h += 12
        if (h == 12 && ("gece" in tokens || "akşam" in tokens)) h = 0
        if (("öğle" in tokens || "öğlen" in tokens) && h in 1..5) h += 12
        // "Saat 3'te ilacımı hatırlat" gündüz söylenir (takvimdeki kuralla aynı); uyandırma ve alarm sabaha kurulur.
        if (remind && !wake && h in 1..5 && label.none { it.startsWith("namaz") || it.startsWith("sahur") } && tokens.none { it in PART_WORDS - "saat" }) h += 12
        val tomorrow = "yarın" in tokens
        val daily = "hergün" in tokens || ("her" in tokens && tokens.any { it == "gün" || it == "sabah" || it == "akşam" || it == "gece" })
        val name = when {
            label.any { it.startsWith("ilac") || it.startsWith("ilaç") || it.startsWith("hap") } -> "İlaç zamanı"
            label.isEmpty() -> if (remind) "Hatırlatma" else null
            else -> label.joinToString(" ").replaceFirstChar { it.titlecase(T) }
        }
        if (!remind && !wake && label.isNotEmpty() && name != "İlaç zamanı") return null // "alarm kur" cümlesinde anlamadığımız sözcük var
        val time = "%02d:%02d".format(h, minute)
        if (name == null && !daily) {
            return FastCommand("alarm:$time", FastAction.SetAlarm(h, minute, tomorrow = tomorrow), "$time için alarm kur", "Alarm $time için kuruldu.")
        }
        val repeat = if (daily) "Her gün " else ""
        val what = name?.let { " \"$it\" alarmı" } ?: " alarm"
        return FastCommand(
            "alarm:$time",
            FastAction.SetAlarm(h, minute, name, daily, tomorrow = tomorrow),
            "$repeat$time için$what kur".replaceFirstChar { it.titlecase(T) },
            "$repeat$time için$what kuruldu.".replaceFirstChar { it.titlecase(T) },
        )
    }

    private val UNITS_WORDS = mapOf(
        "sıfır" to 0, "bir" to 1, "iki" to 2, "üç" to 3, "dört" to 4, "dörd" to 4, "beş" to 5, "altı" to 6, "yedi" to 7,
        "sekiz" to 8, "dokuz" to 9, "on" to 10, "yirmi" to 20,
    )
    private val NUMBER_SUFFIXES = listOf("'ye", "'ya", "'e", "'a", "'de", "'da", "'te", "'ta", "ye", "ya", "de", "da", "te", "ta", "e", "a", "")

    internal fun isBareNumber(word: String) = word.all(Char::isDigit) || word in UNITS_WORDS

    /** "yedi", "yediye", "sekizde", "dörde", "on bir" → sayı (yalnızca 0-23). */
    internal fun numberWord(word: String): Int? {
        for (suffix in NUMBER_SUFFIXES) {
            if (!word.endsWith(suffix)) continue
            val base = word.removeSuffix(suffix)
            UNITS_WORDS[base]?.let { return it }
            // "onbir", "yirmiüç"
            for (tens in listOf("on", "yirmi")) {
                if (base.startsWith(tens) && base.length > tens.length) {
                    val unit = UNITS_WORDS[base.removePrefix(tens)] ?: continue
                    if (unit in 1..9) return UNITS_WORDS.getValue(tens) + unit
                }
            }
        }
        return null
    }

    /** "on bir" → "onbir", "yirmi üçe" → "yirmiüçe" (sayı sözcüklerini birleştirir). */
    private fun joinNumberWords(words: List<String>): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val w = words[i]
            if ((w == "on" || w == "yirmi") && i + 1 < words.size && numberWord(words[i + 1])?.let { it in 1..9 } == true) {
                out += w + words[i + 1]
                i += 2
            } else {
                out += w
                i++
            }
        }
        return out
    }

    // ---- YouTube ----

    private val PLAY_VERBS = setOf("aç", "açar", "açsana", "ara", "arar", "dinle", "dinlet", "dinlemek", "izle", "izlet", "göster", "çal", "çalar", "çalsana", "oynat", "bul", "koy")
    private val MEDIA_WORDS = Regex("^(şarkı|türkü|türküsü|türkü|müzik|klip|video|film|dizi|şiir|marş|ilahi|kuran|kur'an|sure|radyo)\\p{L}*$")

    /** "YouTube'da Neşet Ertaş aç", "Neşet Ertaş türküsü çal", "Barış Manço dinle", "Kuran dinle". */
    private fun youtube(raw: String, words: List<String>): FastCommand? {
        if (words.size < 2 || words.size > 10) return null
        val verb = words.last()
        if (verb !in PLAY_VERBS) return null
        val tokens = raw.split(Regex("\\s+")).toMutableList()
        tokens[tokens.lastIndex] = tokens.last().trimEnd('.', '!', '?')
        val first = FastPath.normalize(tokens.first()).replace("'", "")
        val query: String = when {
            first.startsWith("youtube") || first.startsWith("yutup") || first.startsWith("youtup") -> tokens.subList(1, tokens.size - 1).withoutDiye().joinToString(" ")
            words.size >= 3 && words[words.size - 2].replace("'", "").let { it.startsWith("youtube") } -> tokens.subList(0, tokens.size - 2).joinToString(" ")
            verb in setOf("dinle", "dinlet", "izle", "izlet") -> tokens.subList(0, tokens.size - 1).joinToString(" ")
            verb in setOf("aç", "çal", "çalar", "çalsana", "açsana", "oynat", "koy") && words.dropLast(1).any { MEDIA_WORDS.matches(it) } &&
                words.size >= 3 -> tokens.subList(0, tokens.size - 1).joinToString(" ")
            else -> return null
        }.trim().trim('"', '\'', '“', '”')
        if (query.isBlank() || query.length > 80) return null
        // "müzik çal" → müzik uygulaması (aşağıda); "radyo aç" → canlı radyo araması.
        if (FastPath.normalize(query) in setOf("müzik", "müziği", "bir müzik", "radyo", "radyoyu")) return null
        return FastCommand("youtube", FastAction.YouTube(query), "YouTube'da \"$query\" ara", "YouTube'da \"$query\" açıldı.")
    }

    // ---- Harita ----

    private val FROM = Regex(".{2,}(dan|den|tan|ten)$")
    private val GO_PHRASES = listOf(
        listOf("yol", "tarifi"), listOf("yol", "tarifini"), listOf("nasıl", "giderim"), listOf("nasıl", "gidilir"),
        listOf("nasıl", "gideceğim"), listOf("götür"), listOf("yolu", "göster"),
    )

    /** "Eve yol tarifi", "Hastaneye nasıl giderim", "Haritada Kadıköy'ü göster", "Neredeyim?", "Konumumu göster". */
    private fun navigate(raw: String, words: List<String>): FastCommand? {
        if (words.size > 8) return null
        if (words == listOf("neredeyim") || words == listOf("ben", "neredeyim") ||
            (words.size <= 3 && words.any { it.startsWith("konumum") } && words.last() in setOf("göster", "aç", "bul", "nerede"))
        ) {
            return FastCommand("map:me", FastAction.ShowMap(null), "Haritada konumunuzu göster", "Harita açıldı; mavi nokta bulunduğunuz yer.")
        }
        val tokens = raw.split(Regex("\\s+"))
        if (tokens.size != words.size) return null // dolgu sözcükleri varsa ham metinle hizalanamaz
        // "Haritada X göster/bul/aç"
        if (words.first().startsWith("harita") && words.size >= 3 && words.last() in setOf("göster", "bul", "aç", "ara")) {
            val q = tokens.subList(1, tokens.size - 1).withoutDiye().joinToString(" ")
            return FastCommand("map:search", FastAction.ShowMap(q), "Haritada \"$q\" göster", "Haritada \"$q\" açıldı.")
        }
        for (phrase in GO_PHRASES) {
            if (words.size <= phrase.size || words.takeLast(phrase.size) != phrase) continue
            val destTokens = tokens.subList(0, tokens.size - phrase.size)
            // "Haritalarda …", "işten eve …": başlangıç yeri ya da uygulama adı hedefe karışır, modele bırakılır.
            if (words.first().startsWith("harita") || words.take(destTokens.size - 1).any { FROM.containsMatchIn(it) }) return null
            val dest = dative(destTokens.joinToString(" "))
            if (dest.isBlank() || dest.length > 60) return null
            if (FastPath.normalize(dest) in setOf("geri", "ana ekran", "ana sayfa")) return null
            return FastCommand("map:navigate", FastAction.Navigate(dest), "\"$dest\" için yol tarifi aç", "\"$dest\" için yol tarifi açıldı.")
        }
        return null
    }

    /** "Kadıköy'e" → "Kadıköy", "eve" → "ev", "hastaneye" → "hastane", "markete" → "market". */
    private fun dative(text: String): String {
        val t = text.trim()
        if ('\'' in t || '’' in t) return t.substringBeforeLast('\'').substringBeforeLast('’')
        val lower = t.lowercase(T)
        return when {
            lower.endsWith("ye") || lower.endsWith("ya") -> t.dropLast(2)
            lower == "eve" -> t.dropLast(1)
            lower.endsWith("e") || lower.endsWith("a") -> t.dropLast(1)
            else -> t
        }
    }

    // ---- İnternetten bilgi ----

    /** "Dolar kaç?", "altın fiyatı", "haberleri göster", "son depremler", "X ne demek". */
    private fun infoSearch(words: List<String>): FastCommand? {
        if (words.size > 6) return null
        fun s(q: String, done: String) = FastCommand("search", FastAction.WebSearch(q), "İnternette \"$q\" ara", done)
        val has = { prefix: String -> words.any { it.startsWith(prefix) } }
        val asking = words.size <= 4
        return when {
            has("dolar") && asking -> s("dolar kuru", "Dolar kuru için arama açıldı.")
            (has("euro") || has("avro")) && asking -> s("euro kuru", "Euro kuru için arama açıldı.")
            has("sterlin") && asking -> s("sterlin kuru", "Sterlin kuru için arama açıldı.")
            has("döviz") && asking -> s("döviz kurları", "Döviz kurları için arama açıldı.")
            has("altın") && asking -> s(if (has("çeyrek")) "çeyrek altın fiyatı" else "gram altın fiyatı", "Altın fiyatları için arama açıldı.")
            (has("haber") && words.size <= 3 && words.none { it == "ver" }) || words.zipWithNext().any { (a, b) -> a == "son" && b.startsWith("dakika") } -> s("son dakika haberleri", "Son dakika haberleri açıldı.")
            has("deprem") && asking -> s("son depremler", "Son depremler için arama açıldı.")
            has("maç") && (has("sonuç") || has("skor")) -> s("maç sonuçları", "Maç sonuçları için arama açıldı.")
            has("radyo") && words.size <= 3 -> s("canlı radyo dinle", "Canlı radyo için arama açıldı.")
            words.size in 2..5 && words.takeLast(2) == listOf("ne", "demek") ->
                words.dropLast(2).joinToString(" ").let { s("$it ne demek", "\"$it\" ne demek araması açıldı.") }
            else -> null
        }
    }

    // ---- Çeviri ----

    private val LANGS = mapOf(
        "ingilizce" to ("en" to "İngilizce"), "almanca" to ("de" to "Almanca"), "fransızca" to ("fr" to "Fransızca"),
        "arapça" to ("ar" to "Arapça"), "rusça" to ("ru" to "Rusça"), "ispanyolca" to ("es" to "İspanyolca"),
        "italyanca" to ("it" to "İtalyanca"), "türkçe" to ("tr" to "Türkçe"), "farsça" to ("fa" to "Farsça"),
    )

    /** "'Günaydın'ı İngilizceye çevir", "teşekkür ederim almancaya çevir". */
    private fun translate(raw: String, words: List<String>): FastCommand? {
        if (words.size < 3 || words.last() !in setOf("çevir", "çevirir", "çevirsene", "tercüme")) return null
        val langWord = words[words.size - 2]
        val lang = LANGS.entries.firstOrNull { langWord.startsWith(it.key) }?.value ?: return null
        val tokens = raw.split(Regex("\\s+"))
        if (tokens.size < 3) return null
        var text = tokens.subList(0, tokens.size - 2).joinToString(" ").trim()
        // Tırnak ve ekleri temizle: "'Günaydın'ı" → Günaydın
        text = text.replace(Regex("^[\"'“”‘’«»]+"), "").replace(Regex("[\"'“”‘’«»]+\\p{L}{0,3}$"), "")
        if (text.isBlank() || text.length > 200) return null
        return FastCommand("translate", FastAction.Translate(text, lang.first, lang.second), "\"$text\" ifadesini ${lang.second}ye çevir", "Çeviri açıldı.")
    }

    // ---- İsimle arama ----

    internal val RELATIONS = listOf(
        "anne", "baba", "kız", "oğl", "oğul", "eş", "karı", "koca", "torun", "abla", "ağabey", "abi", "kardeş", "teyze", "hala",
        "dayı", "amca", "yenge", "enişte", "gelin", "damat", "dede", "nine", "babaanne", "anneanne", "kayınvalide", "kaynana",
        "komşu", "doktor", "hemşire", "bakıcı",
    )
    private val NOT_A_PERSON = setOf(
        "internet", "google", "eczane", "hastane", "taksi", "market", "restoran", "otel", "polis", "itfaiye", "ambulans", "hava",
        "namaz", "ezan", "haber", "dolar", "altın", "telefon", "numara", "kişi", "rehber", "youtube", "yol", "harita",
    )

    /**
     * "Ahmet'i ara", "kızımı ara", "Ayşe teyzeyi ara", "annemi arar mısın". Bilinmeyen tek bir büyük harfli ad
     * ("Mehmet ara") da kabul edilir; rehberde yoksa internette aranır.
     */
    private fun callContact(raw: String, words: List<String>): FastCommand? {
        if (words.size !in 2..4 || words.last() !in setOf("ara", "arar", "arasana", "arayabilir", "arayın", "arıyor")) return null
        val obj = words.dropLast(1)
        if (obj.any { w -> w.any(Char::isDigit) }) return null
        if (obj.any { w -> NOT_A_PERSON.any { w.replace("'", "").startsWith(it) } }) return null
        if (obj.joinToString(" ").let { o -> FastPath.FEATURES.any { o == it || o.startsWith("$it ") } }) return null
        val tokens = raw.split(Regex("\\s+")).filter { FastPath.normalize(it).isNotEmpty() && FastPath.normalize(it) !in FastPath.FILLER }
        val objTokens = tokens.take(obj.size)
        val apostrophe = objTokens.any { '\'' in it || '’' in it }
        val relation = obj.any { w -> RELATIONS.any { r -> w.startsWith(r) } }
        val properName = obj.size == 1 && objTokens.first().first().isUpperCase()
        if (!apostrophe && !relation && !properName) return null

        // Ek atılmış ad: "Ahmet'i" → "Ahmet", "kızımı" → "kızım", "teyzeyi" → "teyze".
        val display = objTokens.mapIndexed { i, t -> if (i == objTokens.lastIndex) stripAccusative(t) else t }.joinToString(" ")
        val base = display.lowercase(T)
        val candidates = buildList {
            add(display)
            // "kızım" → "kız", "annem" → "anne", "oğlum" → "oğul"/"oğlum"
            val possessive = Regex("(ım|im|um|üm|m)$")
            if (relation && possessive.containsMatchIn(base)) {
                val root = base.replace(possessive, "")
                add(root)
                if (root == "oğl") add("oğul")
                add("${root}cim"); add("${root}cığım"); add("${root}ciğim")
            }
        }.distinct()
        return FastCommand(
            "call:contact",
            FastAction.CallContact(display, candidates, searchIfMissing = properName && !apostrophe && !relation),
            "Rehberde \"$display\" kişisini bul ve tuşla",
            "\"$display\" tuşlandı. Aramak için yeşil düğmeye dokunun.",
        )
    }

    private fun stripAccusative(token: String): String {
        val t = token.trimEnd('.', '!', '?', ',')
        if ('\'' in t) return t.substringBefore('\'')
        if ('’' in t) return t.substringBefore('’')
        val lower = t.lowercase(T)
        for (suffix in listOf("yı", "yi", "yu", "yü", "ı", "i", "u", "ü")) {
            if (lower.endsWith(suffix) && t.length > suffix.length + 2) return t.dropLast(suffix.length)
        }
        return t
    }

    // ---- Müzik ----

    private fun music(words: List<String>): FastCommand? {
        if (words.size == 2 && words[0] in setOf("müzik", "müziği", "şarkı") && words[1] in setOf("aç", "çal", "çalar", "açsana", "çalsana", "dinlet")) {
            return FastCommand("open:music", FastAction.OpenApp("music"), "Müzik uygulamasını aç", "Müzik uygulaması açıldı.")
        }
        return null
    }
}
