package tr.tubitak.tagent.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Ayarlar > Erişilebilirlik ekranını açar. */
fun Context.openAccessibilitySettings() = launchSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

/**
 * Uygulama bilgileri ekranını açar. APK ile kurulumda "Kısıtlanmış ayarlara
 * izin ver" seçeneği bu ekranın sağ üstteki menüsündedir.
 */
fun Context.openAppInfo() = launchSafely(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)

internal fun Context.launchSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Bir web sayfasını tarayıcıda açar. */
fun Context.openWebPage(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Tarayıcı yoksa yapacak bir şey yok; ayarlar ekranı adımları yine gösteriyor.
    }
}

/** Panodaki metin (kullanıcı "Panodan yapıştır"a bastığında okunur). */
fun Context.clipboardText(): String? {
    val clipboard = getSystemService(android.content.ClipboardManager::class.java) ?: return null
    return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
}

/**
 * Xiaomi/Redmi/POCO (MIUI, HyperOS) "Otomatik başlatma" ekranı. Kapalıysa telefon, T-Agent'ın
 * erişilebilirlik hizmetini arka planda başlatmaz ve hizmet "düzgün çalışmıyor" görünür.
 * Başka marka telefonlarda bu ekran yoksa uygulama bilgileri açılır.
 */
fun Context.openAutostartSettings() {
    val candidates = listOf(
        Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
    )
    for (intent in candidates) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
            // Bu telefonda yok; sıradakini dene.
        }
    }
    openAppInfo()
}

/** Xiaomi/Redmi/POCO telefon mu (HyperOS/MIUI'ye özel ayar adımları için). */
val isXiaomiFamily: Boolean
    get() = android.os.Build.MANUFACTURER.lowercase().let { it == "xiaomi" || it == "redmi" || it == "poco" }

/**
 * Xiaomi "Diğer izinler" ekranı: "Arka planda çalışırken açılır pencereleri göster" buradadır.
 * Kapalıysa ajan görev sırasında başka bir uygulamayı açamaz (HyperOS sessizce engeller).
 */
fun Context.openMiuiOtherPermissions() {
    val candidates = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", packageName),
    )
    for (intent in candidates) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
            // Bu telefonda yok; sıradakini dene.
        }
    }
    openAppInfo()
}

/** Pil kısıtlaması: uygulama bilgileri ekranı (Pil tasarrufu > Kısıtlama yok buradadır). */
fun Context.openBatterySettings() = openAppInfo()

/** Metni panoya kopyalar (tanılama bilgisini göndermek için). */
fun Context.copyToClipboard(text: String) {
    val clipboard = getSystemService(android.content.ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("T-Agent", text))
    // Android 13+ kopyalamayı kendisi gösterir; eski sürümlerde kısa bir bildirim verelim.
    if (android.os.Build.VERSION.SDK_INT < 33) {
        android.widget.Toast.makeText(this, "Kopyalandı", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Pil optimizasyonundan çıkarılmış mı (arka planda serbestçe çalışabilir mi). */
fun Context.isIgnoringBatteryOptimizations(): Boolean =
    getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true

/**
 * "T-Agent arka planda çalışsın mı?" sistem penceresi: tek dokunuşla pil optimizasyonundan çıkarır.
 * Pencere açılamazsa pil optimizasyonu listesi, o da yoksa uygulama bilgileri açılır.
 */
@android.annotation.SuppressLint("BatteryLife")
fun Context.requestIgnoreBatteryOptimizations() {
    val candidates = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
    for (intent in candidates) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
            // Sıradakini dene.
        }
    }
    openAppInfo()
}

/** Telefon markası ailesi: arka plan ayarlarının yeri markaya göre değişir. */
enum class PhoneBrand { Xiaomi, Samsung, Oppo, Vivo, Huawei, Other }

val phoneBrand: PhoneBrand
    get() = when (android.os.Build.MANUFACTURER.lowercase(java.util.Locale.ROOT)) {
        "xiaomi", "redmi", "poco" -> PhoneBrand.Xiaomi
        "samsung" -> PhoneBrand.Samsung
        "oppo", "realme", "oneplus" -> PhoneBrand.Oppo
        "vivo", "iqoo" -> PhoneBrand.Vivo
        "huawei", "honor" -> PhoneBrand.Huawei
        else -> PhoneBrand.Other
    }

/** Uygulama bildirim ayarları (Android 8+): bildirim izni kapalıysa buradan açılır. */
fun Context.openNotificationSettings() = launchSafely(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
)
