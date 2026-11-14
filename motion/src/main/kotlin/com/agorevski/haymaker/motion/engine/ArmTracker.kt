package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PoseIndex
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Per-arm kinematics + punch phase state machine (IDLE -> ACTIVE -> peak -> RECOVERY -> IDLE).
 * A punch is only re-armed after the wrist retracted, so a held extended arm can't count twice.
 *
 * Wrist position is body-relative: x/y relative to the shoulder midpoint, depth relative to the
 * arm's own shoulder (fusion of MediaPipe z and 2D forearm/upper-arm foreshortening), all in S.
 */
class ArmTracker(val hand: Hand, private val t: MotionTuning) {
    enum class Phase { IDLE, ACTIVE, RECOVERY }

    private val iSh = if (hand == Hand.LEFT) PoseIndex.LEFT_SHOULDER else PoseIndex.RIGHT_SHOULDER
    private val iEl = if (hand == Hand.LEFT) PoseIndex.LEFT_ELBOW else PoseIndex.RIGHT_ELBOW
    private val iWr = if (hand == Hand.LEFT) PoseIndex.LEFT_WRIST else PoseIndex.RIGHT_WRIST

    var phase = Phase.IDLE
        private set

    // ---- live kinematics (valid when [valid]) ----
    var valid = false
        private set
    var x = 0f; private set
    var y = 0f; private set
    var d = 0f; private set
    var speed = 0f; private set
    var vx = 0f; private set
    var vy = 0f; private set
    var vd = 0f; private set
    var elbowAngle = 180f; private set
    var elbowRelY = 0f; private set
    var elbowY = 0f; private set
    var reach = 0f; private set
    var visibility = 0f; private set
    /** +1 when the body centre lies at larger image x than this shoulder. */
    var inwardSign = 1f; private set

    /** Running estimates of the true segment lengths, in S. */
    var upperLen = 0.82f; private set
    var foreLen = 0.76f; private set

    private val depthFilter = OneEuroFilter(2.5f, 2.0f, 4f)
    private var h1x = 0f; private var h1y = 0f; private var h1d = 0f; private var h1t = 0L
    private var h2x = 0f; private var h2y = 0f; private var h2d = 0f; private var h2t = 0L
    private var hist = 0
    private var warm = 0

    // ---- active punch ----
    private var startT = 0L
    private var sx0 = 0f; private var sy0 = 0f; private var sd0 = 0f
    private var startYaw = 0f
    private var maxSpeed = 0f
    private var peakDist = 0f
    private var px = 0f; private var py = 0f; private var pd = 0f; private var pT = 0L
    private var pElbow = 180f; private var pElbowRelY = 0f; private var pElbowBelowWrist = 0f; private var pReach = 0f
    private var maxRot = 0f
    private var startReach = 0f
    private var lastYawBase = 0f
    private var lastInGuard = false
    private var minToRest = Float.MAX_VALUE
    /** Typical resting (guard) wrist position, learned while the arm is idle and still. */
    private var restX = 0f; private var restY = 0f; private var restD = 0f; private var restInit = false
    private var rx = 0f; private var ry = 0f; private var rd = 0f; private var rT = 0L
    private var punchDisp = 0f
    private var recoverT = 0L

    /** True if this motion started while a guard posture was held (guard release, not a punch). */
    var startedFromGuard = false; private set
    var peakNanos = 0L; private set
    var startNanos = 0L; private set

    fun setSegmentPrior(upper: Float, fore: Float) {
        upperLen = max(upperLen, upper); foreLen = max(foreLen, fore)
    }

    fun resetSegments(upper: Float, fore: Float) { upperLen = upper; foreLen = fore }

    /** Forget motion history (occlusion, tracking gap). The arm must warm up before triggering again. */
    fun invalidate() {
        phase = Phase.IDLE
        valid = false
        hist = 0
        warm = t.warmupFrames
        needCalm = false
        depthFilter.reset()
        speed = 0f; vx = 0f; vy = 0f; vd = 0f
    }

