package tr.tubitak.tagent.core.safety

/**
 * Doğrudan açılabilecek uygulamalar (Windows `apps.rs` karşılığı).
 *
 * Model ve hazır komutlar yalnızca bir **anahtar** verir (ör. `"clock"`,
 * `"settings:wifi"`); açılacak hedef her zaman bu tablodan gelir. Böylece
 * rastgele bir paket, URL veya Intent çalıştırılamaz.
 *
 * Üreticiden bağımsız olsun diye (Xiaomi, Samsung, Google…) mümkün olan her
 * yerde paket adı yerine Android'in standart kategori ve eylemleri kullanılır.
 *
 * Yeni uygulama eklemek: [apps] listesine bir satır. Paket hedefi eklenirse
 * Android 11+ paket görünürlüğü için `app/src/main/AndroidManifest.xml`
 * içindeki `<queries>` bölümüne de paket adı yazılmalıdır.
 */
object AppAllowlist {

    /** Açılış hedefi. */
    sealed interface Target {
        /** Aday paketler sırayla denenir (üreticiye göre paket adı değişebilir). */
        data class Package(val candidates: List<String>) : Target {
            constructor(vararg names: String) : this(names.toList())
        }

        /** Ayarlar ekranı eylemi (`android.settings.…`). */
        data class SettingsAction(val action: String) : Target

        /** Uygulama kategorisi (`Intent.makeMainSelectorActivity`), ör. hesap makinesi. */
        data class Category(val category: String) : Target

        /** Sistemin standart bir eylemi, ör. alarmları göster, kamerayı aç. */
        data class SystemAction(val action: String) : Target
    }

    data class App(val key: String, val labelTr: String, val target: Target, val aliases: Set<String>) {
        val isSettingsPage: Boolean get() = key.startsWith("settings:")
    }

    private fun settings(key: String, label: String, action: String, vararg aliases: String) =
        App("settings:$key", label, Target.SettingsAction("android.settings.$action"), aliases.toSet() + "ayarlar:$key")

