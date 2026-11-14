package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** ARGB colour helpers (all colours are packed ARGB_8888 ints). */
object Colors {
    const val CLEAR = 0
    val BLACK = 0xFF000000.toInt()
    val WHITE = 0xFFFFFFFF.toInt()
    val INK = 0xFF1A1020.toInt()

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)
    fun alpha(c: Int) = (c ushr 24) and 0xFF
    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF
    fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    fun lerp(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return argb(
            (alpha(a) + (alpha(b) - alpha(a)) * u).roundToInt(),
            (red(a) + (red(b) - red(a)) * u).roundToInt(),
            (green(a) + (green(b) - green(a)) * u).roundToInt(),
            (blue(a) + (blue(b) - blue(a)) * u).roundToInt(),
        )
    }

    fun luminance(c: Int): Float = (0.299f * red(c) + 0.587f * green(c) + 0.114f * blue(c)) / 255f

    /** Returns floatArrayOf(h 0..360, s 0..1, l 0..1). */
    fun toHsl(c: Int): FloatArray {
        val r = red(c) / 255f; val g = green(c) / 255f; val b = blue(c) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val l = (mx + mn) / 2f
        if (mx == mn) return floatArrayOf(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } * 60f
        return floatArrayOf(h, s, l)
    }

    fun fromHsl(h: Float, s: Float, l: Float, a: Int = 255): Int {
        val hh = ((h % 360f) + 360f) % 360f / 360f
        val ss = s.coerceIn(0f, 1f); val ll = l.coerceIn(0f, 1f)
        if (ss == 0f) { val v = (ll * 255).roundToInt(); return argb(a, v, v, v) }
        val q = if (ll < 0.5f) ll * (1 + ss) else ll + ss - ll * ss
        val p = 2 * ll - q
        fun hue(t0: Float): Float {
            var t = t0
            if (t < 0) t += 1f
            if (t > 1) t -= 1f
            return when {
                t < 1f / 6f -> p + (q - p) * 6f * t
                t < 1f / 2f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
        }
        return argb(a, (hue(hh + 1f / 3f) * 255).roundToInt(), (hue(hh) * 255).roundToInt(), (hue(hh - 1f / 3f) * 255).roundToInt())
    }

    /** Rotates hue [h] toward [target] by at most [amount] degrees along the shortest path. */
    fun hueToward(h: Float, target: Float, amount: Float): Float {
        var d = ((target - h + 540f) % 360f) - 180f
        if (abs(d) > amount) d = if (d > 0) amount else -amount
        return h + d
    }

    fun darken(c: Int, f: Float): Int = argb(alpha(c), (red(c) * (1 - f)).roundToInt(), (green(c) * (1 - f)).roundToInt(), (blue(c) * (1 - f)).roundToInt())
    fun lighten(c: Int, f: Float): Int = lerp(c, WHITE or (c and 0xFF000000.toInt()), f)

    /** Alpha-composite [src] over [dst]. */
    fun over(dst: Int, src: Int): Int {
        val sa = alpha(src)
        if (sa == 255) return src
        if (sa == 0) return dst
        val da = alpha(dst)
        val outA = sa + da * (255 - sa) / 255
        if (outA == 0) return 0
        fun ch(s: Int, d: Int) = (s * sa + d * da * (255 - sa) / 255) / outA
        return argb(outA, ch(red(src), red(dst)), ch(green(src), green(dst)), ch(blue(src), blue(dst)))
    }
}

/**
 * A hue-shifted shading ramp derived from one base colour:
 * [0]=outline, [1]=deep shadow, [2]=shadow, [3]=base, [4]=light, [5]=highlight.
 * Shadows drift toward cool/purple hues and highlights toward warm/yellow (classic pixel-art ramping).
 */
class Ramp(val c: IntArray) {
    val outline get() = c[0]
    val deep get() = c[1]
    val shadow get() = c[2]
    val base get() = c[3]
    val light get() = c[4]
    val hi get() = c[5]
    operator fun get(i: Int) = c[i.coerceIn(0, 5)]

    companion object {
        private val cache = HashMap<Int, Ramp>()

        fun of(base: Int): Ramp = synchronized(cache) { cache.getOrPut(base) { build(base) } }

        private fun build(base: Int): Ramp {
            val (h, s, l0) = Colors.toHsl(base).let { Triple(it[0], it[1], it[2]) }
            val l = l0.coerceIn(0.10f, 0.86f)
            val grey = s < 0.08f
            val warm = h < 45f || h > 330f
            val yellow = h in 40f..75f
            val shadowTarget = if (yellow) 10f else if (h in 75f..200f) 210f else 300f
            val deepTarget = if (yellow) 0f else if (h in 75f..200f) 220f else 290f
            val shadowHue = if (grey) 250f else Colors.hueToward(h, shadowTarget, if (warm) 6f else 16f)
            val deepHue = if (grey) 255f else Colors.hueToward(h, deepTarget, if (warm) 14f else 28f)
            val hiHue = if (grey) 50f else Colors.hueToward(h, 55f, 14f)
            val sat = if (grey) 0.10f else s
            val outline = Colors.fromHsl(deepHue, (sat * 0.8f + 0.15f).coerceAtMost(0.75f), (l * 0.26f).coerceIn(0.05f, 0.16f))
            val deep = Colors.fromHsl(deepHue, (sat * (if (warm) 0.85f else 1.0f)).coerceAtMost(1f), l * 0.58f)
            val shadow = Colors.fromHsl(shadowHue, (sat * (if (warm) 0.85f else 1.0f)).coerceAtMost(1f), l * 0.80f)
            val baseC = Colors.fromHsl(h, s, l)
            val light = Colors.fromHsl(if (grey) h else Colors.hueToward(h, 55f, 7f), if (grey) s else s * 0.95f, l + (1f - l) * 0.30f)
            val hi = Colors.fromHsl(hiHue, if (grey) 0.12f else s * 0.75f, l + (1f - l) * 0.62f)
            return Ramp(intArrayOf(outline, deep, shadow, baseC, light, hi))
        }
    }
}
