package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Background painting helpers. */
object Bg {
    fun vgrad(img: PixelImage, y0: Int, y1: Int, stops: IntArray) {
        val n = stops.size - 1
        for (y in max(0, y0) until min(img.height, y1)) {
            val t = (y - y0).toFloat() / max(1, y1 - y0 - 1) * n
            val i = min(n - 1, t.toInt()); val ft = t - i
            for (x in 0 until img.width) img.pixels[y * img.width + x] = if (Dither.pick(x, y, ft)) stops[i + 1] else stops[i]
        }
    }

    fun rect(img: PixelImage, x0: Number, y0: Number, x1: Number, y1: Number, c: Int) {
        val ax = max(0, x0.toFloat().roundToInt()); val bx = min(img.width - 1, x1.toFloat().roundToInt())
        val ay = max(0, y0.toFloat().roundToInt()); val by = min(img.height - 1, y1.toFloat().roundToInt())
        for (y in ay..by) for (x in ax..bx) {
            val i = y * img.width + x
            img.pixels[i] = if (Colors.alpha(c) == 255) c else Colors.over(img.pixels[i], c)
        }
    }

    fun frame(img: PixelImage, x0: Number, y0: Number, x1: Number, y1: Number, c: Int) {
        val a = x0.toFloat(); val b = y0.toFloat(); val cc = x1.toFloat(); val d = y1.toFloat()
        rect(img, a, b, cc, b, c); rect(img, a, d, cc, d, c); rect(img, a, b, a, d, c); rect(img, cc, b, cc, d, c)
    }

    /** Soft glow with dithered alpha steps. */
    fun glow(img: PixelImage, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, maxA: Int) {
        val x0 = max(0, (cx - rx).toInt()); val x1 = min(img.width - 1, (cx + rx).toInt())
        val y0 = max(0, (cy - ry).toInt()); val y1 = min(img.height - 1, (cy + ry).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val u = (x + 0.5f - cx) / rx; val v = (y + 0.5f - cy) / ry
            val d = u * u + v * v
            if (d >= 1f) continue
            val a = (1f - sqrt(d))
            val q = ((a * 3f + Dither.bayer(x, y) * 0.9f).toInt()).coerceIn(0, 3) / 3f
            if (q <= 0f) continue
            val i = y * img.width + x
            img.pixels[i] = Colors.over(img.pixels[i], Colors.withAlpha(color, (maxA * q).toInt()))
        }
    }

    /** Translucent cone (spotlight beam) from (x0,y0) to an ellipse at (x1,y1). */
    fun beam(img: PixelImage, x0: Float, y0: Float, x1: Float, y1: Float, halfW: Float, color: Int, a: Int) {
        for (y in max(0, y0.toInt()) until min(img.height, y1.toInt())) {
            val t = (y - y0) / (y1 - y0)
            val cx = x0 + (x1 - x0) * t
            val hw = 1f + halfW * t
            for (x in max(0, (cx - hw).toInt())..min(img.width - 1, (cx + hw).toInt())) {
                val e = abs(x + 0.5f - cx) / hw
                val q = if (e > 0.85f) 0.5f else 1f
                if (Dither.pick(x, y, 0.5f + 0.4f * (1f - t))) {
                    val i = y * img.width + x
                    img.pixels[i] = Colors.over(img.pixels[i], Colors.withAlpha(color, (a * q).toInt()))
                }
            }
        }
    }

    fun text(img: PixelImage, s: String, cx: Float, y: Float, color: Int, scale: Int = 1, shadow: Int = 0xFF000000.toInt()) {
        val f = BitmapFont(scale, if (shadow != 0) 1 else 0)
        f.drawInto(img, s, (cx - f.measure(s) / 2f).roundToInt(), y.roundToInt(), color, shadow)
    }

    fun neonText(img: PixelImage, s: String, cx: Float, y: Float, color: Int, scale: Int = 1) {
        val f = BitmapFont(scale, 0)
        val w = f.measure(s); val h = f.glyphHeight
        glow(img, cx, y + h / 2f, w * 0.75f + 6f, h * 1.4f + 4f, color, 90)
        val core = Colors.lerp(color, Colors.WHITE, 0.6f)
        f.drawInto(img, s, (cx - w / 2f).roundToInt() + 1, y.roundToInt() + 1, Colors.darken(color, 0.4f), 0)
        f.drawInto(img, s, (cx - w / 2f).roundToInt(), y.roundToInt(), color, 0)
        // bright core: centre pixels of each stroke
        val tmp = f.render(s, core, 0)
        for (yy in 0 until tmp.height) for (xx in 0 until tmp.width) if (tmp[xx, yy] != 0 && (xx + yy) % 2 == 0) img[(cx - w / 2f).roundToInt() + xx, y.roundToInt() + yy] = core
    }

