package com.agorevski.haymaker.motion.synthetic

import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.FootworkType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PoseIndex
import com.agorevski.haymaker.motion.PunchType
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class Stance { ORTHODOX, SOUTHPAW, SQUARE }

/**
 * Procedural 3D boxer that renders realistic MediaPipe-like 33-landmark [PoseFrame] sequences
 * (mirrored presentation: the player's left side appears on the image left) for tests, QA and
 * the in-app recognition test mode's self-check.
 *
 * The body is modelled in units of shoulder width (S) with a simple skeleton, animated by
 * keyframed pose parameters (torso yaw/lean/drop, wrist targets + elbow pole hints solved with
 * two-bone IK), projected orthographically and corrupted with Gaussian jitter, MediaPipe-like
 * depth compression, occlusion and dropouts.
 *
 * Usage: `SyntheticBoxer(cfg).apply { idle(1000); punch(Hand.LEFT, PunchType.JAB); idle(500) }.frames`
 * Every scripted movement is recorded in [actions] with its timing for ground truth.
 */
class SyntheticBoxer(val config: Config = Config(), seed: Long = 7L) {

    data class Config(
        val stance: Stance = Stance.ORTHODOX,
        /** Shoulder width in image-height units (≈0.11 at 6-10 ft in portrait). */
        val shoulderWidth: Float = 0.11f,
        /** Horizontal body centre (normalized image x). */
        val centerX: Float = 0.5f,
        /** Hip centre height (normalized image y). */
        val hipY: Float = 0.6f,
        val fps: Int = 30,
        val imageWidth: Int = 720,
        val imageHeight: Int = 1280,
        /** Jitter std-dev in image-height units for x/y. */
        val noiseXY: Float = 0.002f,
        /** Jitter std-dev of z (normalized width units). */
        val noiseZ: Float = 0.008f,
        /** MediaPipe depth tends to be compressed; 1 = true depth. */
        val zScale: Float = 0.7f,
        /** Idle sway/bounce amplitude multiplier. */
        val sway: Float = 1f,
        /** Movement duration multiplier (>1 = slower). */
        val tempo: Float = 1f,
        /** 0..1 random variation of trajectories, timing and form. */
        val sloppiness: Float = 0f,
        val visibility: Float = 0.95f,
        val startNanos: Long = 1_000_000_000L,
        val meanLuma: Float = 120f,
        val inferenceMs: Float = 18f,
    )

    enum class ActionKind { PUNCH, DEFENSE, FOOTWORK, SLIGHT_BEND, HOLD_EXTENDED, DROPOUT, OCCLUSION, CALIBRATION_POSE }

    /** Ground truth for one scripted movement. */
    data class ScriptedAction(
        val kind: ActionKind,
        val hand: Hand? = null,
        val punch: PunchType? = null,
        val defense: DefenseType? = null,
        val footwork: FootworkType? = null,
        val startNanos: Long,
        val peakNanos: Long,
        val endNanos: Long,
    )

