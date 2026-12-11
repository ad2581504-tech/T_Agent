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

private fun Context.launchSafely(intent: Intent) {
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
