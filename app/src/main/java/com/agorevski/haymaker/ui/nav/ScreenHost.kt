package com.agorevski.haymaker.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.agorevski.haymaker.app
import com.agorevski.haymaker.ui.components.hasCameraPermission
import com.agorevski.haymaker.ui.screens.CalibrationScreen
import com.agorevski.haymaker.ui.screens.ComingSoonScreen
import com.agorevski.haymaker.ui.screens.DiagnosticsScreen
import com.agorevski.haymaker.ui.screens.MainMenuScreen
import com.agorevski.haymaker.ui.screens.PermissionScreen
import com.agorevski.haymaker.ui.screens.ProfilesScreen
import com.agorevski.haymaker.ui.screens.SettingsScreen
import com.agorevski.haymaker.ui.screens.TitleScreen

/** Maps [Screen] -> composable. Add new screens here. */
@Composable
fun ScreenHost(nav: Navigator, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val back: () -> Unit = { if (!nav.back()) onExit() }
    BackHandler(enabled = nav.backStack.size > 1) { nav.back() }

    /** First-run flow: title -> permission -> profile -> menu. */
    val afterTitle: () -> Unit = {
        when {
            !ctx.hasCameraPermission() -> nav.reset(Screen.Permission)
            ctx.app.profiles.activeProfile() == null -> nav.reset(Screen.Profiles)
            else -> nav.reset(Screen.MainMenu)
        }
    }

    when (val s = nav.current) {
        Screen.Title -> TitleScreen(onStart = afterTitle)
        Screen.Permission -> PermissionScreen(onContinue = {
            when {
                nav.backStack.size > 1 -> back()
                ctx.app.profiles.activeProfile() == null -> nav.reset(Screen.Profiles)
                else -> nav.reset(Screen.MainMenu)
            }
        })
        Screen.Profiles -> ProfilesScreen(
            onBack = if (nav.backStack.size > 1) back else null,
            onDone = { if (nav.backStack.size > 1) back() else nav.reset(Screen.MainMenu) },
        )
        Screen.MainMenu -> MainMenuScreen(onNavigate = nav::navigate)
        Screen.Calibration -> CalibrationScreen(onBack = back, onNeedPermission = { nav.navigate(Screen.Permission) })
        Screen.Diagnostics -> DiagnosticsScreen(onBack = back, onNeedPermission = { nav.navigate(Screen.Permission) })
        Screen.Settings -> SettingsScreen(onBack = back)
        Screen.Career -> ComingSoonScreen("CAREER", "Championship career: climb the leagues against 20+ original fighters.", back)
        Screen.Arcade -> ComingSoonScreen("ARCADE", "Endless gauntlet with high scores.", back)
        Screen.Training -> ComingSoonScreen("TRAINING GYM", "Drills, heavy bag, reaction & recognition tests.", back)
        Screen.Customize -> ComingSoonScreen("CUSTOMIZE", "Choose your archetype, trunks, gloves and more.", back)
        Screen.Fight -> ComingSoonScreen("FIGHT", "Fight screen.", back)
        Screen.FightResult -> ComingSoonScreen("RESULT", "Fight result.", back)
        Screen.HighScores -> ComingSoonScreen("HIGH SCORES", "Arcade records.", back)
        Screen.RecognitionTest -> ComingSoonScreen("RECOGNITION TEST", "Movement recognition test.", back)
    }
}