    /**
     * Measure kinematics from smoothed aspect-corrected landmarks. Returns false if the limb is not
     * reliably visible (caller must then [invalidate]).
     */
    fun measure(
        lx: FloatArray, ly: FloatArray, lz: FloatArray, lv: FloatArray,
        tNanos: Long, s: Float, shMidX: Float, shMidY: Float,
    ): Boolean {
        visibility = minOf(lv[iSh], minOf(lv[iEl], lv[iWr]))
        if (visibility < t.minVisibility) { if (valid || phase != Phase.IDLE) invalidate(); return false }
        val sx = lx[iSh]; val sy = ly[iSh]; val sz = lz[iSh]
        val ex = lx[iEl]; val ey = ly[iEl]; val ez = lz[iEl]
        val wx = lx[iWr]; val wy = ly[iWr]; val wz = lz[iWr]
        val inv = 1f / s
        inwardSign = if (shMidX >= sx) 1f else -1f

        val up2 = Geometry.dist2(sx, sy, ex, ey) * inv
        val fo2 = Geometry.dist2(ex, ey, wx, wy) * inv
        // segment length estimates creep up towards observed maxima, slowly decay otherwise
        if (up2 > upperLen) upperLen += (up2 - upperLen) * 0.3f else upperLen -= upperLen * 0.0002f
        if (fo2 > foreLen) foreLen += (fo2 - foreLen) * 0.3f else foreLen -= foreLen * 0.0002f

        val w = t.depthWeightMediaPipe
        val mpU = (sz - ez) * inv
        val mpF = (ez - wz) * inv
        var fsU = Geometry.foreshortenDepth(upperLen, up2)
        var fsF = Geometry.foreshortenDepth(foreLen, fo2)
        if (mpU < -0.15f) fsU = -fsU
        if (mpF < -0.15f) fsF = -fsF
        val dE = w * mpU + (1 - w) * fsU
        val dF = w * mpF + (1 - w) * fsF
        val dRaw = dE + dF
        d = depthFilter.filter(dRaw, tNanos)
        x = (wx - shMidX) * inv
        y = (wy - shMidY) * inv
        val rex = (ex - sx) * inv; val rey = (ey - sy) * inv
        val rwx = (wx - sx) * inv; val rwy = (wy - sy) * inv
        elbowAngle = Geometry.angleDeg(0f, 0f, 0f, rex, rey, dE, rwx, rwy, dE + dF)
        elbowRelY = rey
        elbowY = (ey - shMidY) * inv
        reach = Geometry.len3(rwx, rwy, dRaw) / (upperLen + foreLen)

        // velocity over up to two frames
        if (hist >= 2 && tNanos > h2t) {
            val dt = (tNanos - h2t) / 1e9f
            vx = (x - h2x) / dt; vy = (y - h2y) / dt; vd = (d - h2d) / dt
        } else if (hist >= 1 && tNanos > h1t) {
            val dt = (tNanos - h1t) / 1e9f
            vx = (x - h1x) / dt; vy = (y - h1y) / dt; vd = (d - h1d) / dt
        } else { vx = 0f; vy = 0f; vd = 0f }
        val kd = t.depthVelocityWeight
        speed = sqrt(vx * vx + vy * vy + kd * kd * vd * vd)
        h2x = h1x; h2y = h1y; h2d = h1d; h2t = h1t
        h1x = x; h1y = y; h1d = d; h1t = tNanos
        if (hist < 2) hist++
        if (warm > 0) { warm--; speed = 0f }
        valid = true
        return true
    }

    private fun distFromStart(): Float = Geometry.len3(x - sx0, y - sy0, d - sd0)

    /**
     * Advance the phase state machine. Returns features when a punch peak is detected; the caller
     * classifies and must then call [commit].
     */
    fun step(tNanos: Long, yawDeg: Float, sensitivity: Float, inGuard: Boolean = false, yawBaseDeg: Float = yawDeg): Boolean {
        if (!valid) return false
        val s = sensitivity.coerceIn(0.5f, 2f)
        lastYawBase = yawBaseDeg
        lastInGuard = inGuard
        when (phase) {
            Phase.IDLE -> {
                if (!restInit) { restX = x; restY = y; restD = d; restInit = true }
                else if (speed < 1.0f) {
                    val a = 0.08f
                    restX += (x - restX) * a; restY += (y - restY) * a; restD += (d - restD) * a
                }
                if (needCalm) { if (speed < t.recoverySpeed * s) needCalm = false else return false }
                if (warm == 0 && hist >= 2 && speed >= t.punchStartSpeed * s) {
                    beginActive(h2t.takeIf { it > 0 } ?: tNanos, h2x, h2y, h2d, tNanos)
                }
            }
            Phase.ACTIVE -> {
                val dist = distFromStart()
                if (dist > peakDist) { peakDist = dist; capturePeak(tNanos) }
                if (speed > maxSpeed) maxSpeed = speed
                val rot = (yawDeg - startYaw) * (if (hand == Hand.LEFT) 1f else -1f)
                if (rot > maxRot) maxRot = rot
                val elapsedMs = (tNanos - startT) / 1e6f
                if (maxSpeed < t.punchMinPeakSpeed * s) {
                    if (speed < t.punchStartSpeed * s * 0.6f || elapsedMs > t.punchMaxDurationMs) phase = Phase.IDLE
                    return false
                }
                // Peak: the wrist decelerated strongly, or it turned around (came back REVERSAL_DIST from the extreme).
                val reversed = dist < peakDist - max(REVERSAL_DIST, 0.1f * peakDist)
                val atPeak = elapsedMs >= t.punchMinDurationMs && (speed < t.punchPeakSpeedRatio * maxSpeed || reversed)
                if (atPeak || elapsedMs > t.punchMaxDurationMs) return true
            }
            Phase.RECOVERY -> {
                val toRest = Geometry.len3(x - restX, y - restY, d - restD)
                val peakFromRest = max(Geometry.len3(px - restX, py - restY, pd - restD), 0.3f)
                val retract = Geometry.len3(x - px, y - py, d - pd)
                if (toRest < minToRest) { minToRest = toRest; rx = x; ry = y; rd = d; rT = tNanos }
                val elapsedMs = (tNanos - recoverT) / 1e6f
                // Re-armed once the wrist came back most of the way toward its rest (guard) position.
                val armed = minToRest <= (1f - t.retractFraction) * peakFromRest || retract >= 0.9f * punchDisp
                when {
                    // Turned around and is moving away from rest again: the next punch starts at the turnaround.
                    armed && speed >= t.punchStartSpeed * s && toRest > minToRest + REVERSAL_DIST ->
                        beginActive(rT, rx, ry, rd, tNanos)
                    armed && speed < t.recoverySpeed * s -> phase = Phase.IDLE
                    elapsedMs > t.recoveryTimeoutMs && speed < t.recoverySpeed * s -> phase = Phase.IDLE
                }
            }
        }
        return false
    }

