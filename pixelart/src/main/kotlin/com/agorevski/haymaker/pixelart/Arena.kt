package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Perspective ring geometry shared by arena, foreground and crowd placement. */
class RingGeom(val w: Int, val h: Int) {
    val portrait = h > w
    val R = 3f
    val zFar = 5f
    val eyeH = 1.6f
    val apron = 0.28f
    val f = (if (portrait) 0.47f else 0.37f) * w * zFar / R
    val cx = w / 2f
    val matTop = h * (if (portrait) 0.47f else 0.53f)
    val horizon = matTop - f * eyeH / zFar
    val farApronY = horizon + f * eyeH / (zFar + apron)
    val crowdTop = (farApronY - h * (if (portrait) 0.17f else 0.25f)).roundToInt().coerceAtLeast(0)
    val crowdBottom = farApronY.roundToInt() + 1
    val ropeH = floatArrayOf(0.42f, 0.74f, 1.06f)
    val postH = 1.22f

    fun sx(x: Float, z: Float) = cx + f * x / z
    fun sy(y: Float, z: Float) = horizon - f * (y - eyeH) / z
}

data class ArenaTheme(
    val mat: Int, val matLogo: Int, val matLogo2: Int, val apron: Int, val apron2: Int,
    val ropes: IntArray, val post: Int, val pad: Int, val floor: Int,
    val crowdTint: Int, val crowdLight: Float, val crowdDensity: Float, val shirts: IntArray,
)

