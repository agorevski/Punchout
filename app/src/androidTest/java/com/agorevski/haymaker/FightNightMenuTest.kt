package com.agorevski.haymaker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.screens.MainMenuScreen
import com.agorevski.haymaker.ui.theme.HaymakerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FightNightMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test fun featuredAndBackstageDestinationsRemainReachableInShortWindowsWithLargeText() {
        val wide = mutableStateOf(false)
        var destination: Screen? = null
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 1.5f)
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.size(if (wide.value) 360.dp else 240.dp, if (wide.value) 240.dp else 360.dp)) {
                    HaymakerTheme { MainMenuScreen { destination = it } }
                }
            }
        }
        for (landscape in listOf(false, true)) {
            compose.runOnIdle { wide.value = landscape }
            for ((label, expected) in listOf("STEP INTO THE RING" to Screen.Career, "DIAGNOSTICS" to Screen.Diagnostics)) {
                compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
                compose.runOnIdle { assertEquals(expected, destination) }
            }
        }
    }
}
