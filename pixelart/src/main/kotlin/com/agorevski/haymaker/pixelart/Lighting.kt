package com.agorevski.haymaker.pixelart

import kotlin.math.max
import kotlin.math.min

/** Shared fight-night lighting passes: overhead rim light on sprites, contact shadows and scene vignettes. */
internal object Lighting {
    /** Warm white of the overhead ring lights. */
    val KEY = 0xFFFFF0D0.toInt()
    /** Cool ink used for cast/contact shadows. */
    val SHADOW = 0xFF140C1C.toInt()
    /** Multiply colour for soft cast shadows (cool violet keeps skin warm-to-purple like the ramps). */
    val CAST = 0xFFAC94BC.toInt()

    /**
     * Overhead rim light: brightens the first interior pixel under every top-facing silhouette edge (the dark
     * outline stays intact for separation) and, more weakly, the side edges above [sideBelow].
     */
    fun rim(img: PixelImage, amount: Float = 0.45f, sideAmount: Float = 0.22f, sideBelow: Int = img.height, color: Int = KEY) {
        val w = img.width; val h = img.height
        val px = img.pixels
        val solid = BooleanArray(w * h) { Colors.alpha(px[it]) == 255 }
        fun s(x: Int, y: Int) = x in 0 until w && y in 0 until h && solid[y * w + x]
        for (y in 2 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!solid[i]) continue
            // the pixel itself must be interior (not the outline ring)
            if (!s(x - 1, y) || !s(x + 1, y) || !s(x, y + 1) || !s(x, y - 1)) continue
            val top = !s(x, y - 2)
            val side = y < sideBelow && (!s(x - 2, y) || !s(x + 2, y)) && !top
            val k = if (top) amount else if (side) sideAmount else continue
            px[i] = Colors.lerp(px[i], color, k)
        }
    }

    /** Soft two-tier contact shadow ellipse painted only onto transparent pixels. */
    fun groundShadow(img: PixelImage, cx: Float, cy: Float, rx: Float, ry: Float) {
        val x0 = max(0, (cx - rx).toInt() - 1); val x1 = min(img.width - 1, (cx + rx).toInt() + 1)
        val y0 = max(0, (cy - ry).toInt() - 1); val y1 = min(img.height - 1, (cy + ry).toInt() + 1)
        for (y in y0..y1) for (x in x0..x1) {
            val u = (x + 0.5f - cx) / rx; val v = (y + 0.5f - cy) / ry
            val d = u * u + v * v
            if (d > 1f || img[x, y] != 0) continue
            img[x, y] = when {
                d < 0.3f -> 0x78100818
                d < 0.65f -> 0x58100818
                else -> 0x38100818
            }
        }
    }

    /**
     * Darkens toward the frame edges so the lit ring reads as the focal point. [strength] is the max darkening
     * at the corners; [yOffset]/[fullH] let a strip (e.g. the crowd) match the full-scene vignette.
     */
    fun vignette(img: PixelImage, strength: Float, yOffset: Int = 0, fullH: Int = img.height, focusY: Float = 0.62f) {
        val w = img.width
        if (w < 2 || fullH < 2) return
        val fy = fullH * focusY
        for (y in 0 until img.height) {
            val v = (y + yOffset + 0.5f - fy) / fullH
            for (x in 0 until w) {
                val u = (x + 0.5f - w / 2f) / w
                val d = (u * u * 2.6f + v * v * 1.6f - 0.12f).coerceIn(0f, 1f)
                if (d <= 0f) continue
                val i = y * w + x
                val c = img.pixels[i]
                if (Colors.alpha(c) == 0) continue
                img.pixels[i] = Colors.lerp(c, Colors.withAlpha(SHADOW, Colors.alpha(c)), min(1f, d * 1.6f) * strength)
            }
        }
    }

    /** 0..1 smooth ramp. */
    fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
