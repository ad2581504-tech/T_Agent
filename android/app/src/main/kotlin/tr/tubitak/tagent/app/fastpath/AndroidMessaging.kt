package tr.tubitak.tagent.app.fastpath

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.tubitak.tagent.core.agent.ContactLookup
import tr.tubitak.tagent.core.agent.FastOutcome
import tr.tubitak.tagent.core.agent.MessageApp
import tr.tubitak.tagent.core.agent.MessageText
import tr.tubitak.tagent.core.agent.MessagingPort

/**
 * Mesaj gönderme için telefon tarafı: rehberden kişi ve sohbeti mesaj yazılı açma.
 * Mesajı kendisi göndermez (SMS gönderme izni yok); Gönder'e erişilebilirlik hizmeti,
 * kullanıcı onay verdikten sonra basar.
 */
internal class AndroidMessaging(private val context: Context) : MessagingPort {

    override suspend fun findContact(candidates: List<String>): ContactLookup = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext ContactLookup.NoPermission
        val matches = Contacts.findAll(context, candidates)
        when {
            matches.isEmpty() -> ContactLookup.NotFound
            matches.size == 1 -> ContactLookup.Found(matches[0].name, matches[0].number)
            else -> ContactLookup.Many(matches.map { it.name }.distinct())
        }
    }

    override suspend fun openChat(app: MessageApp, number: String, text: String): FastOutcome = withContext(Dispatchers.Main) {
        val intent = when (app) {
            MessageApp.Sms -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", text)
            MessageApp.WhatsApp -> {
                val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull(::installed)
                    ?: return@withContext FastOutcome(false, detailTr = "WhatsApp bu telefonda yüklü değil. Hiçbir şey gönderilmedi.")
                val digits = MessageText.whatsAppNumber(number)
                    ?: return@withContext FastOutcome(false, detailTr = "Kişinin numarası WhatsApp için uygun değil ($number). Hiçbir şey gönderilmedi.")
                Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=" + Uri.encode(text))).setPackage(pkg)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            context.startActivity(intent)
            FastOutcome(true)
        } catch (_: ActivityNotFoundException) {
            FastOutcome(false, detailTr = if (app == MessageApp.Sms) "Bu telefonda mesaj uygulaması bulunamadı." else "WhatsApp açılamadı.")
        } catch (e: SecurityException) {
            FastOutcome(false, detailTr = "${app.labelTr} açılamadı: telefon izin vermedi.")
        }
    }

    private fun installed(pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
