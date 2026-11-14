package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.FootworkType
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingState

/**
 * Tracking state with hysteresis. LOST is entered after [MotionTuning.lostEnterMs] of continuously
 * bad frames (or immediately after a frame gap that long) and left only after
 * [MotionTuning.lostExitMs] of continuously good frames. The engine starts LOST.
 */
class TrackingMonitor(private val t: MotionTuning) {
    var state = TrackingState.LOST
        private set
    private var badSince = -1L
    private var goodSince = -1L
    private var degradedSince = -1L
    private var cleanSince = -1L
    private var goodFrames = 0

    fun reset() {
        state = TrackingState.LOST
        badSince = -1L; goodSince = -1L; degradedSince = -1L; cleanSince = -1L; goodFrames = 0
    }

    /**
     * @param coreOk person present and core landmarks (nose, shoulders, hips) reliable.
     * @param limbsOk all arm landmarks reliable.
     * @param gapNanos time since the previous frame (0 for the first frame).
     * @param acquireOk strict plausibility of the skeleton; only consulted while LOST.
     */
    fun update(tNanos: Long, coreOk: Boolean, limbsOk: Boolean, gapNanos: Long, acquireOk: Boolean = true): TrackingState {
        val gapMs = gapNanos / 1e6f
        if (gapMs >= t.lostEnterMs) {
            // We were blind for the whole gap: treat as a long bad period.
            if (state != TrackingState.LOST) state = TrackingState.LOST
            goodSince = -1L; goodFrames = 0
            badSince = tNanos - gapNanos
        }
        if (!coreOk || (state == TrackingState.LOST && !acquireOk)) {
            goodSince = -1L; goodFrames = 0
            if (badSince < 0) badSince = tNanos
            if (state != TrackingState.LOST && (tNanos - badSince) / 1e6f >= t.lostEnterMs) state = TrackingState.LOST
            return state
        }
        badSince = -1L
        if (state == TrackingState.LOST) {
            if (goodSince < 0) goodSince = tNanos
            goodFrames++
            if ((tNanos - goodSince) / 1e6f >= t.lostExitMs && goodFrames >= t.lostExitFrames) {
                state = if (limbsOk) TrackingState.GOOD else TrackingState.DEGRADED
                degradedSince = -1L; cleanSince = -1L
            }
            return state
        }
        if (!limbsOk) {
            cleanSince = -1L
            if (degradedSince < 0) degradedSince = tNanos
            if (state == TrackingState.GOOD && (tNanos - degradedSince) / 1e6f >= t.degradedHysteresisMs) state = TrackingState.DEGRADED
        } else {
            degradedSince = -1L
            if (cleanSince < 0) cleanSince = tNanos
            if (state == TrackingState.DEGRADED && (tNanos - cleanSince) / 1e6f >= t.degradedHysteresisMs) state = TrackingState.GOOD
        }
        return state
    }
}

/** Temporal combo builder: punches separated by at most [MotionTuning.comboGapMs]. */
class ComboTracker(private val t: MotionTuning) {
    private val seq = ArrayList<PunchType>(8)
    private var lastT = Long.MIN_VALUE

    val current: List<PunchType> get() = seq

    fun reset() { seq.clear(); lastT = Long.MIN_VALUE }

    fun onPunch(tNanos: Long, type: PunchType, out: MutableList<CombatEvent>) {
        if (lastT == Long.MIN_VALUE || (tNanos - lastT) / 1e6f > t.comboGapMs) seq.clear()
        seq += type
        lastT = tNanos
        if (seq.size >= 2) out += CombatEvent.Combo(tNanos, seq.toList(), seq.size)
    }

    fun tick(tNanos: Long) {
        if (seq.isNotEmpty() && (tNanos - lastT) / 1e6f > t.comboGapMs) seq.clear()
    }
}

/**
 * Optional footwork: hip-centre lateral displacement and apparent body size change relative to a
 * slowly adapting baseline. Rate limited; re-baselines after each event.
 */
class FootworkDetector(private val t: MotionTuning) {
    private var init = false
    private var baseHipX = 0f
    private var baseSize = 0f
    private var fastSize = 0f
    private var lastEvent = Long.MIN_VALUE

    var lateral = 0f; private set
    var sizeRatio = 1f; private set

    fun reset() { init = false; lastEvent = Long.MIN_VALUE }

    fun update(
        tNanos: Long, dtSec: Float, hipMidX: Float, size: Float, s: Float, leftDir: Float, calm: Boolean,
        out: MutableList<CombatEvent>,
    ) {
        if (!init) { init = true; baseHipX = hipMidX; baseSize = size; fastSize = size; return }
        fastSize += (size - fastSize) * Geometry.emaAlpha(dtSec, 0.15f)
        lateral = (hipMidX - baseHipX) / s * leftDir
        sizeRatio = fastSize / baseSize.coerceAtLeast(1e-4f)
        if (!t.footworkEnabled) return
        val cooled = lastEvent == Long.MIN_VALUE || (tNanos - lastEvent) / 1e6f >= t.footworkCooldownMs
        if (calm && cooled) {
            val type = when {
                lateral >= t.footworkLateral -> FootworkType.LEFT
                lateral <= -t.footworkLateral -> FootworkType.RIGHT
                sizeRatio >= 1f + t.footworkScaleRatio -> FootworkType.FORWARD
                sizeRatio <= 1f / (1f + t.footworkScaleRatio) -> FootworkType.BACKWARD
                else -> FootworkType.NONE
            }
            if (type != FootworkType.NONE) {
                val amount = when (type) {
                    FootworkType.LEFT, FootworkType.RIGHT -> kotlin.math.abs(lateral)
                    else -> kotlin.math.abs(sizeRatio - 1f)
                }
                out += CombatEvent.Footwork(tNanos, type, amount)
                lastEvent = tNanos
                baseHipX = hipMidX; baseSize = fastSize
                return
            }
        }
        if (calm) {
            val a = Geometry.emaAlpha(dtSec, t.footworkTauSec)
            baseHipX += (hipMidX - baseHipX) * a
            baseSize += (fastSize - baseSize) * a
        }
    }
}
