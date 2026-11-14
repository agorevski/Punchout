package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import kotlin.math.abs
import kotlin.math.max

/**
 * Geometry of one candidate punch, captured at peak. Distances in shoulder widths (S).
 * Axes are body-relative: forward = toward the camera, up = against gravity in image,
 * inward = toward the body's centre line (from this arm's side).
 */
data class PunchFeatures(
    val hand: Hand,
    val forward: Float,
    val up: Float,
    val inward: Float,
    /** Elbow angle at peak, degrees (180 = straight). */
    val elbowAngle: Float,
    /** Elbow y minus own shoulder y at peak (S, positive = elbow below shoulder). */
    val elbowRelY: Float,
    /** Elbow y minus wrist y at peak (S, positive = elbow below wrist). */
    val elbowBelowWrist: Float,
    /** Wrist y minus shoulder-mid y at peak (S, positive = below shoulder line). */
    val wristY: Float,
    /** Torso length in S. */
    val torso: Float,
    val peakSpeed: Float,
    /** Shoulder-to-wrist distance at peak / arm length. */
    val reach: Float,
    /** Shoulder-to-wrist distance at motion start / arm length. */
    val startReach: Float,
    /** Shoulder-line rotation during the punch, deg, positive = punching shoulder moved forward. */
    val rotationDeg: Float,
    /** true = lead hand, false = rear hand, null = stance unknown (square). */
    val isLead: Boolean?,
    val otherHandGuarding: Boolean,
    val durationMs: Float,
    val visibility: Float,
)

data class PunchClassification(val type: PunchType, val target: PunchTarget, val margin: Float, val fallback: Boolean)

/** Deterministic rule-based punch classifier (see README "Punch classification"). */
object PunchClassifier {
    fun classify(f: PunchFeatures, t: MotionTuning, sensitivity: Float = 1f): PunchClassification? {
        val s = sensitivity.coerceIn(0.5f, 2f)
        val fwd = f.forward; val up = f.up; val inn = f.inward
        var fallback = false
        var dominant: Float
        var second: Float
        var kind: Int // 0 straight, 1 hook, 2 uppercut
        val isUpper = up >= t.uppercutMinUp * s && up >= 0.8f * abs(inn) && up >= 0.75f * fwd &&
            f.elbowAngle <= 145f && f.elbowBelowWrist > -0.15f && f.wristY < 0.25f && fwd > -0.2f && f.startReach < 0.75f
        val isHook = inn >= t.hookMinInward * s && inn >= 0.7f * fwd && abs(up) <= max(0.55f, inn) &&
            f.elbowAngle in 40f..145f && f.elbowRelY <= 0.6f
        val extended = f.reach >= t.straightMinReach || f.elbowAngle >= 115f
        val isStraight = fwd >= t.straightMinForward * s && fwd >= 0.6f * inn && extended
        // Body shot: mostly downward-forward drive that ends extended, low on the torso.
        val isBodyDrive = -up >= t.bodyMinDrop * s && fwd >= 0.15f * s && extended &&
            f.wristY >= t.bodyTargetTorsoFraction * f.torso && inn < -up
        when {
            isUpper -> { kind = 2; dominant = up; second = max(fwd, abs(inn)) }
            isHook -> { kind = 1; dominant = inn; second = max(fwd, abs(up)) }
            isStraight -> { kind = 0; dominant = fwd; second = max(inn, max(up, 0f)) }
            isBodyDrive -> { kind = 0; dominant = -up; second = max(inn, 0f) }
            else -> {
                val best = max(fwd, max(up, inn))
                if (best < t.fallbackMinDisplacement * s || f.peakSpeed < t.fallbackMinPeakSpeed * s) return null
                fallback = true
                kind = when (best) { fwd -> 0; inn -> 1; else -> 2 }
                if (kind == 2 && f.wristY > 0.3f) return null // arm swinging up from low but ending low: not a punch
                dominant = best
                second = when (kind) { 0 -> max(inn, up); 1 -> max(fwd, up); else -> max(fwd, inn) }
            }
        }
        var type = when (kind) {
            2 -> PunchType.UPPERCUT
            1 -> PunchType.HOOK
            else -> when (f.isLead) {
                true -> PunchType.JAB
                false -> PunchType.CROSS
                null -> if (f.rotationDeg >= t.crossRotationDeg) PunchType.CROSS else PunchType.JAB
            }
        }
        if (type != PunchType.UPPERCUT && f.wristY >= t.bodyTargetTorsoFraction * f.torso) type = PunchType.BODY
        val target = if (type == PunchType.BODY) PunchTarget.BODY else PunchTarget.HEAD
        val m = if (dominant <= 0f) 0.3f else ((dominant - max(second, 0f)) / dominant + 0.35f).coerceIn(0.3f, 1f)
        return PunchClassification(type, target, if (fallback) m * 0.6f else m, fallback)
    }

    /** Technique proxy in [0.2, 1]: rewards form but never blocks recognition. */
    fun technique(f: PunchFeatures, type: PunchType): Float {
        val guard = if (f.otherHandGuarding) 1f else 0.4f
        val score = when (type) {
            PunchType.JAB -> 0.6f * Geometry.clamp01((f.elbowAngle - 110f) / 55f) + 0.4f * guard
            PunchType.CROSS -> 0.45f * Geometry.clamp01((f.elbowAngle - 110f) / 55f) +
                0.3f * Geometry.clamp01(f.rotationDeg / 20f) + 0.25f * guard
            PunchType.HOOK -> 0.45f * Geometry.clamp01(1f - abs(f.elbowAngle - 95f) / 50f) +
                0.3f * Geometry.clamp01(1f - f.elbowRelY / 0.6f) + 0.25f * guard
            PunchType.UPPERCUT -> {
                val total = Geometry.len3(f.forward, f.up, f.inward).coerceAtLeast(1e-3f)
                0.4f * Geometry.clamp01(1f - abs(f.elbowAngle - 90f) / 55f) +
                    0.35f * Geometry.clamp01(f.up / total) + 0.25f * guard
            }
            PunchType.BODY -> 0.5f * Geometry.clamp01((f.reach - 0.5f) / 0.4f) + 0.25f * guard +
                0.25f * Geometry.clamp01(f.rotationDeg / 15f + 0.3f)
        }
        return score.coerceIn(0.2f, 1f)
    }
}
