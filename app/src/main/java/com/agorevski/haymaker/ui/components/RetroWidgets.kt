package com.agorevski.haymaker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.ui.theme.Retro

/** Minimum touch target for every interactive menu element. */
val MinTouch: Dp = 48.dp

/**
 * Chunky pixel-style button with a hard, accent-tinted shadow. [filled] paints the accent as the
 * face (primary call to action); otherwise the face is a navy plate with an accent border.
 */
@Composable
fun RetroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Retro.Yellow,
    enabled: Boolean = true,
    subtitle: String? = null,
    filled: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed) 3.dp else 0.dp
    val accent = if (enabled) color else Retro.Grey
    val shadow = lerp(accent, Retro.Ink, 0.7f)
    val face = when {
        !enabled -> Retro.Panel
        filled -> if (pressed) lerp(color, Retro.Ink, 0.2f) else color
        pressed -> color.copy(alpha = 0.3f)
        else -> Retro.PanelLight
    }
    val ink = if (filled && enabled) Retro.Ink else accent
    Column(
        modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .offset(x = shift, y = shift)
            .heightIn(min = MinTouch + 4.dp)
            .drawBehind {
                if (!pressed) drawRect(shadow, topLeft = Offset(4.dp.toPx(), 4.dp.toPx()), size = size)
            }
            .background(face)
            .border(3.dp, accent)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = ink, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = if (filled && enabled) Retro.Ink.copy(alpha = 0.78f) else Retro.Grey, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun RetroPanel(modifier: Modifier = Modifier, border: Color = Retro.Cyan, content: @Composable () -> Unit) {
    Box(modifier.background(Retro.Panel).border(3.dp, border).padding(12.dp)) { content() }
}

/** Full-screen scaffold: program-style title bar with BACK, safe-area padding. */
@Composable
fun RetroScreen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    ApplyOrientationPreference()
    val backCtx = LocalContext.current
    Column(modifier.fillMaxSize().background(Retro.Backdrop).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack != null) {
                Box(
                    Modifier.heightIn(min = MinTouch).widthIn(min = MinTouch)
                        .clickable(role = Role.Button, onClickLabel = "Go back") {
                            backCtx.app.audio.playSfx(Sfx.MENU_BACK); onBack()
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("< BACK", color = Retro.Cyan, style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                Spacer(Modifier.width(4.dp))
            }
            Text(
                title, color = Retro.Yellow, style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            actions()
        }
        ProgramRule(Modifier.padding(horizontal = 12.dp))
        Box(Modifier.fillMaxSize()) { content() }
    }
}

/** Double rule (thick gold over thin teal) used to divide program sections. */
@Composable
fun ProgramRule(modifier: Modifier = Modifier, color: Color = Retro.Gold, accent: Color = Retro.Teal) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(color.copy(alpha = 0.85f)))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.6f)))
    }
}

@Composable
fun RetroToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = MinTouch)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Retro.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (checked) "ON" else "OFF", color = if (checked) Retro.Ink else Retro.Grey,
            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 64.dp)
                .background(if (checked) Retro.Green else Retro.Panel)
                .border(2.dp, if (checked) Retro.Green else Retro.Rule)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun <T> RetroChoice(label: String, options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, color = Retro.White, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (o in options) {
                val sel = o == selected
                Box(
                    Modifier.heightIn(min = MinTouch).widthIn(min = MinTouch)
                        .background(if (sel) Retro.Cyan else Retro.Panel)
                        .border(2.dp, if (sel) Retro.Cyan else Retro.Rule)
                        .selectable(selected = sel, role = Role.RadioButton) { onSelect(o) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name(o), color = if (sel) Retro.Ink else Retro.Cyan, style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun RetroSlider(label: String, value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(label, color = Retro.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${(value * 100).toInt()}%", color = Retro.Yellow, style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            value = value, onValueChange = onChange, steps = 9,
            colors = SliderDefaults.colors(
                thumbColor = Retro.Yellow, activeTrackColor = Retro.Yellow, inactiveTrackColor = Retro.PanelLight,
                activeTickColor = Retro.Ink, inactiveTickColor = Retro.Rule,
            ),
        )
    }
}

@Composable
fun Hint(text: String, color: Color = Retro.Grey, width: Dp? = null) {
    Text(text, color = color, style = MaterialTheme.typography.bodyMedium, modifier = if (width != null) Modifier.width(width) else Modifier)
}
