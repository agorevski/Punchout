package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.min

/**
 * The player's boxer seen from BEHIND. Sides are anatomical and, from behind, LEFT = screen-left
 * (rig index 0). Legs are cropped by the bottom of the canvas (classic over-the-shoulder framing).
 */
class PlayerBack(val look: BoxerLook) {
    val st = Style(look)
    private val base = Build.of(look.body)
    private val s = min(0.86f, 30f / base.shoulderHalf)
    val b: Build = base.scaled(s, (base.w * s).toInt(), (base.h * s).toInt())

    fun render(pose: Pose): PixelImage {
        val img = PixelImage(W, H)
        val p = Painter(img)
        // place the waist at a fixed height so every body type frames the same way
        p.ox = W / 2f - b.cx
        p.oy = H * 0.80f - b.waistY
        val j = Rig.solve(b, pose)
        p.fallTop = j.waist.y + p.oy; p.fallBottom = H.toFloat(); p.fallAmount = 0.2f
        if (look.accessory == Accessory.CAPE) cape(p, j)
        for (i in 0..1) if (!pose.front[i]) arm(p, j, pose, i)
        legs(p, j)
        trunks(p, j)
        neck(p, j)
        torso(p, j, pose)
        Heads.drawBack(p, j.head, b.headRx, b.headRy, st)
        for (i in 0..1) if (pose.front[i]) arm(p, j, pose, i)
        if (pose.sweat > 0) {
            val fb = FrontBoxer(look)
            for (k in 0 until pose.sweat) fb.drop(p, j.head.x + (if (k % 2 == 0) 1 else -1) * (b.headRx + 3f + k * 2), j.head.y - 4f + k * 3)
        }
        if (pose.stars >= 0) for (k in 0..2) {
            val a = (pose.stars * 30.0 + k * 120.0) * Math.PI / 180
            Effects.drawStar(p, j.head.x + kotlin.math.cos(a).toFloat() * b.headRx * 1.4f, j.head.y - b.headRy * 1.1f + kotlin.math.sin(a).toFloat() * 3f, 3f, 0xFFFFE040.toInt())
        }
        Lighting.rim(img, amount = 0.42f, sideAmount = 0.24f, sideBelow = (j.waist.y + p.oy).toInt())
        return img
    }

    private fun cape(p: Painter, j: Joints) {
        val c = j.chest
        p.part(st.acc, dither = 0.06f) {
            poly(P(c.x - b.shoulderHalf * 0.85f, c.y - 2f), P(c.x + b.shoulderHalf * 0.85f, c.y - 2f), P(c.x + b.shoulderHalf * 1.25f, c.y + 80f), P(c.x - b.shoulderHalf * 1.25f, c.y + 80f), dome = 0.5f)
        }
    }

    private fun legs(p: Painter, j: Joints) {
        for (i in 0..1) {
            val hj = j.hipJ[i]
            val kn = j.knee[i]
            p.part(st.skin, rim = 1) {
                capsule(hj, kn, b.legR * 1.2f, b.legR)
                // hamstring/calf mass
                ellipse(hj.lerp(kn, 0.6f), b.legR * 1.1f, b.thighLen * 0.4f)
            }
            p.line(hj.lerp(kn, 0.5f) + P(0f, 2f), kn + P(0f, -1f), st.skin.shadow, clip = true)
        }
    }

    private fun trunks(p: Painter, j: Joints) {
        val w = j.waist
        val top = w.y - 2f
        val ww = b.waistHalf + 1.5f + b.belly * 2f
        val bottom = j.hip.y + b.trunksLen * 0.55f
        p.part(st.trunks, rim = 1) {
            poly(P(w.x - ww, top), P(w.x + ww, top), P(j.hipJ[1].x + b.legR * 1.8f, j.hip.y), P(j.hipJ[1].x + b.legR * 1.7f, bottom), P(j.hip.x + 1f, bottom - 1f), P(j.hip.x - 1f, bottom - 1f), P(j.hipJ[0].x - b.legR * 1.7f, bottom), P(j.hipJ[0].x - b.legR * 1.8f, j.hip.y), dome = 0.75f)
            // seat
            ellipse(j.hip.x - b.hipHalf * 0.45f, j.hip.y - 1f, b.hipHalf * 0.55f, b.trunksLen * 0.4f).bias(0.05f)
            ellipse(j.hip.x + b.hipHalf * 0.45f, j.hip.y - 1f, b.hipHalf * 0.55f, b.trunksLen * 0.4f).bias(0.05f)
        }
        p.line(j.hip.x, top + 4f, j.hip.x, bottom - 2f, st.trunks.deep, clip = true)
        for (i in 0..1) {
            val sg = if (i == 0) -1f else 1f
            p.line(w.x + sg * (ww - 1.5f), top + 4f, j.hipJ[i].x + sg * b.legR * 1.6f, bottom - 1f, st.stripe.base, clip = true)
        }
        p.part(st.stripe, dither = 0f) { poly(P(w.x - ww - 0.5f, top - 0.5f), P(w.x + ww + 0.5f, top - 0.5f), P(w.x + ww + 1f, top + 4.5f), P(w.x - ww - 1f, top + 4.5f), dome = 0.9f) }
        p.line(w.x - ww + 2, top + 2.5f, w.x + ww - 2, top + 2.5f, st.stripe.shadow)
    }

