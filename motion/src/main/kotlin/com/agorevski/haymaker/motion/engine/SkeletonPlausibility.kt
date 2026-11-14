package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseIndex
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Rejects "phantom" skeletons that MediaPipe occasionally reports in an empty room (e.g. fitted to
 * ceiling lamps or furniture). Real players standing in front of the phone have a recognisable
 * upright core: head above the shoulders, hips below them, plausible proportions and core
 * landmarks inside the frame. Phantoms observed on a Pixel 8 Pro had nose at the shoulder line or
 * image edge, hips with presence 0.1-0.3, torso/shoulder ratios > 5 and jittery geometry.
 *
 * Two levels: [acquire] is strict and gates leaving LOST; [plausibleWhileTracking] is very lenient
 * and only drops a lock that has clearly become nonsense (so ducks, slips and leans never trip it).
 * All distances are measured in image-height units (x is aspect corrected).
 */
class SkeletonPlausibility(private val t: MotionTuning) {
    private var prevShW = -1f
    private var prevNoseX = 0f
    private var prevNoseY = 0f

    /** Last rejection reason (for diagnostics/tests), null when plausible. */
    var reason: String? = null
        private set

    fun reset() { prevShW = -1f; reason = null }

    private val core = intArrayOf(PoseIndex.NOSE, PoseIndex.LEFT_SHOULDER, PoseIndex.RIGHT_SHOULDER, PoseIndex.LEFT_HIP, PoseIndex.RIGHT_HIP)

    /** Strict check used while acquiring a lock. Also checks frame-to-frame stability. */
    fun acquire(lm: List<Landmark>, aspect: Float): Boolean {
        val r = strictReason(lm, aspect)
        reason = r
        if (r != null) { prevShW = -1f; return false }
        val ls = lm[PoseIndex.LEFT_SHOULDER]; val rs = lm[PoseIndex.RIGHT_SHOULDER]; val n = lm[PoseIndex.NOSE]
        val shW = dist(ls, rs, aspect)
        val noseX = n.x * aspect; val noseY = n.y
        var stable = true
        if (prevShW > 0f) {
            val dW = abs(shW - prevShW) / prevShW
            val dN = sqrt((noseX - prevNoseX) * (noseX - prevNoseX) + (noseY - prevNoseY) * (noseY - prevNoseY)) / shW
            if (dW > t.acquireMaxScaleJump || dN > t.acquireMaxHeadJump) { stable = false; reason = "unstable" }
        }
        prevShW = shW; prevNoseX = noseX; prevNoseY = noseY
        return stable
    }

    /** Lenient check while tracked: only grossly impossible skeletons fail. */
    fun plausibleWhileTracking(lm: List<Landmark>, aspect: Float): Boolean {
        if (lm.size < PoseIndex.COUNT) return false
        for (i in core) if (lm[i].presence < t.trackingMinPresence) return false
        val ls = lm[PoseIndex.LEFT_SHOULDER]; val rs = lm[PoseIndex.RIGHT_SHOULDER]
        val shW = dist(ls, rs, aspect)
        if (shW < 1e-3f) return false
        val shMidY = (ls.y + rs.y) / 2f
        val hipMidY = (lm[PoseIndex.LEFT_HIP].y + lm[PoseIndex.RIGHT_HIP].y) / 2f
        val headAbove = (shMidY - lm[PoseIndex.NOSE].y) / shW
        val torso = (hipMidY - shMidY) / shW
        return headAbove >= t.trackingMinHeadAbove && torso >= t.trackingMinTorso && torso <= t.trackingMaxTorso
    }

    private fun strictReason(lm: List<Landmark>, aspect: Float): String? {
        if (lm.size < PoseIndex.COUNT) return "no person"
        for (i in core) {
            val l = lm[i]
            if (l.presence < t.acquireMinPresence) return "core presence"
            // Hips may sit just below the bottom edge when the player stands a bit close; head/shoulders may not.
            val maxY = if (i == PoseIndex.LEFT_HIP || i == PoseIndex.RIGHT_HIP) 1.15f else 1.02f
            if (l.x < -0.02f || l.x > 1.02f || l.y < -0.02f || l.y > maxY) return "core out of frame"
        }
        val ls = lm[PoseIndex.LEFT_SHOULDER]; val rs = lm[PoseIndex.RIGHT_SHOULDER]
        val lh = lm[PoseIndex.LEFT_HIP]; val rh = lm[PoseIndex.RIGHT_HIP]; val n = lm[PoseIndex.NOSE]
        val shW = dist(ls, rs, aspect)
        if (shW < t.acquireMinShoulderWidth) return "too small"
        if (shW > t.acquireMaxShoulderWidth) return "too large"
        val shMidX = (ls.x + rs.x) / 2f * aspect; val shMidY = (ls.y + rs.y) / 2f
        val hipMidY = (lh.y + rh.y) / 2f
        val headAbove = (shMidY - n.y) / shW
        if (headAbove < t.acquireMinHeadAbove) return "head not above shoulders"
        if (headAbove > t.acquireMaxHeadAbove) return "head too far above shoulders"
        if (abs(n.x * aspect - shMidX) / shW > t.acquireMaxHeadOffset) return "head off shoulders"
        val torso = (hipMidY - shMidY) / shW
        if (torso < t.acquireMinTorso || torso > t.acquireMaxTorso) return "torso proportions"
        val hipW = dist(lh, rh, aspect) / shW
        if (hipW > t.acquireMaxHipRatio) return "hip proportions"
        return null
    }

    private fun dist(a: Landmark, b: Landmark, aspect: Float): Float {
        val dx = (a.x - b.x) * aspect; val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }
}
