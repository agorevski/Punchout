package com.agorevski.haymaker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.ui.theme.Retro

/** Chunky pixel-style button with hard shadow. */
@Composable
fun RetroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Retro.Yellow,
    enabled: Boolean = true,
    subtitle: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed) 3.dp else 0.dp
    Column(
        modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .offset(x = shift, y = shift)
            .drawBehind {
                if (!pressed) drawRect(Color.Black, topLeft = Offset(4.dp.toPx(), 4.dp.toPx()), size = size)
            }
            .background(if (!enabled) Retro.Panel else if (pressed) color.copy(alpha = 0.35f) else Retro.PanelLight)
            .border(3.dp, if (enabled) color else Retro.Grey)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(text, color = if (enabled) color else Retro.Grey, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
        }
    }
}


@Composable
fun RetroPanel(modifier: Modifier = Modifier, border: Color = Retro.Cyan, content: @Composable () -> Unit) {
    Box(modifier.background(Retro.Panel).border(3.dp, border).padding(12.dp)) { content() }
}

/** Full-screen scaffold: title bar with BACK, safe-area padding. */
@Composable
fun RetroScreen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    ApplyOrientationPreference()
    val backCtx = androidx.compose.ui.platform.LocalContext.current
    Column(modifier.fillMaxSize().background(Retro.Background).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                Text(
                    "< BACK", color = Retro.Cyan, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.clickable(role = Role.Button) { backCtx.app.audio.playSfx(com.agorevski.haymaker.audio.Sfx.MENU_BACK); onBack() }.padding(8.dp),
                )
            }
            Text(title, color = Retro.Yellow, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            actions()
        }
        Box(Modifier.fillMaxSize()) { content() }
    }
}

@Composable
fun RetroToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Retro.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(if (checked) "[ON ]" else "[OFF]", color = if (checked) Retro.Green else Retro.Grey, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun <T> RetroChoice(label: String, options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, color = Retro.White, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in options) {
                val sel = o == selected
                Text(
                    name(o), color = if (sel) Retro.Background else Retro.Cyan, style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(if (sel) Retro.Cyan else Color.Transparent)
                        .border(2.dp, Retro.Cyan)
                        .clickable(role = Role.RadioButton) { onSelect(o) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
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
            colors = SliderDefaults.colors(thumbColor = Retro.Yellow, activeTrackColor = Retro.Yellow, inactiveTrackColor = Retro.PanelLight),
        )
    }
}

@Composable
fun Hint(text: String, color: Color = Retro.Grey, width: Dp? = null) {
    Text(text, color = color, style = MaterialTheme.typography.bodyMedium, modifier = if (width != null) Modifier.width(width) else Modifier)
}
