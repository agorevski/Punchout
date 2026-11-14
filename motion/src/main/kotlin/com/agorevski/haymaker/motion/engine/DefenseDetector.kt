package com.agorevski.haymaker.motion.engine

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import kotlin.math.abs

/**
 * Defensive posture recognition relative to an adaptive neutral baseline.
 *
 * - DUCK: nose drops > duckEnter * torso below baseline (exit below duckExit) and shoulders drop too.
 * - SLIP_x: head+shoulder centre offset from hip centre moves > slipEnter S to the player's x side.
 * - WEAVE_x: duck combined with lateral offset > weaveLateral.
 * - HIGH_GUARD / BODY_GUARD: wrist placement relative to face / torso with bent, retracted arms.
 * Candidates must persist [MotionTuning.defenseEnterMs] to start and [MotionTuning.defenseExitMs] to end.
 */
class DefenseDetector(private val t: MotionTuning) {
    var current = DefenseType.NONE
        private set
    var currentConfidence = 0f
        private set

    private var initialized = false
    private var baseNoseY = 0f
    private var baseShY = 0f
    private var baseLat = 0f
    private var baseTorso = 0f
    private var pending = DefenseType.NONE
    private var pendingSince = 0L

    // last computed signals (debug)
    var drop = 0f; private set
    var shoulderDrop = 0f; private set
    var lateral = 0f; private set
    var highGuardCandidate = false; private set
    var bodyGuardCandidate = false; private set

    fun reset() {
        initialized = false
        current = DefenseType.NONE
        pending = DefenseType.NONE
    }

    /** Ends any active defense (e.g. tracking lost). */
    fun forceEnd(tNanos: Long, out: MutableList<CombatEvent>) {
        if (current != DefenseType.NONE) out += CombatEvent.DefenseEnded(tNanos, current)
        current = DefenseType.NONE
        pending = DefenseType.NONE
    }

    /**
     * @param leftDir +1 if the player's left side lies toward larger image x, else -1.
     * @param calmArms true when no punch is in progress (baseline may adapt).
     */
    fun update(
        tNanos: Long, dtSec: Float,
        noseX: Float, noseY: Float, shMidX: Float, shMidY: Float, hipMidX: Float, torso: Float,
        s: Float, leftDir: Float, calmArms: Boolean,
        left: ArmTracker, right: ArmTracker,
        highGuardBelowNose: Float,
        sensitivity: Float,
        out: MutableList<CombatEvent>,
    ) {
        val lat0 = (0.5f * (noseX + shMidX) - hipMidX)
        if (!initialized) {
            initialized = true
            baseNoseY = noseY; baseShY = shMidY; baseLat = lat0; baseTorso = torso
        }
        val ts = sensitivity.coerceIn(0.5f, 2f)
        val bt = baseTorso.coerceAtLeast(1e-3f)
        drop = (noseY - baseNoseY) / bt
        shoulderDrop = (shMidY - baseShY) / bt
        lateral = (lat0 - baseLat) / s * leftDir // + = toward player's left

        val ducked = if (current == DefenseType.DUCK || current == DefenseType.WEAVE_LEFT || current == DefenseType.WEAVE_RIGHT) {
            drop > t.duckExit * ts
        } else {
            drop > t.duckEnter * ts && shoulderDrop > t.duckShoulderMin * ts
        }
        val slipping = current == DefenseType.SLIP_LEFT || current == DefenseType.SLIP_RIGHT
        val slipThr = (if (slipping) t.slipExit else t.slipEnter) * ts

        // guards (both arms needed)
        highGuardCandidate = false; bodyGuardCandidate = false
        if (left.valid && right.valid && !left.isBusy && !right.isBusy) {
            val noseRel = (noseY - shMidY) / s // negative (nose above shoulder line)
            val noseRelX = (noseX - shMidX) / s
            val lim = highGuardBelowNose * ts
            highGuardCandidate = guardHigh(left, noseRel, noseRelX, lim) && guardHigh(right, noseRel, noseRelX, lim)
            val torsoS = torso / s
            bodyGuardCandidate = guardBody(left, torsoS) && guardBody(right, torsoS)
        }

        val candidate = when {
            ducked && abs(lateral) >= t.weaveLateral * ts ->
                if (lateral > 0) DefenseType.WEAVE_LEFT else DefenseType.WEAVE_RIGHT
            ducked -> DefenseType.DUCK
            abs(lateral) >= slipThr -> if (lateral > 0) DefenseType.SLIP_LEFT else DefenseType.SLIP_RIGHT
            highGuardCandidate -> DefenseType.HIGH_GUARD
            bodyGuardCandidate -> DefenseType.BODY_GUARD
            else -> DefenseType.NONE
        }

        if (candidate == current) {
            pending = current
        } else {
            if (candidate != pending) { pending = candidate; pendingSince = tNanos }
            val heldMs = (tNanos - pendingSince) / 1e6f
            val need = if (candidate == DefenseType.NONE) t.defenseExitMs else t.defenseEnterMs
            if (heldMs >= need) {
                if (current != DefenseType.NONE) out += CombatEvent.DefenseEnded(tNanos, current)
                current = candidate
                if (current != DefenseType.NONE) {
                    currentConfidence = confidenceFor(current, ts)
                    out += CombatEvent.DefenseStarted(tNanos, current, currentConfidence)
                }
            }
        }

        // Adapt the neutral baseline slowly while the player is upright, calm and not defending.
        if (current == DefenseType.NONE && calmArms && abs(drop) < 0.12f && abs(lateral) < 0.18f) {
            val a = Geometry.emaAlpha(dtSec, t.baselineTauSec)
            baseNoseY += (noseY - baseNoseY) * a
            baseShY += (shMidY - baseShY) * a
            baseLat += (lat0 - baseLat) * a
            baseTorso += (torso - baseTorso) * a
        }
    }

    /** Seed the baseline (e.g. from calibration, converted to aspect-corrected units). */
    fun seedBaseline(noseY: Float, shMidY: Float, lat: Float, torso: Float) {
        initialized = true
        baseNoseY = noseY; baseShY = shMidY; baseLat = lat; baseTorso = torso
    }

    private fun guardHigh(a: ArmTracker, noseRel: Float, noseRelX: Float, lim: Float): Boolean =
        a.y <= noseRel + lim && abs(a.x - noseRelX) <= t.guardMaxLateral && a.reach <= t.guardMaxReach &&
            a.y >= noseRel - 0.9f

    private fun guardBody(a: ArmTracker, torsoS: Float): Boolean =
        a.y >= t.bodyGuardMinBelowShoulder && a.y <= minOf(t.bodyGuardMaxBelowShoulder, torsoS * 1.15f) &&
            abs(a.x) <= t.bodyGuardMaxLateral && a.reach <= t.guardMaxReach && a.elbowAngle < 135f

    private fun confidenceFor(type: DefenseType, ts: Float): Float = when (type) {
        DefenseType.DUCK -> Geometry.clamp01(0.5f + (drop - t.duckEnter * ts))
        DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT -> Geometry.clamp01(0.5f + (drop - t.duckEnter * ts) * 0.5f + (abs(lateral) - t.weaveLateral * ts) * 0.5f)
        DefenseType.SLIP_LEFT, DefenseType.SLIP_RIGHT -> Geometry.clamp01(0.5f + (abs(lateral) - t.slipEnter * ts))
        DefenseType.HIGH_GUARD, DefenseType.BODY_GUARD -> 0.8f
        DefenseType.NONE -> 0f
    }
}
