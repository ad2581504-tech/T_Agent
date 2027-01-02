package tr.tubitak.tagent.app.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tr.tubitak.tagent.app.MainActivity
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.TAgentApplication
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService

/**
 * Görev sürerken çalışan ön plan hizmeti. Neden gerekli: ajan başka bir uygulamayı açınca T-Agent arka plana
 * düşer; bazı telefonlar (ör. Xiaomi HyperOS) arka plandaki uygulamayı birkaç saniye içinde dondurur ya da
 * internetini keser ve görev "uygulama açıldı ama devam etmedi" diye takılır. Ön plan hizmetindeki uygulama
 * dondurulmaz. Bildirimde şu anki adım, **Durdur** ve **Uygulamaya dön** düğmeleri, onay gerekince de
 * **Evet / Hayır** görünür (ekran üstü panel gösterilemezse yedek yol).
 */
class AgentTaskService : Service() {

    private var scope: CoroutineScope? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as TAgentApplication).container
        ensureChannels(this)
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(this, "T-Agent görevi başlatıyor…", null),
                serviceType(container),
            )
        }.onFailure { android.util.Log.w("TAgent", "ön plan hizmeti başlatılamadı", it) }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        container.taskLog.add("ön plan hizmeti başladı")
        if (scope == null) {
            val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            scope = s
            s.launch {
                container.agent.state.collectLatest { state ->
                    val nm = getSystemService(NotificationManager::class.java) ?: return@collectLatest
                    if (!state.state.isRunning) {
                        nm.cancel(CONSENT_NOTIFICATION_ID)
                        ServiceCompat.stopForeground(this@AgentTaskService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@collectLatest
                    }
                    val now = when (state.state) {
                        AgentState.Planning -> "Ne yapacağını düşünüyor…"
                        AgentState.Verifying -> "İşin bittiğini kontrol ediyor…"
                        AgentState.AwaitingConsent -> "Onayınızı bekliyor"
                        else -> state.currentStep?.descriptionTr ?: state.state.labelTr
                    }
                    runCatching {
                        nm.notify(NOTIFICATION_ID, buildNotification(this@AgentTaskService, now, state.goal, state.state.labelTr))
                    }
                    val consent = state.consent
                    if (consent != null) {
                        // Soru adada yanıtlanana kadar duruyor; öne çıkan bildirim birkaç saniye onu örtüp kayboluyordu. Ada açılamazsa bildirim öne çıkar.
                        val overlay = TAgentAccessibilityService.instance?.overlay
                        val inIsland = overlay != null && withTimeoutOrNull(ISLAND_WAIT_MS) { while (!overlay.isAsking(consent.id)) delay(50); true } == true
                        runCatching { nm.notify(CONSENT_NOTIFICATION_ID, buildConsentNotification(this@AgentTaskService, consent.id, consent.questionTr, consent.detailTr, quiet = inIsland)) }
                    } else {
                        nm.cancel(CONSENT_NOTIFICATION_ID)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Eller serbest açıksa ve mikrofon izni varsa hizmet mikrofon türüyle de çalışır: T-Agent arka plandayken
     * (ajan başka uygulamadayken) "evet / hayır / dur" duyulabilsin. İzin yoksa yalnızca özel kullanım türü
     * (mikrofon türünü izinsiz istemek Android 14'te hizmeti hiç başlatmaz).
     */
    private fun serviceType(container: tr.tubitak.tagent.app.AppContainer): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val handsFree = kotlinx.coroutines.runBlocking { container.settings.settings.first().handsFree }
        val mic = if (handsFree && container.listener.micGranted()) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        val special = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return special or mic
    }

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    /** Bildirim düğmeleri: Durdur, Evet, Hayır. */
    class ActionReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val agent = (context.applicationContext as TAgentApplication).container.agent
            when (intent.action) {
                ACTION_STOP -> agent.stop("bildirim")
                ACTION_APPROVE -> intent.getStringExtra(EXTRA_CONSENT_ID)?.let { agent.consent(it, true) }
                ACTION_DENY -> intent.getStringExtra(EXTRA_CONSENT_ID)?.let { agent.consent(it, false) }
            }
        }
    }

    companion object {
        private const val CHANNEL_TASK = "gorev"
        private const val CHANNEL_CONSENT = "onay"
        private const val ISLAND_WAIT_MS = 1_000L
        private const val NOTIFICATION_ID = 41
        private const val CONSENT_NOTIFICATION_ID = 42
        private const val ACTION_STOP = "tr.tubitak.tagent.STOP"
        private const val ACTION_APPROVE = "tr.tubitak.tagent.APPROVE"
        private const val ACTION_DENY = "tr.tubitak.tagent.DENY"
        private const val EXTRA_CONSENT_ID = "consent"

        /** Görev başlarken çağrılır (uygulama ön plandayken; arka plandan başlatma Android 12+'da yasak). */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, AgentTaskService::class.java)) }
                .onFailure { android.util.Log.w("TAgent", "ön plan hizmeti istenemedi", it) }
        }

        private fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_TASK, "Süren görev", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "T-Agent bir görev yaparken şu anki adımı ve Durdur düğmesini gösterir."
                },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CONSENT, "Onay soruları", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Mesaj göndermek gibi önemli adımlardan önce izninizi sorar."
                },
            )
        }

        private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun broadcast(context: Context, action: String, code: Int, consentId: String? = null): PendingIntent = PendingIntent.getBroadcast(
            context,
            code,
            Intent(context, ActionReceiver::class.java).setAction(action).apply { consentId?.let { putExtra(EXTRA_CONSENT_ID, it) } },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Görev bildirimi: yalnızca bildirim çekmecesinde durur, ekranda açılmaz (canlı durum adada). */
        private fun buildNotification(context: Context, now: String, goal: String?, state: String = "Başlıyor"): Notification =
            NotificationCompat.Builder(context, CHANNEL_TASK)
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle("T-Agent çalışıyor")
                .setContentText(now)
                .setStyle(NotificationCompat.BigTextStyle().bigText(if (goal.isNullOrBlank()) now else "$now\nGörev: $goal"))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openAppIntent(context))
                .addAction(0, "Uygulamaya dön", openAppIntent(context))
                .addAction(0, "Durdur", broadcast(context, ACTION_STOP, 1))
                // Canlı durum ekranın üstündeki adada; bildirim öne çıkarılırsa (HyperOS/Android 16
                // canlı güncelleme) adanın üstüne yüzen bir kart olarak açılıp onunla çakışıyordu.
                .setSilent(true)
                .build()

        /** [quiet]: soru zaten adada duruyor; bildirim yalnızca çekmecede yedek kalır, ekranda açılmaz. */
        internal fun buildConsentNotification(context: Context, id: String, question: String, detail: String, quiet: Boolean): Notification =
            NotificationCompat.Builder(context, if (quiet) CHANNEL_TASK else CHANNEL_CONSENT)
                .setSmallIcon(R.drawable.ic_warning)
                .setContentTitle(question)
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context))
                .addAction(0, "Evet, yap", broadcast(context, ACTION_APPROVE, 2, id))
                .addAction(0, "Hayır", broadcast(context, ACTION_DENY, 3, id))
                .build()
    }
}
