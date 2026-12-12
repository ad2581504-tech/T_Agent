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
 * T-Agent tasarım sistemi "İznik" (docs/design-system.md): Windows uygulamasıyla aynı renkler ve yazı tipi.
 * Kobalt mavi ana renk; turkuaz yalnızca hazır komutlar için. Yaşlı kullanıcılar için yüksek kontrast
 * (gövde metni en az 7:1), büyük yazı. Dinamik (duvar kağıdından gelen) renk bilerek kullanılmıyor: her
 * telefonda aynı görünüm, ekran görüntülü yardım metinlerinin geçerli kalmasını sağlar.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF1C3F94),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EAF8),
    onPrimaryContainer = Color(0xFF0F214E),
    secondary = Color(0xFF4A5670),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF8),
    onSecondaryContainer = Color(0xFF14306F),
    tertiary = Color(0xFF0B7A80),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDDF2F1),
    onTertiaryContainer = Color(0xFF075A5F),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFBE4E2),
    onErrorContainer = Color(0xFF5C1510),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF15213B),
    surface = Color(0xFFF5F7FB),
    onSurface = Color(0xFF15213B),
    surfaceVariant = Color(0xFFE4E9F1),
    onSurfaceVariant = Color(0xFF4A5670),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEEF2F8),
    surfaceContainerHigh = Color(0xFFE8EDF5),
    surfaceContainerHighest = Color(0xFFE4E9F1),
    outline = Color(0xFF7D89A3),
    outlineVariant = Color(0xFFD5DCE8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DB7F5),
    onPrimary = Color(0xFF0F214E),
    primaryContainer = Color(0xFF1D2B52),
    onPrimaryContainer = Color(0xFFDCE5FA),
    secondary = Color(0xFFA9B4C9),
    onSecondary = Color(0xFF15213B),
    secondaryContainer = Color(0xFF1D2B52),
    onSecondaryContainer = Color(0xFFDCE5FA),
    tertiary = Color(0xFF5FD0CF),
    onTertiary = Color(0xFF00363A),
    tertiaryContainer = Color(0xFF11323A),
    onTertiaryContainer = Color(0xFF8BE0DF),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5C1510),
    errorContainer = Color(0xFF5C1A16),
    onErrorContainer = Color(0xFFFBE4E2),
    background = Color(0xFF0D1424),
    onBackground = Color(0xFFE8EDF7),
    surface = Color(0xFF0D1424),
    onSurface = Color(0xFFE8EDF7),
    surfaceVariant = Color(0xFF222D48),
    onSurfaceVariant = Color(0xFFA9B4C9),
    surfaceContainerLowest = Color(0xFF0A101D),
    surfaceContainerLow = Color(0xFF121B31),
    surfaceContainer = Color(0xFF16203A),
    surfaceContainerHigh = Color(0xFF1B2643),
    surfaceContainerHighest = Color(0xFF222D48),
    outline = Color(0xFF56627F),
    outlineVariant = Color(0xFF2B3756),
)

/** Doğrulanmış başarı rengi (Material şemasında karşılığı yok). */
@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Uyarı (kırmızı hata kadar korkutucu olmayan, sarı): ör. "Yardımcı hizmet durdu". */
    val warningContainer: Color = Color(0xFFFFF1D6),
    val onWarningContainer: Color = Color(0xFF4A2D00),
)

