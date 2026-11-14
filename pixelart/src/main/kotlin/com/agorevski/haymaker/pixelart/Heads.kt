package com.agorevski.haymaker.pixelart

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Decoded look: material ramps and signature flags. */
class Style(val look: BoxerLook) {
    private val tags = look.signature.lowercase()
    val robot = "robot" in tags
    val clown = "clown" in tags
    val tattoo = "tattoo" in tags
    val scar = "scar" in tags
    val zombie = "zombie" in tags
    val gold = "gold" in tags
    val referee = "referee" in tags
    val metal = robot || gold

    val skinColor: Int = when {
        robot -> 0xFF98A6BC.toInt()
        gold -> 0xFFE6AE2E.toInt()
        zombie -> 0xFF8DB87A.toInt()
        else -> look.skin
    }
    val skin = Ramp.of(skinColor)
    val hair = Ramp.of(look.hairColor)
    val trunks = Ramp.of(look.trunks)
    val stripe = Ramp.of(look.trunkStripe)
    val gloves = Ramp.of(look.gloves)
    val shoes = Ramp.of(look.shoes)
    val acc = Ramp.of(look.accessoryColor)
    val cuff = Ramp.of(if (Colors.luminance(look.gloves) > 0.75f) 0xFF404050.toInt() else 0xFFEEEAE0.toInt())
    val white = Ramp.of(0xFFF2F0EA.toInt())
    val ink = 0xFF1C1018.toInt()
    val eye = look.eyeColor
    val mouthDark = 0xFF4A0E18.toInt()
    val tongue = 0xFFE05068.toInt()
    val teeth = 0xFFFFFCF0.toInt()
    val browColor: Int = if (look.hair == HairStyle.BALD || robot) skin.outline else hair.deep
    val mouthguard = if (Colors.luminance(look.trunks) > 0.8f) 0xFF3080E0.toInt() else look.trunks
}

/** Head rendering for front (face) and back views. */
object Heads {
    fun arc(c: P, rx: Float, ry: Float, a0: Float, a1: Float, n: Int = 12): List<P> =
        (0..n).map { i ->
            val a = Math.toRadians((a0 + (a1 - a0) * i / n).toDouble())
            P(c.x + rx * cos(a).toFloat(), c.y + ry * sin(a).toFloat())
        }

    // ---------------------------------------------------------------- FRONT

    fun drawFrontBack(p: Painter, c: P, rx: Float, ry: Float, st: Style) {
        val L = st.look
        when (L.hair) {
            HairStyle.AFRO -> p.part(st.hair, dither = 0.18f) { ellipse(c.x, c.y - ry * 0.32f, rx * 1.62f, ry * 1.36f) }
            HairStyle.LONG -> p.part(st.hair) {
                poly(arc(c, rx * 1.18f, ry * 1.1f, 180f, 360f, 10) + listOf(P(c.x + rx * 1.45f, c.y + ry * 1.45f), P(c.x + rx * 0.6f, c.y + ry * 1.2f), P(c.x - rx * 0.6f, c.y + ry * 1.2f), P(c.x - rx * 1.45f, c.y + ry * 1.45f)), dome = 0.7f)
            }
            HairStyle.MULLET -> p.part(st.hair) {
                poly(P(c.x - rx * 1.05f, c.y - ry * 0.1f), P(c.x + rx * 1.05f, c.y - ry * 0.1f), P(c.x + rx * 1.25f, c.y + ry * 1.25f), P(c.x + rx * 0.7f, c.y + ry * 1.05f), P(c.x - rx * 0.7f, c.y + ry * 1.05f), P(c.x - rx * 1.25f, c.y + ry * 1.25f), dome = 0.6f)
            }
            HairStyle.PONYTAIL -> p.part(st.hair) {
                capsule(P(c.x + rx * 0.6f, c.y - ry * 0.7f), P(c.x + rx * 1.35f, c.y - ry * 0.2f), ry * 0.32f, ry * 0.28f)
                capsule(P(c.x + rx * 1.35f, c.y - ry * 0.2f), P(c.x + rx * 1.5f, c.y + ry * 0.9f), ry * 0.28f, ry * 0.12f)
            }
            else -> {}
        }
        if (L.accessory == Accessory.MASK && !st.robot) {
            // luchador mask laces/tails behind head
            p.part(st.acc) { capsule(P(c.x - rx * 0.4f, c.y - ry * 0.6f), P(c.x - rx * 1.3f, c.y + ry * 0.8f), 1.6f, 1f); capsule(P(c.x + rx * 0.4f, c.y - ry * 0.6f), P(c.x + rx * 1.3f, c.y + ry * 0.8f), 1.6f, 1f) }
        }
    }

