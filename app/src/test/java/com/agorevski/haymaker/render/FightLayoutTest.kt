package com.agorevski.haymaker.render

import com.agorevski.haymaker.game.Telegraph
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.pixelart.BitmapFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FightLayoutTest {
    private val phones = listOf(1344 to 2992, 1080 to 2400, 720 to 1600, 1080 to 1920, 1440 to 3120, 1080 to 2640, 1600 to 2560)
    private val externals = listOf(1920 to 1080, 1280 to 720, 3840 to 2160, 1024 to 768)
    private val insetSets = listOf(IntArray(4), intArrayOf(0, 145, 0, 0), intArrayOf(0, 0, 0, 90))
    private val sideInsets = listOf(IntArray(4), intArrayOf(145, 0, 0, 0), intArrayOf(0, 0, 145, 0))

    private fun layouts(): List<Pair<String, FightLayout>> {
        val out = ArrayList<Pair<String, FightLayout>>()
        for ((a, b) in phones) {
            for (ins in insetSets) for (m in listOf(LayoutMode.PORTRAIT, LayoutMode.COMPACT)) {
                out += "${a}x$b $m ${ins.toList()}" to FightLayout.compute(a, b, m, ins)
            }
            for (ins in sideInsets) for (m in listOf(LayoutMode.LANDSCAPE, LayoutMode.COMPACT)) {
                out += "${b}x$a $m ${ins.toList()}" to FightLayout.compute(b, a, m, ins)
            }
        }
        for ((a, b) in externals) out += "${a}x$b ext" to FightLayout.compute(a, b, LayoutMode.SCENE_ONLY)
        // Near-square portrait surfaces fall back to the overlay layout.
        out += "1536x2048" to FightLayout.compute(1536, 2048, LayoutMode.PORTRAIT)
        out += "1200x1300" to FightLayout.compute(1200, 1300, LayoutMode.PORTRAIT)
        return out
    }

    private fun IRect.inside(o: IRect) = x >= o.x && y >= o.y && right <= o.right && bottom <= o.bottom
    private fun IRect.overlaps(o: IRect) = !isEmpty() && !o.isEmpty() && x < o.right && o.x < right && y < o.bottom && o.y < bottom

    private fun textW(s: String, scale: Int = 1) = (s.sumOf { maxOf(1, BitmapFont.glyph(it).w) + 1 } - 1) * scale

    @Test fun pixel8ProLandscapeUsesIntegerScaleAndWideArena() {
        val l = FightLayout.compute(2992, 1344, LayoutMode.LANDSCAPE)
        assertEquals(LayoutMode.LANDSCAPE, l.mode)
        assertEquals(7, l.scale)
        assertEquals(428, l.w); assertEquals(192, l.h)
        assertTrue("upscaled buffer covers the surface", l.w * l.scale >= 2992 && l.h * l.scale >= 1344)
        assertEquals(IRect(0, 0, 428, 192), l.scene)
        assertTrue(l.playerHud.right < l.timerBox.x && l.timerBox.right < l.opponentHud.x)
        assertTrue("callout is an in-scene lower third", l.callout.y > l.scene.cy && !l.calloutOutsideScene)
        assertTrue("attack instructions leave the player's gloves visible, even during a right slip",
            l.callout.x >= l.playerBaseX + 40 + 14)
    }

    @Test fun portraitStacksScoreboardSceneAndUsableLowerArea() {
        val l = FightLayout.compute(1344, 2992, LayoutMode.LANDSCAPE)
        assertEquals(LayoutMode.PORTRAIT, l.mode)
        assertEquals(192, l.w)
        // Mirrored scoreboard on its own band: YOU left, clock centre, opponent right.
        assertTrue(l.playerHud.right <= l.timerBox.x && l.timerBox.right <= l.opponentHud.x)
        assertTrue(l.boardOutsideScene && l.scene.y >= l.scoreboard.bottom)
        // Callout plate below the scene, then camera panel + info side by side.
        assertTrue(l.calloutOutsideScene && l.callout.y >= l.scene.bottom)
        assertTrue(l.skeletonPanel.y >= l.callout.bottom && l.infoPanel.x >= l.skeletonPanel.right)
        assertTrue(l.skeletonPanel.bottom <= l.h && l.infoPanel.bottom <= l.h)
        assertTrue(l.scene.h >= 150 && l.skeletonPanel.h >= 60)
        assertTrue(l.opponentFeetY in l.scene.y..l.scene.bottom)
    }

    @Test fun hudElementsStayInSafeAreaWithoutOverlapping() {
        for ((name, l) in layouts()) {
            val hud = listOf(l.playerHud, l.timerBox, l.opponentHud, l.callout, l.skeletonPanel, l.infoPanel, l.status).filter { !it.isEmpty() }
            for (r in hud + l.scoreboard) assertTrue("$name: $r outside safe ${l.safe}", r.inside(l.safe))
            for (i in hud.indices) for (j in i + 1 until hud.size) assertTrue("$name: ${hud[i]} overlaps ${hud[j]}", !hud[i].overlaps(hud[j]))
            for (r in listOf(l.playerHud, l.timerBox, l.opponentHud)) assertTrue("$name: $r not in board", r.inside(l.scoreboard))
            if (!l.scene.isEmpty()) {
                assertTrue("$name scene", l.scene.inside(IRect(0, 0, l.w, l.h)))
                assertTrue("$name feet", l.opponentFeetY in l.scene.y..l.scene.bottom)
            }
        }
    }

    @Test fun scoreboardAndCalloutAreLargeEnoughForTheirText() {
        for ((name, l) in layouts()) {
            assertTrue("$name mirrored huds", kotlin.math.abs(l.playerHud.w - l.opponentHud.w) <= 1)
            assertTrue("$name hud ${l.playerHud}", l.playerHud.w >= 56 && l.playerHud.h >= 26)
            val inner = l.timerBox.w - 4
            assertTrue("$name clock", textW("9:59", 2) <= inner && textW("RD 3/3") <= inner && textW("000000") <= inner && l.timerBox.h >= 34)
            assertEquals(name, FightLayout.CALLOUT_H, l.callout.h)
            val textArea = l.callout.w - 22 // badge + padding
            assertTrue("$name callout ${l.callout}", textW("<< SLIP", 2) <= textArea && textW("SLIP >> / LOW GUARD") <= textArea)
            assertTrue("$name status", l.status.isEmpty() || textW("PARTIAL VIEW") + 9 <= l.status.w)
            if (!l.skeletonPanel.isEmpty()) assertTrue("$name skeleton", l.skeletonPanel.h >= 40)
        }
    }

    @Test fun playerAndOpponentReadApartAndCalloutClearsTheOpponent() {
        val oppH = 128; val playerH = 110
        for ((name, l) in layouts()) {
            if (l.scene.isEmpty()) continue
            assertTrue("$name: player head below opponent waist", l.playerBaseY - playerH >= l.opponentFeetY - oppH / 2)
            if (!l.calloutOutsideScene) {
                val upperBody = IRect(l.opponentFeetX - 40, l.opponentFeetY - oppH + 8, 80, oppH / 2 - 8)
                assertTrue("$name: callout ${l.callout} hides opponent $upperBody", !l.callout.overlaps(upperBody))
            }
        }
    }

    @Test fun cutoutsPushHudInwardAndKeepTheClockCentred() {
        val plain = FightLayout.compute(1344, 2992, LayoutMode.PORTRAIT)
        val cut = FightLayout.compute(1344, 2992, LayoutMode.PORTRAIT, intArrayOf(0, 145, 0, 0))
        assertEquals(LayoutMode.PORTRAIT, cut.mode)
        assertTrue(cut.scoreboard.y > plain.scoreboard.y && cut.scoreboard.y >= cut.safe.y)
        val left = FightLayout.compute(2992, 1344, LayoutMode.LANDSCAPE, intArrayOf(145, 0, 0, 0))
        assertEquals(left.w / 2, left.timerBox.cx)
        assertTrue(left.playerHud.x >= left.safe.x && left.skeletonPanel.x >= left.safe.x)
    }

    @Test fun shortPortraitSurfacesFallBackToOverlayLayout() {
        val l = FightLayout.compute(1536, 2048, LayoutMode.PORTRAIT)
        assertEquals(LayoutMode.LANDSCAPE, l.mode)
        assertEquals(IRect(0, 0, l.w, l.h), l.scene)
        assertTrue("callout sits under the scoreboard", l.callout.y >= l.scoreboard.bottom && l.callout.bottom < l.opponentFeetY - 100)
    }

    @Test fun externalDisplayHasNoCameraPanelAndPhoneCompactHasNoScene() {
        val ext = FightLayout.compute(1280, 720, LayoutMode.SCENE_ONLY)
        assertEquals(320, ext.w); assertEquals(180, ext.h)
        assertTrue(ext.skeletonPanel.isEmpty())
        assertTrue(!ext.status.isEmpty() && ext.status.bottom <= ext.h)
        val compact = FightLayout.compute(2992, 1344, LayoutMode.COMPACT)
        assertTrue(compact.scene.isEmpty())
        assertTrue(compact.skeletonPanel.h > compact.h / 2)
        assertTrue(compact.calloutOutsideScene)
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

    @Test fun telegraphUrgencyAndSignatureAreSpelledOut() {
        val hook = Telegraph("Hook", Hand.LEFT, low = false, progress = 0.3f, isSignature = false)
        assertEquals("HOOK", TelegraphHints.calloutTitle(hook))
        assertEquals("WIND-UP", TelegraphHints.stageLabel(hook))
        assertEquals("NOW!", TelegraphHints.stageLabel(hook.copy(progress = 0.8f)))
        assertEquals("SPECIAL HOOK", TelegraphHints.calloutTitle(hook.copy(isSignature = true)))
    }
}
