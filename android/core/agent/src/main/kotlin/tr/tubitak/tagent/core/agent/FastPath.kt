package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.safety.AppAllowlist
import java.util.Locale

/**
 * Hazır komutlar: "feneri aç", "saat 7'ye alarm kur", "WhatsApp'ı aç" gibi tek
 * adımlık istekler modele sorulmadan, Android'in kendi Intent ve API'leriyle
 * doğrudan uygulanır. İnternet ve API anahtarı gerekmez, saniyenin altında biter.
 *
 * Windows sürümündeki `agent-core/src/fastpath.rs` ile aynı tasarım: eşleşme
 * bilerek tutucudur, görev metninin **tamamı** bir komuta karşılık gelmelidir.
 * "WhatsApp'ı aç ve Ahmet'e yaz" gibi birden fazla iş içeren ya da ekranı
 * görmeyi gerektiren her istek modele gider.
 *
 * # Yeni komut eklemek
 * - Uygulama veya ayar sayfası: [AppAllowlist.apps] listesine bir satır.
 * - Açma/kapama türü komut: [SIMPLE_COMMANDS] tablosuna bir satır
 *   (nesne adları, fiiller, eylem, niyet, özet).
 * - Sayı içeren komut (saat, süre, numara): bu dosyada küçük bir ayrıştırıcı.
 */
object FastPath {

    /** Hazır komutun uygulayacağı tek işlem. Platformdan bağımsızdır; Android karşılığı uygulamadadır. */
    sealed interface FastAction {
        /** İzin listesindeki bir uygulamayı veya ayar sayfasını aç. */
        data class OpenApp(val key: String) : FastAction

        /**
         * Telefonda kurulu bir uygulamayı adıyla aç ("Instagram'ı aç", "watsapı aç").
         * [names] ek atılmış aday adlardır; uygulayıcı kurulu uygulamalar arasında bulanık arar.
         */
        data class OpenInstalledApp(val names: List<String>) : FastAction
        data class Torch(val on: Boolean) : FastAction
        data class Volume(val change: VolumeChange) : FastAction

        /** Wi-Fi'yi aç/kapat: Android 10+ uygulamaların Wi-Fi'yi değiştirmesine izin vermez; hızlı panel açılır. */
        data class Wifi(val on: Boolean) : FastAction
        /** Alarm kur. [label] alarmın adı ("İlaç zamanı"), [daily] her gün tekrarlansın mı. */
        data class SetAlarm(
            val hour: Int,
            val minute: Int,
            val label: String? = null,
            val daily: Boolean = false,
            /** Saat uygulamasının düzenleme ekranını göster (sessiz kurma işe yaramadıysa). */
            val showUi: Boolean = false,
            /** "Yarın" dendi: telefon gün seçemez, saat bugün hâlâ ilerideyse alarm bugün çalardı. */
            val tomorrow: Boolean = false,
        ) : FastAction
        data class SetTimer(val seconds: Int) : FastAction

        /** Numarayı tuşla; aramayı kullanıcı yeşil düğmeyle kendisi başlatır. */
        data class Dial(val number: String) : FastAction

        /** Yazı boyutu ayarını aç (sistem ayarını uygulamalar doğrudan değiştiremez). */
        data object TextSize : FastAction

        /** Fotoğraf çekmek için kamerayı aç. */
        data object Camera : FastAction

        /** Pil yüzdesini ve şarj durumunu söyle (sistemden okunur, doğrulanmış). */
        data object Battery : FastAction

        /** Telefonun kendisinden okunan bilgi (yapay zekâsız, doğrulanmış). */
        data class PhoneInfo(val kind: InfoKind) : FastAction
        enum class InfoKind { Storage, NextAlarm, Network }

        /** Medya sesini yüzde [percent] yap. */
        data class VolumeLevel(val percent: Int) : FastAction

        /** Saati veya tarihi söyle. */
        data class TellTime(val date: Boolean) : FastAction

        /** Zil modu: normal, titreşim. */
        data class Ringer(val vibrate: Boolean) : FastAction

        /**
         * Uygulamaların kendisi değiştiremediği bir özelliğin ayar panelini aç
         * (Bluetooth, konum, uçak modu, mobil veri); kullanıcı tek dokunuşla açar/kapatır.
         */
        data class Panel(val feature: Feature, val on: Boolean) : FastAction

        /** Ekran parlaklığını artır/azalt ya da [percent] yap (hızlı ayarlar panelindeki çubuktan). */
        data class Brightness(val up: Boolean, val percent: Int? = null) : FastAction

        /** Ekran [seconds] saniye sonra kendiliğinden kapansın (ayar sayfasından seçilir ve geri okunur). */
        data class ScreenTimeout(val seconds: Int) : FastAction

        /** Yeni not: not uygulaması verilen yazıyla açılır ("Not Defteri'ne 'süt al' yaz", "not al: ilaç saat 9"). */
        data class NewNote(val text: String) : FastAction

        /** İnternette ara ("Google'da hava durumu ara", "hava nasıl"). [inChrome]: kullanıcı Chrome'u adıyla istedi. */
        data class WebSearch(val query: String, val inChrome: Boolean = false) : FastAction

        /** Telefonun genel düğmeleri (bildirimler, hızlı ayarlar, ekranı kilitle); yardımcı hizmet gerekir. */
        data class Global(val kind: GlobalKind) : FastAction

        /**
         * Rehberdeki kişiyi isimle bul ve numarasını tuşla ("Ahmet'i ara", "kızımı ara"). Aramayı kullanıcı
         * yeşil düğmeyle kendisi başlatır. [candidates] rehberde aranacak adlar ("kızım", "kız").
         * [searchIfMissing]: kişi bulunamazsa ad internette aransın ("Eczane ara" bir kişi değildir).
         */
        data class CallContact(val display: String, val candidates: List<String>, val searchIfMissing: Boolean = false) : FastAction

        /** Mesaj gönder ("Aziz'e WhatsApp'tan 'geliyorum' yaz"). Göndermeden önce her zaman onay sorulur. */
        data class SendMessage(val app: MessageApp, val display: String, val candidates: List<String>, val text: String) : FastAction

        /** YouTube'da ara ("YouTube'da Neşet Ertaş aç", "türkü dinle"). */
        data class YouTube(val query: String) : FastAction

        /** Haritada yol tarifi ("Eve yol tarifi", "hastaneye nasıl giderim"). */
        data class Navigate(val destination: String) : FastAction

