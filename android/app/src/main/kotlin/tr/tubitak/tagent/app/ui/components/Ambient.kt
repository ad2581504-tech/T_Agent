package tr.tubitak.tagent.app.ui.components

import android.os.PowerManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import kotlin.math.cos
import kotlin.math.sin

/** Soluk bulutlar: nane, sis mavisi, kum. Koyu temada çok daha silik. */
private val CLOUDS = listOf(Color(0xFFD7EBE9), Color(0xFFDFE8F1), Color(0xFFF1E8DA))

/**
 * Ana ekranın arkasında çok yavaş kayan üç soluk bulut. Yazıyı etkilemez; görev sürerken,
 * animasyonlar kapalıyken ve pil tasarrufunda durur (bulutlar yerinde kalır).
 */
@Composable
fun AmbientBackground(paused: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val saver = remember { context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true }
    val still = paused || saver || animationsOff()
    val t: State<Float> = if (still) {
        remember { mutableFloatStateOf(0.25f) }
    } else {
        rememberInfiniteTransition(label = "bulut").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
            label = "bulut",
        )
    }
    val dark = androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.5f
    val alpha = if (dark) 0.10f else 0.9f
    Canvas(modifier.fillMaxSize()) {
        val a = t.value * 2f * Math.PI.toFloat()
        val r = size.maxDimension * 0.55f
        val centers = listOf(
            Offset(size.width * (0.05f + 0.08f * cos(a)), size.height * (0.10f + 0.05f * sin(a))),
            Offset(size.width * (1.00f + 0.08f * sin(a)), size.height * (0.45f + 0.06f * cos(a))),
            Offset(size.width * (0.40f + 0.10f * cos(a + 2f)), size.height * (1.02f + 0.04f * sin(a + 2f))),
        )
        CLOUDS.zip(centers).forEach { (c, center) ->
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = alpha), Color.Transparent), center, r), r, center)
        }
    }
}