    fun drawFront(p: Painter, c0: P, rx0: Float, ry0: Float, st: Style, pose: Pose) {
        val L = st.look
        val rx = rx0 * (1f + pose.headSquash * 0.10f)
        val ry = ry0 * (1f - pose.headSquash * 0.08f)
        val c = c0
        val turn = pose.headTurn
        drawFrontBack(p, c, rx, ry, st)
        // ears
        if (L.accessory != Accessory.HEADGEAR && L.accessory != Accessory.MASK) {
            val earY = c.y + ry * 0.08f
            p.part(st.skin) {
                ellipse(c.x - rx * 0.98f + turn * 1.5f, earY, rx * 0.2f, ry * 0.24f)
                ellipse(c.x + rx * 0.98f + turn * 1.5f, earY, rx * 0.2f, ry * 0.24f)
            }
            if (st.robot) {
                p.part(st.acc) { ellipse(c.x - rx * 1.0f, earY, rx * 0.22f, ry * 0.3f); ellipse(c.x + rx * 1.0f, earY, rx * 0.22f, ry * 0.3f) }
            }
        }
        // skull + jaw
        val th = p.thLight to p.thHi
        if (st.metal) { p.thLight = 0.55f; p.thHi = 0.75f }
        p.part(st.skin, rim = 1, dither = if (st.metal) 0f else 0.08f) {
            ellipse(c.x, c.y - ry * 0.05f, rx, ry * 0.95f)
            ellipse(c.x + turn * 1.2f, c.y + ry * 0.38f, rx * (0.62f + jawW(L) * 0.3f), ry * 0.6f).bias(-0.05f)
        }
        p.thLight = th.first; p.thHi = th.second
        // hair cap & top-of-head
        drawHairFront(p, c, rx, ry, st)
        if (st.zombie) {
            // stitches across forehead
            val y = (c.y - ry * 0.5f).roundToInt()
            for (x in (c.x - rx * 0.5f).roundToInt()..(c.x + rx * 0.1f).roundToInt()) p.px(x, y, st.skin.outline)
            var x = (c.x - rx * 0.45f).roundToInt()
            while (x < c.x + rx * 0.1f) { p.px(x, y - 1, st.skin.outline); p.px(x, y + 1, st.skin.outline); x += 2 }
        }
        val fx = floor(c.x + turn * rx * 0.3f).toInt()
        val ey = floor(c.y + ry * 0.04f).toInt()
        val big = rx >= 11f
        val ew = if (big) 4 else 3
        val eyeDx = if (big) 5 else 4
        // face paint (clown) under features
        if (st.clown) {
            p.part(Ramp.of(0xFFF8F6F0.toInt()), outline = false, blend = Blend.CLIP, dither = 0f) { ellipse(fx + 0.5f, c.y + ry * 0.25f, rx * 0.8f, ry * 0.68f).flat(0.5f) }
            p.part(Ramp.of(0xFFE02838.toInt()), outline = false, dither = 0f) { ellipse(fx + 0.5f, ey + ry * 0.62f, rx * 0.42f, ry * 0.2f).flat(0.5f) }
            for (s in 0..1) {
                val x = if (s == 0) fx - eyeDx else fx + eyeDx
                p.part(Ramp.of(0xFF3060D0.toInt()), outline = false, dither = 0f) { poly(p(x, ey - 5), p(x + 2, ey + 1), p(x, ey + 6), p(x - 2, ey + 1), dome = 0f).flat(0.5f) }
            }
        }
        // signature tattoos on face? (just cheek mark)
        drawEyesAndBrows(p, fx, ey, ew, eyeDx, st, pose)
        // nose
        if (st.robot) {
            p.px(fx, ey + 4, st.skin.shadow); p.px(fx, ey + 5, st.skin.deep)
        } else if (st.clown) {
            p.part(Ramp.of(0xFFF02030.toInt()), dither = 0f) { ellipse(fx + 0.5f, ey + 4.5f, 2.6f, 2.4f) }
        } else {
            p.px(fx + 1, ey + 2, st.skin.shadow); p.px(fx + 1, ey + 3, st.skin.shadow); p.px(fx + 1, ey + 4, st.skin.deep)
            p.px(fx - 1, ey + 4, st.skin.deep); p.px(fx, ey + 5, st.skin.shadow); p.px(fx, ey + 3, st.skin.light); p.px(fx, ey + 4, st.skin.base)
            if (L.body == BodyType.HEAVY || L.body == BodyType.GIANT) { p.px(fx - 2, ey + 4, st.skin.shadow); p.px(fx + 2, ey + 4, st.skin.deep) }
        }
        val my = floor(c.y + ry * 0.56f).toInt()
        when (L.facialHair) {
            FacialHair.BEARD -> p.part(st.hair, dither = 0.15f) {
                poly(arc(P(c.x + turn * 1.2f, c.y + ry * 0.12f), rx * 1.0f, ry * 0.95f, 0f, 180f, 10).let { listOf(P(c.x - rx * 0.98f, c.y - ry * 0.05f)) + it.reversed() + listOf(P(c.x + rx * 0.98f, c.y - ry * 0.05f), P(fx + rx * 0.55f, my - 1f), P(fx - rx * 0.55f, my - 1f)) }, dome = 0.7f)
            }
            FacialHair.GOATEE -> p.part(st.hair) { ellipse(fx + 0.5f, my + 4.5f, 3.2f, 3.4f) }
            FacialHair.SIDEBURNS -> p.part(st.hair) {
                poly(p(c.x - rx * 0.98f, c.y - ry * 0.3f), p(c.x - rx * 0.72f, c.y - ry * 0.3f), p(c.x - rx * 0.62f, c.y + ry * 0.55f), p(c.x - rx * 0.85f, c.y + ry * 0.5f))
                poly(p(c.x + rx * 0.98f, c.y - ry * 0.3f), p(c.x + rx * 0.72f, c.y - ry * 0.3f), p(c.x + rx * 0.62f, c.y + ry * 0.55f), p(c.x + rx * 0.85f, c.y + ry * 0.5f))
            }
            else -> {}
        }
        if (st.scar) {
            val sx = fx + eyeDx
            val scar = 0xFFA83848.toInt()
            for (k in -5..6) p.px(sx - 2 + (k + 5) / 3, ey + k, scar)
            for (k in intArrayOf(-3, 0, 3)) { p.px(sx - 3 + (k + 5) / 3, ey + k, st.skin.deep); p.px(sx - 1 + (k + 5) / 3, ey + k, st.skin.deep) }
        }
        if (pose.blush || pose.face == Face.HURT_BIG) {
            val bc = Colors.withAlpha(0xFFE04050.toInt(), 110)
            for (s in listOf(fx - eyeDx - 1, fx + eyeDx - 1)) { p.px(s, ey + 4, bc); p.px(s + 1, ey + 4, bc); p.px(s + 2, ey + 4, bc) }
        }
        drawMouth(p, fx, my, st, pose, big)
        when (L.facialHair) {
            FacialHair.MUSTACHE, FacialHair.GOATEE -> p.part(st.hair, dither = 0f) { capsule(p(fx - 3.5f, my - 1.3f), p(fx + 4.5f, my - 1.3f), 1.5f, 1.5f) }
            FacialHair.HANDLEBAR -> p.part(st.hair, dither = 0f) {
                capsule(p(fx - 4f, my - 1.5f), p(fx + 5f, my - 1.5f), 1.6f, 1.6f)
                capsule(p(fx - 4f, my - 1.5f), p(fx - 7f, my - 4.5f), 1.3f, 0.9f)
                capsule(p(fx + 5f, my - 1.5f), p(fx + 8f, my - 4.5f), 1.3f, 0.9f)
            }
            else -> {}
        }
        if (pose.face == Face.SAD || pose.face == Face.HURT || pose.face == Face.HURT_BIG || pose.sweat > 0) {
            // forehead sweat beads
            val sw = 0xFF9FE0FF.toInt()
            p.px(fx - eyeDx - 3, ey - 5, sw); p.px(fx - eyeDx - 3, ey - 4, 0xFF4090E0.toInt())
            p.px(fx + eyeDx + 4, ey - 3, sw); p.px(fx + eyeDx + 4, ey - 2, 0xFF4090E0.toInt())
        }
        drawHeadAccessory(p, c, rx, ry, st, pose, fx, ey, eyeDx, ew)
    }

    private fun jawW(L: BoxerLook) = when (L.body) { BodyType.HEAVY -> 1f; BodyType.GIANT -> 0.9f; BodyType.SHORT -> 0.7f; BodyType.ATHLETIC -> 0.55f; BodyType.SKINNY -> 0.2f }

