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
 * LANDSCAPE / PORTRAIT = the phone running the whole game (arcade overlay vs stacked ringside layout;
 * a portrait surface too short for the stacked layout falls back to the overlay layout, reported as
 * LANDSCAPE); SCENE_ONLY = an external display (full scene + arcade HUD, no camera panel);
 * COMPACT = the phone while the game plays on an external display (HUD + large skeleton).
 */
enum class LayoutMode { LANDSCAPE, PORTRAIT, SCENE_ONLY, COMPACT }

/**
 * Pure layout math for one render target. Everything is drawn into a logical canvas of [w]x[h]
 * pixels, then upscaled by the integer [scale] (nearest neighbour) to the surface. The scale is
 * chosen so the short side is ~180 logical px (the art's native resolution); the long side adapts
 * to the aspect ratio, so wide phones get a wider arena instead of letterboxing.
 *
 * Scoreboard: [playerHud] (left, YOU) | [timerBox] (round, clock, score) | [opponentHud] (right),
 * all inside [scoreboard]. [callout] is the fixed telegraph/combo plate: outside the scene below
 * it in portrait/compact (always shown), a lower-third lane inside the scene in landscape (shown
 * only while an attack is telegraphed).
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
    /** Tracking / stats area outside the scene (portrait/compact); EMPTY = drawn in-scene. */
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
    /** Area clear of display cutouts (logical px). HUD elements stay inside it. */
    val safe: IRect = IRect(0, 0, w, h),
    /** Bounds of the whole scoreboard (player HUD + timer + opponent HUD). */
    val scoreboard: IRect = IRect.EMPTY,
    /** Telegraph / combo callout plate. */
    val callout: IRect = IRect.EMPTY,
    /** One-line tracking status label (in-scene layouts, whether or not the camera panel is shown); EMPTY = inside [infoPanel]. */
    val status: IRect = IRect.EMPTY,
) {
    /** True when the scoreboard sits on its own band above the scene (drawn as one plate). */
    val boardOutsideScene: Boolean get() = scene.isEmpty() || scoreboard.bottom <= scene.y

    /** True when [callout] is outside the scene and therefore always shown. */
    val calloutOutsideScene: Boolean get() = !callout.isEmpty() && (scene.isEmpty() || callout.y >= scene.bottom || callout.bottom <= scene.y)

    companion object {
        const val TARGET_SHORT_SIDE = 180
        const val CALLOUT_H = 30
        const val STATUS_W = 86
        private const val PORTRAIT_BOARD_H = 40
        private const val LANDSCAPE_HUD_H = 30
        private const val LANDSCAPE_TIMER_H = 38
        private const val TIMER_W = 46
        private const val LANDSCAPE_TIMER_W = 54
        private const val MIN_PORTRAIT_PANEL_H = 72
        private const val MIN_PORTRAIT_SCENE_H = 150

        fun scaleFor(pxW: Int, pxH: Int): Int = max(1, min(pxW, pxH) / TARGET_SHORT_SIDE)

        /**
         * [mode] LANDSCAPE/PORTRAIT is resolved from the actual aspect ratio (so either can be passed
         * for the phone). [insets] = safe insets in physical px (left, top, right, bottom).
         */
        fun compute(pxW: Int, pxH: Int, mode: LayoutMode, insets: IntArray = IntArray(4)): FightLayout {
            val s = scaleFor(pxW, pxH)
            val w = (pxW + s - 1) / s
            val h = (pxH + s - 1) / s
            fun inset(i: Int) = (insets.getOrElse(i) { 0 }.coerceAtLeast(0) + s - 1) / s
            val il = inset(0); val it = inset(1); val ir = inset(2); val ib = inset(3)
            val m = when (mode) {
                LayoutMode.LANDSCAPE, LayoutMode.PORTRAIT -> when {
                    h <= w -> LayoutMode.LANDSCAPE
                    stackedFits(w, h, it, ib) -> LayoutMode.PORTRAIT
                    else -> LayoutMode.LANDSCAPE
                }
                else -> mode
            }
            return when (m) {
                LayoutMode.LANDSCAPE, LayoutMode.SCENE_ONLY -> landscape(m, pxW, pxH, s, w, h, il, it, ir, ib)
                LayoutMode.PORTRAIT -> portrait(pxW, pxH, s, w, h, il, it, ir, ib)
                LayoutMode.COMPACT -> compact(pxW, pxH, s, w, h, il, it, ir, ib)
            }
        }

        private fun portraitReserve() = 3 + CALLOUT_H + 3 + MIN_PORTRAIT_PANEL_H + 3

        private fun stackedFits(w: Int, h: Int, it: Int, ib: Int) =
            h - it - ib - (3 + PORTRAIT_BOARD_H + 2) - portraitReserve() >= MIN_PORTRAIT_SCENE_H && w >= 150

        /** Mirrored broadcast scoreboard: YOU | clock | opponent, centred and symmetric about the cutouts. */
        private class Board(val board: IRect, val player: IRect, val timer: IRect, val opponent: IRect)

        private fun landscapeBoard(w: Int, top: Int, side: Int): Board {
            val timer = IRect(w / 2 - LANDSCAPE_TIMER_W / 2, top, LANDSCAPE_TIMER_W, LANDSCAPE_TIMER_H)
            val hudW = min(156, timer.x - 3 - side - 4)
            val player = IRect(timer.x - 3 - hudW, top, hudW, LANDSCAPE_HUD_H)
            val opp = IRect(timer.right + 3, top, hudW, LANDSCAPE_HUD_H)
            return Board(IRect(player.x, top, opp.right - player.x, timer.h), player, timer, opp)
        }

        private fun portraitBoard(w: Int, top: Int, il: Int, ir: Int): Board {
            val board = IRect(il + 2, top, w - il - ir - 4, PORTRAIT_BOARD_H)
            val timer = IRect(board.cx - TIMER_W / 2, top + 2, TIMER_W, board.h - 4)
            val player = IRect(board.x + 2, top + 2, timer.x - 2 - (board.x + 2), board.h - 4)
            val opp = IRect(timer.right + 2, top + 2, board.right - 2 - (timer.right + 2), board.h - 4)
            return Board(board, player, timer, opp)
        }

        private fun landscape(m: LayoutMode, pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val safe = IRect(il, it, w - il - ir, h - it - ib)
            val side = max(il, ir)
            val b = landscapeBoard(w, it + 3, side)
            val panelH = (h * 0.40f).toInt()
            val panelW = (panelH * 0.78f).toInt()
            val skel = if (m == LayoutMode.SCENE_ONLY) IRect.EMPTY else IRect(il + 4, h - ib - panelH - 4, panelW, panelH)
            val status = if (skel.isEmpty()) IRect(il + 4, h - ib - 12, STATUS_W, 9) else IRect(skel.x, skel.y - 11, STATUS_W, 9)
            // Lower-third callout lane, clear of the camera panel (status label sits above it) or bottom status.
            val reserve = (if (skel.isEmpty()) STATUS_W else skel.w) + 6
            val cw = min(168, w - 2 * (side + 4 + reserve))
            val freeX = il + 4 + reserve
            // A centred lower third hides the player's gloves on wide phones. Use the far corner when it fits.
            val rightEdge = safe.right - 4
            val besidePlayer = min(168, rightEdge - (w / 2 + 40 + 14 + 4))
            val callout = when {
                besidePlayer >= 136 -> IRect(rightEdge - besidePlayer, h - ib - 4 - CALLOUT_H, besidePlayer, CALLOUT_H)
                cw >= 136 -> IRect(w / 2 - cw / 2, h - ib - 4 - CALLOUT_H, cw, CALLOUT_H)
                w > h && w - ir - 4 - freeX >= 136 -> IRect(freeX, h - ib - 4 - CALLOUT_H, min(168, w - ir - 4 - freeX), CALLOUT_H)
                else -> {
                    // Portrait-ish overlay: lane just under the scoreboard, above the opponent's head.
                    val lw = min(200, w - 2 * side - 8)
                    IRect(w / 2 - lw / 2, b.board.bottom + 3, lw, CALLOUT_H)
                }
            }
            return FightLayout(
                mode = m, pxW = pxW, pxH = pxH, scale = s, w = w, h = h, scene = IRect(0, 0, w, h),
                playerHud = b.player, opponentHud = b.opponent, timerBox = b.timer, skeletonPanel = skel, infoPanel = IRect.EMPTY,
                opponentFeetX = w / 2, opponentFeetY = (h * (if (h > w) 0.92f else 0.89f)).toInt(),
                // Player sprite sits low so his head stays below the opponent's waist.
                playerBaseX = w / 2, playerBaseY = h + 26 * h / 180,
                refereeX = min(w - 34, w / 2 + 96), refereeFeetY = (h * 0.84f).toInt(),
                bannerScale = max(2, h / 64),
                safe = safe, scoreboard = b.board, callout = callout, status = status,
            )
        }

        private fun portrait(pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val safe = IRect(il, it, w - il - ir, h - it - ib)
            val b = portraitBoard(w, it + 3, il, ir)
            val sceneTop = b.board.bottom + 2
            val sceneH = (h - ib - sceneTop - portraitReserve()).coerceIn(MIN_PORTRAIT_SCENE_H, max(MIN_PORTRAIT_SCENE_H, (w * 1.36f).toInt()))
            val scene = IRect(0, sceneTop, w, sceneH)
            val callout = IRect(il + 4, scene.bottom + 3, w - il - ir - 8, CALLOUT_H)
            val panelTop = callout.bottom + 3
            val panelH = max(40, h - ib - panelTop - 3)
            val panelW = min((panelH * 0.78f).toInt(), w / 2 - 6)
            val skel = IRect(il + 4, panelTop, panelW, panelH)
            val info = IRect(skel.right + 4, panelTop, w - ir - 4 - skel.right - 4, panelH)
            return FightLayout(
                mode = LayoutMode.PORTRAIT, pxW = pxW, pxH = pxH, scale = s, w = w, h = h, scene = scene,
                playerHud = b.player, opponentHud = b.opponent, timerBox = b.timer, skeletonPanel = skel, infoPanel = info,
                opponentFeetX = w / 2, opponentFeetY = scene.y + (sceneH * 0.82f).toInt(),
                playerBaseX = w / 2, playerBaseY = scene.bottom + 22,
                refereeX = w - 22, refereeFeetY = scene.y + (sceneH * 0.80f).toInt(),
                bannerScale = 2,
                safe = safe, scoreboard = b.board, callout = callout,
            )
        }

        private fun compact(pxW: Int, pxH: Int, s: Int, w: Int, h: Int, il: Int, it: Int, ir: Int, ib: Int): FightLayout {
            val safe = IRect(il, it, w - il - ir, h - it - ib)
            val top = it + 3
            return if (h > w) {
                val b = portraitBoard(w, top, il, ir)
                val callout = IRect(il + 4, b.board.bottom + 4, w - il - ir - 8, CALLOUT_H)
                val panelTop = callout.bottom + 4
                val skel = IRect(il + 8, panelTop, w - 16 - il - ir, max(40, h - ib - panelTop - 52))
                val info = IRect(il + 4, skel.bottom + 4, w - 8 - il - ir, max(10, h - ib - skel.bottom - 8))
                FightLayout(LayoutMode.COMPACT, pxW, pxH, s, w, h, IRect.EMPTY, b.player, b.opponent, b.timer, skel, info,
                    w / 2, h, w / 2, h, w, h, 2, safe = safe, scoreboard = b.board, callout = callout)
            } else {
                val b = landscapeBoard(w, top, max(il, ir))
                fun panels(panelTop: Int): Pair<IRect, IRect> {
                    val panelH = max(40, h - ib - panelTop - 4)
                    val panelW = (panelH * 0.78f).toInt()
                    val skel = IRect(w / 2 - panelW / 2, panelTop, panelW, panelH)
                    return skel to IRect(skel.right + 6, panelTop, max(10, w - ir - 4 - skel.right - 6), panelH)
                }
                val panelTop = b.board.bottom + 4
                val (skel0, info0) = panels(panelTop)
                val leftW = skel0.x - 6 - (il + 4)
                // Callout beside the camera panel (left column, else above the info column), else a strip under the board.
                val (callout, skel, infoBelow) = when {
                    leftW >= 136 -> Triple(IRect(il + 4, panelTop, leftW, CALLOUT_H), skel0, info0)
                    info0.w >= 136 -> Triple(IRect(info0.x, panelTop, info0.w, CALLOUT_H), skel0,
                        IRect(info0.x, panelTop + CALLOUT_H + 4, info0.w, max(10, info0.bottom - panelTop - CALLOUT_H - 4)))
                    else -> {
                        val co = IRect(w / 2 - (w - 2 * max(il, ir) - 8) / 2, panelTop, w - 2 * max(il, ir) - 8, CALLOUT_H)
                        val (sk, inf) = panels(co.bottom + 4)
                        Triple(co, sk, inf)
                    }
                }
                FightLayout(LayoutMode.COMPACT, pxW, pxH, s, w, h, IRect.EMPTY, b.player, b.opponent, b.timer, skel, infoBelow,
                    w / 2, h, w / 2, h, w, h, 2, safe = safe, scoreboard = b.board, callout = callout)
            }
        }
    }
}