    private fun neck(p: Painter, j: Joints) {
        val c = j.chest
        p.part(st.skin) { capsule(P(j.head.x, j.head.y + 2f), P(c.x, c.y + 2f), b.neckHalf * 1.05f, b.neckHalf * 1.3f) }
    }

    private fun torso(p: Painter, j: Joints, pose: Pose) {
        val c = j.chest; val w = j.waist
        val sh0 = j.sh[0]; val sh1 = j.sh[1]
        val bw = b.waistHalf + b.belly * 2f
        val pts = listOf(
            P(c.x - b.neckHalf, c.y - 5f), P(c.x + b.neckHalf, c.y - 5f),
            P(sh1.x - 4f, sh1.y - 4f), P(sh1.x + 2f, sh1.y + 2f), P(sh1.x - 1f, sh1.y + 12f),
            P(c.x + b.chestHalf + 1f, c.y + b.torsoLen * 0.45f), P(w.x + bw, w.y + 1f),
            P(w.x - bw, w.y + 1f), P(c.x - b.chestHalf - 1f, c.y + b.torsoLen * 0.45f),
            P(sh0.x + 1f, sh0.y + 12f), P(sh0.x - 2f, sh0.y + 2f), P(sh0.x + 4f, sh0.y - 4f),
        )
        val metal = st.metal
        if (metal) { p.thLight = 0.55f; p.thHi = 0.78f }
        p.part(st.skin, rim = 1, dither = if (metal) 0.02f else 0.09f) {
            poly(pts, dome = 0.75f)
            // rear delts
            ellipse(sh0.x + 1f, sh0.y + 2f, b.armR * 1.45f, b.armR * 1.4f)
            ellipse(sh1.x - 1f, sh1.y + 2f, b.armR * 1.45f, b.armR * 1.4f)
            // shoulder blades / lats
            if (b.belly < 0.5f) {
                ellipse(c.x - b.chestHalf * 0.45f, c.y + b.torsoLen * 0.32f, b.chestHalf * 0.6f, b.torsoLen * 0.36f).bias(-0.03f)
                ellipse(c.x + b.chestHalf * 0.45f, c.y + b.torsoLen * 0.32f, b.chestHalf * 0.6f, b.torsoLen * 0.36f).bias(-0.03f)
            } else ellipse(w.x, w.y - b.torsoLen * 0.3f, bw * 1.05f, b.torsoLen * 0.42f).bias(0.03f)
        }
        p.thLight = 0.70f; p.thHi = 0.88f
        val sd = st.skin.shadow; val dp = st.skin.deep
        val tx = c.x
        // spine groove
        p.line(tx, c.y + 2f, w.x, w.y - 2f, sd, clip = true)
        p.line(tx + 1f, c.y + b.torsoLen * 0.5f, w.x + 1f, w.y - 3f, st.skin.light, clip = true)
        if (b.belly < 0.5f) {
            // shoulder blade edges
            for (sg in floatArrayOf(-1f, 1f)) {
                val bx = tx + sg * b.chestHalf * 0.3f
                p.curve(P(bx, c.y + 4f), P(bx + sg * b.chestHalf * 0.05f, c.y + b.torsoLen * 0.35f), P(bx + sg * b.chestHalf * 0.5f, c.y + b.torsoLen * 0.55f), dp, clip = true)
            }
            // trapezius line
            p.curve(P(tx - b.neckHalf - 2f, c.y - 2f), P(tx, c.y + b.torsoLen * 0.25f), P(tx + b.neckHalf + 2f, c.y - 2f), sd, clip = true)
            // lower back dimples
            p.px(tx - 3f, w.y - 4f, sd); p.px(tx + 3f, w.y - 4f, sd)
        } else {
            p.curve(P(w.x - bw * 0.8f, w.y - 6f), P(w.x, w.y - 3f), P(w.x + bw * 0.8f, w.y - 6f), sd, clip = true)
        }
        // rear delt separation
        p.line(sh0.x + b.armR * 1.2f, sh0.y - 1f, sh0.x + b.armR * 0.6f, sh0.y + b.armR * 1.3f, sd, clip = true)
        p.line(sh1.x - b.armR * 1.2f, sh1.y - 1f, sh1.x - b.armR * 0.6f, sh1.y + b.armR * 1.3f, sd, clip = true)
        if (st.tattoo) {
            val ink = Colors.withAlpha(0xFF203060.toInt(), 210)
            val o = P(tx, c.y + b.torsoLen * 0.35f)
            p.curve(o + P(-7f, -4f), o + P(0f, 4f), o + P(7f, -4f), ink)
            p.curve(o + P(-5f, -6f), o + P(0f, 0f), o + P(5f, -6f), ink)
            p.line(o + P(0f, -6f), o + P(0f, 6f), ink)
        }
        if (look.accessory == Accessory.CHAIN) {
            val g = Ramp.of(0xFFFFD040.toInt())
            for (k in -4..4) p.px(tx + k * 1.2f, c.y - 3f + abs(k) * 0.4f, if (k % 2 == 0) g.light else g.shadow)
        }
        if (look.accessory == Accessory.CAPE) {
            p.part(st.acc, dither = 0.06f) {
                poly(P(c.x - b.shoulderHalf * 0.8f, c.y - 3f), P(c.x + b.shoulderHalf * 0.8f, c.y - 3f), P(c.x + b.shoulderHalf * 0.95f, c.y + b.torsoLen * 0.55f), P(c.x, c.y + b.torsoLen * 0.62f), P(c.x - b.shoulderHalf * 0.95f, c.y + b.torsoLen * 0.55f), dome = 0.6f)
            }
            p.line(c.x, c.y, c.x, c.y + b.torsoLen * 0.5f, st.acc.shadow, clip = true)
        }
        if (st.robot) {
            for (k in -1..1) for (r in 0..2) p.px(tx + k * b.chestHalf * 0.6f, c.y + 6f + r * b.torsoLen * 0.3f, st.skin.hi)
        }
    }