object Arenas {
    fun theme(s: ArenaStyle): ArenaTheme = when (s) {
        ArenaStyle.GYM -> ArenaTheme(0xFF3C70BE.toInt(), 0xFFF0F0F0.toInt(), 0xFFD02828.toInt(), 0xFF1C2C60.toInt(), 0xFF1C2C60.toInt(), intArrayOf(0xFFD03030.toInt(), 0xFFF0F0F0.toInt(), 0xFF3050C0.toInt()), 0xFF9098A8.toInt(), 0xFFD03030.toInt(), 0xFF4A3424.toInt(), 0xFF908070.toInt(), 0.85f, 0.25f, intArrayOf(0xFF707880.toInt(), 0xFF8A3030.toInt(), 0xFF305080.toInt(), 0xFFB0B0B0.toInt()))
        ArenaStyle.CLUB -> ArenaTheme(0xFFB4A484.toInt(), 0xFF8A2030.toInt(), 0xFF302020.toInt(), 0xFF6A1020.toInt(), 0xFF6A1020.toInt(), intArrayOf(0xFFC02030.toInt(), 0xFFC02030.toInt(), 0xFFC02030.toInt()), 0xFF505058.toInt(), 0xFF202020.toInt(), 0xFF1A1018.toInt(), 0xFF8060A0.toInt(), 0.55f, 0.75f, intArrayOf(0xFF603050.toInt(), 0xFF304060.toInt(), 0xFF505050.toInt(), 0xFF804020.toInt()))
        ArenaStyle.ARENA -> ArenaTheme(0xFFDCE2EC.toInt(), 0xFF2050C0.toInt(), 0xFFD02030.toInt(), 0xFF2040A0.toInt(), 0xFF2040A0.toInt(), intArrayOf(0xFFF0F0F0.toInt(), 0xFFD02030.toInt(), 0xFFF0F0F0.toInt()), 0xFFB0B8C8.toInt(), 0xFF2050C0.toInt(), 0xFF141824.toInt(), 0xFF8090C0.toInt(), 0.7f, 1f, intArrayOf(0xFFC03030.toInt(), 0xFF3060C0.toInt(), 0xFFE0E0E0.toInt(), 0xFFE0B020.toInt(), 0xFF30A050.toInt()))
        ArenaStyle.STADIUM -> ArenaTheme(0xFFE8ECF0.toInt(), 0xFF101820.toInt(), 0xFFE02020.toInt(), 0xFFB01818.toInt(), 0xFF101010.toInt(), intArrayOf(0xFF2848C0.toInt(), 0xFF2848C0.toInt(), 0xFF2848C0.toInt()), 0xFFC0C8D0.toInt(), 0xFFB01818.toInt(), 0xFF10301C.toInt(), 0xFF7088B0.toInt(), 0.65f, 1f, intArrayOf(0xFFC03030.toInt(), 0xFF3060C0.toInt(), 0xFFE0E0E0.toInt(), 0xFFE0B020.toInt(), 0xFF20A0A0.toInt()))
        ArenaStyle.CHAMPIONSHIP -> ArenaTheme(0xFFF2EEE4.toInt(), 0xFFC81828.toInt(), 0xFFE8B020.toInt(), 0xFF801018.toInt(), 0xFFE8B020.toInt(), intArrayOf(0xFFE8B828.toInt(), 0xFFE8B828.toInt(), 0xFFE8B828.toInt()), 0xFFE8C040.toInt(), 0xFF801018.toInt(), 0xFF180808.toInt(), 0xFFC08070.toInt(), 0.7f, 1f, intArrayOf(0xFFC02020.toInt(), 0xFFE0B020.toInt(), 0xFF202020.toInt(), 0xFFE0E0E0.toInt(), 0xFF6040A0.toInt()))
        ArenaStyle.ROOFTOP -> ArenaTheme(0xFF6E7884.toInt(), 0xFFF0D020.toInt(), 0xFF101010.toInt(), 0xFF181818.toInt(), 0xFFF0D020.toInt(), intArrayOf(0xFF202020.toInt(), 0xFFF0D020.toInt(), 0xFF202020.toInt()), 0xFF606870.toInt(), 0xFFF0D020.toInt(), 0xFF22262E.toInt(), 0xFF5060A0.toInt(), 0.5f, 0.45f, intArrayOf(0xFF303848.toInt(), 0xFF604040.toInt(), 0xFF406050.toInt(), 0xFF707070.toInt()))
        ArenaStyle.CARNIVAL -> ArenaTheme(0xFFE0CC9C.toInt(), 0xFFD02030.toInt(), 0xFF2050C0.toInt(), 0xFFD02030.toInt(), 0xFFF4F0E0.toInt(), intArrayOf(0xFFF0C020.toInt(), 0xFFD02030.toInt(), 0xFFF0C020.toInt()), 0xFFD02030.toInt(), 0xFFF0C020.toInt(), 0xFF3A2818.toInt(), 0xFFD09070.toInt(), 0.75f, 0.85f, intArrayOf(0xFFD03050.toInt(), 0xFF30A0C0.toInt(), 0xFFF0C020.toInt(), 0xFF8040C0.toInt(), 0xFF40B040.toInt()))
        ArenaStyle.CASINO -> ArenaTheme(0xFF1E7048.toInt(), 0xFFE8C040.toInt(), 0xFF101010.toInt(), 0xFF4A1060.toInt(), 0xFFE8C040.toInt(), intArrayOf(0xFFE8C040.toInt(), 0xFF8020A0.toInt(), 0xFFE8C040.toInt()), 0xFFE8C040.toInt(), 0xFF8020A0.toInt(), 0xFF1A0820.toInt(), 0xFFB070D0.toInt(), 0.6f, 0.9f, intArrayOf(0xFF202020.toInt(), 0xFFC02040.toInt(), 0xFFE0E0E0.toInt(), 0xFF6020A0.toInt(), 0xFFE0B020.toInt()))
    }

    fun crowdArea(width: Int, height: Int): IntArray {
        val g = RingGeom(width, height)
        return intArrayOf(0, g.crowdTop, width, g.crowdBottom - g.crowdTop)
    }

    fun arena(style: ArenaStyle, w: Int, h: Int): PixelImage {
        val img = PixelImage(w, h)
        val g = RingGeom(w, h)
        val t = theme(style)
        Backdrops.draw(style, img, g)
        sceneVignette(img, g.crowdTop)
        val ca = crowdArea(w, h)
        if (ca[3] > 4) ImageOps.blit(img, Crowd.render(style, w, ca[3], 0, 0.2f), 0, ca[1])
        mat(img, g, t, style)
        sceneVignette(img, g.crowdTop, y0 = max(0, g.farApronY.toInt() - 1), keepEmissive = false)
        ImageOps.blit(img, foreground(style, w, h), 0, 0)
        return img
    }

