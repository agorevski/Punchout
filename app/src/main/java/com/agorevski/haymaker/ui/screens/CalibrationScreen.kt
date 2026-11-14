package com.agorevski.haymaker.ui.screens

import android.util.Log
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.agorevski.haymaker.Modules
import com.agorevski.haymaker.Modules.orNull
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.data.CalibrationCodec
import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CalibrationStatus
import com.agorevski.haymaker.motion.Calibrator
import com.agorevski.haymaker.motion.FrameQualityChecker
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.tracking.BasicQualityChecker
import com.agorevski.haymaker.tracking.CameraStatus
import com.agorevski.haymaker.tracking.TrackingHub
import com.agorevski.haymaker.tracking.instruction
import com.agorevski.haymaker.ui.components.CameraSession
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.SkeletonOverlay
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.theme.Retro
import kotlinx.coroutines.flow.MutableStateFlow

/** Feeds frames (on the inference thread) to the quality checker and the motion Calibrator. */
class CalibrationSession {
    private val basic = BasicQualityChecker()
    private var checker: FrameQualityChecker = Modules.qualityChecker().orNull() ?: basic
    val usingFallbackChecker get() = checker === basic
    private val calibratorResult = Modules.calibrator()
    private val calibrator: Calibrator? = calibratorResult.orNull()
    val calibratorMessage: String? = (calibratorResult as? Modules.Result.NotReady)?.message

    val issues = MutableStateFlow<Set<TrackingIssue>>(emptySet())
    val status = MutableStateFlow<CalibrationStatus?>(null)
    val result = MutableStateFlow<CalibrationProfile?>(null)
    val running = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    @Volatile private var resetRequested = false

    val listener: (PoseFrame) -> Unit = { f ->
        issues.value = try { checker.check(f) } catch (t: Throwable) { checker = basic; basic.check(f) }
        val c = calibrator
        if (running.value && c != null) {
            try {
                if (resetRequested) { c.reset(); resetRequested = false }
                val st = c.feed(f)
                status.value = st
                if (st.done) {
                    result.value = c.result()
                    running.value = false
                }
            } catch (t: Throwable) {
                Log.w(TAG, "calibrator failed", t)
                error.value = "Calibrator error: ${t.message ?: t.javaClass.simpleName}"
                running.value = false
            }
        }
    }

    fun begin() {
        if (calibrator == null) return
        error.value = null; status.value = null; result.value = null
        resetRequested = true
        running.value = true
    }

    fun cancel() { running.value = false; status.value = null }
}

