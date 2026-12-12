package com.agorevski.haymaker.ui.components

import androidx.activity.compose.BackHandler
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.ui.theme.Retro

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Applies the Settings orientation preference (AUTO/PORTRAIT/LANDSCAPE) to the activity. */
@Composable
fun ApplyOrientationPreference() {
    val ctx = LocalContext.current
    val s by ctx.app.settings.settings.collectAsState()
    LaunchedEffect(s.orientation) {
        val want = when (s.orientation) {
            "PORTRAIT" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "LANDSCAPE" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        ctx.findActivity()?.let { if (it.requestedOrientation != want) it.requestedOrientation = want }
    }
}

/** Menu sound + haptic helpers. */
class MenuFx(private val ctx: Context) {
    fun move() = ctx.app.audio.playSfx(Sfx.MENU_MOVE)
    fun select() { ctx.app.audio.playSfx(Sfx.MENU_SELECT); ctx.app.haptics.click() }
    fun back() = ctx.app.audio.playSfx(Sfx.MENU_BACK)
    fun play(s: Sfx) = ctx.app.audio.playSfx(s)
}

@Composable
fun rememberMenuFx(): MenuFx { val ctx = LocalContext.current; return remember(ctx) { MenuFx(ctx.applicationContext) } }

/** Horizontally scrollable tab strip. */
@Composable
fun <T> RetroTabs(options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, color: Color = Retro.Yellow, badge: (T) -> String? = { null }) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (o in options) {
            val sel = o == selected
            val b = badge(o)
            Box(
                Modifier.heightIn(min = MinTouch).background(if (sel) color else Retro.Panel).border(2.dp, if (sel) color else color.copy(alpha = 0.55f))
                    .selectable(selected = sel, role = Role.Tab) { onSelect(o) }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(name(o) + (b?.let { " $it" } ?: ""), color = if (sel) Retro.Ink else color, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Difficulty rating 1..10 as five pixel stars (half stars for odd ratings). */
@Composable
fun StarRating(rating: Int, modifier: Modifier = Modifier, starSize: Dp = 14.dp, color: Color = Retro.Yellow) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until 5) {
            val fill = ((rating - i * 2).coerceIn(0, 2)) / 2f
            Canvas(Modifier.size(starSize)) { drawPixelStar(fill, color) }
        }
    }
}

private val STAR = arrayOf(
    "...#...",
    "...#...",
    "..###..",
    "#######",
    ".#####.",
    "..###..",
    ".##.##.",
    "##...##",
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPixelStar(fill: Float, color: Color) {
    val px = size.width / 7f
    val cols = STAR[0].length
    for ((y, row) in STAR.withIndex()) for (x in row.indices) if (row[x] == '#') {
        val c = if (x < cols * fill) color else Retro.PanelLight
        drawRect(c, Offset(x * px, y * px * 7f / 8f), Size(px + 0.5f, px * 7f / 8f + 0.5f))
    }
}

/** Chunky pixel arrow used by drill prompts. */
@Composable
fun PixelArrow(direction: com.agorevski.haymaker.ui.modes.PromptArrow, modifier: Modifier = Modifier, color: Color = Retro.Yellow) {
    if (direction == com.agorevski.haymaker.ui.modes.PromptArrow.NONE) return
    val pulse by rememberInfiniteTransition(label = "arrow").animateFloat(0f, 1f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a")
    Canvas(modifier) {
        val cells = 9
        val px = minOf(size.width, size.height) / cells
        val shift = pulse * px
        // Arrow pointing right, drawn in a 9x9 grid, then rotated by direction.
        val shape = arrayOf(
            "....#....", "....##...", "....###..", "#########", "#########", "#########", "....###..", "....##...", "....#....",
        )
        val (dx, dy) = when (direction) {
            com.agorevski.haymaker.ui.modes.PromptArrow.LEFT -> -1 to 0
            com.agorevski.haymaker.ui.modes.PromptArrow.RIGHT -> 1 to 0
            com.agorevski.haymaker.ui.modes.PromptArrow.UP, com.agorevski.haymaker.ui.modes.PromptArrow.FORWARD -> 0 to -1
            else -> 0 to 1
        }
        for (r in 0 until cells) for (c in 0 until cells) if (shape[r][c] == '#') {
            val (x, y) = when {
                dx == 1 -> c to r
                dx == -1 -> (cells - 1 - c) to r
                dy == -1 -> r to (cells - 1 - c)
                else -> r to c
            }
            drawRect(color, Offset(x * px + dx * shift, y * px + dy * shift), Size(px + 0.5f, px + 0.5f))
        }
    }
}

@Composable
fun StatLine(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Retro.Yellow, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Retro.Grey, style = style, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, style = style)
    }
}

@Composable
fun BlinkingText(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier, periodMs: Int = 500, textAlign: TextAlign? = null) {
    val a by rememberInfiniteTransition(label = "blink").animateFloat(1f, 0.25f, infiniteRepeatable(tween(periodMs), RepeatMode.Reverse), label = "b")
    Text(text, color = color.copy(alpha = a), style = style, modifier = modifier, textAlign = textAlign)
}

/** Modal panel over a dimmed background (taps outside do nothing unless [onDismiss] given). */
@Composable
fun RetroDialog(onDismiss: (() -> Unit)?, border: Color = Retro.Yellow, maxWidth: Dp = 560.dp, content: @Composable () -> Unit) {
    // System back closes a dismissable dialog instead of leaving the screen underneath it.
    BackHandler(enabled = onDismiss != null) { onDismiss?.invoke() }
    Box(
        Modifier.fillMaxSize().background(Retro.Ink.copy(alpha = 0.86f))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(16.dp).widthIn(max = maxWidth).fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null) { }
                .background(Retro.Panel).border(3.dp, border).padding(3.dp).border(1.dp, border.copy(alpha = 0.35f)).padding(13.dp),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) { content() }
        }
    }
}

@Composable
fun SectionTitle(text: String, color: Color = Retro.Yellow, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color))
            Spacer(Modifier.width(8.dp))
            Text(text, color = color, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(color.copy(alpha = 0.6f)))
        Spacer(Modifier.height(1.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Retro.Rule))
        Spacer(Modifier.height(6.dp))
    }
}

/** Horizontal meter (timer / progress). */
@Composable
fun Meter(progress: Float, modifier: Modifier = Modifier, color: Color = Retro.Yellow, height: Dp = 14.dp) {
    Box(modifier.fillMaxWidth().height(height).border(2.dp, color).padding(3.dp)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}