    private fun drawHairFront(p: Painter, c: P, rx: Float, ry: Float, st: Style) {
        val L = st.look
        val hairline = { depth: Float ->
            listOf(P(c.x + rx * 1.02f, c.y - ry * 0.05f), P(c.x + rx * 0.75f, c.y - ry * depth), P(c.x + rx * 0.2f, c.y - ry * (depth + 0.08f)), P(c.x - rx * 0.3f, c.y - ry * (depth + 0.02f)), P(c.x - rx * 0.8f, c.y - ry * (depth - 0.05f)), P(c.x - rx * 1.02f, c.y - ry * 0.05f))
        }
        val capPts = { grow: Float, depth: Float -> arc(P(c.x, c.y - ry * 0.05f), rx + grow, ry * 0.95f + grow, 178f, 362f, 14) + hairline(depth) }
        when (L.hair) {
            HairStyle.BALD -> {
                p.px(c.x - rx * 0.45f, c.y - ry * 0.7f, st.skin.hi); p.px(c.x - rx * 0.35f, c.y - ry * 0.75f, st.skin.hi)
            }
            HairStyle.BUZZ -> {
                p.part(st.hair, dither = 0.25f) { poly(capPts(0.4f, 0.55f), dome = 0.85f) }
                stipple(p, c, rx, ry, st.hair.light, 3)
            }
            HairStyle.AFRO -> {
                p.part(st.hair, dither = 0.2f) { poly(capPts(0.8f, 0.5f), dome = 0.8f) }
                stipple(p, c, rx, ry, st.hair.light, 2)
            }
            HairStyle.MOHAWK -> {
                p.part(st.hair, dither = 0.12f) {
                    val pts = ArrayList<P>()
                    pts += P(c.x - 3.5f, c.y - ry * 0.45f)
                    val spikes = 4
                    for (i in 0..spikes) {
                        val t = i / spikes.toFloat()
                        val a = Math.toRadians((215.0 + 110.0 * t))
                        val tipR = 1.55f + 0.12f * kotlin.math.sin(t * 3.14f)
                        pts += P(c.x - 4f + 8f * t + cos(a).toFloat() * rx * 0.25f, c.y - ry * 0.05f - ry * tipR * (0.85f + 0.15f * kotlin.math.sin(t * 3.14f)))
                        if (i < spikes) pts += P(c.x - 3f + 8f * (t + 0.5f / spikes), c.y - ry * 1.05f)
                    }
                    pts += P(c.x + 3.5f, c.y - ry * 0.45f)
                    poly(pts, dome = 0.5f)
                }
                p.line(c.x - 1f, c.y - ry * 0.5f, c.x - 1f, c.y - ry * 1.3f, st.hair.light, clip = true)
                // shaved sides stubble
                stubble(p, c, rx, ry, st.hair.shadow)
            }
            HairStyle.PONYTAIL, HairStyle.TOPKNOT -> {
                p.part(st.hair, dither = 0.05f) { poly(capPts(0.5f, 0.55f), dome = 0.9f) }
                // comb lines
                for (k in -2..2) p.line(c.x + k * rx * 0.25f, c.y - ry * 0.55f, c.x + k * rx * 0.3f, c.y - ry * 0.92f, st.hair.light, clip = true)
                if (L.hair == HairStyle.TOPKNOT) {
                    p.part(st.hair) { ellipse(c.x, c.y - ry * 1.18f, rx * 0.42f, ry * 0.32f) }
                    p.part(st.acc) { rect(c.x - 2.5f, c.y - ry * 0.98f, c.x + 2.5f, c.y - ry * 0.88f) }
                }
            }
            HairStyle.POMPADOUR -> {
                p.part(st.hair, dither = 0.05f) {
                    poly(capPts(0.5f, 0.5f), dome = 0.9f)
                    ellipse(c.x + rx * 0.05f, c.y - ry * 1.08f, rx * 1.08f, ry * 0.55f, -0.18f)
                    ellipse(c.x + rx * 0.45f, c.y - ry * 1.2f, rx * 0.6f, ry * 0.42f, -0.3f).bias(0.08f)
                }
                p.curve(P(c.x - rx * 0.7f, c.y - ry * 0.9f), P(c.x, c.y - ry * 1.35f), P(c.x + rx * 0.6f, c.y - ry * 1.0f), st.hair.hi, clip = true)
                p.curve(P(c.x - rx * 0.5f, c.y - ry * 0.7f), P(c.x + rx * 0.1f, c.y - ry * 1.05f), P(c.x + rx * 0.7f, c.y - ry * 0.7f), st.hair.light, clip = true)
            }
            HairStyle.LONG -> {
                p.part(st.hair, dither = 0.08f) {
                    poly(capPts(0.8f, 0.5f), dome = 0.85f)
                    poly(P(c.x - rx * 1.08f, c.y - ry * 0.4f), P(c.x - rx * 0.78f, c.y - ry * 0.4f), P(c.x - rx * 0.86f, c.y + ry * 0.7f), P(c.x - rx * 1.2f, c.y + ry * 1.1f), dome = 0.5f)
                    poly(P(c.x + rx * 1.08f, c.y - ry * 0.4f), P(c.x + rx * 0.78f, c.y - ry * 0.4f), P(c.x + rx * 0.86f, c.y + ry * 0.7f), P(c.x + rx * 1.2f, c.y + ry * 1.1f), dome = 0.5f)
                }
                p.line(c.x - 1, c.y - ry * 0.98f, c.x - 1, c.y - ry * 0.6f, st.hair.deep, clip = true)
            }
            HairStyle.SPIKY -> {
                p.part(st.hair, dither = 0.1f) {
                    poly(capPts(0.5f, 0.5f), dome = 0.85f)
                    for (i in 0..6) {
                        val a = 190f + i * 26.5f
                        val ar = Math.toRadians(a.toDouble())
                        val base = P(c.x + rx * 0.85f * cos(ar).toFloat(), c.y - ry * 0.05f + ry * 0.85f * sin(ar).toFloat())
                        val tip = P(c.x + rx * 1.55f * cos(ar).toFloat(), c.y - ry * 0.05f + ry * 1.45f * sin(ar).toFloat())
                        val side = P(-sin(ar).toFloat(), cos(ar).toFloat()) * 3.2f
                        poly(base + side, tip, base - side, dome = 0.3f)
                    }
                }
            }
            HairStyle.MULLET -> {
                p.part(st.hair, dither = 0.1f) { poly(capPts(0.6f, 0.62f), dome = 0.85f) }
                p.line(c.x - rx * 0.4f, c.y - ry * 0.75f, c.x + rx * 0.2f, c.y - ry * 0.85f, st.hair.light, clip = true)
            }
        }
    }

    private fun stipple(p: Painter, c: P, rx: Float, ry: Float, col: Int, every: Int) {
        val x0 = (c.x - rx).toInt(); val x1 = (c.x + rx).toInt()
        val y0 = (c.y - ry * 1.2f).toInt(); val y1 = (c.y).toInt()
        for (y in y0..y1) for (x in x0..x1) if (Hash.int(x, y, 7) % (every * 3) == 0 && x < c.x + rx * 0.2f) p.pxClip(x, y, col)
    }

    private fun stubble(p: Painter, c: P, rx: Float, ry: Float, col: Int) {
        for (y in (c.y - ry * 0.8f).toInt()..(c.y - ry * 0.15f).toInt()) for (x in (c.x - rx).toInt()..(c.x + rx).toInt()) {
            if (kotlin.math.abs(x - c.x) < 4f) continue
            val u = (x + 0.5f - c.x) / rx; val v = (y + 0.5f - c.y) / ry
            if (u * u + v * v < 0.92f && (x + y) % 2 == 0 && Hash.int(x, y) % 3 == 0) p.px(x, y, Colors.withAlpha(col, 150))
        }
    }