    /** Ropes, posts and turnbuckles only (transparent elsewhere) for layering over the crowd. */
    fun foreground(style: ArenaStyle, w: Int, h: Int): PixelImage {
        val img = PixelImage(w, h)
        val g = RingGeom(w, h)
        val t = theme(style)
        val p = Painter(img)
        val zNear = 1.2f
        // side ropes (drawn first, beneath posts)
        for (side in intArrayOf(-1, 1)) for (k in 2 downTo 0) {
            val yv = g.ropeH[k]
            val a = P(g.sx(side * g.R, g.zFar), g.sy(yv, g.zFar))
            val b = P(g.sx(side * g.R, zNear), g.sy(yv, zNear))
            val ra = max(0.9f, g.f * 0.03f / g.zFar)
            val rb = g.f * 0.03f / zNear
            p.part(Ramp.of(t.ropes[k]), dither = 0.05f) { capsule(a, b, ra, rb) }
        }
        // far ropes
        val xl = g.sx(-g.R, g.zFar); val xr = g.sx(g.R, g.zFar)
        for (k in 2 downTo 0) {
            val y = g.sy(g.ropeH[k], g.zFar)
            val r = max(1.1f, g.f * 0.032f / g.zFar)
            p.part(Ramp.of(t.ropes[k]), dither = 0.05f) { capsule(P(xl, y), P(xr, y), r, r) }
            p.line(xl + r, y + r + 1f, xr - r, y + r + 1f, Colors.withAlpha(Lighting.SHADOW, 90))
            // rope sheen
            for (x in xl.toInt() + 2 until xr.toInt() - 2 step 6) p.px(x, y - r * 0.4f, Ramp.of(t.ropes[k]).hi)
        }
        // far posts + corner pads
        for (side in intArrayOf(-1, 1)) {
            val x = g.sx(side * g.R, g.zFar)
            val yb = g.sy(0f, g.zFar) + 1f
            val yt = g.sy(g.postH, g.zFar)
            val pw = max(2f, g.f * 0.085f / g.zFar)
            p.part(Ramp.of(t.post), dither = 0.03f) { capsule(P(x, yt), P(x, yb), pw, pw) }
            val padTop = g.sy(g.ropeH[2] + 0.12f, g.zFar); val padBot = g.sy(g.ropeH[0] - 0.12f, g.zFar)
            p.part(Ramp.of(t.pad), rim = 1) { capsule(P(x, padTop + pw), P(x, padBot - pw), pw * 1.5f, pw * 1.5f) }
            p.part(Ramp.of(t.post), dither = 0f) { ellipse(x, yt, pw * 1.1f, pw * 0.8f) }
            // polished post: key-light sheen down the lit (ring-facing) side
            val sheen = x - side * pw * 0.35f
            for (y in (yt + pw).toInt() until (padTop + pw * 0.5f).toInt()) p.px(sheen, y, Ramp.of(t.post).hi)
            for (y in (padBot - pw).toInt() until (yb - 1f).toInt()) p.px(sheen, y, Ramp.of(t.post).light)
            // pad catches the overhead light on its upper half
            p.line(x - side * pw * 0.7f, padTop + pw * 1.2f, x - side * pw * 0.7f, (padTop + padBot) / 2f, Ramp.of(t.pad).hi)
        }
        sceneVignette(img, g.crowdTop, keepEmissive = false)
        return img
    }

