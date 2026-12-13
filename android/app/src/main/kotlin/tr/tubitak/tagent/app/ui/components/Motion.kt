package tr.tubitak.tagent.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Güçlü ease-out (Emil Kowalski): hızlı başlar, yumuşak durur. Windows'taki --ease-out ile aynı. */
val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Telefonda animasyonlar kapalı mı (Geliştirici seçenekleri ya da erişilebilirlik ayarı). */
@Composable
fun animationsOff(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Ekrana ilk girişte alttan hafifçe gelip belirir (yalnızca transform ve opacity). Yeni adım,
 * canlı kart ve sonuç kartı için. Animasyonlar kapalıysa hiç hareket etmez.
 */
@Composable
fun Modifier.riseIn(offset: Dp = 6.dp, fromScale: Float = 1f, durationMs: Int = 240): Modifier {
    val off = animationsOff()
    val p = remember { Animatable(if (off) 1f else 0f) }
    LaunchedEffect(Unit) { if (!off) p.animateTo(1f, tween(durationMs, easing = EaseOutStrong)) }
    val px = with(LocalDensity.current) { offset.toPx() }
    return graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * px
        val s = fromScale + (1f - fromScale) * v
        scaleX = s
        scaleY = s
    }
}