    private fun drawEyesAndBrows(p: Painter, fx: Int, ey: Int, ew: Int, eyeDx: Int, st: Style, pose: Pose) {
        val ink = st.ink
        val white = st.teeth
        val f = pose.face
        val L = st.look
        val maskEyes = L.accessory == Accessory.MASK
        for (side in 0..1) {
            val x0 = if (side == 0) fx - eyeDx - ew / 2 else fx + eyeDx - ew / 2 + (if (ew == 4) 1 else 0)
            val inner = side == 0 // left eye inner side is to the right
            val patch = L.accessory == Accessory.EYEPATCH && side == 1
            if (patch) continue
            if (maskEyes) {
                // white eye-hole trim around eye
                p.part(Ramp.of(0xFFF8F8F8.toInt()), dither = 0f) { ellipse(x0 + ew / 2f, ey + 1.6f, ew / 2f + 2.2f, 3.4f) }
            }
            if (st.robot) {
                val glow = if (pose.glint) 0xFFFFFF60.toInt() else 0xFFFF3030.toInt()
                for (x in x0 - 1..x0 + ew) { p.px(x, ey, ink); p.px(x, ey + 1, glow); p.px(x, ey + 2, ink) }
                p.px(x0, ey + 1, 0xFFFFE0E0.toInt())
                continue
            }
            fun pupilCols(): IntArray = if (ew == 4) (if (inner) intArrayOf(x0 + 2, x0 + 3) else intArrayOf(x0, x0 + 1)) else (if (inner) intArrayOf(x0 + 1, x0 + 2) else intArrayOf(x0, x0 + 1))
            val pupil = if (Colors.luminance(st.eye) < 0.12f) 0xFF20141C.toInt() else st.eye
            when (f) {
                Face.NEUTRAL, Face.SAD, Face.HURT -> if (f == Face.HURT) {
                    squeeze(p, x0, ey, ew, inner, ink)
                } else {
                    for (x in x0 until x0 + ew) { p.px(x, ey, ink); p.px(x, ey + 1, white); p.px(x, ey + 2, white) }
                    if (f == Face.SAD) for (x in x0 until x0 + ew) p.px(x, ey + 1, st.skin.deep)
                    for (x in pupilCols()) { p.px(x, ey + 1, pupil); p.px(x, ey + 2, pupil) }
                    p.px(pupilCols()[0], ey + 1, Colors.lerp(pupil, white, 0.5f))
                    p.px(if (inner) x0 - 1 else x0 + ew, ey, ink)
                }
                Face.FOCUS, Face.ANGRY, Face.WINDUP, Face.SMUG -> {
                    for (x in x0 until x0 + ew) { p.px(x, ey, ink); p.px(x, ey + 1, ink); p.px(x, ey + 2, white) }
                    for (x in pupilCols()) p.px(x, ey + 2, pupil)
                    p.px(if (inner) x0 - 1 else x0 + ew, ey + 1, ink)
                    p.px(if (inner) x0 + ew - 1 else x0, ey, st.skin.base)
                    if (pose.glint) {
                        for (x in x0 until x0 + ew) p.px(x, ey + 2, 0xFFFFF0A0.toInt())
                        for (x in pupilCols()) p.px(x, ey + 2, 0xFFFFFFFF.toInt())
                    }
                }
                Face.HURT_BIG -> {
                    squeeze(p, x0, ey, ew, inner, ink)
                    p.px(x0 + ew / 2, ey + 3, 0xFF9FE0FF.toInt()); p.px(x0 + ew / 2, ey + 4, 0xFF60B0F0.toInt())
                }
                Face.GRIN, Face.LAUGH, Face.SHOUT -> {
                    p.px(x0, ey + 2, ink); p.px(x0 + 1, ey + 1, ink); p.px(x0 + ew - 2, ey + 1, ink); p.px(x0 + ew - 1, ey + 2, ink)
                    if (ew == 4) { p.px(x0 + 1, ey + 1, ink); p.px(x0 + 2, ey + 1, ink) }
                }
                Face.DIZZY -> {
                    for (x in x0 - 1..x0 + ew) for (y in ey - 1..ey + 3) p.px(x, y, white)
                    for (x in x0 - 1..x0 + ew) { p.px(x, ey - 1, ink); p.px(x, ey + 3, ink) }
                    for (y in ey - 1..ey + 3) { p.px(x0 - 1, y, ink); p.px(x0 + ew, y, ink) }
                    val sp = (pose.stars + side) % 4
                    val sx = x0 + (if (sp < 2) 0 else ew - 1) + 0; val sy = ey + (if (sp % 3 == 0) 0 else 2)
                    p.px(sx, sy, pupil); p.px(x0 + ew / 2, ey + 1, pupil)
                }
                Face.KO -> {
                    for (k in 0..2) { p.px(x0 + k, ey + k, ink); p.px(x0 + 2 - k, ey + k, ink) }
                }
            }
            // brows
            val bOuter = if (side == 0) x0 - 1 else x0 + ew
            val bInner = if (side == 0) x0 + ew else x0 - 1
            val by = ey - 3
            val (dyO, dyI) = when (f) {
                Face.ANGRY, Face.WINDUP, Face.FOCUS -> -1 to 2
                Face.SAD, Face.HURT, Face.HURT_BIG -> 1 to -1
                Face.DIZZY -> if (side == 0) -2 to -1 else 1 to 1
                Face.SMUG -> if (side == 1) -2 to -1 else 0 to 1
                Face.GRIN, Face.LAUGH, Face.SHOUT -> -1 to -1
                Face.KO -> 0 to 0
                Face.NEUTRAL -> 0 to 1
            }
            val bc = if (maskEyes) st.acc.outline else st.browColor
            p.line(bOuter.toFloat(), (by + dyO).toFloat(), bInner.toFloat(), (by + dyI).toFloat(), bc)
            p.line(bOuter.toFloat(), (by + dyO - 1).toFloat(), bInner.toFloat(), (by + dyI - 1).toFloat(), bc)
        }
    }

    private fun squeeze(p: Painter, x0: Int, ey: Int, ew: Int, inner: Boolean, ink: Int) {
        // ">" for the left eye, "<" for the right
        if (inner) { p.px(x0, ey, ink); p.px(x0 + 1, ey, ink); p.px(x0 + 2, ey + 1, ink); p.px(x0 + 3, ey + 1, ink); p.px(x0, ey + 2, ink); p.px(x0 + 1, ey + 2, ink) }
        else { p.px(x0 + ew - 1, ey, ink); p.px(x0 + ew - 2, ey, ink); p.px(x0 + ew - 3, ey + 1, ink); p.px(x0 + ew - 4, ey + 1, ink); p.px(x0 + ew - 1, ey + 2, ink); p.px(x0 + ew - 2, ey + 2, ink) }
    }

