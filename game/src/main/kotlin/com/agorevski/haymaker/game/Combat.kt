package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.PunchType

val FightOutcome.playerWon: Boolean get() = this == FightOutcome.PLAYER_KO || this == FightOutcome.PLAYER_TKO
val FightOutcome.opponentWon: Boolean get() = this == FightOutcome.OPPONENT_KO || this == FightOutcome.OPPONENT_TKO

/** How open the opponent is when a player punch arrives. */
enum class OpponentOpening { NEUTRAL, COUNTER, RECOVERY, HIT_STUN, STUNNED, TIRED, TAUNTING }

/**
 * Arcade damage model. Recognition (a [CombatEvent.Punch] exists) is separate from effectiveness
 * (how much it does). Camera-derived speed/extension/rotation/technique are relative gameplay
 * proxies, not physical force. Imperfect technique still does at least [MIN_QUALITY] of base.
 */
object DamageModel {
    const val MIN_QUALITY = 0.75f
    const val MAX_QUALITY = 1.2f

    val baseDamage: Map<PunchType, Float> = mapOf(
        PunchType.JAB to 3.0f,
        PunchType.CROSS to 5.0f,
        PunchType.HOOK to 6.0f,
        PunchType.UPPERCUT to 7.5f,
        PunchType.BODY to 4.5f,
    )

    val staminaCost: Map<PunchType, Float> = mapOf(
        PunchType.JAB to 3f,
        PunchType.CROSS to 5f,
        PunchType.HOOK to 6f,
        PunchType.UPPERCUT to 7f,
        PunchType.BODY to 5f,
    )

    /** Technique proxy blend -> multiplier in [MIN_QUALITY, MAX_QUALITY]. */
    fun quality(p: CombatEvent.Punch): Float {
        fun c(v: Float) = v.coerceIn(0f, 1.2f)
        val rotWeight = when (p.type) {
            PunchType.JAB -> 0.05f
            PunchType.BODY -> 0.15f
            else -> 0.2f
        }
        val speedW = 0.4f - rotWeight / 2
        val extW = 0.3f - rotWeight / 2
        val q = c(p.speed) * speedW + c(p.extension) * extW + c(p.rotation) * rotWeight + c(p.technique) * 0.3f
        return (MIN_QUALITY + 0.45f * q).coerceIn(MIN_QUALITY, MAX_QUALITY)
    }

    /** Full damage below 30% stamina is reduced down to 50% at empty; punching is never blocked. */
    fun staminaFactor(staminaFraction: Float): Float {
        val f = staminaFraction.coerceIn(0f, 1f)
        return if (f >= 0.3f) 1f else 0.5f + 0.5f * (f / 0.3f)
    }

    /** combo = number of consecutive landed punches including this one. */
    fun comboMultiplier(combo: Int): Float = (1f + 0.08f * (combo - 1).coerceAtLeast(0)).coerceAtMost(1.5f)

    fun openingMultiplier(opening: OpponentOpening, recoveryVulnerability: Float = 1.25f): Float = when (opening) {
        // Probing punches into an alert opponent do modest damage; timing is where the big damage is.
        OpponentOpening.NEUTRAL -> 0.6f
        OpponentOpening.COUNTER -> 1.6f
        OpponentOpening.RECOVERY -> recoveryVulnerability
        OpponentOpening.HIT_STUN -> 0.8f
        OpponentOpening.STUNNED -> 1.3f
        OpponentOpening.TIRED -> 1.2f
        OpponentOpening.TAUNTING -> 1.5f
    }

    data class Result(val damage: Float, val critical: Boolean, val quality: Float)

    fun compute(
        punch: CombatEvent.Punch,
        opening: OpponentOpening,
        staminaFraction: Float,
        combo: Int,
        recoveryVulnerability: Float = 1.25f,
        targetMultiplier: Float = 1f,
    ): Result {
        val q = quality(punch)
        val critical = (opening == OpponentOpening.COUNTER && q >= 0.95f) ||
            (opening == OpponentOpening.STUNNED && q >= 1.0f) || opening == OpponentOpening.TAUNTING
        val dmg = (baseDamage[punch.type] ?: 3f) * q *
            openingMultiplier(opening, recoveryVulnerability) *
            staminaFactor(staminaFraction) *
            comboMultiplier(combo) *
            targetMultiplier *
            (if (critical) 1.15f else 1f)
        return Result(dmg, critical, q)
    }
}

enum class DefenseOutcome { PERFECT_DODGE, DODGED, BLOCKED, HIT, VOID }

/**
 * Resolves an opponent attack against what the player did around the impact frame.
 *
 * The four tracking situations required by the fairness spec are treated differently:
 *  1. Player failed to defend          -> tracking fine, no matching defense in window -> HIT.
 *  2. Recognition missed/late defense  -> mitigated by sampling a window from
 *     [FightEngine.DEFENSE_LOOKBACK_MS] before impact to [FightEngine.DEFENSE_GRACE_MS] after.
 *  3. Camera lost the player           -> handled before we get here: the engine pauses and
 *     cancels the in-flight attack; if motion data is merely missing at impact -> VOID.
 *  4. Individual landmarks occluded    -> tracking DEGRADED: a missing guard is given the benefit
 *     of the doubt (treated as a block with chip damage) because guards depend on wrist landmarks
 *     that are the first to disappear; dodges (head/torso) are still required.
 */
object DefenseResolver {
    fun resolve(
        attack: AttackDef,
        defensesInWindow: Collection<DefenseType>,
        perfectCandidates: Collection<DefenseType> = emptyList(),
        degraded: Boolean = false,
        dataMissing: Boolean = false,
    ): DefenseOutcome {
        if (dataMissing) return DefenseOutcome.VOID
        if (perfectCandidates.any { it in attack.correctDodges }) return DefenseOutcome.PERFECT_DODGE
        if (defensesInWindow.any { it in attack.correctDodges }) return DefenseOutcome.DODGED
        if (defensesInWindow.any { it in attack.blocks }) return DefenseOutcome.BLOCKED
        val anyRealDefense = defensesInWindow.any { it != DefenseType.NONE }
        if (degraded && !anyRealDefense && attack.blocks.isNotEmpty()) return DefenseOutcome.BLOCKED
        return DefenseOutcome.HIT
    }
}
