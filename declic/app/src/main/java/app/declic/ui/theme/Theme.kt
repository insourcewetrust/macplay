package app.declic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.declic.R

/**
 * Design system Déclic.
 * Direction : calme, éditorial, "papier et encre". Une seule couleur d'accent (vert forêt),
 * des surfaces tonales sans bordures, un serif (Fraunces) pour les titres et les grands chiffres,
 * un sans-serif (DM Sans) pour l'interface. Clair et sombre suivent le réglage du téléphone.
 */
data class Palette(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val line: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val warn: Color,
    val warnSoft: Color,
    val over: Color,
    val overSoft: Color,
    val isDark: Boolean
)

val LightPalette = Palette(
    bg = Color(0xFFF5F2EB),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFECE7DD),
    ink = Color(0xFF1C1B18),
    inkSoft = Color(0xFF6A665D),
    inkFaint = Color(0xFFA9A398),
    line = Color(0xFFE3DED3),
    accent = Color(0xFF2F6B4F),
    accentSoft = Color(0xFFDDE9E0),
    onAccent = Color(0xFFFFFFFF),
    warn = Color(0xFFB7791F),
    warnSoft = Color(0xFFF6EAD5),
    over = Color(0xFFB84A32),
    overSoft = Color(0xFFF5E0DA),
    isDark = false
)

val DarkPalette = Palette(
    bg = Color(0xFF111110),
    surface = Color(0xFF1B1B19),
    surfaceAlt = Color(0xFF262522),
    ink = Color(0xFFF1EEE7),
    inkSoft = Color(0xFF9D988D),
    inkFaint = Color(0xFF5E5A53),
    line = Color(0xFF2D2C28),
    accent = Color(0xFF7DC59E),
    accentSoft = Color(0xFF1F3329),
    onAccent = Color(0xFF0E1A13),
    warn = Color(0xFFE2A957),
    warnSoft = Color(0xFF3A2E1C),
    over = Color(0xFFE5826A),
    overSoft = Color(0xFF3B2420),
    isDark = true
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** Accès court aux couleurs du thème courant : C.ink, C.accent... */
object C {
    val bg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.bg
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val surfaceAlt: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surfaceAlt
    val ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
    val inkSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.inkSoft
    val inkFaint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.inkFaint
    val line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val accentSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentSoft
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val warn: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warn
    val warnSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warnSoft
    val over: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.over
    val overSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.overSoft
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalPalette.current.isDark

    /** Couleur d'une jauge : accent tant que ça va, ambre à l'approche, rouge brique au-delà. */
    @Composable
    @ReadOnlyComposable
    fun gauge(p: Float): Color = when {
        p >= 1f -> over
        p >= 0.8f -> warn
        else -> accent
    }
}

val Serif = FontFamily(
    Font(R.font.fraunces_regular, FontWeight.Normal),
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold)
)

val Sans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
    Font(R.font.dmsans_bold, FontWeight.Bold)
)

private val typo = Typography(
    // Grands chiffres et titres : serif
    displayLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 23.sp, lineHeight = 29.sp, letterSpacing = (-0.2).sp),
    // Interface : sans-serif
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.9.sp)
)

@Composable
fun DeclicTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surfaceAlt, onSurfaceVariant = p.inkSoft,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerLow = p.surface,
        surfaceContainerHighest = p.surfaceAlt, outline = p.line, outlineVariant = p.line, error = p.over
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surfaceAlt, onSurfaceVariant = p.inkSoft,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerLow = p.surface,
        surfaceContainerHighest = p.surfaceAlt, outline = p.line, outlineVariant = p.line, error = p.over
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typo) {
            CompositionLocalProvider(LocalContentColor provides p.ink, content = content)
        }
    }
}