    private fun drawMouth(p: Painter, fx: Int, my: Int, st: Style, pose: Pose, big: Boolean) {
        val ink = st.skin.outline
        val dark = st.mouthDark
        val teeth = st.teeth
        val hw = if (big) 3 else 2
        when (pose.face) {
            Face.NEUTRAL, Face.FOCUS -> {
                for (x in fx - hw..fx + hw) p.px(x, my, ink)
                for (x in fx - hw + 1..fx + hw - 1) p.px(x, my + 1, st.skin.light)
                p.px(fx - hw - 1, my - 1, st.skin.shadow)
            }
            Face.SAD -> {
                for (x in fx - hw + 1..fx + hw - 1) p.px(x, my, ink)
                p.px(fx - hw, my + 1, ink); p.px(fx + hw, my + 1, ink)
            }
            Face.ANGRY, Face.WINDUP -> {
                for (x in fx - hw - 1..fx + hw + 1) { p.px(x, my - 1, ink); p.px(x, my + 2, ink) }
                for (x in fx - hw..fx + hw) { p.px(x, my, teeth); p.px(x, my + 1, teeth) }
                p.px(fx - hw - 1, my, ink); p.px(fx - hw - 1, my + 1, ink); p.px(fx + hw + 1, my, ink); p.px(fx + hw + 1, my + 1, ink)
                var x = fx - hw + 1
                while (x < fx + hw) { p.px(x, my, 0xFFB8B0A8.toInt()); p.px(x, my + 1, 0xFFB8B0A8.toInt()); x += 2 }
            }
            Face.GRIN, Face.SMUG -> {
                for (x in fx - hw..fx + hw) { p.px(x, my, ink); p.px(x, my + 1, teeth) }
                for (x in fx - hw + 1..fx + hw - 1) p.px(x, my + 2, ink)
                p.px(fx - hw - 1, my - 1, ink); p.px(fx + hw + 1, my - 1, ink)
                p.px(fx - hw, my + 1, ink); p.px(fx + hw, my + 1, ink)
                if (pose.face == Face.SMUG) p.px(fx + hw + 2, my - 2, ink)
            }
            Face.LAUGH, Face.SHOUT -> {
                val h = if (big) 5 else 4
                for (y in 0 until h) {
                    val ww = if (y == 0 || y == h - 1) hw else hw + 1
                    for (x in fx - ww..fx + ww) p.px(x, my - 1 + y, dark)
                    p.px(fx - ww - 1, my - 1 + y, ink); p.px(fx + ww + 1, my - 1 + y, ink)
                }
                for (x in fx - hw..fx + hw) { p.px(x, my - 2, ink); p.px(x, my + h - 1, ink); p.px(x, my - 1, teeth) }
                for (x in fx - hw + 1..fx + hw - 1) p.px(x, my + h - 2, st.tongue)
            }
            Face.HURT, Face.HURT_BIG -> {
                // open, askew mouth with mouthguard showing
                val h = if (pose.face == Face.HURT_BIG) 4 else 3
                for (y in 0 until h) for (x in fx - hw + y / 2..fx + hw + 1 - y / 2) p.px(x, my + y, dark)
                for (x in fx - hw..fx + hw + 1) { p.px(x, my, st.mouthguard); p.px(x, my - 1, ink) }
                for (x in fx - hw + 1..fx + hw) p.px(x, my + h, ink)
                if (pose.spit) { p.px(fx + hw + 3, my + 1, 0xFFE0F4FF.toInt()); p.px(fx + hw + 5, my, 0xFFE0F4FF.toInt()); p.px(fx + hw + 4, my + 3, 0xFFB0D8FF.toInt()) }
            }
            Face.DIZZY -> {
                for (x in fx - hw..fx + hw) p.px(x, my + (if ((x - fx) % 2 == 0) 0 else 1), ink)
                if (pose.tongue) { p.px(fx + 1, my + 1, st.tongue); p.px(fx + 2, my + 1, st.tongue); p.px(fx + 1, my + 2, st.tongue); p.px(fx + 2, my + 2, Colors.darken(st.tongue, 0.3f)); p.px(fx + 1, my + 3, Colors.darken(st.tongue, 0.3f)) }
            }
            Face.KO -> {
                for (y in 0..3) for (x in fx - 1..fx + 1) p.px(x, my + y, dark)
                for (x in fx - 1..fx + 1) { p.px(x, my - 1, ink); p.px(x, my + 4, ink) }
                for (y in 0..3) { p.px(fx - 2, my + y, ink); p.px(fx + 2, my + y, ink) }
                p.px(fx, my + 3, st.tongue)
            }
        }
    }

