package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand

/** Mesajın gideceği uygulama. */
enum class MessageApp(val labelTr: String, val viaTr: String) {
    Sms("Mesajlar", "SMS ile"),
    WhatsApp("WhatsApp", "WhatsApp'tan"),
}

/**
 * "Aziz'e WhatsApp'tan 'bu bir test mesajıdır' yaz", "anneme SMS at: eve geldim",
 * "Ahmet'e geliyorum diye mesaj gönder" gibi cümleleri ayrıştırır.
 *
 * Tutucu çalışır: kişi, uygulama ve metin açıkça ayrılamıyorsa `null` döner ve görev
 * yapay zekâya gider. Mesajın metni kullanıcının yazdığı gibi (büyük/küçük harf ve
 * noktalama korunarak) gönderilir.
 */
internal object MessageParser {
    private val T = FastPath.TURKISH
    private const val MAX_TEXT = 500

    private val SEND_VERBS = setOf(
        "yaz", "yazar", "yazın", "yazsana", "yazabilir", "yazıver",
        "gönder", "gönderir", "gönderin", "gönderebilir", "göndersene", "gönderiver",
        "yolla", "yollar", "yollayın", "yollasana", "yollayabilir",
        "at", "atar", "atın", "atsana", "atabilir", "atıver",
        "ilet", "iletir", "iletin", "iletebilir",
    )
    private val MESSAGE_WORDS = setOf("mesaj", "mesajı", "mesajını", "mesajla", "mesajda", "sms", "smsle", "sms'le", "sms'i", "smsi", "kısa", "yazı", "yazısını")
    private val GLUE = setOf("diye", "olarak", "şeklinde", "şunu", "şöyle")
    private val QUESTION_TAIL = setOf("mısın", "misin", "musun", "müsün", "mısınız", "misiniz", "musunuz")
    private val WHATSAPP = Regex("^(whats?app|watsap|vatsap|wp|wapp)\\p{L}*('\\p{L}*)?$")
    private val SMS_APP = Regex("^(mesajlar|sms)('?(dan|den|tan|ten|ile|le|la))?$")

    /** "-e/-a" yönelme eki: "Aziz'e", "Ayşe'ye", "Ali'ye", "Can'a". */
    private val APOSTROPHE_DATIVE = Regex("^(\\p{L}[\\p{L}.\\-]*)['’](y?[ea]|n[ea])$")

    /** Kişi olmayan yönelme biçimleri ("Not Defteri'ne", "Google'a"). */
    private val NOT_PERSON = setOf(
        "defteri", "defter", "not", "notlar", "notlarım", "notes", "keep", "takvim", "google", "chrome", "internet", "whatsapp", "telegram", "instagram",
        "facebook", "youtube", "ekran", "kutu", "mesajlar", "rehber", "gruba", "grup", "eczane", "hastane", "polis", "ambulans",
    )

    private val NOT_NAME = setOf("yarın", "bugün", "akşam", "sabah", "gece", "sonra", "ve", "defterine", "takvime", "saat")

    private val PERSON_NOUNS = setOf("kişiye", "kişisine", "kisiye", "kisisine")
    private val NAME_LABELS = setOf("adlı", "adli", "isimli", "adındaki", "adindaki", "ismindeki")

    private fun capitalize(w: String) = w.replaceFirstChar { it.titlecase(T) }

    /** Akrabalık sözcüğü + iyelik + yönelme: "anneme", "kızıma", "teyzeme", "eşime", "teyzeye". */
    private fun relationDative(word: String): String? {
        val possessive = Regex("^(.+?)(ım|im|um|üm|m)[ae]$").find(word)
        if (possessive != null) {
            val root = possessive.groupValues[1]
            val rel = FastPathMore.RELATIONS.any { root.startsWith(it) || "$root${possessive.groupValues[2]}".startsWith(it) }
            if (rel) return word.dropLast(1) // "anneme" → "annem"
        }
        val plain = Regex("^(.+?)y?[ea]$").find(word)?.groupValues?.get(1)
        if (plain != null && FastPathMore.RELATIONS.any { plain == it || plain == "${it}e" || plain == "${it}a" }) return plain
        return null
    }

