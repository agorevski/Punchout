package com.agorevski.haymaker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.fight.FightResult
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.DrillDefinition
import com.agorevski.haymaker.game.DrillType
import com.agorevski.haymaker.game.Drills
import com.agorevski.haymaker.game.GameMode
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroDialog
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroTabs
import com.agorevski.haymaker.ui.components.StarRating
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.components.rememberMenuFx
import com.agorevski.haymaker.ui.modes.DrillRunner
import com.agorevski.haymaker.ui.modes.FightOrigins
import com.agorevski.haymaker.ui.modes.Fights
import com.agorevski.haymaker.ui.modes.TutorialRunner
import com.agorevski.haymaker.ui.modes.difficultyEnum
import com.agorevski.haymaker.ui.modes.lookOf
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

private val DrillType.title: String get() = when (this) {
    DrillType.PUNCH -> "PUNCH DRILLS"
    DrillType.DEFENSE -> "DEFENSE DRILLS"
    DrillType.COMBO -> "COMBINATIONS"
    DrillType.REACTION -> "REACTION TRAINING"
    DrillType.TIMING -> "TIMING PRACTICE"
    DrillType.FREE -> "FREE PRACTICE"
}

private val DrillType.color get() = when (this) {
    DrillType.PUNCH -> Retro.Red
    DrillType.DEFENSE -> Retro.Cyan
    DrillType.COMBO -> Retro.Yellow
    DrillType.REACTION -> Retro.Green
    DrillType.TIMING -> Retro.Yellow
    DrillType.FREE -> Retro.Grey
}

/** Training gym hub: drills, sparring (no career impact), recognition test, diagnostics, tutorial replay. */
@Composable
fun TrainingScreen(nav: Navigator, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val fx = rememberMenuFx()
    var running by remember { mutableStateOf<DrillDefinition?>(null) }
    var tutorial by remember { mutableStateOf(false) }
    var sparring by remember { mutableStateOf(false) }
    var lastSpar by remember { mutableStateOf<FightResult?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { lastSpar = Fights.consumeResult(FightOrigins.TRAINING) }

    val drill = running
    if (drill != null || tutorial) {
        if (!ctx.hasCameraPermission()) { NeedPermission("TRAINING", { running = null; tutorial = false }, { nav.navigate(Screen.Permission) }); return }
        BackHandler { running = null; tutorial = false; refresh++ }
        RetroScreen(if (tutorial) "TUTORIAL" else "TRAINING", onBack = { running = null; tutorial = false; refresh++ }) {
            if (tutorial) TutorialRunner(onComplete = {
                app.gameProfiles.update { it.copy(tutorialCompleted = true) }
                tutorial = false
            }, onQuit = { tutorial = false })
            else DrillRunner(drill!!, onExit = { running = null; refresh++ })
        }
        return
    }
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.MENU) }
    val profile = remember(refresh) { app.gameProfiles.loadActive() }
    RetroScreen("TRAINING GYM", onBack) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = if (maxWidth > 700.dp) 3 else if (maxWidth > 440.dp) 2 else 1
            LazyVerticalGrid(
                GridCells.Fixed(cols), Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                lastSpar?.let { r ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "SPARRING vs ${r.request.config.opponent.name}: ${if (r.outcome.playerWon) "WIN" else r.outcome.name.replace('_', ' ')} (no career impact)",
                            color = if (r.outcome.playerWon) Retro.Green else Retro.Grey, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Text("TOOLS", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp)) }
                item { RetroButton("SPARRING", { fx.select(); sparring = true }, Modifier.fillMaxWidth(), color = Retro.Red, subtitle = "Fight any unlocked boxer. No career impact.") }
                item { RetroButton("RECOGNITION TEST", { fx.select(); nav.navigate(Screen.RecognitionTest) }, Modifier.fillMaxWidth(), color = Retro.Cyan, subtitle = "Measure how well moves are recognized") }
                item { RetroButton("TRACKING DIAGNOSTICS", { fx.select(); nav.navigate(Screen.Diagnostics) }, Modifier.fillMaxWidth(), color = Retro.Grey, subtitle = "Skeleton, FPS, latency") }
                item { RetroButton("TUTORIAL", { fx.select(); tutorial = true }, Modifier.fillMaxWidth(), color = Retro.Green, subtitle = if (profile?.tutorialCompleted == true) "Replay the basics" else "Learn the moves (recommended)") }
                for (type in DrillType.entries) {
                    val list = Drills.all.filter { it.type == type }
                    if (list.isEmpty()) continue
                    item(span = { GridItemSpan(maxLineSpan) }) { Text(type.title, color = type.color, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp)) }
                    items(list, key = { it.id }) { d ->
                        val rec = profile?.training?.get(d.id)
                        val sub = d.description + "\n" + "${d.durationMs / 1000}s" +
                            (rec?.takeIf { it.sessions > 0 }?.let { "  BEST ${it.bestScore}  ${(it.bestAccuracy * 100).toInt()}%  x${it.sessions}" } ?: "  NEW")
                        RetroButton(d.name.uppercase(), { fx.select(); running = d }, Modifier.fillMaxWidth(), color = type.color, subtitle = sub)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
            }
            if (sparring) {
                SparringPicker(
                    unlocked = profile?.unlockedOpponents ?: listOfNotNull(com.agorevski.haymaker.game.Game.roster.firstOrNull()),
                    defaultDifficulty = app.settings.settings.value.difficultyEnum(),
                    onDismiss = { sparring = false },
                    onFight = { opp, diff ->
                        sparring = false
                        val cfg = Fights.config(opp, lookOf(profile), app.settings.settings.value, GameMode.TRAINING, rounds = 2, difficulty = diff)
                        Fights.launch(nav, cfg, FightOrigins.TRAINING, mapOf("sparring" to "true"))
                    },
                )
            }
        }
    }
}

@Composable
private fun SparringPicker(unlocked: List<OpponentProfile>, defaultDifficulty: Difficulty, onDismiss: () -> Unit, onFight: (OpponentProfile, Difficulty) -> Unit) {
    var diff by remember { mutableStateOf(defaultDifficulty) }
    var sel by remember { mutableStateOf(unlocked.lastOrNull()) }
    RetroDialog(onDismiss, border = Retro.Red) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SPARRING PARTNER", color = Retro.Red, style = MaterialTheme.typography.titleMedium)
            Text("Practice fight. Career record is untouched.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
            RetroTabs(Difficulty.entries.toList(), diff, { it.name }, { diff = it }, color = Retro.Cyan)
            for (o in unlocked) {
                val s = o == sel
                Row(
                    Modifier.fillMaxWidth().background(if (s) Retro.PanelLight else Retro.Panel).border(2.dp, if (s) Retro.Yellow else Retro.PanelLight)
                        .clickable(role = Role.RadioButton) { sel = o }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Portrait(o.look, Modifier.size(44.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.name, color = if (s) Retro.Yellow else Retro.White, style = MaterialTheme.typography.bodyMedium)
                        StarRating(o.difficultyRating, starSize = 10.dp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RetroButton("FIGHT!", { sel?.let { onFight(it, diff) } }, Modifier.weight(1f), color = Retro.Green, enabled = sel != null)
                RetroButton("CANCEL", onDismiss, Modifier.weight(1f), color = Retro.Grey)
            }
        }
    }
}
