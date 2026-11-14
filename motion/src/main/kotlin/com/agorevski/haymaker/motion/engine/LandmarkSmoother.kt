package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseIndex

/**
 * Per-landmark One Euro smoothing in aspect-corrected image units (x and z multiplied by
 * width/height so all axes share the "image height" unit). Low-visibility landmarks hold their
 * last filtered position instead of chasing extrapolated garbage.
 */
class LandmarkSmoother(private val tuning: MotionTuning) {
    private val n = PoseIndex.COUNT
    private val fx = Array(n) { OneEuroFilter(tuning.xyMinCutoffHz, tuning.xyBeta, tuning.derivativeCutoffHz) }
    private val fy = Array(n) { OneEuroFilter(tuning.xyMinCutoffHz, tuning.xyBeta, tuning.derivativeCutoffHz) }
    private val fz = Array(n) { OneEuroFilter(tuning.zMinCutoffHz, tuning.zBeta, tuning.derivativeCutoffHz) }

    val x = FloatArray(n)
    val y = FloatArray(n)
    val z = FloatArray(n)
    val vis = FloatArray(n)
    var aspect = 1f
        private set

    fun reset() {
        for (i in 0 until n) { fx[i].reset(); fy[i].reset(); fz[i].reset(); vis[i] = 0f }
    }

    /** [scale] = current shoulder width in height units, used to make beta scale-invariant. */
    fun update(landmarks: List<Landmark>, tNanos: Long, aspect: Float, scale: Float) {
        this.aspect = aspect
        val s = scale.coerceAtLeast(0.02f)
        val bxy = tuning.xyBeta / s
        val bz = tuning.zBeta / s
        for (i in 0 until n) {
            val l = landmarks[i]
            val v = minOf(l.visibility, l.presence)
            fx[i].beta = bxy; fy[i].beta = bxy; fz[i].beta = bz
            if (v >= tuning.holdVisibility || !fx[i].isInitialized) {
                x[i] = fx[i].filter(l.x * aspect, tNanos)
                y[i] = fy[i].filter(l.y, tNanos)
                z[i] = fz[i].filter(l.z * aspect, tNanos)
            }
            vis[i] = if (vis[i] == 0f) v else 0.5f * vis[i] + 0.5f * v
        }
    }

    fun toLandmarks(): List<Landmark> {
        val inv = 1f / aspect
        return List(n) { i -> Landmark(x[i] * inv, y[i], z[i] * inv, vis[i], vis[i]) }
    }
}
