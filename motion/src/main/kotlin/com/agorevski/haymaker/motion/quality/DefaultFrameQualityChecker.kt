package com.agorevski.haymaker.motion.quality

import com.agorevski.haymaker.motion.FrameQualityChecker
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.TrackingIssue
import java.util.EnumSet
import kotlin.math.abs

/**
 * Stateless per-frame positioning/quality heuristics. Vertical measures use image-height units;
 * horizontal ones are aspect corrected where they are compared with vertical lengths.
 *
 * FEET_OUT_OF_FRAME, POOR_LIGHTING, CAMERA_TOO_HIGH/LOW and OFF_CENTER are advisory warnings; the
 * engine only declares tracking LOST from missing core (head/shoulder/hip) landmarks.
 */
class DefaultFrameQualityChecker(
    val minVisibility: Float = 0.5f,
    /** Estimated nose-to-ankle height (fraction of frame height) above which the player is too close. */
    val maxBodyHeight: Float = 0.92f,
    val minBodyHeight: Float = 0.28f,
    val maxShoulderWidth: Float = 0.30f,
    val centerTolerance: Float = 0.25f,
    val minLuma: Float = 40f,
    val maxInferenceMs: Float = 100f,
    val lowVisibilityMean: Float = 0.6f,
) : FrameQualityChecker {

    override fun check(frame: PoseFrame): Set<TrackingIssue> {
        val issues = EnumSet.noneOf(TrackingIssue::class.java)
        if (frame.meanLuma in 0f..<minLuma) issues += TrackingIssue.POOR_LIGHTING
        if (frame.inferenceMs > maxInferenceMs) issues += TrackingIssue.HIGH_LATENCY
        if (!frame.hasPerson) { issues += TrackingIssue.NO_PERSON; return issues }
        val l = frame.landmarks
        val aspect = if (frame.imageWidth > 0 && frame.imageHeight > 0) frame.imageWidth.toFloat() / frame.imageHeight else 1f
        fun vis(i: Int) = minOf(l[i].visibility, l[i].presence)
        fun inside(i: Int) = l[i].x in 0f..1f && l[i].y in 0f..1f
        fun ok(i: Int) = vis(i) >= minVisibility && inside(i)

        val ls = l[PoseIndex.LEFT_SHOULDER]; val rs = l[PoseIndex.RIGHT_SHOULDER]
        val lh = l[PoseIndex.LEFT_HIP]; val rh = l[PoseIndex.RIGHT_HIP]
        val nose = l[PoseIndex.NOSE]
        val shouldersOk = ok(PoseIndex.LEFT_SHOULDER) && ok(PoseIndex.RIGHT_SHOULDER)
        fun seen(i: Int) = vis(i) >= 0.2f && inside(i)
        if (!seen(PoseIndex.LEFT_SHOULDER) && !seen(PoseIndex.RIGHT_SHOULDER) && !seen(PoseIndex.NOSE) &&
            !seen(PoseIndex.LEFT_HIP) && !seen(PoseIndex.RIGHT_HIP)) {
            issues += TrackingIssue.NO_PERSON; return issues
        }
        val shMidX = (ls.x + rs.x) / 2; val shMidY = (ls.y + rs.y) / 2
        val hipMidY = (lh.y + rh.y) / 2
        val shoulderW = abs(ls.x - rs.x) * aspect
        val torso = abs(hipMidY - shMidY)

        // head: nose visible and top of head (≈ nose - 0.45 S) inside the frame
        if (!ok(PoseIndex.NOSE) || nose.y - 0.45f * shoulderW < 0f) issues += TrackingIssue.HEAD_OUT_OF_FRAME

        val feetVisible = ok(PoseIndex.LEFT_ANKLE) && ok(PoseIndex.RIGHT_ANKLE)
        if (!feetVisible) issues += TrackingIssue.FEET_OUT_OF_FRAME

        if (ARM_IDX.any { !inside(it) || vis(it) < 0.3f }) issues += TrackingIssue.ARMS_OUT_OF_FRAME

        val ankleY = (l[PoseIndex.LEFT_ANKLE].y + l[PoseIndex.RIGHT_ANKLE].y) / 2
        val hipsOk = ok(PoseIndex.LEFT_HIP) && ok(PoseIndex.RIGHT_HIP)
        val bodyHeight = when {
            feetVisible -> ankleY - nose.y
            hipsOk -> (hipMidY - nose.y) * 2.2f
            else -> torso * 3.3f
        }
        if (bodyHeight > maxBodyHeight || shoulderW > maxShoulderWidth || (!hipsOk && shouldersOk)) issues += TrackingIssue.TOO_CLOSE
        else if (bodyHeight < minBodyHeight) issues += TrackingIssue.TOO_FAR

        if (abs(shMidX - 0.5f) > centerTolerance) issues += TrackingIssue.OFF_CENTER

        // Camera pitch heuristics: perspective changes the legs/torso ratio and vertical placement.
        if (feetVisible && hipsOk && torso > 1e-3f) {
            val legRatio = (ankleY - hipMidY) / torso
            if (legRatio < 1.2f) issues += TrackingIssue.CAMERA_TOO_HIGH
            else if (legRatio > 2.5f) issues += TrackingIssue.CAMERA_TOO_LOW
        } else if (shMidY > 0.62f) {
            issues += TrackingIssue.CAMERA_TOO_HIGH
        }

        var sum = 0f
        for (i in CORE_IDX) sum += vis(i)
        if (sum / CORE_IDX.size < lowVisibilityMean) issues += TrackingIssue.LOW_VISIBILITY
        return issues
    }

    private companion object {
        val ARM_IDX = intArrayOf(PoseIndex.LEFT_ELBOW, PoseIndex.RIGHT_ELBOW, PoseIndex.LEFT_WRIST, PoseIndex.RIGHT_WRIST)
        val CORE_IDX = intArrayOf(
            PoseIndex.NOSE, PoseIndex.LEFT_SHOULDER, PoseIndex.RIGHT_SHOULDER, PoseIndex.LEFT_ELBOW,
            PoseIndex.RIGHT_ELBOW, PoseIndex.LEFT_WRIST, PoseIndex.RIGHT_WRIST, PoseIndex.LEFT_HIP, PoseIndex.RIGHT_HIP,
        )
    }
}