    fun parse(goal: String): FastCommand? {
        val raw = goal.trim().trimEnd('.', '!', ' ')
        if (raw.isEmpty() || raw.length > MAX_TEXT + 80 || '\n' in raw) return null

        // 1) Metni ayır: tırnak, iki nokta ya da (tırnaksız) cümlenin ortası.
        val quoted = FastPath.QUOTED.find(raw)
        val colon = raw.indexOf(':').takeIf { quoted == null && it > 0 && it < raw.lastIndex }
        val structural: String
        var text: String?
        when {
            quoted != null -> {
                text = quoted.groupValues[1].trim()
                structural = raw.replaceRange(quoted.range, " ¶ ")
            }
            colon != null && !raw.substring(colon - 1, minOf(raw.length, colon + 2)).matches(Regex("\\d:\\d")) -> {
                text = raw.substring(colon + 1).trim()
                structural = raw.substring(0, colon)
            }
            else -> {
                text = null
                structural = raw
            }
        }

        val tokens = structural.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val norm = tokens.map { FastPath.normalize(it).replace(" ", "") }
        if (tokens.isEmpty()) return null

        // 2) Kişi.
        var recipientIdx = -1
        var display = ""
        var relation = false
        for ((i, t) in tokens.withIndex()) {
            val clean = t.trim(',', '.', '!', '?').replace('’', '\'')
            APOSTROPHE_DATIVE.find(clean)?.let { m ->
                val base = m.groupValues[1]
                if (base.lowercase(T) !in NOT_PERSON && !WHATSAPP.matches(base.lowercase(T))) {
                    recipientIdx = i
                    display = capitalize(base)
                }
            }
            if (recipientIdx < 0) {
                relationDative(norm[i])?.let { root ->
                    recipientIdx = i
                    display = root
                    relation = true
                }
            }
            if (recipientIdx >= 0) break
        }
        // "aziz adlı kişiye", "Aziz isimli kişiye", "Aziz kişisine": ad kesme işaretsiz ve küçük harfle de olabilir.
        var extraCandidates = emptyList<String>()
        var namedStart = -1
        if (recipientIdx < 0) {
            val k = norm.indexOfFirst { it in PERSON_NOUNS }
            if (k > 0) {
                val hasLabel = norm[k - 1] in NAME_LABELS
                val nameEnd = if (hasLabel) k - 1 else k // dışlayıcı
                val nameFrom = (nameEnd - 2).coerceAtLeast(0)
                val nameIdx = (nameFrom until nameEnd).filter { i ->
                    norm[i] !in SEND_VERBS && norm[i] !in MESSAGE_WORDS && norm[i] !in FastPath.FILLER &&
                        !WHATSAPP.matches(norm[i]) && !SMS_APP.matches(norm[i])
                }
                if (nameIdx.isNotEmpty() && nameIdx.last() == nameEnd - 1 && (hasLabel || norm[k] == "kişisine")) {
                    // İki sözcük ancak bitişikse ad sayılır ("Ayşe Yılmaz adlı kişiye").
                    val first = if (nameIdx.size == 2 && nameIdx[0] == nameIdx[1] - 1) nameIdx[0] else nameIdx.last()
                    display = (first until nameEnd).joinToString(" ") { capitalize(tokens[it].trim(',', '.', '\'')) }
                    recipientIdx = k
                    namedStart = first
                }
            }
        }
        // Uygulama açıkça söylenmişse, hemen ardından gelen kesme işaretsiz yönelme de kişi olabilir:
        // "whatsapptan azize merhaba yaz" → "Azize" ya da "Aziz" (rehberde hangisi varsa).
        if (recipientIdx < 0) {
            val app = norm.indexOfFirst { WHATSAPP.matches(it) || SMS_APP.matches(it) }
            val i = app + 1
            if (app >= 0 && i < norm.size && norm[i].length >= 3 && norm[i] !in SEND_VERBS && norm[i] !in MESSAGE_WORDS &&
                norm[i] !in NOT_PERSON && !norm[i].startsWith("uygulama") && !tokens[i].contains('\'') && Regex("^\\p{L}+(y?[ea])$").matches(norm[i])
            ) {
                val bare = norm[i].replace(Regex("y?[ea]$"), "")
                display = capitalize(bare)
                extraCandidates = listOf(capitalize(norm[i]))
                recipientIdx = i
            }
        }
        if (recipientIdx < 0) return null
        var recipientStart = if (namedStart >= 0) namedStart else recipientIdx
        // "Ayşe teyzeye" → "Ayşe teyze"
        // Cümle başındaki büyük harf ad değildir: "WhatsApp'tan anneme", "Lütfen anneme", "Notlara doktora git yaz".
        if (relation && recipientIdx > 0 && tokens[recipientIdx - 1].first().isUpperCase() && norm[recipientIdx - 1].let { p ->
                p !in SEND_VERBS && p !in MESSAGE_WORDS && p !in FastPath.FILLER && p !in NOT_NAME && !WHATSAPP.matches(p) && !SMS_APP.matches(p) && !FastPath.NOTE_PLACE.matches(p)
            }
        ) {
            display = tokens[recipientIdx - 1] + " " + display
            recipientStart = recipientIdx - 1
        }

        // 3) Uygulama ve fiil.
        val appIdx = norm.indexOfFirst { WHATSAPP.matches(it) }
        val app = if (appIdx >= 0) MessageApp.WhatsApp else MessageApp.Sms
        val smsIdx = norm.indexOfFirst { SMS_APP.matches(it) }
        val keywordSeen = appIdx >= 0 || smsIdx >= 0 || norm.any { it in MESSAGE_WORDS || it.startsWith("mesaj") }

        val work = norm.toMutableList()
        var end = work.size
        while (end > 0 && (work[end - 1] in QUESTION_TAIL || work[end - 1] in FastPath.FILLER)) end--
        if (end == 0) return null
        val verbIdx = (0 until end).lastOrNull { work[it] in SEND_VERBS } ?: return null

        // Kişiden önce yalnızca uygulama adı (ve "aç ve" / "açıp") gelebilir: "WhatsApp'ı aç ve Ahmet'e merhaba yaz".
        val appNamed = appIdx >= 0 || smsIdx >= 0
        val openWords = setOf("aç", "açıp", "ve", "açarak", "girip", "gir")
        for (i in 0 until recipientStart) {
            if (i == appIdx || i == smsIdx) continue
            val w = work[i]
            if (w in FastPath.FILLER || w in MESSAGE_WORDS || w == "ile" || w.isEmpty()) continue
            if (appNamed && w in openWords) continue
            return null
        }

        if (text == null) {
            // Tırnaksız: fiil en sonda olmalı; metin, kişi/uygulama sözcüklerinden sonra ve fiilden önce.
            if (verbIdx != end - 1) return null
            val start = maxOf(recipientIdx, appIdx, smsIdx) + 1
            var stop = verbIdx
            while (stop > start && (work[stop - 1] in MESSAGE_WORDS || work[stop - 1] in GLUE || WHATSAPP.matches(work[stop - 1]))) stop--
            var from = start
            while (from < stop && (work[from] in MESSAGE_WORDS || work[from] in GLUE || work[from] in FastPath.FILLER && work[from] != "bir")) from++
            if (from >= stop) return null
            text = tokens.subList(from, stop).joinToString(" ")
        } else {
            // Tırnaklı / iki noktalı: cümlenin geri kalanında başka bir iş olmamalı.
            val allowed = SEND_VERBS + MESSAGE_WORDS + GLUE + FastPath.FILLER + QUESTION_TAIL + setOf("¶", "ile", "üzerinden", "da", "de") + (if (appNamed) openWords else emptySet())
            for ((i, w) in work.withIndex()) {
                if (i in recipientStart..recipientIdx || i == appIdx || i == smsIdx) continue
                if (w.isEmpty() || w in allowed || w.startsWith("mesaj")) continue
                return null
            }
        }
        val body = text.trim().trim('"', '“', '”', '\'', '‘', '’').trim()
        if (body.isEmpty() || body.length > MAX_TEXT) return null
        // Metnin içinde hâlâ tırnak varsa birden fazla mesaj ya da iş olabilir ("'a' yaz, Ali'ye 'b' yaz").
        if (quoted != null && body.any { it in "\"“”«»„" || it == '\'' && body.indexOf('\'') != body.lastIndexOf('\'') }) return null
        // Kişi bir uygulama adı gibi görünüyorsa ve mesaj sözcüğü yoksa emin olunamaz ("Not'a yaz").
        if (!keywordSeen && !relation && !display.first().isUpperCase()) return null

        val candidates = buildList {
            add(display)
            addAll(extraCandidates)
            if (relation) {
                val base = display.lowercase(T)
                val possessive = Regex("(ım|im|um|üm|m)$")
                if (possessive.containsMatchIn(base)) {
                    val root = base.replace(possessive, "")
                    add(root)
                    if (root == "oğl") add("oğul")
                    add("${root}cim"); add("${root}cığım"); add("${root}ciğim")
                }
            }
        }.distinct()
        return FastCommand(
            id = "message:${app.name.lowercase()}",
            action = FastAction.SendMessage(app, display, candidates, body),
            intentTr = "${app.viaTr} \"$display\" kişisine mesaj gönder",
            summaryTr = "\"$display\" kişisine ${app.viaTr} mesaj gönderildi.",
        )
    }
}

