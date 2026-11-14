package com.agorevski.haymaker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.agorevski.haymaker.R

object Retro {
    val Background = Color(0xFF0B0B1A)
    val Panel = Color(0xFF16163A)
    val PanelLight = Color(0xFF24245A)
    val Red = Color(0xFFE63946)
    val Yellow = Color(0xFFFFD23F)
    val Cyan = Color(0xFF3FC1FF)
    val Green = Color(0xFF3CFF6E)
    val White = Color(0xFFF4F4F8)
    val Grey = Color(0xFF8A8AA8)

    /** Press Start 2P (SIL OFL 1.1) — see assets/licenses/OFL-PressStart2P.txt. */
    val Pixel = FontFamily(Font(R.font.press_start_2p))
}

// Press Start 2P glyphs fill the whole em box; trimming line padding makes stacked lines collide.
private val noTrim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 34.sp, lineHeight = 42.sp),
    headlineMedium = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 16.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 13.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 12.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 10.sp, lineHeight = 16.sp),
    bodySmall = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 8.sp, lineHeight = 12.sp),
    labelLarge = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Retro.Pixel, lineHeightStyle = noTrim, fontSize = 8.sp, lineHeight = 12.sp),
)

@Composable
fun HaymakerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Retro.Yellow, onPrimary = Retro.Background, secondary = Retro.Cyan,
            background = Retro.Background, surface = Retro.Panel, onBackground = Retro.White, onSurface = Retro.White,
            error = Retro.Red,
        ),
        typography = typography,
        content = content,
    )
}
