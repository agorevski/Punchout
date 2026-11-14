package com.agorevski.haymaker.render

import kotlin.math.max
import kotlin.math.min

/** Integer rect in logical (low-res) pixels. */
data class IRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h
    val cx: Int get() = x + w / 2
    val cy: Int get() = y + h / 2
    fun isEmpty() = w <= 0 || h <= 0

    companion object { val EMPTY = IRect(0, 0, 0, 0) }
}

/**
 * What a render target shows:
 * LANDSCAPE / PORTRAIT = the phone running the whole game (classic arcade vs redesigned vertical);
 * SCENE_ONLY = an external display (full scene + arcade HUD, no camera panel);
 * COMPACT = the phone while the game plays on an external display (HUD + large skeleton).
 */
enum class LayoutMode { LANDSCAPE, PORTRAIT, SCENE_ONLY, COMPACT }

/**
 * Pure layout math for one render target. Everything is drawn into a logical canvas of [w]x[h]
 * pixels, then upscaled by the integer [scale] (nearest neighbour) to the surface. The scale is
 * chosen so the short side is ~180 logical px (the art's native resolution); the long side adapts
 * to the aspect ratio, so wide phones get a wider arena instead of letterboxing.
 */
data class FightLayout(
    val mode: LayoutMode,
    val pxW: Int,
    val pxH: Int,
    val scale: Int,
    val w: Int,
    val h: Int,
    /** Area the arena scene is drawn into (arena bitmaps are generated at exactly this size). */
    val scene: IRect,
    val playerHud: IRect,
    val opponentHud: IRect,
    val timerBox: IRect,
    /** Camera skeleton panel (logical px; the skeleton itself is drawn at native resolution). */
    val skeletonPanel: IRect,
    /** Combo counter / status area outside the scene (portrait/compact); EMPTY = drawn in-scene. */
    val infoPanel: IRect,
    /** Opponent feet position (logical, absolute). */
    val opponentFeetX: Int,
    val opponentFeetY: Int,
    /** Player sprite bottom-centre (logical, absolute). */
    val playerBaseX: Int,
    val playerBaseY: Int,
    val refereeX: Int,
    val refereeFeetY: Int,
    /** Integer multiplier for large banner text. */
    val bannerScale: Int,
) {
    companion object {
        const val TARGET_SHORT_SIDE = 180

        fun scaleFor(pxW: Int, pxH: Int): Int = max(1, min(pxW, pxH) / TARGET_SHORT_SIDE)

        /**
         * [mode] LANDSCAPE/PORTRAIT is resolved from the actual aspect ratio (so either can be passed
         * for the phone). [insets] = safe insets in physical px (left, top, right, bottom).
         */
        fun compute(pxW: Int, pxH: Int, mode: LayoutMode, insets: IntArray = IntArray(4)): FightLayout {
            val s = scaleFor(pxW, pxH)
            val w = (pxW + s - 1) / s
            val h = (pxH + s - 1) / s
            fun inset(i: Int) = (insets.getOrElse(i) { 0 } + s - 1) / s
            val il = inset(0); val it = inset(1); val ir = inset(2); val ib = inset(3)
            val m = when (mode) {
                LayoutMode.LANDSCAPE, LayoutMode.PORTRAIT -> if (h > w) LayoutMode.PORTRAIT else LayoutMode.LANDSCAPE
                else -> mode
            }
            return when (m) {
                LayoutMode.LANDSCAPE, LayoutMode.SCENE_ONLY -> landscape(m, pxW, pxH, s, w, h, il, it, ir, ib)
                LayoutMode.PORTRAIT -> portrait(pxW, pxH, s, w, h, il, it, ir, ib)
                LayoutMode.COMPACT -> compact(pxW, pxH, s, w, h, il, it, ir, ib)
            }
        }

        private fun landscape(m: LayoutMode, pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val top = 3 + it
            val hudW = min(150, (w - 60) / 2 - 6 - max(il, ir))
            val playerHud = IRect(4 + il, top, hudW, 22)
            val oppHud = IRect(w - 4 - ir - hudW, top, hudW, 22)
            val timer = IRect(w / 2 - 22, top, 44, 24)
            val panelH = (h * 0.40f).toInt()
            val panelW = (panelH * 0.78f).toInt()
            val skel = if (m == LayoutMode.SCENE_ONLY) IRect.EMPTY else IRect(4 + il, h - ib - panelH - 4, panelW, panelH)
            return FightLayout(
                mode = m, pxW = pxW, pxH = pxH, scale = s, w = w, h = h, scene = IRect(0, 0, w, h),
                playerHud = playerHud, opponentHud = oppHud, timerBox = timer, skeletonPanel = skel, infoPanel = IRect.EMPTY,
                opponentFeetX = w / 2, opponentFeetY = (h * 0.89f).toInt(),
                playerBaseX = w / 2, playerBaseY = h + 18 * h / 180,
                refereeX = min(w - 34, w / 2 + 96), refereeFeetY = (h * 0.84f).toInt(),
                bannerScale = max(2, h / 64),
            )
        }

        private fun portrait(pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val top = 3 + it
            val timerW = 42
            val hudW = w - 8 - il - ir - timerW - 4
            val playerHud = IRect(4 + il, top, hudW, 20)
            val oppHud = IRect(4 + il, top + 23, hudW, 20)
            val timer = IRect(w - 4 - ir - timerW, top, timerW, 43)
            val sceneTop = top + 48
            val sceneH = min(max(190, h - sceneTop - 104 - ib), (w * 1.45f).toInt())
            val scene = IRect(0, sceneTop, w, sceneH)
            val panelTop = scene.bottom + 4
            val panelH = max(40, h - ib - panelTop - 4)
            val panelW = min((panelH * 0.78f).toInt(), w / 2 - 6)
            val skel = IRect(4 + il, panelTop, panelW, panelH)
            val info = IRect(skel.right + 4, panelTop, w - ir - 4 - skel.right - 4, panelH)
            return FightLayout(
                mode = LayoutMode.PORTRAIT, pxW = pxW, pxH = pxH, scale = s, w = w, h = h, scene = scene,
                playerHud = playerHud, opponentHud = oppHud, timerBox = timer, skeletonPanel = skel, infoPanel = info,
                opponentFeetX = w / 2, opponentFeetY = scene.y + (sceneH * 0.84f).toInt(),
                playerBaseX = w / 2, playerBaseY = scene.bottom + 8,
                refereeX = w - 22, refereeFeetY = scene.y + (sceneH * 0.80f).toInt(),
                bannerScale = 2,
            )
        }

        private fun compact(pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val top = 3 + it
            return if (h > w) {
                val timerW = 42
                val hudW = w - 8 - il - ir - timerW - 4
                val playerHud = IRect(4 + il, top, hudW, 20)
                val oppHud = IRect(4 + il, top + 23, hudW, 20)
                val timer = IRect(w - 4 - ir - timerW, top, timerW, 43)
                val panelTop = top + 64
                val skel = IRect(8 + il, panelTop, w - 16 - il - ir, max(40, h - ib - panelTop - 48))
                val info = IRect(4 + il, skel.bottom + 4, w - 8 - il - ir, max(10, h - ib - skel.bottom - 8))
                FightLayout(LayoutMode.COMPACT, pxW, pxH, s, w, h, IRect.EMPTY, playerHud, oppHud, timer, skel, info,
                    w / 2, h, w / 2, h, w, h, 2)
            } else {
                val hudW = min(150, (w - 60) / 2 - 6 - max(il, ir))
                val playerHud = IRect(4 + il, top, hudW, 22)
                val oppHud = IRect(w - 4 - ir - hudW, top, hudW, 22)
                val timer = IRect(w / 2 - 22, top, 44, 24)
                val panelTop = top + 40
                val panelH = max(40, h - ib - panelTop - 4)
                val panelW = (panelH * 0.78f).toInt()
                val skel = IRect(w / 2 - panelW / 2, panelTop, panelW, panelH)
                val info = IRect(skel.right + 6, panelTop, max(10, w - ir - 4 - skel.right - 6), panelH)
                FightLayout(LayoutMode.COMPACT, pxW, pxH, s, w, h, IRect.EMPTY, playerHud, oppHud, timer, skel, info,
                    w / 2, h, w / 2, h, w, h, 2)
            }
        }
    }
}