    val apps: List<App> = listOf(
        App("settings", "Ayarlar", Target.SettingsAction("android.settings.SETTINGS"), setOf("ayarlar")),
        settings("wifi", "Wi-Fi ayarları", "WIFI_SETTINGS", "wifi", "wi-fi", "kablosuz", "wi-fi ayarları", "wifi ayarları", "kablosuz ayarları"),
        settings("display", "Ekran ayarları", "DISPLAY_SETTINGS", "ekran", "yazı boyutu", "ekran ayarları", "görüntü ayarları", "parlaklık ayarları"),
        settings("bluetooth", "Bluetooth ayarları", "BLUETOOTH_SETTINGS", "bluetooth", "bluetooth ayarları"),
        settings("sound", "Ses ayarları", "SOUND_SETTINGS", "ses ayarları", "zil sesi ayarları"),
        settings("location", "Konum ayarları", "LOCATION_SOURCE_SETTINGS", "konum ayarları", "gps ayarları"),
        settings("battery", "Pil ayarları", "BATTERY_SAVER_SETTINGS", "pil ayarları", "batarya ayarları"),
        settings("accessibility", "Erişilebilirlik ayarları", "ACCESSIBILITY_SETTINGS", "erişilebilirlik ayarları"),
        settings("language", "Dil ayarları", "LOCALE_SETTINGS", "dil ayarları"),
        settings("date", "Tarih ve saat ayarları", "DATE_SETTINGS", "tarih ve saat ayarları", "saat ayarları", "tarih ayarları"),
        settings("apps", "Uygulama ayarları", "APPLICATION_SETTINGS", "uygulama ayarları", "uygulamalar ayarları"),
        settings("data", "Mobil veri ayarları", "DATA_ROAMING_SETTINGS", "mobil veri ayarları", "ağ ayarları"),
        settings("storage", "Depolama ayarları", "INTERNAL_STORAGE_SETTINGS", "depolama ayarları", "hafıza ayarları"),
        settings("security", "Güvenlik ayarları", "SECURITY_SETTINGS", "güvenlik ayarları", "kilit ekranı ayarları", "şifre ayarları"),
        settings("notifications", "Bildirim ayarları", "NOTIFICATION_SETTINGS", "bildirim ayarları", "bildirimler ayarları"),
        settings("nfc", "NFC ayarları", "NFC_SETTINGS", "nfc ayarları"),
        settings("about", "Telefon hakkında", "DEVICE_INFO_SETTINGS", "telefon hakkında", "telefon bilgileri", "cihaz bilgileri"),
        settings("keyboard", "Klavye ayarları", "INPUT_METHOD_SETTINGS", "klavye ayarları"),
        settings("accounts", "Hesap ayarları", "SYNC_SETTINGS", "hesap ayarları", "hesaplar"),
        settings("dnd", "Rahatsız etmeyin ayarları", "ZEN_MODE_SETTINGS", "rahatsız etmeyin ayarları"),
        settings("internet", "İnternet ayarları", "WIRELESS_SETTINGS", "internet ayarları", "kablosuz ve ağlar"),
        App("clock", "Saat", Target.SystemAction("android.intent.action.SHOW_ALARMS"), setOf("saat", "alarm", "alarmlar", "çalar saat")),
        App("calculator", "Hesap Makinesi", Target.Category("android.intent.category.APP_CALCULATOR"), setOf("hesap makinesi", "hesapmakinesi")),
        // Önce telefonun kendi "Notlar" uygulaması, sonra Google Keep.
        App(
            "notes", "Notlar",
            Target.Package(
                "com.miui.notes", "com.samsung.android.app.notes", "com.coloros.note", "com.oneplus.note", "com.huawei.notepad", "com.google.android.keep",
            ),
            setOf("notlar", "notlarım", "not defteri"),
        ),
        App("calendar", "Takvim", Target.Category("android.intent.category.APP_CALENDAR"), setOf("takvim", "ajanda")),
        App("contacts", "Rehber", Target.Category("android.intent.category.APP_CONTACTS"), setOf("rehber", "kişiler", "kişi listesi")),
        App("phone", "Telefon", Target.SystemAction("android.intent.action.DIAL"), setOf("telefon", "arama", "tuş takımı")),
        App("messages", "Mesajlar", Target.Category("android.intent.category.APP_MESSAGING"), setOf("mesajlar", "sms")),
        App("gallery", "Galeri", Target.Category("android.intent.category.APP_GALLERY"), setOf("galeri", "fotoğraflar", "resimler")),
        App("camera", "Kamera", Target.SystemAction("android.media.action.STILL_IMAGE_CAMERA"), setOf("kamera", "fotoğraf makinesi")),
        App("maps", "Haritalar", Target.Category("android.intent.category.APP_MAPS"), setOf("harita", "haritalar")),
        App("email", "E-posta", Target.Category("android.intent.category.APP_EMAIL"), setOf("e-posta", "eposta", "mail")),
        App("music", "Müzik", Target.Category("android.intent.category.APP_MUSIC"), setOf("müzik")),
        App("chrome", "Chrome", Target.Package("com.android.chrome"), setOf("chrome", "krom")),
        App("browser", "Tarayıcı", Target.Category("android.intent.category.APP_BROWSER"), setOf("tarayıcı", "internet")),
        App("whatsapp", "WhatsApp", Target.Package("com.whatsapp", "com.whatsapp.w4b"), setOf("whatsapp", "vatsap", "watsap")),
        App("youtube", "YouTube", Target.Package("com.google.android.youtube"), setOf("youtube", "yutup")),
    )

    /** Anahtar veya takma addan uygulamayı bulur; listede yoksa `null` (açılmaz). */
    fun resolve(name: String): App? {
        val key = normalize(name)
        if (key.isEmpty()) return null
        return apps.firstOrNull { app ->
            app.key == key || normalize(app.labelTr) == key || app.aliases.any { normalize(it) == key }
        }
    }

    /** `<queries>` için gereken paket adları (testte manifestle karşılaştırılır). */
    val packageNames: Set<String>
        get() = apps.mapNotNull { it.target as? Target.Package }.flatMap { it.candidates }.toSet()

    /**
     * Türkçe büyük/küçük harf farkını giderir: "WI-FI", "Wi-Fi" ve "wı-fı" aynı
     * anahtara düşer (Türkçe yerelde `I` küçültülünce `ı` olur).
     */
    internal fun normalize(s: String): String =
        s.trim().lowercase(TURKISH).replace('ı', 'i').replace("i̇", "i")

    private val TURKISH = java.util.Locale.forLanguageTag("tr-TR")
}