    /** Mutable vector in body space (S units): x = image right, y = down, z = away from camera. */
    data class V3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
        operator fun times(k: Float) = V3(x * k, y * k, z * k)
        fun dot(o: V3) = x * o.x + y * o.y + z * o.z
        fun len() = sqrt(dot(this))
        fun norm(): V3 { val l = len(); return if (l < 1e-6f) V3(0f, 1f, 0f) else this * (1f / l) }
        companion object { fun lerp(a: V3, b: V3, t: Float) = V3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t) }
    }

    /**
     * Pose parameters. Wrist targets are hand-local: x = inward (toward the body centre line),
     * y = down relative to own shoulder, z = forward (toward camera). Poles likewise
     * (x = inward, y = down, z = forward) give the elbow bend direction.
     */
    data class Pose(
        val yawDeg: Float,
        val leanX: Float = 0f,
        val headX: Float = 0f,
        val drop: Float = 0f,
        val hipDrop: Float = 0f,
        val forwardLean: Float = 0f,
        val hipX: Float = 0f,
        val scale: Float = 1f,
        val lw: V3, val rw: V3,
        val lp: V3, val rp: V3,
    ) {
        fun lerp(o: Pose, t: Float) = Pose(
            yawDeg + (o.yawDeg - yawDeg) * t, leanX + (o.leanX - leanX) * t, headX + (o.headX - headX) * t,
            drop + (o.drop - drop) * t, hipDrop + (o.hipDrop - hipDrop) * t, forwardLean + (o.forwardLean - forwardLean) * t,
            hipX + (o.hipX - hipX) * t, scale + (o.scale - scale) * t,
            V3.lerp(lw, o.lw, t), V3.lerp(rw, o.rw, t), V3.lerp(lp, o.lp, t), V3.lerp(rp, o.rp, t),
        )
        fun wrist(h: Hand) = if (h == Hand.LEFT) lw else rw
        fun withWrist(h: Hand, w: V3, p: V3) = if (h == Hand.LEFT) copy(lw = w, lp = p) else copy(rw = w, rp = p)
    }

    private val rnd = Random(seed)
    private val frameNs = 1_000_000_000L / config.fps
    private val aspect = config.imageWidth.toFloat() / config.imageHeight
    private val _frames = ArrayList<PoseFrame>()
    private val _actions = ArrayList<ScriptedAction>()
    val frames: List<PoseFrame> get() = _frames
    val actions: List<ScriptedAction> get() = _actions

    /** Capture time of the last emitted frame (or the start time). */
    var timeNanos: Long = config.startNanos
        private set

    val lead: Hand = if (config.stance == Stance.SOUTHPAW) Hand.RIGHT else Hand.LEFT
    val rear: Hand get() = if (lead == Hand.LEFT) Hand.RIGHT else Hand.LEFT
    private val baseYaw = when (config.stance) { Stance.ORTHODOX -> 18f; Stance.SOUTHPAW -> -18f; Stance.SQUARE -> 0f }

    // Body proportions (S units)
    private val upperArm = 0.85f
    private val foreArm = 0.80f
    private val torsoLen = 1.3f
    private val legLen = 2.3f

    private val guardPole = V3(-0.5f, 1f, -0.2f)
    private fun guardWrist(h: Hand): V3 =
        if (config.stance != Stance.SQUARE && h == lead) V3(0.2f, -0.3f, 0.75f)
        else if (config.stance == Stance.SQUARE) V3(0.25f, -0.3f, 0.6f)
        else V3(0.3f, -0.3f, 0.5f)

    private var stanceHipX = 0f
    private var stanceScale = 1f

    fun guardPose(): Pose = Pose(
        yawDeg = baseYaw, hipX = stanceHipX, scale = stanceScale, lw = guardWrist(Hand.LEFT), rw = guardWrist(Hand.RIGHT), lp = guardPole, rp = guardPole,
    )

    private var pose: Pose = guardPose()
    private var occluded: Set<Int> = emptySet()
    private var dropout = false

    // ------------------------------------------------------------------ scripting primitives

    /** Hold the current pose (with natural sway) for [ms]. */
    fun hold(ms: Long) { val n = framesFor(ms, false); repeat(n) { emit(pose) } }

    /** Return to guard and idle with sway. */
    fun idle(ms: Long) {
        if (pose != guardPose()) moveTo(guardPose(), 250)
        hold(ms)
    }

    /** Interpolate to [target] over [ms] with smooth easing. */
    fun moveTo(target: Pose, ms: Long, ease: (Float) -> Float = ::smooth) {
        val n = framesFor(ms, true).coerceAtLeast(1)
        val from = pose
        for (i in 1..n) emit(from.lerp(target, ease(i / n.toFloat())))
        pose = target
    }

    private fun framesFor(ms: Long, scaled: Boolean): Int {
        val m = if (scaled) ms * config.tempo * jitter(0.25f) else ms.toFloat()
        return max(1, (m * config.fps / 1000f).toInt())
    }

    private fun jitter(amount: Float): Float = 1f + (rnd.nextFloat() * 2 - 1) * amount * config.sloppiness
    private fun j(v: Float, amount: Float): Float = v + (rnd.nextFloat() * 2 - 1) * amount * config.sloppiness

    private fun outPole(out: Float, down: Float, fwd: Float) = V3(-out, down, fwd)

    // ------------------------------------------------------------------ punches

    /**
     * Throw a punch. JAB/CROSS are straight punches; with a SQUARE stance the CROSS is
     * distinguished by strong shoulder rotation. BODY is a straight punch to the stomach.
     */
    fun punch(hand: Hand, type: PunchType, retract: Boolean = true): ScriptedAction {
        val guard = guardPose()
        val start = timeNanos
        val sideSign = if (hand == Hand.LEFT) 1f else -1f // yaw sign that brings this shoulder forward
        val rotating = type == PunchType.CROSS || (type == PunchType.HOOK) || (type == PunchType.BODY && hand == rear)
        val yawPeak = when {
            type == PunchType.CROSS -> baseYaw + sideSign * j(30f, 6f)
            rotating -> sideSign * j(12f, 4f)
            else -> baseYaw + sideSign * 4f
        }
        var peakAt: Long
        when (type) {
            PunchType.JAB, PunchType.CROSS -> {
                val w = V3(j(if (type == PunchType.CROSS) 0.55f else 0.35f, 0.15f), j(-0.5f, 0.15f), j(1.5f, 0.15f))
                val lean = if (type == PunchType.CROSS) 0.12f * (if (hand == Hand.LEFT) 1f else -1f) else 0f
                val target = guard.copy(yawDeg = yawPeak, leanX = lean).withWrist(hand, w, outPole(0.6f, 1f, 0f))
                moveTo(target, if (type == PunchType.CROSS) 150 else 130, ::easeOut)
                peakAt = timeNanos
                hold(30)
            }
            PunchType.HOOK -> {
                val wind = guard.withWrist(hand, V3(j(-0.15f, 0.1f), -0.2f, 0.5f), outPole(1f, 0.2f, 0f))
                moveTo(wind, 90)
                val w = V3(j(0.9f, 0.15f), j(-0.4f, 0.15f), j(0.75f, 0.15f))
                val target = guard.copy(yawDeg = yawPeak).withWrist(hand, w, outPole(1f, -0.4f, -0.2f))
                moveTo(target, 170, ::easeOut)
                peakAt = timeNanos
                hold(30)
            }
            PunchType.UPPERCUT -> {
                val dip = guard.copy(drop = 0.12f).withWrist(hand, V3(0.2f, j(0.35f, 0.1f), 0.5f), outPole(0.3f, 1f, 0f))
                moveTo(dip, 130)
                val w = V3(j(0.35f, 0.15f), j(-0.75f, 0.15f), j(0.8f, 0.15f))
                val target = guard.copy(yawDeg = (baseYaw + yawPeak) / 2).withWrist(hand, w, outPole(0.2f, 1f, -0.3f))
                moveTo(target, 160, ::easeOut)
                peakAt = timeNanos
                hold(30)
            }
            PunchType.BODY -> {
                val w = V3(j(0.45f, 0.15f), j(0.75f, 0.12f), j(1.35f, 0.15f))
                val target = guard.copy(yawDeg = yawPeak, drop = 0.25f, hipDrop = 0.15f).withWrist(hand, w, outPole(0.5f, 1f, 0f))
                moveTo(target, 160, ::easeOut)
                peakAt = timeNanos
                hold(30)
            }
        }
        if (retract) moveTo(guard, 220)
        val a = ScriptedAction(if (retract) ActionKind.PUNCH else ActionKind.HOLD_EXTENDED, hand = hand, punch = type,
            startNanos = start, peakNanos = peakAt, endNanos = timeNanos)
        _actions += a
        return a
    }

    fun jab(): ScriptedAction = punch(lead, PunchType.JAB)
    fun cross(): ScriptedAction = punch(rear, PunchType.CROSS)

    // ------------------------------------------------------------------ defense

    fun defense(type: DefenseType, holdMs: Long = 400): ScriptedAction {
        val guard = guardPose()
        val start = timeNanos
        val leftward = -1f // player's left = image left in mirrored presentation
        val target = when (type) {
            DefenseType.SLIP_LEFT, DefenseType.SLIP_RIGHT -> {
                val s = if (type == DefenseType.SLIP_LEFT) leftward else -leftward
                guard.copy(leanX = s * j(0.55f, 0.12f), headX = s * 0.2f)
            }
            DefenseType.DUCK -> guard.copy(drop = j(0.85f, 0.12f), hipDrop = 0.3f, forwardLean = 0.3f)
            DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT -> {
                val s = if (type == DefenseType.WEAVE_LEFT) leftward else -leftward
                guard.copy(drop = j(0.8f, 0.1f), hipDrop = 0.3f, forwardLean = 0.3f, leanX = s * j(0.45f, 0.08f), headX = s * 0.15f)
            }
            DefenseType.HIGH_GUARD -> guard.copy(
                lw = V3(0.33f, -0.64f, 0.45f), rw = V3(0.33f, -0.64f, 0.45f),
                lp = outPole(0.2f, 1f, 0f), rp = outPole(0.2f, 1f, 0f),
            )
            DefenseType.BODY_GUARD -> guard.copy(
                lw = V3(0.32f, 0.75f, 0.45f), rw = V3(0.32f, 0.75f, 0.45f),
                lp = outPole(0.2f, 1f, -0.2f), rp = outPole(0.2f, 1f, -0.2f),
            )
            DefenseType.NONE -> guard
        }
        val inMs = if (type == DefenseType.WEAVE_LEFT || type == DefenseType.WEAVE_RIGHT) 260L else 200L
        moveTo(target, inMs)
        val peak = timeNanos
        hold(holdMs)
        moveTo(guard, 240)
        val a = ScriptedAction(ActionKind.DEFENSE, defense = type, startNanos = start, peakNanos = peak, endNanos = timeNanos)
        _actions += a
        return a
    }

    /** A slight forward bend that must NOT be recognized as a duck. */
    fun slightBend(holdMs: Long = 600) {
        val start = timeNanos
        moveTo(guardPose().copy(drop = 0.2f, forwardLean = 0.15f, hipDrop = 0.05f), 300)
        val peak = timeNanos
        hold(holdMs)
        moveTo(guardPose(), 300)
        _actions += ScriptedAction(ActionKind.SLIGHT_BEND, startNanos = start, peakNanos = peak, endNanos = timeNanos)
    }

    /** Step: forward/backward changes the apparent scale, left/right shifts the whole body. */
    fun step(type: FootworkType) {
        val start = timeNanos
        val target = when (type) {
            FootworkType.FORWARD -> { stanceScale *= 1.18f; guardPose() }
            FootworkType.BACKWARD -> { stanceScale /= 1.18f; guardPose() }
            FootworkType.LEFT -> { stanceHipX -= 1.0f; guardPose() }
            FootworkType.RIGHT -> { stanceHipX += 1.0f; guardPose() }
            FootworkType.NONE -> pose
        }
        moveTo(target, 300)
        val peak = timeNanos
        hold(300)
        _actions += ScriptedAction(ActionKind.FOOTWORK, footwork = type, startNanos = start, peakNanos = peak, endNanos = timeNanos)
    }

    /** Arms stretched out to the sides (calibration ARM_REACH). */
    fun tPose(holdMs: Long) {
        val p = guardPose().copy(
            lw = V3(-1.6f, 0.05f, 0.1f), rw = V3(-1.6f, 0.05f, 0.1f), lp = outPole(0f, 1f, 0f), rp = outPole(0f, 1f, 0f),
        )
        moveTo(p, 400)
        hold(holdMs)
        moveTo(guardPose(), 400)
    }

    /** Hold a pose with arms relaxed down at the sides. */
    fun relaxedArms(holdMs: Long) {
        val p = guardPose().copy(
            lw = V3(-0.1f, 1.55f, 0.2f), rw = V3(-0.1f, 1.55f, 0.2f), lp = outPole(0.3f, 0f, -1f), rp = outPole(0.3f, 0f, -1f),
        )
        moveTo(p, 400); hold(holdMs); moveTo(guardPose(), 400)
    }

    /** No person detected for [ms] (frames keep arriving with empty landmarks). */
    fun dropout(ms: Long) {
        val start = timeNanos
        dropout = true
        hold(ms)
        dropout = false
        _actions += ScriptedAction(ActionKind.DROPOUT, startNanos = start, peakNanos = start, endNanos = timeNanos)
    }

    /** No frames at all for [ms] (camera stall). */
    fun gap(ms: Long) { timeNanos += ms * 1_000_000L }

    /** Run [block] with the given landmarks occluded (low visibility, unreliable positions). */
    fun occluded(indices: Set<Int>, block: SyntheticBoxer.() -> Unit) {
        val prev = occluded
        val start = timeNanos
        occluded = prev + indices
        block()
        occluded = prev
        _actions += ScriptedAction(ActionKind.OCCLUSION, startNanos = start, peakNanos = start, endNanos = timeNanos)
    }

    // ------------------------------------------------------------------ rendering

    private fun emit(p: Pose) {
        timeNanos += frameNs
        if (dropout) {
            _frames += PoseFrame(timeNanos, emptyList(), config.imageWidth, config.imageHeight, config.inferenceMs, config.meanLuma)
            return
        }
        _frames += PoseFrame(timeNanos, render(p, timeNanos), config.imageWidth, config.imageHeight, config.inferenceMs, config.meanLuma)
    }

    private fun gauss(): Float = rnd.nextGaussian().toFloat()

    /** Render a pose to 33 landmarks (mirrored presentation, normalized coordinates). */
    fun render(p: Pose, tNanos: Long): List<Landmark> {
        val t = (tNanos - config.startNanos) / 1e9
        val sw = config.sway
        val swayX = (0.06 * sin(2 * PI * 0.37 * t) + 0.03 * sin(2 * PI * 0.91 * t + 1.0)).toFloat() * sw
        val bounce = (0.03 * sin(2 * PI * 1.6 * t)).toFloat() * sw
        val handDrift = (0.04 * sin(2 * PI * 0.7 * t + 0.5)).toFloat() * sw
        val yawSway = (2.0 * sin(2 * PI * 0.29 * t + 2.0)).toFloat() * sw
        val pts = arrayOfNulls<V3>(PoseIndex.COUNT)

        val yaw = Math.toRadians((p.yawDeg + yawSway).toDouble()).toFloat()
        val cy = cos(yaw); val sy = sin(yaw)
        fun rot(ox: Float, oy: Float, oz: Float, c: Float = cy, s: Float = sy) = V3(ox * c - oz * s, oy, ox * s + oz * c)

        val hipMid = V3(p.hipX + swayX * 0.5f, p.hipDrop + bounce, 0f)
        val hy = yaw * 0.5f
        val hc = cos(hy); val hs = sin(hy)
        pts[PoseIndex.LEFT_HIP] = hipMid + rot(-0.38f, 0f, 0f, hc, hs)
        pts[PoseIndex.RIGHT_HIP] = hipMid + rot(0.38f, 0f, 0f, hc, hs)
        val shMid = V3(hipMid.x + p.leanX + swayX * 0.5f, hipMid.y - torsoLen + p.drop - p.hipDrop, -p.forwardLean)
        val ls = shMid + rot(-0.5f, 0f, 0f)
        val rs = shMid + rot(0.5f, 0f, 0f)
        pts[PoseIndex.LEFT_SHOULDER] = ls
        pts[PoseIndex.RIGHT_SHOULDER] = rs
        val head = shMid + V3(p.leanX * 0.3f + p.headX, -0.72f, -0.25f - p.forwardLean * 0.3f)
        pts[PoseIndex.NOSE] = head
        fun headPt(ox: Float, oy: Float, oz: Float) = head + rot(ox, oy, oz)
        pts[PoseIndex.LEFT_EYE_INNER] = headPt(-0.04f, -0.07f, 0.03f)
        pts[PoseIndex.LEFT_EYE] = headPt(-0.07f, -0.07f, 0.04f)
        pts[PoseIndex.LEFT_EYE_OUTER] = headPt(-0.1f, -0.07f, 0.05f)
        pts[PoseIndex.RIGHT_EYE_INNER] = headPt(0.04f, -0.07f, 0.03f)
        pts[PoseIndex.RIGHT_EYE] = headPt(0.07f, -0.07f, 0.04f)
        pts[PoseIndex.RIGHT_EYE_OUTER] = headPt(0.1f, -0.07f, 0.05f)
        pts[PoseIndex.LEFT_EAR] = headPt(-0.17f, -0.04f, 0.14f)
        pts[PoseIndex.RIGHT_EAR] = headPt(0.17f, -0.04f, 0.14f)
        pts[PoseIndex.MOUTH_LEFT] = headPt(-0.05f, 0.09f, 0.02f)
        pts[PoseIndex.MOUTH_RIGHT] = headPt(0.05f, 0.09f, 0.02f)

        for (h in Hand.values()) {
            val sh = if (h == Hand.LEFT) ls else rs
            val inward = if (h == Hand.LEFT) 1f else -1f
            val wl = p.wrist(h)
            val drift = if (h == Hand.LEFT) handDrift else -handDrift
            var w = sh + V3(wl.x * inward, wl.y + drift * 0.5f, -wl.z)
            val pl = if (h == Hand.LEFT) p.lp else p.rp
            val pole = V3(pl.x * inward, pl.y, -pl.z)
            val maxR = (upperArm + foreArm) * 0.985f
            val dv = w - sh
            if (dv.len() > maxR) w = sh + dv.norm() * maxR
            val e = ik(sh, w, upperArm, foreArm, pole)
            val fdir = (w - e).norm()
            val iW = if (h == Hand.LEFT) PoseIndex.LEFT_WRIST else PoseIndex.RIGHT_WRIST
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_ELBOW else PoseIndex.RIGHT_ELBOW] = e
            pts[iW] = w
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_INDEX else PoseIndex.RIGHT_INDEX] = w + fdir * 0.18f + V3(0.03f * inward, 0f, 0f)
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_PINKY else PoseIndex.RIGHT_PINKY] = w + fdir * 0.15f + V3(-0.04f * inward, 0.02f, 0f)
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_THUMB else PoseIndex.RIGHT_THUMB] = w + fdir * 0.1f + V3(0.05f * inward, -0.03f, 0f)

            // legs: feet planted, knees bend forward when hips drop
            val hip = pts[if (h == Hand.LEFT) PoseIndex.LEFT_HIP else PoseIndex.RIGHT_HIP]!!
            val leadLeg = (config.stance != Stance.SQUARE && h == lead)
            val ankle = V3(p.hipX + (-0.45f * inward), legLen, if (leadLeg) -0.5f else 0.3f)
            val knee = ik(hip, ankle, legLen / 2, legLen / 2, V3(0f, 0f, -1f))
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_KNEE else PoseIndex.RIGHT_KNEE] = knee
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_ANKLE else PoseIndex.RIGHT_ANKLE] = ankle
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_HEEL else PoseIndex.RIGHT_HEEL] = ankle + V3(0f, 0.08f, 0.1f)
            pts[if (h == Hand.LEFT) PoseIndex.LEFT_FOOT_INDEX else PoseIndex.RIGHT_FOOT_INDEX] = ankle + V3(-0.05f * inward, 0.1f, -0.35f)
        }

        val s = config.shoulderWidth * p.scale
        val cxH = config.centerX * aspect
        val hipZ = hipMid.z
        val vis = config.visibility
        return List(PoseIndex.COUNT) { i ->
            val v = pts[i]!!
            val occ = i in occluded
            val n = if (occ) 6f else 1f
            val xh = cxH + v.x * s + gauss() * config.noiseXY * n
            val y = config.hipY + v.y * s + gauss() * config.noiseXY * n
            val x = xh / aspect
            val z = ((v.z - hipZ) * s * config.zScale) / aspect + gauss() * config.noiseZ * n
            var vi = (vis - rnd.nextFloat() * 0.05f).coerceIn(0f, 1f)
            if (occ) vi = 0.1f + rnd.nextFloat() * 0.15f
            if (x < 0f || x > 1f || y < 0f || y > 1f) vi = min(vi, 0.2f)
            Landmark(x, y, z, vi, vi)
        }
    }

    companion object {
        fun smooth(t: Float): Float = t * t * (3 - 2 * t)
        fun easeOut(t: Float): Float = 1 - (1 - t) * (1 - t)

        /** Two-bone IK: elbow/knee position for root [a], end [c], bone lengths, bend toward [pole]. */
        fun ik(a: V3, c: V3, l1: Float, l2: Float, pole: V3): V3 {
            val dv = c - a
            val d = dv.len().coerceIn(1e-4f, l1 + l2 - 1e-4f)
            val n = dv.norm()
            val cosA = ((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d)).coerceIn(-1f, 1f)
            val along = l1 * cosA
            val perp = l1 * sqrt(max(0f, 1 - cosA * cosA))
            var pp = pole - n * pole.dot(n)
            if (pp.len() < 1e-4f) pp = V3(0f, 1f, 0f) - n * n.y
            return a + n * along + pp.norm() * perp
        }
    }
}
