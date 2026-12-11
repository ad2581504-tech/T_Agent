package tr.tubitak.tagent.core.safety

/**
 * Doğrudan açılabilecek uygulamalar (Windows `apps.rs` karşılığı).
 *
 * Model yalnızca bir **anahtar** verir (ör. `"saat"`, `"ayarlar:wifi"`);
 * açılacak hedef her zaman bu tablodan gelir. Böylece model rastgele bir
 * paket, URL veya Intent çalıştıramaz.
 */
object AppAllowlist {

    /** Açılış hedefi: ya bir paket (başlatıcı Intent'i) ya da bir Ayarlar ekranı eylemi. */
    sealed interface Target {
        /** Aday paketler sırayla denenir (üreticiye göre paket adı değişir: Google, Samsung…). */
        data class Package(val candidates: List<String>) : Target {
            constructor(vararg names: String) : this(names.toList())
        }
        data class SettingsAction(val action: String) : Target
    }

    data class App(val key: String, val labelTr: String, val target: Target, val aliases: Set<String>)

    val apps: List<App> = listOf(
        App("settings", "Ayarlar", Target.SettingsAction("android.settings.SETTINGS"), setOf("ayarlar")),
        App("settings:wifi", "Wi-Fi ayarları", Target.SettingsAction("android.settings.WIFI_SETTINGS"), setOf("ayarlar:wifi", "wifi", "wi-fi", "kablosuz")),
        App("settings:display", "Ekran ayarları", Target.SettingsAction("android.settings.DISPLAY_SETTINGS"), setOf("ayarlar:ekran", "ekran", "yazı boyutu")),
        App("settings:bluetooth", "Bluetooth ayarları", Target.SettingsAction("android.settings.BLUETOOTH_SETTINGS"), setOf("ayarlar:bluetooth", "bluetooth")),
        App("clock", "Saat", Target.Package("com.google.android.deskclock", "com.sec.android.app.clockpackage"), setOf("saat", "alarm", "çalar saat")),
        App("calculator", "Hesap Makinesi", Target.Package("com.google.android.calculator", "com.sec.android.app.popupcalculator"), setOf("hesap makinesi", "hesapmakinesi")),
        App("phone", "Telefon", Target.Package("com.google.android.dialer", "com.samsung.android.dialer"), setOf("telefon", "arama", "rehber")),
        App("messages", "Mesajlar", Target.Package("com.google.android.apps.messaging", "com.samsung.android.messaging"), setOf("mesajlar", "sms")),
        App("whatsapp", "WhatsApp", Target.Package("com.whatsapp"), setOf("whatsapp", "vatsap")),
        App("chrome", "Chrome", Target.Package("com.android.chrome"), setOf("chrome", "tarayıcı", "internet")),
        App("camera", "Kamera", Target.Package("com.google.android.GoogleCamera", "com.sec.android.app.camera"), setOf("kamera", "fotoğraf")),
    )

    /** Anahtar veya takma addan uygulamayı bulur; listede yoksa `null` (açılmaz). */
    fun resolve(name: String): App? {
        val key = normalize(name)
        if (key.isEmpty()) return null
        return apps.firstOrNull { app ->
            app.key == key || normalize(app.labelTr) == key || app.aliases.any { normalize(it) == key }
        }
    }

    /**
     * Türkçe büyük/küçük harf farkını giderir: "WI-FI", "Wi-Fi" ve "wı-fı" aynı
     * anahtara düşer (Türkçe yerelde `I` küçültülünce `ı` olur).
     */
    internal fun normalize(s: String): String =
        s.trim().lowercase(TURKISH).replace('ı', 'i').replace("i̇", "i")

    private val TURKISH = java.util.Locale.forLanguageTag("tr-TR")
}
