package tr.tubitak.tagent.app

import android.os.Bundle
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
        setContent {
            TAgentTheme {
                TAgentNavHost(container)
            }
        }
    }
}
