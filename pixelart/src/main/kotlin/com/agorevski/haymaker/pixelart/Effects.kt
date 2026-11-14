package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Small effect sprites. Names: spark, star, sweat, pow, bam, ko, block, whoosh, combo (+ "flash", "dust", "tko").
 * Unknown names fall back to a small generic spark.
 */
object Effects {
    private val font2 = BitmapFont(2, 0)

    fun frameCount(name: String): Int = when (name.lowercase()) {
        "spark" -> 4
        "star" -> 4
        "sweat" -> 3
        "pow", "bam", "ko", "tko", "combo" -> 3
        "block" -> 4
        "whoosh" -> 3
        "flash" -> 2
        "dust" -> 4
        else -> 3
    }

    fun render(name: String, frame0: Int): PixelImage {
        val n = frameCount(name)
        val f = ((frame0 % n) + n) % n
        return when (name.lowercase()) {
            "spark" -> spark(f, 32, 1f)
            "star" -> starFx(f)
            "sweat" -> sweat(f)
            "pow" -> word("POW!", f, 0xFFFFE040.toInt(), 0xFFE02020.toInt())
            "bam" -> word("BAM!", f, 0xFFFFFFFF.toInt(), 0xFFFF6010.toInt())
            "ko" -> word("K.O.!", f, 0xFFFFE040.toInt(), 0xFFD01030.toInt(), big = true)
            "tko" -> word("T.K.O.", f, 0xFFFFE040.toInt(), 0xFFD01030.toInt(), big = true)
            "combo" -> word("COMBO!", f, 0xFF80F0FF.toInt(), 0xFF3040E0.toInt())
            "block" -> block(f)
            "whoosh" -> whoosh(f)
            "flash" -> spark(f + 1, 48, 1f)
            "dust" -> dust(f)
            else -> spark(f.coerceAtMost(3), 16, 0.8f)
        }
    }

    /** Five-point star with outline. */
    fun drawStar(p: Painter, cx: Float, cy: Float, r: Float, color: Int) {
        val pts = ArrayList<P>()
        for (k in 0 until 10) {
            val a = (-90.0 + k * 36.0) * Math.PI / 180
            val rr = if (k % 2 == 0) r else r * 0.45f
            pts += P(cx + cos(a).toFloat() * rr, cy + sin(a).toFloat() * rr)
        }
        p.part(Ramp.of(color), dither = 0f) { poly(pts, dome = 0.5f) }
    }

