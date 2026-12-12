package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Draws a front-facing boxer (opponent) from a [Build] + [Pose]. */
class FrontBoxer(val look: BoxerLook, val b: Build = Build.of(look.body)) {
    val st = Style(look)
    private val ref = st.referee
    private val shirt = Ramp.of(0xFFD8E2F0.toInt())
    private val pants = Ramp.of(0xFF2A2A34.toInt())
    private val legRamp = if (ref) pants else st.skin

    fun render(pose: Pose): PixelImage {
        val img = PixelImage(b.w, b.h)
        val p = Painter(img)
        if (pose.lying > 0f) drawLying(p, pose) else {
            // overhead ring lights: legs fall into shadow, gloves stay hero-lit
            p.fallTop = b.waistY + pose.crouch; p.fallBottom = b.groundY; p.fallAmount = 0.28f
            drawStanding(p, pose)
        }
        Lighting.rim(img, sideBelow = (b.waistY + pose.crouch).toInt())
        if (pose.aura) {
            ImageOps.outline(img, 0xFFFFF0A0.toInt())
            ImageOps.outline(img, 0xC0FFA020.toInt())
            ImageOps.outline(img, 0x50FF6000)
        }
        // ground shadow, painted behind everything
        val sx = if (pose.lying > 0f) b.cx + pose.dx else Rig.solve(b, pose).hip.x
        val srx = if (pose.lying > 0f) b.shoulderHalf * 1.8f else b.hipHalf * 1.7f + abs(pose.lean) * 0.3f
        val sy = if (pose.lying > 0f) b.groundY - 5f else b.groundY - 1f
        Lighting.groundShadow(img, sx, sy, srx, 2.6f)
        return img
    }

    private fun drawStanding(p: Painter, pose: Pose) {
        val j = Rig.solve(b, pose)
        if (look.accessory == Accessory.CAPE) cape(p, j)
        legs(p, j, pose)
        trunks(p, j)
        torso(p, j, pose)
        // arms behind the head go first; others after
        val headC = j.head
        arm(p, j, pose, 0, false)
        arm(p, j, pose, 1, false)
        Heads.drawFront(p, headC, b.headRx, b.headRy, st, pose)
        arm(p, j, pose, 0, true)
        arm(p, j, pose, 1, true)
        overlays(p, j, pose)
    }

    private fun cape(p: Painter, j: Joints) {
        val c = j.chest
        val a = st.acc
        p.part(a, dither = 0.06f) {
            poly(P(c.x - b.shoulderHalf * 0.9f, c.y - 1), P(c.x + b.shoulderHalf * 0.9f, c.y - 1), P(c.x + b.shoulderHalf * 1.35f, b.ankleY - 4), P(c.x - b.shoulderHalf * 1.35f, b.ankleY - 4), dome = 0.5f)
        }
        // inner lining visible
        p.part(Ramp.of(Colors.darken(st.look.accessoryColor, 0.55f)), outline = false) {
            poly(P(c.x - b.shoulderHalf * 0.85f, c.y + 4), P(c.x + b.shoulderHalf * 0.85f, c.y + 4), P(c.x + b.shoulderHalf * 1.2f, b.ankleY - 6), P(c.x - b.shoulderHalf * 1.2f, b.ankleY - 6), dome = 0.3f)
        }
    }