    fun stars(img: PixelImage, y0: Int, y1: Int, density: Float, seed: Int) {
        for (y in max(0, y0) until min(img.height, y1)) for (x in 0 until img.width) {
            val hsh = Hash.unit(x, y, seed)
            if (hsh < density) img[x, y] = if (hsh < density * 0.15f) 0xFFFFFFFF.toInt() else if (hsh < density * 0.5f) 0xFFB8C8F0.toInt() else 0xFF7080B0.toInt()
        }
    }

    fun disc(img: PixelImage, cx: Float, cy: Float, r: Float, c: Int) {
        for (y in (cy - r).toInt()..(cy + r).toInt()) for (x in (cx - r).toInt()..(cx + r).toInt()) {
            val dx = x + 0.5f - cx; val dy = y + 0.5f - cy
            if (dx * dx + dy * dy <= r * r) if (x in 0 until img.width && y in 0 until img.height) img[x, y] = if (Colors.alpha(c) == 255) c else Colors.over(img[x, y], c)
        }
    }

    fun line(img: PixelImage, a: P, b: P, c: Int) { Painter(img).line(a, b, c) }

    /** Catenary string of coloured bulbs. */
    fun bulbs(img: PixelImage, x0: Float, y0: Float, x1: Float, y1: Float, sag: Float, step: Float, colors: IntArray, seed: Int) {
        val n = max(2, ((x1 - x0) / step).toInt())
        var prev = P(x0, y0)
        for (i in 0..n) {
            val t = i / n.toFloat()
            val pt = P(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t + sag * 4f * t * (1 - t))
            line(img, prev, pt, 0xFF202020.toInt())
            prev = pt
        }
        for (i in 0..n) {
            val t = i / n.toFloat()
            val pt = P(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t + sag * 4f * t * (1 - t) + 1.5f)
            val c = colors[(i + seed) % colors.size]
            glow(img, pt.x, pt.y, 4f, 4f, c, 80)
            disc(img, pt.x, pt.y, 1.3f, c)
            img[pt.x.toInt(), pt.y.toInt()] = Colors.lerp(c, Colors.WHITE, 0.6f)
        }
    }
}

/** Style-specific backdrops behind the ring. */
object Backdrops {
    fun draw(style: ArenaStyle, img: PixelImage, g: RingGeom) {
        when (style) {
            ArenaStyle.GYM -> gym(img, g)
            ArenaStyle.CLUB -> club(img, g)
            ArenaStyle.ARENA -> arena(img, g)
            ArenaStyle.STADIUM -> stadium(img, g)
            ArenaStyle.CHAMPIONSHIP -> championship(img, g)
            ArenaStyle.ROOFTOP -> rooftop(img, g)
            ArenaStyle.CARNIVAL -> carnival(img, g)
            ArenaStyle.CASINO -> casino(img, g)
        }
        // everything below the far apron line gets ringside darkness (mat overwrites the ring area)
        val t = Arenas.theme(style)
        Bg.vgrad(img, g.crowdBottom, img.height, intArrayOf(Colors.darken(t.floor, 0.3f), t.floor))
    }