    /** Hit spark burst: white core, yellow/orange spikes radiating, fading over frames. */
    private fun spark(f: Int, size: Int, k: Float): PixelImage {
        val img = PixelImage(size, size)
        val c = size / 2f
        val fi = f.coerceIn(0, 3)
        val grow = floatArrayOf(0.5f, 0.85f, 1f, 0.92f)[fi]
        val core = floatArrayOf(1f, 0.75f, 0.4f, 0f)[fi]
        val rays = 8
        val cols = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFF4A0.toInt(), 0xFFFFC030.toInt(), 0xFFFF6020.toInt())
        for (y in 0 until size) for (x in 0 until size) {
            val dx = x + 0.5f - c; val dy = y + 0.5f - c
            val d = sqrt(dx * dx + dy * dy) / (c - 1)
            val a = kotlin.math.atan2(dy, dx)
            val spike = abs(cos(a * rays / 2f + fi * 0.4f))
            val reach = grow * (0.35f + 0.65f * spike * spike * spike) * k
            if (d < reach) {
                val t = d / reach
                if (fi == 3 && t < 0.6f) continue
                val idx = when {
                    t < 0.35f * core + 0.05f -> 0
                    t < 0.6f -> 1
                    t < 0.85f -> 2
                    else -> 3
                }
                img[x, y] = cols[idx]
            }
        }
        ImageOps.outline(img, 0xFF801010.toInt())
        if (fi > 0) for (s in 0 until 6) {
            val a = (s * 60.0 + 25.0) * Math.PI / 180
            val r = (c - 2) * (0.55f + 0.15f * fi)
            val x = (c + cos(a) * r).toInt(); val y = (c + sin(a) * r).toInt()
            img[x, y] = 0xFFFFFFA0.toInt(); img[x + 1, y] = 0xFFFFC030.toInt()
        }
        return img
    }

    private fun starFx(f: Int): PixelImage {
        val img = PixelImage(16, 16)
        val p = Painter(img)
        val r = floatArrayOf(6.5f, 7.2f, 6.5f, 5.8f)[f]
        drawStar(p, 8f, 8.5f, r, 0xFFFFE040.toInt())
        p.px(6, 6, 0xFFFFFFFF.toInt())
        if (f % 2 == 1) { p.px(1, 2, 0xFFFFFFFF.toInt()); p.px(14, 13, 0xFFFFFFFF.toInt()) }
        return img
    }

    private fun sweat(f: Int): PixelImage {
        val img = PixelImage(10, 16)
        val p = Painter(img)
        val y = 1f + f * 2f
        p.part(Ramp.of(0xFF70C8FF.toInt()), dither = 0f) {
            ellipse(5f, y + 7f, 3.2f, 3.4f)
            poly(P(5f, y), P(7.8f, y + 6.5f), P(2.2f, y + 6.5f), dome = 0.3f)
        }
        p.px(4, y + 6f, 0xFFFFFFFF.toInt())
        return img
    }

    /** Comic word burst ("POW!" etc.) on a jagged star-burst plate. */
    private fun word(text: String, f: Int, fill: Int, plate: Int, big: Boolean = false): PixelImage {
        val txt = font2.renderOutlined(text, fill, 0xFF180810.toInt())
        val w = txt.width + 20; val h = txt.height + 18
        val img = PixelImage(w, h)
        val cx = w / 2f; val cy = h / 2f
        val sc = floatArrayOf(0.8f, 1.06f, 1f)[f]
        val pts = ArrayList<P>()
        val spikes = if (big) 16 else 12
        for (k in 0 until spikes * 2) {
            val a = (k * 180.0 / spikes + f * 7) * Math.PI / 180
            val rr = if (k % 2 == 0) 1f else 0.72f + 0.08f * ((k / 2) % 2)
            pts += P(cx + cos(a).toFloat() * (w / 2f - 1) * rr * sc, cy + sin(a).toFloat() * (h / 2f - 1) * rr * sc)
        }
        val p = Painter(img)
        p.part(Ramp.of(plate), dither = 0f) { poly(pts, dome = 0.6f) }
        val inner = pts.map { P(cx + (it.x - cx) * 0.78f, cy + (it.y - cy) * 0.78f) }
        p.part(Ramp.of(Colors.lighten(plate, 0.3f)), outline = false, dither = 0.15f) { poly(inner, dome = 0.7f) }
        val tw = (txt.width * minOf(sc, 1f)).toInt().coerceAtLeast(1); val th = (txt.height * minOf(sc, 1f)).toInt().coerceAtLeast(1)
        val t2 = if (sc >= 1f) txt else ImageOps.resize(txt, tw, th)
        ImageOps.blit(img, t2, (cx - t2.width / 2f).toInt(), (cy - t2.height / 2f).toInt() - (if (f == 1) 1 else 0))
        return img
    }

    /** Blue shield flash for blocked punches. */
    private fun block(f: Int): PixelImage {
        val img = PixelImage(32, 32)
        val p = Painter(img)
        val r = floatArrayOf(8f, 12f, 14f, 15f)[f]
        val alpha = intArrayOf(255, 235, 180, 110)[f]
        fun shield(rr: Float) = listOf(P(16f, 16f - rr), P(16f + rr * 0.85f, 16f - rr * 0.6f), P(16f + rr * 0.75f, 16f + rr * 0.3f), P(16f, 16f + rr), P(16f - rr * 0.75f, 16f + rr * 0.3f), P(16f - rr * 0.85f, 16f - rr * 0.6f))
        p.part(Ramp.of(0xFF60B0FF.toInt()), dither = 0.12f) { poly(shield(r), dome = 0.8f) }
        p.line(16f - r * 0.4f, 16f - r * 0.55f, 16f - r * 0.6f, 16f, 0xFFFFFFFF.toInt())
        if (f >= 2) {
            val hole = PolyShape(shield(r * 0.68f))
            val tmp = FloatArray(3)
            for (y in 0 until 32) for (x in 0 until 32) if (hole.normal(x + 0.5f, y + 0.5f, tmp)) img[x, y] = 0
        }
        for (i in img.pixels.indices) if (img.pixels[i] != 0) img.pixels[i] = Colors.withAlpha(img.pixels[i], alpha)
        return img
    }

    /** Speed arcs for dodges. */
    private fun whoosh(f: Int): PixelImage {
        val img = PixelImage(32, 24)
        val p = Painter(img)
        val cols = intArrayOf(0xFFFFFFFF.toInt(), 0xFFD0E8FF.toInt(), 0xFF90B8F0.toInt())
        for (k in 0..2) {
            val y = 5f + k * 6f
            val len = 22f - k * 4f
            val x0 = 3f + f * 2f + k * 2f
            p.curve(P(x0, y + 3f), P(x0 + len * 0.5f, y - 3f), P(x0 + len, y + 2f), Colors.withAlpha(cols[(k + f) % 3], 255 - f * 60))
            p.curve(P(x0 + 2, y + 4f), P(x0 + len * 0.5f, y - 2f), P(x0 + len - 2, y + 3f), Colors.withAlpha(cols[2], 200 - f * 60))
        }
        return img
    }

    private fun dust(f: Int): PixelImage {
        val img = PixelImage(40, 16)
        val p = Painter(img)
        for (k in 0..4) {
            val x = 6f + k * 7f + (k - 2) * f * 1.5f
            val r = 3f + f * 0.8f - abs(k - 2) * 0.4f
            p.part(Ramp.of(0xFFD8D0C0.toInt()), dither = 0.1f) { ellipse(x, 11f - f * 1.2f, r, r * 0.8f) }
        }
        val a = intArrayOf(230, 200, 150, 90)[f]
        for (i in img.pixels.indices) if (img.pixels[i] != 0) img.pixels[i] = Colors.withAlpha(img.pixels[i], max(0, a))
        return img
    }
}
