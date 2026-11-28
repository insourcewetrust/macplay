package app.declic.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DC {
    val Bg = Color(0xFF0B0C16)
    val Surface = Color(0xFF151729)
    val Surface2 = Color(0xFF1E2138)
    val Stroke = Color(0xFF2A2E4A)
    val Violet = Color(0xFF8B6CFF)
    val Blue = Color(0xFF5B8CFF)
    val Mint = Color(0xFF3EE6B0)
    val Coral = Color(0xFFFF7A59)
    val Amber = Color(0xFFFFC145)
    val Pink = Color(0xFFFF5C93)
    val Text = Color(0xFFF2F3FA)
    val TextDim = Color(0xFF9EA3C0)
    val TextFaint = Color(0xFF656A8A)

    val brand: Brush get() = Brush.linearGradient(listOf(Violet, Blue, Mint))
    val warm: Brush get() = Brush.linearGradient(listOf(Coral, Pink))
    val brandColors = listOf(Violet, Blue, Mint)

    /** Couleur d'une jauge selon sa progression (vert, puis ambre, puis corail). */
    fun gauge(p: Float): Color = when {
        p >= 1f -> Coral
        p >= 0.8f -> Amber
        else -> Mint
    }
}

private val scheme = darkColorScheme(
    primary = DC.Violet,
    onPrimary = Color.White,
    secondary = DC.Mint,
    onSecondary = DC.Bg,
    tertiary = DC.Coral,
    background = DC.Bg,
    onBackground = DC.Text,
    surface = DC.Surface,
    onSurface = DC.Text,
    surfaceVariant = DC.Surface2,
    onSurfaceVariant = DC.TextDim,
    surfaceContainer = DC.Surface,
    surfaceContainerHigh = DC.Surface2,
    surfaceContainerLow = DC.Surface,
    outline = DC.Stroke,
    error = DC.Pink
)

private val base = Typography()
private val typo = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(lineHeight = 20.sp)
)

@Composable
fun DeclicTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typo) {
        // Sans Surface, la couleur de texte par défaut est le noir : on impose le blanc cassé partout.
        CompositionLocalProvider(LocalContentColor provides DC.Text, content = content)
    }
}

val Caption = TextStyle(fontSize = 12.sp, color = DC.TextDim, letterSpacing = 0.4.sp, fontWeight = FontWeight.Medium)