    private fun gym(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        // brick wall
        val mortar = 0xFF5A3428.toInt()
        val bricks = intArrayOf(0xFF9A5440.toInt(), 0xFF8C4A38.toInt(), 0xFFA45C46.toInt(), 0xFF844634.toInt())
        for (y in 0 until bh) for (x in 0 until w) {
            val row = y / 5
            val off = if (row % 2 == 0) 0 else 5
            val bx = (x + off) / 10
            val isMortar = y % 5 == 4 || (x + off) % 10 == 9
            val shade = 1f - 0.35f * (1f - y / bh.toFloat())
            val c = if (isMortar) mortar else bricks[Hash.int(bx, row) and 3]
            img[x, y] = Colors.darken(c, (1f - shade) + if (!isMortar && (y % 5 == 0)) -0.05f else 0f)
        }
        // ceiling + fluorescent tubes
        Bg.rect(img, 0, 0, w, bh * 0.07f, 0xFF3A3030.toInt())
        for (k in 0..2) {
            val cx = w * (0.2f + k * 0.3f)
            Bg.glow(img, cx, bh * 0.1f, w * 0.12f, bh * 0.12f, 0xFFF0FFF0.toInt(), 70)
            Bg.rect(img, cx - w * 0.07f, bh * 0.07f, cx + w * 0.07f, bh * 0.07f + 2, 0xFFF4FFF8.toInt())
            Bg.rect(img, cx - w * 0.07f, bh * 0.07f + 3, cx + w * 0.07f, bh * 0.07f + 3, 0xFF707878.toInt())
        }
        // windows
        for (k in 0..1) {
            val x0 = w * (0.06f + k * 0.74f); val x1 = x0 + w * 0.14f
            val y0 = bh * 0.16f; val y1 = bh * 0.5f
            Bg.rect(img, x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xFF3A2A24.toInt())
            for (y in y0.toInt()..y1.toInt()) for (x in x0.toInt()..x1.toInt()) img[x, y] = if (Dither.pick(x, y, (y - y0) / (y1 - y0))) 0xFFB8D8F0.toInt() else 0xFF88B8E8.toInt()
            Bg.rect(img, (x0 + x1) / 2, y0, (x0 + x1) / 2 + 1, y1, 0xFF3A2A24.toInt())
            Bg.rect(img, x0, (y0 + y1) / 2, x1, (y0 + y1) / 2 + 1, 0xFF3A2A24.toInt())
            Bg.rect(img, x0 + 2, y0 + 2, x0 + 3, y0 + 8, 0xFFFFFFFF.toInt())
        }
        // posters
        val posters = listOf(Triple("FIGHT", 0xFFE8D8B0.toInt(), 0xFFC02020.toInt()), Triple("CHAMP", 0xFF203060.toInt(), 0xFFF0C020.toInt()), Triple("BOX!", 0xFFF0F0E0.toInt(), 0xFF2050C0.toInt()))
        for ((k, pst) in posters.withIndex()) {
            val cx = w * (0.32f + k * 0.18f)
            val pw = w * 0.065f; val y0 = bh * 0.14f; val y1 = y0 + pw * 2.6f
            Bg.rect(img, cx - pw + 1, y0 + 1, cx + pw + 1, y1 + 1, 0x60000000)
            Bg.rect(img, cx - pw, y0, cx + pw, y1, pst.second)
            Bg.frame(img, cx - pw, y0, cx + pw, y1, Colors.darken(pst.second, 0.5f))
            Bg.text(img, pst.first, cx, y0 + 2, pst.third, 1, 0)
            // fighter silhouette
            val p = Painter(img)
            val sy = y0 + 12f
            p.part(Ramp.of(pst.third), dither = 0f) { ellipse(cx, sy + 3, pw * 0.3f, pw * 0.32f); poly(P(cx - pw * 0.6f, y1 - 3), P(cx + pw * 0.6f, y1 - 3), P(cx + pw * 0.35f, sy + 7), P(cx - pw * 0.35f, sy + 7), dome = 0.5f); ellipse(cx - pw * 0.55f, sy + 6, pw * 0.28f, pw * 0.28f); ellipse(cx + pw * 0.6f, sy + 2, pw * 0.28f, pw * 0.28f) }
        }
        // heavy bags
        for (k in 0..1) {
            val cx = w * (if (k == 0) 0.25f else 0.78f)
            val top = bh * 0.07f + 3; val by = bh * 0.42f
            Bg.line(img, P(cx, top), P(cx, by), 0xFF606060.toInt())
            val p = Painter(img)
            p.part(Ramp.of(if (k == 0) 0xFFA02020.toInt() else 0xFF303038.toInt()), rim = 1) { capsule(P(cx, by + 4), P(cx, by + bh * 0.3f), w * 0.028f + 2, w * 0.03f + 2) }
            p.part(Ramp.of(0xFFD0D0D0.toInt()), dither = 0f) { rect(cx - w * 0.03f - 2, by + bh * 0.12f, cx + w * 0.03f + 2, by + bh * 0.12f + 2) }
        }
        // wood wainscot behind trainees
        val wy = g.crowdTop + (g.crowdBottom - g.crowdTop) * 0.35f
        for (y in wy.toInt() until bh) for (x in 0 until w) img[x, y] = if ((x / 12) % 2 == 0) (if (Dither.pick(x, y, 0.3f)) 0xFF6A4A2C.toInt() else 0xFF5E4026.toInt()) else 0xFF6E4E30.toInt()
        Bg.rect(img, 0, wy, w, wy + 1, 0xFF8A6A44.toInt())
        // clock
        Bg.disc(img, w * 0.5f, bh * 0.1f + 6, 4f, 0xFF202020.toInt()); Bg.disc(img, w * 0.5f, bh * 0.1f + 6, 3f, 0xFFF0F0F0.toInt())
        img[(w * 0.5f).toInt(), (bh * 0.1f + 4).toInt()] = 0xFF000000.toInt(); img[(w * 0.5f).toInt() + 1, (bh * 0.1f + 6).toInt()] = 0xFF000000.toInt()
    }