    private fun legs(p: Painter, j: Joints, pose: Pose) {
        for (i in 0..1) {
            val hipJ = j.hipJ[i]
            if (pose.kneel == i) {
                // kneeling leg: knee on the canvas, shin hidden behind
                val knee = P(j.foot[i].x - (if (i == 0) -2f else 2f), b.groundY - b.legR * 0.8f)
                p.part(st.skin, rim = 1) { capsule(hipJ, knee, b.legR * 1.1f, b.legR * 0.95f) }
                p.part(st.shoes) { ellipse(knee.x + (if (i == 0) -3f else 3f), knee.y + 1f, b.legR * 0.8f, b.legR * 0.55f) }
                continue
            }
            val knee = if (pose.kneel >= 0) P(j.foot[i].x, j.hip.y + 2f) else j.knee[i]
            val foot = if (pose.kneel >= 0) P(j.foot[i].x, b.ankleY) else j.foot[i]
            p.part(legRamp, rim = 1) {
                capsule(hipJ, knee, b.legR * 1.12f, b.legR * 0.9f)
                capsule(knee, foot, b.legR * 0.95f, b.legR * 0.68f)
                ellipse(knee.x - (if (i == 0) 0.6f else -0.6f), knee.y + 2f, b.legR * 0.7f, b.legR * 0.55f).bias(0.05f)
                // calf bulge
                ellipse(knee.lerp(foot, 0.35f) + P(if (i == 0) -1f else 1f, 0f), b.legR * 0.95f, (foot.y - knee.y) * 0.35f)
            }
            if (ref) p.line(hipJ.x, hipJ.y + 3f, knee.x, knee.y, pants.light, clip = true)
            // sock
            if (!ref) p.part(st.white, dither = 0f) { capsule(foot + P(0f, -4f), foot + P(0f, -1f), b.legR * 0.8f, b.legR * 0.8f) }
            // boot
            val toe = foot + P(if (i == 0) -1.5f else 1.5f, 4.2f)
            p.part(st.shoes, rim = 1) {
                capsule(foot + P(0f, -2.5f), foot + P(0f, 2f), b.legR * 0.85f, b.legR * 0.9f)
                ellipse(toe, b.legR * 1.15f, 2.8f)
            }
            p.line(toe.x - b.legR, toe.y + 2f, toe.x + b.legR, toe.y + 2f, Colors.lighten(look.shoes, 0.5f))
            for (k in 0..1) p.px(foot.x, foot.y - 1f + k * 2, st.white.base)
        }
    }

    private fun trunks(p: Painter, j: Joints) {
        val w = j.waist
        if (ref) {
            val ww = b.waistHalf + 1.5f
            p.part(pants, rim = 1) { poly(P(w.x - ww, w.y - 2f), P(w.x + ww, w.y - 2f), P(j.hipJ[1].x + b.legR * 1.3f, j.hip.y + 4f), P(j.hipJ[0].x - b.legR * 1.3f, j.hip.y + 4f), dome = 0.7f) }
            p.part(Ramp.of(0xFF181818.toInt()), dither = 0f) { rect(w.x - ww - 0.5f, w.y - 2.5f, w.x + ww + 0.5f, w.y + 0.5f, dome = 0.8f) }
            p.part(Ramp.of(0xFFD0D0D8.toInt()), dither = 0f) { rect(w.x - 2f, w.y - 2.5f, w.x + 2f, w.y + 0.5f, dome = 0.5f) }
            return
        }
        val top = w.y - 2f
        val bottomT = 0.55f
        val ww = b.waistHalf + 1.5f + b.belly * 2f
        val pts = ArrayList<P>()
        pts += P(w.x - ww, top)
        pts += P(w.x + ww, top)
        for (i in intArrayOf(1, 0)) {
            val hj = j.hipJ[i]; val kn = j.knee[i]
            val m = hj.lerp(kn, bottomT)
            val dir = (kn - hj).norm()
            val n = dir.perp()
            val wid = b.legR * 1.65f
            val outer = if (i == 1) m + n * -wid else m + n * wid
            val inner = if (i == 1) m + n * wid else m + n * -wid
            if (i == 1) { pts += P(max(hj.x + b.legR * 1.4f, w.x + ww + 1f), hj.y); pts += if (outer.x > inner.x) outer else inner; pts += if (outer.x > inner.x) inner else outer; pts += P(j.hip.x, j.hip.y + b.legR * 0.9f) }
            else { pts += if (outer.x > inner.x) outer else inner; pts += if (outer.x > inner.x) inner else outer; pts += P(minOf(hj.x - b.legR * 1.4f, w.x - ww - 1f), hj.y) }
        }
        p.part(st.trunks, rim = 1, dither = 0.1f) { poly(pts, dome = 0.75f) }
        // side stripes
        for (i in 0..1) {
            val sg = if (i == 0) -1f else 1f
            val a = P(w.x + sg * (ww - 2f), top + 4f)
            val hj = j.hipJ[i]; val kn = j.knee[i]
            val bt = hj.lerp(kn, bottomT) + P(sg * b.legR * 1.2f, -1f)
            p.line(a, bt, st.stripe.base, clip = true)
            p.line(a + P(-sg, 0f), bt + P(-sg, 0f), st.stripe.light, clip = true)
        }
        // waistband
        p.part(st.stripe, dither = 0f) {
            poly(P(w.x - ww - 0.5f, top - 0.5f), P(w.x + ww + 0.5f, top - 0.5f), P(w.x + ww + 1f, top + 4.5f), P(w.x - ww - 1f, top + 4.5f), dome = 0.9f)
        }
        p.line(w.x - ww + 2, top + 2.5f, w.x + ww - 2, top + 2.5f, st.stripe.shadow)
        // crotch fold
        p.line(j.hip.x, j.hip.y - 1f, j.hip.x, j.hip.y + b.legR * 0.6f, st.trunks.deep, clip = false)
    }

