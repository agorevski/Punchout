package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.pixelart.OpponentPose

/*
 * Reusable, data-driven opponent behavior framework.
 *
 * Every opponent is described by an [OpponentBehavior]: a library of [AttackDef]s, weighted
 * [AttackPattern]s (scripted sequences, conditional on round / health / difficulty / knockdowns),
 * a [DefenseProfile] (guard stance, block/dodge tendencies, counter-punching), stamina, taunts,
 * vulnerability rules and optional [Gimmick]s. The fight engine interprets this data; no opponent
 * has bespoke engine code, so adding a fighter is purely a content change (see game/README.md).
 *
 * SIDE CONVENTION: [AttackDef.side] is the OPPONENT'S anatomical hand. Fighters face each other,
 * so the opponent's LEFT hand arrives on the PLAYER'S RIGHT side. Moving "away" from an opponent
 * left-hand hook therefore means the player slips/weaves to THEIR LEFT (DefenseType.SLIP_LEFT,
 * which motion reports in the player's anatomical frame).
 */

enum class AttackKind { JAB, STRAIGHT, HOOK, UPPERCUT, BODY, OVERHEAD, SPECIAL }

enum class GuardStance { HIGH, LOW, NONE }

/** One telegraphed opponent attack. Times are NORMAL-difficulty values; difficulty scales them. */
data class AttackDef(
    val id: String,
    val name: String,
    val kind: AttackKind,
    /** Opponent's hand; null for two-handed/center attacks. */
    val side: Hand?,
    val low: Boolean,
    /** Wind-up duration before the impact frame. */
    val telegraphMs: Long,
    val windupPose: OpponentPose,
    val strikePose: OpponentPose,
    val damage: Float,
    /** Vulnerable recovery after the attack (guard down). */
    val recoveryMs: Long,
    /** Player defenses that fully avoid the attack. */
    val correctDodges: Set<DefenseType>,
    /** Player guards that block the attack (chip damage only). Empty = unblockable. */
    val blocks: Set<DefenseType>,
    val chipFactor: Float = 0.15f,
    val signature: Boolean = false,
    val staminaCost: Float = 6f,
    /**
     * Telegraph fraction window [counterOpenFraction, counterCloseFraction) in which a player punch
     * is a counter-hit. Outside it (or if open >= close) the opponent's guard is still up. Quick
     * jabs/straights/body shots have no counter window: dodge them and punish the recovery.
     */
    val counterOpenFraction: Float = 0.45f,
    val counterCloseFraction: Float = 0.75f,
    val counterStunMs: Long = 1200,
    /** Whether a counter during the telegraph cancels this attack. */
    val interruptible: Boolean = true,
    /** Damage multiplier for player punches landed during this attack's recovery. */
    val recoveryVulnerability: Float = 1.25f,
    /** How long the strike pose is held after impact. */
    val strikeMs: Long = 180,
)

/** One step in a scripted sequence. [feint] steps telegraph and then cancel without impact. */
data class AttackStep(val attackId: String, val gapBeforeMs: Long = 0, val feint: Boolean = false)

data class AttackPattern(
    val id: String,
    val steps: List<AttackStep>,
    val weight: Int = 1,
    /** Rounds where this pattern may be chosen (bosses swap patterns between rounds). */
    val rounds: IntRange = 1..99,
    /** Opponent health fraction range where the pattern is eligible. */
    val minHealth: Float = 0f,
    val maxHealth: Float = 1f,
    val minDifficulty: Difficulty = Difficulty.EASY,
    /** Only usable once the opponent has been knocked down at least once. */
    val afterKnockdown: Boolean = false,
)

data class DefenseProfile(
    val stance: GuardStance = GuardStance.HIGH,
    /** Probability of blocking a head punch when guard is HIGH (body when LOW) in neutral. */
    val blockGuarded: Float = 0.6f,
    /** Probability of blocking a punch to the unguarded zone (low = learnable weakness). */
    val blockUnguarded: Float = 0.05f,
    /** Probability of slipping a neutral punch entirely. */
    val dodge: Float = 0.05f,
    /** After this many consecutive landed neutral punches, the opponent covers up. */
    val flurryLimit: Int = 4,
    /** Chance to launch a counter pattern right after covering up / blocking. */
    val counterPunch: Float = 0f,
    val counterPatternId: String? = null,
    /** Switch guard stance HIGH<->LOW every N ms (0 = never). */
    val stanceSwitchMs: Long = 0,
    /** While true, neutral punches never land: must counter, punish recovery, stun or tire them. */
    val shellInNeutral: Boolean = false,
    /** After this many consecutive neutral hits to the open zone, shift guard to cover it (0 = never). */
    val adaptAfter: Int = 0,
)

