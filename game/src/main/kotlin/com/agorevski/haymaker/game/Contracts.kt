package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.pixelart.ArenaStyle
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PlayerPose

/*
 * SHARED CONTRACT for the fight engine and game content. Pure Kotlin. :app renders FightSnapshot,
 * plays audio/haptics for FightEvent, and feeds MotionUpdate each tick. Additive changes OK.
 */

enum class Difficulty { EASY, NORMAL, HARD, EXPERT }

enum class GameMode { CAREER, ARCADE, TRAINING, EXHIBITION }

/** Static definition of an original opponent (content lives in OpponentRoster). */
data class OpponentProfile(
    val id: String,
    val name: String,
    val nickname: String,
    val hometown: String,
    val bio: String,
    val style: String,               // short fighting-style description
    val look: BoxerLook,
    val arena: ArenaStyle,
    val league: Int,                 // 0-based league index for career
    val difficultyRating: Int,       // 1..10
    val introLine: String,
    val taunts: List<String>,
    val victoryLine: String,         // said when opponent beats the player
    val defeatLine: String,          // said when opponent is KO'd
    val signatureMove: String,
    val vulnerabilityHint: String,   // shown in pre-fight scouting card
    val isBoss: Boolean = false,
)

/** Player-selectable original archetype. Archetypes are cosmetic (no stat advantages). */
data class PlayerArchetype(val id: String, val name: String, val description: String, val look: BoxerLook)

enum class FightPhase { INTRO, ROUND_START, FIGHTING, KNOCKDOWN_COUNT, ROUND_BREAK, TRACKING_PAUSE, USER_PAUSE, ENDED }

/**
 * Fight result, prefixed by the WINNER: PLAYER_KO = the player knocked the opponent out;
 * OPPONENT_TKO = the opponent won by TKO (player suffered 3 knockdowns in a round).
 * See [playerWon] / [opponentWon] helpers in Outcomes.kt.
 */
enum class FightOutcome { NONE, PLAYER_KO, PLAYER_TKO, OPPONENT_KO, OPPONENT_TKO, DRAW, ABANDONED }

data class FighterStatus(
    val health: Float,        // 0..maxHealth
    val maxHealth: Float,
    val stamina: Float,       // 0..maxStamina
    val maxStamina: Float,
    val knockdownsThisRound: Int,
    val knockdownsTotal: Int,
)

/** Telegraph hint for the incoming opponent attack so the renderer/HUD can show it. */
data class Telegraph(val attackName: String, val side: Hand?, val low: Boolean, val progress: Float, val isSignature: Boolean)

/** Immutable view of the fight for rendering; produced every tick. */
data class FightSnapshot(
    val phase: FightPhase,
    val round: Int,
    val maxRounds: Int,
    val roundTimeLeftMs: Long,
    val player: FighterStatus,
    val opponent: FighterStatus,
    val playerPose: PlayerPose,
    val playerPoseFrame: Int,
    val opponentPose: OpponentPose,
    val opponentPoseFrame: Int,
    /** Horizontal opponent offset in [-1,1] for dodges/footwork; vertical bob in [-1,1]. */
    val opponentOffsetX: Float,
    val opponentOffsetY: Float,
    val telegraph: Telegraph?,
    val comboCount: Int,
    val score: Long,
    val countdownNumber: Int?,         // knockdown count 1..10, null otherwise
    val tauntText: String?,            // speech bubble text if opponent is taunting
    val announcerText: String?,        // big banner text ("ROUND 1", "FIGHT!", "KNOCKDOWN!")
    val pauseReason: String?,          // why the fight paused (tracking issues), null otherwise
    val outcome: FightOutcome,
    val canRestartRound: Boolean,
)

/** Discrete happenings for audio/haptics/effects. */
sealed interface FightEvent {
    data class PlayerPunchLanded(val type: PunchType, val hand: Hand, val damage: Float, val counter: Boolean, val critical: Boolean) : FightEvent
    data class PlayerPunchBlocked(val type: PunchType, val hand: Hand) : FightEvent
    data class PlayerPunchWhiffed(val type: PunchType, val hand: Hand) : FightEvent
    data class OpponentAttackStarted(val attackName: String, val isSignature: Boolean) : FightEvent
    data class OpponentPunchLanded(val damage: Float, val heavy: Boolean) : FightEvent
    data class OpponentPunchBlocked(val chipDamage: Float) : FightEvent
    data class OpponentPunchDodged(val perfect: Boolean) : FightEvent
    data class Combo(val count: Int) : FightEvent
    data class Knockdown(val playerDown: Boolean) : FightEvent
    data class CountTick(val number: Int) : FightEvent
    data class GotUp(val player: Boolean) : FightEvent
    data class RoundStarted(val round: Int) : FightEvent
    data class RoundEnded(val round: Int) : FightEvent
    data class Taunt(val text: String) : FightEvent
    data class FightEnded(val outcome: FightOutcome) : FightEvent
    data class TrackingPaused(val reason: String) : FightEvent
    data object TrackingResumed : FightEvent
}

/** Detailed per-fight statistics for results screens and saves. */
data class FightStats(
    val punchesThrown: Map<PunchType, Int> = emptyMap(),
    val punchesLanded: Map<PunchType, Int> = emptyMap(),
    val punchesBlocked: Int = 0,
    val maxCombo: Int = 0,
    val knockdownsScored: Int = 0,
    val knockdownsSuffered: Int = 0,
    val attacksDodged: Int = 0,
    val attacksBlocked: Int = 0,
    val hitsTaken: Int = 0,
    val damageDealt: Float = 0f,
    val damageTaken: Float = 0f,
    val fightDurationMs: Long = 0,
    val trackingPauses: Int = 0,
    val score: Long = 0,
)

data class FightConfig(
    val opponent: OpponentProfile,
    val playerLook: BoxerLook,
    val difficulty: Difficulty,
    val mode: GameMode,
    val rounds: Int = 3,
    val roundLengthMs: Long = 120_000,
    val seed: Long = 0,
    /** Optional behavior override (tests/tools); defaults to OpponentRoster.behaviorFor(opponent). */
    val behaviorOverride: OpponentBehavior? = null,
)

/** The fight engine. Single-threaded; call tick() from the game loop. */
interface Fight {
    val config: FightConfig
    /** Advance simulation by dtMs using the latest motion state (events since last tick). */
    fun tick(dtMs: Long, motion: MotionUpdate?): List<FightEvent>
    fun snapshot(): FightSnapshot
    fun stats(): FightStats
    fun userPause(paused: Boolean)
    /** Restart the current round from its starting state (used after significant tracking failures). */
    fun restartRound()
    /** Skip intro/break screens. */
    fun skip()
}
