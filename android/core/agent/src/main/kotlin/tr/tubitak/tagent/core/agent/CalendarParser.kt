package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * "Takvime cuma günü saat 15'e doktor randevusu ekle", "yarın 14:30 toplantı takvime ekle",
 * "takvime 25 Aralık saat 10'da diş hekimi ekle". Tarih ya da saat anlaşılamazsa görev modele gider.
 */
internal object CalendarParser {
    private val T = FastPath.TURKISH

    private val DAYS = listOf( // uzun ad önce: "cumartesi" "cuma" sanılmasın
        "pazartesi" to DayOfWeek.MONDAY, "cumartesi" to DayOfWeek.SATURDAY, "çarşamba" to DayOfWeek.WEDNESDAY, "perşembe" to DayOfWeek.THURSDAY,
        "salı" to DayOfWeek.TUESDAY, "cuma" to DayOfWeek.FRIDAY, "pazar" to DayOfWeek.SUNDAY,
    )
    private val MONTHS = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık")
    private val CASE = setOf("", "a", "e", "ı", "i", "u", "ü", "ya", "ye", "yı", "yi", "da", "de", "ta", "te", "nda", "nde")
    /** Başlıkta kalırsa tarihin anlaşılmadığını gösteren sözcükler. */
    private val UNCLEAR = setOf(
        "hafta", "haftaya", "haftası", "ay", "aya", "ayın", "ayda", "yıl", "yıla", "seneye", "kala", "geçe", "çeyrek", "her", "sonra", "önce", "gelecek", "önümüzdeki", "öbür", "ertesi",
    )
    private val ADD_VERBS = setOf("ekle", "ekler", "eklesene", "ekleyin", "ekleyebilir", "kaydet", "kaydeder", "yaz", "yazar", "koy", "koyar", "oluştur", "oluşturur")

