package com.agorevski.haymaker.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightPhase
import com.agorevski.haymaker.game.FightSnapshot
import com.agorevski.haymaker.game.FighterStatus
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.game.Telegraph
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PlayerPose
import com.agorevski.haymaker.ui.components.SkeletonPainter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything the renderer needs for one frame (filled by the game loop; read-only while drawing). */
class FrameInput {
    var snap: FightSnapshot? = null
    lateinit var opponent: OpponentProfile
    var playerName: String = "YOU"
    var fx: FxSystem = FxSystem()
    /** Time into our intro card (ms), or -1 when not showing it. */
    var introMs: Long = -1
    /** Time since the fight ended (ms), or -1. */
    var endedMs: Long = -1
    var ghostPlayer = 1f
    var ghostOpponent = 1f
    var showSkeleton = true
    var showDebug = false
    var reduceFlashing = false
    var landmarks: List<Landmark> = emptyList()
    var imageW = 480
    var imageH = 640
    var tracking: TrackingState? = null
    var debugLines: List<String> = emptyList()
    var externalActive = false
    var demo = false
    var leagueName: String = ""
    var timeMs = 0L
    var quality = 2
    /** Short live stat lines for the portrait/compact info panel. */
    var statLines: List<String> = emptyList()
}

/**
 * Draws the fight into a low-resolution offscreen bitmap (arena → crowd → ropes → opponent →
 * referee → player → effects → HUD/overlays), upscales it to the surface with nearest-neighbour
 * filtering, then draws the camera skeleton at native resolution. One instance per render target
 * (phone, external display); all calls on the render thread.
 */
class FightRenderer(private val assets: FightAssets) {
    private var buffer: Bitmap? = null
    private var bc: Canvas? = null
    private val src = Rect()
    private val dstF = RectF()
    private val r = Rect()
    private val rf = RectF()
    private val path = Path()
    private val text get() = assets.text