@Composable
fun CalibrationScreen(onBack: () -> Unit, onNeedPermission: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    if (!ctx.hasCameraPermission()) {
        NeedPermission("CALIBRATE", onBack, onNeedPermission); return
    }
    val session = remember { CalibrationSession() }
    DisposableEffect(session) {
        TrackingHub.addFrameListener(session.listener)
        onDispose { TrackingHub.removeFrameListener(session.listener) }
    }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    CameraSession(previewView)

    val frame by TrackingHub.poseFrame.collectAsState()
    val camStatus by TrackingHub.status.collectAsState()
    val issues by session.issues.collectAsState()
    val status by session.status.collectAsState()
    val running by session.running.collectAsState()
    val result by session.result.collectAsState()
    val error by session.error.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val existing = remember(result) { app.activeCalibration() }

    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        val profile = app.profiles.activeProfile()
        if (profile != null) CalibrationCodec.save(app.profiles, profile.id, r)
        TrackingHub.calibration = r
        app.audio.playSfx(Sfx.STAR_EARNED); app.haptics.click()
    }

    RetroScreen("CALIBRATE", onBack) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val preview = @Composable { m: Modifier ->
                Box(m.background(androidx.compose.ui.graphics.Color.Black)) {
                    AndroidView({ previewView }, Modifier.fillMaxSize())
                    val f = frame
                    if (f != null && settings.showSkeleton) SkeletonOverlay(f.landmarks, f.imageWidth, f.imageHeight, Modifier.fillMaxSize())
                    val cs = camStatus
                    if (cs is CameraStatus.Error) {
                        Text(cs.message, color = Retro.Red, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.Center).padding(16.dp))
                    } else if (cs == CameraStatus.Starting) {
                        Text("STARTING CAMERA...", color = Retro.Grey, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
            val panel = @Composable { m: Modifier ->
                Column(m.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        running -> {
                            val st = status
                            Text(st?.step?.name?.replace('_', ' ') ?: "GET READY", color = Retro.Yellow, style = MaterialTheme.typography.headlineMedium)
                            Text(st?.instruction ?: "Stand where the camera sees you head to toe.", color = Retro.White, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 28.sp))
                            ProgressBar(st?.progress ?: 0f)
                            st?.issues?.forEach { Text(it.instruction(), color = Retro.Red, style = MaterialTheme.typography.bodyMedium) }
                            RetroButton("CANCEL", { session.cancel() }, Modifier.fillMaxWidth(), color = Retro.Grey)
                        }
                        result != null -> {
                            val r = result!!
                            Text("CALIBRATED!", color = Retro.Green, style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "Shoulders %.2f  Torso %.2f\nReach L %.2f / R %.2f\nHeight %.2f".format(r.shoulderWidth, r.torsoLength, r.leftArmLength, r.rightArmLength, r.bodyHeight),
                                color = Retro.White, style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(if (app.profiles.activeProfile() != null) "Saved to ${app.profiles.activeProfile()?.name}" else "No profile - not saved", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            RetroButton("DONE", onBack, Modifier.fillMaxWidth(), color = Retro.Green)
                            RetroButton("RECALIBRATE", { session.begin() }, Modifier.fillMaxWidth(), color = Retro.Cyan)
                        }
                        else -> {
                            Text("POSITIONING", color = Retro.Yellow, style = MaterialTheme.typography.headlineMedium)
                            Text("Phone at chest height, landscape or portrait. Stand 6-10 ft back so head, hands and feet are visible.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            val f = frame
                            if (f == null) {
                                Text("Waiting for camera...", color = Retro.Grey, style = MaterialTheme.typography.bodyLarge)
                            } else if (issues.isEmpty()) {
                                Text("LOOKING GOOD!", color = Retro.Green, style = MaterialTheme.typography.titleLarge)
                            } else {
                                issues.sortedBy { it.ordinal }.take(3).forEach {
                                    Text(it.instruction(), color = Retro.Red, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            if (session.calibratorMessage != null) {
                                Text("Guided calibration unavailable: ${session.calibratorMessage}", color = Retro.Red, style = MaterialTheme.typography.bodySmall)
                            }
                            if (session.usingFallbackChecker) {
                                Text("(basic positioning checks)", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            }
                            error?.let { Text(it, color = Retro.Red, style = MaterialTheme.typography.bodySmall) }
                            RetroButton(
                                if (existing?.calibrated == true) "RECALIBRATE" else "START CALIBRATION",
                                { app.audio.playSfx(Sfx.MENU_SELECT); session.begin() },
                                Modifier.fillMaxWidth(), color = Retro.Green, enabled = session.calibratorMessage == null && f != null,
                            )
                            if (existing?.calibrated == true) {
                                Text("This profile is already calibrated.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1.3f).fillMaxHeight())
                    panel(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1.2f).fillMaxWidth())
                    panel(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(20.dp).border(3.dp, Retro.Yellow).padding(4.dp)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(Retro.Yellow))
    }
}

@Composable
fun NeedPermission(title: String, onBack: () -> Unit, onNeedPermission: () -> Unit) {
    RetroScreen(title, onBack) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("CAMERA PERMISSION NEEDED", color = Retro.Red, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text("Tracking runs on-device only; nothing is recorded or uploaded.", color = Retro.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            RetroButton("GRANT CAMERA", onNeedPermission, color = Retro.Green)
        }
    }
}
