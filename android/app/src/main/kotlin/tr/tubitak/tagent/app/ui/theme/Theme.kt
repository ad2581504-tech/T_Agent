package tr.tubitak.tagent.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * Yaşlı kullanıcılar için tema: yüksek kontrast, büyük yazı, tutarlı renkler.
 * Dinamik (duvar kağıdından gelen) renk bilerek kullanılmıyor: her telefonda
 * aynı görünüm, ekran görüntülü yardım metinlerinin geçerli kalmasını sağlar.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF1B4DB1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001848),
    secondaryContainer = Color(0xFFE1E2EC),
    onSecondaryContainer = Color(0xFF191B23),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE2E2EC),
    onSurfaceVariant = Color(0xFF44464F),
    outline = Color(0xFF6F7280),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB2C5FF),
    onPrimary = Color(0xFF002B75),
    primaryContainer = Color(0xFF0E3E9E),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondaryContainer = Color(0xFF44464F),
    onSecondaryContainer = Color(0xFFE1E2EC),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE3E2E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E2E9),
    surfaceVariant = Color(0xFF44464F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    outline = Color(0xFF8F909A),
)

/** Doğrulanmış başarı rengi (Material şemasında karşılığı yok). */
@Immutable
data class StatusColors(val success: Color, val onSuccess: Color, val successContainer: Color, val onSuccessContainer: Color)

private val LightStatus = StatusColors(Color(0xFF1E6B3A), Color.White, Color(0xFFC8F0D2), Color(0xFF00210D))
private val DarkStatus = StatusColors(Color(0xFF8BD9A2), Color(0xFF00391A), Color(0xFF0B5229), Color(0xFFC8F0D2))

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/** Varsayılandan büyük yazı tipi: gövde metni 18 sp, başlıklar 24–30 sp. */
private val BigTypography = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.copy(fontSize = 20.sp, lineHeight = 30.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 18.sp, lineHeight = 26.sp),
        bodySmall = t.bodySmall.copy(fontSize = 16.sp, lineHeight = 22.sp),
        labelLarge = t.labelLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
    )
}

@Composable
fun TAgentTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors: ColorScheme = if (darkTheme) Dark else Light
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = colors, typography = BigTypography, content = content)
    }
}

/** Kısayol: `MaterialTheme.typography` dışında kullanılan ek stil. */
val StepNumberStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium)
