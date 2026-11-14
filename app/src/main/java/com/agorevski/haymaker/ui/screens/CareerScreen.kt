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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.game.Career
import com.agorevski.haymaker.game.GameMode
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.game.StoryBeat
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.ui.art.AnimatedOpponent
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.BlinkingText
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroDialog
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.StarRating
import com.agorevski.haymaker.ui.components.StatLine
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.components.rememberMenuFx
import com.agorevski.haymaker.ui.modes.CareerFightMeta
import com.agorevski.haymaker.ui.modes.CareerFlow
import com.agorevski.haymaker.ui.modes.CareerReturn
import com.agorevski.haymaker.ui.modes.FightOrigins
import com.agorevski.haymaker.ui.modes.Fights
import com.agorevski.haymaker.ui.modes.LadderSlot
import com.agorevski.haymaker.ui.modes.SlotState
import com.agorevski.haymaker.ui.modes.TutorialRunner
import com.agorevski.haymaker.ui.modes.difficultyEnum
import com.agorevski.haymaker.ui.modes.lookOf
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

private sealed interface CareerOverlay {
    data class Scout(val slot: LadderSlot) : CareerOverlay
    data class Story(val beat: StoryBeat) : CareerOverlay
    data class Returned(val ret: CareerReturn, val opponent: OpponentProfile, val flavor: String?) : CareerOverlay
    data object TutorialIntro : CareerOverlay
    data object TutorialDone : CareerOverlay
    data class NeedsCalibration(val opponent: OpponentProfile) : CareerOverlay
}