    private fun drawHeadAccessory(p: Painter, c: P, rx: Float, ry: Float, st: Style, pose: Pose, fx: Int, ey: Int, eyeDx: Int, ew: Int) {
        val a = st.acc
        val top = c.y - ry
        when (st.look.accessory) {
            Accessory.HEADBAND -> {
                p.part(a, dither = 0.05f) { poly(arc(P(c.x, c.y - ry * 0.05f), rx + 0.6f, ry * 0.95f + 0.6f, 190f, 350f, 10).let { pts -> pts + pts.reversed().map { P(it.x, it.y + 3.5f) } }, dome = 0.7f) }
                p.part(a) { capsule(P(c.x + rx * 0.9f, c.y - ry * 0.25f), P(c.x + rx * 1.5f, c.y + ry * 0.2f), 1.5f, 1.1f); capsule(P(c.x + rx * 0.9f, c.y - ry * 0.25f), P(c.x + rx * 1.7f, c.y - ry * 0.05f), 1.4f, 1f) }
            }
            Accessory.SUNGLASSES -> {
                val lens = Ramp.of(0xFF202838.toInt())
                p.part(lens, dither = 0f) {
                    rect(fx - eyeDx - ew / 2 - 2, ey - 1, fx - 1, ey + 3, dome = 0.8f)
                    rect(fx + 1, ey - 1, fx + eyeDx + ew / 2 + 2, ey + 3, dome = 0.8f)
                    rect(fx - 2, ey - 1, fx + 2, ey + 0.5f, dome = 0f)
                }
                p.px(fx - eyeDx - 1, ey, 0xFFFFFFFF.toInt()); p.px(fx - eyeDx, ey, 0xFFB0E0FF.toInt()); p.px(fx + eyeDx - 1, ey, 0xFFFFFFFF.toInt())
                p.px(fx - eyeDx - 2, ey + 1, 0xFF90C0F0.toInt())
            }
            Accessory.CROWN -> {
                val y0 = top + 2f
                p.part(a, dither = 0f) {
                    poly(P(c.x - rx * 0.75f, y0 + 1), P(c.x - rx * 0.85f, y0 - 9), P(c.x - rx * 0.42f, y0 - 4), P(c.x, y0 - 11), P(c.x + rx * 0.42f, y0 - 4), P(c.x + rx * 0.85f, y0 - 9), P(c.x + rx * 0.75f, y0 + 1), dome = 0.7f)
                }
                p.px(c.x, y0 - 3, 0xFFE02040.toInt()); p.px(c.x - rx * 0.45f, y0 - 1, 0xFF2060E0.toInt()); p.px(c.x + rx * 0.45f, y0 - 1, 0xFF20C060.toInt())
                p.px(c.x, y0 - 12, a.hi); p.px(c.x - rx * 0.85f, y0 - 10, a.hi); p.px(c.x + rx * 0.85f, y0 - 10, a.hi)
            }
            Accessory.MASK -> {
                // luchador mask painted over skull, leaving eyes & mouth
                p.part(a, blend = Blend.CLIP, outline = false, dither = 0.05f) { ellipse(c.x, c.y - ry * 0.05f, rx + 1f, ry * 0.97f) }
                // eye trims + eyes again on top
                drawEyesAndBrows(p, fx, ey, ew, eyeDx, st, pose)
                // central flame motif
                val mcol = st.white.base
                p.line(c.x, c.y - ry * 0.95f, c.x, c.y - ry * 0.45f, mcol)
                p.line(c.x - 3, c.y - ry * 0.85f, c.x, c.y - ry * 0.45f, mcol)
                p.line(c.x + 3, c.y - ry * 0.85f, c.x, c.y - ry * 0.45f, mcol)
                // mouth opening re-drawn
                val my = floor(c.y + ry * 0.56f).toInt()
                p.part(Ramp.of(st.skinColor), dither = 0f) { ellipse(fx + 0.5f, my + 1f, 4.5f, 3.2f) }
                drawMouth(p, fx, my, st, pose, rx >= 11f)
            }
            Accessory.BANDANA -> {
                p.part(a, dither = 0.05f) {
                    poly(arc(P(c.x, c.y - ry * 0.05f), rx + 1.2f, ry * 0.95f + 1.2f, 180f, 360f, 14) + listOf(P(c.x + rx * 1.02f, c.y - ry * 0.3f), P(c.x, c.y - ry * 0.48f), P(c.x - rx * 1.02f, c.y - ry * 0.3f)), dome = 0.85f)
                }
                for (k in 0..4) p.px(c.x - rx * 0.6f + k * rx * 0.3f, c.y - ry * 0.75f + (k % 2) * 2, st.white.base)
                p.part(a) { poly(P(c.x - rx * 0.95f, c.y - ry * 0.35f), P(c.x - rx * 1.7f, c.y - ry * 0.05f), P(c.x - rx * 1.4f, c.y + ry * 0.35f), dome = 0.4f) }
            }
            Accessory.EYEPATCH -> {
                p.line(c.x - rx * 0.95f, c.y - ry * 0.55f, c.x + rx * 0.98f, c.y + ry * 0.3f, st.ink)
                p.part(Ramp.of(0xFF262026.toInt()), dither = 0f) { ellipse(fx + eyeDx + 0.5f, ey + 1.5f, 3.4f, 3.2f) }
            }
            Accessory.HEADGEAR -> {
                p.part(a, rim = 1) {
                    poly(arc(P(c.x, c.y - ry * 0.05f), rx + 2f, ry * 0.95f + 2f, 185f, 355f, 12) + listOf(P(c.x + rx * 0.7f, c.y - ry * 0.5f), P(c.x - rx * 0.7f, c.y - ry * 0.5f)), dome = 0.8f)
                    poly(P(c.x - rx * 1.15f, c.y - ry * 0.5f), P(c.x - rx * 0.68f, c.y - ry * 0.35f), P(c.x - rx * 0.62f, c.y + ry * 0.7f), P(c.x - rx * 0.95f, c.y + ry * 0.75f), P(c.x - rx * 1.18f, c.y + ry * 0.3f), dome = 0.7f)
                    poly(P(c.x + rx * 1.15f, c.y - ry * 0.5f), P(c.x + rx * 0.68f, c.y - ry * 0.35f), P(c.x + rx * 0.62f, c.y + ry * 0.7f), P(c.x + rx * 0.95f, c.y + ry * 0.75f), P(c.x + rx * 1.18f, c.y + ry * 0.3f), dome = 0.7f)
                }
                p.line(c.x - rx * 0.6f, c.y - ry * 0.75f, c.x + rx * 0.6f, c.y - ry * 0.75f, a.shadow)
                p.line(c.x - 1, c.y + ry * 0.75f, c.x + 1, c.y + ry * 0.75f, st.ink)
            }
            Accessory.TOP_HAT -> {
                val brimY = c.y - ry * 0.62f
                p.part(a, dither = 0f) { poly(P(c.x - rx * 0.62f, brimY), P(c.x - rx * 0.7f, brimY - 14), P(c.x + rx * 0.7f, brimY - 14), P(c.x + rx * 0.62f, brimY), dome = 0.7f) }
                p.part(Ramp.of(0xFFC02030.toInt()), dither = 0f) { rect(c.x - rx * 0.62f, brimY - 4, c.x + rx * 0.62f, brimY - 1.5f, dome = 0.3f) }
                p.part(a, dither = 0f) { ellipse(c.x, brimY, rx * 1.2f, 2.4f) }
            }
            Accessory.VIKING_HELMET -> {
                val horn = Ramp.of(0xFFF0E6C8.toInt())
                p.part(horn) {
                    capsule(P(c.x - rx * 0.85f, c.y - ry * 0.55f), P(c.x - rx * 1.5f, c.y - ry * 0.95f), 2.6f, 2f)
                    capsule(P(c.x - rx * 1.5f, c.y - ry * 0.95f), P(c.x - rx * 1.55f, c.y - ry * 1.6f), 2f, 0.6f)
                    capsule(P(c.x + rx * 0.85f, c.y - ry * 0.55f), P(c.x + rx * 1.5f, c.y - ry * 0.95f), 2.6f, 2f)
                    capsule(P(c.x + rx * 1.5f, c.y - ry * 0.95f), P(c.x + rx * 1.55f, c.y - ry * 1.6f), 2f, 0.6f)
                }
                val metal = Ramp.of(0xFF9098A8.toInt())
                p.part(metal, dither = 0f) { poly(arc(P(c.x, c.y - ry * 0.05f), rx + 1.4f, ry * 0.95f + 1.4f, 180f, 360f, 14) + listOf(P(c.x + rx, c.y - ry * 0.25f), P(c.x - rx, c.y - ry * 0.25f)), dome = 0.85f) }
                p.part(a, dither = 0f) { rect(c.x - rx - 1.2f, c.y - ry * 0.42f, c.x + rx + 1.2f, c.y - ry * 0.2f, dome = 0.4f); rect(c.x - 1.5f, c.y - ry * 1.0f, c.x + 1.5f, c.y - ry * 0.3f, dome = 0.4f) }
                for (k in -2..2) p.px(c.x + k * rx * 0.4f, c.y - ry * 0.32f, a.hi)
            }
            Accessory.CHEF_HAT -> {
                val wh = st.white
                p.part(wh, dither = 0.05f) {
                    rect(c.x - rx * 0.8f, c.y - ry * 1.15f, c.x + rx * 0.8f, c.y - ry * 0.55f, dome = 0.6f)
                    ellipse(c.x - rx * 0.55f, c.y - ry * 1.35f, rx * 0.55f, ry * 0.45f)
                    ellipse(c.x + rx * 0.55f, c.y - ry * 1.35f, rx * 0.55f, ry * 0.45f)
                    ellipse(c.x, c.y - ry * 1.6f, rx * 0.65f, ry * 0.5f)
                }
                p.line(c.x - rx * 0.75f, c.y - ry * 0.75f, c.x + rx * 0.75f, c.y - ry * 0.75f, wh.shadow)
            }
            Accessory.HEADPHONES -> {
                p.part(a) {
                    poly(arc(P(c.x, c.y - ry * 0.1f), rx + 2.5f, ry + 2.5f, 185f, 355f, 12).let { pts -> pts + pts.reversed().map { P(c.x + (it.x - c.x) * 0.84f, c.y - ry * 0.1f + (it.y - c.y + ry * 0.1f) * 0.86f) } }, dome = 0.5f)
                }
                p.part(Ramp.of(0xFF303040.toInt())) {
                    ellipse(c.x - rx * 1.05f, c.y + ry * 0.05f, rx * 0.32f, ry * 0.38f)
                    ellipse(c.x + rx * 1.05f, c.y + ry * 0.05f, rx * 0.32f, ry * 0.38f)
                }
                p.px(c.x - rx * 1.12f, c.y - ry * 0.05f, a.base); p.px(c.x + rx * 0.98f, c.y - ry * 0.05f, a.base)
            }
            else -> {}
        }
        if (st.robot) {
            // antenna + bolts
            p.part(Ramp.of(0xFF707888.toInt())) { capsule(P(c.x, top + 1), P(c.x, top - 6), 1f, 1f) }
            p.part(Ramp.of(0xFFFF4040.toInt())) { ellipse(c.x, top - 7, 2f, 2f) }
            for (s in listOf(-1, 1)) p.px(c.x + s * rx * 0.75f, c.y - ry * 0.45f, st.skin.hi)
            p.line(c.x - rx * 0.9f, c.y + ry * 0.2f, c.x - rx * 0.6f, c.y + ry * 0.2f, st.skin.deep)
            p.line(c.x + rx * 0.6f, c.y + ry * 0.2f, c.x + rx * 0.9f, c.y + ry * 0.2f, st.skin.deep)
        }
    }

