package tr.tubitak.tagent.app.ui.components

import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yogesharc.thinkingorbs.Orb
import com.yogesharc.thinkingorbs.OrbState
import tr.tubitak.tagent.core.model.AgentState

/** Orb kipleri: dinliyor, düşünüyor, ekranda işlem yapıyor, onay bekliyor. */
enum class OrbMode { Idle, Listening, Thinking, Acting, Waiting }

/** Ajan durumundan orb kipine (Windows'taki `orbModeFor` ile aynı eşleme). */
fun orbModeFor(state: AgentState): OrbMode = when (state) {
    AgentState.Planning, AgentState.Verifying -> OrbMode.Thinking
    AgentState.Acting -> OrbMode.Acting
    AgentState.AwaitingConsent -> OrbMode.Waiting
    else -> OrbMode.Idle
}

/**
 * Thinking Orbs (thinkingorbs.com, MIT): dönen yükleme göstergesinin yerine geçen canlı küre. Süs
 * amaçlıdır; durumu yanındaki yazı söyler, bu yüzden ekran okuyucuya ayrıca bir şey duyurmaz. Telefonda
 * animasyonlar kapalıysa kütüphane orb'u kendisi durdurur. Renkler Windows'takilerle aynı.
 */
@Composable
fun ThinkingOrb(mode: OrbMode, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (state, color) = when (mode) {
        OrbMode.Thinking -> OrbState.Reasoning to MaterialTheme.colorScheme.primary
        OrbMode.Acting -> OrbState.Using to if (dark) Color(0xFFF59E4B) else Color(0xFFC2410C)
        OrbMode.Waiting -> OrbState.Waiting to if (dark) Color(0xFFF5C542) else Color(0xFFA16207)
        OrbMode.Listening -> OrbState.Searching to if (dark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
        OrbMode.Idle -> OrbState.Idle to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Orb(state, modifier, size = size, color = color)
}
