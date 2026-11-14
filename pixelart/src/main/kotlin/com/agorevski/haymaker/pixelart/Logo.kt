package com.agorevski.haymaker.pixelart

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** "HAYMAKER" title logo: chunky italic arcade lettering, gradient fill, extrusion, outline and a glove motif. */
object Logo {
    private const val TITLE = "HAYMAKER"

    private val BOLD: Map<Char, List<String>> = mapOf(
        'H' to listOf("##..##", "##..##", "##..##", "######", "##..##", "##..##", "##..##"),
        'A' to listOf(".####.", "##..##", "##..##", "######", "##..##", "##..##", "##..##"),
        'Y' to listOf("##..##", "##..##", ".####.", "..##..", "..##..", "..##..", "..##.."),
        'M' to listOf("##...##", "###.###", "#######", "##.#.##", "##...##", "##...##", "##...##"),
        'K' to listOf("##..##", "##.##.", "####..", "###...", "####..", "##.##.", "##..##"),
        'E' to listOf("######", "##....", "##....", "#####.", "##....", "##....", "######"),
        'R' to listOf("#####.", "##..##", "##..##", "#####.", "##.##.", "##..##", "##..##"),
    )

    fun render(width: Int, height: Int): PixelImage {
        val out = PixelImage(max(1, width), max(1, height))
        if (width < 8 || height < 4) return out
        // chunky mask from the logo's own bold glyph set
        val glyphs = TITLE.map { BOLD[it]!! }
        val mh = 7
        val mw = glyphs.sumOf { it[0].length + 1 } - 1
        val mask = Array(mh) { BooleanArray(mw) }
        var gx0 = 0
        for (gl in glyphs) {
            for (y in 0 until mh) for (x in gl[y].indices) if (gl[y][x] == '#') mask[y][gx0 + x] = true
            gx0 += gl[0].length + 1
        }
        // layout: glove motif on the left takes ~ 1.3 letter heights
        val slant = 0.28f
        val avail = width * 0.94f
        var s = 1
        while (true) {
            val n = s + 1
            val textW = mw * n + mh * n * slant + mh * n * 1.25f + n * 4
            val textH = mh * n + n * 3
            if (textW > avail || textH > height * 0.9f) break
            s = n
        }
        val depth = max(1, (s * 0.9f).roundToInt())
        val ol = max(1, s / 3)
        val gloveR = mh * s * 0.7f
        val textW = mw * s + mh * s * slant
        val totalW = textW + gloveR * 2.1f
        val x0 = ((width - totalW) / 2f + gloveR * 2.1f).roundToInt()
        val y0 = ((height - (mh * s + depth)) / 2f).roundToInt()
        val layer = PixelImage(width, height)
        val fillTop = 0xFFFFEA70.toInt(); val fillMid = 0xFFFFC21E.toInt(); val fillLow = 0xFFF06018.toInt(); val fillBot = 0xFFC01830.toInt()
        val ext1 = 0xFF8A1028.toInt(); val ext2 = 0xFF5A0820.toInt()
        // per-pixel: map back into mask space (inverse shear)
        fun inMask(px: Float, py: Float): Boolean {
            val my = ((py - y0) / s).toInt()
            if (py < y0 || my !in 0 until mh) return false
            val shear = (mh * s - (py - y0)) * slant
            val mx = ((px - x0 - shear) / s)
            if (mx < 0) return false
            val ix = mx.toInt()
            return ix in 0 until mw && mask[my][ix]
        }
        // extrusion (draw back to front)
        for (d in depth downTo 1) for (y in 0 until height) for (x in 0 until width) {
            if (inMask(x + 0.5f - d * 0.6f, y + 0.5f - d.toFloat())) layer[x, y] = if (d == depth) ext2 else ext1
        }
        // face with vertical gradient + top highlight + inner bevel
        val faceH = (mh * s).toFloat()
        for (y in 0 until height) for (x in 0 until width) {
            if (!inMask(x + 0.5f, y + 0.5f)) continue
            val t = (y - y0) / faceH
            // flat bands with a narrow dithered seam between them
            fun band(tt: Float): Int = when { tt < 0.3f -> 0; tt < 0.58f -> 1; tt < 0.82f -> 2; else -> 3 }
            val seam = 0.07f
            val jitter = (Dither.bayer(x, y) - 0.5f) * seam * 2f
            val cols = intArrayOf(fillTop, fillMid, fillLow, fillBot)
            val c = if (!inMask(x + 0.5f, y - 0.5f - (s / 4))) Colors.WHITE else cols[band(t + jitter)]
            layer[x, y] = c
            if (!inMask(x + 1.5f, y + 0.5f) && inMask(x - 0.5f, y + 0.5f) && s >= 3) layer[x, y] = Colors.darken(c, 0.25f)
        }
        // horizontal shine streak
        val sy = (y0 + faceH * 0.38f).toInt()
        for (x in 0 until width) if (inMask(x + 0.5f, sy + 0.5f) && s >= 2) layer[x, sy] = Colors.lerp(layer[x, sy], Colors.WHITE, 0.55f)
        // outline
        repeat(ol) { ImageOps.outline(layer, 0xFF1A0810.toInt()) }
        ImageOps.blit(out, layer, 0, 0)
        // glove motif punching into the H
        val gx = x0 - gloveR * 0.55f; val gy = y0 + faceH * 0.5f
        val p = Painter(out)
        val trail = 0xFFFFFFFF.toInt()
        for (k in 0..2) {
            val yy = gy - gloveR * 0.5f + k * gloveR * 0.5f
            p.line(P(gx - gloveR * (2.2f - (k % 2) * 0.3f), yy), P(gx - gloveR * 1.15f, yy), Colors.withAlpha(trail, 220 - k * 40))
            if (s >= 3) p.line(P(gx - gloveR * (2.0f - (k % 2) * 0.3f), yy + 1), P(gx - gloveR * 1.15f, yy + 1), Colors.withAlpha(0xFFFFD040.toInt(), 160))
        }
        val gl = Ramp.of(0xFFD82028.toInt())
        val cuff = Ramp.of(0xFFF0ECE0.toInt())
        p.part(cuff, dither = 0f) { capsule(P(gx - gloveR * 1.05f, gy + gloveR * 0.1f), P(gx - gloveR * 0.7f, gy + gloveR * 0.1f), gloveR * 0.5f, gloveR * 0.55f) }
        p.part(gl, rim = 1, dither = 0.06f) {
            ellipse(gx, gy, gloveR * 0.95f, gloveR * 0.85f)
            ellipse(gx + gloveR * 0.05f, gy - gloveR * 0.62f, gloveR * 0.55f, gloveR * 0.36f).bias(0.06f)
        }
        p.curve(P(gx + gloveR * 0.35f, gy - gloveR * 0.6f), P(gx + gloveR * 0.15f, gy), P(gx + gloveR * 0.4f, gy + gloveR * 0.4f), gl.deep, clip = false)
        p.line(gx - gloveR * 0.5f, gy - gloveR * 0.45f, gx - gloveR * 0.2f, gy - gloveR * 0.6f, gl.hi)
        p.line(gx - gloveR * 0.55f, gy - gloveR * 0.35f, gx - gloveR * 0.45f, gy - gloveR * 0.3f, gl.hi)
        // impact sparkle on the H
        val ix = x0 + gloveR * 0.1f; val iy = gy - gloveR * 0.7f
        val sr = max(2f, gloveR * 0.35f)
        for (k in -sr.toInt()..sr.toInt()) { p.px(ix + k, iy, 0xFFFFFFFF.toInt()); p.px(ix, iy + k, 0xFFFFFFFF.toInt()) }
        p.px(ix - 1, iy - 1, 0xFFFFF080.toInt()); p.px(ix + 1, iy + 1, 0xFFFFF080.toInt()); p.px(ix + 1, iy - 1, 0xFFFFF080.toInt()); p.px(ix - 1, iy + 1, 0xFFFFF080.toInt())
        return out
    }
}
