package com.agorevski.haymaker.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.fight.FightHandoff
import com.agorevski.haymaker.fight.FightResult
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.opponentWon
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.pixelart.PixelArt
import com.agorevski.haymaker.render.toBitmap
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

/** Victory/defeat screen with detailed stats. Continue returns to the menu that launched the fight. */
@Composable
fun FightResultScreen(nav: Navigator) {
    val result = remember { FightHandoff.lastResult }
    val onContinue: () -> Unit = { nav.back() }
    RetroScreen("FIGHT RESULT", onBack = onContinue) {
        if (result == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No fight result.", color = Retro.Grey, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                RetroButton("CONTINUE", onContinue)
            }
            return@RetroScreen
        }
        val onRematch: (() -> Unit)? = if (result.request.origin == "arcade") null else {
            {
                val req = result.request
                FightHandoff.pending = req.copy(config = req.config.copy(seed = System.nanoTime()))
                nav.back()
                nav.navigate(Screen.Fight)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.9f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Headline(result)
                        Buttons(onContinue, onRematch)
                    }
                    Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatsPanel(result)
                        Extras(result)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Headline(result)
                    StatsPanel(result)
                    Extras(result)
                    Buttons(onContinue, onRematch)
                }
            }
        }
    }
}

private fun outcomeTitle(o: FightOutcome): Pair<String, Color> = when (o) {
    FightOutcome.PLAYER_KO -> "VICTORY BY K.O.!" to Retro.Yellow
    FightOutcome.PLAYER_TKO -> "VICTORY BY T.K.O.!" to Retro.Yellow
    FightOutcome.OPPONENT_KO -> "KNOCKED OUT" to Retro.Red
    FightOutcome.OPPONENT_TKO -> "DEFEAT BY T.K.O." to Retro.Red
    FightOutcome.DRAW -> "DRAW!" to Retro.Cyan
    FightOutcome.ABANDONED -> "FIGHT ABANDONED" to Retro.Grey
    FightOutcome.NONE -> "NO CONTEST" to Retro.Grey
}

@Composable
private fun Headline(r: FightResult) {
    val opp = r.request.config.opponent
    val (title, color) = outcomeTitle(r.outcome)
    val portrait = remember(opp.id) { PixelArt.sprites.portrait(opp.look, 64).toBitmap().asImageBitmap() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = color, style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(portrait, opp.name, Modifier.size(112.dp).border(3.dp, color), filterQuality = FilterQuality.None)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(opp.name.uppercase(), color = Retro.White, style = MaterialTheme.typography.titleMedium)
                Text("\"${opp.nickname}\"", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
                val line = when {
                    r.outcome.playerWon -> opp.defeatLine
                    r.outcome.opponentWon -> opp.victoryLine
                    else -> null
                }
                if (line != null) Text("\"$line\"", color = Retro.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("SCORE ${r.stats.score}", color = Retro.Cyan, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun StatsPanel(r: FightResult) {
    val s = r.stats
    val thrown = s.punchesThrown.values.sum()
    val landed = s.punchesLanded.values.sum()
    RetroPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("PUNCHES  (LANDED / THROWN)", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
            for (t in PunchType.entries) {
                StatRow(t.name, "${s.punchesLanded[t] ?: 0} / ${s.punchesThrown[t] ?: 0}")
            }
            StatRow("TOTAL", "$landed / $thrown")
            StatRow("ACCURACY", if (thrown > 0) "${landed * 100 / thrown}%" else "-")
            StatRow("BLOCKED BY OPPONENT", "${s.punchesBlocked}")
            StatRow("MAX COMBO", "${s.maxCombo}")
            Spacer(Modifier.height(4.dp))
            Text("DEFENSE", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
            StatRow("DODGES", "${s.attacksDodged}")
            StatRow("BLOCKS", "${s.attacksBlocked}")
            StatRow("HITS TAKEN", "${s.hitsTaken}")
            Spacer(Modifier.height(4.dp))
            Text("FIGHT", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
            StatRow("KNOCKDOWNS SCORED", "${s.knockdownsScored}")
            StatRow("KNOCKDOWNS SUFFERED", "${s.knockdownsSuffered}")
            StatRow("DAMAGE DEALT", "%.0f".format(s.damageDealt))
            StatRow("DAMAGE TAKEN", "%.0f".format(s.damageTaken))
            val secs = s.fightDurationMs / 1000
            StatRow("FIGHT TIME", "%d:%02d".format(secs / 60, secs % 60))
            StatRow("TRACKING PAUSES", "${s.trackingPauses}")
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Retro.Grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, color = Retro.White, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
    }
}

@Composable
private fun Extras(r: FightResult) {
    if (r.unlocks.isNotEmpty()) {
        RetroPanel(Modifier.fillMaxWidth(), border = Retro.Green) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("UNLOCKED!", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
                r.unlocks.forEach { Text(it, color = Retro.White, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    r.careerResult?.storyBeat?.let { beat ->
        RetroPanel(Modifier.fillMaxWidth(), border = Retro.Yellow) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(beat.title.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
                beat.lines.forEach { Text(it, color = Retro.White, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    if (r.trackingAffected) {
        Column(Modifier.fillMaxWidth().background(Retro.Panel).border(2.dp, Retro.Grey).padding(10.dp)) {
            Text(
                "Tracking paused ${r.stats.trackingPauses} time(s) during this fight. Paused time never counted against you; " +
                    "if it kept happening, try recalibrating or improving lighting/distance.",
                color = Retro.Grey, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Buttons(onContinue: () -> Unit, onRematch: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RetroButton("CONTINUE", onContinue, color = Retro.Green)
        if (onRematch != null) RetroButton("REMATCH", onRematch, color = Retro.Cyan)
    }
    Spacer(Modifier.width(1.dp))
}
