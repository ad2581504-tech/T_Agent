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
        if (words.isEmpty()) return null
        inBrowser(raw)?.let { return it }
        if ("ve" in words) return null
        return media(words) ?: website(raw, words) ?: CalendarParser.parse(raw) ?: contact(raw) ?: video(words) ?: deviceVersion(words)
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
        "tübitak" to "https://tubitak.gov.tr", "ptt" to "https://www.ptt.gov.tr", "wikipedia" to "https://tr.wikipedia.org",
        "google" to "https://www.google.com", "youtube" to "https://www.youtube.com", "vikipedi" to "https://tr.wikipedia.org",
    )
    /** Telefonda uygulaması olan siteler "aç" ile uygulama olarak açılır; yalnızca "gir/git" ile site. */
    private val APP_SITES = setOf("google", "youtube", "ptt")
    private val GO = setOf("git", "gir", "girer", "gidebilir")

    private fun website(raw: String, words: List<String>): FastCommand? {
        if (words.size > 5 || words.last() !in OPEN_OR_GO) return null
        val domain = DOMAIN.find(raw.split(' ').first().lowercase(T).trim())?.groupValues?.get(1)?.takeIf { words.size <= 4 }
        if (domain != null) return openUrl("https://$domain")
        val name = siteName(words.dropLast(1))
        val saysSite = words.size >= 3 && words[words.size - 2].startsWith("site")
        // "e-Devlet'e gir", "MHRS'yi aç": ad + ek + fiil.
        val known = KNOWN_SITES[name]?.takeIf { saysSite || words.size == 2 && (words.last() in GO || name !in APP_SITES) }
        if (known != null) return openUrl(known)
        // Adresini bilmediğimiz site tahmin edilmez, adıyla aranır.
        return if (saysSite && "web" !in name.split(' ')) searchFor(name, inChrome = false) else null
    }

    /** "tübitak sitesini" → "tübitak", "e-devlet'e" → "e-devlet". */
    private fun siteName(words: List<String>): String =
        words.dropLastWhile { it.startsWith("site") || it == "web" || it == "internet" }.joinToString(" ").substringBefore('\'')

    private fun openUrl(url: String, inChrome: Boolean = false): FastCommand {
        val host = url.removePrefix("https://")
        return FastCommand("web:open", FastAction.OpenUrl(url, inChrome), "$host sitesini aç", "$host açıldı.")
    }

    private fun searchFor(query: String, inChrome: Boolean) =
        FastCommand("search", FastAction.WebSearch(query, inChrome), "İnternette \"$query\" ara", "\"$query\" için arama açıldı.")

    // ---- Tarayıcı adıyla: "Chrome'da TÜBİTAK sitesini aç", "Chrome aç, TÜBİTAK araması yap" ----
    private val BROWSER = Regex("^(chrome|krom|tarayıcı|internet)('?\\p{L}{0,4})$")
    private val BROWSER_PLACE = Regex("^'?(?:n?[dt][ae]n?)$")
    private val SEARCH_VERBS = setOf("ara", "arar", "arat", "aratır", "arayabilir", "arasana")
    /** Tarayıcının kendi işleri (yeni sekme, geçmiş…) hazır komut değildir. */
    private val BROWSER_CHORES = listOf("sekme", "geçmiş", "indir", "yer im", "ayar", "pencere", "çerez")

    private fun inBrowser(raw: String): FastCommand? {
        val tokens = raw.split(Regex("\\s+"))
        val norm = tokens.map { FastPath.normalize(it) }
        val m = BROWSER.find(norm[0]) ?: return null
        val chrome = m.groupValues[1] == "chrome" || m.groupValues[1] == "krom"
        var i = 1
        val opens = norm.getOrNull(i) in setOf("aç", "açıp", "açarak")
        if (opens) i++ else if (!BROWSER_PLACE.matches(m.groupValues[2])) return null
        if (norm.getOrNull(i) in setOf("ve", "sonra")) i++
        val pairs = tokens.zip(norm).drop(i).filter { it.second.isNotEmpty() && it.second !in FastPath.FILLER }
            .dropLastWhile { it.second in FastPath.QUESTION }
        val words = pairs.map { it.second }
        if (words.size !in 2..10 || words.any { it == "ve" || it == "sonra" || it == "yaz" }) return null
        if (BROWSER_CHORES.any { c -> words.joinToString(" ").contains(c) }) return null
        fun original(count: Int) = pairs.take(count).joinToString(" ") { it.first }.trim(' ', ',', '"', '\'', '“', '”', '‘', '’')
        if (words.last() in OPEN_OR_GO) {
            DOMAIN.find(pairs.first().first.lowercase(T))?.takeIf { words.size <= 3 }?.let { return openUrl("https://${it.groupValues[1]}", chrome) }
            val name = siteName(words.dropLast(1))
            KNOWN_SITES[name]?.let { return openUrl(it, chrome) }
            return if (words[words.size - 2].startsWith("site") && name.isNotBlank()) searchFor(name, chrome) else null
        }
        val count = when {
            words.last() in SEARCH_VERBS -> words.size - 1
            words.last() in setOf("yap", "yapar", "yapsana") && words[words.size - 2].startsWith("arama") -> words.size - 2
            else -> return null
        }
        val end = if (count > 1 && words[count - 1] == "diye") count - 1 else count
        return original(end).takeIf { it.isNotBlank() }?.let { searchFor(it, chrome) }
    }

    // ---- "Ayarlardan telefonun Android sürümünü bul" ----
    private val ASKS = setOf("bul", "bulur", "söyle", "söyler", "göster", "kaç", "nedir", "ne", "hangi", "bak", "öğren", "oku")

    private fun deviceVersion(words: List<String>): FastCommand? {
        if (words.size > 6 || words.none { it.startsWith("android") } || words.none { it.startsWith("sürüm") || it.startsWith("versiyon") }) return null
        if (words.size > 2 && words.last() !in ASKS) return null
        return FastCommand("device:version", FastAction.DeviceVersion, "Android sürümünü oku", "")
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