@Composable
fun CareerScreen(nav: Navigator, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val fx = rememberMenuFx()
    var profile by remember { mutableStateOf(app.gameProfiles.loadActive()) }
    val queue = remember { mutableStateOf<List<CareerOverlay>>(emptyList()) }
    var tutorialRunning by remember { mutableStateOf(false) }
    fun push(o: CareerOverlay) { queue.value = queue.value + o }
    fun pop() { queue.value = queue.value.drop(1) }
    fun save(p: PlayerProfile) { app.gameProfiles.save(p); profile = p }

    LaunchedEffect(Unit) {
        app.audio.playMusic(MusicTrack.CAREER_MAP)
        val p = profile ?: return@LaunchedEffect
        val result = Fights.consumeResult(FightOrigins.CAREER)
        val meta = result?.request?.meta?.let { CareerFightMeta.fromMap(it) }
        if (result != null && meta != null) {
            val ret = CareerFlow.interpretReturn(meta, p.career, result.outcome)
            val flavor = if (!result.outcome.playerWon) Career.rivalryLine(p.career, meta.opponentId) else null
            push(CareerOverlay.Returned(ret, result.request.config.opponent, flavor))
            ret.beat?.let { push(CareerOverlay.Story(it)) }
            if (ret.belt != null) app.audio.playSfx(Sfx.KO_FANFARE)
        }
        CareerFlow.pendingBeat(p.career)?.let { b ->
            push(CareerOverlay.Story(b))
        }
        if (!p.tutorialCompleted) push(CareerOverlay.TutorialIntro)
    }

    val p = profile
    if (p == null) {
        RetroScreen("CAREER", onBack) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Create a profile first.", color = Retro.White, style = MaterialTheme.typography.bodyLarge)
                RetroButton("PROFILES", { nav.navigate(Screen.Profiles) }, color = Retro.Cyan)
            }
        }
        return
    }

    if (tutorialRunning) {
        BackHandler { tutorialRunning = false }
        if (!ctx.hasCameraPermission()) { NeedPermission("TUTORIAL", { tutorialRunning = false }, { nav.navigate(Screen.Permission) }); return }
        RetroScreen("TUTORIAL", onBack = { tutorialRunning = false }) {
            TutorialRunner(onComplete = {
                save(p.copy(tutorialCompleted = true))
                tutorialRunning = false
                push(CareerOverlay.TutorialDone)
            }, onQuit = { tutorialRunning = false })
        }
        return
    }

    val settings = app.settings.settings.value
    val launch: (OpponentProfile) -> Unit = { opp ->
        fx.select()
        val cfg = Fights.config(opp, lookOf(p), settings, GameMode.CAREER, rounds = 3)
        Fights.launch(nav, cfg, FightOrigins.CAREER, CareerFightMeta.of(p.career, opp.id).toMap())
    }
    val tryLaunch: (OpponentProfile) -> Unit = { opp ->
        if (app.activeCalibration()?.calibrated != true) push(CareerOverlay.NeedsCalibration(opp)) else launch(opp)
    }

    val ladder = remember(p.career) { CareerFlow.ladder(p.career) }
    RetroScreen("CAREER", onBack) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val gridState = rememberLazyGridState()
            LaunchedEffect(ladder) {
                // Scroll to the league with the next challenger (header index = sum of previous leagues + 1 each).
                val focus = CareerFlow.focusLeague(p.career)
                val idx = ladder.take(focus).sumOf { it.slots.size + 1 } + if (landscape) 0 else 1
                if (focus > 0) gridState.scrollToItem(idx)
            }
            val header = @Composable { m: Modifier ->
                Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Portrait(lookOf(p), Modifier.size(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                            Text("RECORD ${CareerFlow.record(p.career)}", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                            val next = Career.nextOpponent(p.career)
                            Text(if (next != null) "NEXT: ${next.name}" else "UNDISPUTED CHAMPION!", color = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (p.career.belts.isNotEmpty()) {
                        Text("BELTS: " + p.career.belts.joinToString(" | "), color = Retro.Yellow, style = MaterialTheme.typography.bodySmall)
                    }
                    Career.nextOpponent(p.career)?.let { next ->
                        RetroButton(if ((p.career.lossesTo[next.id] ?: 0) > 0) "REMATCH: ${next.name.uppercase()}" else "NEXT FIGHT: ${next.name.uppercase()}",
                            { tryLaunch(next) }, Modifier.fillMaxWidth(), color = Retro.Red)
                    }
                }
            }
            val grid = @Composable { m: Modifier ->
                LazyVerticalGrid(
                    GridCells.Adaptive(if (landscape) 118.dp else 104.dp), m, state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!landscape) item(span = { GridItemSpan(maxLineSpan) }) { header(Modifier.fillMaxWidth().padding(bottom = 4.dp)) }
                    for (lv in ladder) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "league${lv.league.index}") {
                            Column(Modifier.fillMaxWidth().background(if (lv.reachable) Retro.PanelLight else Retro.Panel).padding(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${lv.league.index + 1}. ${lv.league.name.uppercase()}", color = if (lv.reachable) Retro.Yellow else Retro.Grey, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    if (lv.beltWon) Text("BELT WON", color = Retro.Green, style = MaterialTheme.typography.bodySmall)
                                    else if (!lv.reachable) Text("LOCKED", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${lv.league.beltName} - ${lv.league.description}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        items(lv.slots, key = { it.opponent.id }) { slot -> OpponentTile(slot) { fx.move(); push(CareerOverlay.Scout(slot)) } }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
                }
            }
            if (landscape) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                header(Modifier.width(280.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                grid(Modifier.weight(1f).fillMaxHeight())
            } else grid(Modifier.fillMaxSize().padding(horizontal = 12.dp))

            when (val o = queue.value.firstOrNull()) {
                null -> Unit
                is CareerOverlay.Scout -> ScoutingCard(o.slot, p, onDismiss = { pop() }, onFight = { pop(); tryLaunch(o.slot.opponent) })
                is CareerOverlay.Story -> StoryPanel(o.beat) {
                    if (o.beat.id !in p.career.seenStoryBeats) save(p.copy(career = Career.markSeen(p.career, o.beat)))
                    pop()
                }
                is CareerOverlay.Returned -> ReturnPanel(o) { pop() }
                CareerOverlay.TutorialIntro -> RetroDialog(null, border = Retro.Green) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("RUSTY'S BOOT CAMP", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
                        Text("\"Before I let you in a ring, show me you can throw a punch. And dodge one. Mostly the dodging.\"", color = Retro.White, style = MaterialTheme.typography.bodyMedium)
                        Text("A 2-minute guided tutorial: guard, jab, cross, hook, uppercut, duck, slip. Stand 6-10 ft from the phone.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        RetroButton("START TUTORIAL", { pop(); fx.select(); tutorialRunning = true }, Modifier.fillMaxWidth(), color = Retro.Green)
                        RetroButton("SKIP (I KNOW HOW TO BOX)", { pop(); save(p.copy(tutorialCompleted = true)) }, Modifier.fillMaxWidth(), color = Retro.Grey)
                    }
                }
                CareerOverlay.TutorialDone -> RetroDialog(null, border = Retro.Yellow) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BlinkingText("TUTORIAL COMPLETE!", Retro.Yellow, MaterialTheme.typography.titleMedium)
                        Text("\"Not bad. Not GOOD. But not bad.\" - Rusty", color = Retro.White, style = MaterialTheme.typography.bodyMedium)
                        val first = Career.nextOpponent(p.career)
                        if (first != null) RetroButton("FIRST FIGHT: ${first.name.uppercase()}", { pop(); tryLaunch(first) }, Modifier.fillMaxWidth(), color = Retro.Red)
                        RetroButton("BACK TO THE MAP", { pop() }, Modifier.fillMaxWidth(), color = Retro.Grey)
                    }
                }
                is CareerOverlay.NeedsCalibration -> RetroDialog({ pop() }, border = Retro.Cyan) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("CALIBRATION RECOMMENDED", color = Retro.Cyan, style = MaterialTheme.typography.titleMedium)
                        Text("This profile isn't calibrated. Recognition adapts to your reach and height after a 30-second calibration.", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                        RetroButton("CALIBRATE NOW", { pop(); nav.navigate(Screen.Calibration) }, Modifier.fillMaxWidth(), color = Retro.Cyan)
                        RetroButton("FIGHT ANYWAY", { pop(); launch(o.opponent) }, Modifier.fillMaxWidth(), color = Retro.Red)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpponentTile(slot: LadderSlot, onClick: () -> Unit) {
    val o = slot.opponent
    val (border, label, labelColor) = when (slot.state) {
        SlotState.DEFEATED -> Triple(Retro.Green, "DEFEATED", Retro.Green)
        SlotState.AVAILABLE -> Triple(Retro.Red, if (slot.losses > 0) "REMATCH" else "FIGHT!", Retro.Red)
        SlotState.LOCKED -> Triple(Retro.PanelLight, "LOCKED", Retro.Grey)
    }
    Column(
        Modifier.fillMaxWidth().background(Retro.Panel).border(3.dp, border).clickable(role = Role.Button, onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Portrait(o.look, Modifier.fillMaxSize(), locked = slot.state == SlotState.LOCKED)
            if (o.isBoss) Text("BELT", color = Retro.Yellow, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.TopEnd).background(Color(0xAA000000)).padding(2.dp))
            if (slot.state == SlotState.AVAILABLE) BlinkingText("!", Retro.Red, MaterialTheme.typography.titleLarge, Modifier.align(Alignment.TopStart).padding(2.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(if (slot.state == SlotState.LOCKED) "???" else o.name, color = Retro.White, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2)
        Text(label, color = labelColor, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ScoutingCard(slot: LadderSlot, p: PlayerProfile, onDismiss: () -> Unit, onFight: () -> Unit) {
    val o = slot.opponent
    val locked = slot.state == SlotState.LOCKED
    val taunt = remember(o.id) { o.taunts.randomOrNull() }
    RetroDialog(onDismiss, border = if (locked) Retro.Grey else Retro.Red, maxWidth = 760.dp) {
        BoxWithConstraints {
            val wide = maxWidth > 520.dp
            val art = @Composable { m: Modifier ->
                Box(m.background(Color(0xFF101028)).border(2.dp, Retro.PanelLight), contentAlignment = Alignment.BottomCenter) {
                    if (locked) Portrait(o.look, Modifier.fillMaxSize().padding(12.dp), locked = true)
                    else AnimatedOpponent(o.look, if (slot.state == SlotState.DEFEATED) OpponentPose.IDLE else OpponentPose.TAUNT, Modifier.fillMaxSize().padding(4.dp), fps = 4f)
                }
            }
            val info = @Composable { m: Modifier ->
                Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (locked) {
                        Text("??? - LOCKED", color = Retro.Grey, style = MaterialTheme.typography.titleMedium)
                        val next = Career.nextOpponent(p.career)
                        Text("Defeat ${next?.name ?: "the previous fighter"} to unlock.", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                        Text("League: ${com.agorevski.haymaker.game.OpponentRoster.leagues.getOrNull(o.league)?.name ?: "-"}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        StarRating(o.difficultyRating)
                    } else {
                        Text(o.name.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                        Text("\"${o.nickname}\"", color = Retro.Red, style = MaterialTheme.typography.bodyMedium)
                        Text("FROM ${o.hometown.uppercase()}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        StarRating(o.difficultyRating)
                        Text(o.bio, color = Retro.White, style = MaterialTheme.typography.bodySmall)
                        StatLine("STYLE", "", style = MaterialTheme.typography.bodySmall)
                        Text(o.style, color = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                        StatLine("SIGNATURE", o.signatureMove.uppercase(), valueColor = Retro.Red, style = MaterialTheme.typography.bodySmall)
                        Text("RUSTY'S TIP: ${o.vulnerabilityHint}", color = Retro.Green, style = MaterialTheme.typography.bodySmall)
                        taunt?.let { Text("\"$it\"", color = Retro.Yellow, style = MaterialTheme.typography.bodySmall) }
                        Career.rivalryLine(p.career, o.id)?.let { Text(it, color = Retro.Cyan, style = MaterialTheme.typography.bodySmall) }
                        val losses = slot.losses
                        if (losses > 0 || slot.state == SlotState.DEFEATED) Text(
                            (if (slot.state == SlotState.DEFEATED) "YOU WON THIS ONE" else "") + (if (losses > 0) "  LOSSES: $losses" else ""),
                            color = Retro.Grey, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!locked) RetroButton(if (slot.state == SlotState.DEFEATED) "REMATCH" else "FIGHT!", onFight, Modifier.weight(1f), color = Retro.Red)
                        RetroButton("BACK", onDismiss, Modifier.weight(1f), color = Retro.Grey)
                    }
                }
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                art(Modifier.width(200.dp).height(260.dp))
                info(Modifier.weight(1f))
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                art(Modifier.fillMaxWidth().height(200.dp))
                info(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun StoryPanel(beat: StoryBeat, onDone: () -> Unit) {
    var shown by remember(beat.id) { mutableStateOf(1) }
    val fx = rememberMenuFx()
    RetroDialog(null, border = Retro.Yellow) {
        Column(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { if (shown < beat.lines.size) { fx.move(); shown++ } },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(beat.title.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
            beat.lines.take(shown).forEach { Text(it, color = Retro.White, style = MaterialTheme.typography.bodyMedium) }
            if (shown < beat.lines.size) BlinkingText("TAP TO CONTINUE", Retro.Grey, MaterialTheme.typography.bodySmall)
            else RetroButton("CONTINUE", { fx.select(); onDone() }, Modifier.fillMaxWidth(), color = Retro.Green)
        }
    }
}

@Composable
private fun ReturnPanel(o: CareerOverlay.Returned, onDone: () -> Unit) {
    val r = o.ret
    RetroDialog(null, border = if (r.won) Retro.Green else Retro.Red) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp)) {
                AnimatedOpponent(o.opponent.look, if (r.won) OpponentPose.DEFEATED else OpponentPose.VICTORY, Modifier.fillMaxSize(), fps = 4f)
            }
            when {
                r.belt != null -> {
                    BlinkingText("CHAMPION!", Retro.Yellow, MaterialTheme.typography.headlineMedium)
                    Text("You won the ${r.belt}!", color = Retro.Yellow, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
                r.firstWin -> Text("VICTORY over ${o.opponent.name}!", color = Retro.Green, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                r.won -> Text("Rematch won!", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
                else -> Text("Back to the gym...", color = Retro.Red, style = MaterialTheme.typography.titleMedium)
            }
            if (r.careerCompleted && r.belt != null) Text("CAREER COMPLETE - UNDISPUTED!", color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium)
            r.newlyUnlocked.forEach { Text("NEW CHALLENGER: ${it.name.uppercase()}", color = Retro.Red, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
            if (!r.won) {
                Text("Tip: ${o.opponent.vulnerabilityHint}", color = Retro.Green, style = MaterialTheme.typography.bodySmall)
                o.flavor?.let { Text(it, color = Retro.Grey, style = MaterialTheme.typography.bodySmall) }
            }
            RetroButton("CONTINUE", onDone, Modifier.fillMaxWidth(), color = Retro.Green)
        }
    }
}