/** Rehber araması sonucu. */
sealed interface ContactLookup {
    data class Found(val name: String, val number: String) : ContactLookup
    data class Many(val names: List<String>) : ContactLookup
    data object NotFound : ContactLookup
    data object NoPermission : ContactLookup
}

/** Telefonun mesaj tarafı (Android karşılığı `:app` modülünde). */
interface MessagingPort {
    suspend fun findContact(candidates: List<String>): ContactLookup

    /** Sohbeti, mesaj yazı alanına yazılmış hâlde açar (SMS: `smsto:`, WhatsApp: gönderme bağlantısı). */
    suspend fun openChat(app: MessageApp, number: String, text: String): FastOutcome
}

/**
 * Test kilidi: açıkken yalnızca belirlenen kişiye, belirlenen metin gönderilebilir.
 * Telefonda yapılan denemelerde yanlışlıkla başka birine mesaj gitmesini engeller.
 */
object MessageGuard {
    data class Lock(val recipientFirstName: String, val text: String)

    @Volatile var lock: Lock? = null

    /** Gönderime izin yoksa kullanıcıya gösterilecek neden. */
    fun check(contactName: String, text: String): String? {
        val l = lock ?: return null
        val first = MessageText.fold(contactName).split(' ').firstOrNull()
        if (first != MessageText.fold(l.recipientFirstName)) {
            return "Test kilidi açık: yalnızca \"${l.recipientFirstName}\" kişisine mesaj gönderilebilir. Hiçbir şey gönderilmedi."
        }
        if (MessageText.fold(text) != MessageText.fold(l.text)) {
            return "Test kilidi açık: yalnızca \"${l.text}\" metni gönderilebilir. Hiçbir şey gönderilmedi."
        }
        return null
    }
}

