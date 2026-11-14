package com.agorevski.haymaker.render

import com.agorevski.haymaker.game.Telegraph
import com.agorevski.haymaker.motion.Hand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FightLayoutTest {
    @Test fun pixel8ProLandscapeUsesIntegerScaleAndWideArena() {
        val l = FightLayout.compute(2992, 1344, LayoutMode.LANDSCAPE)
        assertEquals(LayoutMode.LANDSCAPE, l.mode)
        assertEquals(7, l.scale)
        assertEquals(428, l.w); assertEquals(192, l.h)
        assertTrue("upscaled buffer covers the surface", l.w * l.scale >= 2992 && l.h * l.scale >= 1344)
        assertEquals(IRect(0, 0, 428, 192), l.scene)
        assertTrue(l.playerHud.right < l.timerBox.x && l.timerBox.right < l.opponentHud.x)
    }

    @Test fun portraitIsRedesignedNotCropped() {
        val l = FightLayout.compute(1344, 2992, LayoutMode.LANDSCAPE)
        assertEquals(LayoutMode.PORTRAIT, l.mode)
        assertEquals(192, l.w)
        // Bars stacked above the scene, camera panel + info below it.
        assertTrue(l.opponentHud.y > l.playerHud.y)
        assertTrue(l.scene.y >= l.opponentHud.bottom)
        assertTrue(l.skeletonPanel.y > l.scene.bottom)
        assertTrue(!l.infoPanel.isEmpty() && l.infoPanel.x >= l.skeletonPanel.right)
        assertTrue(l.skeletonPanel.bottom <= l.h)
        assertTrue(l.opponentFeetY in l.scene.y..l.scene.bottom)
    }

    @Test fun cutoutInsetsPushHudInward() {
        val plain = FightLayout.compute(1344, 2992, LayoutMode.PORTRAIT)
        val cut = FightLayout.compute(1344, 2992, LayoutMode.PORTRAIT, intArrayOf(0, 120, 0, 0))
        assertTrue(cut.playerHud.y > plain.playerHud.y)
    }

    @Test fun externalDisplayHasNoCameraPanelAndPhoneCompactHasNoScene() {
        val ext = FightLayout.compute(1280, 720, LayoutMode.SCENE_ONLY)
        assertEquals(320, ext.w); assertEquals(180, ext.h)
        assertTrue(ext.skeletonPanel.isEmpty())
        val compact = FightLayout.compute(2992, 1344, LayoutMode.COMPACT)
        assertTrue(compact.scene.isEmpty())
        assertTrue(compact.skeletonPanel.h > compact.h / 2)
    }

    @Test fun telegraphSidesFollowAnatomicalConvention() {
        // Opponent's LEFT hand appears on screen-right; dodge by slipping to the player's left (screen-left).
        val hook = Telegraph("Hook", Hand.LEFT, low = false, progress = 0.5f, isSignature = false)
        assertEquals(1, TelegraphHints.incomingScreenSide(hook))
        assertEquals("<< SLIP", TelegraphHints.dodgeHint(hook))
        assertEquals(-1, TelegraphHints.incomingScreenSide(hook.copy(side = Hand.RIGHT)))
        assertEquals("DUCK!", TelegraphHints.dodgeHint(Telegraph("Haymaker Sweep", null, false, 0.2f, false)))
        assertEquals("SLIP >> / LOW GUARD", TelegraphHints.dodgeHint(Telegraph("Body Shot", Hand.RIGHT, true, 0.2f, false)))
    }
}
