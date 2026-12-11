package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.view.accessibility.AccessibilityManager
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Hizmetin telefondaki yaşam döngüsünü kayda alır ve sistemin hizmeti gerçekten bağlayıp bağlamadığını
 * sorar. Bazı telefonlar (ör. Xiaomi HyperOS) hizmeti ayarlarda açık gösterip arka planda durdurabilir;
 * bu kayıt, USB hata ayıklama olmadan nedenini görmeyi sağlar. Kişisel bilgi tutulmaz.
 */
object ServiceHealth {
    private const val FILE = "hizmet-gunlugu.txt"
    private const val MAX_LINES = 30
    // Yeni API'lerdeki sabitler (minSdk'de yok): değerleri ApplicationExitInfo ile aynı.
    private const val REASON_FREEZER = 14
    private const val REASON_PACKAGE_UPDATED = 16
    private val TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss")

    /** Hizmet olayını (oluşturuldu, bağlandı, ayrıldı…) zaman ve süreç numarasıyla kaydeder. */
    fun record(context: Context, event: String) {
        runCatching {
            val file = File(context.filesDir, FILE)
            val line = "${LocalDateTime.now().format(TIME)} [pid ${Process.myPid()}] $event"
            val lines = (if (file.exists()) file.readLines() else emptyList()) + line
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n"))
        }
    }

    fun log(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    /**
     * Sistem hizmetimizi şu an bağlı tutuyor mu? `getEnabledAccessibilityServiceList` sistemin
     * gerçekten bağladığı hizmetleri döndürür (yalnızca ayarlarda açık olanları değil).
     */
    fun boundBySystem(context: Context): Boolean {
        val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            val info = it.resolveInfo?.serviceInfo ?: return@any false
            info.packageName == context.packageName && info.name == TAgentAccessibilityService::class.java.name
        }
    }

    /** Uygulamanın son kapanma nedenleri (Android 11+): telefon mu durdurdu, çökme mi oldu. */
    fun recentExits(context: Context, max: Int = 5): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        return runCatching {
            am.getHistoricalProcessExitReasons(context.packageName, 0, max).map { e ->
                val time = java.time.Instant.ofEpochMilli(e.timestamp).atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime().format(TIME)
                val desc = e.description?.take(80)?.let { " ($it)" }.orEmpty()
                "$time ${reasonName(e.reason)}$desc"
            }
        }.getOrDefault(emptyList())
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "çökme"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "yerel çökme"
        ApplicationExitInfo.REASON_ANR -> "yanıt vermedi (ANR)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "bellek azlığı"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "kullanıcı/sistem durdurdu"
        ApplicationExitInfo.REASON_USER_STOPPED -> "kullanıcı durdurdu"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "aşırı kaynak"
        ApplicationExitInfo.REASON_SIGNALED -> "sinyal ile sonlandırıldı"
        ApplicationExitInfo.REASON_EXIT_SELF -> "kendisi kapandı"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "izin değişti"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "bağımlılık kapandı"
        REASON_FREEZER -> "donduruldu"
        REASON_PACKAGE_UPDATED -> "güncellendi"
        ApplicationExitInfo.REASON_OTHER -> "diğer"
        else -> "neden $reason"
    }
}
