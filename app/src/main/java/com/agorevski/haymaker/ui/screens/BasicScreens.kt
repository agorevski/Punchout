package com.agorevski.haymaker.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

/** Pixel-art logo from :pixelart when available, else big text. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    val logo = remember { (Modules.logo(192, 64) as? Modules.Result.Ok)?.value?.let { runCatching { it.toImageBitmap() }.getOrNull() } }
    if (logo != null) {
        Image(logo, "Haymaker", modifier.widthIn(max = 520.dp).fillMaxWidth(), contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None)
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
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.MENU) }
    val go: (Screen) -> Unit = { app.audio.playSfx(Sfx.MENU_SELECT); app.haptics.click(); onNavigate(it) }
    data class Entry(val label: String, val sub: String, val screen: Screen, val color: androidx.compose.ui.graphics.Color)
    val entries = listOf(
        Entry("CAREER", "Fight for the belt", Screen.Career, Retro.Red),
        Entry("ARCADE", "Gauntlet & high scores", Screen.Arcade, Retro.Red),
        Entry("TRAINING GYM", "Drills & recognition tests", Screen.Training, Retro.Yellow),
        Entry("CUSTOMIZE", "Your boxer's look", Screen.Customize, Retro.Yellow),
        Entry("CALIBRATE", if (calibrated) "Calibrated - tap to redo" else "Needed before fighting!", Screen.Calibration, if (calibrated) Retro.Green else Retro.Cyan),
        Entry("PROFILES", "Switch / create player", Screen.Profiles, Retro.Cyan),
        Entry("SETTINGS", "Difficulty, audio, camera", Screen.Settings, Retro.Cyan),
        Entry("DIAGNOSTICS", "Tracking & performance", Screen.Diagnostics, Retro.Grey),
    )
    Box(Modifier.fillMaxSize().background(Retro.Background).safeDrawingPadding()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 280.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Logo()
                    Spacer(Modifier.height(10.dp))
                    Text("PLAYER: ${active?.name ?: "-"}", color = Retro.White, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(entries) { e ->
                RetroButton(e.label, { go(e.screen) }, Modifier.fillMaxWidth(), color = e.color, subtitle = e.sub)
            }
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
fun SettingsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.app
    val s by app.settings.settings.collectAsState()
    RetroScreen("SETTINGS", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                if (app.profiles.activeProfile() == null) {
                    Text("No active profile - settings won't be saved.", color = Retro.Red, style = MaterialTheme.typography.bodySmall)
                }
                RetroChoice("DIFFICULTY", Difficulty.entries.toList(), Difficulty.entries.firstOrNull { it.name == s.difficulty } ?: Difficulty.NORMAL,
                    { it.name }, { d -> app.settings.update { it.copy(difficulty = d.name) } })
                RetroToggle("SKELETON OVERLAY", s.showSkeleton, { v -> app.settings.update { it.copy(showSkeleton = v) } })
                RetroToggle("HAPTICS", s.haptics, { v -> app.settings.update { it.copy(haptics = v) }; if (v) app.haptics.click() })
                RetroSlider("MUSIC", s.musicVolume, { v -> app.settings.update { it.copy(musicVolume = v) } })
                RetroSlider("SFX", s.sfxVolume, { v -> app.settings.update { it.copy(sfxVolume = v) }; app.audio.playSfx(Sfx.MENU_MOVE) })
                RetroChoice("POSE MODEL", ModelQuality.entries.toList(), s.modelQuality, { it.label }, { m -> app.settings.update { it.copy(modelQuality = m) } })
                Text("FULL = more accurate, LITE = faster / cooler", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                RetroToggle("GPU INFERENCE", s.useGpu, { v -> app.settings.update { it.copy(useGpu = v) } })
                RetroChoice("CAMERA RESOLUTION", CameraResolution.entries.toList(), s.cameraResolution, { it.label }, { r -> app.settings.update { it.copy(cameraResolution = r) } })
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