    private fun club(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, bh, intArrayOf(0xFF100810.toInt(), 0xFF22122A.toInt(), 0xFF2E1A34.toInt()))
        // wood panelling
        for (x in 0 until w step 14) for (y in (bh * 0.15f).toInt() until bh) { img[x, y] = 0xFF140A16.toInt(); if (x + 1 < w) img[x + 1, y] = 0xFF3A2440.toInt() }
        // hanging lamps
        for (k in 0..3) {
            val cx = w * (0.14f + k * 0.24f)
            Bg.line(img, P(cx, 0f), P(cx, bh * 0.14f), 0xFF080408.toInt())
            Bg.beam(img, cx, bh * 0.17f, cx, bh * 0.75f, w * 0.06f, 0xFFFFE0A0.toInt(), 28)
            val p = Painter(img)
            p.part(Ramp.of(0xFF306040.toInt())) { poly(P(cx - 5f, bh * 0.18f), P(cx + 5f, bh * 0.18f), P(cx + 2f, bh * 0.13f), P(cx - 2f, bh * 0.13f), dome = 0.4f) }
            Bg.rect(img, cx - 3, bh * 0.18f, cx + 3, bh * 0.18f, 0xFFFFF0C0.toInt())
        }
        // neon signs
        Bg.neonText(img, "BOXING", w * 0.3f, bh * 0.25f, 0xFFFF40B0.toInt(), if (w >= 240) 2 else 1)
        Bg.neonText(img, "BAR", w * 0.8f, bh * 0.3f, 0xFF40E0FF.toInt(), 1)
        // neon glove outline
        val gx = w * 0.62f; val gy = bh * 0.3f
        Bg.glow(img, gx, gy, 16f, 14f, 0xFF40F080.toInt(), 80)
        val p = Painter(img)
        for (a in 0 until 360 step 8) {
            val r = Math.toRadians(a.toDouble())
            p.px(gx + cos(r).toFloat() * 7f, gy + sin(r).toFloat() * 7.5f, 0xFF90FFC0.toInt())
        }
        p.line(gx - 4, gy + 7, gx - 4, gy + 11, 0xFF90FFC0.toInt()); p.line(gx + 4, gy + 7, gx + 4, gy + 11, 0xFF90FFC0.toInt()); p.line(gx - 4, gy + 11, gx + 4, gy + 11, 0xFF90FFC0.toInt())
        p.curve(P(gx - 7, gy), P(gx - 11, gy - 2), P(gx - 7, gy - 5), 0xFF90FFC0.toInt())
        // smoke haze
        for (y in (bh * 0.35f).toInt() until bh) for (x in 0 until w) {
            val n = sin(x * 0.07f + y * 0.21f) + sin(x * 0.023f - y * 0.11f)
            if (n > 1.2f && Dither.pick(x, y, 0.35f)) img[x, y] = Colors.over(img[x, y], 0x30C0B0D0)
        }
    }

    private fun seats(img: PixelImage, y0: Int, y1: Int, tint: Int, seed: Int, colors: IntArray) {
        // distant tiered crowd: rows of coloured dots
        val w = img.width
        var y = y0
        var row = 0
        while (y < y1) {
            val step = 2 + row / 3
            val k = 0.35f + 0.5f * (y - y0) / max(1f, (y1 - y0).toFloat())
            for (x in 0 until w) {
                val hsh = Hash.int(x / step, row, seed)
                val c = if ((x / step) % 9 == 0) Colors.darken(tint, 0.6f) else Colors.darken(colors[(hsh ushr 3) % colors.size], 1f - k)
                if (x % step != step - 1) img[x, y] = c
                if (y + 1 < y1) img[x, y + 1] = Colors.darken(c, 0.35f)
            }
            Bg.rect(img, 0, y + 2, w, y + 2, Colors.darken(tint, 0.7f))
            y += 3
            row++
        }
    }

    private fun arena(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, bh, intArrayOf(0xFF06080E.toInt(), 0xFF101828.toInt(), 0xFF1A2438.toInt()))
        seats(img, (bh * 0.42f).toInt(), bh, 0xFF283048.toInt(), 3, intArrayOf(0xFFD04040.toInt(), 0xFF4070D0.toInt(), 0xFFE0E0E0.toInt(), 0xFFE0C040.toInt(), 0xFF303030.toInt(), 0xFFF0B090.toInt()))
        // upper deck rim with ad boards
        Bg.rect(img, 0, bh * 0.38f, w, bh * 0.42f, 0xFF0A0E18.toInt())
        for (k in 0 until 6) {
            val x0 = w * k / 6f + 3; val x1 = w * (k + 1) / 6f - 3
            Bg.rect(img, x0, bh * 0.385f, x1, bh * 0.415f, if (k % 2 == 0) 0xFF2050C0.toInt() else 0xFFC02030.toInt())
        }
        // truss + lamps
        Bg.rect(img, 0, bh * 0.05f, w, bh * 0.05f + 2, 0xFF505868.toInt())
        for (x in 0 until w step 6) Bg.line(img, P(x.toFloat(), bh * 0.05f), P(x + 3f, bh * 0.05f + 2), 0xFF303846.toInt())
        for (k in 0..7) {
            val cx = w * (0.06f + k * 0.125f)
            Bg.glow(img, cx, bh * 0.05f + 6, 10f, 8f, 0xFFFFF4D0.toInt(), 110)
            Bg.disc(img, cx, bh * 0.05f + 5, 2.2f, 0xFFFFFFF0.toInt())
        }
        // jumbotron
        val jw = w * (if (g.portrait) 0.45f else 0.24f); val jh = jw * 0.5f
        val jx = w / 2f; val jy = bh * 0.1f
        Bg.line(img, P(jx - jw * 0.3f, 0f), P(jx - jw * 0.3f, jy), 0xFF404048.toInt()); Bg.line(img, P(jx + jw * 0.3f, 0f), P(jx + jw * 0.3f, jy), 0xFF404048.toInt())
        Bg.rect(img, jx - jw / 2 - 2, jy, jx + jw / 2 + 2, jy + jh + 2, 0xFF202430.toInt())
        for (y in (jy + 2).toInt()..(jy + jh).toInt()) for (x in (jx - jw / 2).toInt()..(jx + jw / 2).toInt()) img[x, y] = if (Dither.pick(x, y, (y - jy) / jh)) 0xFF1838A0.toInt() else 0xFF2858D0.toInt()
        Bg.glow(img, jx, jy + jh / 2, jw * 0.7f, jh, 0xFF4080FF.toInt(), 40)
        Bg.text(img, "LIVE", jx, jy + 3, 0xFFFF4040.toInt(), 1, 0)
        Bg.text(img, "VS", jx, jy + jh * 0.5f, 0xFFFFE060.toInt(), 1, 0)
        Bg.rect(img, jx - jw / 2, jy + jh + 2, jx + jw / 2, jy + jh + 3, 0xFFC02030.toInt())
    }

    private fun stadium(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, (bh * 0.45f).toInt(), intArrayOf(0xFF040818.toInt(), 0xFF0C1438.toInt(), 0xFF283070.toInt()))
        Bg.stars(img, 0, (bh * 0.35f).toInt(), 0.012f, 5)
        // huge curved stands
        val top = bh * 0.36f
        for (x in 0 until w) {
            val u = (x - w / 2f) / (w / 2f)
            val ty = (top + u * u * bh * 0.08f).toInt()
            for (y in ty until bh) img[x, y] = 0xFF181C2C.toInt()
            for (y in ty until ty + 2) img[x, y] = 0xFFC0C8D8.toInt()
        }
        seats(img, (top + bh * 0.1f).toInt(), bh, 0xFF202838.toInt(), 11, intArrayOf(0xFFD04040.toInt(), 0xFF4070D0.toInt(), 0xFFE0E0E0.toInt(), 0xFFE0C040.toInt(), 0xFF303030.toInt(), 0xFFF0B090.toInt(), 0xFF30A0A0.toInt()))
        // light towers
        for (side in intArrayOf(-1, 1)) {
            val cx = w / 2f + side * w * 0.42f
            Bg.rect(img, cx - 1, bh * 0.12f, cx + 1, top, 0xFF505868.toInt())
            Bg.glow(img, cx, bh * 0.1f, w * 0.12f, bh * 0.16f, 0xFFF0F4FF.toInt(), 120)
            for (r in 0..2) for (c in -2..2) Bg.rect(img, cx + c * 3 - 1, bh * 0.06f + r * 3, cx + c * 3, bh * 0.06f + r * 3 + 1, 0xFFFFFFFF.toInt())
            Bg.beam(img, cx, bh * 0.12f, w / 2f + side * w * 0.12f, bh.toFloat(), w * 0.1f, 0xFFE0E8FF.toInt(), 20)
        }
        // pennant flags on the rim
        for (k in 0..8) {
            val x = w * (0.1f + k * 0.1f); val u = (x - w / 2f) / (w / 2f)
            val y = top + u * u * bh * 0.08f
            Bg.line(img, P(x, y), P(x, y - 7), 0xFFB0B0B0.toInt())
            val c = intArrayOf(0xFFE02020.toInt(), 0xFFF0F0F0.toInt(), 0xFF2050D0.toInt())[k % 3]
            Painter(img).part(Ramp.of(c), dither = 0f) { poly(P(x + 0.5f, y - 7), P(x + 5f, y - 5.5f), P(x + 0.5f, y - 4), dome = 0f) }
        }
    }

    private fun championship(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, bh, intArrayOf(0xFF080204.toInt(), 0xFF2A0610.toInt(), 0xFF4A0C18.toInt()))
        seats(img, (bh * 0.5f).toInt(), bh, 0xFF300810.toInt(), 21, intArrayOf(0xFFD04040.toInt(), 0xFFE0C040.toInt(), 0xFFE0E0E0.toInt(), 0xFF303030.toInt(), 0xFFF0B090.toInt()))
        // gold banners
        val nb = if (g.portrait) 3 else 5
        for (k in 0 until nb) {
            val cx = w * (k + 0.5f) / nb
            val bw = w * 0.045f + 3; val y1 = bh * 0.42f
            Bg.rect(img, cx - bw, bh * 0.04f, cx + bw, y1, 0xFF7A0A18.toInt())
            Bg.rect(img, cx - bw, bh * 0.04f, cx - bw + 1, y1, 0xFFE8B828.toInt()); Bg.rect(img, cx + bw - 1, bh * 0.04f, cx + bw, y1, 0xFFE8B828.toInt())
            for (x in (cx - bw).toInt()..(cx + bw).toInt()) { val d = abs(x - cx).toInt() % 3; Bg.rect(img, x, y1, x, y1 + 2 + (if (d == 0) 1 else 0), 0xFFE8B828.toInt()) }
            Effects.drawStar(Painter(img), cx, bh * 0.16f, bw * 0.75f, 0xFFF0C030.toInt())
            Bg.rect(img, cx - bw * 0.6f, bh * 0.28f, cx + bw * 0.6f, bh * 0.28f + 1, 0xFFE8B828.toInt())
        }
        Bg.rect(img, 0, bh * 0.02f, w, bh * 0.04f, 0xFF201010.toInt())
        // spotlights
        for (k in 0..3) {
            val x0 = w * (0.1f + k * 0.27f)
            Bg.beam(img, x0, 0f, w / 2f + (k - 1.5f) * w * 0.05f, img.height * 0.95f, w * 0.09f, 0xFFFFF0C0.toInt(), 26)
            Bg.glow(img, x0, 2f, 8f, 6f, 0xFFFFFFE0.toInt(), 160)
        }
        Bg.text(img, "WORLD TITLE", w / 2f, bh * 0.46f, 0xFFF0C030.toInt(), 1, 0xFF400008.toInt())
    }

    private fun rooftop(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, bh, intArrayOf(0xFF05061A.toInt(), 0xFF141A44.toInt(), 0xFF3A2858.toInt(), 0xFF6A3860.toInt()))
        Bg.stars(img, 0, (bh * 0.5f).toInt(), 0.01f, 9)
        // moon
        val mx = w * 0.8f; val my = bh * 0.15f
        Bg.glow(img, mx, my, 18f, 18f, 0xFFF0F0D0.toInt(), 60)
        Bg.disc(img, mx, my, 7f, 0xFFF4F0D8.toInt()); Bg.disc(img, mx + 2, my - 1, 1.5f, 0xFFD8D4C0.toInt()); Bg.disc(img, mx - 2, my + 2, 1f, 0xFFD8D4C0.toInt())
        // skyline layers
        for (layer in 0..1) {
            var x = -5
            var k = 0
            val base = bh.toFloat()
            while (x < w) {
                val bw = 10 + Hash.int(k, layer) .ushr(4) % 18
                val bhgt = bh * (0.2f + Hash.unit(k, layer, 3) * (if (layer == 0) 0.45f else 0.3f))
                val col = if (layer == 0) 0xFF1C1E3C.toInt() else 0xFF0E1026.toInt()
                val top = base - bhgt
                Bg.rect(img, x, top, x + bw, base, col)
                if (Hash.int(k, 5) % 4 == 0) Bg.rect(img, x + bw / 2, top - 6, x + bw / 2, top, col)
                if (layer == 1 && Hash.int(k, 6) % 5 == 0) Bg.rect(img, x + bw / 2, top - 7, x + bw / 2, top - 7, 0xFFFF3030.toInt())
                // windows
                var wy = top + 3
                while (wy < base - 2) {
                    var wx = x + 2
                    while (wx < x + bw - 1) {
                        if (Hash.unit(wx, wy.toInt(), layer) < 0.33f) img[wx, wy.toInt()] = if (layer == 0) 0xFFE8C860.toInt() else 0xFFF8E080.toInt()
                        wx += 3
                    }
                    wy += 4
                }
                x += bw + 1
                k++
            }
        }
        // water tower
        val tx = w * 0.18f; val ty = bh * 0.38f
        val p = Painter(img)
        p.part(Ramp.of(0xFF4A3028.toInt())) { rect(tx - 8, ty, tx + 8, ty + 12, dome = 0.7f); poly(P(tx - 9, ty), P(tx + 9, ty), P(tx, ty - 6), dome = 0.4f) }
        Bg.line(img, P(tx - 6, ty + 12), P(tx - 8, bh.toFloat()), 0xFF201410.toInt()); Bg.line(img, P(tx + 6, ty + 12), P(tx + 8, bh.toFloat()), 0xFF201410.toInt())
        // parapet / chain fence
        val fy = g.crowdTop + (g.crowdBottom - g.crowdTop) * 0.3f
        for (y in fy.toInt() until bh) for (x in 0 until w) if ((x + y) % 4 == 0 || (x - y + 400) % 4 == 0) img[x, y] = Colors.over(img[x, y], 0x80A0A8B8.toInt())
        Bg.rect(img, 0, fy, w, fy, 0xFF8890A0.toInt())
        Bg.bulbs(img, 0f, bh * 0.25f, w.toFloat(), bh * 0.22f, bh * 0.12f, 12f, intArrayOf(0xFFFFE080.toInt()), 0)
    }

    private fun carnival(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        Bg.vgrad(img, 0, bh, intArrayOf(0xFF281848.toInt(), 0xFF702868.toInt(), 0xFFD05848.toInt(), 0xFFF0A048.toInt()))
        // ferris wheel
        val fx = w * 0.2f; val fy = bh * 0.42f; val fr = min(w, bh) * 0.32f
        val p = Painter(img)
        for (k in 0 until 12) {
            val a = k * Math.PI / 6
            p.line(P(fx, fy), P(fx + cos(a).toFloat() * fr, fy + sin(a).toFloat() * fr), 0xFF402040.toInt())
        }
        for (a in 0 until 360 step 3) { val r = Math.toRadians(a.toDouble()); p.px(fx + cos(r).toFloat() * fr, fy + sin(r).toFloat() * fr, 0xFF402040.toInt()) }
        for (k in 0 until 12) {
            val a = k * Math.PI / 6
            val c = intArrayOf(0xFFFFE060.toInt(), 0xFFFF60A0.toInt(), 0xFF60E0FF.toInt())[k % 3]
            val x = fx + cos(a).toFloat() * fr; val y = fy + sin(a).toFloat() * fr
            Bg.glow(img, x, y, 4f, 4f, c, 100); Bg.disc(img, x, y, 1.3f, c)
            Bg.rect(img, x - 2, y + 2, x + 2, y + 4, intArrayOf(0xFFD03030.toInt(), 0xFF3070D0.toInt(), 0xFFE0B020.toInt())[k % 3])
        }
        Bg.line(img, P(fx, fy), P(fx - fr * 0.5f, bh.toFloat()), 0xFF402040.toInt()); Bg.line(img, P(fx, fy), P(fx + fr * 0.5f, bh.toFloat()), 0xFF402040.toInt())
        // striped tents
        for (k in 0..1) {
            val cx = w * (if (k == 0) 0.62f else 0.88f); val tw = w * 0.13f; val top = bh * (0.28f + k * 0.08f); val base = bh * 0.72f
            for (y in top.toInt() until base.toInt()) {
                val t = (y - top) / (base - top)
                val hw = tw * (if (t < 0.4f) t / 0.4f * 0.9f else 0.9f + (t - 0.4f) * 0.15f)
                for (x in (cx - hw).toInt()..(cx + hw).toInt()) {
                    val stripe = (((x - cx) / max(1f, hw)) * 4f + 10f).toInt() % 2 == 0
                    img[x, y] = if (stripe) (if (Dither.pick(x, y, t)) 0xFFC01828.toInt() else 0xFFE02838.toInt()) else (if (Dither.pick(x, y, t)) 0xFFD8D0C0.toInt() else 0xFFF4F0E4.toInt())
                }
            }
            Bg.line(img, P(cx, top), P(cx, top - 8), 0xFF402020.toInt())
            p.part(Ramp.of(0xFFF0C020.toInt()), dither = 0f) { poly(P(cx + 0.5f, top - 8), P(cx + 6f, top - 6.5f), P(cx + 0.5f, top - 5), dome = 0f) }
            // scalloped valance
            for (x in (cx - tw * 0.95f).toInt()..(cx + tw * 0.95f).toInt()) { val sc = abs(((x - cx).toInt() % 6) - 3); Bg.rect(img, x, base - 2, x, base + 2 - sc / 2, 0xFFE0B020.toInt()) }
        }
        // light strings
        Bg.bulbs(img, 0f, bh * 0.06f, w * 0.5f, bh * 0.1f, bh * 0.1f, 9f, intArrayOf(0xFFFF4040.toInt(), 0xFFFFE040.toInt(), 0xFF40C0FF.toInt(), 0xFF60FF60.toInt()), 0)
        Bg.bulbs(img, w * 0.5f, bh * 0.1f, w.toFloat(), bh * 0.05f, bh * 0.1f, 9f, intArrayOf(0xFFFF4040.toInt(), 0xFFFFE040.toInt(), 0xFF40C0FF.toInt(), 0xFF60FF60.toInt()), 2)
        // balloons
        for (k in 0..2) {
            val x = w * (0.42f + k * 0.05f); val y = bh * (0.2f + (k % 2) * 0.06f)
            Bg.line(img, P(x, y + 4), P(x + 1, y + 14), 0xFF303030.toInt())
            p.part(Ramp.of(intArrayOf(0xFFE03040.toInt(), 0xFF40A0F0.toInt(), 0xFFF0D030.toInt())[k]), dither = 0f) { ellipse(x, y, 3.2f, 4f) }
        }
    }

    private fun casino(img: PixelImage, g: RingGeom) {
        val w = img.width; val bh = g.crowdBottom
        // diamond wallpaper
        for (y in 0 until bh) for (x in 0 until w) {
            val u = (x % 12) - 6; val v = (y % 12) - 6
            val d = abs(u) + abs(v)
            val base = if (d < 5) 0xFF3A0C48.toInt() else 0xFF2A0836.toInt()
            img[x, y] = if (d == 5) 0xFF6A3A20.toInt() else Colors.darken(base, 0.35f * (1f - y / bh.toFloat()))
        }
        // marquee with bulbs
        val mw = w * (if (g.portrait) 0.8f else 0.42f); val mx = w / 2f; val my = bh * 0.08f; val mh = 16f
        Bg.rect(img, mx - mw / 2, my, mx + mw / 2, my + mh, 0xFF180818.toInt())
        var bx = mx - mw / 2
        var i = 0
        while (bx <= mx + mw / 2) {
            val c = if (i % 2 == 0) 0xFFFFF0A0.toInt() else 0xFFE8B020.toInt()
            img[bx.toInt(), my.toInt()] = c; img[bx.toInt(), (my + mh).toInt()] = c
            bx += 3; i++
        }
        Bg.neonText(img, "JACKPOT", mx, my + 4, 0xFFFFD040.toInt(), 1)
        // neon 777 + suits
        Bg.neonText(img, "777", w * 0.14f, bh * 0.22f, 0xFFFF3060.toInt(), if (w >= 240) 2 else 1)
        Bg.neonText(img, "\u2665 \u2605", w * 0.86f, bh * 0.22f, 0xFF40F0FF.toInt(), if (w >= 240) 2 else 1)
        // chandeliers
        for (k in 0..1) {
            val cx = w * (0.32f + k * 0.36f); val cy = bh * 0.3f
            Bg.line(img, P(cx, my + mh), P(cx, cy - 4), 0xFF806020.toInt())
            Bg.glow(img, cx, cy, 16f, 10f, 0xFFFFE8A0.toInt(), 70)
            val p = Painter(img)
            p.part(Ramp.of(0xFFE8C040.toInt()), dither = 0f) { poly(P(cx - 8, cy - 2), P(cx + 8, cy - 2), P(cx + 4, cy + 3), P(cx - 4, cy + 3), dome = 0.5f) }
            for (d in -3..3) { img[(cx + d * 2.5f).toInt(), (cy + 4 + abs(d) % 2).toInt()] = 0xFFFFFFFF.toInt(); img[(cx + d * 2.5f).toInt(), (cy + 5 + abs(d) % 2).toInt()] = 0xFFB0E0FF.toInt() }
        }
        // slot machines row
        val sy = bh * 0.42f
        var x = 2f
        var k = 0
        while (x < w - 10) {
            val c = intArrayOf(0xFFC02040.toInt(), 0xFF2060C0.toInt(), 0xFFE0A020.toInt(), 0xFF20A060.toInt())[k % 4]
            val p = Painter(img)
            p.part(Ramp.of(c), dither = 0f) { rect(x, sy, x + 10, sy + 22, dome = 0.6f) }
            Bg.rect(img, x + 2, sy + 4, x + 8, sy + 8, 0xFFF0F0F0.toInt())
            for (r in 0..2) img[(x + 3 + r * 2).toInt(), (sy + 6).toInt()] = intArrayOf(0xFFE02020.toInt(), 0xFF2020E0.toInt(), 0xFFE0A000.toInt())[(r + k) % 3]
            Bg.glow(img, x + 5, sy + 2, 6f, 4f, c, 60)
            x += 13; k++
        }
    }
}
