package tr.tubitak.tagent.platform.accessibility

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.yogesharc.thinkingorbs.Orb
import kotlinx.coroutines.delay
import com.yogesharc.thinkingorbs.OrbState

/** Adada gösterilen ajan kipi: orb'un hareketi ve rengi buna göre seçilir. */
enum class IslandMode { Thinking, Acting, Waiting, Done }

/** Ada renkleri: uygulamanın koyu petrol yazı rengi zemin, üstünde beyaz yazı (13:1). */
private object Island {
    val surface = Color(0xFF13343B)
    val stroke = Color(0x33FFFFFF)
    val text = Color(0xFFFFFFFF)
    val muted = Color(0xFFC9D6D8)
    val stop = Color(0xFFC42B1C)
    val paper = Color(0xFFFCFCF9)
}

/** Güçlü ease-out: hızlı başlar, yumuşak durur (Emil Kowalski). */
private val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Dynamic Island gibi canlı ama sakin yay: az sekme, hızlı oturma. */
private fun <T> islandSpring() = spring<T>(dampingRatio = 0.8f, stiffness = 420f)

private fun orbFor(mode: IslandMode) = when (mode) {
    IslandMode.Thinking -> OrbState.Reasoning to Color(0xFF5CCBD6)
    IslandMode.Acting -> OrbState.Using to Color(0xFFF59E4B)
    IslandMode.Waiting -> OrbState.Waiting to Color(0xFFF5C542)
    IslandMode.Done -> OrbState.Idle to Color(0xFF7FD69A)
}

/**
 * Kendi adamız: ajan başka uygulamadayken ekranın üstünde, kamera deliğinin çevresinde duran hap.
 * Kapalıyken orb, tek satır durum ve her zaman görünen Durdur düğmesi; dokununca aynı yerden
 * genişleyip ayrıntıyı ve düğmeleri gösterir. Onay sorusu ve sonuç geldiğinde kendiliğinden açılır.
 * Bildirim göstermez, yalnızca ajanın canlı durumunu.
 */
@Composable
fun AgentIsland(
    state: OverlayState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onConsent: (id: String, approve: Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val open = expanded || state.question != null || state.finished
    AnimatedContent(
        targetState = open,
        // Boyut yayla değişir; eski içerik 70 ms içinde gider, yenisi ondan sonra gelir (iki yazı üst üste binmez).
        transitionSpec = {
            fadeIn(tween(160, delayMillis = 80, easing = EaseOut)) togetherWith
                fadeOut(tween(70)) using SizeTransform(clip = false) { _, _ -> islandSpring() }
        },
        contentAlignment = Alignment.TopCenter,
        label = "ada",
        modifier = modifier
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Island.surface)
            .border(1.dp, Island.stroke, RoundedCornerShape(28.dp)),
    ) { isOpen ->
        if (isOpen) Expanded(state, onToggle, onStop, onConsent, onOpenApp, onClose)
        else Collapsed(state, onToggle, onStop)
    }
}

@Composable
private fun Collapsed(state: OverlayState, onToggle: () -> Unit, onStop: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 56.dp)
            .widthIn(min = 200.dp, max = 360.dp)
            .padding(start = 8.dp, end = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClickLabel = "Ayrıntıları göster", role = Role.Button, onClick = onToggle)
                .padding(end = 8.dp),
        ) {
            OrbBox(state.mode, 40)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f, fill = false)) { LiveText(state.status, 16, FontWeight.SemiBold, maxLines = 1) }
            if (!state.finished) Elapsed(state.startedAtMs)
        }
        Spacer(Modifier.width(8.dp))
        if (!state.finished) StopDot(onStop)
    }
}

