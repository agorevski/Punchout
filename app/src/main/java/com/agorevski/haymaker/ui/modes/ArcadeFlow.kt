package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.game.ArcadeRecords
import com.agorevski.haymaker.game.ArcadeRun
import com.agorevski.haymaker.game.ArcadeRunSummary
import com.agorevski.haymaker.game.ArcadeScores
import com.agorevski.haymaker.game.ArcadeStageResult
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.FightConfig
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightStats
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.pixelart.BoxerLook

/** One finished arcade stage, for the between-fights HUD and the run summary. */
data class ArcadeStageLog(val stage: Int, val opponent: OpponentProfile, val outcome: FightOutcome, val points: Long, val maxCombo: Int)

/**
 * Arcade run state machine that survives leaving the arcade screen for a fight
 * (the screen is disposed while the fight runs; this object is kept in [ArcadeSession]).
 *
 * READY --launchNext--> AWAITING_RESULT --applyResult--> READY (won) | SUMMARY (run over)
 * READY --forfeit--> SUMMARY; AWAITING_RESULT --cancelPending--> READY (fight never produced a result).
 */
class ArcadeFlow(val seed: Long, val startDifficulty: Difficulty) {
    enum class Phase { READY, AWAITING_RESULT, SUMMARY }

    val id: String = "arcade-$seed"
    val run = ArcadeRun(seed, startDifficulty)
    var phase: Phase = Phase.READY; private set
    var lastStage: ArcadeStageResult? = null; private set
    val log = mutableListOf<ArcadeStageLog>()
    /** True once the finished run was persisted (Progression.recordArcadeRun). */
    var recorded: Boolean = false; private set
    /** Set when recording: whether the run made the high-score table / beat the previous best. */
    var madeTable: Boolean = false; private set
    var newBest: Boolean = false; private set

    val stage: Int get() = run.stage
    val nextOpponent: OpponentProfile? get() = if (phase == Phase.SUMMARY || run.isOver) null else run.currentOpponent()
    val nextDifficulty: Difficulty get() = run.difficultyFor(run.stage)
    val nextMultiplier: Float get() = run.streakMultiplier(run.streak + 1)
    val wins: Int get() = log.count { it.outcome.playerWon }

    fun launchNext(look: BoxerLook, roundLengthMs: Long): FightConfig {
        check(phase == Phase.READY) { "Cannot launch in $phase" }
        val cfg = run.nextFightConfig(look, roundLengthMs)
        phase = Phase.AWAITING_RESULT
        return cfg
    }

    fun applyResult(outcome: FightOutcome, stats: FightStats): ArcadeStageResult {
        check(phase == Phase.AWAITING_RESULT) { "No fight pending" }
        val opp = run.currentOpponent()
        val stageIdx = run.stage
        val r = run.recordResult(outcome, stats)
        lastStage = r
        log += ArcadeStageLog(stageIdx, opp, outcome, r.points, stats.maxCombo)
        phase = if (r.runOver) Phase.SUMMARY else Phase.READY
        return r
    }

    /** The fight screen was left without a result (e.g. back pressed before it started). */
    fun cancelPending() { if (phase == Phase.AWAITING_RESULT) phase = Phase.READY }

    /** End the run between fights; counts as a non-win (score so far is kept). */
    fun forfeit() {
        if (phase != Phase.READY) return
        if (run.stage == 0) { phase = Phase.SUMMARY; return }
        val opp = run.currentOpponent()
        val stageIdx = run.stage
        val r = run.recordResult(FightOutcome.ABANDONED, FightStats())
        log += ArcadeStageLog(stageIdx, opp, FightOutcome.ABANDONED, r.points, 0)
        lastStage = r
        phase = Phase.SUMMARY
    }

    fun summary(): ArcadeRunSummary = run.summary()

    /** Whether the finished run still has to be persisted (at least one stage played). */
    val shouldRecord: Boolean get() = phase == Phase.SUMMARY && !recorded && run.stage > 0

    /** Call with the records from BEFORE submitting this run. */
    fun markRecorded(before: ArcadeRecords) {
        val s = summary()
        madeTable = ArcadeScores.isHighScore(before, s.score)
        newBest = s.score > 0 && s.score > before.bestScore
        recorded = true
    }
}

/** Process-wide holder: the arcade screen is recomposed from scratch after each fight. */
object ArcadeSession {
    @Volatile var flow: ArcadeFlow? = null
}
