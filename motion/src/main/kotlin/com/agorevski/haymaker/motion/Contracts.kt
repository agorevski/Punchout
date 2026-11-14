package com.agorevski.haymaker.motion

/*
 * SHARED CONTRACT for the motion-recognition engine. Other modules (:game, :app) depend on these
 * types. Additive changes are fine; do not rename/remove members without updating docs/CONTRACTS.md.
 *
 * Coordinate system: normalized image coordinates AFTER mirroring correction, i.e. the frame is
 * presented as the player sees themselves in a mirror. x in [0,1] increases to the image right,
 * y in [0,1] increases DOWNWARD, z is MediaPipe relative depth (smaller = closer to camera,
 * roughly same scale as x). "Left"/"Right" always refer to the PLAYER'S anatomical left/right
 * (MediaPipe landmark labels), never to screen side.
 */

/** One skeletal landmark. visibility/presence in [0,1]. */
data class Landmark(
    val x: Float,
    val y: Float,
    val z: Float,
    val visibility: Float = 1f,
    val presence: Float = 1f,
)

/** MediaPipe Pose 33-landmark indices (player's anatomical sides). */
object PoseIndex {
    const val NOSE = 0
    const val LEFT_EYE_INNER = 1; const val LEFT_EYE = 2; const val LEFT_EYE_OUTER = 3
    const val RIGHT_EYE_INNER = 4; const val RIGHT_EYE = 5; const val RIGHT_EYE_OUTER = 6
    const val LEFT_EAR = 7; const val RIGHT_EAR = 8
    const val MOUTH_LEFT = 9; const val MOUTH_RIGHT = 10
    const val LEFT_SHOULDER = 11; const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13; const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15; const val RIGHT_WRIST = 16
    const val LEFT_PINKY = 17; const val RIGHT_PINKY = 18
    const val LEFT_INDEX = 19; const val RIGHT_INDEX = 20
    const val LEFT_THUMB = 21; const val RIGHT_THUMB = 22
    const val LEFT_HIP = 23; const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25; const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27; const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29; const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31; const val RIGHT_FOOT_INDEX = 32
    const val COUNT = 33

    /** Bone pairs for drawing the skeleton overlay. */
    val BONES: List<Pair<Int, Int>> = listOf(
        LEFT_SHOULDER to RIGHT_SHOULDER, LEFT_HIP to RIGHT_HIP,
        LEFT_SHOULDER to LEFT_HIP, RIGHT_SHOULDER to RIGHT_HIP,
        LEFT_SHOULDER to LEFT_ELBOW, LEFT_ELBOW to LEFT_WRIST,
        RIGHT_SHOULDER to RIGHT_ELBOW, RIGHT_ELBOW to RIGHT_WRIST,
        LEFT_HIP to LEFT_KNEE, LEFT_KNEE to LEFT_ANKLE,
        RIGHT_HIP to RIGHT_KNEE, RIGHT_KNEE to RIGHT_ANKLE,
        LEFT_ANKLE to LEFT_FOOT_INDEX, RIGHT_ANKLE to RIGHT_FOOT_INDEX,
        NOSE to LEFT_EYE, NOSE to RIGHT_EYE, LEFT_EYE to LEFT_EAR, RIGHT_EYE to RIGHT_EAR,
    )
}

/**
 * One inference result. landmarks is empty when no person was detected.
 * timestampNanos = camera capture time (monotonic, System.nanoTime() domain).
 */
data class PoseFrame(
    val timestampNanos: Long,
    val landmarks: List<Landmark>,
    val imageWidth: Int,
    val imageHeight: Int,
    /** Time spent in pose inference for this frame. */
    val inferenceMs: Float = 0f,
    /** Mean image luma 0..255 if the camera pipeline measured it (for lighting diagnostics), else -1. */
    val meanLuma: Float = -1f,
) {
    val hasPerson: Boolean get() = landmarks.size >= PoseIndex.COUNT
}

enum class Hand { LEFT, RIGHT }

enum class PunchType { JAB, CROSS, HOOK, UPPERCUT, BODY }

enum class PunchTarget { HEAD, BODY }

enum class DefenseType { NONE, HIGH_GUARD, BODY_GUARD, SLIP_LEFT, SLIP_RIGHT, DUCK, WEAVE_LEFT, WEAVE_RIGHT }

enum class FootworkType { NONE, FORWARD, BACKWARD, LEFT, RIGHT }