    /**
     * Fight-night falloff shared by the arena, crowd strip and foreground so the layers stay consistent: the ring
     * centre is lit, the frame edges and the ceiling (rows above [ceilingY]) fall into darkness. Bright emissive
     * pixels (lamps, neon, signs, flash bulbs) can be left glowing to preserve each venue's identity.
     */
    internal fun sceneVignette(img: PixelImage, ceilingY: Int, y0: Int = 0, keepEmissive: Boolean = true) {
        val w = img.width
        if (w < 8) return
        val ceil = ceilingY.toFloat()
        for (y in y0 until img.height) {
            val top = if (y < ceil) 0.28f * (1f - Lighting.smooth(0f, ceil, y.toFloat())) else 0f
            for (x in 0 until w) {
                val u = abs(x + 0.5f - w / 2f) / w
                val k = top + 0.34f * Lighting.smooth(0.24f, 0.52f, u)
                if (k <= 0.01f) continue
                val i = y * w + x
                val c = img.pixels[i]
                val a = Colors.alpha(c)
                if (a == 0) continue
                val kk = if (keepEmissive) {
                    val v = max(Colors.red(c), max(Colors.green(c), Colors.blue(c))) / 255f
                    k * (1f - Lighting.smooth(0.7f, 0.9f, v))
                } else k
                if (kk > 0.01f) img.pixels[i] = Colors.lerp(Colors.darken(c, kk), Colors.withAlpha(Lighting.SHADOW, a), kk * 0.25f)
            }
        }
    }

    private fun mat(img: PixelImage, g: RingGeom, t: ArenaTheme, style: ArenaStyle) {
        val matR = Ramp.of(t.mat)
        val apR = Ramp.of(t.apron); val ap2 = Ramp.of(t.apron2)
        val logoMask = matLogoMask()
        // painted-on logo is slightly worn into the canvas so it never competes with the fighters' legs
        val logoInk = Colors.lerp(t.matLogo2, t.mat, 0.12f)
        val w = img.width; val h = img.height
        val y0 = max(0, g.farApronY.toInt() - 1)
        for (y in y0 until h) {
            val dy = y + 0.5f - g.horizon
            if (dy <= 0f) continue
            val z = g.f * g.eyeH / dy
            for (x in 0 until w) {
                val X = (x + 0.5f - g.cx) * z / g.f
                val ax = abs(X)
                val inMat = ax <= g.R && z <= g.zFar
                val inApron = !inMat && ax <= g.R + g.apron && z <= g.zFar + g.apron
                if (!inMat && !inApron) {
                    if (z > g.zFar + g.apron) continue
                    // ringside floor: lit by spill from the ring, with the ring's own shadow hugging the apron
                    var l = (0.55f + 0.45f * (1f - min(1f, (ax - g.R) / 3f)))
                    l *= 0.55f + 0.45f * Lighting.smooth(0f, 0.6f, ax - g.R - g.apron)
                    img[x, y] = Colors.lerp(Colors.darken(t.floor, 0.5f), t.floor, l)
                    continue
                }
                if (inApron) {
                    val stripe = ((if (ax > g.R) z else X + 10f) * 2.2f).toInt() % 2 == 0
                    val r = if (stripe) apR else ap2
                    val edge = (ax > g.R && ax - g.R < 0.06f) || (z > g.zFar && z - g.zFar < 0.06f)
                    // outer lip of the apron drops away into shadow: reads as the ring's thickness
                    val lip = ax > g.R + g.apron - 0.07f || z > g.zFar + g.apron - 0.07f
                    img[x, y] = if (edge) r.light else if (lip) r.deep else if (Dither.pick(x, y, 0.4f)) r.base else r.shadow
                    continue
                }
                // lighting: spotlight centred mid-ring, darker toward far edge & sides
                val lz = (z - g.zFar * 0.55f) / (g.zFar * 0.6f)
                val lx = X / g.R
                var light = 1.06f - 0.52f * (lx * lx + lz * lz)
                light += 0.12f * (1f - z / g.zFar)
                // ambient occlusion where the canvas tucks under the ropes
                val edgeD = min(g.R - ax, g.zFar - z)
                light -= 0.26f * (1f - Lighting.smooth(0f, 0.5f, edgeD))
                // soft shadows cast by the three ropes from the overhead rig
                val px = z / g.f
                for (k in 0..2) {
                    val off = 0.1f + g.ropeH[k] * 0.16f
                    if (abs(g.R - off - ax) < px * 0.9f || abs(g.zFar - off - z) < px * 0.9f) light -= 0.14f
                }
                // canvas weave
                if (((x + y * 3) % 7) == 0) light -= 0.05f
                var base = t.mat
                // logo in mat space
                val lu = X / 1.55f; val lv = (z - g.zFar * 0.6f) / 1.05f
                val d = sqrt(lu * lu + lv * lv)
                if (d < 1f) {
                    if (d > 0.9f) base = t.matLogo
                    else if (d > 0.84f) base = t.mat
                    else {
                        val mx = ((lu + 0.72f) / 1.44f * logoMask.width).toInt()
                        val my = ((0.26f - lv) / 0.52f * logoMask.height).toInt()
                        base = if (mx in 0 until logoMask.width && my in 0 until logoMask.height && logoMask[mx, my] != 0) logoInk
                        else Colors.lerp(t.mat, t.matLogo, 0.18f)
                    }
                }
                val r = if (base == t.mat) matR else Ramp.of(base)
                val idx = light + (Dither.bayer(x, y) - 0.5f) * 0.12f
                img[x, y] = when {
                    idx < 0.55f -> r.deep
                    idx < 0.78f -> r.shadow
                    idx < 1.02f -> r.base
                    else -> r.light
                }
            }
        }
    }

