package com.agorevski.haymaker.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.view.MotionEvent
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agorevski.haymaker.BuildConfig
import com.agorevski.haymaker.app
import com.agorevski.haymaker.display.ExternalDisplayController
import com.agorevski.haymaker.fight.FightExit
import com.agorevski.haymaker.fight.FightSession
import com.agorevski.haymaker.fight.FightSessions
import com.agorevski.haymaker.game.FightPhase
import com.agorevski.haymaker.ui.components.CameraSession
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

/**
 * The fight. Consumes [com.agorevski.haymaker.fight.FightHandoff.pending] (or starts a default
 * exhibition when launched directly, e.g. `--es screen fight`; debug builds also accept
 * `--ez demo true` for the synthetic QA boxer, plus `--ez democam true` to also run the camera pipeline). Combat input is body motion only; touch is used
 * solely for skipping intros and the pause menu.
 */
@Composable
fun FightScreen(nav: Navigator) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val demoRequested = BuildConfig.DEBUG && activity?.intent?.getBooleanExtra("demo", false) == true
    val session = remember { FightSessions.obtain(ctx, demoRequested) }

    if (!session.demo && !ctx.hasCameraPermission()) {
        NeedPermission("FIGHT", onBack = { nav.back() }, onNeedPermission = { nav.navigate(Screen.Permission) })
        return
    }
    // QA load test: `--ez democam true` keeps camera + inference running under a demo fight (output unused).
    val demoCam = session.demo && activity?.intent?.getBooleanExtra("democam", false) == true && ctx.hasCameraPermission()
    CameraSession(enabled = !session.demo || demoCam)
    val ui by session.ui.collectAsState()
    val settings by ctx.app.settings.settings.collectAsState()

    ImmersiveMode()
    FightLifecycle(session, activity, settings.externalDisplay)

    LaunchedEffect(ui.exit) {
        when (ui.exit) {
            FightExit.RESULT -> { nav.back(); nav.navigate(Screen.FightResult); session.dispose() }
            FightExit.QUIT -> { nav.back(); session.dispose() }
            FightExit.NONE -> {}
        }
    }

    BackHandler {
        when {
            ui.menuOpen -> session.resume()
            ui.phase == FightPhase.ENDED || ui.phase == FightPhase.INTRO || ui.phase == FightPhase.ROUND_BREAK -> session.tap()
            else -> session.openMenu()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        FightSurface(session)
        if (!ui.loaded) LoadingOverlay(session, ui.progress)
        if (ui.menuOpen) PauseMenu(
            canRestart = ui.canRestart,
            trackingPaused = ui.phase == FightPhase.TRACKING_PAUSE,
            onResume = session::resume,
            onRestart = session::restartRound,
            onRecalibrate = { nav.navigate(Screen.Calibration) },
            onQuit = session::quit,
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun FightSurface(session: FightSession) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            SurfaceView(c).apply {
                holder.addCallback(session.phoneTarget)
                setOnTouchListener { v, e ->
                    if (e.actionMasked == MotionEvent.ACTION_UP) { session.tap(); v.performClick() }
                    true
                }
                ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
                    val cut = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
                    session.phoneTarget.insets = intArrayOf(cut.left, cut.top, cut.right, cut.bottom)
                    insets
                }
                contentDescription = "Fight"
            }
        },
        onRelease = { it.holder.removeCallback(session.phoneTarget) },
    )
}

@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { ctl?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun FightLifecycle(session: FightSession, activity: Activity?, externalEnabled: Boolean) {
    val owner = LocalLifecycleOwner.current
    val ctx = LocalContext.current
    val external = remember(activity) {
        activity?.let { ExternalDisplayController(it, session.externalTarget) { ctx.app.settings.settings.value.externalDisplay } }
    }
    LaunchedEffect(externalEnabled) { external?.refresh() }
    DisposableEffect(owner, session) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> { session.start(); external?.start() }
                Lifecycle.Event.ON_PAUSE -> session.lifecyclePause()
                Lifecycle.Event.ON_STOP -> { external?.stop(); session.stop() }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs) // replays ON_START if already started
        onDispose {
            owner.lifecycle.removeObserver(obs)
            external?.stop()
            session.stop()
        }
    }
}

@Composable
private fun LoadingOverlay(session: FightSession, progress: Float) {
    Column(
        Modifier.fillMaxSize().background(Retro.Background).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("GET READY", color = Retro.Yellow, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Text("VS ${session.config.opponent.name.uppercase()}", color = Retro.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.width(240.dp).height(14.dp).border(2.dp, Retro.Cyan)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(14.dp).background(Retro.Cyan))
        }
        Spacer(Modifier.height(12.dp))
        Text("Stand 6-10 ft from the phone", color = Retro.Grey, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PauseMenu(
    canRestart: Boolean,
    trackingPaused: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onRecalibrate: () -> Unit,
    onQuit: () -> Unit,
) {
    // Scrim: dims the tracking-pause panel behind the menu and swallows taps outside it.
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(16.dp).background(Retro.Panel).border(3.dp, Retro.Yellow)
                .padding(16.dp).width(300.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("PAUSED", color = Retro.Yellow, style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
            if (trackingPaused) Text("Waiting for tracking - resume starts once you're back in view.", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
            RetroButton("RESUME", onResume, Modifier.fillMaxWidth(), color = Retro.Green)
            RetroButton(
                "RESTART ROUND", onRestart, Modifier.fillMaxWidth(), color = Retro.Cyan, enabled = canRestart,
                subtitle = if (canRestart) "Tracking trouble affected this round" else "Available after tracking problems",
            )
            RetroButton("RECALIBRATE", onRecalibrate, Modifier.fillMaxWidth(), color = Retro.Cyan, subtitle = "Fight resumes where you left off")
            RetroButton("QUIT FIGHT", onQuit, Modifier.fillMaxWidth(), color = Retro.Red)
        }
    }
}
