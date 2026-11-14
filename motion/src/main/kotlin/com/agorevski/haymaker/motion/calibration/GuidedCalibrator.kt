package com.agorevski.haymaker.motion.calibration

import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CalibrationStatus
import com.agorevski.haymaker.motion.CalibrationStep
import com.agorevski.haymaker.motion.Calibrator
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.engine.Geometry
import com.agorevski.haymaker.motion.quality.DefaultFrameQualityChecker
import java.util.EnumSet
import kotlin.math.abs
import kotlin.math.max

/**
 * Guided calibration: POSITIONING -> NEUTRAL_STANCE -> GUARD -> ARM_REACH -> DUCK_DEPTH -> COMPLETE.
 *
 * Lengths in the resulting profile are in image-height units (x is aspect-corrected by
 * width/height); positions are normalized image coordinates. Only these few numbers are stored —
 * never images.
 */
class GuidedCalibrator(
    private val checker: DefaultFrameQualityChecker = DefaultFrameQualityChecker(),
    val positioningHoldMs: Float = 1000f,
    val neutralHoldMs: Float = 2000f,
    val guardHoldMs: Float = 1000f,
    val reachHoldMs: Float = 700f,
    /** Steps (after positioning) that can't be completed within this time fall back to defaults. */
    val stepTimeoutMs: Float = 15000f,
    val duckTimeoutMs: Float = 10000f,
) : Calibrator {

    private var step = CalibrationStep.POSITIONING
    private var stepStart = -1L
    private var holdStart = -1L
    private var lastT = -1L
    private var prevShX = 0f; private var prevShY = 0f; private var prevLwX = 0f; private var prevLwY = 0f
    private var prevRwX = 0f; private var prevRwY = 0f
    private var motion = 0f
    private var sShX = 0f; private var sShY = 0f; private var sLwX = 0f; private var sLwY = 0f
    private var sRwX = 0f; private var sRwY = 0f
    private var hasPrev = false

    // accumulators
    private var n = 0
    private var sumSw = 0f; private var sumHipW = 0f; private var sumTorso = 0f; private var sumNoseY = 0f
    private var sumShX = 0f; private var sumShY = 0f; private var sumHipX = 0f; private var sumHipY = 0f
    private var sumBody = 0f; private var sumWristY = 0f
    private var gN = 0; private var sumGuardY = 0f
    private var maxLeftArm = 0f; private var maxRightArm = 0f
    private var reachLeft = 0f; private var reachRight = 0f
    private var maxDrop = 0f

    private var profile = CalibrationProfile()

    override fun reset() {
        step = CalibrationStep.POSITIONING
        stepStart = -1L; holdStart = -1L; lastT = -1L; hasPrev = false; motion = 0f
        clearNeutral(); gN = 0; sumGuardY = 0f; maxLeftArm = 0f; maxRightArm = 0f
        reachLeft = 0f; reachRight = 0f; maxDrop = 0f
        profile = CalibrationProfile()
    }

    private fun clearNeutral() {
        n = 0; sumSw = 0f; sumHipW = 0f; sumTorso = 0f; sumNoseY = 0f; sumShX = 0f; sumShY = 0f
        sumHipX = 0f; sumHipY = 0f; sumBody = 0f; sumWristY = 0f
    }

    override fun result(): CalibrationProfile = profile

    override fun feed(frame: PoseFrame): CalibrationStatus {
        val t = frame.timestampNanos
        if (stepStart < 0) stepStart = t
        val dt = if (lastT < 0 || t <= lastT) 1f / 30f else (t - lastT) / 1e9f
        lastT = t
        val issues = checker.check(frame)
        if (step == CalibrationStep.COMPLETE) return status(t, issues, 1f)
        if (!frame.hasPerson) { holdStart = -1L; hasPrev = false; return status(t, issues, 0f) }

        val l = frame.landmarks
        val aspect = if (frame.imageWidth > 0 && frame.imageHeight > 0) frame.imageWidth.toFloat() / frame.imageHeight else 1f
        fun X(i: Int) = l[i].x * aspect
        fun Y(i: Int) = l[i].y
        val shX = (X(PoseIndex.LEFT_SHOULDER) + X(PoseIndex.RIGHT_SHOULDER)) / 2
        val shY = (Y(PoseIndex.LEFT_SHOULDER) + Y(PoseIndex.RIGHT_SHOULDER)) / 2
        val hipX = (X(PoseIndex.LEFT_HIP) + X(PoseIndex.RIGHT_HIP)) / 2
        val hipY = (Y(PoseIndex.LEFT_HIP) + Y(PoseIndex.RIGHT_HIP)) / 2
        val sw = Geometry.dist2(X(PoseIndex.LEFT_SHOULDER), Y(PoseIndex.LEFT_SHOULDER), X(PoseIndex.RIGHT_SHOULDER), Y(PoseIndex.RIGHT_SHOULDER)).coerceAtLeast(1e-3f)
        val hipW = Geometry.dist2(X(PoseIndex.LEFT_HIP), Y(PoseIndex.LEFT_HIP), X(PoseIndex.RIGHT_HIP), Y(PoseIndex.RIGHT_HIP))
        val torso = Geometry.dist2(shX, shY, hipX, hipY)
        val noseX = X(PoseIndex.NOSE); val noseY = Y(PoseIndex.NOSE)
        val lwX = X(PoseIndex.LEFT_WRIST); val lwY = Y(PoseIndex.LEFT_WRIST)
        val rwX = X(PoseIndex.RIGHT_WRIST); val rwY = Y(PoseIndex.RIGHT_WRIST)
        fun armLen(s: Int, e: Int, w: Int) = Geometry.dist2(X(s), Y(s), X(e), Y(e)) + Geometry.dist2(X(e), Y(e), X(w), Y(w))
        val leftArm = armLen(PoseIndex.LEFT_SHOULDER, PoseIndex.LEFT_ELBOW, PoseIndex.LEFT_WRIST)
        val rightArm = armLen(PoseIndex.RIGHT_SHOULDER, PoseIndex.RIGHT_ELBOW, PoseIndex.RIGHT_WRIST)

        // motion energy (body + wrists) in shoulder widths per second, from lightly smoothed positions
        if (hasPrev) {
            val a = Geometry.emaAlpha(dt, 0.12f)
            sShX += (shX - sShX) * a; sShY += (shY - sShY) * a
            sLwX += (lwX - sLwX) * a; sLwY += (lwY - sLwY) * a; sRwX += (rwX - sRwX) * a; sRwY += (rwY - sRwY) * a
        } else {
            sShX = shX; sShY = shY; sLwX = lwX; sLwY = lwY; sRwX = rwX; sRwY = rwY
        }
        if (hasPrev) {
            val m = (Geometry.dist2(sShX, sShY, prevShX, prevShY) * 2f +
                Geometry.dist2(sLwX, sLwY, prevLwX, prevLwY) * 0.5f + Geometry.dist2(sRwX, sRwY, prevRwX, prevRwY) * 0.5f) / sw / dt
            motion += (m - motion) * Geometry.emaAlpha(dt, 0.25f)
        }
        prevShX = sShX; prevShY = sShY; prevLwX = sLwX; prevLwY = sLwY; prevRwX = sRwX; prevRwY = sRwY; hasPrev = true
        val stable = motion < 1.2f
        val blocking = issues.any { it in BLOCKING }
        val elapsedStep = (t - stepStart) / 1e6f
        var frac = 0f

        when (step) {
            CalibrationStep.POSITIONING -> {
                if (!blocking && stable) {
                    if (holdStart < 0) holdStart = t
                    frac = held(t) / positioningHoldMs
                    if (frac >= 1f) advance(CalibrationStep.NEUTRAL_STANCE, t)
                } else holdStart = -1L
            }
            CalibrationStep.NEUTRAL_STANCE -> {
                val handsLow = lwY > noseY && rwY > noseY
                if (!blocking && stable && handsLow) {
                    if (holdStart < 0) { holdStart = t; clearNeutral() }
                    n++
                    sumSw += sw; sumHipW += hipW; sumTorso += torso; sumNoseY += noseY
                    sumShX += shX / aspect; sumShY += shY; sumHipX += hipX / aspect; sumHipY += hipY
                    val feet = TrackingIssue.FEET_OUT_OF_FRAME !in issues
                    val ankleY = (Y(PoseIndex.LEFT_ANKLE) + Y(PoseIndex.RIGHT_ANKLE)) / 2
                    sumBody += if (feet) ankleY - noseY else (hipY - noseY) * 2.2f
                    sumWristY += (lwY + rwY) / 2
                    maxLeftArm = max(maxLeftArm, leftArm); maxRightArm = max(maxRightArm, rightArm)
                    frac = held(t) / neutralHoldMs
                    if (frac >= 1f) {
                        val k = 1f / n
                        profile = profile.copy(
                            shoulderWidth = sumSw * k, hipWidth = sumHipW * k, torsoLength = sumTorso * k,
                            neutralNoseY = sumNoseY * k, neutralShoulderMidX = sumShX * k, neutralShoulderMidY = sumShY * k,
                            neutralHipMidX = sumHipX * k, neutralHipMidY = sumHipY * k, bodyHeight = sumBody * k,
                            neutralWristY = sumWristY * k, guardWristY = sumNoseY * k + 0.1f * sumSw * k,
                            leftArmLength = max(maxLeftArm, 1.4f * sumSw * k), rightArmLength = max(maxRightArm, 1.4f * sumSw * k),
                        )
                        advance(CalibrationStep.GUARD, t)
                    }
                } else holdStart = -1L
            }
            CalibrationStep.GUARD -> {
                val s = profile.shoulderWidth
                val up = lwY <= noseY + 0.3f * s && rwY <= noseY + 0.3f * s &&
                    abs(lwX - noseX) < 1.0f * s && abs(rwX - noseX) < 1.0f * s
                if (!blocking && stable && up) {
                    if (holdStart < 0) { holdStart = t; gN = 0; sumGuardY = 0f }
                    gN++; sumGuardY += (lwY + rwY) / 2
                    frac = held(t) / guardHoldMs
                    if (frac >= 1f) {
                        profile = profile.copy(guardWristY = sumGuardY / gN)
                        advance(CalibrationStep.ARM_REACH, t)
                    }
                } else holdStart = -1L
                if (step == CalibrationStep.GUARD && elapsedStep > stepTimeoutMs) advance(CalibrationStep.ARM_REACH, t)
            }
            CalibrationStep.ARM_REACH -> {
                val s = profile.shoulderWidth
                reachLeft = max(reachLeft, leftArm); reachRight = max(reachRight, rightArm)
                val lOut = Geometry.dist2(lwX, lwY, X(PoseIndex.LEFT_SHOULDER), Y(PoseIndex.LEFT_SHOULDER)) >= 1.2f * s
                val rOut = Geometry.dist2(rwX, rwY, X(PoseIndex.RIGHT_SHOULDER), Y(PoseIndex.RIGHT_SHOULDER)) >= 1.2f * s
                val noPerson = TrackingIssue.NO_PERSON in issues
                if (!noPerson && lOut && rOut && motion < 2f) {
                    if (holdStart < 0) holdStart = t
                    frac = held(t) / reachHoldMs
                    if (frac >= 1f) {
                        profile = profile.copy(
                            leftArmLength = max(profile.leftArmLength, reachLeft),
                            rightArmLength = max(profile.rightArmLength, reachRight),
                        )
                        advance(CalibrationStep.DUCK_DEPTH, t)
                    }
                } else holdStart = -1L
                if (step == CalibrationStep.ARM_REACH && elapsedStep > stepTimeoutMs) advance(CalibrationStep.DUCK_DEPTH, t)
            }
            CalibrationStep.DUCK_DEPTH -> {
                val drop = (noseY - profile.neutralNoseY) / profile.torsoLength.coerceAtLeast(1e-3f)
                if (drop > maxDrop) maxDrop = drop
                frac = (maxDrop / 0.5f).coerceIn(0f, 0.9f)
                if (maxDrop >= 0.3f && drop < 0.12f) {
                    profile = profile.copy(duckDepth = maxDrop)
                    frac = 1f
                    advance(CalibrationStep.COMPLETE, t)
                } else if (elapsedStep > duckTimeoutMs) {
                    advance(CalibrationStep.COMPLETE, t)
                }
            }
            CalibrationStep.COMPLETE -> {}
        }
        if (step == CalibrationStep.COMPLETE) profile = profile.copy(calibrated = true)
        return status(t, issues, frac.coerceIn(0f, 1f))
    }

    private fun held(t: Long): Float = if (holdStart < 0) 0f else (t - holdStart) / 1e6f

    private fun advance(next: CalibrationStep, t: Long) {
        step = next; stepStart = t; holdStart = -1L
    }

    private fun status(t: Long, issues: Set<TrackingIssue>, stepFrac: Float): CalibrationStatus {
        val idx = ORDER.indexOf(step)
        var base = 0f
        for (i in 0 until idx) base += WEIGHTS[i]
        val progress = if (step == CalibrationStep.COMPLETE) 1f else (base + WEIGHTS[idx] * stepFrac).coerceIn(0f, 1f)
        return CalibrationStatus(step, progress, instruction(issues), EnumSet.noneOf(TrackingIssue::class.java).apply { addAll(issues) },
            step == CalibrationStep.COMPLETE)
    }

    private fun instruction(issues: Set<TrackingIssue>): String {
        if (step == CalibrationStep.COMPLETE) return "Calibration complete! You're ready to fight."
        val ignoreArms = step == CalibrationStep.ARM_REACH
        val problem = when {
            TrackingIssue.NO_PERSON in issues -> "Step into view of the camera, about 6-10 feet (2-3 m) away."
            TrackingIssue.TOO_CLOSE in issues -> "Step back from the phone until your head and hips are both visible."
            TrackingIssue.TOO_FAR in issues -> "Move a little closer to the phone."
            TrackingIssue.HEAD_OUT_OF_FRAME in issues -> "Your head is out of frame: tilt the phone up or step back."
            TrackingIssue.OFF_CENTER in issues -> "Move sideways so you're in the centre of the screen."
            TrackingIssue.ARMS_OUT_OF_FRAME in issues && !ignoreArms -> "Keep both arms inside the frame."
            TrackingIssue.LOW_VISIBILITY in issues -> "Body not clearly visible: improve lighting or remove obstructions."
            else -> null
        }
        if (problem != null && step != CalibrationStep.DUCK_DEPTH) return problem
        val tip = when {
            TrackingIssue.POOR_LIGHTING in issues -> " (Tip: turn on more lights.)"
            TrackingIssue.CAMERA_TOO_HIGH in issues -> " (Tip: lower the phone to about chest height.)"
            TrackingIssue.CAMERA_TOO_LOW in issues -> " (Tip: raise the phone to about chest height.)"
            else -> ""
        }
        val main = when (step) {
            CalibrationStep.POSITIONING -> "Stand facing the phone with your whole upper body and hips visible. Hold still."
            CalibrationStep.NEUTRAL_STANCE -> "Take your normal fighting stance, fists by your chin, and hold still."
            CalibrationStep.GUARD -> "Raise your gloves to cover your face (high guard) and hold."
            CalibrationStep.ARM_REACH -> "Stretch both arms straight out to your sides and hold."
            CalibrationStep.DUCK_DEPTH -> "Duck down quickly as if avoiding a punch, then stand back up."
            CalibrationStep.COMPLETE -> ""
        }
        return main + tip
    }

    private companion object {
        val BLOCKING = EnumSet.of(
            TrackingIssue.NO_PERSON, TrackingIssue.TOO_CLOSE, TrackingIssue.TOO_FAR, TrackingIssue.HEAD_OUT_OF_FRAME,
            TrackingIssue.ARMS_OUT_OF_FRAME, TrackingIssue.LOW_VISIBILITY, TrackingIssue.OFF_CENTER,
        )
        val ORDER = listOf(
            CalibrationStep.POSITIONING, CalibrationStep.NEUTRAL_STANCE, CalibrationStep.GUARD,
            CalibrationStep.ARM_REACH, CalibrationStep.DUCK_DEPTH, CalibrationStep.COMPLETE,
        )
        val WEIGHTS = floatArrayOf(0.15f, 0.3f, 0.2f, 0.2f, 0.15f, 0f)
    }
}