    private fun torso(p: Painter, j: Joints, pose: Pose) {
        val c = j.chest; val w = j.waist
        // neck
        p.part(st.skin) {
            capsule(P(c.x + pose.headDx * 0.5f, c.y - b.neckLen - 4f), P(c.x, c.y + 2f), b.neckHalf, b.neckHalf * 1.25f)
        }
        p.line(c.x + pose.headDx * 0.5f + b.neckHalf * 0.4f, c.y - b.neckLen - 1f, c.x + b.neckHalf * 0.3f, c.y + 1f, st.skin.shadow, clip = true)
        val sh0 = j.sh[0]; val sh1 = j.sh[1]
        val ch = b.chestHalf
        val bellyW = b.waistHalf + b.belly * 2f
        val pts = listOf(
            P(c.x - b.neckHalf - 1f, c.y - 3f), P(c.x + b.neckHalf + 1f, c.y - 3f),
            P(sh1.x - 3f, sh1.y - 3f), P(sh1.x + 1f, sh1.y + 4f), P(sh1.x - 2f, sh1.y + 11f),
            P(c.x + ch + pose.twist, c.y + b.torsoLen * 0.5f), P(w.x + bellyW, w.y + 1f),
            P(w.x - bellyW, w.y + 1f), P(c.x - ch + pose.twist, c.y + b.torsoLen * 0.5f),
            P(sh0.x + 2f, sh0.y + 11f), P(sh0.x - 1f, sh0.y + 4f), P(sh0.x + 3f, sh0.y - 3f),
        )
        val pecY = c.y + b.torsoLen * 0.28f
        val pecRx = ch * 0.52f
        val pecRy = b.torsoLen * 0.2f
        val metal = st.metal
        if (metal) { p.thLight = 0.55f; p.thHi = 0.78f }
        if (ref) { refShirt(p, j, pts); p.thLight = 0.70f; p.thHi = 0.88f; return }
        p.part(st.skin, rim = 1, dither = if (metal) 0.02f else 0.09f) {
            poly(pts, dome = 0.75f)
            if (b.belly < 0.5f) {
                ellipse(c.x - pecRx * 0.95f + pose.twist, pecY, pecRx, pecRy).bias(0.06f)
                ellipse(c.x + pecRx * 0.95f + pose.twist, pecY, pecRx, pecRy).bias(0.06f)
                // abdomen
                ellipse((c.x + w.x) / 2, (pecY + w.y) / 2 + 2f, b.waistHalf * 0.8f, (w.y - pecY) * 0.55f).bias(-0.02f)
            } else {
                ellipse(c.x - pecRx * 0.9f, pecY + 2f, pecRx * 1.05f, pecRy * 1.1f).bias(0.04f)
                ellipse(c.x + pecRx * 0.9f, pecY + 2f, pecRx * 1.05f, pecRy * 1.1f).bias(0.04f)
                ellipse(w.x, w.y - b.torsoLen * 0.22f, bellyW * 1.02f, b.torsoLen * 0.45f).bias(0.04f)
            }
        }
        p.thLight = 0.70f; p.thHi = 0.88f
        val sd = st.skin.shadow; val dp = st.skin.deep
        val tx = c.x + pose.twist
        if (b.belly < 0.5f) {
            // pec undersides
            p.curve(P(tx - ch * 0.95f, pecY + pecRy * 0.6f), P(tx - pecRx * 0.9f, pecY + pecRy * 1.35f), P(tx - 1f, pecY + pecRy * 0.75f), dp, clip = true)
            p.curve(P(tx + ch * 0.95f, pecY + pecRy * 0.6f), P(tx + pecRx * 0.9f, pecY + pecRy * 1.35f), P(tx + 1f, pecY + pecRy * 0.75f), dp, clip = true)
            p.px(tx - pecRx, pecY + pecRy * 0.5f, dp); p.px(tx + pecRx, pecY + pecRy * 0.5f, dp)
            // sternum + abs
            val abTop = pecY + pecRy + 2f
            p.line(tx, c.y + 3f, tx, w.y - 3f, sd, clip = true)
            if (b.muscle > 0.6f) {
                val rows = 3
                for (r in 0 until rows) {
                    val y = abTop + (w.y - abTop - 4f) * (r + 1) / (rows + 0.5f)
                    val hw = b.waistHalf * 0.55f
                    p.line(tx - hw, y, tx - 2f, y + 1f, sd, clip = true)
                    p.line(tx + 2f, y + 1f, tx + hw, y, sd, clip = true)
                }
                // obliques
                p.curve(P(tx - ch * 0.85f, abTop), P(tx - b.waistHalf * 0.85f, (abTop + w.y) / 2), P(tx - b.waistHalf * 0.7f, w.y - 2f), sd, clip = true)
                p.curve(P(tx + ch * 0.85f, abTop), P(tx + b.waistHalf * 0.85f, (abTop + w.y) / 2), P(tx + b.waistHalf * 0.7f, w.y - 2f), sd, clip = true)
            } else {
                // ribs hint
                for (r in 0..2) { val y = pecY + pecRy + 2f + r * 3; p.line(tx - ch * 0.75f, y, tx - ch * 0.4f, y + 1f, sd, clip = true); p.line(tx + ch * 0.4f, y + 1f, tx + ch * 0.75f, y, sd, clip = true) }
            }
            p.px(tx, w.y - 4f, dp)
        } else {
            p.curve(P(tx - ch * 0.9f, pecY + pecRy), P(tx - pecRx, pecY + pecRy * 1.6f), P(tx - 2f, pecY + pecRy * 1.0f), dp, clip = true)
            p.curve(P(tx + ch * 0.9f, pecY + pecRy), P(tx + pecRx, pecY + pecRy * 1.6f), P(tx + 2f, pecY + pecRy * 1.0f), dp, clip = true)
            val by = w.y - b.torsoLen * 0.12f
            p.px(tx, by, dp); p.px(tx, by + 1f, sd)
            p.curve(P(w.x - bellyW * 0.9f, w.y - 1f), P(w.x, w.y + 3f), P(w.x + bellyW * 0.9f, w.y - 1f), sd, clip = true)
        }
        // clavicles
        p.line(c.x - b.neckHalf - 1f, c.y + 2f, sh0.x + 5f, sh0.y - 1f, sd, clip = true)
        p.line(c.x + b.neckHalf + 1f, c.y + 2f, sh1.x - 5f, sh1.y - 1f, sd, clip = true)
        if (st.tattoo) tattooChest(p, c, ch, pecY)
        if (st.robot) {
            for (k in -1..1) { p.px(tx + k * ch * 0.7f, c.y + 4f, st.skin.hi); p.px(tx + k * ch * 0.7f, c.y + 5f, st.skin.deep) }
            p.part(Ramp.of(0xFF40E0FF.toInt()), dither = 0f) { ellipse(tx, pecY + pecRy * 1.4f, 3f, 3f) }
            p.line(tx - b.waistHalf * 0.6f, w.y - 6f, tx + b.waistHalf * 0.6f, w.y - 6f, st.skin.deep, clip = false)
        }
        if (st.zombie) {
            p.line(tx - 5f, pecY + 6f, tx + 3f, pecY + 12f, st.skin.outline)
            for (k in 0..3) p.px(tx - 4f + k * 2, pecY + 7f + k * 1.5f - 1, st.skin.outline)
        }
        if (look.accessory == Accessory.CHAIN) chain(p, c)
        if (look.accessory == Accessory.CAPE) {
            p.part(st.acc) { capsule(P(c.x - b.shoulderHalf * 0.7f, c.y), P(c.x - b.neckHalf, c.y + 2f), 2f, 2f); capsule(P(c.x + b.shoulderHalf * 0.7f, c.y), P(c.x + b.neckHalf, c.y + 2f), 2f, 2f) }
            p.part(Ramp.of(0xFFFFD040.toInt())) { ellipse(c.x, c.y + 2.5f, 2.5f, 2.5f) }
        }
    }

