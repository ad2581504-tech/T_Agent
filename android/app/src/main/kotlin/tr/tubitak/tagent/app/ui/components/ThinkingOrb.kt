package tr.tubitak.tagent.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

private class OrbStyle(val c1: Color, val c2: Color, val c3: Color, val spinMs: Int, val breatheMs: Int, val rippleMs: Int)

private fun styleOf(mode: OrbMode) = when (mode) {
    OrbMode.Thinking -> OrbStyle(Color(0xFF2FB3C0), Color(0xFF1A6873), Color(0xFF9FE3EA), spinMs = 3200, breatheMs = 2400, rippleMs = 0)
    OrbMode.Acting -> OrbStyle(Color(0xFFF59E4B), Color(0xFFC2410C), Color(0xFFFDD8A8), spinMs = 1300, breatheMs = 0, rippleMs = 1200)
    OrbMode.Waiting -> OrbStyle(Color(0xFFF5C542), Color(0xFFA16207), Color(0xFFFDE68A), spinMs = 0, breatheMs = 0, rippleMs = 2200)
    OrbMode.Listening -> OrbStyle(Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFFBFDBFE), spinMs = 0, breatheMs = 1200, rippleMs = 1600)
    OrbMode.Idle -> OrbStyle(Color(0xFFB9C0C1), Color(0xFF7D8789), Color(0xFFDFE3E3), spinMs = 0, breatheMs = 0, rippleMs = 0)
}

/**
 * Thinking Orb: dönen yükleme göstergesinin yerine geçen canlı küre. Süs amaçlıdır; durumu
 * yanındaki yazı söyler, bu yüzden ekran okuyucuya ayrıca bir şey duyurmaz. Telefonda
 * animasyonlar kapalıysa (Geliştirici seçenekleri / Erişilebilirlik > Animasyonları kaldır) durur.
 */
@Composable
fun ThinkingOrb(mode: OrbMode, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val context = LocalContext.current
    val motion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val s = styleOf(mode)
    val t = rememberInfiniteTransition(label = "orb")
    val spinOn = s.spinMs > 0 && motion
    val spin by t.animateFloat(
        0f, if (spinOn) 360f else 0f,
        infiniteRepeatable(tween(if (spinOn) s.spinMs else 1000, easing = LinearEasing), RepeatMode.Restart), label = "spin",
    )
    val breatheOn = s.breatheMs > 0 && motion
    val breathe by t.animateFloat(
        if (breatheOn) 0.92f else 1f, 1f,
        infiniteRepeatable(tween(if (breatheOn) s.breatheMs / 2 else 1000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe",
    )
    val rippleOn = s.rippleMs > 0 && motion
    val ripple by t.animateFloat(
        0f, if (rippleOn) 1f else 0f,
        infiniteRepeatable(tween(if (rippleOn) s.rippleMs else 1000, easing = LinearEasing), RepeatMode.Restart), label = "ripple",
    )

    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f * 0.84f * breathe
        val c = center
        if (rippleOn) {
            drawCircle(
                color = s.c2.copy(alpha = 0.6f * (1f - ripple)),
                radius = r * (1f + 0.7f * ripple),
                center = c,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        rotate(spin, c) {
            drawCircle(Brush.sweepGradient(listOf(s.c1, s.c2, s.c3, s.c1), c), r, c)
        }
        // Ortadaki yumuşak ışık konik geçişin merkezini gizler; sol üstteki parlama küre hissi verir.
        drawCircle(Brush.radialGradient(listOf(s.c3, Color.Transparent), c, r * 0.6f), r, c)
        val hl = Offset(c.x - r * 0.35f, c.y - r * 0.42f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent), hl, r * 0.6f), r, c)
    }
}