    private fun arm(p: Painter, j: Joints, pose: Pose, i: Int) {
        val sh = j.sh[i]; val el = j.el[i]; val hand = j.hand[i]
        val gs = pose.gloveScale[i]
        val gr = b.gloveR * gs
        val toEl = (el - hand).norm()
        val wrist = hand + toEl * (gr * 0.8f)
        val sg = if (i == 0) -1f else 1f
        p.part(st.skin, rim = 1) {
            capsule(sh, el, b.armR * 1.15f, b.armR * 0.9f)
            ellipse(sh.lerp(el, 0.45f), b.armR * 1.15f, (el - sh).len() * 0.3f + 1f, kotlin.math.atan2(el.y - sh.y, el.x - sh.x))
            capsule(el, wrist, b.foreR * 1.05f, b.foreR * (0.85f + (gs - 1f) * 0.4f))
        }
        // elbow point
        p.px(el.x, el.y, st.skin.shadow)
        backGlove(p, hand, gr, toEl, sg)
        if (pose.streak[i]) {
            val c = 0xB0FFFFFF.toInt()
            for (k in 0..3) {
                val o = toEl * (gr * (1.3f + k * 0.0f)) + toEl.perp() * ((k - 1.5f) * gr * 0.5f)
                p.line(hand + o, hand + o + toEl * (4f + (k % 2) * 3f), c)
            }
        }
    }