data class StaminaProfile(
    val max: Float = 100f,
    val regenPerSec: Float = 7f,
    /** Exhausted (vulnerable) phase length when stamina hits zero. */
    val tiredMs: Long = 2500,
)

data class TauntProfile(
    /** Chance per second of taunting while idle in neutral. */
    val chancePerSec: Float = 0.04f,
    val durationMs: Long = 1400,
    /** Chance to taunt after the player whiffs. */
    val onPlayerWhiff: Float = 0.25f,
    /** Health healed if a taunt completes unpunished (HEAL_ON_TAUNT gimmick). */
    val heal: Float = 0f,
)

/** Special rules layered on top of the data model; each is interpreted by the engine. */
enum class Gimmick {
    /** Below 35% health: faster idle and slightly faster (still fair) telegraphs. */
    ENRAGE,
    /** Once per fight, regain 25% health when first dropping below 20%. */
    SECOND_WIND,
    /** Completed (unpunished) taunts heal [TauntProfile.heal]. */
    HEAL_ON_TAUNT,
    /** Very passive in round 1. */
    SLOW_STARTER,
    /** Attacks cost double stamina: gets tired often (and is wide open while tired). */
    STAMINA_HOG,
    /** Answers the player's favourite punch type with a matching attack. */
    MIMIC,
    /** Neutral shell drops for a window after the signature attack's recovery. */
    OPENS_AFTER_SIGNATURE,
    /** Gets faster each round. */
    ESCALATES,
    /** Can absorb punches while winding up (counter-hits deal damage but do not interrupt). */
    SUPER_ARMOR,
}

data class OpponentBehavior(
    val id: String,
    val maxHealth: Float,
    val attacks: List<AttackDef>,
    val patterns: List<AttackPattern>,
    /** Neutral wait between patterns (NORMAL difficulty). */
    val idleMinMs: Long = 1200,
    val idleMaxMs: Long = 2200,
    val defense: DefenseProfile = DefenseProfile(),
    val stamina: StaminaProfile = StaminaProfile(),
    val taunt: TauntProfile = TauntProfile(),
    /** Number of times the opponent can get up from a knockdown before staying down. */
    val getUps: Int = 2,
    /** Feint tendency multiplier applied to the difficulty feint chance. */
    val feintTendency: Float = 1f,
    val gimmicks: Set<Gimmick> = emptySet(),
    /** Per punch-type damage multipliers (e.g. armored body). */
    val damageTaken: Map<PunchType, Float> = emptyMap(),
    /** Per target multipliers (e.g. glass jaw). */
    val targetDamageTaken: Map<PunchTarget, Float> = emptyMap(),
    /** Ms the neutral shell stays open after the signature recovery (OPENS_AFTER_SIGNATURE). */
    val openWindowMs: Long = 2500,
) {
    fun attack(id: String): AttackDef = attacks.first { it.id == id }

    /** Structural validity check used by tests and content tooling. */
    fun validate(): List<String> {
        val errs = mutableListOf<String>()
        val ids = attacks.map { it.id }
        if (ids.toSet().size != ids.size) errs += "$id: duplicate attack ids"
        if (patterns.isEmpty()) errs += "$id: no patterns"
        patterns.forEach { p ->
            if (p.steps.isEmpty()) errs += "$id/${p.id}: empty pattern"
            p.steps.forEach { s -> if (s.attackId !in ids) errs += "$id/${p.id}: unknown attack ${s.attackId}" }
        }
        attacks.forEach { a ->
            if (a.correctDodges.isEmpty() && a.blocks.isEmpty()) errs += "$id/${a.id}: undefendable attack"
            if (a.telegraphMs < MIN_TELEGRAPH_MS) errs += "$id/${a.id}: telegraph below fairness floor"
        }
        if (attacks.none { it.signature }) errs += "$id: no signature attack"
        defense.counterPatternId?.let { cp -> if (patterns.none { it.id == cp }) errs += "$id: unknown counter pattern $cp" }
        if (patterns.none { it.minDifficulty == Difficulty.EASY && it.rounds.first <= 1 && it.minHealth <= 0f && !it.afterKnockdown && it.maxHealth >= 1f })
            errs += "$id: no always-eligible base pattern"
        return errs
    }
}

