package com.agorevski.haymaker.tracking

import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseIndex
import kotlin.math.acos
import kotlin.math.sqrt

/** Pure helpers shared by the tracking pipeline, overlays and diagnostics (unit-testable). */
object PoseMath {

    /** Converts camera-view (un-mirrored) normalized x to the mirror view used by PoseFrame. */
    fun mirrorX(x: Float): Float = 1f - x

    /**
     * Interior angle in degrees at joint [b] formed by a-b-c (2D, image space, aspect corrected by
     * [aspect] = width/height so angles are not distorted by non-square frames). NaN if degenerate.
     */
    fun angle(a: Landmark, b: Landmark, c: Landmark, aspect: Float = 1f): Float {
        val v1x = (a.x - b.x) * aspect; val v1y = a.y - b.y
        val v2x = (c.x - b.x) * aspect; val v2y = c.y - b.y
        val n1 = sqrt(v1x * v1x + v1y * v1y); val n2 = sqrt(v2x * v2x + v2y * v2y)
        if (n1 < 1e-6f || n2 < 1e-6f) return Float.NaN
        val cos = ((v1x * v2x + v1y * v2y) / (n1 * n2)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cos).toDouble()).toFloat()
    }

    /** Key joint angles for diagnostics when the motion engine does not provide them. */
    fun jointAngles(lm: List<Landmark>, aspect: Float): Map<String, Float> {
        if (lm.size < PoseIndex.COUNT) return emptyMap()
        val i = PoseIndex
        return linkedMapOf(
            "lElbowAngle" to angle(lm[i.LEFT_SHOULDER], lm[i.LEFT_ELBOW], lm[i.LEFT_WRIST], aspect),
            "rElbowAngle" to angle(lm[i.RIGHT_SHOULDER], lm[i.RIGHT_ELBOW], lm[i.RIGHT_WRIST], aspect),
            "lShoulderAngle" to angle(lm[i.LEFT_HIP], lm[i.LEFT_SHOULDER], lm[i.LEFT_ELBOW], aspect),
            "rShoulderAngle" to angle(lm[i.RIGHT_HIP], lm[i.RIGHT_SHOULDER], lm[i.RIGHT_ELBOW], aspect),
            "lKneeAngle" to angle(lm[i.LEFT_HIP], lm[i.LEFT_KNEE], lm[i.LEFT_ANKLE], aspect),
            "rKneeAngle" to angle(lm[i.RIGHT_HIP], lm[i.RIGHT_KNEE], lm[i.RIGHT_ANKLE], aspect),
        )
    }

    /**
     * Mean luma (0..255) of an RGBA_8888 buffer, sampling every [step]-th pixel in both axes.
     * [get] reads a byte at an absolute index (so it works with ByteBuffer or ByteArray).
     */
    inline fun meanLumaRgba(width: Int, height: Int, rowStride: Int, step: Int = 16, get: (Int) -> Byte): Float {
        var sum = 0L; var n = 0
        var y = step / 2
        while (y < height) {
            var x = step / 2
            val row = y * rowStride
            while (x < width) {
                val o = row + x * 4
                val r = get(o).toInt() and 0xFF
                val g = get(o + 1).toInt() and 0xFF
                val b = get(o + 2).toInt() and 0xFF
                sum += (r * 77 + g * 150 + b * 29) shr 8
                n++
                x += step
            }
            y += step
        }
        return if (n == 0) -1f else sum.toFloat() / n
    }

    /** One-line summary of core landmark visibility/presence and skeleton geometry (debug logging). */
    fun describeCore(lm: List<Landmark>): String {
        if (lm.size < PoseIndex.COUNT) return "lm=${lm.size}"
        val i = PoseIndex
        fun v(k: Int) = "%.2f/%.2f".format(lm[k].visibility, lm[k].presence)
        val ls = lm[i.LEFT_SHOULDER]; val rs = lm[i.RIGHT_SHOULDER]; val lh = lm[i.LEFT_HIP]; val rh = lm[i.RIGHT_HIP]
        val shW = sqrt((ls.x - rs.x) * (ls.x - rs.x) + (ls.y - rs.y) * (ls.y - rs.y))
        val torso = ((lh.y + rh.y) - (ls.y + rs.y)) / 2f
        val headAbove = (ls.y + rs.y) / 2f - lm[i.NOSE].y
        return "nose=%s lSh=%s rSh=%s lHip=%s rHip=%s lWr=%s rWr=%s shW=%.3f torso=%.3f headAbove=%.3f nose=(%.2f,%.2f)".format(
            v(i.NOSE), v(i.LEFT_SHOULDER), v(i.RIGHT_SHOULDER), v(i.LEFT_HIP), v(i.RIGHT_HIP), v(i.LEFT_WRIST), v(i.RIGHT_WRIST),
            shW, torso, headAbove, lm[i.NOSE].x, lm[i.NOSE].y,
        )
    }
}