/** Metin karşılaştırma yardımcıları (ekranda yazılanla gönderilecek metni eşleştirmek için). */
object MessageText {
    fun fold(s: String): String = s.lowercase(FastPath.TURKISH)
        .replace("̇", "").replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
        .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
        .replace(Regex("\\s+"), " ").trim()

    fun contains(haystack: String, needle: String): Boolean {
        val n = fold(needle)
        return n.isNotEmpty() && fold(haystack).contains(n)
    }

    /** WhatsApp için uluslararası biçim (yalnız rakam, başında 90): "0532 123 45 67" → "905321234567". */
    fun whatsAppNumber(number: String): String? {
        val plus = number.trim().startsWith("+")
        var d = number.filter(Char::isDigit)
        if (d.isEmpty()) return null
        if (!plus) {
            d = when {
                d.startsWith("00") -> d.drop(2)
                d.length == 11 && d.startsWith("0") -> "90" + d.drop(1)
                d.length == 10 && d.startsWith("5") -> "90$d"
                else -> d
            }
        }
        return d.takeIf { it.length in 8..15 }
    }
}

/**
 * Ekranda Gönder düğmesini bulur: önce bilinen uygulamaların düğme kimlikleri, sonra
 * "Gönder" / "Send" adlı düğmeler. Mikrofon, ek ve emoji düğmeleri hiçbir zaman seçilmez.
 */
