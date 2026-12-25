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
 * Direction : clair, neutre, direct. Du blanc, du gris, une encre presque noire, et une seule couleur
 * d'accent (vert) qui veut toujours dire "tout va bien". L'ambre prévient, le rouge dit "fermé".
 * Une seule famille de caractères (DM Sans), et de la hiérarchie par la taille plutôt que par la décoration.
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
    bg = Color(0xFFF5F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEAEAEE),
    ink = Color(0xFF111114),
    inkSoft = Color(0xFF5F5F68),
    inkFaint = Color(0xFFA3A3AC),
    line = Color(0xFFE3E3E8),
    accent = Color(0xFF0A7A50),
    accentSoft = Color(0xFFDCF3E7),
    onAccent = Color(0xFFFFFFFF),
    warn = Color(0xFF8F5400),
    warnSoft = Color(0xFFFCEFD6),
    over = Color(0xFFBF3219),
    overSoft = Color(0xFFFCE6E1),
    isDark = false
)

val DarkPalette = Palette(
    bg = Color(0xFF0C0C0E),
    surface = Color(0xFF19191C),
    surfaceAlt = Color(0xFF2A2A2F),
    ink = Color(0xFFF4F4F6),
    inkSoft = Color(0xFFA6A6B0),
    inkFaint = Color(0xFF66666F),
    line = Color(0xFF2C2C31),
    accent = Color(0xFF4ADE9B),
    accentSoft = Color(0xFF123324),
    onAccent = Color(0xFF06281A),
    warn = Color(0xFFF5B544),
    warnSoft = Color(0xFF38290D),
    over = Color(0xFFFF8570),
    overSoft = Color(0xFF3D1C16),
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

    /** Couleur d'une jauge : accent tant que ça va, ambre à l'approche, rouge au-delà. */
    @Composable
    @ReadOnlyComposable
    fun gauge(p: Float): Color = when {
        p >= 1f -> over
        p >= 0.8f -> warn
        else -> accent
    }
}

val Sans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
    Font(R.font.dmsans_bold, FontWeight.Bold)
)

private val typo = Typography(
    // Un seul très grand chiffre par écran
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 68.sp, lineHeight = 72.sp, letterSpacing = (-3).sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 48.sp, lineHeight = 54.sp, letterSpacing = (-1.8).sp),
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.1).sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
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
