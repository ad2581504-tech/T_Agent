package tr.tubitak.tagent.app.fastpath

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.tubitak.tagent.core.agent.FastActionExecutor
import tr.tubitak.tagent.core.agent.FastPath
import tr.tubitak.tagent.core.agent.FastOutcome
import tr.tubitak.tagent.core.agent.FastPath.FastAction
import tr.tubitak.tagent.core.agent.FastPath.VolumeChange
import tr.tubitak.tagent.core.safety.AppAllowlist

/**
 * Hazır komutları Android'in herkese açık Intent ve API'leriyle uygular.
 * Erişilebilirlik hizmeti gerekmez; ek izin olarak yalnızca alarm kurma ve
 * Wi-Fi durumunu okuma (ikisi de "normal" izin, kullanıcıya sorulmaz) kullanılır.
 *
 * Sistemin geri okuyabildiği sonuçlar (fener, ses seviyesi, Wi-Fi zaten açık)
 * "doğrulandı" sayılır; uygulama veya panel açmak yalnızca "uygulandı" sayılır.
 */
class AndroidFastActionExecutor(
    context: Context,
    private val installed: InstalledApps = InstalledApps(context),
    /** Telefonun genel düğmesine bas (AccessibilityService.GLOBAL_ACTION_*); hizmet bağlı değilse `null`. */
    private val globalAction: (Int) -> Boolean? = { null },
) : FastActionExecutor {
    private val context = context.applicationContext

    override suspend fun execute(action: FastAction): FastOutcome = when (action) {
        is FastAction.OpenApp -> openApp(action.key)
        is FastAction.OpenInstalledApp -> openInstalled(action.names)
        is FastAction.Torch -> torch(action.on)
        is FastAction.Volume -> volume(action.change)
        is FastAction.Wifi -> wifi(action.on)
        is FastAction.SetAlarm -> setAlarm(action)
        is FastAction.SetTimer -> launch(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "T-Agent")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
            missing = "Bu telefonda zamanlayıcı kurabilen bir saat uygulaması bulunamadı.",
        ).copy(sayTr = "${FastPath.describeDuration(action.seconds)} için zamanlayıcıyı açtım. Geri sayım başlamadıysa başlat (▶) düğmesine dokunun.")
        is FastAction.Dial -> launch(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", action.number, null)),
            missing = "Bu cihazda telefon uygulaması yok.",
            note = "Aramak için yeşil düğmeye dokunun.",
        )
        FastAction.TextSize -> launchFirst(
            listOf(Intent(TEXT_READING_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS)),
            note = "\"Yazı boyutu\" kaydırıcısını sağa çekin.",
        )
        FastAction.Battery -> battery()
        is FastAction.PhoneInfo -> phoneInfo(action.kind)
        is FastAction.VolumeLevel -> volumeLevel(action.percent)
        is FastAction.TellTime -> tellTime(action.date)
        is FastAction.Ringer -> ringer(action.vibrate)
        is FastAction.Panel -> panel(action.feature, action.on)
        is FastAction.Brightness -> panel(FastPath.Feature.Brightness, action.up)
        is FastAction.ScreenTimeout -> launchFirst(
            listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)),
            note = "Ekran ayarlarındaki \"Ekran zaman aşımı\" ya da \"Uyku\" satırından ${FastPath.describeDuration(action.seconds)} seçin.",
        )
        is FastAction.NewNote -> newNote(action.text)
        is FastAction.WebSearch -> webSearch(action.query, action.inChrome)
        is FastAction.Global -> global(action.kind)
        is FastAction.CallContact -> callContact(action)
        // Mesajlar MessageFlow ile (onay ve ekran denetimiyle) gönderilir; buraya gelmez.
        is FastAction.SendMessage -> FastOutcome(false, detailTr = "Mesaj gönderme burada yapılmaz.")
        is FastAction.YouTube -> youtube(action.query)
        is FastAction.Navigate -> launchFirst(
            listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(action.destination))),
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(action.destination))),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(action.destination))),
            ),
            note = "Yola çıkmak için haritadaki \"Başlat\" düğmesine dokunun.",
        )
        is FastAction.ShowMap -> launchFirst(
            listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse(if (action.query == null) "geo:0,0?z=16" else "geo:0,0?q=" + Uri.encode(action.query))),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(action.query ?: "konumum"))),
            ),
        )
        is FastAction.Say -> FastOutcome(true, verified = true, detailTr = action.text)
        is FastAction.Translate -> launchWeb(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://translate.google.com/?sl=auto&tl=${action.language}&op=translate&text=" + Uri.encode(action.text)),
            ),
            note = "${action.languageTr} çevirisi ekranda.",
        )
        FastAction.Camera -> launch(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            missing = "Bu cihazda kamera uygulaması bulunamadı.",
            note = "Çekmek için deklanşöre dokunun.",
        )
        is FastAction.Media -> media(action.kind)
        is FastAction.OpenUrl -> openUrl(action.url, action.inChrome)
        // Tuşlara SaveFlow basar; burada yalnızca telefonun kendi hesabı söylenir.
        is FastAction.Calculate -> FastOutcome(true, verified = true, detailTr = action.text)
        FastAction.DeviceVersion -> FastOutcome(
            true,
            verified = true,
            detailTr = "Telefonunuzda Android ${Build.VERSION.RELEASE} var (${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}).",
        )
        is FastAction.ShowCalendarDay -> launch(
            // Etkinliğin kaydedildiği takvim: iki takvim uygulaması varsa "hangisiyle açılsın" penceresi çıkmasın.
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${calendarTime(action.dayOffset, action.hour, action.minute)}")).setPackage(action.app),
            missing = "Takvim açılamadı.",
        )
        is FastAction.CalendarEvent -> launch(
            Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI).apply {
                putExtra(android.provider.CalendarContract.Events.TITLE, action.title)
                val begin = calendarTime(action.dayOffset, action.hour, action.minute)
                if (action.hour == null) putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, begin + 60 * 60 * 1000L)
                // Kaydedilmeden açık kalmış eski form öne gelmesin; o form da silinmeden yerinde kalır.
                addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            },
            missing = "Bu telefonda takvim uygulaması bulunamadı.",
        ).copy(sayTr = "Takvim \"${action.title}\" etkinliğiyle açıldı. Kaydetmek için Kaydet'e (✓) dokunun.")
        is FastAction.AddContact -> launch(
            Intent(android.provider.ContactsContract.Intents.Insert.ACTION).setType(android.provider.ContactsContract.RawContacts.CONTENT_TYPE)
                .putExtra(android.provider.ContactsContract.Intents.Insert.NAME, action.name)
                .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, action.phone),
            missing = "Bu telefonda rehber uygulaması bulunamadı.",
            note = "Kaydetmek için Kaydet'e dokunun.",
        )
        // Alarmı değiştirme ve dosya silme SaveFlow ile (onay ve ekran denetimiyle) yapılır; buraya gelmez.
        is FastAction.ChangeAlarm, is FastAction.DeleteFile -> FastOutcome(false, detailTr = "Bunun için T-Agent Yardımcı hizmeti gerekli.")
        is FastAction.RevokePermission -> installed.find(action.names)?.let {
            launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", it.packageName, null)), missing = "Uygulamanın ayar sayfası açılamadı.")
        } ?: FastOutcome(false, detailTr = "Bu uygulama telefonda bulunamadı.")
        is FastAction.ShowFolder -> launchFirst(
            buildList {
                val dir = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:${action.folder.path}")
                add(Intent(Intent.ACTION_VIEW).setDataAndType(dir, "vnd.android.document/directory"))
                if (action.folder == tr.tubitak.tagent.core.agent.PhoneFolder.Download) add(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))
            },
        )
        FastAction.VideoCapture -> launch(
            Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA),
            missing = "Bu cihazda kamera uygulaması bulunamadı.",
            note = "Çekmek için kayıt düğmesine dokunun.",
        )
    }

    /** Rehber kaydında bu ad ve numara var mı? Rehber izni yoksa `null`. */
    suspend fun contactSaved(name: String, phone: String): Boolean? {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        return if (granted) withContext(Dispatchers.IO) { Contacts.exists(context, name, phone) } else null
    }

    /** İzin açık mı, sistemin izin kaydından. Uygulama bulunamadıysa `null`. */
    suspend fun permissionOn(action: FastAction.RevokePermission): Boolean? {
        val pkg = installed.find(action.names)?.packageName ?: return null
        return action.permission.names.any {
            context.packageManager.checkPermission("android.permission.$it", pkg) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    /** Ayar şu an açık mı, telefonun kendi kaydından (ek izin gerekmez). Okunamıyorsa `null`: o zaman ekrandaki anahtara bakılır. */
    fun settingOn(action: FastAction): Boolean? = runCatching {
        val resolver = context.contentResolver
        fun flag(value: Int) = if (value < 0) null else value > 0
        when ((action as? FastAction.Panel)?.feature) {
            null -> if (action is FastAction.Wifi) @Suppress("DEPRECATION") context.getSystemService(WifiManager::class.java)?.isWifiEnabled else null
            FastPath.Feature.Bluetooth -> flag(Settings.Global.getInt(resolver, Settings.Global.BLUETOOTH_ON, -1))
            FastPath.Feature.Airplane -> flag(Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, -1))
            FastPath.Feature.Rotation -> flag(Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, -1))
            FastPath.Feature.Location ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled else null
            FastPath.Feature.BatterySaver -> context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode
            FastPath.Feature.DarkMode -> when (context.getSystemService(android.app.UiModeManager::class.java)?.nightMode) {
                android.app.UiModeManager.MODE_NIGHT_YES -> true
                android.app.UiModeManager.MODE_NIGHT_NO -> false
                else -> null
            }
            else -> null
        }
    }.getOrNull()

    /** Telefonun sıradaki alarmı (izin gerekmez) bu saatte mi? */
    fun nextAlarmIs(hour: Int, minute: Int): Boolean = nextAlarm()?.let { it.hour == hour && it.minute == minute } == true

    private fun nextAlarm(): java.time.ZonedDateTime? = runCatching {
        context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock
            ?.let { java.time.Instant.ofEpochMilli(it.triggerTime).atZone(java.time.ZoneId.systemDefault()) }
    }.getOrNull()

    /**
     * Alarmı sessizce kurar ve telefonun "sıradaki alarm" kaydından geri okur. Okunamazsa (daha erken bir alarm
     * varsa ya da telefon kurmadıysa) "kuruldu" denmez; gerisini [tr.tubitak.tagent.core.agent.SaveFlow] denetler.
     */
    private suspend fun setAlarm(action: FastAction.SetAlarm): FastOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, action.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, action.label ?: "T-Agent")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, !action.showUi)
        if (action.daily) intent.putExtra(AlarmClock.EXTRA_DAYS, ArrayList((java.util.Calendar.SUNDAY..java.util.Calendar.SATURDAY).toList()))
        val outcome = launch(intent, missing = "Bu telefonda alarm kurabilen bir saat uygulaması bulunamadı.")
        if (!outcome.success || action.showUi) return outcome
        val time = "%02d:%02d".format(action.hour, action.minute)
        repeat(10) {
            kotlinx.coroutines.delay(200)
            val next = nextAlarm()?.takeIf { it.hour == action.hour && it.minute == action.minute } ?: return@repeat
            val today = java.time.LocalDate.now()
            val day = when (next.toLocalDate()) {
                today -> "bugün"
                today.plusDays(1) -> "yarın"
                else -> next.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.forLanguageTag("tr-TR")))
            }
            return FastOutcome(true, verified = true, detailTr = "Telefonun sıradaki alarmı $day $time.")
        }
        return outcome.copy(sayTr = "$time için alarm istedim ama kurulduğunu göremedim. Lütfen alarm listesine bakın.")
    }

    /** Bugünden [dayOffset] gün sonrası. Saat yoksa öğlen: tüm gün etkinliğinde saat dilimi farkı günü kaydırmasın. */
    private fun calendarTime(dayOffset: Int, hour: Int?, minute: Int): Long =
        java.time.LocalDate.now().plusDays(dayOffset.toLong())
            .atTime(hour ?: 12, if (hour == null) 0 else minute)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Siteyi açar; Chrome istendiyse Chrome'da, Chrome yoksa varsayılan tarayıcıda. */
    private fun openUrl(url: String, inChrome: Boolean): FastOutcome {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        if (inChrome) {
            val chrome = launch(Intent(view).setPackage("com.android.chrome"), missing = "")
            if (chrome.success) return chrome
        }
        val outcome = launchWeb(view)
        return if (inChrome && outcome.success) outcome.copy(detailTr = "Chrome bulunamadı; varsayılan tarayıcıda açtım.") else outcome
    }

    /** Çalan medyaya tuş gönderir (müzik/video uygulaması hangisiyse). */
    private fun media(kind: FastAction.MediaKind): FastOutcome {
        val am = context.getSystemService(AudioManager::class.java) ?: return FastOutcome(false, detailTr = "Ses servisine ulaşılamadı.")
        val code = when (kind) {
            FastAction.MediaKind.Play -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
            FastAction.MediaKind.Pause -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
            FastAction.MediaKind.Next -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            FastAction.MediaKind.Previous -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
        return FastOutcome(true, verified = false)
    }

    /** İzin listesindeki uygulama; telefon onu bu yolla açamıyorsa ana ekrandaki adıyla aranır ("Galeri" → "Gallery"). */
    private suspend fun openApp(key: String): FastOutcome {
        val app = AppAllowlist.resolve(key) ?: return FastOutcome(false, detailTr = "Bu uygulama izin listesinde yok.")
        val outcome = openListed(app)
        if (outcome.success || app.isSettingsPage) return outcome
        return openInstalled(listOf(app.labelTr)).takeIf { it.success } ?: outcome
    }

    private fun openListed(app: AppAllowlist.App): FastOutcome {
        val missing = "${app.labelTr} bu telefonda bulunamadı."
        return when (val target = app.target) {
            is AppAllowlist.Target.Package -> {
                val intent = target.candidates.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
                    ?: return FastOutcome(false, detailTr = missing)
                launch(intent, missing)
            }
            is AppAllowlist.Target.SettingsAction ->
                // Önceki görevden açık kalmış bir arama ya da yardım sayfası öne gelmesin: Ayarlar baştan açılır.
                launchFirst(listOf(target.action, Settings.ACTION_SETTINGS).map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK) })
            is AppAllowlist.Target.Category ->
                launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, target.category), missing)
            is AppAllowlist.Target.SystemAction -> launch(Intent(target.action), missing)
        }
    }

    private suspend fun openInstalled(names: List<String>): FastOutcome {
        val app = installed.find(names)
            ?: return FastOutcome(false, detailTr = "Telefonda \"${names.first()}\" adında bir uygulama bulamadım. Adını ana ekranda göründüğü gibi yazmayı deneyin.")
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return FastOutcome(false, detailTr = "${app.label} açılamadı.")
        val outcome = launch(intent, missing = "${app.label} açılamadı.")
        // Ad yanlış yazıldıysa hangi uygulamanın açıldığını söyle.
        return if (outcome.success) outcome.copy(detailTr = "Açılan uygulama: ${app.label}.") else outcome
    }

    /** Model ve hazır komutlar için ortak: önce izin listesi, yoksa kurulu uygulamalarda ara. */
    suspend fun openByName(name: String): FastOutcome =
        if (AppAllowlist.resolve(name) != null) openApp(name) else openInstalled(listOf(name))

    private fun battery(): FastOutcome {
        val bm = context.getSystemService(BatteryManager::class.java)
            ?: return FastOutcome(false, detailTr = "Pil bilgisi okunamadı.")
        // Durum çubuğundaki sayı bu duyurudan gelir; yoksa pil sürücüsünün değeri.
        val shown = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val scale = shown?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
        val level = if (scale > 0) shown!!.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / scale else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (level !in 0..100) return FastOutcome(false, detailTr = "Pil bilgisi okunamadı.")
        val charging = bm.isCharging
        val text = "Pil yüzde $level" + if (charging) ", şarj oluyor." else "."
        val advice = if (!charging && level <= 20) " Telefonu şarja takmanızı öneririm." else ""
        return FastOutcome(true, verified = true, detailTr = text + advice)
    }

    private fun phoneInfo(kind: FastAction.InfoKind): FastOutcome {
        val text = when (kind) {
            FastAction.InfoKind.Storage -> {
                val fs = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                "Telefonda ${gb(fs.availableBytes)} GB boş yer var (toplam ${gb(fs.totalBytes)} GB)."
            }
            FastAction.InfoKind.NextAlarm -> nextAlarm()?.let {
                "Sıradaki alarm " + it.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE HH:mm", java.util.Locale.forLanguageTag("tr-TR"))) + "."
            } ?: "Kurulu alarm yok."
            FastAction.InfoKind.Network -> {
                val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                when {
                    caps == null || !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "İnternet bağlantısı yok."
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "İnternete bağlısınız (Wi-Fi)."
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "İnternete bağlısınız (mobil veri)."
                    else -> "İnternete bağlısınız."
                }
            }
        }
        return FastOutcome(true, verified = true, detailTr = text)
    }

    private fun gb(bytes: Long) = String.format(java.util.Locale.forLanguageTag("tr-TR"), "%.1f", bytes / 1e9)

    private fun volumeLevel(percent: Int): FastOutcome {
        val audio = context.getSystemService(AudioManager::class.java) ?: return FastOutcome(false, detailTr = "Ses ayarına ulaşılamadı.")
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val want = Math.round(max * percent / 100f)
        return try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, want, AudioManager.FLAG_SHOW_UI)
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (now == want) FastOutcome(true, verified = true, detailTr = "Ses seviyesi $now/$max.") else FastOutcome(false, detailTr = "Telefon sesi değiştirmedi. Yan taraftaki ses tuşunu kullanabilirsiniz.")
        } catch (_: SecurityException) {
            FastOutcome(false, detailTr = "\"Rahatsız Etmeyin\" açıkken ses değiştirilemiyor. Önce onu kapatın.")
        }
    }

    private fun tellTime(date: Boolean): FastOutcome {
        val tr = java.util.Locale.forLanguageTag("tr-TR")
        val now = java.time.LocalDateTime.now()
        val text = if (date) {
            "Bugün " + now.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", tr)) + "."
        } else {
            "Saat " + now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", tr)) + "."
        }
        return FastOutcome(true, verified = true, detailTr = text)
    }

    private fun ringer(vibrate: Boolean): FastOutcome {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return FastOutcome(false, detailTr = "Ses ayarına ulaşılamadı.")
        return try {
            audio.ringerMode = if (vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            val now = audio.ringerMode
            val ok = now == (if (vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL)
            if (!ok) return FastOutcome(false, detailTr = "Telefon zil modunu değiştirmedi. Yan taraftaki ses tuşuna basıp zil simgesinden değiştirebilirsiniz.")
            FastOutcome(true, verified = true, detailTr = if (vibrate) "Telefon titreşimde." else "Zil sesi açık.")
        } catch (_: SecurityException) {
            FastOutcome(false, detailTr = "\"Rahatsız Etmeyin\" açıkken zil modu değiştirilemiyor. Önce onu kapatın.")
        }
    }

    /** Android, uygulamaların bu özellikleri kendisi açıp kapatmasına izin vermez: ilgili panel açılır. */
    private fun panel(feature: FastPath.Feature, on: Boolean): FastOutcome {
        val intents = when (feature) {
            FastPath.Feature.Bluetooth -> listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            FastPath.Feature.Location -> listOf(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            FastPath.Feature.Airplane -> listOf(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            FastPath.Feature.MobileData -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                add(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
                add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            FastPath.Feature.Brightness -> listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            FastPath.Feature.DarkMode -> listOf(Intent(DARK_THEME_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS))
            FastPath.Feature.DoNotDisturb -> listOf(Intent(ZEN_MODE_SETTINGS), Intent(Settings.ACTION_SOUND_SETTINGS))
            FastPath.Feature.Hotspot -> listOf(Intent(TETHER_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            FastPath.Feature.BatterySaver -> listOf(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            FastPath.Feature.Nfc -> listOf(Intent(Settings.ACTION_NFC_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            FastPath.Feature.Rotation -> listOf(Intent(AUTO_ROTATE_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS))
            FastPath.Feature.Magnifier -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (feature == FastPath.Feature.Magnifier) {
            return launchFirst(intents, note = "Listede \"Büyütme\" seçeneğine dokunup açın.")
        }
        if (feature == FastPath.Feature.Brightness) {
            val dir = if (on) "sağa" else "sola"
            // Parlaklık çubuğu üstten açılan hızlı ayarlar panelinde: ayarlar sayfasından daha pratik.
            if (globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) == true) {
                return FastOutcome(true, verified = false, detailTr = "Üstte açılan paneldeki parlaklık çubuğunu $dir çekin.")
            }
            return launchFirst(intents, note = "Parlaklık kaydırıcısını $dir çekin.")
        }
        val verb = if (on) "açmak" else "kapatmak"
        return launchFirst(intents, note = "${feature.labelTr} özelliğini $verb için anahtarına dokunun.")
    }

    /**
     * Not uygulamasını yazıyla açar (paylaş Intent'i). Bilinen not uygulamalarından biri kuruluysa
     * doğrudan o açılır; yoksa telefon hangi uygulamayla açılacağını sorar. Yazı panoya da kopyalanır.
     */
    private suspend fun newNote(text: String): FastOutcome {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching {
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("T-Agent not", text))
        }
        val pm = context.packageManager
        fun takesText(p: String) = pm.queryIntentActivities(Intent(send).setPackage(p), 0).isNotEmpty()
        // Bilinen not uygulamalarından biri yoksa adı "Notlar" / "Notes" olan uygulama.
        val pkg = NOTE_APPS.firstOrNull(::takesText) ?: installed.find(listOf("Notlar"))?.packageName?.takeIf(::takesText)
        val outcome = if (pkg != null) {
            launch(Intent(send).setPackage(pkg), missing = "Not uygulaması açılamadı.")
        } else {
            launch(Intent.createChooser(send, "Notu hangi uygulamaya yazayım?"), missing = "Telefonda not uygulaması bulunamadı.")
        }
        val tail = if (pkg != null) "Kaydetmek için not uygulamasında geri tuşuna veya ✓ işaretine basın." else "Listeden not uygulamanızı seçin."
        return if (outcome.success) outcome.copy(detailTr = "$tail Yazı panoya da kopyalandı.") else outcome
    }

    private fun webSearch(query: String, inChrome: Boolean = false): FastOutcome {
        if (inChrome) return openUrl("https://www.google.com/search?q=" + Uri.encode(query), inChrome = true)
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query)
        // Birden çok arama uygulaması varken sistem "hangisiyle açılsın" penceresi açıyor ve iş orada kalıyordu: yalnızca varsayılanı belliyse o açılır.
        handlerOf(search)?.let { pkg -> launch(search.setPackage(pkg), missing = "").takeIf { it.success }?.let { return it } }
        return launchWeb(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
    }

    /** İsteği karşılayacak tek uygulama; sistem kullanıcıya soracaksa (seçim ekranı) ya da karşılayan yoksa `null`. */
    private fun handlerOf(intent: Intent): String? =
        context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            ?.takeIf { it != "android" && "resolver" !in it }

    /** Web adresini açar. Karşılayan uygulama belli değilse varsayılan tarayıcıda, o da yoksa Chrome'da: seçim ekranı çıkmasın. */
    private fun launchWeb(view: Intent, note: String? = null): FastOutcome {
        val browser = Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE)
        for (pkg in listOf(handlerOf(view) ?: handlerOf(browser), "com.android.chrome").filterNotNull().distinct()) {
            launch(Intent(view).setPackage(pkg), missing = "", note = note).takeIf { it.success }?.let { return it }
        }
        return launch(view, missing = "Telefonda internet tarayıcısı bulunamadı.", note = note)
    }

    private fun global(kind: FastPath.GlobalKind): FastOutcome {
        val code = when (kind) {
            FastPath.GlobalKind.Back -> android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
            FastPath.GlobalKind.Home -> android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
            FastPath.GlobalKind.Recents -> android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
            FastPath.GlobalKind.Screenshot -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    return FastOutcome(false, detailTr = "Ekran görüntüsü için Android 9 veya üstü gerekir. Güç ve ses kısma tuşuna birlikte basın.")
                }
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            }
            FastPath.GlobalKind.CloseShade ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
                else android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
            FastPath.GlobalKind.Notifications -> android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            FastPath.GlobalKind.QuickSettings -> android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            FastPath.GlobalKind.Lock -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    return FastOutcome(false, detailTr = "Ekranı kilitlemek için Android 9 veya üstü gerekir. Yan tuşa basabilirsiniz.")
                }
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            }
        }
        return when (globalAction(code)) {
            true -> FastOutcome(true, verified = false)
            false -> FastOutcome(false, detailTr = "${kind.labelTr} açılamadı.")
            null -> FastOutcome(false, detailTr = "Bunun için T-Agent Yardımcı hizmeti çalışıyor olmalı (ana ekrandaki karta bakın).")
        }
    }

    /**
     * Rehberde kişiyi adıyla bulur ve numarasını tuşlar (aramayı kullanıcı yeşil düğmeyle başlatır).
     * Rehber izni yoksa sonuç ekranında "Rehber iznini ver" düğmesi çıkar.
     */
    private suspend fun callContact(action: FastAction.CallContact): FastOutcome {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return FastOutcome(
                false,
                detailTr = "\"${action.display}\" kişisini rehberde bulabilmem için rehber izni gerekiyor. Aşağıdaki düğmeye dokunun.",
                needsPermission = "contacts",
            )
        }
        val match = withContext(Dispatchers.IO) { Contacts.find(context, action.candidates) }
        if (match == null) {
            if (action.searchIfMissing) return webSearch(action.display)
            return FastOutcome(false, detailTr = "Rehberde \"${action.display}\" adında bir kişi bulamadım. Kişinin rehberde kayıtlı adını yazmayı deneyin.")
        }
        val outcome = launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", match.number, null)), missing = "Bu cihazda telefon uygulaması yok.")
        return if (outcome.success) outcome.copy(detailTr = "${match.name} tuşlandı. Aramak için yeşil düğmeye dokunun.") else outcome
    }

    /** YouTube'da arama: uygulama varsa onda, yoksa tarayıcıda. */
    private fun youtube(query: String): FastOutcome {
        val app = Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", query)
        val inApp = launch(app, missing = "")
        if (inApp.success) return inApp.copy(detailTr = "İstediğiniz videoya dokunun.")
        return launch(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))),
            missing = "Telefonda YouTube veya internet tarayıcısı bulunamadı.",
            note = "İstediğiniz videoya dokunun.",
        )
    }

    private fun torch(on: Boolean): FastOutcome {
        val camera = context.getSystemService(CameraManager::class.java)
            ?: return FastOutcome(false, detailTr = "Bu cihazda fener yok.")
        return try {
            val id = camera.cameraIdList.firstOrNull { id ->
                val c = camera.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return FastOutcome(false, detailTr = "Bu cihazda fener yok.")
            camera.setTorchMode(id, on)
            FastOutcome(true, verified = true, detailTr = if (on) "Fener açık." else "Fener kapalı.")
        } catch (_: CameraAccessException) {
            FastOutcome(false, detailTr = "Kamera şu an başka bir uygulamada kullanılıyor; fener açılamadı.")
        } catch (_: IllegalArgumentException) {
            FastOutcome(false, detailTr = "Bu cihazda fener yok.")
        }
    }

    private fun volume(change: VolumeChange): FastOutcome {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return FastOutcome(false, detailTr = "Ses ayarına ulaşılamadı.")
        val stream = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(stream)
        val before = audio.getStreamVolume(stream)
        return try {
            when (change) {
                VolumeChange.Mute -> {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                    if (audio.isStreamMute(stream) || audio.getStreamVolume(stream) == 0) FastOutcome(true, verified = true, detailTr = "Ses kapalı.")
                    else FastOutcome(false, detailTr = "Telefon sesi kapatmama izin vermedi. Yan taraftaki ses tuşuyla kapatabilirsiniz.")
                }
                VolumeChange.Max -> {
                    audio.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI)
                    val after = audio.getStreamVolume(stream)
                    FastOutcome(true, verified = after == max, detailTr = "Ses seviyesi $after/$max.")
                }
                VolumeChange.Up, VolumeChange.Down -> {
                    val up = change == VolumeChange.Up
                    if (up && before >= max) return FastOutcome(true, verified = true, detailTr = "Ses zaten en yüksek seviyede.")
                    if (!up && before <= 0) return FastOutcome(true, verified = true, detailTr = "Ses zaten kapalı.")
                    val delta = maxOf(1, max / 5) * if (up) 1 else -1
                    audio.setStreamVolume(stream, (before + delta).coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
                    val after = audio.getStreamVolume(stream)
                    FastOutcome(true, verified = after != before, detailTr = "Ses seviyesi $before/$max → $after/$max.")
                }
            }
        } catch (_: SecurityException) {
            // "Rahatsız etmeyin" açıkken sistem ses değişikliğini engelleyebilir.
            FastOutcome(false, detailTr = "Telefon şu an ses değişikliğine izin vermiyor (Rahatsız Etmeyin açık olabilir).")
        }
    }

    /**
     * Android 10'dan beri uygulamalar Wi-Fi'yi kendisi açıp kapatamaz; kullanıcıya
     * tek dokunuşluk hızlı panel gösterilir. Wi-Fi zaten istenen durumdaysa panel açılmaz.
     */
    @Suppress("DEPRECATION")
    private fun wifi(on: Boolean): FastOutcome {
        val wifi = context.getSystemService(WifiManager::class.java)
        if (wifi != null && wifi.isWifiEnabled == on) {
            val already = if (on) "Wi-Fi zaten açık." else "Wi-Fi zaten kapalı."
            return FastOutcome(true, verified = true, detailTr = already, sayTr = already)
        }
        val panel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
        return launchFirst(
            listOf(panel, Intent(Settings.ACTION_WIFI_SETTINGS)),
            note = if (on) "Açmak için Wi-Fi anahtarına dokunun." else "Kapatmak için Wi-Fi anahtarına dokunun.",
        )
    }

    private fun launch(intent: Intent, missing: String, note: String? = null): FastOutcome = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Android, yalnızca ek bilgisi (başlık, arama sözü) farklı olan ikinci isteği eskisiyle aynı sayar ve açık kalan
        // ekranı öne getirir: art arda eklenen ikinci takvim etkinliğinin ekranı hiç açılmıyordu. Her istek ayrı sayılsın.
        if (intent.extras != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                intent.identifier = java.util.UUID.randomUUID().toString()
            } else {
                intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
        }
        context.startActivity(intent)
        FastOutcome(true, verified = false, detailTr = note)
    } catch (_: ActivityNotFoundException) {
        FastOutcome(false, detailTr = missing)
    } catch (_: SecurityException) {
        FastOutcome(false, detailTr = missing)
    }

    private fun launchFirst(intents: List<Intent>, note: String? = null): FastOutcome {
        for (intent in intents) {
            val outcome = launch(intent, missing = "", note = note)
            if (outcome.success) return outcome
        }
        return FastOutcome(false, detailTr = "Bu ayar ekranı bu telefonda açılamadı.")
    }

    private companion object {
        /** Android 13+ "Ekran boyutu ve metin" sayfası; yoksa Ekran ayarlarına düşülür. */
        const val TEXT_READING_SETTINGS = "android.settings.TEXT_READING_SETTINGS"
        const val DARK_THEME_SETTINGS = "android.settings.DARK_THEME_SETTINGS"
        const val ZEN_MODE_SETTINGS = "android.settings.ZEN_MODE_SETTINGS"
        const val TETHER_SETTINGS = "android.settings.TETHER_SETTINGS"
        const val AUTO_ROTATE_SETTINGS = "android.settings.AUTO_ROTATE_SETTINGS"

        /** Bilinen not uygulamaları: "Notlar'ı aç" ile aynı sıra, yazılan not hep aynı uygulamada aransın. */
        val NOTE_APPS = (AppAllowlist.resolve("notes")?.target as? AppAllowlist.Target.Package)?.candidates.orEmpty()
    }
}