/** Tracking quality as judged by the motion engine (with hysteresis). */
enum class TrackingState {
    /** Good full-body tracking; combat may run. */
    GOOD,
    /** Person visible but some needed landmarks occluded/low confidence (e.g. a wrist). Combat continues; affected limbs ignored. */
    DEGRADED,
    /** Tracking unreliable/lost; the game MUST pause and not penalize the player. */
    LOST,
}

/** Reasons surfaced to the user for positioning/tracking problems. */
enum class TrackingIssue {
    NO_PERSON, TOO_CLOSE, TOO_FAR, HEAD_OUT_OF_FRAME, FEET_OUT_OF_FRAME, ARMS_OUT_OF_FRAME,
    POOR_LIGHTING, CAMERA_TOO_HIGH, CAMERA_TOO_LOW, MOTION_BLUR, LOW_VISIBILITY, HIGH_LATENCY,
    OFF_CENTER,
}

/** Semantic combat events emitted by the engine. */
sealed interface CombatEvent {
    val timestampNanos: Long

    /**
     * A completed punch (emitted at/just after peak extension). Quality metrics are relative
     * gameplay proxies normalized roughly to [0,1] (may exceed 1 slightly for exceptional speed).
     */
    data class Punch(
        override val timestampNanos: Long,
        val hand: Hand,
        val type: PunchType,
        val target: PunchTarget,
        val speed: Float,
        val extension: Float,
        val rotation: Float,
        val technique: Float,
        val confidence: Float,
        /** Capture time when the punch motion started. */
        val startNanos: Long,
        /** Recognition latency: emit time minus peak capture time, ms (instrumentation). */
        val latencyMs: Float,
    ) : CombatEvent

    data class DefenseStarted(override val timestampNanos: Long, val type: DefenseType, val confidence: Float) : CombatEvent
    data class DefenseEnded(override val timestampNanos: Long, val type: DefenseType) : CombatEvent
    data class Footwork(override val timestampNanos: Long, val type: FootworkType, val amount: Float) : CombatEvent

    /** Emitted whenever a combo grows (count >= 2). sequence lists punches in the current combo. */
    data class Combo(override val timestampNanos: Long, val sequence: List<PunchType>, val count: Int) : CombatEvent

    data class TrackingChanged(override val timestampNanos: Long, val state: TrackingState, val issues: Set<TrackingIssue>) : CombatEvent
}

/** Continuous per-frame output of the engine. */
data class MotionUpdate(
    val timestampNanos: Long,
    val events: List<CombatEvent>,
    /** Currently held defensive posture (continuous state; game samples this when attacks land). */
    val defense: DefenseType,
    val tracking: TrackingState,
    val issues: Set<TrackingIssue>,
    /** Smoothed landmarks used by the engine (for overlay/diagnostics), empty if none. */
    val smoothed: List<Landmark>,
    /** Debug metrics for diagnostics screen (e.g. "lElbowAngle" -> 152.0). */
    val debug: Map<String, Float> = emptyMap(),
)

/**
 * Personalized geometric baselines. All distances normalized by shoulder width unless noted.
 * Must be serializable to JSON (kept as a plain data class of primitives).
 */
data class CalibrationProfile(
    val shoulderWidth: Float = 0.18f,        // in image-normalized units at calibration distance
    val torsoLength: Float = 0.30f,          // shoulder-mid to hip-mid, image units
    val leftArmLength: Float = 0.28f,        // shoulder->elbow->wrist sum, image units
    val rightArmLength: Float = 0.28f,
    val neutralNoseY: Float = 0.25f,
    val neutralShoulderMidX: Float = 0.5f,
    val neutralShoulderMidY: Float = 0.35f,
    val neutralHipMidX: Float = 0.5f,
    val neutralHipMidY: Float = 0.6f,
    val bodyHeight: Float = 0.8f,            // nose to ankles, image units
    val guardWristY: Float = 0.30f,          // typical wrist height in guard
    /** Sensitivity multiplier (1 = default); lower = easier to trigger. */
    val punchThresholdScale: Float = 1f,
    val defenseThresholdScale: Float = 1f,
    val calibrated: Boolean = false,
    /** Hip width (left hip to right hip), image units. */
    val hipWidth: Float = 0.13f,
    /** Typical wrist height in the relaxed fighting stance (image y). */
    val neutralWristY: Float = 0.33f,
    /** Measured duck depth: nose drop as a fraction of torso length (0 = not measured). */
    val duckDepth: Float = 0f,
)

/** The deterministic recognition engine. Not thread-safe; feed from a single thread. */
interface MotionEngine {
    var calibration: CalibrationProfile
    fun process(frame: PoseFrame): MotionUpdate
    fun reset()
}