    // ---------------------------------------------------------------- BACK

    /** Back-of-head view (player). */
    fun drawBack(p: Painter, c: P, rx: Float, ry: Float, st: Style) {
        val L = st.look
        // ears
        if (L.accessory != Accessory.HEADGEAR) p.part(st.skin) {
            ellipse(c.x - rx * 0.98f, c.y + ry * 0.12f, rx * 0.2f, ry * 0.24f)
            ellipse(c.x + rx * 0.98f, c.y + ry * 0.12f, rx * 0.2f, ry * 0.24f)
        }
        if (L.hair == HairStyle.AFRO) {
            p.part(st.hair, dither = 0.2f) { ellipse(c.x, c.y - ry * 0.3f, rx * 1.6f, ry * 1.35f) }
            stipple(p, c, rx * 1.4f, ry, st.hair.light, 2)
        } else {
            p.part(st.skin, rim = 1) { ellipse(c.x, c.y, rx, ry); ellipse(c.x, c.y + ry * 0.5f, rx * 0.7f, ry * 0.5f) }
            when (L.hair) {
                HairStyle.BALD -> { p.px(c.x - rx * 0.4f, c.y - ry * 0.6f, st.skin.hi); p.px(c.x - rx * 0.3f, c.y - ry * 0.65f, st.skin.hi) }
                HairStyle.BUZZ, HairStyle.SPIKY, HairStyle.POMPADOUR, HairStyle.PONYTAIL, HairStyle.TOPKNOT, HairStyle.MULLET, HairStyle.LONG -> {
                    val depth = when (L.hair) { HairStyle.BUZZ -> 0.45f; HairStyle.SPIKY -> 0.45f; else -> 0.6f }
                    p.part(st.hair, dither = if (L.hair == HairStyle.BUZZ) 0.25f else 0.08f) {
                        poly(arc(c, rx + 0.6f, ry + 0.6f, 175f, 365f, 14) + listOf(P(c.x + rx * 0.92f, c.y + ry * depth), P(c.x, c.y + ry * (depth + 0.15f)), P(c.x - rx * 0.92f, c.y + ry * depth)), dome = 0.85f)
                        if (L.hair == HairStyle.SPIKY) for (i in 0..6) {
                            val ar = Math.toRadians((195f + i * 25f).toDouble())
                            val base = P(c.x + rx * 0.85f * cos(ar).toFloat(), c.y + ry * 0.85f * sin(ar).toFloat())
                            val tip = P(c.x + rx * 1.5f * cos(ar).toFloat(), c.y + ry * 1.4f * sin(ar).toFloat())
                            val side = P(-sin(ar).toFloat(), cos(ar).toFloat()) * 3f
                            poly(base + side, tip, base - side, dome = 0.3f)
                        }
                        if (L.hair == HairStyle.POMPADOUR) ellipse(c.x + rx * 0.1f, c.y - ry * 0.9f, rx * 0.9f, ry * 0.4f)
                        if (L.hair == HairStyle.MULLET || L.hair == HairStyle.LONG) {
                            val len = if (L.hair == HairStyle.LONG) 1.9f else 1.45f
                            poly(P(c.x - rx * 0.95f, c.y), P(c.x + rx * 0.95f, c.y), P(c.x + rx * 0.9f, c.y + ry * len), P(c.x, c.y + ry * (len + 0.1f)), P(c.x - rx * 0.9f, c.y + ry * len), dome = 0.6f)
                        }
                    }
                    if (L.hair == HairStyle.BUZZ) stipple(p, P(c.x, c.y + ry * 0.4f), rx, ry * 1.2f, st.hair.light, 3)
                    if (L.hair == HairStyle.MULLET || L.hair == HairStyle.LONG) for (k in -2..2) p.line(c.x + k * rx * 0.3f, c.y + ry * 0.2f, c.x + k * rx * 0.33f, c.y + ry * 1.3f, st.hair.shadow, clip = true)
                    if (L.hair == HairStyle.PONYTAIL) p.part(st.hair) {
                        ellipse(c.x, c.y + ry * 0.15f, rx * 0.25f, ry * 0.22f)
                        capsule(P(c.x, c.y + ry * 0.3f), P(c.x + 1f, c.y + ry * 1.6f), rx * 0.3f, rx * 0.12f)
                    }
                    if (L.hair == HairStyle.TOPKNOT) p.part(st.hair) { ellipse(c.x, c.y - ry * 1.1f, rx * 0.42f, ry * 0.32f) }
                }
                HairStyle.MOHAWK -> {
                    p.part(st.hair, dither = 0.1f) {
                        val pts = ArrayList<P>()
                        for (i in 0..6) { val y = c.y - ry * 1.45f + i * ry * 0.38f; pts += P(c.x - 3f - (i % 2), y) }
                        pts += P(c.x, c.y + ry * 0.95f)
                        for (i in 6 downTo 0) { val y = c.y - ry * 1.45f + i * ry * 0.38f + 1.5f; pts += P(c.x + 3f + (i % 2), y) }
                        pts += P(c.x, c.y - ry * 1.6f)
                        poly(pts, dome = 0.6f)
                    }
                    p.line(c.x - 1f, c.y - ry * 1.3f, c.x - 1f, c.y + ry * 0.6f, st.hair.light, clip = true)
                }
                HairStyle.AFRO -> {}
            }
        }
        val a = st.acc
        when (L.accessory) {
            Accessory.HEADBAND -> {
                val hw = if (L.hair == HairStyle.AFRO) rx * 1.55f else rx + 0.8f
                val by = c.y - ry * 0.35f
                p.part(a, dither = 0.05f) { poly(P(c.x - hw, by - 1.5f), P(c.x + hw, by - 1.5f), P(c.x + hw * 0.98f, by + 2f), P(c.x - hw * 0.98f, by + 2f), dome = 0.6f) }
                p.part(a) { ellipse(c.x, by + 0.5f, 2f, 2f); capsule(P(c.x, by + 1f), P(c.x - 3f, by + ry * 0.7f), 1.4f, 0.9f); capsule(P(c.x, by + 1f), P(c.x + 2.5f, by + ry * 0.8f), 1.4f, 0.9f) }
            }
            Accessory.BANDANA -> {
                p.part(a) { poly(arc(c, rx + 1.2f, ry + 1.2f, 180f, 360f, 14) + listOf(P(c.x + rx, c.y + ry * 0.2f), P(c.x - rx, c.y + ry * 0.2f)), dome = 0.85f) }
                p.part(a) { poly(P(c.x - 3f, c.y + ry * 0.1f), P(c.x + 3f, c.y + ry * 0.1f), P(c.x + 1f, c.y + ry * 0.9f), P(c.x - 2f, c.y + ry * 0.85f), dome = 0.4f) }
            }
            Accessory.MASK -> {
                p.part(a, blend = Blend.CLIP, outline = false) { ellipse(c.x, c.y, rx + 1f, ry + 1f) }
                for (k in 0..3) { val y = c.y - ry * 0.1f + k * 3; p.line(c.x - 2, y, c.x + 2, y + 1.5f, st.white.base) }
            }
            Accessory.CROWN -> p.part(a, dither = 0f) {
                val y0 = c.y - ry + 2f
                poly(P(c.x - rx * 0.75f, y0 + 1), P(c.x - rx * 0.85f, y0 - 8), P(c.x - rx * 0.42f, y0 - 3), P(c.x, y0 - 10), P(c.x + rx * 0.42f, y0 - 3), P(c.x + rx * 0.85f, y0 - 8), P(c.x + rx * 0.75f, y0 + 1), dome = 0.7f)
            }
            Accessory.HEADGEAR -> p.part(a, rim = 1) {
                poly(arc(c, rx + 2f, ry + 2f, 180f, 360f, 14) + listOf(P(c.x + rx * 1.1f, c.y + ry * 0.5f), P(c.x - rx * 1.1f, c.y + ry * 0.5f)), dome = 0.8f)
            }
            Accessory.TOP_HAT -> {
                val brimY = c.y - ry * 0.62f
                p.part(a, dither = 0f) { poly(P(c.x - rx * 0.62f, brimY), P(c.x - rx * 0.7f, brimY - 14), P(c.x + rx * 0.7f, brimY - 14), P(c.x + rx * 0.62f, brimY), dome = 0.7f) }
                p.part(a, dither = 0f) { ellipse(c.x, brimY, rx * 1.2f, 2.4f) }
            }
            Accessory.VIKING_HELMET -> {
                val horn = Ramp.of(0xFFF0E6C8.toInt())
                p.part(horn) {
                    capsule(P(c.x - rx * 0.85f, c.y - ry * 0.5f), P(c.x - rx * 1.5f, c.y - ry * 0.9f), 2.6f, 2f)
                    capsule(P(c.x - rx * 1.5f, c.y - ry * 0.9f), P(c.x - rx * 1.55f, c.y - ry * 1.55f), 2f, 0.6f)
                    capsule(P(c.x + rx * 0.85f, c.y - ry * 0.5f), P(c.x + rx * 1.5f, c.y - ry * 0.9f), 2.6f, 2f)
                    capsule(P(c.x + rx * 1.5f, c.y - ry * 0.9f), P(c.x + rx * 1.55f, c.y - ry * 1.55f), 2f, 0.6f)
                }
                p.part(Ramp.of(0xFF9098A8.toInt()), dither = 0f) { poly(arc(c, rx + 1.4f, ry + 1.4f, 180f, 360f, 14) + listOf(P(c.x + rx, c.y - ry * 0.15f), P(c.x - rx, c.y - ry * 0.15f)), dome = 0.85f) }
                p.part(a, dither = 0f) { rect(c.x - rx - 1.2f, c.y - ry * 0.32f, c.x + rx + 1.2f, c.y - ry * 0.1f, dome = 0.4f) }
            }
            Accessory.CHEF_HAT -> p.part(st.white, dither = 0.05f) {
                rect(c.x - rx * 0.8f, c.y - ry * 1.15f, c.x + rx * 0.8f, c.y - ry * 0.5f, dome = 0.6f)
                ellipse(c.x - rx * 0.55f, c.y - ry * 1.35f, rx * 0.55f, ry * 0.45f)
                ellipse(c.x + rx * 0.55f, c.y - ry * 1.35f, rx * 0.55f, ry * 0.45f)
                ellipse(c.x, c.y - ry * 1.6f, rx * 0.65f, ry * 0.5f)
            }
            Accessory.HEADPHONES -> {
                p.part(a) { poly(arc(c, rx + 2.5f, ry + 2.5f, 185f, 355f, 12).let { pts -> pts + pts.reversed().map { P(c.x + (it.x - c.x) * 0.84f, c.y + (it.y - c.y) * 0.86f) } }, dome = 0.5f) }
                p.part(Ramp.of(0xFF303040.toInt())) { ellipse(c.x - rx * 1.05f, c.y + ry * 0.1f, rx * 0.32f, ry * 0.38f); ellipse(c.x + rx * 1.05f, c.y + ry * 0.1f, rx * 0.32f, ry * 0.38f) }
            }
            Accessory.SUNGLASSES -> { p.line(c.x - rx, c.y, c.x - rx * 0.75f, c.y, st.ink); p.line(c.x + rx * 0.75f, c.y, c.x + rx, c.y, st.ink) }
            Accessory.EYEPATCH -> p.line(c.x - rx * 0.95f, c.y - ry * 0.2f, c.x + rx * 0.95f, c.y - ry * 0.35f, st.ink)
            else -> {}
        }
    }
}