/** Fairness floor: no telegraph (after difficulty scaling) may be shorter than this. */
const val MIN_TELEGRAPH_MS = 380L

/**
 * Difficulty changes pattern complexity, timing windows, feints and reactions, not just numbers.
 */
data class DifficultyTuning(
    val telegraphScale: Float,
    val recoveryScale: Float,
    val idleScale: Float,
    /** Patterns longer than this are truncated. */
    val maxPatternSteps: Int,
    val feintChance: Float,
    /** Multiplier on opponent block/dodge probabilities. */
    val reaction: Float,
    val damageScale: Float,
    val healthScale: Float,
    /** Multiplier on stun / counter windows the player gets. */
    val windowScale: Float,
    val scoreMultiplier: Float,
)

fun Difficulty.tuning(): DifficultyTuning = when (this) {
    Difficulty.EASY -> DifficultyTuning(1.35f, 1.35f, 1.3f, 2, 0f, 0.6f, 0.7f, 0.85f, 1.3f, 0.75f)
    Difficulty.NORMAL -> DifficultyTuning(1.0f, 1.0f, 1.0f, 3, 0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f)
    Difficulty.HARD -> DifficultyTuning(0.85f, 0.85f, 0.8f, 4, 0.12f, 1.2f, 1.15f, 1.1f, 0.85f, 1.5f)
    Difficulty.EXPERT -> DifficultyTuning(0.72f, 0.72f, 0.65f, 6, 0.22f, 1.35f, 1.3f, 1.2f, 0.72f, 2.0f)
}

/** Effective telegraph for an attack at a difficulty (never below the fairness floor). */
fun AttackDef.effectiveTelegraphMs(difficulty: Difficulty, extraScale: Float = 1f): Long =
    maxOf(MIN_TELEGRAPH_MS, (telegraphMs * difficulty.tuning().telegraphScale * extraScale).toLong())

/** Patterns usable at a difficulty (complexity grows with difficulty). */
fun OpponentBehavior.patternsFor(difficulty: Difficulty): List<AttackPattern> =
    patterns.filter { it.minDifficulty.ordinal <= difficulty.ordinal }

/** Builders for standard attacks with correct player-relative defenses. */
object Attacks {
    /** Player defenses that move AWAY from an attack thrown with the opponent's [hand]. */
    fun away(hand: Hand): Set<DefenseType> = when (hand) {
        Hand.LEFT -> setOf(DefenseType.SLIP_LEFT, DefenseType.WEAVE_LEFT)
        Hand.RIGHT -> setOf(DefenseType.SLIP_RIGHT, DefenseType.WEAVE_RIGHT)
    }

    private val allSlips = setOf(DefenseType.SLIP_LEFT, DefenseType.SLIP_RIGHT, DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT)
    private fun tele(h: Hand) = if (h == Hand.LEFT) OpponentPose.TELEGRAPH_LEFT else OpponentPose.TELEGRAPH_RIGHT
    private fun high(h: Hand) = if (h == Hand.LEFT) OpponentPose.PUNCH_LEFT_HIGH else OpponentPose.PUNCH_RIGHT_HIGH
    private fun lowPose(h: Hand) = if (h == Hand.LEFT) OpponentPose.PUNCH_LEFT_LOW else OpponentPose.PUNCH_RIGHT_LOW
    private fun tag(h: Hand) = if (h == Hand.LEFT) "l" else "r"

    /** Quick straight: slip either way or duck; high guard blocks. */
    fun jab(hand: Hand, telegraphMs: Long = 650, damage: Float = 5f, id: String = "jab_${tag(hand)}", name: String = "Jab") =
        AttackDef(id, name, AttackKind.JAB, hand, false, telegraphMs, tele(hand), high(hand), damage, 380,
            allSlips + DefenseType.DUCK, setOf(DefenseType.HIGH_GUARD), 0.1f, staminaCost = 3f, counterOpenFraction = 1f, counterStunMs = 700)