    private fun refShirt(p: Painter, j: Joints, pts: List<P>) {
        val c = j.chest; val w = j.waist
        p.part(shirt, rim = 1, dither = 0.06f) { poly(pts, dome = 0.75f) }
        // pinstripes
        var x = (c.x - b.shoulderHalf).toInt()
        while (x < c.x + b.shoulderHalf) { p.line(x.toFloat(), c.y - 2f, x.toFloat(), w.y + 2f, shirt.shadow, clip = true); x += 4 }
        // button placket
        p.line(c.x, c.y + 2f, w.x, w.y, shirt.deep, clip = true)
        for (k in 1..3) p.px(c.x + 1f, c.y + k * b.torsoLen / 4f, shirt.hi)
        // collar + bow tie
        p.part(Ramp.of(0xFFF4F6FA.toInt()), dither = 0f) { poly(P(c.x - b.neckHalf - 1f, c.y - 3f), P(c.x, c.y + 2f), P(c.x - 1f, c.y + 3.5f), P(c.x - b.neckHalf - 2f, c.y), dome = 0.3f); poly(P(c.x + b.neckHalf + 1f, c.y - 3f), P(c.x, c.y + 2f), P(c.x + 1f, c.y + 3.5f), P(c.x + b.neckHalf + 2f, c.y), dome = 0.3f) }
        p.part(Ramp.of(0xFF181820.toInt()), dither = 0f) { poly(P(c.x - 4.5f, c.y), P(c.x + 4.5f, c.y + 4f), P(c.x + 4.5f, c.y), P(c.x - 4.5f, c.y + 4f), dome = 0.4f); ellipse(c.x, c.y + 2f, 1.4f, 1.4f) }
    }