private val LightStatus = StatusColors(Color(0xFF1A7343), Color.White, Color(0xFFE2F3E8), Color(0xFF0B3A20))
private val DarkStatus = StatusColors(
    Color(0xFF74D19B), Color(0xFF00391A), Color(0xFF123D27), Color(0xFFD3F0DE),
    warningContainer = Color(0xFF4A3410), onWarningContainer = Color(0xFFFFE2B0),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/*
 * İki yazı tipi, iki ölçek:
 * - Normal mod: Google Sans Flex (SIL OFL, third_party/OFL-GoogleSansFlex.txt), Gemini uygulamasındaki ölçek.
 * - Yaşlı modu: Atkinson Hyperlegible Next (SIL OFL, third_party/OFL-AtkinsonHyperlegibleNext.txt). Braille
 *   Institute'un az gören okurlar için tasarladığı aile: benzer harfler (I-l-1, O-0, b-d) kolayca ayrılır.
 *   Bir kademe büyük, kalın başlıklı ölçek.
 * İki dosya da değişken (wght eksenli); Türkçe harflerin tamamını içerir. Telefonun yazı boyutu ayarı
 * (%200'e kadar) iki modda da aynen uygulanır.
 */
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: FontWeight) = Font(
    res,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

val GoogleSansFlex = FontFamily(weights.map { variable(R.font.google_sans_flex, it) })
val Atkinson = FontFamily(weights.map { variable(R.font.atkinson_hyperlegible_next, it) })

private fun scale(
    family: FontFamily,
    sizes: List<Pair<Int, Int>>,
    headingWeight: FontWeight,
    titleWeight: FontWeight,
    labelWeight: FontWeight,
): Typography = Typography().let { t ->
    fun TextStyle.g(i: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
        copy(fontFamily = family, fontSize = sizes[i].first.sp, lineHeight = sizes[i].second.sp, fontWeight = weight, letterSpacing = tracking.sp)
    t.copy(
        displaySmall = t.displaySmall.g(0, headingWeight),
        headlineLarge = t.headlineLarge.g(1, headingWeight),
        headlineMedium = t.headlineMedium.g(2, headingWeight),
        headlineSmall = t.headlineSmall.g(3, headingWeight),
        titleLarge = t.titleLarge.g(4, titleWeight),
        titleMedium = t.titleMedium.g(5, titleWeight),
        titleSmall = t.titleSmall.g(6, titleWeight),
        bodyLarge = t.bodyLarge.g(7),
        bodyMedium = t.bodyMedium.g(8),
        bodySmall = t.bodySmall.g(9, tracking = 0.1),
        labelLarge = t.labelLarge.g(10, labelWeight, 0.1),
        labelMedium = t.labelMedium.g(11, labelWeight, 0.2),
        labelSmall = t.labelSmall.g(12, labelWeight, 0.3),
    )
}

/** Normal mod: Gemini uygulamasındaki ölçek (16–17 sp gövde, orta kalınlıkta başlıklar). */
private val GeminiTypography = scale(
    GoogleSansFlex,
    listOf(36 to 44, 32 to 40, 28 to 36, 24 to 32, 22 to 28, 18 to 24, 16 to 22, 17 to 26, 16 to 24, 14 to 20, 16 to 20, 14 to 18, 12 to 16),
    headingWeight = FontWeight.Normal,
    titleWeight = FontWeight.Medium,
    labelWeight = FontWeight.Medium,
)

/** Yaşlı modu: 21 sp gövde, kalın başlıklar ve düğmeler. */
private val ElderTypography = scale(
    Atkinson,
    listOf(40 to 48, 38 to 46, 32 to 40, 28 to 36, 26 to 34, 22 to 30, 20 to 28, 21 to 32, 20 to 30, 17 to 24, 20 to 26, 17 to 22, 15 to 20),
    headingWeight = FontWeight.ExtraBold,
    titleWeight = FontWeight.Bold,
    labelWeight = FontWeight.Bold,
)

/** Yaşlı modu açık mı (ekranlar daha sade düzen seçebilsin diye). */
val LocalElderMode = staticCompositionLocalOf { false }

@Composable
fun TAgentTheme(darkTheme: Boolean = isSystemInDarkTheme(), elder: Boolean = false, content: @Composable () -> Unit) {
    val colors: ColorScheme = if (darkTheme) Dark else Light
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus,
        LocalElderMode provides elder,
    ) {
        MaterialTheme(colorScheme = colors, typography = if (elder) ElderTypography else GeminiTypography, content = content)
    }
}

/** Adım numarası: tema yazı tipiyle. */
val StepNumberStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelLarge
