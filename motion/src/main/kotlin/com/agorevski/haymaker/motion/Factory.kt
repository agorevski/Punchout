package com.agorevski.haymaker.motion

/** Calibration progress for UI. */
data class CalibrationStatus(
    val step: CalibrationStep,
    /** 0..1 progress within the whole calibration. */
    val progress: Float,
    val instruction: String,
    val issues: Set<TrackingIssue>,
    val done: Boolean,
)

enum class CalibrationStep { POSITIONING, NEUTRAL_STANCE, GUARD, ARM_REACH, DUCK_DEPTH, COMPLETE }

/** Guided calibration; feed frames until status.done, then read result(). */
interface Calibrator {
    fun feed(frame: PoseFrame): CalibrationStatus
    fun result(): CalibrationProfile
    fun reset()
}

/** Stateless positioning/quality check used by camera-positioning screen and diagnostics. */
interface FrameQualityChecker {
    fun check(frame: PoseFrame): Set<TrackingIssue>
}

/** ENTRY POINT (implemented by :motion owner; stubs replaced). */
object Motion {
    fun createEngine(calibration: CalibrationProfile = CalibrationProfile()): MotionEngine =
        com.agorevski.haymaker.motion.engine.GeometricMotionEngine(calibration)
    fun createCalibrator(): Calibrator = com.agorevski.haymaker.motion.calibration.GuidedCalibrator()
    fun qualityChecker(): FrameQualityChecker = com.agorevski.haymaker.motion.quality.DefaultFrameQualityChecker()
}