    private fun tattooChest(p: Painter, c: P, ch: Float, pecY: Float) {
        val ink = 0xFF283868.toInt()
        // tribal swirl on left pec
        val o = P(c.x + ch * 0.5f, pecY - 1f)
        p.curve(o + P(-5f, -3f), o + P(0f, -7f), o + P(5f, -2f), ink, clip = false)
        p.curve(o + P(5f, -2f), o + P(4f, 4f), o + P(-2f, 3f), ink)
        p.curve(o + P(-2f, 3f), o + P(-4f, 0f), o + P(0f, -1f), ink)
    }

    private fun chain(p: Painter, c: P) {
        val g = Ramp.of(0xFFFFD040.toInt())
        val r = b.neckHalf + 3f
        for (k in 0..10) {
            val a = Math.toRadians((15.0 + k * 15.0))
            val x = c.x + cos(a).toFloat() * r * 1.3f
            val y = c.y + sin(a).toFloat() * r * 1.1f - 1f
            p.px(x, y, if (k % 2 == 0) g.light else g.shadow)
        }
        p.part(g, dither = 0f) { ellipse(c.x, c.y + r * 1.1f + 2.5f, 3f, 3.3f) }
        p.px(c.x - 1f, c.y + r * 1.1f + 1.5f, g.hi)
        p.px(c.x, c.y + r * 1.1f + 3f, st.acc.base)
    }

    /** Arm i; [frontPass] selects whether this call draws gloves/forward arms. */
    private fun arm(p: Painter, j: Joints, pose: Pose, i: Int, frontPass: Boolean) {
        val sh = j.sh[i]; val el = j.el[i]; val hand = j.hand[i]
        val gs = pose.gloveScale[i]
        val gr = b.gloveR * gs
        val toEl = (el - hand).norm()
        val wrist = hand + toEl * (gr * 0.85f)
        val sg = if (i == 0) -1f else 1f
        if (!frontPass) return
        drawArmSkin(p, sh, el, wrist, gs, sg)
        glove(p, hand, gr, toEl, sg, pose.gloveView[i])
        if (pose.streak[i]) streaks(p, hand, gr, toEl)
    }

