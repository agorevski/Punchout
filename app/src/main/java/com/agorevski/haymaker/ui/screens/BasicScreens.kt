package com.agorevski.haymaker.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import com.agorevski.haymaker.game.PlayerArchetypes
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.ApplyOrientationPreference
import com.agorevski.haymaker.ui.components.BlinkingText
import com.agorevski.haymaker.ui.components.RetroDialog
import com.agorevski.haymaker.ui.components.SectionTitle
import com.agorevski.haymaker.ui.modes.blurb
import com.agorevski.haymaker.ui.modes.lookOf
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.Modules
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.data.CameraResolution
import com.agorevski.haymaker.data.ModelQuality
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.pixelart.PixelImage
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroChoice
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroSlider
import com.agorevski.haymaker.ui.components.RetroToggle
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.theme.Retro

fun PixelImage.toImageBitmap(): ImageBitmap =
    android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()

/** Animated pixel-art logo from :pixelart (gentle bob + periodic punch-in), else big text. */
@Composable
fun Logo(modifier: Modifier = Modifier, animated: Boolean = true) {
    val logo = remember { (Modules.logo(192, 64) as? Modules.Result.Ok)?.value?.let { runCatching { it.toImageBitmap() }.getOrNull() } }
    val t by rememberInfiniteTransition(label = "logo").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val bob = if (animated) kotlin.math.sin(t * 2 * Math.PI).toFloat() * 4f else 0f
    // Punch-in "pop" during the first 12% of each cycle.
    val pop = if (animated && t < 0.12f) 1f + 0.06f * kotlin.math.sin(t / 0.12f * Math.PI).toFloat() else 1f
    if (logo != null) {
        Image(
            logo, "Haymaker",
            modifier.widthIn(max = 520.dp).fillMaxWidth().graphicsLayer { translationY = bob * density; scaleX = pop; scaleY = pop; rotationZ = if (animated) -1.5f + bob * 0.2f else 0f },
            contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None,
        )
    } else {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("HAYMAKER", color = Retro.Red, style = MaterialTheme.typography.displayLarge)
            Text("MOTION BOXING", color = Retro.Yellow, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun TitleScreen(onStart: () -> Unit) {
    val ctx = LocalContext.current
    ApplyOrientationPreference()
    LaunchedEffect(Unit) { ctx.app.audio.playMusic(MusicTrack.INTRO) }
    val blink by rememberInfiniteTransition(label = "blink").animateFloat(
        1f, 0f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "blinkA",
    )
    Box(
        Modifier.fillMaxSize().background(Retro.Background).safeDrawingPadding()
            .clickable { ctx.app.audio.playSfx(Sfx.MENU_SELECT); ctx.app.haptics.click(); onStart() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(24.dp)) {
            Logo()
            Text("TAP TO START", color = Retro.White.copy(alpha = blink), style = MaterialTheme.typography.titleMedium)
            Text(
                "Your body is the controller.\nCamera stays on this device.", color = Retro.Grey,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PermissionScreen(onContinue: () -> Unit) {
    val ctx = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var granted by remember { mutableStateOf(ctx.hasCameraPermission()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok; denied = !ok
        if (ok) onContinue()
    }
    RetroScreen("CAMERA", onBack = null) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RetroPanel(Modifier.widthIn(max = 640.dp).fillMaxWidth(), border = Retro.Yellow) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("YOUR BODY IS THE CONTROLLER", color = Retro.Yellow, style = MaterialTheme.typography.titleMedium)
                    val body = listOf(
                        "Haymaker uses the FRONT camera to track your skeleton while you calibrate, train and fight.",
                        "* Processed 100% on this device.",
                        "* Nothing is recorded or saved.",
                        "* Nothing is uploaded. No internet needed.",
                        "* The camera turns off in menus.",
                        "Only body measurements (like arm reach) are kept in your local profile.",
                    )
                    body.forEach { Text(it, color = Retro.White, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (granted) {
                RetroButton("CONTINUE", onContinue, Modifier.widthIn(max = 640.dp).fillMaxWidth(), color = Retro.Green)
            } else {
                RetroButton("ALLOW CAMERA", { launcher.launch(android.Manifest.permission.CAMERA) }, Modifier.widthIn(max = 640.dp).fillMaxWidth(), color = Retro.Green)
            }
            if (denied) {
                Text("Camera denied. Fights need the camera, but you can still browse menus.", color = Retro.Red, style = MaterialTheme.typography.bodyMedium)
                RetroButton("OPEN APP SETTINGS", {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, Modifier.widthIn(max = 640.dp).fillMaxWidth(), color = Retro.Cyan)
                RetroButton("CONTINUE WITHOUT CAMERA", onContinue, Modifier.widthIn(max = 640.dp).fillMaxWidth(), color = Retro.Grey)
            }
        }
    }
}

@Composable
fun MainMenuScreen(onNavigate: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val index by app.profiles.index.collectAsState()
    val active = index.profiles.firstOrNull { it.id == index.activeId }
    val calibrated = remember(index) { app.activeCalibration()?.calibrated == true }
    val gp = remember(index) { app.gameProfiles.loadActive() }
    var privacy by remember { mutableStateOf(false) }
    ApplyOrientationPreference()
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.MENU) }
    val go: (Screen) -> Unit = { app.audio.playSfx(Sfx.MENU_SELECT); app.haptics.click(); onNavigate(it) }
    data class Entry(val label: String, val sub: String, val screen: Screen, val color: androidx.compose.ui.graphics.Color)
    val entries = listOf(
        Entry("CAREER", gp?.let { "Record ${it.career.wins}-${it.career.losses}-${it.career.draws}" } ?: "Fight for the belt", Screen.Career, Retro.Red),
        Entry("ARCADE", gp?.arcade?.bestScore?.takeIf { it > 0 }?.let { "Best %,d".format(it) } ?: "Endless gauntlet", Screen.Arcade, Retro.Red),
        Entry("TRAINING GYM", "Drills, sparring, tests", Screen.Training, Retro.Yellow),
        Entry("CUSTOMIZE", "Your boxer's look", Screen.Customize, Retro.Yellow),
        Entry("HIGH SCORES", "Records & achievements", Screen.HighScores, Retro.Yellow),
        Entry("PROFILES", "Switch / create player", Screen.Profiles, Retro.Cyan),
        Entry("SETTINGS", "Difficulty, audio, display", Screen.Settings, Retro.Cyan),
        Entry("CALIBRATE", if (calibrated) "Calibrated - tap to redo" else "Needed before fighting!", Screen.Calibration, if (calibrated) Retro.Green else Retro.Cyan),
        Entry("DIAGNOSTICS", "Tracking & performance", Screen.Diagnostics, Retro.Grey),
    )
    val profileCard = @Composable { m: Modifier ->
        Row(
            m.background(Retro.Panel).border(2.dp, Retro.PanelLight).clickable { go(Screen.Profiles) }.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val look = remember(gp) { lookOf(gp) }
            Portrait(look, Modifier.size(48.dp))
            Column(Modifier.weight(1f)) {
                Text(active?.name ?: "NO PROFILE", color = Retro.Yellow, style = MaterialTheme.typography.bodyLarge)
                Text(gp?.let { PlayerArchetypes.byId(it.archetypeId).name.uppercase() } ?: "Tap to create", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                gp?.career?.belts?.lastOrNull()?.let { Text(it.uppercase(), color = Retro.Cyan, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    val warning = @Composable { m: Modifier ->
        if (active != null && !calibrated) {
            Row(
                m.background(Retro.Red.copy(alpha = 0.18f)).border(2.dp, Retro.Red).clickable { go(Screen.Calibration) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BlinkingText("! ", Retro.Red, MaterialTheme.typography.titleMedium)
                Text("CALIBRATION NEEDED - tap to calibrate (30 s)", color = Retro.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
        }
    }
    val privacyLink = @Composable { m: Modifier ->
        Text(
            "PRIVACY: camera is processed on this device only - tap for details", color = Retro.Grey, style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center, modifier = m.clickable { app.audio.playSfx(Sfx.MENU_MOVE); privacy = true }.padding(8.dp),
        )
    }
    Box(Modifier.fillMaxSize().background(Retro.Background).safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.9f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Logo()
                        profileCard(Modifier.fillMaxWidth())
                        warning(Modifier.fillMaxWidth())
                        privacyLink(Modifier.fillMaxWidth())
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2), modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(4.dp)) }
                        items(entries) { e -> RetroButton(e.label, { go(e.screen) }, Modifier.fillMaxWidth(), color = e.color, subtitle = e.sub) }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (maxWidth > 560.dp) 3 else 2),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Logo()
                            profileCard(Modifier.fillMaxWidth())
                            warning(Modifier.fillMaxWidth())
                        }
                    }
                    items(entries) { e -> RetroButton(e.label, { go(e.screen) }, Modifier.fillMaxWidth(), color = e.color, subtitle = e.sub) }
                    item(span = { GridItemSpan(maxLineSpan) }) { NextBoutShowcase(gp, Modifier.fillMaxWidth().height(190.dp).padding(top = 8.dp)) { go(Screen.Career) } }
                    item(span = { GridItemSpan(maxLineSpan) }) { privacyLink(Modifier.fillMaxWidth()) }
                }
            }
        }
        if (privacy) PrivacyDialog { privacy = false }
    }
}

/** "YOU vs NEXT OPPONENT" teaser with animated sprites. */
@Composable
private fun NextBoutShowcase(gp: com.agorevski.haymaker.game.PlayerProfile?, modifier: Modifier, onClick: () -> Unit) {
    val next = remember(gp) { gp?.let { com.agorevski.haymaker.game.Career.nextOpponent(it.career) } ?: com.agorevski.haymaker.game.Game.roster.first() }
    val look = remember(gp) { lookOf(gp) }
    Row(modifier.clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        com.agorevski.haymaker.ui.art.AnimatedOpponent(look, com.agorevski.haymaker.pixelart.OpponentPose.IDLE, Modifier.weight(1f).fillMaxHeight(), fps = 5f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NEXT BOUT", color = Retro.Grey, style = MaterialTheme.typography.labelSmall)
            BlinkingText("VS", Retro.Red, MaterialTheme.typography.headlineMedium)
            Text(next.name.uppercase(), color = Retro.Yellow, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 120.dp))
        }
        com.agorevski.haymaker.ui.art.AnimatedOpponent(next.look, com.agorevski.haymaker.pixelart.OpponentPose.TAUNT, Modifier.weight(1f).fillMaxHeight(), fps = 4f)
    }
}

const val PRIVACY_TEXT = "Haymaker uses the front camera only to track your body pose while you calibrate, train and fight.\n\n" +
    "* All processing (MediaPipe pose model) runs on this device.\n* No video or images are recorded or saved.\n" +
    "* Nothing is uploaded - the app has no internet permission.\n* The camera is off in menus.\n\n" +
    "Your profile stores only game progress, settings and body measurements from calibration (like arm reach), locally on this phone."

@Composable
fun PrivacyDialog(onDismiss: () -> Unit) {
    RetroDialog(onDismiss, border = Retro.Green) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("PRIVACY", color = Retro.Green, style = MaterialTheme.typography.titleMedium)
            Text(PRIVACY_TEXT, color = Retro.White, style = MaterialTheme.typography.bodySmall)
            RetroButton("OK", onDismiss, Modifier.fillMaxWidth(), color = Retro.Green)
        }
    }
}

@Composable
fun ComingSoonScreen(title: String, description: String, onBack: () -> Unit) {
    RetroScreen(title, onBack) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("COMING SOON", color = Retro.Red, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            Text(description, color = Retro.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onCalibrate: (() -> Unit)? = null) {
    val app = LocalContext.current.app
    val s by app.settings.settings.collectAsState()
    var privacy by remember { mutableStateOf(false) }
    RetroScreen("SETTINGS", onBack) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val twoCol = maxWidth > 760.dp
            val difficulty = Difficulty.entries.firstOrNull { it.name == s.difficulty } ?: Difficulty.NORMAL
            val gameplay = @Composable {
                SectionTitle("GAMEPLAY")
                if (app.profiles.activeProfile() == null) {
                    Text("No active profile - settings won't be saved.", color = Retro.Red, style = MaterialTheme.typography.bodySmall)
                }
                RetroChoice("DIFFICULTY", Difficulty.entries.toList(), difficulty, { it.name }, { d -> app.settings.update { it.copy(difficulty = d.name) }; app.audio.playSfx(Sfx.MENU_MOVE) })
                Text(difficulty.blurb, color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroChoice("ROUND LENGTH", listOf(60, 90, 120, 180), s.roundLengthSec, { if (it % 60 == 0) "${it / 60} MIN" else "${it}s" }, { v -> app.settings.update { it.copy(roundLengthSec = v) } })
                SectionTitle("AUDIO & FEEL", Retro.Cyan)
                RetroSlider("MUSIC", s.musicVolume, { v -> app.settings.update { it.copy(musicVolume = v) } })
                RetroSlider("SFX", s.sfxVolume, { v -> app.settings.update { it.copy(sfxVolume = v) }; app.audio.playSfx(Sfx.MENU_MOVE) })
                RetroSlider("ANNOUNCER", s.announcerVolume, { v -> app.settings.update { it.copy(announcerVolume = v) } })
                RetroToggle("HAPTICS", s.haptics, { v -> app.settings.update { it.copy(haptics = v) }; if (v) app.haptics.click() })
            }
            val display = @Composable {
                SectionTitle("DISPLAY", Retro.Green)
                RetroChoice("ORIENTATION", listOf("AUTO", "PORTRAIT", "LANDSCAPE"), s.orientation, { it }, { v -> app.settings.update { it.copy(orientation = v) } })
                RetroToggle("SKELETON OVERLAY", s.showSkeleton, { v -> app.settings.update { it.copy(showSkeleton = v) } })
                RetroToggle("EXTERNAL DISPLAY (TV/CAST)", s.externalDisplay, { v -> app.settings.update { it.copy(externalDisplay = v) } })
                RetroToggle("REDUCE FLASHING", s.reduceFlashing, { v -> app.settings.update { it.copy(reduceFlashing = v) } })
                RetroToggle("SHOW DEBUG METRICS", s.showDebugMetrics, { v -> app.settings.update { it.copy(showDebugMetrics = v) } })
                SectionTitle("TRACKING", Retro.Yellow)
                RetroChoice("POSE MODEL", ModelQuality.entries.toList(), s.modelQuality, { it.label }, { m -> app.settings.update { it.copy(modelQuality = m) } })
                Text("FULL = more accurate, LITE = faster / cooler", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroToggle("GPU INFERENCE", s.useGpu, { v -> app.settings.update { it.copy(useGpu = v) } })
                RetroChoice("CAMERA RESOLUTION", CameraResolution.entries.toList(), s.cameraResolution, { it.label }, { r -> app.settings.update { it.copy(cameraResolution = r) } })
                if (onCalibrate != null) RetroButton("RECALIBRATE", { app.audio.playSfx(Sfx.MENU_SELECT); onCalibrate() }, Modifier.fillMaxWidth(), color = Retro.Cyan)
                RetroButton("PRIVACY STATEMENT", { privacy = true }, Modifier.fillMaxWidth(), color = Retro.Green, subtitle = "Camera stays on this device")
                Spacer(Modifier.height(24.dp))
            }
            if (twoCol) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { gameplay() }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { display() }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) { gameplay(); display() }
                }
            }
            if (privacy) PrivacyDialog { privacy = false }
        }
    }
}
