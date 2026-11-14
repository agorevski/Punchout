package com.agorevski.haymaker.motion.engine

/**
 * All tunable thresholds of the geometric recognition engine. Distances are in units of the
 * player's (live, smoothed) shoulder width "S" unless stated; speeds in S per second; durations
 * in milliseconds. See motion/README.md for a discussion of each knob.
 */
data class MotionTuning(
    // ---- Landmark smoothing (One Euro filter) ----
    val xyMinCutoffHz: Float = 2.0f,
    /** Speed coefficient, per (S/s): cutoff = minCutoff + beta * speed. */
    val xyBeta: Float = 1.2f,
    val zMinCutoffHz: Float = 1.0f,
    val zBeta: Float = 0.8f,
    val derivativeCutoffHz: Float = 4.0f,
    /** Landmark visibility below which a landmark is considered unusable. */
    val minVisibility: Float = 0.5f,
    /** Visibility below which a landmark's filtered position is held instead of updated. */
    val holdVisibility: Float = 0.2f,
    /** A gap between frames longer than this resets filters / velocity history. */
    val resetGapMs: Float = 250f,

    // ---- Tracking state hysteresis ----
    val lostEnterMs: Float = 300f,
    val lostExitMs: Float = 700f,
    val degradedHysteresisMs: Float = 150f,
    val highLatencyGapMs: Float = 200f,
    val highLatencyInferenceMs: Float = 100f,

    // ---- Punch kinematics ----
    /** Weight of MediaPipe z vs. 2D foreshortening when estimating wrist depth (0..1). */
    val depthWeightMediaPipe: Float = 0.5f,
    /** Weight of the depth axis in wrist speed. */
    val depthVelocityWeight: Float = 0.8f,
    val punchStartSpeed: Float = 2.5f,
    val punchMinPeakSpeed: Float = 3.2f,
    /** Peak is declared when speed falls below this fraction of the max speed seen. */
    val punchPeakSpeedRatio: Float = 0.35f,
    val punchMaxDurationMs: Float = 700f,
    val punchMinDurationMs: Float = 50f,
    val straightMinForward: Float = 0.28f,
    /** Straight punches must end extended: reach fraction (or elbow >= 115 deg). */
    val straightMinReach: Float = 0.62f,
    /** Body drive: minimum downward wrist travel (S). */
    val bodyMinDrop: Float = 0.5f,
    val hookMinInward: Float = 0.45f,
    val uppercutMinUp: Float = 0.50f,
    /** Imperfect punches: minimum dominant-axis displacement for the fallback classification. */
    val fallbackMinDisplacement: Float = 0.6f,
    val fallbackMinPeakSpeed: Float = 5.0f,
    /** Re-arm only after the wrist came back this fraction of the way from the peak to its rest (guard) position. */
    val retractFraction: Float = 0.5f,
    val recoverySpeed: Float = 2.5f,
    val recoveryTimeoutMs: Float = 4000f,
    /** Wrist peak lower than shoulderLine + this * torso => BODY target. */
    val bodyTargetTorsoFraction: Float = 0.45f,
    /** Fallback when stance is square: rotation (deg) above which a straight is a CROSS. */
    val crossRotationDeg: Float = 10f,
    /** |lead signal| above which the lead hand is considered known. */
    val leadThreshold: Float = 0.10f,
    val leadTauSec: Float = 1.5f,
    val warmupFrames: Int = 3,

    // ---- Defense ----
    /** Duck: nose drop as fraction of baseline torso length (enter / exit). */
    val duckEnter: Float = 0.40f,
    val duckExit: Float = 0.22f,
    val duckShoulderMin: Float = 0.20f,
    /** Slip: lateral head/shoulder offset relative to hips, in S (enter / exit). */
    val slipEnter: Float = 0.45f,
    val slipExit: Float = 0.30f,
    val weaveLateral: Float = 0.28f,
    /** High guard: both wrists no lower than nose + this (S). */
    val highGuardBelowNose: Float = 0.22f,
    val guardMaxLateral: Float = 0.8f,
    val bodyGuardMinBelowShoulder: Float = 0.40f,
    val bodyGuardMaxBelowShoulder: Float = 1.6f,
    val bodyGuardMaxLateral: Float = 0.5f,
    val guardMaxReach: Float = 0.78f,
    val defenseEnterMs: Float = 60f,
    val defenseExitMs: Float = 90f,
    val baselineTauSec: Float = 2.5f,
    val scaleTauSec: Float = 1.5f,

    // ---- Combos ----
    val comboGapMs: Float = 800f,

    // ---- Footwork (optional) ----
    val footworkEnabled: Boolean = true,
    val footworkLateral: Float = 0.7f,
    val footworkScaleRatio: Float = 0.12f,
    val footworkCooldownMs: Float = 600f,
    val footworkTauSec: Float = 3f,
)
