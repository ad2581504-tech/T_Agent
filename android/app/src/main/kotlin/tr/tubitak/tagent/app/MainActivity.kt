package tr.tubitak.tagent.app

import android.content.Intent
import android.os.Bundle
import tr.tubitak.tagent.core.agent.FastPath
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import tr.tubitak.tagent.app.ui.TAgentNavHost
import tr.tubitak.tagent.app.ui.theme.TAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as TAgentApplication).container
        handleShortcut(intent)
        container.voice // eller serbest / uyandırma sözü dinleyicisini başlat
        val elderFlow = container.settings.settings.map { it.elderMode }
        setContent {
            val elder by elderFlow.collectAsStateWithLifecycle(initialValue = false)
            TAgentTheme(elder = elder) {
                TAgentNavHost(container)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as TAgentApplication).container.overlay.appVisible.value = true
    }

    override fun onStop() {
        (application as TAgentApplication).container.overlay.appVisible.value = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    /** Ana ekran kısayolları: "Anahtar gir" ayarlar ekranını, "Feneri aç" gibi komutlar görevi açar. */
    private fun handleShortcut(intent: Intent?) {
        val container = (application as TAgentApplication).container
        when (intent?.action) {
            ACTION_API_KEY -> container.pendingRoute.value = "ayarlar"
            // Güvenlik: başka uygulamalar da bu Intent'i gönderebilir; bu yüzden yalnızca hazır
            // komutlar (fener, alarm…) kabul edilir, yapay zekâ görevi dışarıdan başlatılamaz.
            ACTION_COMMAND -> {
                // Test kilidi (adb ile deneme): açıkken yalnızca belirtilen kişiye, belirtilen metin gönderilebilir.
                if (intent.getBooleanExtra(EXTRA_UNLOCK, false)) tr.tubitak.tagent.core.agent.MessageGuard.lock = null
                val lockTo = intent.getStringExtra(EXTRA_LOCK_TO)
                val lockText = intent.getStringExtra(EXTRA_LOCK_TEXT)
                if (!lockTo.isNullOrBlank() && !lockText.isNullOrBlank()) {
                    tr.tubitak.tagent.core.agent.MessageGuard.lock = tr.tubitak.tagent.core.agent.MessageGuard.Lock(lockTo, lockText)
                }
                val command = intent.getStringExtra(EXTRA_COMMAND) ?: return
                val match = FastPath.match(command) ?: return
                // Mesaj komutu dışarıdan yalnızca test kilidi açıkken kabul edilir (yine de onay sorulur).
                if (match.action is FastPath.FastAction.SendMessage && tr.tubitak.tagent.core.agent.MessageGuard.lock == null) return
                // Not akışı ilerleyemezse yapay zekâya devredebilir: dışarıdan başlatılamaz.
                if (match.action is FastPath.FastAction.NewNote) return
                container.agent.start(command)
            }
        }
    }

    companion object {
        const val ACTION_API_KEY = "tr.tubitak.tagent.API_KEY"
        const val ACTION_COMMAND = "tr.tubitak.tagent.COMMAND"
        const val EXTRA_COMMAND = "command"
        const val EXTRA_LOCK_TO = "test_lock_to"
        const val EXTRA_LOCK_TEXT = "test_lock_text"
        const val EXTRA_UNLOCK = "test_unlock"
    }
}