    /** Glove seen from behind: knuckles away from us, cuff & laces toward us. */
    private fun backGlove(p: Painter, hand: P, gr: Float, toEl: P, sg: Float) {
        val inward = P(-sg, 0f)
        p.shadeEllipse(hand.x + gr * 0.3f, hand.y + gr * 0.42f, gr * 1.02f, gr * 1.06f, Lighting.CAST)
        p.part(st.gloves, rim = 1, dither = 0.07f, falloff = false) {
            ellipse(hand.x, hand.y, gr, gr * 1.05f).bias(0.06f)
            ellipse(hand + inward * (gr * 0.7f) + toEl * (gr * 0.15f), gr * 0.36f, gr * 0.48f).bias(0.05f)
        }
        p.curve(P(hand.x - gr * 0.66f, hand.y + gr * 0.05f), P(hand.x - gr * 0.66f, hand.y - gr * 0.66f), P(hand.x + gr * 0.05f, hand.y - gr * 0.74f), st.gloves.light, clip = true)
        val ca = hand + toEl * (gr * 0.78f)
        val cb = hand + toEl * (gr * 1.08f)
        p.part(st.cuff, dither = 0f, falloff = false) { capsule(ca, cb, gr * 0.5f, gr * 0.46f) }
        // laces
        val n = toEl.perp()
        val m = ca.lerp(cb, 0.5f)
        p.line(m - n * (gr * 0.25f), m + n * (gr * 0.25f), st.cuff.deep, clip = true)
        p.px(hand.x - gr * 0.4f, hand.y - gr * 0.55f, st.gloves.hi); p.px(hand.x - gr * 0.3f, hand.y - gr * 0.6f, st.gloves.hi)
    }

    companion object {
        const val W = 80
        const val H = 110
    }
}

/** Player pose keyframes (seen from behind; LEFT = screen-left). */
object PlayerPoses {
    private const val L = 0
    private const val R = 1

    fun frameCount(pose: PlayerPose): Int = when (pose) {
        PlayerPose.IDLE -> 4
        PlayerPose.GUARD_HIGH, PlayerPose.GUARD_BODY -> 2
        PlayerPose.JAB_LEFT, PlayerPose.JAB_RIGHT, PlayerPose.CROSS_LEFT, PlayerPose.CROSS_RIGHT,
        PlayerPose.HOOK_LEFT, PlayerPose.HOOK_RIGHT, PlayerPose.UPPERCUT_LEFT, PlayerPose.UPPERCUT_RIGHT,
        PlayerPose.BODY_LEFT, PlayerPose.BODY_RIGHT -> 3
        PlayerPose.SLIP_LEFT, PlayerPose.SLIP_RIGHT, PlayerPose.DUCK -> 2
        PlayerPose.HIT -> 2
        PlayerPose.KNOCKDOWN -> 4
        PlayerPose.VICTORY -> 4
    }

    private fun guard(p: Pose, dy: Float = 0f) { p.hands(-0.2f, -0.6f + dy); p.scaleGloves(1f) }