        /** Haritayı aç: [query] boşsa bulunduğunuz yer ("Neredeyim?", "Konumumu göster"). */
        data class ShowMap(val query: String?) : FastAction

        /** Telefonun kendisinin hesaplayıp söylediği yanıt (ör. "125 × 48 = 6.000"). İnternet gerekmez, doğrulanmıştır. */
        data class Say(val text: String) : FastAction

        /**
         * "Hesap makinesinde 125x8 yap": tuşlara hesap makinesinde basılır. [keys] "125×8" biçimindedir;
         * [text] telefonun kendi hesabı ("125 × 8 = 1.000"), [result] sade sonuç ("1000").
         */
        data class Calculate(val keys: String, val text: String, val result: String) : FastAction

        /** Telefonun Android sürümü ve modeli (sistemden okunur, doğrulanmış). */
        data object DeviceVersion : FastAction

        /** Yazıyı başka dile çevir (çeviri sitesi açılır). */
        data class Translate(val text: String, val language: String, val languageTr: String) : FastAction

        /** Çalan müziği/videoyu yönet. */
        data class Media(val kind: MediaKind) : FastAction
        enum class MediaKind { Play, Pause, Next, Previous }

        /** Bir web sitesini tarayıcıda aç (yalnızca https). [inChrome]: kullanıcı Chrome'u adıyla istedi. */
        data class OpenUrl(val url: String, val inChrome: Boolean = false) : FastAction

        /** Takvim uygulamasını etkinlik bilgisiyle aç. Kaydetme onayla yapılır (bkz. [SaveFlow]). */
        data class CalendarEvent(val title: String, val dayOffset: Int, val hour: Int?, val minute: Int) : FastAction

        /** [app] takvimini o günde aç (kaydedilen etkinliği görmek için). */
        data class ShowCalendarDay(val dayOffset: Int, val hour: Int?, val minute: Int, val app: String) : FastAction

        /** Rehberi yeni kişi bilgileriyle aç. Kaydetme onayla yapılır ve rehber kaydından denetlenir (bkz. [SaveFlow]). */
        data class AddContact(val name: String, val phone: String) : FastAction

        /** Kurulu [hour]:[minute] alarmını kapat; [to] doluysa önce o saate yeni alarm kur. */
        data class ChangeAlarm(val hour: Int, val minute: Int, val to: Pair<Int, Int>? = null) : FastAction

        /** Uygulamanın iznini kapatmak için ayar sayfasını aç. Android izin düğmelerini başka uygulamaya kapatır: seçimi kullanıcı yapar. */
        data class RevokePermission(val names: List<String>, val permission: PhonePermission) : FastAction

        /** Dosyalar uygulamasında bir klasörü aç. */
        data class ShowFolder(val folder: PhoneFolder) : FastAction

        /** Klasördeki tek dosyayı sil (Dosyalar uygulamasında, onayla). */
        data class DeleteFile(val name: String, val folder: PhoneFolder) : FastAction

        /** Kamerayı video modunda aç. */
        data object VideoCapture : FastAction
    }

    enum class Feature(val labelTr: String) {
        Bluetooth("Bluetooth"), Location("Konum"), Airplane("Uçak modu"), MobileData("Mobil veri"),
        Brightness("Ekran parlaklığı"), DarkMode("Karanlık mod"), DoNotDisturb("Rahatsız Etmeyin"), Hotspot("Erişim noktası"),
        BatterySaver("Pil tasarrufu"), Nfc("NFC"), Rotation("Otomatik döndürme"), Magnifier("Büyüteç"),
    }

    enum class GlobalKind(val labelTr: String) {
        Notifications("Bildirimler"), QuickSettings("Hızlı ayarlar"), Lock("Ekran kilidi"),
        Screenshot("Ekran görüntüsü"), Back("Geri"), Home("Ana ekran"), Recents("Son uygulamalar"), CloseShade("Üst panel"),
    }

    enum class VolumeChange { Up, Down, Mute, Max }

    /** Eşleşen hazır komut. */
    data class FastCommand(
        /** Kararlı kimlik (denetim kaydı ve değerlendirme için), ör. `open:whatsapp`. */
        val id: String,
        val action: FastAction,
        /** Adım listesinde gösterilen kısa Türkçe niyet. */
        val intentTr: String,
        /** Başarıda gösterilecek özet. Boşsa uygulayıcının yanıtı özet olur (ör. "Pil yüzde 87."). */
        val summaryTr: String,
    ) {
        /** Komut bir ekran açmakla bitmiyor, başka uygulamada birkaç adım sürüyor mu? */
        val worksInOtherApp: Boolean
            get() = action is FastAction.SendMessage || action is FastAction.SetAlarm || action is FastAction.CalendarEvent ||
                action is FastAction.NewNote || action is FastAction.Calculate || action is FastAction.AddContact ||
                action is FastAction.ChangeAlarm || action is FastAction.RevokePermission || action is FastAction.DeleteFile ||
                action is FastAction.Wifi || action is FastAction.Panel || action is FastAction.Brightness ||
                action is FastAction.ScreenTimeout
    }

    private class SimpleCommand(
        val id: String,
        val objects: List<String>,
        val verbs: List<String>,
        val action: FastAction,
        val intentTr: String,
        val summaryTr: String,
    )

    /** "Aç" fiilinin kabul edilen biçimleri. */
    private val OPEN_VERBS = listOf("aç", "açın", "açınız", "açar", "açabilir", "açsana", "açıver", "başlat", "çalıştır", "ac", "göster")
    private val ON_VERBS = listOf("aç", "açın", "açar", "açabilir", "açsana", "yak", "yakar", "yakabilir", "ac")
    private val OFF_VERBS = listOf("kapat", "kapatın", "kapatır", "kapatabilir", "kapatsana", "söndür", "söndürür")
    private val SET_VERBS = listOf("kur", "kurun", "kurar", "kurabilir", "ayarla", "ayarlar", "ayarlayabilir", "koy", "koyar", "başlat")
    internal val CALL_VERBS = listOf("ara", "arar", "arayabilir", "arasana", "çevir", "tuşla")

    private val TORCH = listOf("fener", "el feneri", "flaş", "flash")
    private val WIFI = listOf("wi-fi", "wifi", "kablosuz", "kablosuz ağ")