    private var logoCache: PixelImage? = null
    private fun matLogoMask(): PixelImage = logoCache ?: BitmapFont(1, 0).render("HAYMAKER", Colors.WHITE, 0).also { logoCache = it }
}

/** Animated crowd strip. */
object Crowd {
    private val skins = intArrayOf(0xFFF0C8A0.toInt(), 0xFFE0A070.toInt(), 0xFFC08058.toInt(), 0xFF8A5A3A.toInt(), 0xFF5A3A28.toInt(), 0xFFF4D8BC.toInt())
    private val hairs = intArrayOf(0xFF1A1010.toInt(), 0xFF3A2010.toInt(), 0xFF6A4020.toInt(), 0xFFD0B060.toInt(), 0xFF909090.toInt(), 0xFF101010.toInt(), 0xFFA03010.toInt())

    fun render(style: ArenaStyle, w: Int, h: Int, frame: Int, excitement: Float): PixelImage {
        val img = PixelImage(w, max(1, h))
        val t = Arenas.theme(style)
        val ex = excitement.coerceIn(0f, 1f)
        val p = Painter(img)
        val rowGap = max(4f, h / 5.2f)
        val rows = max(1, ((h - 2) / rowGap).toInt() + 1)
        val beat = frame and 7
        for (row in 0 until rows) {
            val depth = row / max(1f, rows - 1f) // 0 = back
            val y = 4f + row * rowGap + rowGap * 0.4f
            val r = 2.4f + depth * 1.4f
            val spacing = r * 2.9f
            val lightK = t.crowdLight * (0.55f + 0.45f * depth)
            var x = -spacing * 0.5f + (if (row % 2 == 1) spacing * 0.5f else 0f)
            var idx = 0
            while (x < w + spacing) {
                val seed = Hash.int(row, idx, style.ordinal)
                val present = (seed ushr 4) % 100 < (t.crowdDensity * 100).toInt() || depth > 0.95f && t.crowdDensity > 0.4f
                if (present) {
                    val jx = ((seed ushr 8) % 5 - 2) * 0.5f
                    val cheer = Hash.unit(row, idx, beat / 2) < ex * 0.9f
                    val bob = if (cheer && ((beat + idx) % 2 == 0)) -1.5f else 0f
                    person(p, x + jx, y + bob, r, seed, t, lightK, cheer, (beat + idx) % 2 == 0, depth)
                }
                x += spacing
                idx++
            }
        }
        // flash bulbs
        val flashes = (ex * ex * 6f * (w / 160f)).toInt()
        for (k in 0 until flashes) {
            val fx = Hash.unit(k, frame, 99) * w; val fy = Hash.unit(k, frame, 77) * h * 0.85f
            val c = 0xFFFFFFFF.toInt()
            p.px(fx, fy, c); p.px(fx - 1, fy, 0xC0FFF8D0.toInt()); p.px(fx + 1, fy, 0xC0FFF8D0.toInt()); p.px(fx, fy - 1, 0xC0FFF8D0.toInt()); p.px(fx, fy + 1, 0xC0FFF8D0.toInt())
            p.px(fx - 2, fy, 0x60FFF8D0); p.px(fx + 2, fy, 0x60FFF8D0)
        }
        Arenas.sceneVignette(img, 0)
        return img
    }

