package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand

/**
 * Ek hazır komutlar (modele sorulmaz): müzik kontrolü, web sitesi açma,
 * takvime etkinlik, rehbere kişi, video çekme. [FastPath] ile aynı ilke: emin olunmayan
 * her cümle modele gider.
 */
internal object FastPathExtra {
    private val T = FastPath.TURKISH

    private val OPEN_OR_GO = setOf("aç", "açın", "açar", "açabilir", "açsana", "ac", "göster", "git", "gir", "girer", "gidebilir")

    fun match(goal: String): FastCommand? {
        val raw = goal.trim().trimEnd('.', '!', '?', ' ')
        if (raw.isEmpty() || raw.length > 140 || '\n' in raw) return null
        val norm = FastPath.normalize(raw)
        val words = norm.split(' ').filter { it.isNotEmpty() && it !in FastPath.FILLER }.toMutableList()
        while (words.isNotEmpty() && words.last() in FastPath.QUESTION) words.removeAt(words.lastIndex)
        if (words.isEmpty() || "ve" in words) return null
        return media(words) ?: website(raw, words) ?: calendar(raw, words) ?: contact(raw) ?: video(words)
    }

    // ---- Müzik / medya: "müziği durdur", "sonraki şarkı", "şarkıyı geç", "müziğe devam et" ----
    private fun media(words: List<String>): FastCommand? {
        if (words.size > 4) return null
        val text = words.joinToString(" ")
        val media = listOf("müzi", "şarkı", "parça", "video", "çalanı", "çalan")
        if (media.none { text.contains(it) }) return null
        val kind = when {
            Regex("(sonraki|geç|atla|ileri)").containsMatchIn(text) -> FastAction.MediaKind.Next
            Regex("(önceki|geri al|başa)").containsMatchIn(text) -> FastAction.MediaKind.Previous
            Regex("(durdur|duraklat|kapat|sustur|beklet)").containsMatchIn(text) -> FastAction.MediaKind.Pause
            Regex("(devam|sürdür|oynat|başlat)").containsMatchIn(text) -> FastAction.MediaKind.Play
            else -> return null
        }
        val (intent, done) = when (kind) {
            FastAction.MediaKind.Next -> "Sonraki şarkıya geç" to "Sonraki şarkıya geçildi."
            FastAction.MediaKind.Previous -> "Önceki şarkıya dön" to "Önceki şarkıya dönüldü."
            FastAction.MediaKind.Pause -> "Müziği durdur" to "Müzik durduruldu."
            FastAction.MediaKind.Play -> "Müziği sürdür" to "Müzik çalmaya devam ediyor."
        }
        return FastCommand("media:${kind.name.lowercase()}", FastAction.Media(kind), intent, done)
    }

    // ---- Web sitesi: "hurriyet.com.tr'yi aç", "e-devlet sitesine git" ----
    private val DOMAIN = Regex("^((?:[a-z0-9-]+\\.)+(?:com|net|org|gov|edu|tr|io|tv|info))(?:['’]\\p{L}*)?$")
    private val KNOWN_SITES = mapOf(
        "e-devlet" to "https://www.turkiye.gov.tr", "edevlet" to "https://www.turkiye.gov.tr",
        "mhrs" to "https://www.mhrs.gov.tr", "e-nabız" to "https://enabiz.gov.tr", "enabız" to "https://enabiz.gov.tr",
        "e-okul" to "https://e-okul.meb.gov.tr", "eokul" to "https://e-okul.meb.gov.tr", "eba" to "https://www.eba.gov.tr",
        "google" to "https://www.google.com", "youtube" to "https://www.youtube.com", "vikipedi" to "https://tr.wikipedia.org",
    )
    /** Telefonda uygulaması olan siteler "aç" ile uygulama olarak açılır; yalnızca "gir/git" ile site. */
    private val APP_SITES = setOf("google", "youtube")
    private val GO = setOf("git", "gir", "girer", "gidebilir")

