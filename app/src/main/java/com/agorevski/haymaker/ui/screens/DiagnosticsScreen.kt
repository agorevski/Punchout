package com.agorevski.haymaker.ui.screens

import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.agorevski.haymaker.app
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.platform.DeviceStatsSnapshot
import com.agorevski.haymaker.render.RenderMetrics
import com.agorevski.haymaker.tracking.CameraStatus
import com.agorevski.haymaker.tracking.PoseMath
import com.agorevski.haymaker.tracking.TrackingHub
import com.agorevski.haymaker.ui.components.CameraSession
import com.agorevski.haymaker.ui.components.SkeletonOverlay
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.theme.Retro
import kotlinx.coroutines.delay

private val LANDMARK_NAMES = listOf(
    "NOSE", "L_EYE_IN", "L_EYE", "L_EYE_OUT", "R_EYE_IN", "R_EYE", "R_EYE_OUT", "L_EAR", "R_EAR", "MOUTH_L", "MOUTH_R",
    "L_SHOULDER", "R_SHOULDER", "L_ELBOW", "R_ELBOW", "L_WRIST", "R_WRIST", "L_PINKY", "R_PINKY", "L_INDEX", "R_INDEX",
    "L_THUMB", "R_THUMB", "L_HIP", "R_HIP", "L_KNEE", "R_KNEE", "L_ANKLE", "R_ANKLE", "L_HEEL", "R_HEEL", "L_FOOT", "R_FOOT",
)