    private fun shade(c: Int, k: Float, tint: Int) = Colors.lerp(Colors.darken(c, (1f - k).coerceIn(0f, 0.9f)), Colors.darken(tint, 0.6f), 0.25f)

    private fun person(p: Painter, x: Float, y: Float, r: Float, seed: Int, t: ArenaTheme, k: Float, cheer: Boolean, armsHigh: Boolean, depth: Float) {
        val skin = skins[(seed ushr 3) % skins.size]
        val hair = hairs[(seed ushr 11) % hairs.size]
        val shirt = t.shirts[(seed ushr 17) % t.shirts.size]
        val sk = shade(skin, k, t.crowdTint); val skD = shade(skin, k * 0.75f, t.crowdTint)
        val sh = shade(shirt, k, t.crowdTint); val shD = shade(shirt, k * 0.7f, t.crowdTint)
        val ol = shade(0xFF101018.toInt(), k, t.crowdTint)
        // arms raised (behind head)
        if (cheer) {
            val up = if (armsHigh) r * 2.6f else r * 1.9f
            for (s in intArrayOf(-1, 1)) {
                val ax = x + s * r * 1.25f
                val hx = x + s * r * (if (armsHigh) 1.5f else 1.9f)
                p.line(ax, y + r * 0.8f, hx, y - up + r, sk)
                p.line(ax + s, y + r * 0.8f, hx + s, y - up + r, skD)
                p.fillEllipse(hx + 0.5f, y - up + r, r * 0.42f + 0.3f, r * 0.42f + 0.3f, sk)
            }
        }
        // body
        p.fillEllipse(x, y + r * 2.2f, r * 1.75f + 0.5f, r * 1.55f + 0.5f, ol)
        p.fillEllipse(x, y + r * 2.2f, r * 1.75f, r * 1.55f, shD)
        p.fillEllipse(x - r * 0.35f, y + r * 2.0f, r * 1.25f, r * 1.2f, sh)
        // head
        p.fillEllipse(x, y, r + 0.5f, r * 1.05f + 0.5f, ol)
        p.fillEllipse(x, y, r, r * 1.05f, skD)
        p.fillEllipse(x - r * 0.25f, y - r * 0.1f, r * 0.75f, r * 0.8f, sk)
        // hair
        val hc = shade(hair, k, t.crowdTint)
        val style = (seed ushr 20) % 4
        if (style != 3) p.fillEllipse(x, y - r * 0.45f, r * (if (style == 2) 1.25f else 1.0f), r * (if (style == 2) 0.9f else 0.6f), hc)
        // ringside rows catch spill from the ring lights on the crown of the head
        if (depth > 0.55f) {
            val top = if (style == 2) y - r * 1.3f else if (style != 3) y - r * 1.0f else y - r * 0.95f
            val spill = Colors.withAlpha(Lighting.KEY, (90 * depth).toInt())
            p.px(x - 0.5f, top + 0.5f, spill); p.px(x + 0.5f, top + 0.5f, spill)
        }
        if (depth > 0.5f && r >= 3f) {
            // tiny face: eyes + mouth (open when cheering)
            p.px(x - 1f, y, ol); p.px(x + 1f, y, ol)
            if (cheer) p.px(x, y + 2f, 0xFF501010.toInt())
        }
    }
}
