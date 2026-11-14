package com.agorevski.haymaker.tracking

import com.agorevski.haymaker.motion.FrameQualityChecker
import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.TrackingIssue

/**
 * Minimal app-side positioning checks used only when :motion's FrameQualityChecker is not
 * available yet. Thresholds are deliberately lenient.
 */
class BasicQualityChecker : FrameQualityChecker {
    override fun check(frame: PoseFrame): Set<TrackingIssue> {
        val issues = mutableSetOf<TrackingIssue>()
        if (frame.meanLuma in 0f..45f) issues += TrackingIssue.POOR_LIGHTING
        if (!frame.hasPerson) return issues + TrackingIssue.NO_PERSON
        val lm = frame.landmarks
        fun ok(l: Landmark) = l.visibility > 0.5f && l.x in 0.01f..0.99f && l.y in 0.01f..0.99f
        val i = PoseIndex
        if (!ok(lm[i.NOSE])) issues += TrackingIssue.HEAD_OUT_OF_FRAME
        if (!ok(lm[i.LEFT_ANKLE]) || !ok(lm[i.RIGHT_ANKLE])) issues += TrackingIssue.FEET_OUT_OF_FRAME
        if (!ok(lm[i.LEFT_WRIST]) || !ok(lm[i.RIGHT_WRIST])) issues += TrackingIssue.ARMS_OUT_OF_FRAME
        val shoulderW = kotlin.math.abs(lm[i.LEFT_SHOULDER].x - lm[i.RIGHT_SHOULDER].x)
        val height = lm[i.LEFT_ANKLE].y.coerceAtLeast(lm[i.RIGHT_ANKLE].y) - lm[i.NOSE].y
        if (shoulderW > 0.40f || height > 0.95f) issues += TrackingIssue.TOO_CLOSE
        if (shoulderW < 0.06f || (height in 0f..0.35f)) issues += TrackingIssue.TOO_FAR
        val midX = (lm[i.LEFT_SHOULDER].x + lm[i.RIGHT_SHOULDER].x) / 2f
        if (midX !in 0.25f..0.75f) issues += TrackingIssue.OFF_CENTER
        val avgVis = lm.take(25).map { it.visibility }.average()
        if (avgVis < 0.5) issues += TrackingIssue.LOW_VISIBILITY
        return issues
    }
}

/** Short, actionable instruction text for each issue (used by calibration + diagnostics). */
fun TrackingIssue.instruction(): String = when (this) {
    TrackingIssue.NO_PERSON -> "STEP INTO VIEW - stand 6-10 ft from the phone"
    TrackingIssue.TOO_CLOSE -> "TOO CLOSE - take a step back"
    TrackingIssue.TOO_FAR -> "TOO FAR - step closer"
    TrackingIssue.HEAD_OUT_OF_FRAME -> "HEAD CUT OFF - tilt phone up or step back"
    TrackingIssue.FEET_OUT_OF_FRAME -> "FEET NOT VISIBLE - step back or tilt phone down"
    TrackingIssue.ARMS_OUT_OF_FRAME -> "ARMS OUT OF FRAME - move to the center"
    TrackingIssue.POOR_LIGHTING -> "TOO DARK - add light in front of you"
    TrackingIssue.CAMERA_TOO_HIGH -> "CAMERA TOO HIGH - lower the phone to chest height"
    TrackingIssue.CAMERA_TOO_LOW -> "CAMERA TOO LOW - raise the phone to chest height"
    TrackingIssue.MOTION_BLUR -> "BLURRY - add light or hold still"
    TrackingIssue.LOW_VISIBILITY -> "BODY HARD TO SEE - avoid baggy clothes / clutter"
    TrackingIssue.HIGH_LATENCY -> "TRACKING SLOW - close other apps / try LITE model"
    TrackingIssue.OFF_CENTER -> "OFF CENTER - move to the middle"
}