    private fun website(raw: String, words: List<String>): FastCommand? {
        if (words.size > 4 || words.last() !in OPEN_OR_GO) return null
        val first = words.first()
        val url = DOMAIN.find(raw.split(' ').first().lowercase(T).trim())?.groupValues?.get(1)?.let { "https://$it" }
            ?: if (words.size >= 2 && words[1].startsWith("site")) KNOWN_SITES[first] else null
            // "e-Devlet'e gir", "MHRS'yi aç": ad + ek + fiil.
            ?: first.substringBefore('\'').takeIf { site ->
                words.size == 2 && (words.last() in GO || site !in APP_SITES)
            }?.let { KNOWN_SITES[it] }
        url ?: return null
        val host = url.removePrefix("https://")
        return FastCommand("web:open", FastAction.OpenUrl(url), "$host sitesini aç", "$host açıldı.")
    }

    // ---- Takvim: "takvime ekle: yarın saat 10'da doktor", "yarın 14:30 toplantı takvime ekle" ----
    private val CAL_TIME = Regex("(?:saat\\s*)?(\\d{1,2})(?:[:.](\\d{2}))?(?:['’]?(?:da|de|ta|te))?")

    private fun calendar(raw: String, words: List<String>): FastCommand? {
        if (words.none { it.startsWith("takvim") }) return null
        if (words.none { it.startsWith("ekle") || it == "kaydet" || it == "yaz" || it == "koy" }) return null
        var rest = raw.substringAfter(':', "").ifBlank {
            raw.replace(Regex("(?i)takvim\\p{L}*|ekle\\p{L}*|kaydet|koy|lütfen"), " ")
        }.trim()
        val day = when {
            Regex("(?i)\\böbür\\s*gün|\\bertesi\\s*gün").containsMatchIn(rest) -> 2
            Regex("(?i)\\byarın").containsMatchIn(rest) -> 1
            else -> 0
        }
        rest = rest.replace(Regex("(?i)\\b(bugün|yarın|öbür\\s*gün|ertesi\\s*gün)\\p{L}*"), " ")
        val tm = CAL_TIME.find(rest)?.takeIf { it.value.isNotBlank() && Regex("\\d").containsMatchIn(it.value) }
        val hour = tm?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..23 }
        val minute = tm?.groupValues?.get(2)?.toIntOrNull() ?: 0
        if (tm != null) rest = rest.removeRange(tm.range)
        val title = rest.replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-', ':')
        if (title.length < 2 || hour == null && tm != null) return null
        val whenTr = listOf("bugün", "yarın", "öbür gün")[day] + (hour?.let { " %02d:%02d".format(it, minute) } ?: "")
        return FastCommand(
            "calendar:add",
            FastAction.CalendarEvent(title, day, hour, minute),
            "Takvime ekle: $title ($whenTr)",
            "Takvim \"$title\" etkinliğiyle açıldı ($whenTr). Kaydet'e dokunun.",
        )
    }

    // ---- Rehber: "rehbere ekle: Ahmet Yılmaz 0532 123 45 67" ----
    private val CONTACT = Regex("(?i)^(?:rehbere|kişilere)\\s+(?:kişi\\s+)?(?:ekle|kaydet)\\p{L}*\\s*:?\\s*(.+?)\\s+(\\+?[\\d ()-]{7,})$")

    private fun contact(raw: String): FastCommand? {
        val m = CONTACT.find(raw) ?: return null
        val name = m.groupValues[1].trim(' ', ',', ':')
        val phone = m.groupValues[2].filter { it.isDigit() || it == '+' }
        if (name.length < 2 || phone.length < 7) return null
        return FastCommand("contact:add", FastAction.AddContact(name, phone), "Rehbere ekle: $name", "Rehber \"$name\" bilgileriyle açıldı. Kaydet'e dokunun.")
    }

    // ---- Video çek ----
    private fun video(words: List<String>): FastCommand? {
        if (words.size > 3 || words.none { it.startsWith("video") }) return null
        if (words.last() !in setOf("çek", "çeker", "kaydet", "kaydeder", "al", "başlat")) return null
        return FastCommand("camera:video", FastAction.VideoCapture, "Video çekmek için kamerayı aç", "Kamera video modunda açıldı.")
    }
}
