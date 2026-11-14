package com.agorevski.haymaker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.game.ProfileUpdate
import com.agorevski.haymaker.game.Progression
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.ui.art.AnimatedOpponent
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.BlinkingText
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroTabs
import com.agorevski.haymaker.ui.components.StarRating
import com.agorevski.haymaker.ui.components.StatLine
import com.agorevski.haymaker.ui.components.rememberMenuFx
import com.agorevski.haymaker.ui.modes.ArcadeFlow
import com.agorevski.haymaker.ui.modes.ArcadeSession
import com.agorevski.haymaker.ui.modes.FightOrigins
import com.agorevski.haymaker.ui.modes.Fights
import com.agorevski.haymaker.ui.modes.UnlockList
import com.agorevski.haymaker.ui.modes.blurb
import com.agorevski.haymaker.ui.modes.difficultyEnum
import com.agorevski.haymaker.ui.modes.lookOf
import com.agorevski.haymaker.ui.modes.roundLengthMs
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

private fun fmtScore(n: Long) = "%,d".format(n)

@Composable
fun ArcadeScreen(nav: Navigator, onBack: () -> Unit) {
    val app = LocalContext.current.app
    val fx = rememberMenuFx()
    var version by remember { mutableIntStateOf(0) }
    var unlocks by remember { mutableStateOf<ProfileUpdate?>(null) }
    var profile by remember { mutableStateOf(app.gameProfiles.loadActive()) }
    val bump = { version++ }

    LaunchedEffect(Unit) {
        app.audio.playMusic(MusicTrack.MENU)
        val flow = ArcadeSession.flow
        if (flow != null && flow.phase == ArcadeFlow.Phase.AWAITING_RESULT) {
            val r = Fights.consumeResult(FightOrigins.ARCADE)
            if (r != null && r.request.meta["runId"] == flow.id) {
                val st = flow.applyResult(r.outcome, r.stats)
                app.audio.playSfx(if (st.won) Sfx.CROWD_CHEER else Sfx.BELL_END)
            } else flow.cancelPending()
        }
        bump()
    }

    // Persist a finished run exactly once.
    LaunchedEffect(version) {
        val flow = ArcadeSession.flow ?: return@LaunchedEffect
        if (flow.shouldRecord) {
            val before = profile?.arcade
            var pu: ProfileUpdate? = null
            val updated = app.gameProfiles.update { p -> Progression.recordArcadeRun(p, flow.summary(), System.currentTimeMillis()).also { pu = it }.profile }
            if (before != null) flow.markRecorded(before) else flow.markRecorded(com.agorevski.haymaker.game.ArcadeRecords())
            profile = updated ?: profile
            unlocks = pu
            if (flow.newBest || flow.madeTable) app.audio.playSfx(Sfx.KO_FANFARE)
            bump()
        }
    }

    val flow = ArcadeSession.flow
    RetroScreen("ARCADE", onBack) {
        // ArcadeFlow is a plain mutable object: with strong skipping, children taking the same instance would be
        // skipped and show stale stage/score. Keying on [version] (read here, inside the content scope) forces a refresh.
        key(version) { when {
            flow == null || (flow.phase == ArcadeFlow.Phase.SUMMARY && flow.run.stage == 0) -> StartPanel(profile) { d ->
                fx.select(); ArcadeSession.flow = ArcadeFlow(System.currentTimeMillis(), d); unlocks = null; bump()
            }
            flow.phase == ArcadeFlow.Phase.SUMMARY -> SummaryPanel(flow, unlocks, profile,
                onNew = { fx.select(); ArcadeSession.flow = null; unlocks = null; bump() },
                onMenu = { ArcadeSession.flow = null; onBack() },
                onScores = { nav.navigate(Screen.HighScores) })
            else -> BetweenFights(flow,
                onFight = {
                    val s = app.settings.settings.value
                    val cfg = flow.launchNext(lookOf(profile), s.roundLengthMs().coerceAtMost(90_000))
                    fx.select()
                    Fights.launch(nav, cfg, FightOrigins.ARCADE, mapOf("runId" to flow.id, "stage" to flow.stage.toString()))
                },
                onForfeit = { flow.forfeit(); bump() })
        } }
    }
}