    fun pose(pose: PlayerPose, frame0: Int): Pose {
        val n = frameCount(pose)
        val f = ((frame0 % n) + n) % n
        val p = Pose()
        val mirrorIfRight = { right: Boolean -> if (right) p.mirror() }
        when (pose) {
            PlayerPose.IDLE -> { guard(p, floatArrayOf(0f, 0.02f, 0.04f, 0.02f)[f]); p.crouch = floatArrayOf(0f, 1f, 2f, 1f)[f] }
            PlayerPose.GUARD_HIGH -> { p.hands(-0.42f, -0.78f); p.scaleGloves(1f); p.crouch = 1f + f; p.headDy = 1f }
            PlayerPose.GUARD_BODY -> { p.hands(-0.05f, -0.05f); p.scaleGloves(1f); p.crouch = 4f + f; p.leanY = 2f }
            PlayerPose.JAB_LEFT, PlayerPose.JAB_RIGHT -> {
                guard(p)
                val t = floatArrayOf(0.5f, 1f, 0.45f)[f]
                p.hand[L] = P(-0.2f - 0.3f * t, -0.6f - 0.6f * t); p.gloveScale[L] = 1f - 0.35f * t
                p.reach[L] = 1f - 0.35f * t; p.streak[L] = f == 1
                p.twist = 0.3f * t; p.lean = -1.5f * t
                mirrorIfRight(pose == PlayerPose.JAB_RIGHT)
            }
            PlayerPose.CROSS_LEFT, PlayerPose.CROSS_RIGHT -> {
                guard(p)
                val t = floatArrayOf(0.5f, 1f, 0.45f)[f]
                p.hand[L] = P(-0.2f - 0.75f * t, -0.6f - 0.55f * t); p.gloveScale[L] = 1f - 0.38f * t
                p.reach[L] = 1f - 0.3f * t; p.streak[L] = f == 1
                p.twist = 0.8f * t; p.lean = 4f * t; p.headDx = 2f * t
                mirrorIfRight(pose == PlayerPose.CROSS_RIGHT)
            }
            PlayerPose.HOOK_LEFT, PlayerPose.HOOK_RIGHT -> {
                guard(p)
                when (f) {
                    0 -> { p.hand[L] = P(0.25f, -0.55f); p.gloveScale[L] = 0.95f; p.twist = -0.4f; p.lean = -3f }
                    1 -> { p.hand[L] = P(-0.75f, -0.72f); p.gloveScale[L] = 0.75f; p.twist = 0.7f; p.lean = 4f; p.streak[L] = true; p.headDx = 2f }
                    else -> { p.hand[L] = P(-0.6f, -0.55f); p.gloveScale[L] = 0.85f; p.twist = 0.4f; p.lean = 2f }
                }
                mirrorIfRight(pose == PlayerPose.HOOK_RIGHT)
            }
            PlayerPose.UPPERCUT_LEFT, PlayerPose.UPPERCUT_RIGHT -> {
                guard(p)
                when (f) {
                    0 -> { p.hand[L] = P(-0.1f, 0.1f); p.crouch = 6f; p.gloveScale[L] = 1f; p.twist = -0.3f; p.lean = -2f }
                    1 -> { p.hand[L] = P(-0.5f, -0.95f); p.gloveScale[L] = 0.8f; p.crouch = -2f; p.twist = 0.5f; p.lean = 2f; p.streak[L] = true }
                    else -> { p.hand[L] = P(-0.45f, -0.8f); p.gloveScale[L] = 0.88f; p.twist = 0.2f }
                }
                mirrorIfRight(pose == PlayerPose.UPPERCUT_RIGHT)
            }
            PlayerPose.BODY_LEFT, PlayerPose.BODY_RIGHT -> {
                guard(p)
                val t = floatArrayOf(0.5f, 1f, 0.45f)[f]
                p.hand[L] = P(-0.2f - 0.45f * t, -0.6f + 0.3f * t); p.gloveScale[L] = 1f - 0.3f * t
                p.crouch = 8f * t; p.leanY = 2f * t; p.twist = 0.5f * t; p.lean = 2f * t; p.streak[L] = f == 1
                mirrorIfRight(pose == PlayerPose.BODY_RIGHT)
            }
            PlayerPose.SLIP_LEFT, PlayerPose.SLIP_RIGHT -> {
                guard(p); p.lean = if (f == 0) -9f else -14f; p.headDx = if (f == 0) -2f else -4f; p.crouch = 3f + f * 2; p.twist = -0.2f
                mirrorIfRight(pose == PlayerPose.SLIP_RIGHT)
            }
            PlayerPose.DUCK -> { p.hands(-0.3f, -0.7f); p.crouch = if (f == 0) 12f else 20f; p.leanY = 3f; p.headDy = 2f }
            PlayerPose.HIT -> {
                p.hand[0] = P(0.1f, -0.35f); p.hand[1] = P(0.05f, -0.3f)
                p.headDy = if (f == 0) -3f else -1f; p.headDx = if (f == 0) 3f else 1f; p.lean = if (f == 0) 3f else 1f
                p.crouch = if (f == 0) -2f else 1f; p.sweat = 2
            }
            PlayerPose.KNOCKDOWN -> when (f) {
                0 -> { p.hand[0] = P(0.4f, -0.6f); p.hand[1] = P(0.45f, -0.5f); p.headDy = -3f; p.lean = 4f; p.sweat = 3 }
                1 -> { p.hands(0.1f, 0.0f); p.crouch = 12f; p.lean = 3f; p.headDy = 2f; p.stars = 0 }
                2 -> { p.hands(0.0f, 0.35f); p.crouch = 26f; p.leanY = 4f; p.headDy = 4f; p.stars = 4 }
                else -> { p.hands(-0.05f, 0.45f); p.crouch = 32f; p.leanY = 6f; p.headDy = 6f; p.stars = 8 }
            }
            PlayerPose.VICTORY -> {
                if (f < 2) { p.hands(0.18f, if (f == 0) -1.05f else -0.95f) }
                else { p.hand[L] = P(0.12f, if (f == 2) -1.05f else -0.98f); p.hand[R] = P(0.55f, -0.5f) }
                p.crouch = if (f % 2 == 0) 0f else 2f
            }
        }
        return p
    }
}
