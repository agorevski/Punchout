package com.agorevski.haymaker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.ui.theme.Retro

/** Ink/navy backdrop with a warm overhead spotlight, used behind the title and main menu. */
@Composable
fun RingsideBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxSize().background(Retro.Backdrop).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(Retro.Gold.copy(alpha = 0.16f), Retro.Teal.copy(alpha = 0.05f), Color.Transparent),
                    center = Offset(size.width / 2f, 0f), radius = maxOf(size.width, size.height) * 0.75f,
                ),
            )
        },
        content = content,
    )
}

/** Three ring ropes between two turnbuckle posts (decorative). */
@Composable
fun RingRopes(modifier: Modifier = Modifier, ropes: List<Color> = listOf(Retro.Red, Retro.Paper, Retro.Teal)) {
    Canvas(modifier) {
        val post = 6.dp.toPx()
        val thick = 3.dp.toPx()
        val gap = size.height / (ropes.size + 1)
        drawRect(Retro.Grey.copy(alpha = 0.5f), Offset(0f, 0f), Size(post, size.height))
        drawRect(Retro.Grey.copy(alpha = 0.5f), Offset(size.width - post, 0f), Size(post, size.height))
        ropes.forEachIndexed { i, c ->
            val y = gap * (i + 1) - thick / 2f
            drawRect(c.copy(alpha = 0.55f), Offset(post, y), Size(size.width - post * 2, thick))
            drawRect(c, Offset(0f, y - thick / 2f), Size(post, thick * 2))
            drawRect(c, Offset(size.width - post, y - thick / 2f), Size(post, thick * 2))
        }
    }
}

/** Small-caps strip at the top of a program page, e.g. "FIGHT NIGHT  ·  OFFICIAL PROGRAM". */
@Composable
fun Masthead(left: String, right: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(left, color = Retro.Gold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(right, color = Retro.Teal, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        ProgramRule()
    }
}

/** Gold ribbon header for a program card ("MAIN EVENT", league name...). */
@Composable
fun ProgramRibbon(title: String, modifier: Modifier = Modifier, detail: String? = null, color: Color = Retro.Gold) {
    Row(
        modifier.fillMaxWidth().background(color).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Retro.Ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        if (detail != null) {
            Text(
                detail.uppercase(), color = Retro.Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Bordered program card: double gold frame on a navy plate. */
@Composable
fun ProgramCard(modifier: Modifier = Modifier, border: Color = Retro.Gold, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.background(Retro.Panel).border(3.dp, border).padding(3.dp).border(1.dp, border.copy(alpha = 0.3f)),
        content = content,
    )
}

/** Section label inside a program listing ("ON THE UNDERCARD"). */
@Composable
fun ProgramSection(text: String, modifier: Modifier = Modifier, color: Color = Retro.Teal) {
    Row(modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = color, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(2.dp).background(color.copy(alpha = 0.45f)))
    }
}

/**
 * One numbered listing on the fight card: "03  HIGH SCORES  — records & achievements  >".
 * The whole row is a single button for accessibility; number and chevron are decorative.
 */
@Composable
fun ProgramEntry(
    number: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Retro.Gold,
    alert: Boolean = false,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .background(if (alert) Retro.Red.copy(alpha = 0.14f) else Color.Transparent)
                .clickable(role = Role.Button, onClickLabel = "Open ${title.lowercase()}", onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "%02d".format(number), color = accent.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.widthIn(min = 32.dp).clearAndSetSemantics { },
            )
            Box(Modifier.size(width = 4.dp, height = 32.dp).background(accent))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Retro.Paper, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = if (alert) Retro.Red else Retro.Grey, style = MaterialTheme.typography.bodySmall)
            }
            Text(">", color = accent, style = MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics { })
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Retro.Rule))
    }
}