    private val SIMPLE_COMMANDS: List<SimpleCommand> = listOf(
        SimpleCommand("torch:on", TORCH, ON_VERBS, FastAction.Torch(true), "Feneri aç", "Fener açıldı."),
        SimpleCommand("torch:off", TORCH, OFF_VERBS, FastAction.Torch(false), "Feneri kapat", "Fener kapatıldı."),
        SimpleCommand(
            "volume:up", listOf("ses", "sesi biraz"),
            listOf("aç", "açar", "açabilir", "artır", "arttır", "artırır", "yükselt", "yükseltir"),
            FastAction.Volume(VolumeChange.Up), "Sesi artır", "Ses yükseltildi.",
        ),
        SimpleCommand(
            "volume:down", listOf("ses", "sesi biraz"),
            listOf("kıs", "kısar", "kısabilir", "azalt", "azaltır", "düşür"),
            FastAction.Volume(VolumeChange.Down), "Sesi azalt", "Ses kısıldı.",
        ),
        SimpleCommand(
            "volume:mute", listOf("ses", "sessize"),
            listOf("kapat", "kapatır", "kapatabilir", "sustur", "al"),
            FastAction.Volume(VolumeChange.Mute), "Sesi kapat", "Ses kapatıldı. Açmak için \"sesi aç\" deyin.",
        ),
        SimpleCommand("wifi:on", WIFI, ON_VERBS, FastAction.Wifi(true), "Wi-Fi'yi aç", "Wi-Fi paneli açıldı."),
        SimpleCommand("wifi:off", WIFI, OFF_VERBS, FastAction.Wifi(false), "Wi-Fi'yi kapat", "Wi-Fi paneli açıldı."),
        SimpleCommand(
            "text:size", listOf("yazı", "yazılar", "yazı boyutu", "yazı tipi", "yazı tipi boyutu", "harf", "harfler", "yazı büyüklüğü"),
            listOf("büyüt", "büyült", "büyütür", "büyütebilir", "artır", "arttır", "küçült", "değiştir", "ayarla"),
            FastAction.TextSize, "Yazı boyutu ayarını aç", "Yazı boyutu ayarı açıldı.",
        ),
        SimpleCommand("ringer:vibrate", listOf("titreşim", "titreşimli mod", "telefonu titreşim", "ses modunu titreşim", "sesi titreşim", "zili titreşim"), listOf("al", "alır", "alabilir", "geç", "aç", "ayarla", "getir"),
            FastAction.Ringer(true), "Titreşime al", "Telefon titreşime alındı."),
        SimpleCommand("ringer:normal", listOf("zil sesi", "zil", "telefonun sesi"), listOf("aç", "açar", "açabilir", "artır"),
            FastAction.Ringer(false), "Zil sesini aç", "Zil sesi açıldı."),
        SimpleCommand("ringer:normal", listOf("ses modunu normal", "telefonu normal mod", "telefonu sesli mod"), listOf("al", "alır", "alabilir", "geç", "ayarla", "getir"),
            FastAction.Ringer(false), "Zil sesini aç", "Zil sesi açıldı."),
        SimpleCommand("bluetooth:on", listOf("bluetooth"), ON_VERBS, FastAction.Panel(Feature.Bluetooth, true), "Bluetooth'u aç", "Bluetooth ayarı açıldı."),
        SimpleCommand("bluetooth:off", listOf("bluetooth"), OFF_VERBS, FastAction.Panel(Feature.Bluetooth, false), "Bluetooth'u kapat", "Bluetooth ayarı açıldı."),
        SimpleCommand("location:on", listOf("konum", "gps"), ON_VERBS, FastAction.Panel(Feature.Location, true), "Konumu aç", "Konum ayarı açıldı."),
        SimpleCommand("location:off", listOf("konum", "gps"), OFF_VERBS, FastAction.Panel(Feature.Location, false), "Konumu kapat", "Konum ayarı açıldı."),
        SimpleCommand("airplane:on", listOf("uçak modu", "uçak"), ON_VERBS + listOf("al", "geç"), FastAction.Panel(Feature.Airplane, true), "Uçak modunu aç", "Uçak modu ayarı açıldı."),
        SimpleCommand("airplane:off", listOf("uçak modu", "uçak"), OFF_VERBS, FastAction.Panel(Feature.Airplane, false), "Uçak modunu kapat", "Uçak modu ayarı açıldı."),
        SimpleCommand("data:on", listOf("mobil veri", "hücresel veri", "veri"), ON_VERBS, FastAction.Panel(Feature.MobileData, true), "Mobil veriyi aç", "İnternet paneli açıldı."),
        SimpleCommand("data:off", listOf("mobil veri", "hücresel veri", "veri"), OFF_VERBS, FastAction.Panel(Feature.MobileData, false), "Mobil veriyi kapat", "İnternet paneli açıldı."),
        SimpleCommand(
            "brightness:up", listOf("parlaklık", "parlaklığ", "ekran parlaklığ", "ekran parlaklığın", "ekranın parlaklığın", "ekran ışığ", "ekranın ışığ", "ekran"),
            listOf("artır", "arttır", "artırır", "yükselt", "aç", "açar", "aydınlat"),
            FastAction.Brightness(up = true), "Ekran parlaklığını artır", "Ekran parlaklığı artırıldı.",
        ),
        SimpleCommand(
            "brightness:down", listOf("parlaklık", "parlaklığ", "ekran parlaklığ", "ekran parlaklığın", "ekranın parlaklığın", "ekran ışığ", "ekranın ışığ", "ekran"),
            listOf("azalt", "azaltır", "düşür", "kıs", "kısar", "karart"),
            FastAction.Brightness(up = false), "Ekran parlaklığını azalt", "Ekran parlaklığı azaltıldı.",
        ),
        SimpleCommand("dark:on", listOf("karanlık mod", "karanlık tema", "gece modu", "koyu tema", "koyu mod"), ON_VERBS + listOf("geç", "al"),
            FastAction.Panel(Feature.DarkMode, true), "Karanlık modu aç", "Karanlık mod ayarı açıldı."),
        SimpleCommand("dark:off", listOf("karanlık mod", "karanlık tema", "gece modu", "koyu tema", "koyu mod"), OFF_VERBS,
            FastAction.Panel(Feature.DarkMode, false), "Karanlık modu kapat", "Karanlık mod ayarı açıldı."),
        SimpleCommand("dnd:on", listOf("rahatsız etmeyin", "rahatsız etme", "rahatsız etmeyin modu"), ON_VERBS + listOf("al", "geç"),
            FastAction.Panel(Feature.DoNotDisturb, true), "Rahatsız Etmeyin'i aç", "Rahatsız Etmeyin ayarı açıldı."),
        SimpleCommand("dnd:off", listOf("rahatsız etmeyin", "rahatsız etme", "rahatsız etmeyin modu"), OFF_VERBS,
            FastAction.Panel(Feature.DoNotDisturb, false), "Rahatsız Etmeyin'i kapat", "Rahatsız Etmeyin ayarı açıldı."),
        SimpleCommand("hotspot:on", listOf("erişim noktası", "hotspot", "internet paylaşımı", "mobil erişim noktası"), ON_VERBS,
            FastAction.Panel(Feature.Hotspot, true), "Erişim noktasını aç", "Erişim noktası ayarı açıldı."),
        SimpleCommand("hotspot:off", listOf("erişim noktası", "hotspot", "internet paylaşımı", "mobil erişim noktası"), OFF_VERBS,
            FastAction.Panel(Feature.Hotspot, false), "Erişim noktasını kapat", "Erişim noktası ayarı açıldı."),
        SimpleCommand("global:notifications", listOf("bildirim", "bildirimler", "bildirimlerim", "bildirim paneli"), OPEN_VERBS + listOf("indir"),
            FastAction.Global(GlobalKind.Notifications), "Bildirimleri göster", "Bildirimler açıldı."),
        SimpleCommand("global:quick", listOf("hızlı ayarlar", "kontrol merkezi", "hızlı ayar"), OPEN_VERBS,
            FastAction.Global(GlobalKind.QuickSettings), "Hızlı ayarları aç", "Hızlı ayarlar açıldı."),
        SimpleCommand("global:lock", listOf("telefon", "ekran", "telefonu", "ekranı"), listOf("kilitle", "kilitler", "kilitleyebilir"),
            FastAction.Global(GlobalKind.Lock), "Ekranı kilitle", "Ekran kilitlendi."),
        SimpleCommand("volume:max", listOf("sesi sonuna kadar", "sesi en sona kadar", "sesi en yükseğe", "sesi tamamen", "sesi full"),
            listOf("aç", "açar", "çıkar", "getir", "yükselt", "artır"), FastAction.Volume(VolumeChange.Max), "Sesi en yükseğe çıkar", "Ses en yüksek seviyede."),
        SimpleCommand("ringer:silent", listOf("telefon sessize", "telefonu sessize", "ses modunu sessiz", "sessize", "sessiz mod", "sessiz"), listOf("al", "alır", "alabilir", "geç", "aç"),
            FastAction.Ringer(true), "Telefonu sessize al", "Telefon titreşime alındı. Tam sessiz için \"Rahatsız Etmeyin\" deyin."),
        SimpleCommand("battery:saver:on", listOf("pil tasarrufu", "güç tasarrufu", "tasarruf modu", "pil tasarruf modu", "güç tasarrufu modu"), ON_VERBS + listOf("al", "geç"),
            FastAction.Panel(Feature.BatterySaver, true), "Pil tasarrufunu aç", "Pil tasarrufu ayarı açıldı."),
        SimpleCommand("battery:saver:off", listOf("pil tasarrufu", "güç tasarrufu", "tasarruf modu", "pil tasarruf modu", "güç tasarrufu modu"), OFF_VERBS,
            FastAction.Panel(Feature.BatterySaver, false), "Pil tasarrufunu kapat", "Pil tasarrufu ayarı açıldı."),
        SimpleCommand("nfc:on", listOf("nfc", "temassız"), ON_VERBS, FastAction.Panel(Feature.Nfc, true), "NFC'yi aç", "NFC ayarı açıldı."),
        SimpleCommand("nfc:off", listOf("nfc", "temassız"), OFF_VERBS, FastAction.Panel(Feature.Nfc, false), "NFC'yi kapat", "NFC ayarı açıldı."),
        SimpleCommand("rotation:on", listOf("otomatik döndürme", "ekran döndürme", "döndürme", "ekranı döndürme"), ON_VERBS,
            FastAction.Panel(Feature.Rotation, true), "Otomatik döndürmeyi aç", "Ekran ayarı açıldı."),
        SimpleCommand("rotation:off", listOf("otomatik döndürme", "ekran döndürme", "döndürme", "ekranı döndürme"), OFF_VERBS,
            FastAction.Panel(Feature.Rotation, false), "Otomatik döndürmeyi kapat", "Ekran ayarı açıldı."),
        SimpleCommand("magnifier", listOf("büyüteç", "ekran büyüteci", "büyütme", "büyüteç modu"), ON_VERBS + OPEN_VERBS,
            FastAction.Panel(Feature.Magnifier, true), "Büyüteci aç", "Erişilebilirlik ayarı açıldı."),
        SimpleCommand("display:size", listOf("ekran", "ekrandaki yazılar", "ekrandaki her şey", "simgeler", "uygulama simgeleri"), listOf("büyüt", "büyütür", "büyütebilir", "küçült"),
            FastAction.TextSize, "Yazı ve ekran boyutu ayarını aç", "Yazı ve ekran boyutu ayarı açıldı."),
        SimpleCommand("global:screenshot", listOf("ekran görüntüsü", "ekran resmi", "ekranın fotoğrafı", "ekranın resmi"), listOf("al", "alır", "alabilir", "çek", "çeker"),
            FastAction.Global(GlobalKind.Screenshot), "Ekran görüntüsü al", "Ekran görüntüsü alındı."),
        SimpleCommand("global:back", listOf("geri"), listOf("git", "gel", "dön", "al"), FastAction.Global(GlobalKind.Back), "Geri git", "Geri gidildi."),
        SimpleCommand("global:home", listOf("ana ekran", "ana sayfa", "ana menü", "başlangıç ekranı"), listOf("dön", "git", "geç", "aç", "göster"),
            FastAction.Global(GlobalKind.Home), "Ana ekrana dön", "Ana ekrana dönüldü."),
        SimpleCommand("global:recents", listOf("son uygulamalar", "açık uygulamalar", "son kullanılan uygulamalar"), OPEN_VERBS,
            FastAction.Global(GlobalKind.Recents), "Son uygulamaları göster", "Son uygulamalar açıldı."),
        SimpleCommand(
            "camera:photo", listOf("fotoğraf", "resim", "selfie", "özçekim"),
            listOf("çek", "çeker", "çekebilir", "çeksene"),
            FastAction.Camera, "Kamerayı aç", "Kamera açıldı.",
        ),
    )