    fun straight(hand: Hand, telegraphMs: Long = 800, damage: Float = 8f, id: String = "straight_${tag(hand)}", name: String = "Straight") =
        AttackDef(id, name, AttackKind.STRAIGHT, hand, false, telegraphMs, tele(hand), high(hand), damage, 550,
            allSlips + DefenseType.DUCK, setOf(DefenseType.HIGH_GUARD), 0.15f, staminaCost = 5f, counterOpenFraction = 1f)

    /** Hook: slip/weave AWAY from the hand or duck under; high guard blocks. */
    fun hook(hand: Hand, telegraphMs: Long = 900, damage: Float = 10f, id: String = "hook_${tag(hand)}", name: String = "Hook") =
        AttackDef(id, name, AttackKind.HOOK, hand, false, telegraphMs, tele(hand), high(hand), damage, 650,
            away(hand) + DefenseType.DUCK, setOf(DefenseType.HIGH_GUARD), 0.2f, staminaCost = 7f)

    /** Uppercut: must be slipped (either side); ducking walks into it. High guard only partially blocks. */
    fun uppercut(hand: Hand, telegraphMs: Long = 1000, damage: Float = 14f, id: String = "upper_${tag(hand)}", name: String = "Uppercut") =
        AttackDef(id, name, AttackKind.UPPERCUT, hand, false, telegraphMs, OpponentPose.TELEGRAPH_UPPER, OpponentPose.UPPERCUT, damage, 850,
            setOf(DefenseType.SLIP_LEFT, DefenseType.SLIP_RIGHT), setOf(DefenseType.HIGH_GUARD), 0.35f, staminaCost = 9f, counterStunMs = 1500,
            counterOpenFraction = 0.4f)

    /** Body shot: body guard blocks; slipping away works; ducking does not. */
    fun body(hand: Hand, telegraphMs: Long = 850, damage: Float = 8f, id: String = "body_${tag(hand)}", name: String = "Body Shot") =
        AttackDef(id, name, AttackKind.BODY, hand, true, telegraphMs, tele(hand), lowPose(hand), damage, 600,
            away(hand), setOf(DefenseType.BODY_GUARD), 0.1f, staminaCost = 6f, counterOpenFraction = 1f)

    /** Overhand: comes down from above; slip it, ducking or guarding is risky (heavy chip). */
    fun overhead(hand: Hand, telegraphMs: Long = 1100, damage: Float = 15f, id: String = "overhand_${tag(hand)}", name: String = "Overhand") =
        AttackDef(id, name, AttackKind.OVERHEAD, hand, false, telegraphMs, OpponentPose.TELEGRAPH_SPECIAL, high(hand), damage, 900,
            allSlips, setOf(DefenseType.HIGH_GUARD), 0.45f, staminaCost = 10f, counterOpenFraction = 0.4f, counterCloseFraction = 0.7f)

    /** Wide two-handed sweep: only a duck avoids it, guard takes heavy chip. */
    fun sweep(telegraphMs: Long = 1200, damage: Float = 16f, id: String = "sweep", name: String = "Haymaker Sweep") =
        AttackDef(id, name, AttackKind.SPECIAL, null, false, telegraphMs, OpponentPose.TELEGRAPH_SPECIAL, OpponentPose.SPECIAL, damage, 1000,
            setOf(DefenseType.DUCK, DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT), setOf(DefenseType.HIGH_GUARD), 0.5f, staminaCost = 12f)

    fun signature(base: AttackDef, id: String, name: String, telegraphMs: Long = base.telegraphMs + 400, damage: Float = base.damage * 1.7f, recoveryMs: Long = 1500) =
        base.copy(id = id, name = name, telegraphMs = telegraphMs, damage = damage, recoveryMs = recoveryMs, signature = true,
            windupPose = OpponentPose.TELEGRAPH_SPECIAL, chipFactor = maxOf(base.chipFactor, 0.35f), staminaCost = base.staminaCost * 2,
            counterStunMs = 2000, recoveryVulnerability = 1.5f, counterOpenFraction = 0.5f, counterCloseFraction = 0.72f)
}

fun steps(vararg ids: String, gap: Long = 250): List<AttackStep> = ids.mapIndexed { i, s ->
    val feint = s.startsWith("~")
    AttackStep(s.removePrefix("~"), if (i == 0) 0 else gap, feint)
}
