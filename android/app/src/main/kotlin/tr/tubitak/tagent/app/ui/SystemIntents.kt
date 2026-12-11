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
