package com.agorevski.haymaker.ui.nav

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel

/**
 * Every destination in the app. To add a screen: add an entry here, then map it in
 * `ScreenHost` (ui/nav/ScreenHost.kt). [usesCamera] documents which screens run the tracking
 * pipeline (those screens call `CameraSession()`); [route] is also accepted by the debug intent
 * extra: `adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen <route>`.
 */
sealed class Screen(val route: String, val usesCamera: Boolean = false) {
    data object Title : Screen("title")
    data object Permission : Screen("permission")
    data object Profiles : Screen("profiles")
    data object MainMenu : Screen("menu")
    data object Calibration : Screen("calibration", usesCamera = true)
    data object Diagnostics : Screen("diagnostics", usesCamera = true)
    data object Settings : Screen("settings")

    // Next wave fills these in (currently routed to ComingSoonScreen):
    data object Career : Screen("career")
    data object Arcade : Screen("arcade")
    data object Training : Screen("training", usesCamera = true)
    data object Customize : Screen("customize")
    data object Fight : Screen("fight", usesCamera = true)          // owned by fight-screen work
    data object FightResult : Screen("result")                      // owned by fight-screen work
    data object HighScores : Screen("highscores")                   // owned by menus work
    data object RecognitionTest : Screen("rectest", usesCamera = true) // owned by menus work

    companion object {
        val all: List<Screen> by lazy {
            listOf(Title, Permission, Profiles, MainMenu, Calibration, Diagnostics, Settings, Career, Arcade, Training, Customize, Fight, FightResult, HighScores, RecognitionTest)
        }
        fun fromRoute(route: String?): Screen? = all.firstOrNull { it.route.equals(route, ignoreCase = true) }
    }
}

/**
 * Simple back-stack navigator. Survives rotation (activity handles config changes and this lives in a
 * ViewModel) and process death (routes are mirrored into [SavedStateHandle]; transient fight screens are
 * dropped on restore because their in-memory session is gone).
 */
class Navigator(private val saved: SavedStateHandle) : ViewModel() {
    val backStack = mutableStateListOf<Screen>().apply { addAll(restore(saved.get<ArrayList<String>>(KEY))) }
    val current: Screen get() = backStack.last()

    fun navigate(screen: Screen) {
        if (current != screen) { backStack += screen; persist() }
    }

    /** Replace the whole stack (e.g. after first-run flow). */
    fun reset(vararg stack: Screen) {
        backStack.clear(); backStack.addAll(stack.ifEmpty { arrayOf(Screen.MainMenu) }); persist()
    }

    /** @return false if there is nothing to pop (caller should finish the activity). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        persist()
        return true
    }

    private fun persist() { saved[KEY] = ArrayList(backStack.map { it.route }) }

    companion object {
        private const val KEY = "nav.backStack"

        /** Routes saved before process death -> stack to show; never resumes into a fight/result. */
        fun restore(routes: List<String>?): List<Screen> {
            val screens = routes.orEmpty().mapNotNull { Screen.fromRoute(it) }
                .filter { it != Screen.Fight && it != Screen.FightResult }
            return screens.ifEmpty { listOf(Screen.Title) }
        }
    }
}
