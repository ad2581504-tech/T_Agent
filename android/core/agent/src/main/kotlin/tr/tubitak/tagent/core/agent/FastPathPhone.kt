package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand

/** İzin sayfasında kapatılabilen izinler ve Android'deki adları. */
enum class PhonePermission(val labelTr: String, val names: List<String>) {
    Location("Konum", listOf("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION")),
    Camera("Kamera", listOf("CAMERA")),
    Microphone("Mikrofon", listOf("RECORD_AUDIO")),
    Contacts("Rehber", listOf("READ_CONTACTS")),
    Calendar("Takvim", listOf("READ_CALENDAR")),
    Notifications("Bildirim", listOf("POST_NOTIFICATIONS")),
}

/** Dosyalar uygulamasında açılabilen klasörler. */
enum class PhoneFolder(val labelTr: String, val path: String) {
    Download("İndirilenler", "Download"),
    Documents("Belgeler", "Documents"),
    Pictures("Resimler", "Pictures"),
}

/**
 * Kayıtlı bir şeyi değiştiren hazır komutlar: rehbere kişi, alarmı kapatma ya da saatini değiştirme, uygulama
 * iznini kapatma, dosya silme. Hepsi onaylıdır ve [SaveFlow] ile sonuna kadar götürülür. Cümlede anlaşılmayan
 * bir sözcük varsa görev modele gider. Türkçe harfsiz yazım da ("iznini kapat") tanınır.
 */
internal object FastPathPhone {
    fun match(raw: String): FastCommand? = contact(raw) ?: alarm(raw) ?: permission(raw) ?: deleteFile(raw)

