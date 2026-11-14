package com.agorevski.haymaker.motion.engine

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.sqrt

/** Small allocation-free geometry helpers. */
object Geometry {
    fun dist2(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx; val dy = ay - by
        return sqrt(dx * dx + dy * dy)
    }

    fun dist3(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = ax - bx; val dy = ay - by; val dz = az - bz
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun len3(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)

    /** Angle ABC (at vertex B) in degrees, 3D. Returns 180 for degenerate input. */
    fun angleDeg(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
    ): Float {
        val ux = ax - bx; val uy = ay - by; val uz = az - bz
        val vx = cx - bx; val vy = cy - by; val vz = cz - bz
        val lu = len3(ux, uy, uz); val lv = len3(vx, vy, vz)
        if (lu < 1e-6f || lv < 1e-6f) return 180f
        val c = ((ux * vx + uy * vy + uz * vz) / (lu * lv)).coerceIn(-1f, 1f)
        return (acos(c) * 180.0 / PI).toFloat()
    }

    /** 2D angle ABC in degrees. */
    fun angleDeg2(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Float =
        angleDeg(ax, ay, 0f, bx, by, 0f, cx, cy, 0f)

    /** Depth component of a segment of true length [len] whose projected 2D length is [len2d]. */
    fun foreshortenDepth(len: Float, len2d: Float): Float {
        val r = len * len - len2d * len2d
        return if (r > 0f) sqrt(r) else 0f
    }

    /** Exponential smoothing factor for a time constant. */
    fun emaAlpha(dtSec: Float, tauSec: Float): Float =
        if (tauSec <= 0f) 1f else (1f - exp(-dtSec / tauSec)).coerceIn(0f, 1f)

    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)
}

/** One Euro filter (Casiez et al. 2012): low jitter at rest, low lag during fast motion. */
class OneEuroFilter(
    var minCutoffHz: Float,
    var beta: Float,
    var derivativeCutoffHz: Float = 1f,
) {
    private var initialized = false
    private var prev = 0f
    private var prevDeriv = 0f
    private var prevT = 0L

    val value: Float get() = prev
    val isInitialized: Boolean get() = initialized

    fun reset() { initialized = false; prevDeriv = 0f }

    fun filter(x: Float, tNanos: Long): Float {
        if (!initialized) {
            initialized = true; prev = x; prevDeriv = 0f; prevT = tNanos
            return x
        }
        var dt = (tNanos - prevT) / 1e9f
        if (dt <= 0f) dt = 1f / 30f
        prevT = tNanos
        val dx = (x - prev) / dt
        val aD = alpha(dt, derivativeCutoffHz)
        prevDeriv = aD * dx + (1 - aD) * prevDeriv
        val cutoff = minCutoffHz + beta * kotlin.math.abs(prevDeriv)
        val a = alpha(dt, cutoff)
        prev = a * x + (1 - a) * prev
        return prev
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }
}
