package com.agorevski.haymaker.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import com.agorevski.haymaker.pixelart.BitmapFont

/**
 * Pixel-font text for the low-res canvas, using :pixelart's original 5x7 glyph set. Each glyph is
 * a cached white mask bitmap, tinted at draw time (no per-string allocations). Integer scales only.
 */
class PixelText {
    private val glyphs = HashMap<Char, Bitmap>()
    private val glyphW = HashMap<Char, Int>()
    private val paints = HashMap<Int, Paint>()
    private val dst = Rect()

    val cap = BitmapFont.CAP

    private fun glyph(ch: Char): Bitmap = glyphs.getOrPut(ch) {
        val g = BitmapFont.glyph(ch)
        val w = maxOf(1, g.w)
        val px = IntArray(w * cap)
        for (r in g.rows.indices) {
            val row = g.rows[r]
            val y = g.top + r
            if (y !in 0 until cap) continue
            for (c in row.indices) if (row[c] != '.' && row[c] != ' ') px[y * w + c] = -1
        }
        Bitmap.createBitmap(px, w, cap, Bitmap.Config.ARGB_8888)
    }

    private fun advance(ch: Char): Int = glyphW.getOrPut(ch) { maxOf(1, BitmapFont.glyph(ch).w) + 1 }

    private fun paint(color: Int): Paint = paints.getOrPut(color) {
        Paint().apply { isFilterBitmap = false; isAntiAlias = false; colorFilter = PorterDuffColorFilter(color or (0xFF shl 24), PorterDuff.Mode.SRC_IN); alpha = color ushr 24 }
    }

    fun width(text: CharSequence, scale: Int = 1): Int {
        if (text.isEmpty()) return 0
        var w = 0
        for (ch in text) w += advance(ch)
        return (w - 1) * scale
    }

    fun height(scale: Int = 1) = cap * scale

    private fun raw(c: Canvas, text: CharSequence, x: Int, y: Int, color: Int, scale: Int) {
        val p = paint(color)
        var cx = x
        for (ch in text) {
            if (ch != ' ') {
                val b = glyph(ch)
                dst.set(cx, y, cx + b.width * scale, y + cap * scale)
                c.drawBitmap(b, null, dst, p)
            }
            cx += advance(ch) * scale
        }
    }

    /** Text with a hard drop shadow (classic arcade). */
    fun draw(c: Canvas, text: CharSequence, x: Int, y: Int, color: Int, scale: Int = 1, shadow: Int = 0xFF000000.toInt()) {
        if (shadow != 0) raw(c, text, x + scale, y + scale, shadow, scale)
        raw(c, text, x, y, color, scale)
    }

    /** Text with a 1-unit outline all around (banners). */
    fun drawOutlined(c: Canvas, text: CharSequence, x: Int, y: Int, color: Int, scale: Int = 1, outline: Int = 0xFF000000.toInt(), shadow: Boolean = true) {
        if (shadow) raw(c, text, x + scale * 2, y + scale * 2, outline, scale)
        for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) raw(c, text, x + dx * scale, y + dy * scale, outline, scale)
        raw(c, text, x, y, color, scale)
    }

    fun drawCentered(c: Canvas, text: CharSequence, cx: Int, y: Int, color: Int, scale: Int = 1, outlined: Boolean = false, outline: Int = 0xFF000000.toInt()) {
        val x = cx - width(text, scale) / 2
        if (outlined) drawOutlined(c, text, x, y, color, scale, outline) else draw(c, text, x, y, color, scale)
    }

    fun drawRight(c: Canvas, text: CharSequence, right: Int, y: Int, color: Int, scale: Int = 1) =
        draw(c, text, right - width(text, scale), y, color, scale)

    /** Greedy word wrap to [maxW] logical px. */
    fun wrap(text: String, maxW: Int, scale: Int = 1): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n')) {
            var line = StringBuilder()
            for (word in para.split(' ')) {
                if (word.isEmpty()) continue
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (width(candidate, scale) <= maxW || line.isEmpty()) {
                    line = StringBuilder(candidate)
                } else {
                    out += line.toString(); line = StringBuilder(word)
                }
            }
            if (line.isNotEmpty()) out += line.toString()
        }
        return out
    }
}
