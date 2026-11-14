package com.agorevski.haymaker.ui.nav

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigatorTest {
    @Test fun backStackSurvivesProcessDeathWithoutFightScreens() {
        val saved = SavedStateHandle()
        val nav = Navigator(saved)
        nav.reset(Screen.MainMenu)
        nav.navigate(Screen.Arcade)
        nav.navigate(Screen.Fight)
        // Process death: a new ViewModel is created from the same saved state.
        val restored = Navigator(SavedStateHandle(mapOf("nav.backStack" to saved.get<ArrayList<String>>("nav.backStack"))))
        assertEquals(listOf(Screen.MainMenu, Screen.Arcade), restored.backStack.toList())
    }

    @Test fun freshStartShowsTitle() {
        assertEquals(listOf(Screen.Title), Navigator(SavedStateHandle()).backStack.toList())
        assertEquals(listOf(Screen.Title), Navigator.restore(listOf("fight", "result", "bogus")))
    }
}