    /** Anlama katkısı olmayan nezaket/dolgu sözcükleri. */
    internal val FILLER = setOf(
        "lütfen", "lutfen", "hemen", "şimdi", "simdi", "bana", "benim", "için", "rica", "ederim", "bi", "bir", "şu", "şunu",
    )

    /** Soru ekleri ("açar mısın"). */
    internal val QUESTION = setOf("mısın", "misin", "musun", "müsün", "mısınız", "misiniz", "musunuz", "müsünüz", "mi", "mı")

    /** Belirtme, yönelme ve çoğul ekleri ("whatsapp'ı", "feneri", "yazıları", "galeriyi"). */
    private val SUFFIXES = listOf(
        "", "ı", "i", "u", "ü", "yı", "yi", "yu", "yü", "nı", "ni", "nu", "nü", "a", "e", "ya", "ye",
        "ları", "leri", "lar", "ler", "ğı", "ği", "ğu", "ğü",
    )

    private val FOLDED_SUFFIXES = SUFFIXES.map { it.replace('ı', 'i') }.toSet()

    internal val TURKISH: Locale = Locale.forLanguageTag("tr-TR")

    /** Türkçe küçük harfe çevirir (I → ı, İ → i), noktalama ve fazla boşluğu atar; "7.30" → "7:30". */
    fun normalize(text: String): String {
        val lowered = text
            .replace('’', '\'').replace('`', '\'').replace('´', '\'')
            .lowercase(TURKISH)
            .replace("̇", "")
            .replace(Regex("(\\d)[.:](\\d)"), "$1:$2")
        val kept = lowered.map { c -> if (c.isLetterOrDigit() || c == '\'' || c == '-' || c == ':' || c == '+') c else ' ' }
        return String(kept.toCharArray()).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** Görev bir hazır komutsa onu döndürür; değilse `null` (görev modele gider). */
    fun match(goal: String): FastCommand? {
        // Yazı içeren komutlar (not, internette arama) uzun ve noktalamalı olabilir: önce onlara bakılır.
        // Mesajlar en önce: "Aziz'e 'merhaba' yaz" bir not değil, mesajdır.
        MessageParser.parse(goal)?.let { return it }
        // Takvim/rehber de iki noktalı yazı içerir: nota dönüşmesin diye önce bakılır.
        FastPathExtra.match(goal)?.let { return it }
        parseText(goal)?.let { return it }
        FastPathMore.match(goal)?.let { return it }
        // Uzun metinler, birden fazla cümle veya virgüllü istekler hiçbir zaman hazır komut değildir.
        if (goal.length > 60 || '\n' in goal || ',' in goal) return null
        // Paket adı, adres veya Intent ("com.x aç", "intent://…") hiçbir zaman hazır komut değildir.
        if (RAW_TARGET.containsMatchIn(goal)) return null
        // "7:30'a 'Spor' etiketli alarm kur": ad çıkarılır, geri kalanı bilinen alarm komutudur.
        ALARM_LABEL.find(goal)?.let { m ->
            val c = match(goal.removeRange(m.range))
            return (c?.action as? FastAction.SetAlarm)?.let { c.copy(action = it.copy(label = m.groupValues[1].trim())) }
        }
        val words = normalize(goal).split(' ').filter { it.isNotEmpty() && it !in FILLER }.toMutableList()
        while (words.isNotEmpty() && words.last() in QUESTION) words.removeAt(words.lastIndex)
        parseQuestion(words)?.let { return it }
        parseBrightness(words)?.let { return it }
        parseVolumeLevel(words)?.let { return it }
        if (words.size < 2 || "ve" in words || "sonra" in words && "öğleden" !in words) return null
        val verb = words.last()
        val objectWords = words.dropLast(1)
        if (objectWords.size > 6) return null
        val obj = objectWords.joinToString(" ")

        SIMPLE_COMMANDS.firstOrNull { cmd -> verb in cmd.verbs && cmd.objects.any { objectIs(obj, it) } }?.let {
            return FastCommand(it.id, it.action, it.intentTr, it.summaryTr)
        }
        if (verb in SET_VERBS) {
            parseAlarm(objectWords)?.let { return it }
            parseTimer(objectWords)?.let { return it }
        }
        if (verb in CALL_VERBS) parseDial(objectWords)?.let { return it }
        if (verb in OPEN_VERBS) return resolveOpen(obj)
        return null
    }

    /** Nesne, verilen ada (ek almış veya eksiz) eşit mi? */
    private fun objectIs(obj: String, name: String): Boolean {
        // "WI-FI" Türkçe küçültülünce "wı-fı" olur; ı/i farkı nesne adında önemsizdir.
        val o = obj.replace('ı', 'i')
        val n = name.replace('ı', 'i')
        if (!o.startsWith(n)) return false
        val rest = o.removePrefix(n).removePrefix("'")
        return rest in FOLDED_SUFFIXES
    }

    private fun stripSuffix(obj: String): List<String> {
        if ('\'' in obj) {
            val base = obj.substringBefore('\'')
            return if (obj.substringAfter('\'') in SUFFIXES) listOf(base) else emptyList()
        }
        return SUFFIXES.filter { it.isNotEmpty() && obj.endsWith(it) }.map { obj.removeSuffix(it) } + obj
    }

    /**
     * "WhatsApp'ı aç", "ekran ayarlarını aç". Ayar sayfaları yalnızca "… ayarları"
     * biçiminde eşleşir: "bluetooth'u aç" özelliği açmak isteyebilir, sayfa açmak
     * bunu yapmaz; o yüzden modele gider (Windows'taki kuralla aynı).
     */
    private fun resolveOpen(obj: String): FastCommand? {
        if (':' in obj || '.' in obj || '/' in obj) return null
        val candidates = stripSuffix(obj)
        if (candidates.isEmpty()) return null // "chrome'da x sitesini": kesme işareti adın sonunda değil
        val known = candidates.firstNotNullOfOrNull { AppAllowlist.resolve(it) }
        if (known != null) {
            if (known.isSettingsPage && candidates.none { it.endsWith("ayarları") && AppAllowlist.resolve(it) == known }) return null
            return FastCommand("open:${known.key}", FastAction.OpenApp(known.key), "${known.labelTr} uygulamasını aç", "${known.labelTr} açıldı.")
        }
        // Listede olmayan ad: telefonda kurulu uygulamalar arasında aranır. Özellik adları
        // ("konumu aç", "uçak modunu aç") uygulama değildir; modele gider.
        val words = obj.split(' ')
        // "Saat uygulamasında kronometreyi başlat": uygulamanın içindeki bir iş, ad değil.
        if (words.any { it.startsWith("uygulama") && (it.endsWith("nda") || it.endsWith("ndan") || it.endsWith("da")) }) return null
        if (words.size > 3 || words.any { w -> w.any(Char::isDigit) }) return null
        if (candidates.any { c -> FEATURES.any { f -> c == f || c.startsWith("$f ") || c.endsWith(" $f") } }) return null
        val label = candidates.first().replaceFirstChar { it.titlecase(TURKISH) }
        return FastCommand("open:installed", FastAction.OpenInstalledApp(candidates), "$label uygulamasını aç", "$label açıldı.")
    }

    private val RAW_TARGET = Regex("\\p{L}\\s*[:/]|[:/]\\s*[\\p{L}/]|\\p{L}\\.\\p{L}")

    /** Uygulama değil, telefonun bir özelliği olan adlar. */
    internal val FEATURES = setOf(
        "konum", "gps", "bluetooth", "mobil veri", "veri", "uçak modu", "uçak", "karanlık mod", "karanlık tema", "gece modu",
        "gece ışığı", "hotspot", "erişim noktası", "ekran", "parlaklık", "titreşim", "rahatsız etmeyin", "nfc", "otomatik döndürme",
        "ses", "wifi", "wi-fi", "internet", "ışık", "ışıklar", "lamba", "kapı", "pencere", "klima", "televizyon", "tv", "perde",
        "kilit", "ekran kilidi", "mod", "tema", "pil tasarrufu", "güç tasarrufu", "alarm", "fener",
    )

    /** "Şarjım kaç?", "pil durumu", "saat kaç?", "bugün ayın kaçı?" gibi soru biçimli komutlar. */
    private fun parseQuestion(words: List<String>): FastCommand? {
        if (words.isEmpty() || words.size > 5) return null
        val asks = words.any { it in QUESTION_WORDS }
        if (words.any { w -> listOf("pil", "şarj", "batarya").any { w.startsWith(it) } } && (asks || words.size <= 2)) {
            return FastCommand("battery", FastAction.Battery, "Pil durumunu oku", "")
        }
        if (words.size <= 3 && "saat" in words && "kaç" in words || words.size == 2 && words[0] in setOf("saati", "saat") && words[1] == "söyle") {
            return FastCommand("time", FastAction.TellTime(date = false), "Saati söyle", "")
        }
        val dateWords = listOf("tarih", "tarihi", "tarihini", "günlerden", "ayın")
        if (("bugün" in words || "bugünün" in words) && words.any { it == "gün" || it == "günü" } && words.any { it == "hangi" || it == "ne" }) {
            return FastCommand("date", FastAction.TellTime(date = true), "Tarihi söyle", "")
        }
        // "Yarınki toplantının tarihi ne", "fatura tarihi ne": bugünün tarihi sorulmuyor.
        if (words.any { it in dateWords } && (asks || "bugün" in words || "bugünün" in words) && words.all { it == "ve" || it in FastPathMore.DATE }) {
            return FastCommand("date", FastAction.TellTime(date = true), "Tarihi söyle", "")
        }
        return null
    }

    // ---- Yazı içeren komutlar ----

    /** Tırnak işaretleri: düz, kıvrık ve Türkçe klavyedeki biçimler. */
    private const val Q = "\"'“”‘’«»„"

    /**
     * Tırnak içindeki yazı. Açılış tırnağından önce boşluk olmalı (Türkçe kesme işareti "Defteri'ne"
     * açılış sayılmasın); kapanıştan sonra en çok 4 harflik ek gelebilir ("'süt al'ı yaz").
     */
    internal val QUOTED = Regex("(?:^|\\s)[$Q](.+)[$Q]\\p{L}{0,4}(?=\\s|$|[.!?])")

    private val NOTE_TARGET = Regex("^(?:google )?(?:not defter|notlar|not|nota|notum|notlarım|notes|keep|ajanda)\\p{L}*$")
    /** Tek başına not uygulamasını anlatan yönelmeler ("not" tek başına "not ortalaması" da olabilir). */
    internal val NOTE_PLACE = Regex("^(?:notlara|notlarıma|notlarda|notlarımda|notes\\p{L}{0,3}|keep\\p{L}{0,3})$")
    private val APP_WORD = Regex("^(?:uygulama|program)\\p{L}*$")
    private val AND_SAVE = Regex("(?<=\\s(?:yaz|ekle|al))[,\\s]+(?:ve\\s+|sonra\\s+|ardından\\s+)*kaydet\\p{L}*$")
    private val OTHER_WORK = setOf(
        "aç", "açıp", "gir", "girip", "git", "gidip", "bak", "bakıp", "tıkla", "bas", "yaz", "yazıp", "gönder", "sil", "kapat", "kaydet", "paylaş",
    )
    private val WRITE_VERBS = setOf("yaz", "yazar", "yazın", "yazabilir", "yazsana", "ekle", "ekler", "kaydet", "kaydeder", "not")
    private val NOTE_VERBS = setOf("al", "alır", "alabilir", "alın", "et", "eder", "yaz", "düş", "tut")
    private val SEARCH_TARGET = Regex("^(?:google|internet|web|tarayıcı|chrome)\\p{L}*$")
    private val SEARCH_VERBS = setOf("ara", "arar", "arat", "aratır", "arayabilir", "arasana", "bul", "bulur", "sorgula")
    private const val MAX_TEXT = 500

    /**
     * "Not Defteri'ne 'süt al' yaz", "not al: ilaç saat 9'da", "ekmek al diye not al",
     * "Google'da hava durumu ara", "'Ankara hava durumu'nu internette ara", "hava nasıl".
     * Yazının kendisi olduğu gibi (büyük/küçük harf korunarak) kullanılır.
     */
    private fun parseText(goal: String): FastCommand? {
        // "… yaz ve kaydet": kaydetmek zaten not almanın parçasıdır.
        val raw = goal.trim().trimEnd('.', '!', '?', ' ').replace(AND_SAVE, "")
        if (raw.isEmpty() || raw.length > MAX_TEXT + 60) return null
        val words = normalize(raw).split(' ').filter { it.isNotEmpty() && it !in FILLER }.toMutableList()
        while (words.isNotEmpty() && words.last() in QUESTION) words.removeAt(words.lastIndex)
        val weatherWords = setOf("nasıl", "durumu", "durumunu", "bugün", "yarın", "göster", "söyle", "ne", "olacak", "kaç", "derece")
        if (words.size in 2..4 && "hava" in words && words.filter { it != "hava" }.all { it in weatherWords }) {
            val q = if ("yarın" in words) "yarın hava durumu" else "hava durumu"
            return FastCommand("search", FastAction.WebSearch(q), "İnternette \"$q\" ara", "Hava durumu için arama açıldı.")
        }

        // Yaşlı kullanıcıların sık sorduğu bilgiler: internette aranır.
        if (words.size in 1..5 && words.none { w -> w in setOf("ve", "sonra") || listOf("uyandır", "hatırlat", "alarm", "çalar").any { w.startsWith(it) } } && raw.none { it in Q }) {
            val eczane = words.any { it.startsWith("eczane") } && words.any { it.startsWith("nöbetçi") }
            val namaz = words.any { w -> listOf("namaz", "ezan", "iftar", "sahur", "imsak").any { w.startsWith(it) } }
            if (eczane) {
                // Şehir/ilçe adı söylendiyse korunur: "Kadıköy nöbetçi eczane nerede" → "kadıköy nöbetçi eczane".
                val q = words.filterNot { it in setOf("nerede", "hangisi", "hangi", "göster", "bul", "ara", "diye", "listele", "açık", "en", "yakın") }
                    .joinToString(" ").replace(Regex("eczane\\p{L}*"), "eczane").replace(Regex("nöbetçi\\p{L}*"), "nöbetçi")
                return FastCommand("search", FastAction.WebSearch(q), "İnternette \"$q\" ara", "Nöbetçi eczaneler için arama açıldı.")
            }
            if (namaz) return FastCommand("search", FastAction.WebSearch("namaz vakitleri"), "İnternette \"namaz vakitleri\" ara", "Namaz vakitleri için arama açıldı.")
        }

        val quoted = QUOTED.find(raw)
        val text: String
        val rest: List<String>
        if (quoted != null) {
            text = quoted.groupValues[1].trim()
            rest = normalize(raw.replaceRange(quoted.range, " ")).split(' ').filter { it.isNotEmpty() && it !in FILLER }
        } else {
            return parseUnquoted(raw, words)
        }
        if (text.isEmpty() || text.length > MAX_TEXT || rest.isEmpty() || rest.size > 7) return null
        val verb = rest.last()
        val opensNotes = NOTE_TARGET.matches(rest.first().replace("'", ""))
        val targets = rest.dropLast(1).filter {
            it !in setOf("diye", "olarak", "yeni", "bir") && !APP_WORD.matches(it) && !(opensNotes && it in setOf("aç", "açıp", "ve", "içine"))
        }
        val noteTarget = targets.isNotEmpty() && targets.joinToString(" ").replace("'", "").let { t ->
            NOTE_TARGET.matches(t) || t.split(' ').all { NOTE_TARGET.matches(it) || it == "defteri" || it.startsWith("defter") }
        }
        return when {
            verb in WRITE_VERBS && noteTarget -> note(text)
            // "'süt al' diye not al", "'süt al' not al"
            verb in NOTE_VERBS && targets.lastOrNull()?.let { it == "not" || it == "notu" } == true &&
                targets.dropLast(1).all { it == "diye" || NOTE_TARGET.matches(it.replace("'", "")) } -> note(text)
            verb in SEARCH_VERBS && targets.all { SEARCH_TARGET.matches(it.replace("'", "")) } && targets.isNotEmpty() -> search(text)
            else -> null
        }
    }

    /** Tırnaksız biçimler: "not al: …", "… diye not al", "Google'da … ara". */
    private fun parseUnquoted(raw: String, words: List<String>): FastCommand? {
        val tokens = raw.split(Regex("\\s+"))
        if (tokens.size < 3) return null
        val lower = tokens.map { normalize(it).trim(':') }
        // "not al: ilaç saat 9", "not et süt al", "yeni not ekmek al"
        if ((lower[0] == "not" && lower[1] in NOTE_VERBS) || (lower[0] == "yeni" && lower[1] == "not")) {
            val text = tokens.drop(2).joinToString(" ").trimStart(':', ' ')
            return text.takeIf { it.isNotBlank() && it.length <= MAX_TEXT }?.let { note(it) }
        }
        // "Not Defteri'ni aç ve merhaba yaz" (Windows sürümündeki örnekle aynı)
        val ve = lower.indexOf("ve")
        if (ve >= 2 && lower[ve - 1] in OPEN_VERBS && lower.last() in WRITE_VERBS && lower.size - ve >= 3) {
            val target = lower.subList(0, ve - 1).joinToString(" ").replace("'", "")
            if (target.split(' ').all { NOTE_TARGET.matches(it) || it.startsWith("defter") }) {
                val text = tokens.subList(ve + 1, tokens.size - 1).joinToString(" ")
                return text.takeIf { it.isNotBlank() && it.length <= MAX_TEXT }?.let { note(it) }
            }
        }
        // "notlara çay, şeker, tuz yaz", "Notes uygulamasına süt yaz", "not defterine ekmek ekle"
        if (NOTE_PLACE.matches(lower[0].replace("'", "")) || (lower[0] == "not" && lower[1].startsWith("defter"))) {
            var from = if (lower[1].startsWith("defter")) 2 else 1
            if (from < lower.size && APP_WORD.matches(lower[from])) from++
            val body = lower.subList(from.coerceAtMost(lower.size), lower.size - 1)
            // Metnin içinde başka bir iş varsa ("notlara gir ve süt yaz") emin olunamaz.
            if (lower.last() in WRITE_VERBS - "not" && body.isNotEmpty() && body.none { it in OTHER_WORK }) {
                val text = tokens.subList(from, tokens.size - 1).joinToString(" ").trim(' ', ':')
                return text.takeIf { it.isNotBlank() && it.length <= MAX_TEXT }?.let { note(it) }
            }
        }
        // "ekmek al diye not al"
        val diye = lower.indexOf("diye")
        if (diye > 0 && lower.size - diye in 3..3 && lower[diye + 1] == "not" && lower.last() in NOTE_VERBS) {
            return note(tokens.take(diye).joinToString(" ")).takeIf { tokens.take(diye).joinToString(" ").length <= MAX_TEXT }
        }
        // "Google'da hava durumu ara", "internette kahve tarifi ara"
        if (lower.size <= 12 && SEARCH_TARGET.matches(lower[0].replace("'", "")) && lower.last() in SEARCH_VERBS &&
            lower.none { it in OTHER_WORK } // "… sitesini aç ve … bul" birden fazla iştir
        ) {
            val text = tokens.subList(1, tokens.size - 1).withoutDiye().joinToString(" ")
            return text.takeIf { it.isNotBlank() && words.size >= 3 }?.let { search(it) }
        }
        return null
    }

    /** "hava durumu diye ara": sondaki "diye" aranan söz değildir. */
    internal fun List<String>.withoutDiye() = if (size > 1 && normalize(last()) == "diye") dropLast(1) else this

    private fun note(text: String) = FastCommand("note", FastAction.NewNote(text), "Not al: $text", "Not uygulaması yazınızla açıldı.")

    private fun search(text: String) = FastCommand("search", FastAction.WebSearch(text), "İnternette \"$text\" ara", "\"$text\" için arama açıldı.")

    private val QUESTION_WORDS = setOf("kaç", "kaçı", "kaçta", "ne", "nedir", "durumu", "yüzde", "yüzdesi", "kadar", "göster", "söyle")

    internal val TIME = Regex("^(\\d{1,2})(?::(\\d{2}))?(?:'?[a-zçğıöşü]{0,3})?$")
    private val ALARM_WORDS = setOf("saat", "sabah", "akşam", "öğle", "öğleden", "sonra", "gece", "yarın", "buçuk", "buçuğa", "buçukta")

    /** "Saat 7'ye alarm kur", "yarın sabah 6:45'e alarm kur", "akşam 9 buçuğa alarm kur". */
    private fun parseAlarm(words: List<String>): FastCommand? {
        if (words.none { w -> listOf("alarm", "çalar").any { objectIs(w, it) } }) return null
        var hour: Int? = null
        var minute = 0
        for (w in words) {
            val m = TIME.matchEntire(w)
            when {
                m != null -> {
                    if (hour != null) return null
                    hour = m.groupValues[1].toInt()
                    minute = m.groupValues[2].ifEmpty { "0" }.toInt()
                }
                w.startsWith("buçu") -> minute = 30
                w in ALARM_WORDS || objectIs(w, "alarm") || w == "çalar" -> Unit
                else -> return null
            }
        }
        var h = hour ?: return null
        if (h > 23 || minute > 59) return null
        val evening = "akşam" in words || ("öğleden" in words && "sonra" in words) || ("gece" in words && h in 6..11)
        if (evening && h < 12) h += 12
        else if (h == 12 && ("gece" in words || "akşam" in words)) h = 0
        val time = "%02d:%02d".format(h, minute)
        return FastCommand("alarm:$time", FastAction.SetAlarm(h, minute, tomorrow = "yarın" in words), "$time için alarm kur", "Alarm $time için kuruldu.")
    }

    private val ALARM_LABEL = Regex("\\s[$Q]([^$Q]{1,40})[$Q]\\s+(?:etiketli|etiketiyle|adlı|adıyla|isimli|ismiyle)(?=\\s)", RegexOption.IGNORE_CASE)

    private val BRIGHTNESS_VERBS = setOf("yap", "ayarla", "getir", "düşür", "indir", "çıkar", "azalt", "kıs", "artır", "yükselt", "al")
    private val PERCENT = Regex("^(\\d{1,3})(?:'?\\p{L}{1,3})?$")

    /** "Ekran parlaklığını yüzde 20'ye düşür", "parlaklığı %50 yap". */
    private fun parseBrightness(words: List<String>): FastCommand? {
        if (words.size !in 3..5 || words.last() !in BRIGHTNESS_VERBS) return null
        val rest = words.dropLast(1).filterNot { it == "yüzde" || it.startsWith("ekran") }
        if (rest.size != 2 || !rest[0].startsWith("parlaklı")) return null
        val p = PERCENT.matchEntire(rest[1])?.groupValues?.get(1)?.toInt()?.takeIf { it <= 100 } ?: return null
        return FastCommand("brightness:$p", FastAction.Brightness(up = p >= 50, percent = p), "Ekran parlaklığını yüzde $p yap", "Ekran parlaklığı yüzde $p yapıldı.")
    }

    /** "Sesi yüzde 50 yap", "sesi yarıya indir". */
    private fun parseVolumeLevel(words: List<String>): FastCommand? {
        if (words.size !in 3..5 || words.last() !in BRIGHTNESS_VERBS) return null
        val rest = words.dropLast(1).filterNot { it == "yüzde" || it == "telefonun" || it == "medya" || it == "seviyesini" }
        if (rest.size != 2 || rest[0] !in setOf("sesi", "sesini", "ses")) return null
        val p = if (rest[1] == "yarıya") 50 else PERCENT.matchEntire(rest[1])?.groupValues?.get(1)?.toInt()?.takeIf { it <= 100 } ?: return null
        return FastCommand("volume:$p", FastAction.VolumeLevel(p), "Sesi yüzde $p yap", "Ses yüzde $p yapıldı.")
    }

    private val UNITS = mapOf("saniye" to 1, "dakika" to 60, "dk" to 60, "saat" to 3600)

    /** "5 dakikalık zamanlayıcı kur", "10 dakikaya sayaç kur". */
    private fun parseTimer(words: List<String>): FastCommand? {
        if (words.none { w -> listOf("zamanlayıcı", "sayaç", "geri sayım").any { w.startsWith(it.substringBefore(' ')) } }) return null
        var seconds = 0
        var i = 0
        while (i < words.size) {
            val w = words[i]
            val n = w.toIntOrNull()
            when {
                n != null && i + 1 < words.size -> {
                    val unit = UNITS.entries.firstOrNull { words[i + 1].startsWith(it.key) } ?: return null
                    seconds += n * unit.value
                    i++
                }
                w.startsWith("zamanlayıcı") || w.startsWith("sayaç") || w.startsWith("sayac") || w == "geri" || w.startsWith("sayım") -> Unit
                else -> return null
            }
            i++
        }
        if (seconds !in 1..86_399) return null
        val label = describeDuration(seconds)
        return FastCommand("timer:$seconds", FastAction.SetTimer(seconds), "$label zamanlayıcı kur", "$label zamanlayıcı başlatıldı.")
    }

    fun describeDuration(seconds: Int): String = buildList {
        if (seconds >= 3600) add("${seconds / 3600} saat")
        if (seconds % 3600 >= 60) add("${seconds % 3600 / 60} dakika")
        if (seconds % 60 > 0) add("${seconds % 60} saniye")
    }.joinToString(" ")

    /** "0555 123 45 67'yi ara". İsimle arama ("annemi ara") rehber gerektirir; modele gider. */
    private fun parseDial(words: List<String>): FastCommand? {
        val parts = words.toMutableList()
        parts[parts.lastIndex] = parts.last().substringBefore('\'')
        val number = parts.joinToString("")
        if (!Regex("^\\+?\\d{3,15}$").matches(number)) return null
        return FastCommand("dial", FastAction.Dial(number), "$number numarasını tuşla", "$number numarası tuşlandı.")
    }
}
