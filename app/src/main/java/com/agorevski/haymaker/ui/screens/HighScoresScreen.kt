package com.agorevski.haymaker.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.game.Achievements
import com.agorevski.haymaker.game.Drills
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroTabs
import com.agorevski.haymaker.ui.components.StatLine
import com.agorevski.haymaker.ui.theme.Retro
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ScoreTab(val title: String) { ARCADE("ARCADE"), LIFETIME("LIFETIME"), ACHIEVEMENTS("ACHIEVEMENTS"), TRAINING("TRAINING") }

@Composable
fun HighScoresScreen(onBack: () -> Unit) {
    val app = LocalContext.current.app
    val p = remember { app.gameProfiles.loadActive() }
    var tab by remember { mutableStateOf(ScoreTab.ARCADE) }
    RetroScreen("HIGH SCORES", onBack) {
        if (p == null) {
            Text("No active profile.", color = Retro.Grey, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)); return@RetroScreen
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = if (maxWidth > 700.dp) 2 else 1
            val small = MaterialTheme.typography.bodySmall
            LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(p.name, color = Retro.Grey, style = small)
                        Spacer(Modifier.height(4.dp))
                        RetroTabs(ScoreTab.entries.toList(), tab, { it.title }, { tab = it }, badge = {
                            if (it == ScoreTab.ACHIEVEMENTS) "${p.achievements.size}/${Achievements.all.size}" else null
                        })
                    }
                }
                when (tab) {
                    ScoreTab.ARCADE -> {
                        val a = p.arcade
                        item {
                            RetroPanel(Modifier.fillMaxWidth(), border = Retro.Yellow) {
                                Column {
                                    StatLine("BEST STREAK", "${a.bestStreak}")
                                    StatLine("BEST COMBO", "${a.bestCombo}")
                                    StatLine("MOST KOs IN A RUN", "${a.mostKnockouts}")
                                    StatLine("RUNS PLAYED", "${a.totalRuns}")
                                }
                            }
                        }
                        item {
                            Column(Modifier.fillMaxWidth().border(3.dp, Retro.Cyan).padding(8.dp)) {
                                Row(Modifier.fillMaxWidth().background(Retro.PanelLight).padding(4.dp)) {
                                    for ((h, w) in listOf("#" to 0.5f, "SCORE" to 1.6f, "WINS" to 0.8f, "KO" to 0.6f, "LEVEL" to 1.2f)) Text(h, color = Retro.Cyan, style = small, modifier = Modifier.weight(w))
                                }
                                if (a.highScores.isEmpty()) Text("No runs yet. Go play Arcade!", color = Retro.Grey, style = small, modifier = Modifier.padding(8.dp))
                                a.highScores.forEachIndexed { i, e ->
                                    val c = if (i == 0) Retro.Yellow else Retro.White
                                    Row(Modifier.fillMaxWidth().padding(4.dp)) {
                                        Text("${i + 1}", color = c, style = small, modifier = Modifier.weight(0.5f))
                                        Text("%,d".format(e.score), color = c, style = small, modifier = Modifier.weight(1.6f))
                                        Text("${e.wins}", color = c, style = small, modifier = Modifier.weight(0.8f))
                                        Text("${e.knockouts}", color = c, style = small, modifier = Modifier.weight(0.6f))
                                        Text(e.difficultyReached.name.take(6), color = c, style = small, modifier = Modifier.weight(1.2f))
                                    }
                                    if (e.timestampMs > 0) Text("   " + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(e.timestampMs)), color = Retro.Grey, style = small)
                                }
                            }
                        }
                    }
                    ScoreTab.LIFETIME -> {
                        val l = p.lifetime
                        val c = p.career
                        item {
                            RetroPanel(Modifier.fillMaxWidth(), border = Retro.Yellow) {
                                Column {
                                    Text("FIGHTS", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
                                    StatLine("FIGHTS", "${l.fights}")
                                    StatLine("W - L - D", "${l.wins} - ${l.losses} - ${l.draws}")
                                    StatLine("KNOCKOUTS", "${l.knockouts}")
                                    StatLine("KNOCKDOWNS SCORED", "${l.knockdownsScored}")
                                    StatLine("TIME IN RING", "${l.totalFightMs / 60000} min")
                                }
                            }
                        }
                        item {
                            RetroPanel(Modifier.fillMaxWidth(), border = Retro.Cyan) {
                                Column {
                                    Text("PUNCHES & DEFENSE", color = Retro.Cyan, style = MaterialTheme.typography.bodyMedium)
                                    StatLine("THROWN", "${l.punchesThrown}")
                                    StatLine("LANDED", "${l.punchesLanded}")
                                    StatLine("ACCURACY", if (l.punchesThrown > 0) "${l.punchesLanded * 100 / l.punchesThrown}%" else "-")
                                    StatLine("DODGED", "${l.attacksDodged}")
                                    StatLine("BLOCKED", "${l.attacksBlocked}")
                                    StatLine("BEST COMBO", "${l.bestCombo}")
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            RetroPanel(Modifier.fillMaxWidth(), border = Retro.Red) {
                                Column {
                                    Text("CAREER", color = Retro.Red, style = MaterialTheme.typography.bodyMedium)
                                    StatLine("RECORD", "${c.wins}-${c.losses}-${c.draws} (KO ${c.knockouts})")
                                    StatLine("OPPONENTS BEATEN", "${c.defeated.size}")
                                    StatLine("BELTS", if (c.belts.isEmpty()) "-" else "${c.belts.size}")
                                    c.belts.forEach { Text("  $it", color = Retro.Yellow, style = small) }
                                }
                            }
                        }
                    }
                    ScoreTab.ACHIEVEMENTS -> items(Achievements.all, key = { it.id }) { a ->
                        val got = a.id in p.achievements
                        Column(Modifier.fillMaxWidth().background(if (got) Retro.PanelLight else Retro.Panel).border(2.dp, if (got) Retro.Yellow else Retro.PanelLight).padding(8.dp)) {
                            Text((if (got) "* " else "- ") + a.name.uppercase(), color = if (got) Retro.Yellow else Retro.Grey, style = MaterialTheme.typography.bodyMedium)
                            Text(a.description, color = if (got) Retro.White else Retro.Grey, style = small)
                            if (!got) Text("LOCKED", color = Retro.Grey, style = small, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    ScoreTab.TRAINING -> items(Drills.all, key = { it.id }) { d ->
                        val r = p.training[d.id]
                        Column(Modifier.fillMaxWidth().border(2.dp, if (r != null && r.sessions > 0) Retro.Green else Retro.PanelLight).padding(8.dp)) {
                            Text(d.name.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
                            if (r == null || r.sessions == 0) Text("Not attempted", color = Retro.Grey, style = small)
                            else {
                                StatLine("BEST SCORE", "${r.bestScore}", style = small)
                                StatLine("BEST ACCURACY", "${(r.bestAccuracy * 100).toInt()}%", style = small)
                                StatLine("BEST REACTION", r.bestReactionMs?.let { "$it ms" } ?: "-", style = small)
                                StatLine("SESSIONS", "${r.sessions}", style = small)
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