@Composable
private fun Expanded(
    state: OverlayState,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onConsent: (id: String, approve: Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(
                    // Soru ya da sonuç varken ada açık kalır; yalnızca kullanıcının açtığı ada kapatılabilir.
                    if (state.question == null && !state.finished) {
                        Modifier.clickable(onClickLabel = "Küçült", role = Role.Button, onClick = onToggle)
                    } else Modifier,
                ),
        ) {
            OrbBox(state.mode, 48)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { LiveText(state.status, 18, FontWeight.SemiBold, maxLines = 4) }
            if (!state.finished) Elapsed(state.startedAtMs)
        }
        if (state.question != null && state.consentId != null) {
            Spacer(Modifier.size(12.dp))
            BasicText(
                state.question,
                style = TextStyle(color = Island.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
            )
            state.detail?.let {
                BasicText(it, style = TextStyle(color = Island.muted, fontSize = 16.sp, lineHeight = 22.sp), modifier = Modifier.padding(top = 4.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
            }
            Spacer(Modifier.size(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IslandButton("Hayır", Color.Transparent, Island.text, outlined = true, Modifier.weight(1f)) { onConsent(state.consentId, false) }
                IslandButton("Evet, yap", Island.paper, Island.surface, outlined = false, Modifier.weight(1f)) { onConsent(state.consentId, true) }
            }
            // Mesaj yazıldıysa gönderme kullanıcıda kalsın: onay reddedilir, görev durur, taslak ekranda kalır.
            if (Regex("mesaj|gönder", RegexOption.IGNORE_CASE).containsMatchIn("${state.question} ${state.detail.orEmpty()}")) {
                IslandButton("Taslak bırak, ben göndereyim", Color.Transparent, Island.text, outlined = false, Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    onConsent(state.consentId, false)
                    onStop()
                }
            }
            IslandButton("Uygulamaya dön", Color.Transparent, Island.muted, outlined = false, Modifier.fillMaxWidth(), onOpenApp)
        } else {
            if (!state.finished && state.steps.isNotEmpty()) StepList(state.steps)
            Spacer(Modifier.size(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.finished) {
                    IslandButton("Kapat", Color.Transparent, Island.text, outlined = true, Modifier.weight(1f), onClose)
                    IslandButton("Uygulamaya dön", Island.paper, Island.surface, outlined = false, Modifier.weight(1f), onOpenApp)
                } else {
                    IslandButton("Uygulamaya dön", Color.Transparent, Island.text, outlined = true, Modifier.weight(1f), onOpenApp)
                    IslandButton("Durdur", Island.stop, Color.White, outlined = false, Modifier.weight(1f), onStop)
                }
            }
        }
    }
}

/** "· 8 sn": görev ne zamandır sürüyor; saniyede bir güncellenir. */
@Composable
private fun Elapsed(startedAtMs: Long) {
    if (startedAtMs <= 0L) return
    val now by produceState(System.currentTimeMillis(), startedAtMs) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    val sec = ((now - startedAtMs) / 1000).coerceAtLeast(0)
    val label = if (sec < 60) "$sec sn" else "${sec / 60} dk ${sec % 60} sn"
    BasicText(
        " · $label",
        maxLines = 1,
        style = TextStyle(color = Island.muted, fontSize = 15.sp, fontFeatureSettings = "tnum"),
    )
}

/** Açık adada son adımlar: bitti ✓, sürüyor (nefes alan nokta), olmadı ✕. Satırlar sırayla belirir. */
@Composable
private fun StepList(steps: List<IslandStep>) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, step ->
            val shown = remember(step.text) { Animatable(0f) }
            LaunchedEffect(step.text) {
                delay(i * 40L)
                shown.animateTo(1f, tween(220, easing = EaseOut))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 28.dp)
                    .graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 8f },
            ) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    when (step.state) {
                        IslandStepState.Done -> BasicText("✓", style = TextStyle(color = Color(0xFF7FD69A), fontSize = 16.sp, fontWeight = FontWeight.Bold))
                        IslandStepState.Failed -> BasicText("✕", style = TextStyle(color = Color(0xFFFF8A80), fontSize = 15.sp, fontWeight = FontWeight.Bold))
                        IslandStepState.Running -> RunningDot()
                    }
                }
                Spacer(Modifier.width(10.dp))
                BasicText(
                    step.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = if (step.state == IslandStepState.Running) Island.text else Island.muted,
                        fontSize = 15.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun RunningDot() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    if (still) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFF59E4B)))
        return
    }
    val pulse by rememberInfiniteTransition(label = "nokta").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = EaseOut), RepeatMode.Reverse),
        label = "nokta",
    )
    Box(Modifier.size(9.dp).graphicsLayer { alpha = pulse; scaleX = pulse; scaleY = pulse }.clip(CircleShape).background(Color(0xFFF59E4B)))
}

@Composable
private fun OrbBox(mode: IslandMode, sizeDp: Int) {
    val (orb, color) = orbFor(mode)
    // Hafif renkli zemin: koyu adada küre seçilsin, durum rengi bir bakışta anlaşılsın.
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Orb(orb, size = (sizeDp * 0.7f).dp, color = color)
    }
}

/** Durum yazısı değişince eskisi hafifçe yukarı kayıp solar, yenisi alttan gelir. */
@Composable
private fun LiveText(text: String, sizeSp: Int, weight: FontWeight, maxLines: Int) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(tween(200, easing = EaseOut)) + slideInVertically(tween(200, easing = EaseOut)) { it / 3 }) togetherWith
                fadeOut(tween(120))
        },
        label = "durum",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) { value ->
        BasicText(
            value,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Island.text, fontSize = sizeSp.sp, fontWeight = weight, lineHeight = (sizeSp + 6).sp),
        )
    }
}

/** Kapalı adada da her zaman erişilebilen kırmızı Durdur düğmesi (48 dp). */
@Composable
private fun StopDot(onStop: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressScale(source)
            .size(48.dp)
            .clip(CircleShape)
            .background(Island.stop)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onStop)
            .semantics { contentDescription = "Durdur" },
    ) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
    }
}

@Composable
private fun IslandButton(
    label: String,
    fill: Color,
    textColor: Color,
    outlined: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressScale(source)
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(fill)
            .then(if (outlined) Modifier.border(1.dp, Island.muted, RoundedCornerShape(26.dp)) else Modifier)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        BasicText(
            label,
            maxLines = 2,
            style = TextStyle(color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
        )
    }
}

/** Basınca %97'ye küçülür: dokunuşun alındığı hemen hissedilir. */
@Composable
private fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f,
        animationSpec = if (pressed) tween(100, easing = EaseOut) else spring(stiffness = Spring.StiffnessMedium),
        label = "bas",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}