object SendButtonFinder {
    private val KNOWN_IDS = listOf(
        "com.whatsapp:id/send", "com.whatsapp.w4b:id/send",
        "com.google.android.apps.messaging:id/send_message_button_icon",
        "com.google.android.apps.messaging:id/send_message_button_container",
        "com.google.android.apps.messaging:id/send_message_button",
        "com.android.mms:id/send_button", "com.android.mms:id/send_button_sms", "com.android.mms:id/send_button_mms",
        "com.samsung.android.messaging:id/send_button1", "com.samsung.android.messaging:id/send_button",
    )
    private val LABEL = Regex("^(gönder|send|sms gönder|send sms|mesaj gönder|send message|mms gönder|send mms|rcs gönder|gönder sms|sohbet mesajı gönder|metin mesajı gönder|sms'i gönder|mesajı gönder)\\b.*")
    private val NEVER = Regex("(ses|mikrofon|voice|audio|record|kayıt|ek |attach|eki|emoji|kamera|camera|galeri|gif|çıkartma|sticker|zamanla|schedule)")

    fun find(elements: List<UiElement>): UiElement? {
        KNOWN_IDS.forEach { id -> elements.firstOrNull { it.viewId == id && it.clickable }?.let { return it } }
        KNOWN_IDS.forEach { id -> elements.firstOrNull { it.viewId == id }?.let { return it } }
        val byLabel = elements.filter { e ->
            val label = (e.text + " " + (e.hint ?: "")).lowercase(FastPath.TURKISH).trim()
            !e.editable && (e.clickable || e.role.contains("Düğme")) &&
                (LABEL.matches(e.text.lowercase(FastPath.TURKISH).trim()) || LABEL.matches((e.hint ?: "").lowercase(FastPath.TURKISH).trim())) &&
                !NEVER.containsMatchIn(label)
        }
        val byId = elements.filter { e ->
            val id = e.viewId?.substringAfter(":id/")?.lowercase() ?: return@filter false
            (id == "send" || id.startsWith("send_") || id.endsWith("_send") || id.contains("send_button") || id.contains("send_message")) &&
                !NEVER.containsMatchIn(id)
        }
        // Birden çok aday varsa yazı alanına en yakın (en alttaki, en sağdaki) seçilir.
        return (byLabel.ifEmpty { byId }).maxWithOrNull(compareBy<UiElement>({ it.bottom }, { it.right }))
    }

    /** Mesaj yazı alanı: içinde metin olan ya da "Mesaj" ipucu taşıyan düzenlenebilir alan. */
    fun composeField(elements: List<UiElement>, text: String): UiElement? =
        elements.firstOrNull { it.editable && MessageText.contains(it.text, text) }
            ?: elements.filter { it.editable }.maxByOrNull { it.bottom }
}