    private val blit = Paint().apply { isFilterBitmap = false; isAntiAlias = false; isDither = false }
    private val sprite = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val fill = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }
    private val stroke = Paint().apply { isAntiAlias = false; style = Paint.Style.STROKE; strokeWidth = 1f }
    private val whiteFlash = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_ATOP)
    private val softFlash = PorterDuffColorFilter(0x90FFFFFF.toInt(), PorterDuff.Mode.SRC_ATOP)
    private val hurtTint = LightingColorFilter(0xFFFFB0B0.toInt(), 0x00400000)
    private val shadowTint = PorterDuffColorFilter(0x66000000, PorterDuff.Mode.SRC_IN)
    private val skeleton = SkeletonPainter()
    private val nativePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Resolved per frame for effect anchors.
    private var oppCx = 0; private var oppTop = 0; private var oppH = 128
    private var plCx = 0; private var plTop = 0; private var plH = 110
    private var lastCount: Int? = null
    private var countChangedAt = 0L
    private var lastBanner: String? = null
    private var bannerChangedAt = 0L

    val logicalSize: String get() = buffer?.let { "${it.width}x${it.height}" } ?: "-"

    private fun ensureBuffer(w: Int, h: Int): Canvas {
        val b = buffer
        if (b == null || b.width != w || b.height != h) {
            b?.recycle()
            val nb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            buffer = nb; bc = Canvas(nb)
        }
        return bc!!
    }

    fun release() { buffer?.recycle(); buffer = null; bc = null }

    fun draw(out: Canvas, L: FightLayout, f: FrameInput) {
        val c = ensureBuffer(L.w, L.h)
        val snap = f.snap ?: return
        curLayout = L
        c.drawColor(0xFF0B0B1A.toInt())
        if (L.mode == LayoutMode.COMPACT) {
            drawCompactBackground(c, L, f)
        } else {
            c.save()
            c.clipRect(L.scene.x, L.scene.y, L.scene.right, L.scene.bottom)
            c.translate(f.fx.shakeX.roundToInt().toFloat(), f.fx.shakeY.roundToInt().toFloat())
            drawScene(c, L, f, snap)
            c.restore()
            drawScreenFx(c, L, f)
        }
        drawHud(c, L, f, snap)
        drawOverlays(c, L, f, snap)

        src.set(0, 0, L.w, L.h)
        dstF.set(0f, 0f, (L.w * L.scale).toFloat(), (L.h * L.scale).toFloat())
        out.drawColor(Color.BLACK)
        out.drawBitmap(buffer!!, src, dstF, blit)
        drawNative(out, L, f, snap)
    }

    // ------------------------------------------------------------------ scene

    private fun drawScene(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val sc = L.scene
        val layers = assets.scene(sc.w, sc.h) ?: assets.anyScene()
        if (layers != null) {
            r.set(sc.x, sc.y, sc.right, sc.bottom)
            c.drawBitmap(layers.arena, null, r, sprite)
            val kx = sc.w.toFloat() / layers.w; val ky = sc.h.toFloat() / layers.h
            val a = layers.crowdArea
            val ex = f.fx.excitement
            val lvl = when { ex > 0.72f -> 2; ex > 0.38f -> 1; else -> 0 }
            val frameMs = when (f.quality) { 0 -> Long.MAX_VALUE; 1 -> 260L; else -> (190 - 90 * ex).toLong() }
            val frame = if (frameMs == Long.MAX_VALUE) 0 else ((f.timeMs / frameMs) % 8).toInt()
            r.set(sc.x + (a[0] * kx).toInt(), sc.y + (a[1] * ky).toInt(), sc.x + ((a[0] + a[2]) * kx).toInt(), sc.y + ((a[1] + a[3]) * ky).toInt())
            c.drawBitmap(layers.crowd[lvl][frame], null, r, sprite)
            // Camera flash bulbs.
            for (b in f.fx.bulbs) {
                val bx = r.left + (b.fx * r.width()).toInt(); val by = r.top + (b.fy * r.height() * 0.8f).toInt()
                val al = (255 * (1f - b.age / 140f)).toInt().coerceIn(0, 255)
                fill.color = Color.argb(al, 255, 255, 240)
                c.drawRect(bx - 1f, by.toFloat(), bx + 2f, by + 1f, fill)
                c.drawRect(bx.toFloat(), by - 1f, bx + 1f, by + 2f, fill)
                if (b.age < 60) { fill.color = Color.argb(al / 3, 255, 255, 220); c.drawRect(bx - 2f, by - 2f, bx + 3f, by + 3f, fill) }
            }
            layers.foreground?.let { r.set(sc.x, sc.y, sc.right, sc.bottom); c.drawBitmap(it, null, r, sprite) }
        }
        drawOpponent(c, L, f, s)
        drawReferee(c, L, f, s)
        drawPlayer(c, L, f, s)
        drawEffects(c, f)
        drawTelegraphHint(c, L, f, s)
        drawTaunt(c, L, f, s)
    }

    private fun frameOf(arr: Array<Bitmap>, i: Int) = arr[((i % arr.size) + arr.size) % arr.size]

    private fun drawOpponent(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val frames = assets.opponent[s.opponentPose] ?: assets.opponent[OpponentPose.IDLE] ?: return
        val bmp = frameOf(frames, s.opponentPoseFrame)
        // Engine offsets are in the opponent's anatomical frame: negative = his left = screen-right.
        val dx = (-s.opponentOffsetX * 26f).roundToInt()
        val dy = (s.opponentOffsetY * 6f).roundToInt()
        val x = L.opponentFeetX - bmp.width / 2 + dx
        val y = L.opponentFeetY - bmp.height + dy
        oppCx = x + bmp.width / 2; oppTop = y; oppH = bmp.height
        // Ground shadow.
        fill.color = 0x55000000
        rf.set(oppCx - bmp.width * 0.34f, L.opponentFeetY - 4f, oppCx + bmp.width * 0.34f, L.opponentFeetY + 3f)
        c.drawOval(rf, fill)
        drawKoBurst(c, f)
        val tele = s.telegraph
        sprite.colorFilter = when {
            f.fx.opponentFlashMs > 0 -> if (f.reduceFlashing) softFlash else whiteFlash
            tele != null && s.phase == FightPhase.FIGHTING -> glintFilter(tele, f)
            else -> null
        }
        c.drawBitmap(bmp, x.toFloat(), y.toFloat(), sprite)
        sprite.colorFilter = null
    }

    private fun glintFilter(t: Telegraph, f: FrameInput): LightingColorFilter {
        val pulse = 0.5f + 0.5f * sin(f.timeMs / 45.0).toFloat()
        val k = (0.25f + 0.75f * t.progress) * (if (f.reduceFlashing) 0.5f else 1f) * (0.4f + 0.6f * pulse)
        val add = if (t.isSignature) Color.rgb((110 * k).toInt(), (30 * k).toInt(), (140 * k).toInt())
        else Color.rgb((120 * k).toInt(), (70 * k).toInt(), 0)
        return LightingColorFilter(0xFFFFFFFF.toInt(), add)
    }

    private fun drawReferee(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val ref = assets.referee
        val frame = when {
            s.phase == FightPhase.KNOCKDOWN_COUNT -> 2 + ((s.countdownNumber ?: 0) % 2)
            s.phase == FightPhase.ROUND_START && s.announcerText == "FIGHT!" -> 4
            s.phase == FightPhase.ENDED && s.outcome != FightOutcome.DRAW -> 5
            else -> ((f.timeMs / 520) % 2).toInt()
        }.coerceAtMost(ref.size - 1)
        val bmp = ref[frame]
        val counting = s.phase == FightPhase.KNOCKDOWN_COUNT
        val cx = if (counting) (L.refereeX + (L.opponentFeetX + 70)) / 2 else L.refereeX
        c.drawBitmap(bmp, (cx - bmp.width / 2).toFloat(), (L.refereeFeetY - bmp.height).toFloat(), sprite)
    }

    private fun drawPlayer(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val frames = assets.player[s.playerPose] ?: assets.player[PlayerPose.IDLE] ?: return
        val bmp = frameOf(frames, s.playerPoseFrame)
        var dx = 0; var dy = 0
        when (s.playerPose) {
            PlayerPose.SLIP_LEFT -> dx = -14
            PlayerPose.SLIP_RIGHT -> dx = 14
            PlayerPose.DUCK -> dy = 14
            PlayerPose.HIT -> dy = 3
            PlayerPose.KNOCKDOWN -> dy = 20
            else -> {}
        }
        val x = L.playerBaseX - bmp.width / 2 + dx
        val y = L.playerBaseY - bmp.height + dy
        plCx = x + bmp.width / 2; plTop = y; plH = bmp.height
        sprite.alpha = if (s.phase == FightPhase.INTRO) 255 else 205
        sprite.colorFilter = if (f.fx.hurt > 0.45f) hurtTint else null
        c.drawBitmap(bmp, x.toFloat(), y.toFloat(), sprite)
        sprite.alpha = 255; sprite.colorFilter = null
        if (f.fx.blockShieldMs > 0) {
            val a = (f.fx.blockShieldMs / 220f * 160).toInt()
            stroke.color = Color.argb(a, 120, 210, 255); stroke.strokeWidth = 2f
            rf.set(plCx - 30f, plTop + 2f, plCx + 30f, plTop + 40f)
            c.drawArc(rf, 200f, 140f, false, stroke)
            stroke.strokeWidth = 1f
        }
    }

    private fun anchorX(a: Anchor, L: FightLayout) = when (a) {
        Anchor.OPP_HEAD, Anchor.OPP_BODY -> oppCx
        Anchor.PLAYER_HEAD -> plCx
        Anchor.SCENE_CENTER, Anchor.SCENE_TOP -> L.scene.cx
    }

    private fun anchorY(a: Anchor, L: FightLayout) = when (a) {
        Anchor.OPP_HEAD -> oppTop + (oppH * 0.2f).toInt()
        Anchor.OPP_BODY -> oppTop + (oppH * 0.55f).toInt()
        Anchor.PLAYER_HEAD -> plTop + (plH * 0.22f).toInt()
        Anchor.SCENE_CENTER -> L.scene.cy
        Anchor.SCENE_TOP -> L.scene.y + L.scene.h / 4
    }

    private var curLayout: FightLayout? = null

    private fun drawEffects(c: Canvas, f: FrameInput) {
        val L = curLayout ?: return
        for (e in f.fx.sprites) {
            val frames = assets.effects[e.name] ?: continue
            val idx = if (e.loop) (e.age / e.frameMs) % frames.size else min(frames.size - 1, e.age / e.frameMs)
            val b = frames[idx]
            val w = b.width * e.scale; val h = b.height * e.scale
            val cx = anchorX(e.anchor, L) + e.dx.roundToInt(); val cy = anchorY(e.anchor, L) + e.dy.roundToInt()
            r.set(cx - w / 2, cy - h / 2, cx - w / 2 + w, cy - h / 2 + h)
            val fade = e.lifeMs - e.age
            sprite.alpha = if (fade < 120) (255 * fade / 120).coerceIn(0, 255) else 255
            c.drawBitmap(b, null, r, sprite)
        }
        sprite.alpha = 255
        for (t in f.fx.texts) {
            val cx = anchorX(t.anchor, L) + t.dx.roundToInt(); val y = anchorY(t.anchor, L) + t.dy.roundToInt()
            val pop = if (t.age < 90) 1 else 0
            val a = if (t.lifeMs - t.age < 150) ((t.lifeMs - t.age) * 255 / 150).coerceIn(0, 255) else 255
            val col = (t.color and 0x00FFFFFF) or (a shl 24)
            text.drawCentered(c, t.text, cx, y, col, t.scale + pop, outlined = true, outline = (a shl 24))
        }
    }

    private fun drawKoBurst(c: Canvas, f: FrameInput) {
        val ms = f.fx.koBurstMs
        if (ms < 0) return
        val grow = min(1f, ms / 400f)
        val rot = ms / 2600.0 * (if (f.reduceFlashing) 0.3 else 1.0)
        val cx = oppCx.toFloat(); val cy = (oppTop + oppH * 0.35f)
        val radius = 260f * grow
        val n = 16
        fill.color = if (f.reduceFlashing) 0x40FFD040 else 0x70FFD040
        for (i in 0 until n step 2) {
            val a0 = rot + i * 2 * PI / n; val a1 = rot + (i + 1) * 2 * PI / n
            path.reset(); path.moveTo(cx, cy)
            path.lineTo(cx + (cos(a0) * radius).toFloat(), cy + (sin(a0) * radius).toFloat())
            path.lineTo(cx + (cos(a1) * radius).toFloat(), cy + (sin(a1) * radius).toFloat())
            path.close()
            c.drawPath(path, fill)
        }
    }

    private fun drawTelegraphHint(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val t = s.telegraph ?: return
        if (s.phase != FightPhase.FIGHTING) return
        val blink = (f.timeMs / 110) % 2 == 0L
        val col = if (t.isSignature) 0xFFFF60FF.toInt() else if (t.progress > 0.6f) 0xFFFF4040.toInt() else 0xFFFFD040.toInt()
        // The opponent's LEFT hand is on screen-right (he faces us).
        val sides = TelegraphHints.incomingScreenSide(t)?.let { intArrayOf(it) } ?: intArrayOf(-1, 1)
        val y = if (t.low) oppTop + (oppH * 0.58f).toInt() else oppTop + (oppH * 0.24f).toInt()
        val hint = TelegraphHints.dodgeHint(t)
        val a = (150 + 105 * t.progress).toInt().coerceIn(0, 255)
        for (sd in sides) {
            val x = oppCx + sd * (oppH * 0.42f).toInt()
            val chevron = if (sd > 0) "<" else ">"
            if (blink || t.progress < 0.5f) {
                text.drawCentered(c, "!", x + sd * 10, y - 10, col, 2, outlined = true)
                text.drawCentered(c, chevron + chevron, x, y + 6, col, 2, outlined = true)
            }
            if (hint != null && sd == sides[0]) {
                val hx = (x + sd * 8).coerceIn(L.scene.x + text.width(hint) / 2 + 3, L.scene.right - text.width(hint) / 2 - 3)
                text.drawCentered(c, hint, hx, y + 24, (a shl 24) or 0xFFFFFF, 1, outlined = true, outline = a shl 24)
            }
        }
    }

    private fun drawTaunt(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val msg = s.tauntText ?: return
        if (s.phase == FightPhase.INTRO || f.introMs >= 0) return
        if (s.phase == FightPhase.ENDED && (f.endedMs < 1200)) return
        val maxW = min(120, L.scene.w / 2 - 12)
        val lines = text.wrap(msg, maxW)
        val bw = (lines.maxOfOrNull { text.width(it) } ?: 0) + 8
        val bh = lines.size * 9 + 6
        var bx = oppCx - oppH / 3 - bw
        if (bx < L.scene.x + 4) bx = oppCx + oppH / 3
        bx = bx.coerceIn(L.scene.x + 2, L.scene.right - bw - 2)
        val by = if (s.phase == FightPhase.ENDED) min(L.scene.bottom - bh - 16, L.scene.y + L.scene.h / 2 + 8 * L.bannerScale + 6) else max(L.scene.y + 30, oppTop + 4)
        fill.color = 0xFFFFFFFF.toInt(); c.drawRect(bx.toFloat(), by.toFloat(), (bx + bw).toFloat(), (by + bh).toFloat(), fill)
        stroke.color = 0xFF000000.toInt(); c.drawRect(bx + 0.5f, by + 0.5f, bx + bw - 0.5f, by + bh - 0.5f, stroke)
        // Tail toward the opponent's mouth.
        val tailX = if (bx < oppCx) bx + bw else bx
        val dir = if (bx < oppCx) 1 else -1
        path.reset(); path.moveTo(tailX.toFloat(), by + 4f); path.lineTo(tailX + dir * 7f, by + 9f); path.lineTo(tailX.toFloat(), by + 10f); path.close()
        fill.color = 0xFFFFFFFF.toInt(); c.drawPath(path, fill)
        lines.forEachIndexed { i, l -> text.draw(c, l, bx + 4, by + 4 + i * 9, 0xFF101018.toInt(), 1, shadow = 0) }
    }

    private fun drawScreenFx(c: Canvas, L: FightLayout, f: FrameInput) {
        val sc = L.scene
        if (f.fx.hurt > 0f) {
            for (i in 0 until 4) {
                val a = (f.fx.hurt * (110 - i * 25)).toInt().coerceIn(0, 255)
                fill.color = Color.argb(a, 200, 0, 0)
                val t = i * 3f
                c.drawRect(sc.x + t, sc.y + t, sc.right - t, sc.y + t + 3, fill)
                c.drawRect(sc.x + t, sc.bottom - t - 3, sc.right - t, sc.bottom - t, fill)
                c.drawRect(sc.x + t, sc.y + t, sc.x + t + 3, sc.bottom - t, fill)
                c.drawRect(sc.right - t - 3, sc.y + t, sc.right - t, sc.bottom - t, fill)
            }
        }
        if (f.fx.flash > 0f && !f.reduceFlashing) {
            fill.color = Color.argb((f.fx.flash * 200).toInt().coerceIn(0, 255), 255, 255, 255)
            c.drawRect(sc.x.toFloat(), sc.y.toFloat(), sc.right.toFloat(), sc.bottom.toFloat(), fill)
        }
    }

    // ------------------------------------------------------------------ HUD

    private fun drawHud(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val portraitLike = L.playerHud.w < 150 && L.timerBox.h > 30
        fighterHud(c, L.playerHud, f.playerName.uppercase().take(12), s.player, f.ghostPlayer, alignRight = false, color = 0xFF5CC8FF.toInt())
        fighterHud(c, L.opponentHud, f.opponent.name.uppercase().substringBefore(' ').take(12), s.opponent, f.ghostOpponent,
            alignRight = !portraitLike, color = 0xFFFF6060.toInt())
        // Timer / round / score
        val tb = L.timerBox
        panel(c, tb, 0xFFFFD23F.toInt())
        val secs = ((s.roundTimeLeftMs + 999) / 1000).toInt()
        val timeStr = "%d:%02d".format(secs / 60, secs % 60)
        val urgent = s.phase == FightPhase.FIGHTING && secs <= 10 && (f.timeMs / 250) % 2 == 0L
        text.drawCentered(c, "R${s.round}/${s.maxRounds}", tb.cx, tb.y + 3, 0xFFFFD23F.toInt())
        text.drawCentered(c, timeStr, tb.cx, tb.y + 12, if (urgent) 0xFFFF4040.toInt() else 0xFFFFFFFF.toInt())
        if (tb.h > 30) {
            text.drawCentered(c, "SCORE", tb.cx, tb.y + 23, 0xFF8A8AA8.toInt())
            text.drawCentered(c, s.score.toString(), tb.cx, tb.y + 32, 0xFFFFFFFF.toInt())
        } else {
            val sc = "%06d".format(s.score)
            text.drawCentered(c, sc, tb.cx, tb.bottom + 3, 0xFFFFFFFF.toInt())
        }
        // Combo + tracking status + debug
        val combo = f.fx.comboCount
        val comboVisible = combo >= 2 && f.fx.comboAgeMs < 1800 && (s.phase == FightPhase.FIGHTING || s.phase == FightPhase.KNOCKDOWN_COUNT)
        val info = L.infoPanel
        if (!info.isEmpty()) {
            panel(c, info, 0xFF3FC1FF.toInt())
            var y = info.y + 4
            trackingStatus(c, info.x + 4, y, f); y += 12
            if (f.externalActive && L.mode == LayoutMode.COMPACT) {
                for (l in text.wrap("PLAYING ON EXTERNAL DISPLAY", info.w - 8)) { text.draw(c, l, info.x + 4, y, 0xFFFFD23F.toInt()); y += 9 }
                y += 3
            }
            val comboH = comboHeight(combo, small = true)
            if (comboVisible && y + comboH < info.bottom) {
                drawCombo(c, info.cx, y + 4, combo, f.fx.comboAgeMs, small = true); y += comboH
            }
            if (!comboVisible) for (l in f.statLines) { if (y + 8 > info.bottom - 2) break; text.draw(c, l, info.x + 4, y, 0xFFB0B0D0.toInt()); y += 10 }
            if (L.mode == LayoutMode.COMPACT) {
                s.telegraph?.let { t -> TelegraphHints.dodgeHint(t)?.let { h -> text.draw(c, h, info.x + 4, y, 0xFFFF6060.toInt()); y += 10 } }
            }
            if (f.showDebug) for (l in f.debugLines) { if (y + 8 > info.bottom) break; text.draw(c, l, info.x + 4, y, 0xFF9AE6A0.toInt()); y += 9 }
        } else {
            if (comboVisible) drawCombo(c, L.scene.right - 52, L.scene.bottom - 44, combo, f.fx.comboAgeMs, small = false)
            if (!L.skeletonPanel.isEmpty() && f.showSkeleton) trackingStatus(c, L.skeletonPanel.x, L.skeletonPanel.y - 11, f)
            else if (L.mode == LayoutMode.SCENE_ONLY || !f.showSkeleton) trackingStatus(c, L.playerHud.x, L.h - 12, f)
            if (f.showDebug) {
                var y = L.opponentHud.bottom + 14
                for (l in f.debugLines) { text.drawRight(c, l, L.opponentHud.right, y, 0xFF9AE6A0.toInt()); y += 9 }
            }
        }
        if (!L.skeletonPanel.isEmpty() && (f.showSkeleton || L.mode == LayoutMode.COMPACT)) {
            val sp = L.skeletonPanel
            fill.color = 0xB0000010.toInt(); c.drawRect(sp.x.toFloat(), sp.y.toFloat(), sp.right.toFloat(), sp.bottom.toFloat(), fill)
            stroke.color = trackingColor(f.tracking); c.drawRect(sp.x + 0.5f, sp.y + 0.5f, sp.right - 0.5f, sp.bottom - 0.5f, stroke)
            if (f.demo) text.draw(c, "DEMO", sp.x + 3, sp.bottom - 10, 0xFFFFD23F.toInt())
        }
    }

    private fun trackingColor(t: TrackingState?) = when (t) {
        TrackingState.GOOD -> 0xFF3CFF6E.toInt()
        TrackingState.DEGRADED -> 0xFFFFD23F.toInt()
        else -> 0xFFFF4D4D.toInt()
    }

    private fun trackingStatus(c: Canvas, x: Int, y: Int, f: FrameInput) {
        val col = trackingColor(f.tracking)
        fill.color = col; c.drawRect(x.toFloat(), y + 1f, x + 6f, y + 7f, fill)
        val label = when (f.tracking) { TrackingState.GOOD -> "TRACKING OK"; TrackingState.DEGRADED -> "PARTIAL VIEW"; TrackingState.LOST -> "NOT TRACKED"; null -> "CAMERA..." }
        text.draw(c, label, x + 9, y, col)
    }

    private fun comboBase(count: Int, small: Boolean) = when { count >= 6 -> 4; count >= 4 -> 3; else -> 2 } - (if (small) 1 else 0)

    /** Height reserved for [drawCombo] including its pop-in pulse, so following lines never overlap it. */
    private fun comboHeight(count: Int, small: Boolean) = 4 + (comboBase(count, small) + 2) * 7 + 3 + 9

    private fun drawCombo(c: Canvas, cx: Int, y: Int, count: Int, age: Int, small: Boolean) {
        val base = comboBase(count, small)
        val scale = base + (if (age < 110) 1 else 0)
        val col = when { count >= 8 -> 0xFFFF50E0.toInt(); count >= 6 -> 0xFFFF8030.toInt(); count >= 4 -> 0xFFFFE040.toInt(); else -> 0xFFFFFFFF.toInt() }
        text.drawCentered(c, "$count", cx, y, col, scale + 1, outlined = true)
        text.drawCentered(c, "HIT COMBO", cx, y + (scale + 1) * 7 + 3, col, 1, outlined = true)
    }

    private fun panel(c: Canvas, b: IRect, border: Int) {
        fill.color = 0xC0101028.toInt(); c.drawRect(b.x.toFloat(), b.y.toFloat(), b.right.toFloat(), b.bottom.toFloat(), fill)
        stroke.color = border; c.drawRect(b.x + 0.5f, b.y + 0.5f, b.right - 0.5f, b.bottom - 0.5f, stroke)
    }

    private fun fighterHud(c: Canvas, b: IRect, name: String, st: FighterStatus, ghost: Float, alignRight: Boolean, color: Int) {
        panel(c, b, color)
        val inner = b.w - 6
        if (alignRight) text.drawRight(c, name, b.right - 3, b.y + 2, color) else text.draw(c, name, b.x + 3, b.y + 2, color)
        // Knockdown markers this round.
        for (i in 0 until st.knockdownsThisRound.coerceAtMost(3)) {
            fill.color = 0xFFFF3030.toInt()
            val kx = if (alignRight) b.x + 3 + i * 6 else b.right - 8 - i * 6
            c.drawRect(kx.toFloat(), b.y + 3f, kx + 4f, b.y + 7f, fill)
        }
        val hp = (st.health / st.maxHealth).coerceIn(0f, 1f)
        val sp = (st.stamina / st.maxStamina).coerceIn(0f, 1f)
        val barH = if (b.h >= 22) 7 else 6
        bar(c, b.x + 3, b.y + 11, inner, barH, hp, ghost.coerceAtLeast(hp), healthColor(hp), alignRight)
        bar(c, b.x + 3, b.y + 11 + barH + 1, inner, 2, sp, sp, 0xFF40A0FF.toInt(), alignRight)
    }

    private fun healthColor(f: Float) = when { f > 0.5f -> 0xFF3CE070.toInt(); f > 0.25f -> 0xFFFFD23F.toInt(); else -> 0xFFFF4040.toInt() }

    private fun bar(c: Canvas, x: Int, y: Int, w: Int, h: Int, v: Float, ghost: Float, color: Int, right: Boolean) {
        fill.color = 0xFF000000.toInt(); c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), fill)
        fill.color = 0xFF2A2A40.toInt(); c.drawRect(x + 1f, y + 1f, x + w - 1f, y + h - 1f, fill)
        val iw = w - 2
        fun seg(frac: Float, col: Int) {
            val pw = (iw * frac).roundToInt()
            if (pw <= 0) return
            fill.color = col
            if (right) c.drawRect((x + 1 + iw - pw).toFloat(), y + 1f, (x + 1 + iw).toFloat(), y + h - 1f, fill)
            else c.drawRect(x + 1f, y + 1f, (x + 1 + pw).toFloat(), y + h - 1f, fill)
        }
        if (ghost > v) seg(ghost, 0xFFFFFFFF.toInt())
        seg(v, color)
        if (h >= 5) { // highlight line
            val pw = (iw * v).roundToInt()
            if (pw > 0) {
                fill.color = 0x60FFFFFF
                if (right) c.drawRect((x + 1 + iw - pw).toFloat(), y + 1f, (x + 1 + iw).toFloat(), y + 2f, fill)
                else c.drawRect(x + 1f, y + 1f, (x + 1 + pw).toFloat(), y + 2f, fill)
            }
        }
    }

    private fun drawCompactBackground(c: Canvas, L: FightLayout, f: FrameInput) {
        for (i in 0 until L.h step 4) {
            fill.color = if ((i / 4) % 2 == 0) 0xFF0E0E22.toInt() else 0xFF0B0B1A.toInt()
            c.drawRect(0f, i.toFloat(), L.w.toFloat(), (i + 4).toFloat(), fill)
        }
    }

    // ------------------------------------------------------------------ overlays

    private fun dim(c: Canvas, L: FightLayout, alpha: Int) {
        fill.color = alpha shl 24
        c.drawRect(0f, 0f, L.w.toFloat(), L.h.toFloat(), fill)
    }

    private fun drawOverlays(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        if (f.introMs >= 0) { drawIntroCard(c, L, f); return }
        when (s.phase) {
            FightPhase.TRACKING_PAUSE -> { drawTrackingPause(c, L, f, s); return }
            FightPhase.USER_PAUSE -> {
                dim(c, L, 0xA0)
                val cy = if (s.announcerText == "PAUSED" || s.announcerText == null) L.h / 5 else L.h / 2 - 10
                text.drawCentered(c, s.announcerText ?: "PAUSED", L.w / 2, cy, 0xFFFFD23F.toInt(), L.bannerScale + 1, outlined = true)
                return
            }
            FightPhase.ROUND_BREAK -> { drawRoundBreak(c, L, f, s); return }
            else -> {}
        }
        // Knockdown count
        val n = s.countdownNumber
        if (n != lastCount) { lastCount = n; countChangedAt = f.timeMs }
        if (n != null) {
            val pop = if (f.timeMs - countChangedAt < 120) 2 else 0
            val sc = L.bannerScale * 3 + pop
            val y = L.scene.y + (L.scene.h * 0.16f).toInt()
            text.drawCentered(c, "$n", L.w / 2, y, if (n >= 8) 0xFFFF4040.toInt() else 0xFFFFFFFF.toInt(), sc, outlined = true)
            if (s.player.knockdownsThisRound > 0 && s.opponentPose != OpponentPose.KNOCKDOWN && s.opponentPose != OpponentPose.DOWN) {
                val pulse = (f.timeMs / 300) % 2 == 0L
                text.drawCentered(c, "PUNCH TO GET UP!", L.w / 2, y + sc * 7 + 6, if (pulse) 0xFFFFD23F.toInt() else 0xFFFFFFFF.toInt(), max(1, L.bannerScale - 1), outlined = true)
            }
        }
        val banner = s.announcerText
        if (banner != lastBanner) { lastBanner = banner; bannerChangedAt = f.timeMs }
        if (banner != null && n == null) {
            val age = f.timeMs - bannerChangedAt
            if (s.phase == FightPhase.ENDED) { drawEnded(c, L, f, s, banner); return }
            val big = banner == "FIGHT!" || banner.startsWith("KNOCKDOWN") || banner.startsWith("ROUND") || banner.startsWith("FINAL") || banner == "READY..."
            var scale = if (big) L.bannerScale + 1 else L.bannerScale
            if (age < 100) scale += 1
            while (text.width(banner, scale) > L.w - 8 && scale > 1) scale--
            val col = when {
                banner == "FIGHT!" -> 0xFFFF5030.toInt()
                banner.startsWith("KNOCKDOWN") -> 0xFFFFE040.toInt()
                banner.startsWith("ROUND") || banner.startsWith("FINAL") -> 0xFFFFD23F.toInt()
                else -> 0xFFFFFFFF.toInt()
            }
            val y = L.scene.y + L.scene.h * 2 / 5 - scale * 7 / 2
            if (big) {
                fill.color = 0x80000000.toInt()
                c.drawRect(0f, y - scale * 3f, L.w.toFloat(), y + scale * 10f, fill)
            }
            text.drawCentered(c, banner, L.w / 2, y, col, scale, outlined = true)
        }
    }

    private fun drawEnded(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot, banner: String) {
        val won = s.outcome.playerWon
        val y0 = L.scene.y + L.scene.h / 6
        if (won) {
            val name = if (s.outcome == FightOutcome.PLAYER_TKO) "tko" else "ko"
            assets.effects[name]?.let { frames ->
                val b = frames[min(frames.size - 1, (max(0L, f.endedMs) / 90).toInt())]
                val sc = max(2, L.bannerScale)
                val bounce = if (f.endedMs in 0..300) ((300 - f.endedMs) / 60).toInt() else 0
                r.set(L.w / 2 - b.width * sc / 2, y0 - bounce, L.w / 2 + b.width * sc / 2, y0 - bounce + b.height * sc)
                c.drawBitmap(b, null, r, sprite)
            }
        }
        var scale = L.bannerScale
        while (text.width(banner, scale) > L.w - 8 && scale > 1) scale--
        val col = if (won) 0xFFFFE040.toInt() else if (s.outcome == FightOutcome.DRAW) 0xFFFFFFFF.toInt() else 0xFFFF5050.toInt()
        val by = L.scene.y + L.scene.h / 2 + 4
        text.drawCentered(c, banner, L.w / 2, by, col, scale, outlined = true)
        if (f.endedMs > 2000 && (f.timeMs / 400) % 2 == 0L) text.drawCentered(c, "TAP TO CONTINUE", L.w / 2, L.scene.bottom - 14, 0xFFFFFFFF.toInt(), 1, outlined = true)
    }

    private fun drawRoundBreak(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        dim(c, L, 0x90)
        val pw = min(L.w - 16, 300)
        val lines = text.wrap(f.opponent.vulnerabilityHint, pw - 16)
        val ph = 44 + lines.size * 9 + 16
        val box = IRect(L.w / 2 - pw / 2, L.scene.y + max(4, (L.scene.h - ph) / 2), pw, ph)
        panel(c, box, 0xFFFFD23F.toInt())
        text.drawCentered(c, s.announcerText ?: "END OF ROUND ${s.round}", box.cx, box.y + 6, 0xFFFFD23F.toInt(), 2, outlined = true)
        text.drawCentered(c, "CORNER TIP", box.cx, box.y + 26, 0xFF3FC1FF.toInt())
        lines.forEachIndexed { i, l -> text.drawCentered(c, l, box.cx, box.y + 37 + i * 9, 0xFFFFFFFF.toInt()) }
        if ((f.timeMs / 500) % 2 == 0L) text.drawCentered(c, "TAP TO SKIP", box.cx, box.bottom - 11, 0xFF8A8AA8.toInt())
    }

    private fun drawIntroCard(c: Canvas, L: FightLayout, f: FrameInput) {
        val o = f.opponent
        dim(c, L, 0x80)
        val t = f.introMs
        val slide = if (t < 350) ((350 - t) * L.w / 350).toInt() else 0
        val portrait = L.h > L.w
        val pw = min(L.w - 12, if (portrait) L.w - 12 else 330)
        val textW = if (portrait) pw - 12 else pw - 64 - 20
        val intro = text.wrap("\"${o.introLine}\"", textW)
        val scout = text.wrap(o.vulnerabilityHint, textW)
        val portraitScale = if (portrait || L.h >= 300) 2 else 1
        val headerH = if (portrait) 64 * portraitScale + 12 + 58 else max(76, 64 * portraitScale + 14)
        val ph = min(L.h - 8, headerH + intro.size * 9 + 14 + scout.size * 9 + 20)
        val box = IRect(L.w / 2 - pw / 2 + slide, max(4, L.h / 2 - ph / 2), pw, ph)
        fill.color = 0xF0101028.toInt(); c.drawRect(box.x.toFloat(), box.y.toFloat(), box.right.toFloat(), box.bottom.toFloat(), fill)
        stroke.color = 0xFFFFD23F.toInt(); c.drawRect(box.x + 0.5f, box.y + 0.5f, box.right - 0.5f, box.bottom - 0.5f, stroke)
        stroke.color = 0xFFE63946.toInt(); c.drawRect(box.x + 2.5f, box.y + 2.5f, box.right - 2.5f, box.bottom - 2.5f, stroke)
        val pSize = 64 * portraitScale
        val px: Int; val py: Int; var tx: Int; var y: Int
        if (portrait) {
            px = box.cx - pSize / 2; py = box.y + 6; tx = box.x + 6; y = py + pSize + 6
        } else {
            px = box.x + 8; py = box.y + 10; tx = px + pSize + 10; y = box.y + 8
        }
        r.set(px, py, px + pSize, py + pSize)
        c.drawBitmap(assets.opponentPortrait, null, r, sprite)
        val nameScale = if (text.width(o.name.uppercase(), 2) <= textW) 2 else 1
        text.draw(c, o.name.uppercase(), tx, y, 0xFFFFFFFF.toInt(), nameScale); y += nameScale * 7 + 4
        text.draw(c, "\"${o.nickname}\"", tx, y, 0xFFFFD23F.toInt()); y += 10
        text.draw(c, "FROM ${o.hometown}".take(textW / 5), tx, y, 0xFF8A8AA8.toInt()); y += 10
        val stars = "\u2605".repeat(o.difficultyRating.coerceIn(1, 10) / 2 + 1)
        text.draw(c, "${f.leagueName.ifEmpty { "LEAGUE ${o.league + 1}" }}  $stars", tx, y, if (o.isBoss) 0xFFFF6060.toInt() else 0xFF3FC1FF.toInt()); y += 12
        if (!portrait) y = max(y, py + pSize + 4)
        val lx = if (portrait) tx else box.x + 8
        intro.forEach { l -> text.draw(c, l, lx, y, 0xFFFFFFFF.toInt()); y += 9 }
        y += 4
        text.draw(c, "SCOUTING REPORT", lx, y, 0xFF3CFF6E.toInt()); y += 10
        scout.forEach { l -> text.draw(c, l, lx, y, 0xFFB0F0C0.toInt()); y += 9 }
        if ((f.timeMs / 450) % 2 == 0L) text.drawCentered(c, "TAP TO SKIP", box.cx, box.bottom - 10, 0xFF8A8AA8.toInt())
    }

    private var pausePanel = IRect.EMPTY
    private var pauseSkeleton = IRect.EMPTY

    private fun drawTrackingPause(c: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        dim(c, L, 0xB8)
        val portrait = L.h > L.w
        val pw = min(L.w - 8, if (portrait) L.w - 8 else 400)
        val ph = if (portrait) min(L.h - 8, L.h * 4 / 5) else L.h - 8
        val box = IRect(L.w / 2 - pw / 2, L.h / 2 - ph / 2, pw, ph)
        pausePanel = box
        panel(c, box, 0xFFFF4D4D.toInt())
        val countdown = s.announcerText == "READY..." || s.announcerText == "FIGHT!"
        val title = if (countdown) s.announcerText!! else "TRACKING PAUSED"
        var y = box.y + 6
        text.drawCentered(c, title, box.cx, y, if (countdown) 0xFF3CFF6E.toInt() else 0xFFFFD23F.toInt(), 2, outlined = true); y += 20
        val skelW: Int
        val colW: Int
        if (portrait) {
            skelW = 0; colW = pw - 12
        } else {
            skelW = (ph - 34) * 3 / 4; colW = pw - skelW - 18
        }
        val reasons = (s.pauseReason ?: if (countdown) "Tracking OK" else "Waiting for camera...").split('•').map { it.trim() }.filter { it.isNotEmpty() }
        for (reason in reasons) for (l in text.wrap(reason, colW)) { text.draw(c, l, box.x + 6, y, 0xFFFF8080.toInt()); y += 9 }
        y += 4
        val tips = listOf(
            "Stand 6-10 ft (2-3 m) from the phone",
            "Keep head to knees in the frame",
            "Light in front of you, not behind",
            "Your fight is frozen: no damage taken",
        )
        for (tip in tips) for ((i, l) in text.wrap(tip, colW - 6).withIndex()) {
            text.draw(c, if (i == 0) "- $l" else "  $l", box.x + 6, y, 0xFFE0E0F0.toInt()); y += 9
        }
        y += 2
        val status = when (f.tracking) {
            TrackingState.GOOD, TrackingState.DEGRADED -> "HOLD STILL... RESUMING"
            else -> if (f.landmarks.isEmpty()) "NO PLAYER IN VIEW" else "STEP INTO VIEW"
        }
        if ((f.timeMs / 400) % 2 == 0L || f.tracking != TrackingState.LOST) text.draw(c, status, box.x + 6, y, trackingColor(f.tracking))
        if (s.canRestartRound) { y += 10; text.draw(c, "TAP FOR MENU (RESTART ROUND)", box.x + 6, y, 0xFF8A8AA8.toInt()) }
        else { y += 10; text.draw(c, "TAP FOR MENU", box.x + 6, y, 0xFF8A8AA8.toInt()) }
        pauseSkeleton = if (portrait) {
            val top = y + 12
            IRect(box.x + 8, top, pw - 16, max(10, box.bottom - top - 6))
        } else IRect(box.right - skelW - 6, box.y + 28, skelW, ph - 34)
        val sp = pauseSkeleton
        fill.color = 0xFF000008.toInt(); c.drawRect(sp.x.toFloat(), sp.y.toFloat(), sp.right.toFloat(), sp.bottom.toFloat(), fill)
        stroke.color = trackingColor(f.tracking); c.drawRect(sp.x + 0.5f, sp.y + 0.5f, sp.right - 0.5f, sp.bottom - 0.5f, stroke)
        text.draw(c, "CAMERA VIEW", sp.x + 3, sp.y + 3, 0xFF8A8AA8.toInt())
    }

    // ------------------------------------------------------------------ native-resolution layer

    private fun drawNative(out: Canvas, L: FightLayout, f: FrameInput, s: FightSnapshot) {
        val sc = L.scale.toFloat()
        val paused = s.phase == FightPhase.TRACKING_PAUSE && f.introMs < 0
        val panel = when {
            paused -> pauseSkeleton
            L.mode == LayoutMode.COMPACT -> L.skeletonPanel
            f.showSkeleton && f.introMs < 0 && s.phase != FightPhase.USER_PAUSE -> L.skeletonPanel
            else -> IRect.EMPTY
        }
        if (panel.isEmpty()) return
        val left = (panel.x + 2) * sc; val top = (panel.y + 2) * sc
        val pw = (panel.w - 4) * sc; val ph = (panel.h - 4) * sc
        if (paused || f.landmarks.size < 33) {
            SkeletonPainter.fitRect(pw, ph, f.imageW, f.imageH, rf)
            rf.offset(left, top)
            zoomInit = false
        } else zoomToPlayer(f, left, top, pw, ph)
        out.save()
        out.clipRect(left, top, left + pw, top + ph)
        // Frame of the camera image so players see where the edges are.
        nativePaint.style = Paint.Style.STROKE; nativePaint.strokeWidth = max(2f, sc / 3); nativePaint.color = 0x50FFFFFF
        out.drawRect(rf, nativePaint)
        out.restore()
        if (f.landmarks.isEmpty()) return
        skeleton.strokeWidth = max(3f, min(pw, ph) / 45f)
        skeleton.jointRadius = skeleton.strokeWidth * 0.9f
        val col = trackingColor(f.tracking)
        skeleton.goodColor = col
        skeleton.okColor = if (f.tracking == TrackingState.GOOD) 0xFFFFD23F.toInt() else col
        skeleton.alpha = 235
        out.save()
        out.clipRect(left, top, left + pw, top + ph)
        skeleton.draw(out, f.landmarks, rf)
        out.restore()
    }

    private var zoomInit = false
    private var zCx = 0.5f; private var zCy = 0.5f; private var zS = 1f

    /** In-fight panel: follow the player's body (smoothed) so a distant player is still large. */
    private fun zoomToPlayer(f: FrameInput, left: Float, top: Float, pw: Float, ph: Float) {
        var x0 = 1f; var x1 = 0f; var y0 = 1f; var y1 = 0f
        for (l in f.landmarks) if (l.visibility > 0.3f) {
            x0 = min(x0, l.x); x1 = max(x1, l.x); y0 = min(y0, l.y); y1 = max(y1, l.y)
        }
        if (x1 <= x0 || y1 <= y0) { x0 = 0f; x1 = 1f; y0 = 0f; y1 = 1f }
        val wpx = max(0.3f, (x1 - x0) * 1.5f) * f.imageW
        val hpx = max(0.3f, (y1 - y0) * 1.25f) * f.imageH
        val s = min(pw / wpx, ph / hpx)
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        if (!zoomInit) { zCx = cx; zCy = cy; zS = s; zoomInit = true }
        else { zCx += (cx - zCx) * 0.08f; zCy += (cy - zCy) * 0.08f; zS += (s - zS) * 0.08f }
        val w = f.imageW * zS; val h = f.imageH * zS
        val pcx = left + pw / 2; val pcy = top + ph / 2
        rf.set(pcx - zCx * w, pcy - zCy * h, pcx - zCx * w + w, pcy - zCy * h + h)
    }
}