fun CombatEvent.describe(): String = when (this) {
    is CombatEvent.Punch -> "PUNCH ${hand.name[0]} ${type} ${target} spd=%.2f ext=%.2f rot=%.2f tech=%.2f conf=%.2f lat=%.0fms".format(speed, extension, rotation, technique, confidence, latencyMs)
    is CombatEvent.DefenseStarted -> "DEFENSE+ $type conf=%.2f".format(confidence)
    is CombatEvent.DefenseEnded -> "DEFENSE- $type"
    is CombatEvent.Footwork -> "STEP $type %.2f".format(amount)
    is CombatEvent.Combo -> "COMBO x$count ${sequence.joinToString("-")}"
    is CombatEvent.TrackingChanged -> "TRACKING $state ${issues.joinToString(",")}"
}

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, onNeedPermission: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    if (!ctx.hasCameraPermission()) {
        NeedPermission("DIAGNOSTICS", onBack, onNeedPermission); return
    }
    var showPreview by rememberSaveable { mutableStateOf(false) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    CameraSession(if (showPreview) previewView else null)

    val frame by TrackingHub.poseFrame.collectAsState()
    val motion by TrackingHub.motionUpdate.collectAsState()
    val metrics by TrackingHub.metrics.collectAsState()
    val camStatus by TrackingHub.status.collectAsState()
    val log by TrackingHub.eventLog.collectAsState()
    val fightRender by RenderMetrics.stats.collectAsState()

    var renderFps by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var frames = 0; var start = 0L
        while (true) {
            withFrameNanos { t ->
                if (start == 0L) start = t
                frames++
                if (t - start >= 1_000_000_000L) { renderFps = frames * 1e9f / (t - start); frames = 0; start = t }
            }
        }
    }
    var device by remember { mutableStateOf<DeviceStatsSnapshot?>(null) }
    LaunchedEffect(Unit) { while (true) { device = app.deviceStats.sample(); delay(1000) } }

    RetroScreen("DIAGNOSTICS", onBack, actions = {
        Text(
            if (showPreview) "[CAM ON]" else "[CAM OFF]", color = Retro.Cyan, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.clickable { showPreview = !showPreview }.padding(8.dp),
        )
    }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val viz = @Composable { m: Modifier ->
                Box(m.background(Color.Black)) {
                    if (showPreview) AndroidView({ previewView }, Modifier.fillMaxSize())
                    val f = frame
                    val lms = motion?.smoothed?.takeIf { it.size >= PoseIndex.COUNT } ?: f?.landmarks.orEmpty()
                    SkeletonOverlay(lms, f?.imageWidth ?: 3, f?.imageHeight ?: 4, Modifier.fillMaxSize())
                    val state = motion?.tracking
                    val label = when {
                        camStatus is CameraStatus.Error -> (camStatus as CameraStatus.Error).message
                        f == null -> "STARTING..."
                        !f.hasPerson -> "NO PERSON"
                        else -> state?.name ?: "PERSON (raw)"
                    }
                    Text(
                        label, color = when (state) { TrackingState.GOOD -> Retro.Green; TrackingState.DEGRADED -> Retro.Yellow; else -> if (f?.hasPerson == true) Retro.Cyan else Retro.Red },
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    )
                }
            }
            val info = @Composable { m: Modifier ->
                LazyColumn(m.padding(horizontal = 10.dp)) {
                    section("PERFORMANCE")
                    kv("Camera FPS", "%.1f".format(metrics.cameraFps))
                    kv("Inference FPS", "%.1f".format(metrics.inferenceFps))
                    kv("UI render FPS", "%.0f".format(renderFps))
                    kv("Inference ms", "%.1f".format(metrics.inferenceMs))
                    kv("Motion ms", "%.2f".format(metrics.motionMs))
                    kv("Camera latency ms", "%.1f".format(metrics.cameraLatencyMs))
                    kv("End-to-end ms", "%.1f".format(metrics.endToEndMs))
                    kv("Dropped (busy/gap)", "${metrics.droppedFrames} (${metrics.busyDrops}/${metrics.cameraGapDrops})")
                    kv("Frames cam/inferred", "${metrics.framesAnalyzed}/${metrics.framesInferred}")
                    kv("Interruptions", "${metrics.trackingInterruptions}")
                    kv("Model/delegate", "${metrics.model}/${metrics.delegate}")
                    kv("Analysis size", metrics.analysisSize)
                    kv("Mean luma", "%.0f".format(metrics.meanLuma))
                    section(if (fightRender.running) "FIGHT RENDER (live)" else "FIGHT RENDER (last fight)")
                    if (fightRender.totalFrames == 0L) kv("-", "no fight rendered yet")
                    else {
                        kv("Render FPS", "%.1f".format(fightRender.fps))
                        kv("Frame interval p50/p95", "%.1f / %.1f ms".format(fightRender.intervalP50Ms, fightRender.intervalP95Ms))
                        kv("Frame work mean/p95", "%.2f / %.2f ms".format(fightRender.frameMs, fightRender.workP95Ms))
                        kv("Worst interval", "%.1f ms".format(fightRender.worstIntervalMs))
                        kv("Quality / buffer", "${fightRender.quality} / ${fightRender.logical}")
                        kv("Frames / targets", "${fightRender.totalFrames} / ${fightRender.targets}")
                    }
                    section("DEVICE")
                    device?.let { d ->
                        kv("Thermal", d.thermalStatus + if (!d.thermalHeadroom.isNaN()) " (headroom %.2f)".format(d.thermalHeadroom) else "")
                        kv("Java heap", "%.0f / %.0f MB".format(d.javaHeapUsedMb, d.javaHeapMaxMb))
                        kv("Native heap", "%.0f MB".format(d.nativeHeapMb))
                        kv("System avail", "%.0f MB%s".format(d.systemAvailMb, if (d.lowMemory) " LOW!" else ""))
                    }
                    section("MOTION")
                    kv("Engine", metrics.motionStatus)
                    motion?.let { mu ->
                        kv("Tracking", mu.tracking.name)
                        kv("Defense", mu.defense.name)
                        kv("Issues", mu.issues.joinToString(",").ifEmpty { "-" })
                    }
                    val lastPunch = log.firstNotNullOfOrNull { it.event as? CombatEvent.Punch }
                    kv("Last punch speed", lastPunch?.let { "%.2f".format(it.speed) } ?: "-")
                    kv("Last confidence", lastPunch?.let { "%.2f".format(it.confidence) } ?: "-")
                    section("JOINT ANGLES")
                    val f = frame
                    val debug = motion?.debug.orEmpty()
                    val angles = f?.let { PoseMath.jointAngles(it.landmarks, it.imageWidth.toFloat() / it.imageHeight.coerceAtLeast(1)) }.orEmpty()
                    if (angles.isEmpty()) kv("-", "no person")
                    // Prefer the engine's (smoothed) value when it reports the same key.
                    angles.forEach { (k, v) -> val e = debug[k] ?: v; kv(k, if (e.isNaN()) "-" else "%.1f".format(e)) }
                    if (debug.isNotEmpty()) {
                        section("MOTION DEBUG")
                        debug.filterKeys { it !in angles }.toSortedMap().forEach { (k, v) -> kv(k, if (v.isNaN()) "-" else "%.3f".format(v)) }
                    }
                    section("EVENTS (newest first)")
                    if (log.isEmpty()) kv("-", "none yet")
                    items(log.take(30)) { e ->
                        Text(e.event.describe(), color = Retro.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    section("LANDMARKS  x  y  z  vis  pres")
                    val lms = f?.landmarks.orEmpty()
                    if (lms.isEmpty()) kv("-", "no landmarks")
                    items(lms.indices.toList()) { i ->
                        val l = lms[i]
                        Text(
                            "%-10s %.2f %.2f %+.2f %.2f %.2f".format(LANDMARK_NAMES.getOrElse(i) { "#$i" }, l.x, l.y, l.z, l.visibility, l.presence),
                            color = if (l.visibility >= 0.8f) Retro.Green else if (l.visibility >= 0.5f) Retro.Yellow else Retro.Red,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    viz(Modifier.weight(1f).fillMaxHeight())
                    info(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    viz(Modifier.weight(1f).fillMaxWidth())
                    info(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

private fun LazyListScope.section(title: String) = item {
    Text(title, color = Retro.Yellow, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

private fun LazyListScope.kv(k: String, v: String) = item {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, color = Retro.Grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(v, color = Retro.White, style = MaterialTheme.typography.bodySmall)
    }
}
