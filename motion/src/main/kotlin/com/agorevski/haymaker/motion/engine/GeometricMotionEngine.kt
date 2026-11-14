package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionEngine
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.motion.quality.DefaultFrameQualityChecker
import java.util.EnumSet
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Deterministic geometric motion-recognition engine (see motion/README.md).
 *
 * Pipeline per frame: quality check -> One Euro smoothing (aspect corrected) -> tracking state
 * (hysteresis) -> body frame (shoulder width S, torso, yaw, stance) -> per-arm punch state machines
 * -> punch classification -> combos -> defense -> footwork -> debug metrics.
 */
class GeometricMotionEngine(
    calibration: CalibrationProfile = CalibrationProfile(),
    val tuning: MotionTuning = MotionTuning(),
) : MotionEngine {

    /**
     * Optional diagnostics hook: called for every punch candidate at its peak with the measured
     * features and the classification (null = rejected). Useful for tuning screens and tests.
     */
    var candidateListener: ((PunchFeatures, PunchClassification?) -> Unit)? = null

    /** Disable to skip building the debug map every frame. */
    var debugEnabled: Boolean = true

    private var effective: MotionTuning = tuning
    private val quality = DefaultFrameQualityChecker(minVisibility = tuning.minVisibility)
    private val smoother = LandmarkSmoother(tuning)
    private val tracking = TrackingMonitor(tuning)
    private val plausibility = SkeletonPlausibility(tuning)
    private val left = ArmTracker(Hand.LEFT, tuning)
    private val right = ArmTracker(Hand.RIGHT, tuning)
    private val arms = arrayOf(left, right)
    private var defense = DefenseDetector(tuning)
    private val combos = ComboTracker(tuning)
    private val footwork = FootworkDetector(tuning)
    private var highGuardThreshold = tuning.highGuardBelowNose

    private var lastT = Long.MIN_VALUE
    private var lastPersonT = Long.MIN_VALUE
    private var scale = 0f
    private var torso = 0f
    private var leftDir = 0f
    private var lead = 0f
    private var yawBase = 0f
    private var fps = 0f
    private var lastSmoothed: List<com.agorevski.haymaker.motion.Landmark> = emptyList()

    override var calibration: CalibrationProfile = calibration
        set(value) { field = value; applyCalibration() }

    init { applyCalibration() }

    private fun applyCalibration() {
        val c = calibration
        val sw = c.shoulderWidth.coerceAtLeast(1e-3f)
        val armRatio = ((c.leftArmLength + c.rightArmLength) / 2f) / sw
        left.resetSegments(0.52f * armRatio, 0.48f * armRatio)
        right.resetSegments(0.52f * armRatio, 0.48f * armRatio)
        var t = tuning
        if (c.calibrated && c.duckDepth > 0f) {
            val enter = (0.55f * c.duckDepth).coerceIn(0.28f, tuning.duckEnter)
            t = t.copy(duckEnter = enter, duckExit = (enter * 0.55f).coerceAtLeast(0.15f))
        }
        effective = t
        highGuardThreshold = if (c.calibrated) {
            val g = (c.guardWristY - c.neutralNoseY) / sw
            val n = (c.neutralWristY - c.neutralNoseY) / sw
            if (n > g + 0.1f) (g + 0.4f * (n - g)).coerceIn(0.08f, 0.35f) else tuning.highGuardBelowNose
        } else tuning.highGuardBelowNose
        defense = DefenseDetector(effective)
    }

    override fun reset() {
        smoother.reset(); tracking.reset(); plausibility.reset(); left.invalidate(); right.invalidate()
        defense.reset(); combos.reset(); footwork.reset()
        lastT = Long.MIN_VALUE; lastPersonT = Long.MIN_VALUE
        scale = 0f; torso = 0f; leftDir = 0f; lead = 0f; yawBase = 0f
        lastSmoothed = emptyList()
    }

    /** Current lead-hand signal: > 0 left lead (orthodox), < 0 right lead (southpaw). */
    val leadSignal: Float get() = lead

    override fun process(frame: PoseFrame): MotionUpdate {
        val ts = frame.timestampNanos
        val events = ArrayList<CombatEvent>(2)
        val gap = if (lastT == Long.MIN_VALUE) 0L else ts - lastT
        if (lastT != Long.MIN_VALUE && gap <= 0L) {
            // duplicate / out-of-order frame: ignore, report current state
            return MotionUpdate(ts, events, defense.current, tracking.state, emptySet(), lastSmoothed)
        }
        lastT = ts
        val dt = if (gap == 0L) 1f / 30f else (gap / 1e9f).coerceAtMost(0.5f)
        if (gap > 0) fps += ((1f / (gap / 1e9f)) - fps) * 0.1f

        val issues: MutableSet<TrackingIssue> = EnumSet.noneOf(TrackingIssue::class.java)
        issues += quality.check(frame)
        if (gap / 1e6f > effective.highLatencyGapMs) issues += TrackingIssue.HIGH_LATENCY

        val aspect = if (frame.imageWidth > 0 && frame.imageHeight > 0) frame.imageWidth.toFloat() / frame.imageHeight else 1f
        val person = frame.hasPerson
        val prevState = tracking.state

        if (person) {
            if (lastPersonT == Long.MIN_VALUE || (ts - lastPersonT) / 1e6f > effective.resetGapMs) {
                smoother.reset(); left.invalidate(); right.invalidate()
            }
            lastPersonT = ts
            smoother.update(frame.landmarks, ts, aspect, if (scale > 0f) scale else 0.12f)
        }
        val lx = smoother.x; val ly = smoother.y; val lz = smoother.z; val lv = smoother.vis
        val minV = effective.minVisibility
        val visOk = person && lv[PoseIndex.NOSE] >= minV &&
            lv[PoseIndex.LEFT_SHOULDER] >= minV && lv[PoseIndex.RIGHT_SHOULDER] >= minV &&
            lv[PoseIndex.LEFT_HIP] >= minV && lv[PoseIndex.RIGHT_HIP] >= minV
        // Phantom-person rejection: strict geometry to acquire a lock, lenient while tracked.
        val acquiring = prevState == TrackingState.LOST && visOk
        if (!acquiring) plausibility.reset()
        val acquireOk = !acquiring || plausibility.acquire(frame.landmarks, aspect)
        val coreOk = visOk && (prevState == TrackingState.LOST || plausibility.plausibleWhileTracking(frame.landmarks, aspect))
        val leftArmOk = person && armVisible(lv, Hand.LEFT, minV)
        val rightArmOk = person && armVisible(lv, Hand.RIGHT, minV)
        if (!coreOk && person && !issues.contains(TrackingIssue.LOW_VISIBILITY)) issues += TrackingIssue.LOW_VISIBILITY

        val state = tracking.update(ts, coreOk, leftArmOk && rightArmOk, gap, acquireOk)
        if (state != prevState) events += CombatEvent.TrackingChanged(ts, state, EnumSet.copyOf(issues.ifEmpty { EnumSet.noneOf(TrackingIssue::class.java) }))
        if (gap / 1e6f > effective.resetGapMs) { left.invalidate(); right.invalidate() }

        lastSmoothed = if (person) smoother.toLandmarks() else emptyList()

        if (state == TrackingState.LOST || !coreOk) {
            if (state == TrackingState.LOST) {
                defense.forceEnd(ts, events)
                combos.reset()
            }
            left.invalidate(); right.invalidate()
            return MotionUpdate(ts, events, defense.current, state, issues, lastSmoothed,
                if (debugEnabled) mapOf("fps" to fps) else emptyMap())
        }

        // ---- body frame ----
        val lsX = lx[PoseIndex.LEFT_SHOULDER]; val rsX = lx[PoseIndex.RIGHT_SHOULDER]
        val shMidX = (lsX + rsX) / 2; val shMidY = (ly[PoseIndex.LEFT_SHOULDER] + ly[PoseIndex.RIGHT_SHOULDER]) / 2
        val hipMidX = (lx[PoseIndex.LEFT_HIP] + lx[PoseIndex.RIGHT_HIP]) / 2
        val hipMidY = (ly[PoseIndex.LEFT_HIP] + ly[PoseIndex.RIGHT_HIP]) / 2
        val shW = Geometry.dist2(lsX, ly[PoseIndex.LEFT_SHOULDER], rsX, ly[PoseIndex.RIGHT_SHOULDER])
        val hipW = Geometry.dist2(lx[PoseIndex.LEFT_HIP], ly[PoseIndex.LEFT_HIP], lx[PoseIndex.RIGHT_HIP], ly[PoseIndex.RIGHT_HIP])
        val torsoNow = Geometry.dist2(shMidX, shMidY, hipMidX, hipMidY)
        val noseX = lx[PoseIndex.NOSE]; val noseY = ly[PoseIndex.NOSE]
        val busy = left.isBusy || right.isBusy
        val calm = !busy && defense.current == DefenseType.NONE
        if (scale <= 0f) { scale = shW; torso = torsoNow }
        else if (calm) {
            val a = Geometry.emaAlpha(dt, effective.scaleTauSec)
            scale += (shW - scale) * a
            torso += (torsoNow - torso) * a
        }
        scale = scale.coerceAtLeast(0.02f)
        val dirNow = if (lsX >= rsX) 1f else -1f
        leftDir = if (leftDir == 0f) dirNow else leftDir + (dirNow - leftDir) * 0.1f
        val ld = if (leftDir >= 0f) 1f else -1f
        val yawDeg = (Math.toDegrees(
            atan2((lz[PoseIndex.RIGHT_SHOULDER] - lz[PoseIndex.LEFT_SHOULDER]).toDouble(), abs(lsX - rsX).toDouble().coerceAtLeast(1e-4))
        )).toFloat()

        // ---- arms ----
        val lOk = leftArmOk && left.measure(lx, ly, lz, lv, ts, scale, shMidX, shMidY)
        val rOk = rightArmOk && right.measure(lx, ly, lz, lv, ts, scale, shMidX, shMidY)
        if (!leftArmOk) left.invalidate()
        if (!rightArmOk) right.invalidate()

        // Stance: which side (shoulder + wrist) is nearer the camera, averaged while idle.
        if (lOk && rOk && !left.isBusy && !right.isBusy) {
            val raw = (lz[PoseIndex.RIGHT_SHOULDER] - lz[PoseIndex.LEFT_SHOULDER]) / scale + 0.5f * (left.d - right.d)
            lead += (raw - lead) * Geometry.emaAlpha(dt, effective.leadTauSec)
        }
        if (!left.isBusy && !right.isBusy) yawBase += (yawDeg - yawBase) * Geometry.emaAlpha(dt, 0.3f)
        val leadKnown = abs(lead) >= effective.leadThreshold
        val noseRelY = (noseY - shMidY) / scale
        val torsoS = torso / scale
        val sens = calibration.punchThresholdScale
        val d0 = defense.current
        val inGuard = d0 == DefenseType.HIGH_GUARD || d0 == DefenseType.BODY_GUARD
        for (arm in arms) {
            if (!arm.valid) continue
            if (arm.step(ts, yawDeg, sens, inGuard, yawBase)) {
                val other = if (arm === left) right else left
                val isLead: Boolean? = if (!leadKnown) null else (arm.hand == Hand.LEFT) == (lead > 0f)
                val guarding = other.valid && other.y <= noseRelY + 0.6f && !other.isBusy
                val f = arm.features(torsoS, isLead, guarding)
                // Both hands leaving a guard together is a guard release, not a punch.
                val guardRelease = arm.startedFromGuard && other.valid &&
                    (other.isBusy || other.speed >= effective.punchStartSpeed * 0.6f)
                // Both arms moving together from the same instant (raising/lowering arms, T-pose) isn't a punch.
                val bimanual = other.valid && other.activeIsSubstantial &&
                    abs(other.activeStartNanos - arm.activeStartNanos) < BIMANUAL_WINDOW_NS && mirrored(f, other)
                val c = if (guardRelease || bimanual) null else PunchClassifier.classify(f, effective, sens)
                arm.commit(c != null, ts)
                candidateListener?.invoke(f, c)
                if (guardRelease || bimanual) { arm.cancel(); if (other.phase == ArmTracker.Phase.ACTIVE) other.cancel() }
                if (c != null) {
                    val armLen = arm.upperLen + arm.foreLen
                    val disp = Geometry.len3(f.forward, f.up, f.inward)
                    val extension = when (c.type) {
                        com.agorevski.haymaker.motion.PunchType.JAB, com.agorevski.haymaker.motion.PunchType.CROSS,
                        com.agorevski.haymaker.motion.PunchType.BODY -> f.reach
                        else -> (disp / armLen).coerceAtMost(1.2f)
                    }
                    val punch = CombatEvent.Punch(
                        timestampNanos = ts,
                        hand = arm.hand,
                        type = c.type,
                        target = c.target,
                        speed = (f.peakSpeed / 8f).coerceIn(0f, 1.5f),
                        extension = extension.coerceIn(0f, 1.2f),
                        rotation = (f.rotationDeg / 30f).coerceIn(0f, 1.2f),
                        technique = PunchClassifier.technique(f, c.type),
                        confidence = Geometry.clamp01(c.margin * (0.5f + 0.5f * f.visibility)),
                        startNanos = arm.startNanos,
                        latencyMs = (ts - arm.peakNanos) / 1e6f,
                    )
                    events += punch
                    combos.onPunch(ts, c.type, events)
                }
            }
        }
        combos.tick(ts)

        // ---- defense ----
        val calmArms = !left.isBusy && !right.isBusy
        defense.update(
            ts, dt, noseX, noseY, shMidX, shMidY, hipMidX, torsoNow, scale, ld, calmArms,
            left, right, highGuardThreshold, calibration.defenseThresholdScale, events,
        )

        // ---- footwork ----
        footwork.update(ts, dt, hipMidX, shW + hipW, scale, ld,
            !left.isBusy && !right.isBusy && defense.current == DefenseType.NONE, events)

        val debug = if (debugEnabled) buildDebug(yawDeg, noseRelY, torsoS) else emptyMap()
        return MotionUpdate(ts, events, defense.current, state, issues, lastSmoothed, debug)
    }

    private companion object {
        const val BIMANUAL_WINDOW_NS = 150_000_000L
    }

    private val tmp = FloatArray(3)

    /** Both arms performing the same (mirror-symmetric) movement, e.g. raising or spreading both arms. */
    private fun mirrored(f: PunchFeatures, other: ArmTracker): Boolean {
        other.activeDisplacement(tmp)
        val la = Geometry.len3(f.inward, f.up, f.forward); val lb = Geometry.len3(tmp[0], tmp[1], tmp[2])
        if (la < 0.3f || lb < 0.3f) return false
        return (f.inward * tmp[0] + f.up * tmp[1] + f.forward * tmp[2]) / (la * lb) > 0.6f
    }

    private fun armVisible(v: FloatArray, hand: Hand, minV: Float): Boolean = if (hand == Hand.LEFT) {
        v[PoseIndex.LEFT_SHOULDER] >= minV && v[PoseIndex.LEFT_ELBOW] >= minV && v[PoseIndex.LEFT_WRIST] >= minV
    } else {
        v[PoseIndex.RIGHT_SHOULDER] >= minV && v[PoseIndex.RIGHT_ELBOW] >= minV && v[PoseIndex.RIGHT_WRIST] >= minV
    }

    private fun buildDebug(yaw: Float, noseRelY: Float, torsoS: Float): Map<String, Float> {
        val m = HashMap<String, Float>(32)
        m["fps"] = fps
        m["scale"] = scale
        m["torsoS"] = torsoS
        m["yawDeg"] = yaw
        m["lead"] = lead
        m["noseRelY"] = noseRelY
        for ((p, a) in listOf("l" to left, "r" to right)) {
            m["${p}ElbowAngle"] = a.elbowAngle
            m["${p}WristSpeed"] = a.speed
            m["${p}WristX"] = a.x
            m["${p}WristY"] = a.y
            m["${p}WristDepth"] = a.d
            m["${p}Reach"] = a.reach
            m["${p}Phase"] = a.phase.ordinal.toFloat()
            m["${p}Visibility"] = a.visibility
        }
        m["duckDrop"] = defense.drop
        m["shoulderDrop"] = defense.shoulderDrop
        m["lateral"] = defense.lateral
        m["footLateral"] = footwork.lateral
        m["footScale"] = footwork.sizeRatio
        return m
    }
}