    private fun drawArmSkin(p: Painter, sh: P, el: P, wrist: P, gs: Float, sg: Float) {
        if (ref) {
            p.part(st.skin, rim = 1) { capsule(el, wrist, b.foreR, b.foreR * 0.85f) }
            p.part(shirt, rim = 1) { ellipse(sh.x + sg, sh.y + 1f, b.armR * 1.4f, b.armR * 1.3f); capsule(sh, el, b.armR * 1.15f, b.armR * 1.05f) }
            return
        }
        p.part(st.skin, rim = 1) {
            ellipse(sh.x + sg * 1f, sh.y + 1f, b.armR * 1.45f, b.armR * 1.35f).bias(0.04f)
            capsule(sh, el, b.armR * 1.1f, b.armR * 0.85f)
            // bicep bulge
            ellipse(sh.lerp(el, 0.5f), b.armR * 1.05f * b.muscle.coerceAtLeast(0.85f), (el - sh).len() * 0.32f + 1f, kotlin.math.atan2(el.y - sh.y, el.x - sh.x)).bias(0.03f)
            capsule(el, wrist, b.foreR * (0.95f + (gs - 1f) * 0.3f), b.foreR * (0.8f + (gs - 1f) * 0.55f))
        }
        if (st.tattoo) {
            val ink = 0xFF283868.toInt()
            val d = (el - sh).norm(); val n = d.perp()
            for (t in floatArrayOf(0.3f, 0.62f)) {
                val m = sh.lerp(el, t)
                p.line(m - n * (b.armR * 1.1f), m + n * (b.armR * 1.1f), ink, clip = true)
            }
            // zig-zag between the bands
            val a = sh.lerp(el, 0.34f); val z = sh.lerp(el, 0.58f)
            var k = 0
            var q = a
            while (k < 4) { val nq = a.lerp(z, (k + 1) / 4f) + n * (if (k % 2 == 0) b.armR * 0.7f else -b.armR * 0.7f); p.line(q, nq, ink, clip = true); q = nq; k++ }
        }
        if (st.robot) { p.px(el.x, el.y, st.skin.hi); p.px(el.x + 1, el.y + 1, st.skin.deep); p.px(sh.x + sg, sh.y, st.skin.hi) }
    }

    fun glove(p: Painter, hand: P, gr: Float, toEl: P, sg: Float, view: GloveView) {
        val inward = P(-sg, 0f)
        if (ref) {
            val hr = gr * 0.42f
            p.part(st.skin, rim = 1) {
                ellipse(hand.x, hand.y, hr, hr * 1.1f)
                if (view == GloveView.PALM_DOWN) capsule(hand + toEl * (-hr * 0.6f), hand + toEl * (-hr * 2.1f), hr * 0.32f, hr * 0.28f)
                else ellipse(hand + inward * (hr * 0.7f), hr * 0.4f, hr * 0.45f)
            }
            return
        }
        // glove casts a shadow down-right onto whatever it overlaps (body, face, other arm)
        p.shadeEllipse(hand.x + gr * 0.3f, hand.y + gr * 0.42f, gr * 1.02f, gr * 1.06f, Lighting.CAST)
        // cuff
        val cuffA = hand + toEl * (gr * 0.7f)
        val cuffB = hand + toEl * (gr * 1.15f)
        if (view != GloveView.FIST) p.part(st.cuff, dither = 0f, falloff = false) { capsule(cuffA, cuffB, gr * 0.62f, gr * 0.55f) }
        p.part(st.gloves, rim = 1, dither = 0.07f, falloff = false) {
            ellipse(hand.x, hand.y, gr, gr * 1.05f).bias(0.06f)
            when (view) {
                GloveView.GUARD -> ellipse(hand + inward * (gr * 0.72f) + toEl * (gr * 0.2f), gr * 0.38f, gr * 0.5f).bias(0.05f)
                GloveView.FIST -> ellipse(hand + inward * (gr * 0.55f) + P(0f, gr * 0.42f), gr * 0.45f, gr * 0.36f).bias(0.05f)
                GloveView.PALM_DOWN -> ellipse(hand + inward * (gr * 0.6f) + P(0f, -gr * 0.3f), gr * 0.4f, gr * 0.4f)
            }
        }
        val dk = st.gloves.deep
        when (view) {
            GloveView.GUARD -> {
                // finger crease
                val a = hand + inward * (gr * 0.35f) + toEl * (-gr * 0.1f)
                p.curve(a + P(0f, -gr * 0.5f), a + inward * (gr * 0.05f), a + P(0f, gr * 0.45f), dk, clip = true)
            }
            GloveView.FIST -> {
                val y = hand.y - gr * 0.15f
                p.curve(P(hand.x - gr * 0.75f, y), P(hand.x, y + gr * 0.25f), P(hand.x + gr * 0.75f, y), dk, clip = true)
                for (k in -1..1) p.line(hand.x + k * gr * 0.32f, y + gr * 0.05f - gr * 0.3f, hand.x + k * gr * 0.32f, y - gr * 0.05f, dk, clip = true)
            }
            GloveView.PALM_DOWN -> p.curve(P(hand.x - gr * 0.7f, hand.y + gr * 0.1f), P(hand.x, hand.y + gr * 0.4f), P(hand.x + gr * 0.7f, hand.y + gr * 0.1f), dk, clip = true)
        }
        // glossy leather: specular arc along the lit upper-left shoulder of the glove
        p.curve(P(hand.x - gr * 0.66f, hand.y + gr * 0.05f), P(hand.x - gr * 0.66f, hand.y - gr * 0.66f), P(hand.x + gr * 0.05f, hand.y - gr * 0.74f), st.gloves.light, clip = true)
        // specular
        val hx = hand.x - gr * 0.45f; val hy = hand.y - gr * 0.5f
        p.px(hx, hy, st.gloves.hi); p.px(hx + 1, hy, st.gloves.hi); p.px(hx, hy + 1, st.gloves.hi)
        if (gr > 13f) { p.px(hx + 2, hy, st.gloves.light); p.px(hx, hy + 2, st.gloves.light); p.px(hx + 1, hy + 1, Colors.WHITE) }
    }