    private fun tokens(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
    /** [part] ve ona eklenen ek ("0212…'yi", "eski.txt'yi") olmadan kalan sözcükler. */
    private fun without(raw: String, part: IntRange) = tokens(raw.take(part.first) + " " + raw.drop(part.last + 1).replace(Regex("^['’]\\p{L}+"), ""))
    private fun word(s: String) = MessageText.fold(s).trim(',', ':', ';', '"', '“', '”', '\'', '’', '.', '(', ')')

    // ---- "Rehbere Ayşe Demir adıyla 0212 000 00 17 numarasını kaydet" ----
    private val PHONE = Regex("(?<![\\d+])\\+?\\(?\\d[\\d ()-]{5,}\\d")
    private val SAVE = setOf("ekle", "ekler", "ekleyin", "ekleyebilir", "ekler", "kaydet", "kaydeder", "kaydedin", "kaydedebilir", "kaydedebilirsin")
    private val BOOK = setOf("rehbere", "rehberime", "rehber", "kisilere", "kisilerime", "kisilerim")
    private val CONTACT_WORDS = BOOK + SAVE + setOf(
        "kisi", "kisiyi", "kisisini", "yeni", "olarak", "adiyla", "adinda", "adli", "adi", "ismiyle", "isminde", "isimli", "ismi", "diye", "ile", "bir",
        "numarasini", "numarasi", "numarasiyla", "numarali", "numarayi", "numara", "telefon", "telefonu", "telefonunu", "telefonuyla", "nolu", "no",
        "misin", "misiniz", "musun", "lutfen", "bana", "benim",
    )
    private val NOT_A_NAME = setOf("sonra", "ve", "ara", "arar", "mesaj", "yaz", "gonder", "sil", "degistir", "guncelle", "duzelt", "bul", "not", "takvime", "tarih", "saat")

    private fun contact(raw: String): FastCommand? {
        val phones = PHONE.findAll(raw).toList()
        val m = phones.singleOrNull() ?: return null
        val phone = m.value.filter { it.isDigit() || it == '+' }
        if (phone.count(Char::isDigit) !in 7..15) return null
        val rest = without(raw, m.range)
        val words = rest.map(::word)
        if (words.none { it in BOOK } || words.count { it in SAVE } != 1 || words.any { it in NOT_A_NAME }) return null
        val name = rest.zip(words).filter { (_, w) -> w.isNotEmpty() && w !in CONTACT_WORDS }
            .joinToString(" ") { (t, _) -> t.trim(',', ':', '"', '“', '”', '\'', '’', '.').substringBefore('\'').substringBefore('’') }.trim()
        if (name.length < 2 || name.split(' ').size > 4 || name.any(Char::isDigit)) return null
        return FastCommand("contact:add", FastAction.AddContact(name, phone), "Rehbere ekle: $name", "$name rehbere kaydedildi.")
    }

    // ---- "08:00 alarmını kapat", "8 alarmını 9 buçuk yap" ----
    private val OFF = setOf("kapat", "kapatir", "kapatabilir", "iptal")
    private val CHANGE = setOf("yap", "yapar", "yapabilir", "degistir", "degistirir", "al", "alir", "cevir", "ayarla", "ayarlar", "cek", "guncelle")
    private val ALARM_FILL = setOf("saat", "saatinde", "uygulamasinda", "uygulamasindaki", "uygulamasindan", "saatindeki", "kurulu", "olan", "saatini", "olarak", "et", "eder", "misin", "misiniz", "musun", "lutfen", "telefonda", "telefondaki")

    private fun alarm(raw: String): FastCommand? {
        val words = FastPath.normalize(raw).split(' ').map(MessageText::fold)
        if (words.size > 12 || words.none { it.startsWith("alarm") }) return null
        val times = mutableListOf<Pair<Int, Int>>()
        var part = ""
        for (w in words) {
            val t = FastPath.TIME.matchEntire(w)
            when {
                t != null -> {
                    val h = t.groupValues[1].toInt()
                    val min = t.groupValues[2].ifEmpty { "0" }.toInt()
                    if (h > 23 || min > 59) return null
                    times += (if (part == "aksam" && h < 12) h + 12 else h) to min
                    part = ""
                }
                w.startsWith("bucu") -> times += (times.removeLastOrNull() ?: return null).first to 30
                w == "sabah" || w == "aksam" -> part = w
                w.startsWith("alarm") && !w.startsWith("alarmlar") || w in OFF || w in CHANGE || w in ALARM_FILL -> Unit
                else -> return null
            }
        }
        fun show(t: Pair<Int, Int>) = "%02d:%02d".format(t.first, t.second)
        val from = times.firstOrNull() ?: return null
        return when {
            times.size == 1 && words.any { it in OFF } && words.none { it in CHANGE } ->
                FastCommand("alarm:off", FastAction.ChangeAlarm(from.first, from.second), "${show(from)} alarmını kapat", "${show(from)} alarmı kapatıldı.")
            times.size == 2 && words.any { it in CHANGE } && words.none { it in OFF } -> {
                // "Akşam 8 alarmını 9 yap": yeni saat de akşamdır.
                val to = times[1].let { if (from.first >= 12 && it.first < 12 && from.first - 12 <= it.first) it.first + 12 to it.second else it }
                if (to == from) return null
                FastCommand("alarm:change", FastAction.ChangeAlarm(from.first, from.second, to), "${show(from)} alarmını ${show(to)} yap", "${show(to)} alarmı kuruldu, ${show(from)} alarmı kapatıldı.")
            }
            else -> null
        }
    }

    // ---- "Chrome'un konum iznini kapat" ----
    private val PERMISSION = Regex("^(?:ayarlar\\p{L}* )?(.+?)(?: uygulamasin\\p{L}*)? (konum|kamera|mikrofon|rehber|kisiler|takvim|bildirim) (?:iznini|izinlerini|erisimini|erisim iznini) (?:kapat|kapatir|kaldir|kaldirir|iptal et|geri al|engelle)(?: misin| misiniz)?$")
    private val PERMISSIONS = mapOf(
        "konum" to PhonePermission.Location, "kamera" to PhonePermission.Camera, "mikrofon" to PhonePermission.Microphone,
        "rehber" to PhonePermission.Contacts, "kisiler" to PhonePermission.Contacts, "takvim" to PhonePermission.Calendar, "bildirim" to PhonePermission.Notifications,
    )

    private fun permission(raw: String): FastCommand? {
        val m = PERMISSION.find(MessageText.fold(raw).replace('’', '\'')) ?: return null
        val app = m.groupValues[1].substringBefore('\'').trim()
        if (app.length < 2 || app.split(' ').size > 3) return null
        val permission = PERMISSIONS.getValue(m.groupValues[2])
        val label = app.replaceFirstChar { it.titlecase(FastPath.TURKISH) }
        return FastCommand("permission:off", FastAction.RevokePermission(listOf(app), permission), "$label: ${permission.labelTr} iznini kapat", "${permission.labelTr} izni kapatıldı.")
    }

    // ---- "İndirilenler klasöründeki eski.txt dosyasını sil" ----
    private val QUOTED_FILE = Regex("[\"“]([^\"“”/\\\\]{1,80}\\.[A-Za-z0-9]{2,5})[\"”]")
    private val FILE = Regex("(?<=^|\\s)([^\\s\"“”'’/\\\\]{1,80}\\.[A-Za-z0-9]{2,5})(?=['’]\\p{L}+|\\s|$)")
    private val DELETE = setOf("sil", "siler", "silin", "silebilir")
    private val FILE_WORDS = DELETE + setOf(
        "dosyalar", "dosyalarim", "dosya", "dosyasini", "dosyayi", "adli", "isimli", "adindaki", "uygulamasinda", "uygulamasindan", "uygulamasindaki",
        "klasorunde", "klasorundeki", "klasorunden", "klasordeki", "telefonda", "telefondaki", "telefondan", "icindeki", "misin", "misiniz", "lutfen", "olan",
    )

    private fun folderOf(w: String): PhoneFolder? = when {
        w.startsWith("download") || w.startsWith("indirilen") || w.startsWith("indirme") -> PhoneFolder.Download
        w.startsWith("belgeler") || w.startsWith("documents") -> PhoneFolder.Documents
        w.startsWith("resimler") || w.startsWith("pictures") -> PhoneFolder.Pictures
        else -> null
    }

    private fun deleteFile(raw: String): FastCommand? {
        val m = QUOTED_FILE.find(raw) ?: FILE.findAll(raw).toList().singleOrNull() ?: return null
        val rest = without(raw, m.range).map(::word).filter { it.isNotEmpty() }
        if (rest.count { it in DELETE } != 1) return null
        val folder = rest.mapNotNull(::folderOf).distinct().singleOrNull() ?: return null
        // Tek dosya: başka bir ad ya da iş geçiyorsa ("ve yeni.txt", "tümünü") hazır komut değildir.
        if (rest.any { it !in FILE_WORDS && folderOf(it) == null }) return null
        val name = m.groupValues[1]
        return FastCommand("file:delete", FastAction.DeleteFile(name, folder), "${folder.labelTr} klasöründen $name dosyasını sil", "$name silindi.")
    }
}
