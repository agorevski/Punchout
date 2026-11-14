package com.agorevski.haymaker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.ui.components.CameraSession
import com.agorevski.haymaker.ui.components.Meter
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroToggle
import com.agorevski.haymaker.ui.components.StatLine
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.components.rememberMenuFx
import com.agorevski.haymaker.ui.modes.MotionFeed
import com.agorevski.haymaker.ui.modes.PromptCallout
import com.agorevski.haymaker.ui.modes.PromptVisuals
import com.agorevski.haymaker.ui.modes.RecognitionScript
import com.agorevski.haymaker.ui.modes.RecognitionTestController
import com.agorevski.haymaker.ui.modes.RecognitionTestController.Phase
import com.agorevski.haymaker.ui.modes.SavedRecognitionReport
import com.agorevski.haymaker.ui.modes.TrackedStage
import com.agorevski.haymaker.ui.modes.lookOf
import com.agorevski.haymaker.ui.theme.Retro
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Movement recognition test mode (INSTRUCTIONS §7): prompted script -> accuracy/latency report. */
@Composable
fun RecognitionTestScreen(onBack: () -> Unit, onNeedPermission: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    if (!ctx.hasCameraPermission()) { NeedPermission("RECOGNITION TEST", onBack, onNeedPermission); return }
    var script by remember { mutableStateOf(RecognitionScript.QUICK) }
    var shuffle by remember { mutableStateOf(true) }
    var controller by remember { mutableStateOf<RecognitionTestController?>(null) }
    var report by remember { mutableStateOf<SavedRecognitionReport?>(null) }
    var history by remember { mutableStateOf(loadHistory(app)) }
    val fx = rememberMenuFx()
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.TRAINING) }

    val c = controller
    if (c != null) {
        BackHandler { controller = null }
        RetroScreen("RECOGNITION TEST", onBack = { controller = null }) {
            RecognitionRun(c, onFinished = { r ->
                val saved = SavedRecognitionReport.from(r, script.title, System.currentTimeMillis())
                app.profiles.activeProfile()?.let { p ->
                    val raw = app.profiles.readSectionRaw(p.id, SavedRecognitionReport.SECTION)
                    app.profiles.writeSectionRaw(p.id, SavedRecognitionReport.SECTION, SavedRecognitionReport.appendEncoded(raw, saved))
                }
                history = loadHistory(app)
                report = saved
                controller = null
                app.audio.playSfx(Sfx.BELL_END)
            })
        }
        return
    }
    val rep = report
    if (rep != null) {
        BackHandler { report = null }
        RetroScreen("TEST REPORT", onBack = { report = null }) { ReportView(rep, onDone = { report = null }) }
        return
    }
    RetroScreen("RECOGNITION TEST", onBack) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val setup = @Composable { m: Modifier ->
                Column(m.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Perform each move when it is called. Results show how accurately YOUR movements are recognized on THIS device.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                    for (s in RecognitionScript.entries) {
                        val sel = s == script
                        Column(
                            Modifier.fillMaxWidth().background(if (sel) Retro.PanelLight else Retro.Panel).border(3.dp, if (sel) Retro.Yellow else Retro.PanelLight)
                                .clickable(role = Role.RadioButton) { script = s; fx.move() }.padding(10.dp),
                        ) {
                            Text("${s.title}  (${s.total})", color = if (sel) Retro.Yellow else Retro.Cyan, style = MaterialTheme.typography.bodyLarge)
                            Text(s.description, color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    RetroToggle("SHUFFLE ORDER", shuffle, { shuffle = it })
                    RetroButton("START TEST", {
                        fx.select()
                        controller = RecognitionTestController(script.build(if (shuffle) System.nanoTime() else null))
                    }, Modifier.fillMaxWidth(), color = Retro.Green, subtitle = "~${script.total * 4 / 60 + 1} min. Stand 6-10 ft back, full body in view.")
                }
            }
            val hist = @Composable { m: Modifier ->
                Column(m.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("PAST RESULTS", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                    if (history.isEmpty()) Text("No tests yet.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                    history.forEach { h ->
                        Column(Modifier.fillMaxWidth().border(2.dp, Retro.PanelLight).clickable { report = h }.padding(8.dp)) {
                            Text("${(h.accuracy * 100).toInt()}%  ${h.script}", color = accColor(h.accuracy), style = MaterialTheme.typography.bodyMedium)
                            Text("${fmtDate(h.timestampMs)}  ok ${h.correct}/${h.expected}  FP ${h.falsePositives}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (landscape) Row(Modifier.fillMaxSize()) { setup(Modifier.weight(1.2f).fillMaxHeight()); hist(Modifier.weight(1f).fillMaxHeight()) }
            else Column(Modifier.fillMaxSize()) { setup(Modifier.weight(1.4f).fillMaxWidth()); hist(Modifier.weight(1f).fillMaxWidth()) }
        }
    }
}

private fun loadHistory(app: com.agorevski.haymaker.HaymakerApp): List<SavedRecognitionReport> =
    app.profiles.activeProfile()?.let { SavedRecognitionReport.decodeList(app.profiles.readSectionRaw(it.id, SavedRecognitionReport.SECTION)) } ?: emptyList()

private fun fmtDate(ms: Long) = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date(ms))
private fun accColor(a: Float) = when { a >= 0.9f -> Retro.Green; a >= 0.7f -> Retro.Yellow; else -> Retro.Red }

@Composable
private fun RecognitionRun(c: RecognitionTestController, onFinished: (com.agorevski.haymaker.motion.RecognitionReport) -> Unit) {
    val app = LocalContext.current.app
    CameraSession()
    val look = remember { lookOf(app.gameProfiles.loadActive()) }
    var frameTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(c) {
        val feed = MotionFeed()
        var lastPhase = c.phase
        var hitPlayed = false
        while (!c.isDone) {
            withFrameNanos { }
            c.tick(System.nanoTime(), feed.next())
            if (c.phase != lastPhase) {
                when (c.phase) {
                    Phase.PROMPT -> { app.audio.playSfx(Sfx.TELEGRAPH); hitPlayed = false }
                    Phase.PAUSED -> { app.audio.playSfx(Sfx.TRACKING_LOST); app.haptics.warning() }
                    Phase.COUNTDOWN -> app.audio.playSfx(Sfx.TRACKING_OK)
                    else -> Unit
                }
                lastPhase = c.phase
            }
            if (c.phase == Phase.PROMPT && c.currentHit && !hitPlayed) { hitPlayed = true; app.audio.playSfx(Sfx.PUNCH_LIGHT); app.haptics.tick() }
            frameTick++
        }
        onFinished(c.report())
    }
    val now = remember(frameTick) { System.nanoTime() }
    val paused = c.phase == Phase.PAUSED || c.phase == Phase.WAITING_TRACKING
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val stage = @Composable { m: Modifier ->
            TrackedStage(paused, m, pauseTitle = if (c.phase == Phase.WAITING_TRACKING) "STEP INTO VIEW" else "PAUSED") {
                Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    when (c.phase) {
                        Phase.COUNTDOWN -> {
                            Text("GET READY", color = Retro.Cyan, style = MaterialTheme.typography.titleLarge)
                            Text(c.countdownNumber(now).toString(), color = Retro.Yellow, style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 72.sp))
                        }
                        Phase.GET_READY -> {
                            Text("NEXT", color = Retro.Grey, style = MaterialTheme.typography.titleMedium)
                            Text(PromptVisuals.of(c.current!!.kind).callout.trimEnd('!'), color = Retro.Cyan, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Text("guard up, stay still...", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                        }
                        Phase.PROMPT -> {
                            PromptCallout(PromptVisuals.of(c.current!!.kind), look, c.phaseProgress(now), spriteSize = if (landscape) 150.dp else 190.dp)
                            Spacer(Modifier.height(8.dp))
                            val lbl = c.lastRecognizedLabel
                            if (lbl != null) Text(if (c.currentHit) "GOT IT!" else "saw: $lbl", color = if (c.currentHit) Retro.Green else Retro.Red, style = MaterialTheme.typography.titleMedium)
                        }
                        else -> Unit
                    }
                }
            }
        }
        val panel = @Composable { m: Modifier ->
            Column(m.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("MOVE ${(c.index + 1).coerceAtMost(c.script.size)} / ${c.script.size}", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                Meter(c.completed.toFloat() / c.script.size.coerceAtLeast(1), color = Retro.Cyan, height = 10.dp)
                Text("Windows interrupted by tracking loss are voided and repeated.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                RetroButton("FINISH NOW", { if (c.completed > 0) onFinished(c.report()) }, Modifier.fillMaxWidth(), color = Retro.Grey, enabled = c.completed > 0, subtitle = "Report on completed moves")
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) { stage(Modifier.weight(1.5f).fillMaxHeight()); panel(Modifier.weight(1f).fillMaxHeight()) }
        else Column(Modifier.fillMaxSize()) { stage(Modifier.weight(1f).fillMaxWidth()); panel(Modifier.fillMaxWidth().height(200.dp)) }
    }
}

@Composable
private fun ReportView(r: SavedRecognitionReport, onDone: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val summary = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${(r.accuracy * 100).toInt()}% CORRECT", color = accColor(r.accuracy), style = MaterialTheme.typography.headlineMedium)
                Text("${r.script} - ${fmtDate(r.timestampMs)}", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroPanel(Modifier.fillMaxWidth(), border = Retro.Yellow) {
                    Column {
                        StatLine("EXPECTED", r.expected.toString())
                        StatLine("CORRECT", r.correct.toString(), valueColor = Retro.Green)
                        StatLine("MISSED", r.missed.toString(), valueColor = if (r.missed > 0) Retro.Red else Retro.Green)
                        StatLine("MISCLASSIFIED", r.misclassified.toString(), valueColor = if (r.misclassified > 0) Retro.Red else Retro.Green)
                        StatLine("FALSE POSITIVES", r.falsePositives.toString(), valueColor = if (r.falsePositives > 0) Retro.Red else Retro.Green)
                        StatLine("PUNCH LATENCY MEAN", "%.0f ms".format(r.meanLatencyMs))
                        StatLine("PUNCH LATENCY P95", "%.0f ms".format(r.p95LatencyMs))
                    }
                }
                if (r.falsePositiveKinds.isNotEmpty()) {
                    Text("FALSE POSITIVES: " + r.falsePositiveKinds.entries.joinToString(", ") { "${it.key}:${it.value}" }, color = Retro.Red, style = MaterialTheme.typography.bodySmall)
                }
                Text("Latency = recognition delay after the punch peak (engine-reported). Saved to this profile.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroButton("DONE", onDone, Modifier.fillMaxWidth(), color = Retro.Green)
            }
        }
        val table = @Composable { m: Modifier ->
            Column(m.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("PER MOVEMENT", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                val st = MaterialTheme.typography.bodySmall
                Row(Modifier.fillMaxWidth().background(Retro.PanelLight).padding(4.dp)) {
                    Text("MOVE", color = Retro.Cyan, style = st, modifier = Modifier.weight(1.6f))
                    for (h in listOf("EXP", "OK", "MISS", "WRONG", "ACC")) Text(h, color = Retro.Cyan, style = st, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
                r.rows.forEachIndexed { i, row ->
                    Column(Modifier.fillMaxWidth().background(if (i % 2 == 0) Retro.Panel else Color.Transparent).padding(4.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(row.kind.replace('_', ' '), color = Retro.White, style = st, modifier = Modifier.weight(1.6f))
                            for (v in listOf(row.expected, row.correct, row.missed, row.misclassified)) Text(v.toString(), color = Retro.White, style = st, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            Text("${(row.accuracy * 100).toInt()}%", color = accColor(row.accuracy), style = st, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        }
                        val wrong = row.confusion.filterKeys { it != row.kind }
                        if (wrong.isNotEmpty()) Text("  -> " + wrong.entries.joinToString(" ") { "${it.key}:${it.value}" }, color = Retro.Grey, style = st)
                    }
                }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            summary(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
            table(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()))
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            summary(Modifier.fillMaxWidth())
            table(Modifier.fillMaxWidth())
        }
    }
}
