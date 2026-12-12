package com.agorevski.haymaker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.agorevski.haymaker.R

/**
 * "Fight-night program" palette: ink/navy paper, warm gold headline ink, cool teal accents.
 * Legacy names (Yellow, Cyan, ...) are kept so every screen picks up the palette.
 */
object Retro {
    val Ink = Color(0xFF070B17)
    val Navy = Color(0xFF0E1630)
    val Background = Color(0xFF0A1020)
    val Panel = Color(0xFF121B36)
    val PanelLight = Color(0xFF1C2849)
    val Rule = Color(0xFF2C3A63)

    val Gold = Color(0xFFF1BE55)
    val GoldDeep = Color(0xFFB8862E)
    val Teal = Color(0xFF3CCFBE)
    val TealDeep = Color(0xFF1C7F78)
    val Paper = Color(0xFFF4EEDF)

    val Red = Color(0xFFEF4F5A)
    val Yellow = Gold
    val Cyan = Teal
    val Green = Color(0xFF6BDC94)
    val White = Paper
    val Grey = Color(0xFF98A2BD)

    /** Ink-to-navy backdrop with a soft ringside glow from the top. */
    val Backdrop: Brush = Brush.verticalGradient(listOf(Navy, Background, Ink))

    /** Press Start 2P (SIL OFL 1.1) — see assets/licenses/OFL-PressStart2P.txt. Headlines and buttons. */
    val Pixel = FontFamily(Font(R.font.press_start_2p))

    /** System sans for body copy so long text stays readable at every Android font scale. */
    val Body: FontFamily = FontFamily.SansSerif
}

// Press Start 2P glyphs fill the whole em box; trimming line padding makes stacked lines collide.
private val noTrim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun pixel(size: Int, line: Int) = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = size.sp, lineHeight = line.sp)
private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.15) =
    TextStyle(fontFamily = Retro.Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private val typography = Typography(
    displayLarge = pixel(34, 42),
    headlineMedium = pixel(20, 28),
    titleLarge = pixel(16, 24),
    titleMedium = pixel(13, 20),
    titleSmall = pixel(11, 16),
    bodyLarge = pixel(12, 20),
    bodyMedium = body(15, 21, FontWeight.Medium),
    bodySmall = body(13, 18),
    labelLarge = pixel(12, 18),
    labelMedium = body(13, 16, FontWeight.Bold, spacing = 1.2),
    labelSmall = body(12, 16, FontWeight.Medium, spacing = 0.6),
)

@Composable
fun HaymakerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Retro.Gold, onPrimary = Retro.Ink, secondary = Retro.Teal, onSecondary = Retro.Ink,
            tertiary = Retro.Red, background = Retro.Background, surface = Retro.Panel, surfaceVariant = Retro.PanelLight,
            onBackground = Retro.White, onSurface = Retro.White, onSurfaceVariant = Retro.Grey, outline = Retro.Rule,
            error = Retro.Red,
        ),
        typography = typography,
        content = content,
    )
}
