package app.recall.pods.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Recall look, shared with the desktop library (Podcasts/app/static/recall.css):
 * warm paper background, forest-green accent, ochre highlights, serif display type.
 */
@Immutable
data class RecallColors(
    val bg: Color, val sidebar: Color, val surface: Color, val text: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val accentSoft: Color, val border: Color,
    val hero: Color, val ochre: Color, val danger: Color,
)

private val Light = RecallColors(
    bg = Color(0xFFF8F7F2), sidebar = Color(0xFFF0F0E9), surface = Color(0xFFFFFEFA), text = Color(0xFF243A30),
    muted = Color(0xFF687269), accent = Color(0xFF285543), onAccent = Color(0xFFFFFDF5), accentSoft = Color(0xFFE4EADD),
    border = Color(0xFFDDDFD4), hero = Color(0xFFEDEFE4), ochre = Color(0xFF987230), danger = Color(0xFFA44232),
)

private val Dark = RecallColors(
    bg = Color(0xFF181F1C), sidebar = Color(0xFF141B18), surface = Color(0xFF202923), text = Color(0xFFE5E8DB),
    muted = Color(0xFFABB5AA), accent = Color(0xFFA5C5A3), onAccent = Color(0xFF17271D), accentSoft = Color(0xFF2D3B30),
    border = Color(0xFF354237), hero = Color(0xFF253127), ochre = Color(0xFFD3B778), danger = Color(0xFFF0A796),
)

/** Background / ink pairs for show tiles without cover art (the web app's `.tone-N`). */
private val LightTones = listOf(
    Color(0xFFDCE0C4) to Color(0xFF465533), Color(0xFFEFD5B9) to Color(0xFF78442B), Color(0xFFC8D9DA) to Color(0xFF315B60),
    Color(0xFFE4C8BD) to Color(0xFF783E36), Color(0xFFD5D0E1) to Color(0xFF514262), Color(0xFFE6D9A9) to Color(0xFF695825),
)
private val DarkTones = listOf(
    Color(0xFF3A4230) to Color(0xFFD6DDB8), Color(0xFF4A3A2C) to Color(0xFFEFD0B0), Color(0xFF2E4244) to Color(0xFFC0DADB),
    Color(0xFF47332E) to Color(0xFFE8C4B8), Color(0xFF3A3547) to Color(0xFFD6CEE6), Color(0xFF454026) to Color(0xFFE8DAA5),
)

val LocalRecallColors = staticCompositionLocalOf { Light }
private val LocalTones = staticCompositionLocalOf { LightTones }

object Recall {
    val colors: RecallColors @Composable @ReadOnlyComposable get() = LocalRecallColors.current
    @Composable @ReadOnlyComposable
    fun tone(key: String): Pair<Color, Color> = LocalTones.current.let { it[Math.floorMod(key.hashCode(), it.size)] }
}

val Serif = FontFamily.Serif
val Sans = FontFamily.SansSerif

private fun recallTypography(c: RecallColors) = Typography(
    displaySmall = TextStyle(fontFamily = Serif, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1.2).sp, color = c.text),
    headlineLarge = TextStyle(fontFamily = Serif, fontSize = 34.sp, lineHeight = 39.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = Serif, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(9.dp),
    large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun RecallTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.accent,
        secondary = c.ochre, onSecondary = c.onAccent, secondaryContainer = c.accentSoft, onSecondaryContainer = c.text,
        tertiary = c.ochre, background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text,
        surfaceVariant = c.hero, onSurfaceVariant = c.muted, surfaceContainerLowest = c.surface, surfaceContainerLow = c.hero,
        surfaceContainer = c.sidebar, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.hero,
        outline = c.border, outlineVariant = c.border, error = c.danger, inverseSurface = c.text, inverseOnSurface = c.bg,
    ) else lightColorScheme(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.accent,
        secondary = c.ochre, onSecondary = c.onAccent, secondaryContainer = c.accentSoft, onSecondaryContainer = c.text,
        tertiary = c.ochre, background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text,
        surfaceVariant = c.hero, onSurfaceVariant = c.muted, surfaceContainerLowest = c.surface, surfaceContainerLow = c.hero,
        surfaceContainer = c.sidebar, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.hero,
        outline = c.border, outlineVariant = c.border, error = c.danger, inverseSurface = c.text, inverseOnSurface = c.bg,
    )
    CompositionLocalProvider(LocalRecallColors provides c, LocalTones provides if (dark) DarkTones else LightTones) {
        MaterialTheme(colorScheme = scheme, typography = recallTypography(c), shapes = RecallShapes, content = content)
    }
}