    fun parse(goal: String, now: LocalDateTime = LocalDateTime.now()): FastCommand? {
        // "takvime ekle: yarın…" biçimi; "14:30" içindeki iki nokta ayırıcı değildir.
        val colon = Regex("(?<!\\d):|:(?!\\d)").find(goal)?.range?.first
        val body = if (colon == null) goal else goal.substring(colon + 1)
        val all = goal.split(Regex("\\s+")).map { FastPath.normalize(it).trim(':') }
        if (all.none { it.startsWith("takvim") } || all.none { it in ADD_VERBS }) return null

        val raw = body.split(Regex("\\s+")).filter { FastPath.normalize(it).isNotEmpty() }
        val w = raw.map { FastPath.normalize(it) }
        val title = mutableListOf<String>()
        val today = now.toLocalDate()
        var afterDate = -1 // tarihten hemen sonraki sözcük: "15 Ocak Cuma"
        var midnight = false
        /** "cuma namazı", "sabah sporu": gün sözcüğü başlığın da parçası (ardından iyelikli son sözcük geliyor). */
        fun inTitle(k: Int) = w.getOrNull(k + 1)?.let { n -> n.length > 3 && n.last() in "ıiuü" && !n.startsWith("gün") && n !in ADD_VERBS } == true &&
            w.drop(k + 2).all { it in ADD_VERBS || it in FastPath.QUESTION || it in FastPath.FILLER || it.startsWith("takvim") }
        var date: LocalDate? = null
        var weekday: DayOfWeek? = null
        var nextWeek = false
        var strictlyLater = false
        var hour: Int? = null
        var minute = 0
        var part: String? = null
        var i = 0

        fun isGun(k: Int) = w.getOrNull(k)?.substringBefore('\'')?.startsWith("gün") == true
        while (i < w.size) {
            val word = w[i]
            val next = w.getOrNull(i + 1)
            val dated = date != null || weekday != null
            val day = if (dated) null else dayOf(word)
            val number = word.toIntOrNull()
            val count = number ?: FastPathMore.numberWord(word)
            val month = next?.let { n -> MONTHS.indexOfFirst { matches(n, it) } + 1 } ?: 0
            when {
                word.startsWith("takvim") || word in FastPath.FILLER || word in FastPath.QUESTION -> Unit
                word in ADD_VERBS && (i == w.lastIndex || w.drop(i + 1).all { it in FastPath.QUESTION || it.startsWith("takvim") } || i > 0 && w[i - 1].startsWith("takvim")) -> Unit
                !dated && matches(word, "bugün") -> date = today.plusDays(if (nextWeek) 7 else 0)
                !dated && matches(word, "yarın") -> date = today.plusDays(if (nextWeek) 8 else 1)
                !dated && (word == "öbür" || word == "ertesi") && isGun(i + 1) -> { date = today.plusDays(2); i++ }
                !dated && word == "haftaya" -> nextWeek = true
                !dated && word in setOf("gelecek", "önümüzdeki") && next == "hafta" -> { nextWeek = true; i++ }
                !dated && word in setOf("gelecek", "önümüzdeki", "bu") && next != null && dayOf(next) != null -> strictlyLater = word != "bu"
                day != null -> {
                    weekday = day
                    if (isGun(i + 1)) i++ else if (inTitle(i)) title += raw[i]
                }
                i == afterDate && dayOf(word) != null -> if (isGun(i + 1)) i++
                !dated && number != null && month > 0 -> {
                    val year = w.getOrNull(i + 2)?.toIntOrNull()?.takeIf { it in 2000..2100 }
                    val d = runCatching { LocalDate.of(year ?: today.year, month, number) }.getOrNull() ?: return null
                    if (year != null && d < today) return null
                    date = if (d < today) d.plusYears(1) else d
                    i += if (year != null) 2 else 1
                    afterDate = i + 1
                }
                !dated && count != null && next in setOf("gün", "hafta") && w.getOrNull(i + 2)?.startsWith("sonra") == true -> {
                    date = today.plusDays(count.toLong() * if (next == "hafta") 7 else 1)
                    i += 2
                }
                word == "öğleden" && next == "sonra" -> { part = "akşam"; i++ }
                word in setOf("sabah", "akşam", "gece", "öğle", "öğlen") -> {
                    part = word
                    // "akşam yemeği" başlığın parçasıdır.
                    if (next != null && (next.startsWith("yeme") || next.startsWith("namaz") || next.startsWith("kahvaltı") || inTitle(i))) title += raw[i]
                }
                word == "saat" -> {
                    // "saat on bire": iki sözcüklü sayı
                    val pair = if (next == "on" || next == "yirmi") w.getOrNull(i + 2)?.let { FastPathMore.numberWord(next + it) } else null
                    if (pair != null) i++
                    val t = pair?.let { it to 0 } ?: next?.let(::timeOf) ?: next?.let { FastPathMore.numberWord(it) }?.let { it to 0 }
                    if (t == null || hour != null) return null
                    hour = t.first; minute = t.second; i++
                    if (w.getOrNull(i + 1)?.startsWith("buçu") == true) { minute = 30; i++ }
                }
                hour == null && timeOf(word) != null && (':' in word || '\'' in word || part != null) -> {
                    val t = timeOf(word)!!
                    hour = t.first; minute = t.second
                    if (next?.startsWith("buçu") == true) { minute = 30; i++ }
                }
                // "yarın akşam on birde ilaç"
                hour == null && part != null && (word == "on" || word == "yirmi") && next?.let { FastPathMore.numberWord(it) } in 1..9 -> {
                    hour = FastPathMore.numberWord(word + next)
                    i++
                    if (w.getOrNull(i + 1)?.startsWith("buçu") == true) { minute = 30; i++ }
                }
                // "yarın akşam yedide yemek"
                hour == null && part != null && count != null && !FastPathMore.isBareNumber(word) -> {
                    hour = count
                    if (next?.startsWith("buçu") == true) { minute = 30; i++ }
                }
                else -> title += raw[i]
            }
            i++
        }
        // Tarih ya da saatten anlaşılmayan parça başlıkta kaldıysa "bugün" diye tahmin edilmez.
        if (title.any { t -> FastPath.normalize(t).let { it in UNCLEAR || it.startsWith("haftan") || Regex("\\d{1,2}'.*|\\d{1,2}[:/-]\\d{1,2}.*").matches(it) } || Regex("\\d{1,2}[./]\\d{1,2}.*").matches(t) }) return null

        var h = hour
        if (h != null) {
            if (h > 23 || minute > 59) return null
            when {
                h == 12 && part in setOf("gece", "akşam") -> { h = 0; midnight = true }
                h >= 12 -> Unit
                part == "akşam" || part == "gece" && h >= 6 || part in setOf("öğle", "öğlen") && h in 1..5 -> h += 12
                // "Saat 3'te doktor" gündüz söylenir; hangi saatin yazılacağı onay sorusunda görünür.
                part == null && h in 1..6 -> h += 12
            }
        }
        weekday?.let { d ->
            date = when {
                nextWeek -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(TemporalAdjusters.nextOrSame(d))
                strictlyLater -> today.with(TemporalAdjusters.next(d))
                today.dayOfWeek == d && h != null && !midnight && now.toLocalTime() >= java.time.LocalTime.of(h, minute) -> today.plusWeeks(1)
                else -> today.with(TemporalAdjusters.nextOrSame(d))
            }
        }
        if (date == null && nextWeek) date = today.plusWeeks(1)
        // Gün söylenmediyse ve saat geçtiyse yarındır; "gece 12" o günün bitimidir.
        if (date == null && h != null && !midnight && now.toLocalTime() >= java.time.LocalTime.of(h, minute)) date = today.plusDays(1)
        if (midnight) date = (date ?: today).plusDays(1)
        val name = title.joinToString(" ").trim(' ', ',', '.', '-', ':', '"', '\'', '“', '”')
            .removeSuffix(" için").removeSuffix(" diye").removeSuffix(" olarak").trim()
        if (name.length < 2) return null

        val offset = ChronoUnit.DAYS.between(today, date ?: today).toInt()
        val dayTr = when (offset) {
            0 -> "bugün"
            1 -> "yarın"
            else -> ""
        }
        val dateTr = today.plusDays(offset.toLong()).format(DateTimeFormatter.ofPattern("d MMMM EEEE", T))
        val whenTr = listOf(dayTr, dateTr, h?.let { "%02d:%02d".format(it, minute) } ?: "tüm gün").filter { it.isNotEmpty() }.joinToString(", ")
        return FastCommand(
            "calendar:add",
            FastAction.CalendarEvent(name, offset, h, minute),
            "Takvime ekle: $name ($whenTr)",
            "\"$name\" takvime eklendi ($whenTr).",
        )
    }

    internal fun isWeekday(word: String): Boolean = DAYS.any { word.startsWith(it.first) }

    private fun matches(word: String, name: String): Boolean =
        word.startsWith(name) && word.removePrefix(name).removePrefix("'") in CASE

    private fun dayOf(word: String): DayOfWeek? = DAYS.firstOrNull { matches(word, it.first) }?.second

    private fun timeOf(word: String): Pair<Int, Int>? =
        FastPath.TIME.matchEntire(word)?.let { it.groupValues[1].toInt() to it.groupValues[2].ifEmpty { "0" }.toInt() }
}
