package tr.tubitak.tagent.app

import android.content.Intent
import android.os.Bundle
import tr.tubitak.tagent.core.agent.FastPath
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import tr.tubitak.tagent.app.ui.TAgentNavHost
import tr.tubitak.tagent.app.ui.theme.TAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as TAgentApplication).container
        handleShortcut(intent)
        setContent {
            TAgentTheme {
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
            ACTION_COMMAND -> intent.getStringExtra(EXTRA_COMMAND)
                ?.takeIf { FastPath.match(it) != null }
                ?.let { container.agent.start(it) }
        }
    }

    companion object {
        const val ACTION_API_KEY = "tr.tubitak.tagent.API_KEY"
        const val ACTION_COMMAND = "tr.tubitak.tagent.COMMAND"
        const val EXTRA_COMMAND = "command"
    }
}