@Composable
private fun StartPanel(profile: PlayerProfile?, onStart: (Difficulty) -> Unit) {
    val app = LocalContext.current.app
    var diff by remember { mutableStateOf(app.settings.settings.value.difficultyEnum()) }
    val rec = profile?.arcade
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val intro = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENDLESS GAUNTLET", color = Retro.Red, style = MaterialTheme.typography.headlineMedium)
                Text("Fight until you lose. Difficulty climbs every 4 wins, tougher leagues join the rotation, and every consecutive win raises your score multiplier (+10% each, up to x3).", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                Text("STARTING DIFFICULTY", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
                RetroTabs(Difficulty.entries.toList(), diff, { it.name }, { diff = it }, color = Retro.Cyan)
                Text(diff.blurb, color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroButton("START RUN", { onStart(diff) }, Modifier.fillMaxWidth(), color = Retro.Green, subtitle = "2 rounds per fight. First non-win ends the run.")
            }
        }
        val records = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("YOUR RECORDS", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                StatLine("HIGH SCORE", fmtScore(rec?.bestScore ?: 0))
                StatLine("BEST STREAK", "${rec?.bestStreak ?: 0}")
                StatLine("BEST COMBO", "${rec?.bestCombo ?: 0}")
                StatLine("MOST KOs", "${rec?.mostKnockouts ?: 0}")
                StatLine("RUNS", "${rec?.totalRuns ?: 0}")
                rec?.highScores?.take(3)?.forEachIndexed { i, e ->
                    StatLine("${i + 1}. ${e.difficultyReached.name}", fmtScore(e.score), valueColor = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            intro(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()))
            records(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            intro(Modifier.fillMaxWidth()); records(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ScoreHud(flow: ArcadeFlow, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(Color.Black).border(2.dp, Retro.Yellow).padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Column { Text("SCORE", color = Retro.Grey, style = MaterialTheme.typography.bodySmall); Text(fmtScore(flow.run.score), color = Retro.Yellow, style = MaterialTheme.typography.titleMedium) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("STREAK", color = Retro.Grey, style = MaterialTheme.typography.bodySmall); Text("${flow.run.streak}", color = Retro.Green, style = MaterialTheme.typography.titleMedium) }
        Column(horizontalAlignment = Alignment.End) { Text("BEST COMBO", color = Retro.Grey, style = MaterialTheme.typography.bodySmall); Text("${flow.run.bestCombo}", color = Retro.Cyan, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun BetweenFights(flow: ArcadeFlow, onFight: () -> Unit, onForfeit: () -> Unit) {
    val opp = flow.nextOpponent ?: return
    var confirmQuit by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val card = @Composable { m: Modifier ->
            Box(m.background(Color(0xFF101028)).border(3.dp, Retro.Red)) {
                AnimatedOpponent(opp.look, OpponentPose.IDLE, Modifier.fillMaxSize().padding(8.dp), fps = 5f)
                Text("STAGE ${flow.stage + 1}", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
            }
        }
        val info = @Composable { m: Modifier ->
            Column(m.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScoreHud(flow)
                flow.lastStage?.let { st ->
                    if (st.won) BlinkingText("+${fmtScore(st.points)} POINTS!", Retro.Green, MaterialTheme.typography.titleMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Portrait(opp.look, Modifier.size(48.dp))
                    Column {
                        Text("NEXT: ${opp.name.uppercase()}", color = Retro.Red, style = MaterialTheme.typography.bodyLarge)
                        Text("\"${opp.nickname}\"", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                    }
                }
                StarRating(opp.difficultyRating)
                StatLine("DIFFICULTY", flow.nextDifficulty.name, valueColor = Retro.Cyan)
                StatLine("WIN MULTIPLIER", "x%.1f".format(flow.nextMultiplier), valueColor = Retro.Green)
                Text("TIP: ${opp.vulnerabilityHint}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroButton("FIGHT!", onFight, Modifier.fillMaxWidth(), color = Retro.Red)
                if (!confirmQuit) RetroButton("END RUN", { confirmQuit = true }, Modifier.fillMaxWidth(), color = Retro.Grey)
                else RetroButton("SURE? END & SAVE SCORE", onForfeit, Modifier.fillMaxWidth(), color = Retro.Red)
            }
        }
        if (landscape) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            card(Modifier.weight(0.8f).fillMaxHeight())
            info(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()))
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
            card(Modifier.fillMaxWidth().height(240.dp))
            info(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SummaryPanel(flow: ArcadeFlow, unlocks: ProfileUpdate?, profile: PlayerProfile?, onNew: () -> Unit, onMenu: () -> Unit, onScores: () -> Unit) {
    val s = flow.summary()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val main = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("RUN OVER", color = Retro.Red, style = MaterialTheme.typography.headlineMedium)
                if (flow.newBest) BlinkingText("NEW HIGH SCORE!", Retro.Yellow, MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                else if (flow.madeTable) BlinkingText("TOP 10 SCORE!", Retro.Cyan, MaterialTheme.typography.titleMedium)
                Text(fmtScore(s.score), color = Retro.Yellow, style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, lineHeight = 44.sp))
                RetroPanel(Modifier.widthIn(max = 520.dp).fillMaxWidth(), border = Retro.Yellow) {
                    Column {
                        StatLine("WINS IN A ROW", s.wins.toString())
                        StatLine("KNOCKOUTS", s.knockouts.toString())
                        StatLine("BEST COMBO", s.bestCombo.toString())
                        StatLine("DIFFICULTY REACHED", s.difficultyReached.name)
                        StatLine("ALL-TIME BEST", fmtScore(profile?.arcade?.bestScore ?: s.score), valueColor = Retro.Cyan)
                    }
                }
                UnlockList(unlocks)
                Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RetroButton("NEW RUN", onNew, Modifier.weight(1f), color = Retro.Green)
                    RetroButton("SCORES", onScores, Modifier.weight(1f), color = Retro.Cyan)
                }
                RetroButton("MAIN MENU", onMenu, Modifier.widthIn(max = 520.dp).fillMaxWidth(), color = Retro.Grey)
            }
        }
        val log = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("FIGHT LOG", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                flow.log.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Portrait(l.opponent.look, Modifier.size(32.dp))
                        Text("${l.stage + 1}. ${l.opponent.name}", color = Retro.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(if (l.outcome.playerWon) "+${fmtScore(l.points)}" else l.outcome.name.replace('_', ' ').replace("OPPONENT", "LOST"),
                            color = if (l.outcome.playerWon) Retro.Green else Retro.Red, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (flow.log.isEmpty()) Text("No fights.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            main(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()))
            log(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            main(Modifier.fillMaxWidth()); log(Modifier.fillMaxWidth())
        }
    }
}