    private fun streaks(p: Painter, hand: P, gr: Float, toEl: P) {
        val c = 0xC0FFFFFF.toInt()
        for (k in 0..5) {
            val a = (k * 60.0 + 20.0) * Math.PI / 180
            val d = P(cos(a).toFloat(), sin(a).toFloat())
            val s = hand + d * (gr * 1.12f)
            val e = hand + d * (gr * 1.35f + (k % 2) * 2f)
            fun inside(q: P) = P(q.x.coerceIn(4f, b.w - 5f), q.y.coerceIn(4f, b.h - 5f))
            if (inside(s) == s) p.line(s, inside(e), c)
        }
    }

    private fun overlays(p: Painter, j: Joints, pose: Pose) {
        val h = j.head
        if (pose.stars >= 0) stars(p, h, pose.stars)
        if (pose.sweat > 0) {
            for (k in 0 until pose.sweat) {
                val side = if (k % 2 == 0) 1f else -1f
                val x = h.x + side * (b.headRx + 3f + k * 2.5f)
                val y = h.y - b.headRy * 0.3f + k * 3f - (pose.sweat % 2)
                drop(p, x, y)
            }
        }
        if (pose.glint) {
            val gx = h.x + b.headRx * 0.85f; val gy = h.y - b.headRy * 0.35f
            sparkle(p, gx, gy, 4)
        }
    }

    fun drop(p: Painter, x: Float, y: Float) {
        p.px(x, y, 0xFFE8F8FF.toInt()); p.px(x, y + 1, 0xFF9FD8FF.toInt()); p.px(x - 1, y + 1, 0xFFE8F8FF.toInt()); p.px(x + 1, y + 1, 0xFF5AA8F0.toInt()); p.px(x, y + 2, 0xFF5AA8F0.toInt())
        p.px(x, y - 1, 0xFF9FD8FF.toInt())
    }

    private fun sparkle(p: Painter, x: Float, y: Float, r: Int) {
        val c1 = 0xFFFFFFFF.toInt(); val c2 = 0xFFFFE860.toInt()
        for (k in -r..r) { p.px(x + k, y, if (abs(k) < 2) c1 else c2); p.px(x, y + k, if (abs(k) < 2) c1 else c2) }
        p.px(x - 1, y - 1, c2); p.px(x + 1, y + 1, c2); p.px(x + 1, y - 1, c2); p.px(x - 1, y + 1, c2)
    }

    private fun stars(p: Painter, h: P, phase: Int) {
        for (k in 0..2) {
            val a = (phase * 30.0 + k * 120.0) * Math.PI / 180
            val x = h.x + cos(a).toFloat() * (b.headRx * 1.5f)
            val y = h.y - b.headRy * 1.05f + sin(a).toFloat() * 3.5f
            Effects.drawStar(p, x, y, 3.2f, if (k == 0) 0xFFFFE040.toInt() else if (k == 1) 0xFFFFFFFF.toInt() else 0xFF80F0FF.toInt())
        }
    }

