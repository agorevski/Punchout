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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.agorevski.haymaker.game.Career
import com.agorevski.haymaker.game.Game
import com.agorevski.haymaker.game.OpponentRoster
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.ui.art.AnimatedOpponent
import com.agorevski.haymaker.ui.components.Masthead
import com.agorevski.haymaker.ui.components.MinTouch
import com.agorevski.haymaker.ui.components.ProgramCard
import com.agorevski.haymaker.ui.components.ProgramEntry
import com.agorevski.haymaker.ui.components.ProgramRibbon
import com.agorevski.haymaker.ui.components.ProgramSection
import com.agorevski.haymaker.ui.components.RingRopes
import com.agorevski.haymaker.ui.components.RingsideBackdrop
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.ApplyOrientationPreference
import com.agorevski.haymaker.ui.components.BlinkingText
import com.agorevski.haymaker.ui.components.RetroDialog
import com.agorevski.haymaker.ui.components.SectionTitle
import com.agorevski.haymaker.ui.modes.blurb
import com.agorevski.haymaker.ui.modes.lookOf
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
    val start: () -> Unit = { ctx.app.audio.playSfx(Sfx.MENU_SELECT); ctx.app.haptics.click(); onStart() }
    RingsideBackdrop(
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Start", onClick = start),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val landscape = maxWidth > maxHeight
            val minH = maxHeight
            val billing = @Composable {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TONIGHT'S MAIN EVENT", color = Retro.Teal, style = MaterialTheme.typography.labelMedium)
                    Text("STARRING YOU", color = Retro.Gold, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(
                        "vs. an all-original roster of contenders", color = Retro.Paper,
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    )
                }
            }
            val callToAction = @Composable {
                Column(
                    Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    RingRopes(Modifier.fillMaxWidth().height(40.dp))
                    RetroButton(
                        "STEP INTO THE RING", start, Modifier.fillMaxWidth(), color = Retro.Gold, filled = true,
                        subtitle = "Your body is the controller",
                    )
                    BlinkingText(
                        "TAP ANYWHERE TO START", Retro.Paper, MaterialTheme.typography.labelMedium, periodMs = 700,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                    Text(
                        "Camera is processed on this device.\nNothing is recorded or uploaded.", color = Retro.Grey,
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    )
                }
            }
            if (landscape) {
                Row(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Masthead("ONE NIGHT ONLY", "LIVE ON THIS DEVICE")
                        Logo(Modifier.widthIn(max = 420.dp))
                        billing()
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { callToAction() }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
                ) {
                    Masthead("ONE NIGHT ONLY", "LIVE ON THIS DEVICE", Modifier.widthIn(max = 560.dp))
                    Logo(Modifier.widthIn(max = 520.dp))
                    billing()
                    callToAction()
                }
            }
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

    val look = remember(gp) { lookOf(gp) }
    val next = remember(gp) { gp?.let { Career.nextOpponent(it.career) } }
    val champion = gp != null && next == null
    val headliner = next ?: if (champion) Game.roster.last() else Game.roster.first()
    val league = OpponentRoster.leagues.getOrNull(headliner.league)?.name
    val record = gp?.career?.let { "${it.wins}-${it.losses}-${it.draws}" }
    val boutNo = gp?.career?.let { it.wins + it.losses + it.draws + 1 } ?: 1
    val needsCalibration = active != null && !calibrated
    val playerName = active?.name ?: "YOU"

    data class Entry(val title: String, val sub: String, val screen: Screen, val accent: Color, val alert: Boolean = false)
    val undercard = listOf(
        Entry("ARCADE", gp?.arcade?.bestScore?.takeIf { it > 0 }?.let { "Endless gauntlet - best %,d".format(it) } ?: "Endless gauntlet", Screen.Arcade, Retro.Red),
        Entry("TRAINING GYM", "Drills, sparring, tests", Screen.Training, Retro.Teal),
    )
    val backstage = listOf(
        Entry("CALIBRATE", if (calibrated) "Calibrated - tap to redo" else "Needed before fighting!", Screen.Calibration, if (calibrated) Retro.Green else Retro.Red, alert = needsCalibration),
        Entry("CUSTOMIZE", "Your boxer's look", Screen.Customize, Retro.Gold),
        Entry("HIGH SCORES", "Records & achievements", Screen.HighScores, Retro.Gold),
        Entry("PROFILES", "Switch / create player", Screen.Profiles, Retro.Teal),
        Entry("SETTINGS", "Difficulty, audio, display", Screen.Settings, Retro.Teal),
        Entry("DIAGNOSTICS", "Tracking & performance", Screen.Diagnostics, Retro.Grey),
    )

    val corner = @Composable { m: Modifier ->
        Row(
            m.heightIn(min = 64.dp).background(Retro.Panel).border(2.dp, Retro.Rule)
                .clickable(role = Role.Button, onClickLabel = "Switch or create profile") { go(Screen.Profiles) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Portrait(look, Modifier.size(48.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("YOUR CORNER", color = Retro.Teal, style = MaterialTheme.typography.labelMedium)
                Text(active?.name ?: "NO PROFILE", color = Retro.Gold, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = gp?.let { listOfNotNull(PlayerArchetypes.byId(it.archetypeId).name, it.career.belts.lastOrNull()).joinToString("  ·  ") }
                Text(details ?: "Tap to create a profile", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
            }
            Text("SWITCH", color = Retro.Teal, style = MaterialTheme.typography.labelMedium, modifier = Modifier.clearAndSetSemantics { })
        }
    }

    val hero = @Composable { m: Modifier, spriteHeight: Dp ->
        ProgramCard(m) {
            ProgramRibbon(if (champion) "TITLE DEFENSE" else "MAIN EVENT", detail = league)
            Box(
                Modifier.fillMaxWidth().height(spriteHeight)
                    .clearAndSetSemantics { contentDescription = "$playerName versus ${headliner.name}" },
            ) {
                RingRopes(Modifier.fillMaxWidth().fillMaxHeight(0.62f).align(Alignment.BottomCenter).padding(horizontal = 6.dp))
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedOpponent(look, OpponentPose.IDLE, Modifier.weight(1f).fillMaxHeight(), fps = 5f)
                    BlinkingText("VS", Retro.Red, MaterialTheme.typography.headlineMedium, periodMs = 700)
                    AnimatedOpponent(headliner.look, OpponentPose.TAUNT, Modifier.weight(1f).fillMaxHeight(), fps = 4f)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(playerName.uppercase(), color = Retro.Gold, style = MaterialTheme.typography.titleSmall)
                    Text(record?.let { "Record $it" } ?: "Making a debut", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(headliner.name.uppercase(), color = Retro.Paper, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                    Text("\"${headliner.nickname}\"", color = Retro.Teal, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
            if (needsCalibration) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).heightIn(min = MinTouch)
                        .background(Retro.Red.copy(alpha = 0.18f)).border(2.dp, Retro.Red)
                        .clickable(role = Role.Button, onClickLabel = "Calibrate") { go(Screen.Calibration) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BlinkingText("!", Retro.Red, MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics { })
                    Text("CALIBRATION NEEDED - tap to calibrate (30 s)", color = Retro.Paper, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
            }
            RetroButton(
                "STEP INTO THE RING", { go(Screen.Career) },
                Modifier.fillMaxWidth().padding(start = 10.dp, top = 10.dp, end = 6.dp, bottom = 6.dp),
                color = Retro.Gold, filled = true,
                subtitle = "CAREER  ·  " + (record?.let { "Record $it" } ?: "Fight for the belt"),
            )
        }
    }

    val listing = @Composable { m: Modifier ->
        Column(m) {
            ProgramSection("ON THE UNDERCARD", color = Retro.Red)
            undercard.forEachIndexed { i, e -> ProgramEntry(i + 1, e.title, e.sub, { go(e.screen) }, accent = e.accent, alert = e.alert) }
            ProgramSection("BACKSTAGE", color = Retro.Teal)
            backstage.forEachIndexed { i, e -> ProgramEntry(undercard.size + i + 1, e.title, e.sub, { go(e.screen) }, accent = e.accent, alert = e.alert) }
        }
    }

    val privacyLink = @Composable { m: Modifier ->
        Text(
            "PRIVACY: camera is processed on this device only - tap for details", color = Retro.Grey, style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = m.heightIn(min = MinTouch)
                .clickable(role = Role.Button, onClickLabel = "Show privacy details") { app.audio.playSfx(Sfx.MENU_MOVE); privacy = true }
                .padding(horizontal = 8.dp, vertical = 14.dp),
        )
    }

    RingsideBackdrop {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val masthead = @Composable { m: Modifier -> Masthead("HAYMAKER FIGHT NIGHT", "BOUT No. $boutNo", m) }
            val screenHeight = maxHeight
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(
                        Modifier.weight(1.1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Spacer(Modifier.height(2.dp))
                        masthead(Modifier.fillMaxWidth())
                        Logo(Modifier.widthIn(max = 300.dp))
                        hero(Modifier.fillMaxWidth(), if (screenHeight > 480.dp) 170.dp else 120.dp)
                        Spacer(Modifier.height(8.dp))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(10.dp))
                        corner(Modifier.fillMaxWidth())
                        listing(Modifier.fillMaxWidth())
                        privacyLink(Modifier.fillMaxWidth())
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Spacer(Modifier.height(2.dp))
                        masthead(Modifier.fillMaxWidth())
                        Logo(Modifier.widthIn(max = 420.dp))
                        corner(Modifier.fillMaxWidth())
                        hero(Modifier.fillMaxWidth(), if (screenHeight > 760.dp) 190.dp else 150.dp)
                        listing(Modifier.fillMaxWidth())
                        privacyLink(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (privacy) PrivacyDialog { privacy = false }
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
