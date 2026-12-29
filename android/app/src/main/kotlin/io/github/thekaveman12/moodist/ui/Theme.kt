package io.github.thekaveman12.moodist.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val Neutral50 = Color(0xFFFAFAFA)
private val Neutral100 = Color(0xFFF4F4F5)
private val Neutral200 = Color(0xFFE4E4E7)
private val Neutral300 = Color(0xFFD4D4D8)
private val Neutral400 = Color(0xFFA1A1AA)
private val Neutral500 = Color(0xFF71717A)
private val Neutral600 = Color(0xFF52525B)
private val Neutral700 = Color(0xFF3F3F46)
private val Neutral800 = Color(0xFF27272A)
private val Neutral900 = Color(0xFF18181B)
private val Neutral950 = Color(0xFF09090B)

/** The web app's color tokens. */
@Immutable
data class MoodColors(
    val foreground: Color,
    val subtle: Color,
    val subtler: Color,
    val background: Color,
    val surface: Color,
    val surfaceHover: Color,
    val surfaceActive: Color,
    val selectedBorder: Color,
    val border: Color,
    val borderStrong: Color,
    val inverted: Color,
    val onInverted: Color,
)

private val DarkColors = MoodColors(
    foreground = Neutral50,
    subtle = Neutral400,
    subtler = Neutral500,
    background = Neutral950,
    surface = Neutral900,
    surfaceHover = Neutral800,
    surfaceActive = Neutral700,
    selectedBorder = Neutral600,
    border = Neutral800,
    borderStrong = Neutral700,
    inverted = Neutral50,
    onInverted = Neutral950,
)

private val LightColors = MoodColors(
    foreground = Neutral950,
    subtle = Neutral600,
    subtler = Neutral500,
    background = Neutral50,
    surface = Color.White,
    surfaceHover = Neutral100,
    surfaceActive = Neutral200,
    selectedBorder = Neutral500,
    border = Neutral200,
    borderStrong = Neutral300,
    inverted = Neutral950,
    onInverted = Neutral50,
)

private val LocalMoodColors = staticCompositionLocalOf { DarkColors }

object Mood {
    val colors: MoodColors @Composable get() = LocalMoodColors.current

    val display = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, letterSpacing = (-0.02).em)
    val categoryTitle = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
    val sheetTitle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
    val label = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val timer = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
}

@Composable
fun MoodistTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = colors.inverted,
            onPrimary = colors.onInverted,
            secondary = colors.subtle,
            background = colors.background,
            onBackground = colors.foreground,
            surface = colors.surface,
            onSurface = colors.foreground,
            onSurfaceVariant = colors.subtle,
            surfaceVariant = colors.surfaceHover,
            surfaceContainer = colors.surface,
            surfaceContainerLow = colors.surface,
            surfaceContainerHigh = colors.surfaceHover,
            surfaceContainerHighest = colors.surfaceHover,
            outline = colors.borderStrong,
            outlineVariant = colors.border,
            inverseSurface = colors.inverted,
            inverseOnSurface = colors.onInverted,
        ),
        typography = Typography(bodyLarge = Mood.body),
    ) {
        CompositionLocalProvider(LocalMoodColors provides colors, content = content)
    }
}
