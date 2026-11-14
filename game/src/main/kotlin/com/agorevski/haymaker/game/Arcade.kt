package com.agorevski.haymaker.game

import com.agorevski.haymaker.pixelart.BoxerLook
import kotlin.random.Random

data class ArcadeStageResult(val points: Long, val won: Boolean, val runOver: Boolean, val streak: Int)

data class ArcadeRunSummary(
    val score: Long,
    val wins: Int,
    val knockouts: Int,
    val bestCombo: Int,
    val difficultyReached: Difficulty,
    val stagesPlayed: Int,
)

/**
 * Endless arcade run: rotating original opponents, escalating difficulty, score multipliers for
 * streaks. The run ends at the first non-win. Deterministic given [seed].
 */
class ArcadeRun(val seed: Long, val startDifficulty: Difficulty = Difficulty.NORMAL) {
    private val rng = Random(seed)
    var stage = 0; private set
    var score = 0L; private set
    var streak = 0; private set
    var knockouts = 0; private set
    var bestCombo = 0; private set
    var isOver = false; private set
    private val recent = ArrayDeque<String>()
    private var current: OpponentProfile? = null

    /** Difficulty climbs one step every 4 stages from the chosen start. */
    fun difficultyFor(stage: Int): Difficulty {
        val idx = (startDifficulty.ordinal + stage / 4).coerceAtMost(Difficulty.entries.lastIndex)
        return Difficulty.entries[idx]
    }

    /** Highest league the rotation may draw from at a stage. */
    fun maxLeagueFor(stage: Int): Int = (stage / 2).coerceAtMost(OpponentRoster.leagues.lastIndex)

    fun currentOpponent(): OpponentProfile = current ?: pickOpponent().also { current = it }

    private fun pickOpponent(): OpponentProfile {
        val maxLeague = maxLeagueFor(stage)
        val minLeague = (maxLeague - 1).coerceAtLeast(0)
        val pool = OpponentRoster.profiles.filter { it.league in minLeague..maxLeague && it.id !in recent }
            .ifEmpty { OpponentRoster.profiles.filter { it.league <= maxLeague } }
        return pool[rng.nextInt(pool.size)]
    }

    fun nextFightConfig(playerLook: BoxerLook, roundLengthMs: Long = 90_000): FightConfig {
        check(!isOver) { "Arcade run is over" }
        return FightConfig(
            opponent = currentOpponent(), playerLook = playerLook, difficulty = difficultyFor(stage), mode = GameMode.ARCADE,
            rounds = 2, roundLengthMs = roundLengthMs, seed = seed * 31 + stage,
        )
    }

    /** Streak multiplier: +10% per consecutive win, capped at x3. */
    fun streakMultiplier(streak: Int): Float = (1f + 0.1f * streak).coerceAtMost(3f)

    fun recordResult(outcome: FightOutcome, stats: FightStats): ArcadeStageResult {
        check(!isOver) { "Arcade run is over" }
        val won = outcome.playerWon
        bestCombo = maxOf(bestCombo, stats.maxCombo)
        var points = stats.score
        if (won) {
            streak++
            if (outcome == FightOutcome.PLAYER_KO) knockouts++
            points += 1000L * (stage + 1) + if (outcome == FightOutcome.PLAYER_KO) 2000L else 1000L
            points = (points * streakMultiplier(streak)).toLong()
        } else {
            isOver = true
        }
        score += points
        current?.let { recent.addLast(it.id); while (recent.size > 3) recent.removeFirst() }
        current = null
        stage++
        return ArcadeStageResult(points, won, isOver, streak)
    }

    fun summary(): ArcadeRunSummary =
        ArcadeRunSummary(score, streak, knockouts, bestCombo, difficultyFor((stage - 1).coerceAtLeast(0)), stage)
}

object ArcadeScores {
    const val MAX_ENTRIES = 10

    fun isHighScore(records: ArcadeRecords, score: Long): Boolean =
        score > 0 && (records.highScores.size < MAX_ENTRIES || score > (records.highScores.minOfOrNull { it.score } ?: 0))

    fun submit(records: ArcadeRecords, run: ArcadeRunSummary, timestampMs: Long = 0): ArcadeRecords {
        val entry = ArcadeScoreEntry(run.score, run.wins, run.knockouts, run.bestCombo, run.difficultyReached, timestampMs)
        val scores = (records.highScores + entry).sortedByDescending { it.score }.take(MAX_ENTRIES)
        return records.copy(
            highScores = scores,
            bestStreak = maxOf(records.bestStreak, run.wins),
            bestCombo = maxOf(records.bestCombo, run.bestCombo),
            mostKnockouts = maxOf(records.mostKnockouts, run.knockouts),
            totalRuns = records.totalRuns + 1,
        )
    }
}
