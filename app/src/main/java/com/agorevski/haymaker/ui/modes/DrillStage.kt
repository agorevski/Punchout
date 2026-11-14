package com.agorevski.haymaker.ui.modes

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.game.Cosmetics
import com.agorevski.haymaker.game.DrillDefinition
import com.agorevski.haymaker.game.DrillEvent
import com.agorevski.haymaker.game.DrillPrompt
import com.agorevski.haymaker.game.DrillResult
import com.agorevski.haymaker.game.DrillSession
import com.agorevski.haymaker.game.DrillSnapshot
import com.agorevski.haymaker.game.DrillType
import com.agorevski.haymaker.game.PlayerArchetypes
import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.game.Progression
import com.agorevski.haymaker.game.ProfileUpdate
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.PlayerPose
import com.agorevski.haymaker.tracking.TrackingHub
import com.agorevski.haymaker.tracking.instruction
import com.agorevski.haymaker.ui.art.AnimatedPlayer
import com.agorevski.haymaker.ui.components.BlinkingText
import com.agorevski.haymaker.ui.components.CameraSession
import com.agorevski.haymaker.ui.components.Meter
import com.agorevski.haymaker.ui.components.PixelArrow
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.SkeletonOverlay
import com.agorevski.haymaker.ui.components.StatLine
import com.agorevski.haymaker.ui.theme.Retro

/** Loads the active profile's in-fight look (falls back to the first archetype). */
fun lookOf(profile: PlayerProfile?): BoxerLook =
    profile?.let { runCatching { Cosmetics.lookFor(it) }.getOrNull() } ?: PlayerArchetypes.all.first().look

/**
 * Frame-driven loop: ticks [session] with real frame deltas and the latest motion (events drained
 * from TrackingHub, LOST when camera data is missing). Returns the latest snapshot as state.
 */
@Composable
fun rememberDrillLoop(session: DrillSession, onEvent: (DrillEvent) -> Unit): DrillSnapshot {
    var snap by remember(session) { mutableStateOf(session.snapshot()) }
    val handler by rememberUpdatedState(onEvent)
    LaunchedEffect(session) {
        val feed = MotionFeed()
        var last = withFrameNanos { it }
        var carry = 0L
        while (!session.isFinished) {
            val now = withFrameNanos { it }
            carry += (now - last).coerceIn(0L, 100_000_000L)
            last = now
            val dt = carry / 1_000_000L
            carry -= dt * 1_000_000L
            val events = session.tick(dt, feed.next())
            events.forEach(handler)
            snap = session.snapshot()
        }
        snap = session.snapshot()
    }
    return snap
}

/** Shared audio/haptic feedback for drill events. */
@Composable
fun rememberDrillFx(): (DrillEvent) -> Unit {
    val app = LocalContext.current.app
    return remember(app) {
        { e: DrillEvent ->
            when (e) {
                is DrillEvent.Success -> {
                    app.audio.playSfx(if (e.prompt is DrillPrompt.ThrowCombo) Sfx.COMBO_3 else if (e.prompt is DrillPrompt.Defend) Sfx.DODGE else Sfx.PUNCH_MEDIUM)
                    app.haptics.punchLanded(0.6f, e.feedback == "LIGHTNING!" || e.feedback == "PERFECT!")
                }
                is DrillEvent.Miss -> app.audio.playSfx(Sfx.WHIFF)
                is DrillEvent.PromptShown -> app.audio.playSfx(Sfx.TELEGRAPH, 0.6f)
                is DrillEvent.Paused -> { app.audio.playSfx(Sfx.TRACKING_LOST); app.haptics.warning() }
                DrillEvent.Resumed -> app.audio.playSfx(Sfx.TRACKING_OK)
                is DrillEvent.Finished -> app.audio.playSfx(Sfx.BELL_END)
            }
        }
    }
}

