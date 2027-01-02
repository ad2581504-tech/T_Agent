package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.FastCommand

/**
 * Yapay zekânın hazır komuta çevirdiği cümle ("ben yarın işe gideceğim diye yaz ahmete" → `Ahmet'e "ben yarın işe gideceğim" yaz`).
 * Çeviriye güvenilmez: komut bilinen türlerden olmalı, kişi adı ve yazı kullanıcının sözcüklerinden gelmeli. Uymazsa `null`, görev ajanda kalır.
 */
internal object ReadyRewrite {
    private val MESSAGE_FRAME = (
        "diye yaz yazar yazsana yazin yaziver yazabilir mesaj mesaji mesajla sms gonder gonderir gondersene gonderin yolla yollar at atar atsana ilet iletir soyle soyler soylesene " +
            "haber ver verir et eder bildir bildirir de der misin musun misiniz musunuz lutfen bana benim icin bir hemen simdi sunu soyle olarak seklinde kisiye kisisine kisi adli isimli ben biz uzerinden ile hadi ya"
        ).split(' ').toSet()
    private val WHATSAPP = Regex("^(whats?app|watsap|vatsap|wp|wapp).*")
    private val BARE_DATIVE = Regex("(\\p{L}{2,}?)(y?[ea])\\s+(?=[\"“'])")
    private val LEADING_APP = Regex("^\\s*whats?app\\S*\\s+", RegexOption.IGNORE_CASE)
    private val LATER_OK = setOf("ogleden", "bugunden", "yarindan", "saniye", "dakika", "dk", "saat", "gun", "hafta")

    private fun words(s: String) = MessageText.fold(s).split(Regex("[^\\p{L}\\d]+")).filter { it.isNotEmpty() }

    /** Sözcük kullanıcının cümlesinde aynen ya da en çok [suffix] harflik ekle geçiyor mu? */
    private fun List<String>.say(w: String, suffix: Int, minLength: Int) =
        any { it == w || w.length >= minLength && it.startsWith(w) && it.length - w.length <= suffix }

    fun command(goal: String, text: String): FastCommand? {
        val said = words(goal)
        // Uygulamayı model değil kullanıcının cümlesi seçer; model eki ayırmayı da unutabiliyor: `ahmete "…" yaz` → `ahmet'e "…" yaz`.
        val whatsApp = said.any(WHATSAPP::matches)
        fun parse(t: String) = FastPath.match(t) ?: FastPath.match(t.replace(BARE_DATIVE, "$1'$2 "))
        val first = parse(text) ?: return null
        val command = if (first.action is FastAction.SendMessage) parse((if (whatsApp) "WhatsApp'tan " else "") + text.replace(LEADING_APP, "")) ?: return null else first
        fun quotes(s: String) = words(s).let { ws -> ws.isNotEmpty() && ws.all { said.say(it, suffix = 2, minLength = 4) } }
        // Kesme işareti ayırıcıdır ("Ahmet'e" → ahmet, e); bitişik yazılan ek en çok 4 harftir ("ahmete", "eczaneye").
        fun names(s: String) = words(s).let { ws -> ws.isNotEmpty() && ws.all { said.say(it, suffix = 4, minLength = 2) } }
        // Birden fazla iş tek hazır komuta sığmaz: kalanı sessizce atlanırdı.
        fun oneJob(): Boolean = said.withIndex().none { (i, w) -> w == "ve" || w == "ardindan" || w == "sonra" && said.getOrNull(i - 1) !in LATER_OK }

        val ok = when (val a = command.action) {
            is FastAction.SendMessage -> {
                val name = words(a.display)
                val body = words(a.text)
                // Kullanıcının söylediği ama mesajda olmayan her sözcük cümlenin kalıbından olmalı: "değil" düşerse anlam tersine döner.
                val dropped = said.filter { w -> body.none { w == it || it.length >= 4 && w.startsWith(it) && w.length - it.length <= 2 } }
                    .filterNot { w -> w in MESSAGE_FRAME || w.length <= 3 && w in SUFFIXES || WHATSAPP.matches(w) || name.any { w.startsWith(it) && w.length - it.length <= 4 } }
                names(a.display) && quotes(a.text) && dropped.isEmpty() && (a.app == MessageApp.WhatsApp) == whatsApp
            }
            is FastAction.CallContact -> names(a.display) && oneJob()
            is FastAction.NewNote -> quotes(a.text) && oneJob()
            is FastAction.CalendarEvent -> quotes(a.title) && oneJob()
            is FastAction.YouTube -> quotes(a.query) && oneJob()
            is FastAction.Navigate -> names(a.destination) && oneJob()
            is FastAction.Global -> a.kind in setOf(FastPath.GlobalKind.Screenshot, FastPath.GlobalKind.Lock) && oneJob()
            is FastAction.SetAlarm, is FastAction.ChangeAlarm, is FastAction.SetTimer, is FastAction.Torch, is FastAction.Volume, is FastAction.VolumeLevel,
            is FastAction.Ringer, is FastAction.Wifi, is FastAction.Panel, is FastAction.Brightness, is FastAction.Media, is FastAction.PhoneInfo,
            FastAction.Battery, is FastAction.TellTime, FastAction.Camera, FastAction.VideoCapture,
            -> oneJob()
            // Silme, izin, kişi ekleme, uygulama ve site açma ajanda kalır.
            else -> false
        }
        return command.takeIf { ok }
    }

    private val SUFFIXES = setOf("a", "e", "ya", "ye", "na", "ne", "dan", "den", "tan", "ten", "la", "le")
}