    private fun beginActive(startNs: Long, x0: Float, y0: Float, d0: Float, tNanos: Long) {
        phase = Phase.ACTIVE
        startT = startNs
        sx0 = x0; sy0 = y0; sd0 = d0
        startReach = reach
        startYaw = lastYawBase
        startedFromGuard = lastInGuard
        maxSpeed = speed; maxRot = 0f
        capturePeak(tNanos)
        peakDist = distFromStart()
    }

    private fun capturePeak(tNanos: Long) {
        px = x; py = y; pd = d; pT = tNanos
        pElbow = elbowAngle; pElbowRelY = elbowRelY; pElbowBelowWrist = elbowY - y; pReach = reach
    }

    fun features(torso: Float, isLead: Boolean?, otherGuarding: Boolean): PunchFeatures = PunchFeatures(
        hand = hand,
        forward = pd - sd0,
        up = -(py - sy0),
        inward = (px - sx0) * inwardSign,
        elbowAngle = pElbow,
        elbowRelY = pElbowRelY,
        elbowBelowWrist = pElbowBelowWrist,
        wristY = py,
        torso = torso,
        peakSpeed = maxSpeed,
        reach = pReach,
        startReach = startReach,
        rotationDeg = maxRot,
        isLead = isLead,
        otherHandGuarding = otherGuarding,
        durationMs = (pT - startT) / 1e6f,
        visibility = visibility,
    )

    /** Called after classification of the peak returned by [step]. */
    fun commit(recognized: Boolean, tNanos: Long) {
        if (recognized) {
            phase = Phase.RECOVERY
            punchDisp = max(peakDist, 0.3f)
            recoverT = tNanos
            peakNanos = pT
            startNanos = startT
            minToRest = Float.MAX_VALUE; rx = px; ry = py; rd = pd; rT = pT
        } else if (speed >= t.punchStartSpeed) {
            // Rejected motion (wind-up, dip, retraction): a new motion may start from its extreme point.
            beginActive(pT, px, py, pd, tNanos)
        } else {
            phase = Phase.IDLE
        }
    }

    val isBusy: Boolean get() = phase != Phase.IDLE

    /** Capture time at which the current ACTIVE motion started. */
    val activeStartNanos: Long get() = startT

    /** True when the current ACTIVE motion is already substantial (fast and large). */
    val activeIsSubstantial: Boolean get() = phase == Phase.ACTIVE && maxSpeed >= t.punchMinPeakSpeed && peakDist >= 0.4f

    /** Current displacement of the ACTIVE motion in (inward, up, forward) body axes. */
    fun activeDisplacement(out: FloatArray) {
        out[0] = (x - sx0) * inwardSign; out[1] = -(y - sy0); out[2] = d - sd0
    }

    private var needCalm = false

    private companion object {
        /** Distance (S) the wrist must come back from an extreme to count as a direction reversal. */
        const val REVERSAL_DIST = 0.12f
    }

    /** Abort the current motion; the arm re-arms only after it has slowed down. */
    fun cancel() { phase = Phase.IDLE; needCalm = true }

    /** Absolute horizontal offset of the wrist from the body centre line (S). */
    val lateralFromCenter: Float get() = abs(x)
}