/** Dark gym backdrop with the live skeleton and a fairness pause overlay. */
@Composable
fun TrackedStage(paused: Boolean, modifier: Modifier = Modifier, pauseTitle: String = "PAUSED", content: @Composable () -> Unit) {
    val app = LocalContext.current.app
    val settings by app.settings.settings.collectAsState()
    val frame by TrackingHub.poseFrame.collectAsState()
    val motion by TrackingHub.motionUpdate.collectAsState()
    Box(
        modifier.clipToBounds().background(Brush.verticalGradient(listOf(Color(0xFF12122E), Color(0xFF1E1030), Color(0xFF0B0B1A))))
            .border(3.dp, if (paused) Retro.Red else Retro.PanelLight),
    ) {
        val f = frame
        if (f != null && settings.showSkeleton && f.hasPerson) {
            SkeletonOverlay(f.landmarks, f.imageWidth, f.imageHeight, Modifier.fillMaxSize(), showFrame = false)
        }
        content()
        if (paused) {
            Column(
                Modifier.fillMaxSize().background(Color(0xB0000000)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BlinkingText(pauseTitle, Retro.Red, MaterialTheme.typography.headlineMedium)
                Text("Tracking lost - nothing counts against you.", color = Retro.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                val issues = motion?.issues.orEmpty()
                val lines = if (f == null) listOf("Starting camera...") else if (issues.isEmpty()) listOf("STEP INTO VIEW - stand 6-10 ft from the phone") else issues.sortedBy { it.ordinal }.take(3).map { it.instruction() }
                lines.forEach { Text(it, color = Retro.Yellow, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
                Text("Resumes after 1 s of steady tracking", color = Retro.Grey, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Big call-out for a prompt: pixel player pose + arrow + text + response-window meter. */
@Composable
fun PromptCallout(visual: PromptVisual?, look: BoxerLook, progress: Float, modifier: Modifier = Modifier, spriteSize: Dp = 120.dp, fallback: String = "READY...") {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (visual == null) {
            Text(fallback, color = Retro.Grey, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            return@Column
        }
        Text(
            visual.callout, color = Retro.Yellow, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.displayLarge.copy(fontSize = if (visual.callout.length > 12) 20.sp else 30.sp, lineHeight = if (visual.callout.length > 12) 28.sp else 40.sp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val leftArrow = visual.arrow == PromptArrow.LEFT
            if (leftArrow) PixelArrow(visual.arrow, Modifier.size(spriteSize / 2))
            AnimatedPlayer(look, visual.pose, Modifier.size(spriteSize), fps = 6f)
            if (!leftArrow) PixelArrow(visual.arrow, Modifier.size(spriteSize / 2))
        }
        Meter(1f - progress, Modifier.widthIn(max = 320.dp), color = if (progress > 0.7f) Retro.Red else Retro.Yellow, height = 12.dp)
    }
}

private fun fmtTime(ms: Long): String { val s = (ms + 999) / 1000; return "%d:%02d".format(s / 60, s % 60) }

/**
 * Full drill runner: live stage, prompt, score/streak, end summary. Persists the result with
 * Progression.recordDrill when the drill runs to completion. [onExit] returns to the gym.
 */
@Composable
fun DrillRunner(drill: DrillDefinition, onExit: () -> Unit) {
    val app = LocalContext.current.app
    CameraSession()
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.TRAINING) }
    val profile = remember { app.gameProfiles.loadActive() }
    val look = remember(profile) { lookOf(profile) }
    var attempt by remember { mutableStateOf(0) }
    val session = remember(attempt) { DrillSession(drill, System.nanoTime()) }
    var outcome by remember(attempt) { mutableStateOf<Pair<DrillResult, ProfileUpdate?>?>(null) }
    val prevBest = remember(attempt) { profile?.training?.get(drill.id)?.bestScore ?: 0 }
    val fx = rememberDrillFx()
    val snap = rememberDrillLoop(session) { e ->
        fx(e)
        if (e is DrillEvent.Finished) {
            var pu: ProfileUpdate? = null
            app.gameProfiles.update { p -> Progression.recordDrill(p, e.result, System.currentTimeMillis()).also { pu = it }.profile }
            outcome = e.result to pu
            val u = pu
            if (u != null && (u.newAchievements.isNotEmpty() || u.newCosmetics.isNotEmpty())) app.audio.playSfx(Sfx.UNLOCK)
        }
    }
    val res = outcome
    if (res != null) {
        DrillSummary(drill, res.first, res.second, prevBest, onAgain = { attempt++ }, onExit = onExit)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val visual = snap.prompt?.let { PromptVisuals.of(it) }
        val stage = @Composable { m: Modifier ->
            TrackedStage(snap.paused, m) {
                Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (drill.type == DrillType.FREE) {
                        Text("FREE PRACTICE", color = Retro.Cyan, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        AnimatedPlayer(look, PlayerPose.GUARD_HIGH, Modifier.size(if (landscape) 110.dp else 150.dp))
                        Text("Throw anything!", color = Retro.Grey, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val comboTxt = (snap.prompt as? DrillPrompt.ThrowCombo)?.let { c -> "${snap.comboProgress}/${c.sequence.size}" }
                        PromptCallout(visual, look, snap.promptProgress, spriteSize = if (landscape) 150.dp else 190.dp)
                        if (comboTxt != null) Text("COMBO $comboTxt", color = Retro.Cyan, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    snap.feedback?.let {
                        val good = it.endsWith("!") || it.contains("+")
                        Text(it, color = if (good) Retro.Green else Retro.Red, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        val panel = @Composable { m: Modifier ->
            Column(m.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(drill.name.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                Meter(snap.timeLeftMs.toFloat() / drill.durationMs, color = Retro.Cyan, height = 10.dp)
                StatLine("TIME", fmtTime(snap.timeLeftMs))
                StatLine("SCORE", snap.score.toString())
                StatLine("STREAK", snap.streak.toString(), valueColor = if (snap.streak >= 3) Retro.Green else Retro.Yellow)
                StatLine("HIT / MISS", "${snap.hits} / ${snap.misses}")
                Spacer(Modifier.weight(1f))
                RetroButton("QUIT (NOT SAVED)", { session.stop(); onExit() }, Modifier.fillMaxWidth(), color = Retro.Grey)
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) { stage(Modifier.weight(1.5f).fillMaxHeight()); panel(Modifier.weight(1f).fillMaxHeight()) }
        else Column(Modifier.fillMaxSize()) { stage(Modifier.weight(1f).fillMaxWidth()); panel(Modifier.fillMaxWidth().height(250.dp)) }
    }
}

@Composable
private fun DrillSummary(drill: DrillDefinition, r: DrillResult, upd: ProfileUpdate?, prevBest: Int, onAgain: () -> Unit, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("DRILL COMPLETE", color = Retro.Green, style = MaterialTheme.typography.headlineMedium)
        Text(drill.name.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
        if (r.score > prevBest && r.score > 0) BlinkingText("NEW BEST!", Retro.Yellow, MaterialTheme.typography.titleLarge)
        RetroPanel(Modifier.widthIn(max = 520.dp).fillMaxWidth(), border = Retro.Yellow) {
            Column {
                StatLine("SCORE", r.score.toString())
                StatLine("HITS", r.hits.toString())
                StatLine("MISSES", r.misses.toString())
                StatLine("ACCURACY", "${(r.accuracy * 100).toInt()}%")
                StatLine("AVG REACTION", r.avgReactionMs?.let { "$it ms" } ?: "-")
                StatLine("BEST STREAK", r.bestStreak.toString())
                if (r.punchCounts.isNotEmpty()) StatLine("PUNCHES", r.punchCounts.entries.joinToString(" ") { "${it.key.take(3)}:${it.value}" }, valueColor = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
            }
        }
        UnlockList(upd)
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RetroButton("AGAIN", onAgain, Modifier.weight(1f), color = Retro.Green)
            RetroButton("GYM", onExit, Modifier.weight(1f), color = Retro.Cyan)
        }
    }
}

/** Achievement + cosmetic unlock list for summaries. */
@Composable
fun UnlockList(upd: ProfileUpdate?) {
    if (upd == null || (upd.newAchievements.isEmpty() && upd.newCosmetics.isEmpty())) return
    RetroPanel(Modifier.widthIn(max = 520.dp).fillMaxWidth(), border = Retro.Green) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("UNLOCKED!", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
            upd.newAchievements.forEach { Text("* ${it.name} - ${it.description}", color = Retro.White, style = MaterialTheme.typography.bodySmall) }
            upd.newCosmetics.forEach { Text("+ ${it.name} (${it.slot.name.replace('_', ' ').lowercase()})", color = Retro.Cyan, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/**
 * Interactive tutorial (guard -> jab -> cross -> hook -> uppercut -> duck -> slip) driven by
 * per-step DrillSessions so tracking loss pauses fairly. Calls [onComplete] when all steps are done.
 */
@Composable
fun TutorialRunner(onComplete: () -> Unit, onQuit: () -> Unit) {
    val app = LocalContext.current.app
    CameraSession()
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.TRAINING) }
    val look = remember { lookOf(app.gameProfiles.loadActive()) }
    val flow = remember { TutorialFlow() }
    var stepIdx by remember { mutableStateOf(0) }
    var reps by remember { mutableStateOf(0) }
    val step = flow.steps.getOrNull(stepIdx)
    if (step == null) {
        LaunchedEffect(Unit) { app.audio.playSfx(Sfx.KO_FANFARE); onComplete() }
        return
    }
    val session = remember(stepIdx) { DrillSession(Tutorial.drillFor(step), stepIdx.toLong()) }
    val fx = rememberDrillFx()
    val snap = rememberDrillLoop(session) { e ->
        fx(e)
        if (e is DrillEvent.Success) {
            val stepDone = flow.onSuccess()
            reps = flow.reps
            if (stepDone) { app.audio.playSfx(Sfx.STAR_EARNED); session.stop(); stepIdx = flow.stepIndex }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val stage = @Composable { m: Modifier ->
            TrackedStage(snap.paused, m) {
                Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PromptCallout(snap.prompt?.let { PromptVisuals.of(it) }, look, snap.promptProgress, spriteSize = if (landscape) 150.dp else 190.dp, fallback = "GET SET...")
                    Spacer(Modifier.weight(1f))
                    snap.feedback?.let { Text(it, color = if (it.endsWith("!")) Retro.Green else Retro.Red, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) }
                }
            }
        }
        val panel = @Composable { m: Modifier ->
            Column(m.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("TUTORIAL ${stepIdx + 1}/${flow.steps.size}", color = Retro.Cyan, style = MaterialTheme.typography.bodyMedium)
                Text(step.title, color = Retro.Yellow, style = MaterialTheme.typography.titleLarge)
                Text(step.coaching, color = Retro.White, style = MaterialTheme.typography.bodyMedium)
                Text("REPS ${reps.coerceAtMost(step.reps)} / ${step.reps}", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
                Meter(reps.toFloat() / step.reps, color = Retro.Green, height = 10.dp)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RetroButton("SKIP STEP", { session.stop(); flow.skipStep(); reps = 0; stepIdx = flow.stepIndex }, Modifier.weight(1f), color = Retro.Grey)
                    RetroButton("QUIT", { session.stop(); onQuit() }, Modifier.width(110.dp), color = Retro.Red)
                }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) { stage(Modifier.weight(1.5f).fillMaxHeight()); panel(Modifier.weight(1f).fillMaxHeight()) }
        else Column(Modifier.fillMaxSize()) { stage(Modifier.weight(1f).fillMaxWidth()); panel(Modifier.fillMaxWidth().height(270.dp)) }
    }
}

/** Is the live motion currently tracked (not LOST)? */
@Composable
fun rememberTracking(): Boolean {
    val m by TrackingHub.motionUpdate.collectAsState()
    return m?.tracking?.let { it != TrackingState.LOST } ?: false
}
