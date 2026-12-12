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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import tr.tubitak.tagent.app.R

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
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Uyarı (kırmızı hata kadar korkutucu olmayan, sarı): ör. "Yardımcı hizmet durdu". */
    val warningContainer: Color = Color(0xFFFFE8B0),
    val onWarningContainer: Color = Color(0xFF3D2E00),
)

private val LightStatus = StatusColors(Color(0xFF1E6B3A), Color.White, Color(0xFFC8F0D2), Color(0xFF00210D))
private val DarkStatus = StatusColors(
    Color(0xFF8BD9A2), Color(0xFF00391A), Color(0xFF0B5229), Color(0xFFC8F0D2),
    warningContainer = Color(0xFF5A4300), onWarningContainer = Color(0xFFFFE8B0),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/*
 * Yazı tipi: Google Sans Flex (SIL Open Font License, bkz. third_party/OFL-GoogleSansFlex.txt).
 * Gemini uygulamasının kullandığı Google Sans ailesinin açık lisanslı değişken sürümüdür.
 * Dosya Latin + Türkçe karakterlere indirgenmiş, kalınlık (wght) ve optik boyut (opsz) eksenleri korunmuştur.
 */
@OptIn(ExperimentalTextApi::class)
private fun gsf(weight: FontWeight) = Font(
    R.font.google_sans_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val GoogleSansFlex = FontFamily(
    gsf(FontWeight.Normal),
    gsf(FontWeight.Medium),
    gsf(FontWeight.SemiBold),
)

/**
 * Gemini uygulamasındaki ölçeğe yakın yazı boyutları: sade, orta kalınlıkta başlıklar,
 * 16–17 sp gövde metni. Yaşlı kullanıcılar için gövde metni Gemini'den 1 sp büyük, satır
 * aralığı geniş tutuldu; telefonun yazı boyutu ayarı (%200'e kadar) aynen uygulanır.
 */
private val GeminiTypography = Typography().let { t ->
    fun TextStyle.g(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
        copy(fontFamily = GoogleSansFlex, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)
    t.copy(
        displaySmall = t.displaySmall.g(36, 44),
        headlineLarge = t.headlineLarge.g(32, 40),
        headlineMedium = t.headlineMedium.g(28, 36),
        headlineSmall = t.headlineSmall.g(24, 32),
        titleLarge = t.titleLarge.g(22, 28, FontWeight.Medium),
        titleMedium = t.titleMedium.g(18, 24, FontWeight.Medium),
        titleSmall = t.titleSmall.g(16, 22, FontWeight.Medium),
        bodyLarge = t.bodyLarge.g(17, 26),
        bodyMedium = t.bodyMedium.g(16, 24),
        bodySmall = t.bodySmall.g(14, 20, tracking = 0.1),
        labelLarge = t.labelLarge.g(16, 20, FontWeight.Medium, 0.1),
        labelMedium = t.labelMedium.g(14, 18, FontWeight.Medium, 0.2),
        labelSmall = t.labelSmall.g(12, 16, FontWeight.Medium, 0.3),
    )
}

@Composable
fun TAgentTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors: ColorScheme = if (darkTheme) Dark else Light
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = colors, typography = GeminiTypography, content = content)
    }
}

/** Kısayol: `MaterialTheme.typography` dışında kullanılan ek stil. */
val StepNumberStyle = TextStyle(fontFamily = GoogleSansFlex, fontSize = 15.sp, fontWeight = FontWeight.Medium)