    /** Knocked-down boxer flat on his back, seen from his feet (strong foreshortening, soles toward the viewer). */
    private fun drawLying(p: Painter, pose: Pose) {
        val cx = b.cx + pose.dx
        val gy = b.groundY - 1f - pose.dy
        val legLen = (b.thighLen + b.shinLen) * 0.42f
        val hipY = gy - legLen - 3f
        val waistY = hipY - b.trunksLen * 0.3f
        val chestY = waistY - b.torsoLen * 0.42f
        val headC = P(cx + pose.headTurn * 3f, chestY - b.headRy * 0.45f)
        // arms flung out on the canvas
        for (i in 0..1) {
            val sg = if (i == 0) -1f else 1f
            val sh = P(cx + sg * b.shoulderHalf * 0.85f, chestY + 1f)
            val el = P(cx + sg * (b.shoulderHalf + b.upperArm * 0.6f), chestY - 3f + i * 2f)
            val hand = P((cx + sg * (b.shoulderHalf + b.armLen * 0.7f)).coerceIn(b.gloveR + 1f, b.w - b.gloveR - 1f), chestY - 10f + i * 3f)
            p.part(st.skin, rim = 1) { capsule(sh, el, b.armR, b.armR * 0.85f); capsule(el, hand, b.foreR, b.foreR * 0.8f) }
            glove(p, hand, b.gloveR * 0.92f, (el - hand).norm(), sg, GloveView.PALM_DOWN)
        }
        val hp = Pose().apply { face = pose.face; stars = pose.stars; tongue = pose.tongue; headSquash = 1.6f; headTurn = pose.headTurn }
        Heads.drawFront(p, headC, b.headRx * 0.95f, b.headRy * 0.78f, st, hp)
        // foreshortened torso
        p.part(st.skin, rim = 1) {
            ellipse(cx, chestY + 3f, b.shoulderHalf * 0.9f, b.torsoLen * 0.17f + 2f)
            ellipse(cx, (chestY + waistY) / 2f + 2f, b.waistHalf + 1f + b.belly * 7f, (waistY - chestY) * 0.55f + b.belly * 3f).bias(0.05f)
        }
        p.curve(P(cx - b.chestHalf * 0.8f, chestY + 4f), P(cx - b.chestHalf * 0.4f, chestY + 7f), P(cx - 1f, chestY + 5f), st.skin.deep, clip = true)
        p.curve(P(cx + b.chestHalf * 0.8f, chestY + 4f), P(cx + b.chestHalf * 0.4f, chestY + 7f), P(cx + 1f, chestY + 5f), st.skin.deep, clip = true)
        // trunks
        val tw = b.waistHalf + 2f + b.belly * 5f
        p.part(st.trunks, rim = 1) { poly(P(cx - tw, waistY - 1f), P(cx + tw, waistY - 1f), P(cx + b.hipHalf + 4f, hipY + 5f), P(cx, hipY + 3f), P(cx - b.hipHalf - 4f, hipY + 5f), dome = 0.7f) }
        p.part(st.stripe, dither = 0f) { rect(cx - tw - 0.5f, waistY - 2f, cx + tw + 0.5f, waistY + 1.5f, dome = 0.8f) }
        // straight legs splayed toward the viewer
        for (i in 0..1) {
            val sg = if (i == 0) -1f else 1f
            val hipJ = P(cx + sg * b.hipHalf * 0.6f, hipY + 1f)
            val foot = P(cx + sg * (b.hipHalf * 0.9f + 8f), gy - 4f)
            val knee = hipJ.lerp(foot, 0.5f) + P(sg * 1f, -1f)
            p.part(st.skin, rim = 1) { capsule(hipJ, knee, b.legR * 1.15f, b.legR * 1.05f); capsule(knee, foot, b.legR * 1.05f, b.legR * 0.9f) }
            p.part(st.white, dither = 0f) { ellipse(foot.x, foot.y - 1f, b.legR * 1.0f, 2.4f) }
            p.part(st.shoes, rim = 1) { ellipse(foot.x, foot.y + 2f, b.legR * 1.2f, b.legR * 1.0f + 1f) }
            val sole = Ramp.of(Colors.lerp(look.shoes, 0xFFB0A090.toInt(), 0.55f))
            p.part(sole, dither = 0f) { ellipse(foot.x, foot.y + 2.6f, b.legR * 0.85f, b.legR * 0.7f + 0.5f) }
            for (k in -1..1) p.px(foot.x + k * 2, foot.y + 2.5f, sole.shadow)
        }
        if (pose.stars >= 0) stars(p, headC, pose.stars)
    }
}
