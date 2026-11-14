package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.game.ArcadeRecords
import com.agorevski.haymaker.game.Career
import com.agorevski.haymaker.game.CareerState
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightStats
import com.agorevski.haymaker.game.OpponentRoster
import com.agorevski.haymaker.game.PlayerArchetypes
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.ExpectedMovement
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.MovementKind
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadeFlowTest {
    private val look = PlayerArchetypes.all.first().look

    @Test
    fun winsAdvanceAndLossEndsRunAndRecordsOnce() {
        val f = ArcadeFlow(42, Difficulty.NORMAL)
        val first = f.nextOpponent
        f.launchNext(look, 60_000)
        assertEquals(ArcadeFlow.Phase.AWAITING_RESULT, f.phase)
        val r = f.applyResult(FightOutcome.PLAYER_KO, FightStats(maxCombo = 4, score = 500))
        assertTrue(r.won)
        assertEquals(ArcadeFlow.Phase.READY, f.phase)
        assertEquals(1, f.stage)
        assertEquals(first, f.log.single().opponent)
        assertFalse(f.shouldRecord)

        f.launchNext(look, 60_000)
        f.applyResult(FightOutcome.OPPONENT_KO, FightStats())
        assertEquals(ArcadeFlow.Phase.SUMMARY, f.phase)
        assertNull(f.nextOpponent)
        assertTrue(f.shouldRecord)
        f.markRecorded(ArcadeRecords())
        assertFalse(f.shouldRecord)
        assertTrue(f.newBest && f.madeTable)
        assertEquals(1, f.wins)
    }

    @Test
    fun cancelPendingReturnsToReadyWithoutConsumingStage() {
        val f = ArcadeFlow(1, Difficulty.EASY)
        f.launchNext(look, 60_000)
        f.cancelPending()
        assertEquals(ArcadeFlow.Phase.READY, f.phase)
        assertEquals(0, f.stage)
    }

    @Test
    fun forfeitAfterAWinEndsRunAndKeepsScore() {
        val f = ArcadeFlow(7, Difficulty.NORMAL)
        f.launchNext(look, 60_000)
        f.applyResult(FightOutcome.PLAYER_TKO, FightStats(score = 100))
        val score = f.run.score
        f.forfeit()
        assertEquals(ArcadeFlow.Phase.SUMMARY, f.phase)
        assertEquals(score, f.summary().score)
        assertTrue(f.shouldRecord)
    }

    @Test(expected = IllegalStateException::class)
    fun resultWithoutPendingFightIsRejected() {
        ArcadeFlow(3, Difficulty.NORMAL).applyResult(FightOutcome.PLAYER_KO, FightStats())
    }
}

class CareerFlowTest {
    @Test
    fun freshLadderHasOnlyFirstOpponentAvailable() {
        val l = CareerFlow.ladder(CareerState())
        val slots = l.flatMap { it.slots }
        assertEquals(OpponentRoster.profiles.size, slots.size)
        assertEquals(1, slots.count { it.state == SlotState.AVAILABLE })
        assertEquals(SlotState.AVAILABLE, slots.first().state)
        assertTrue(l.first().reachable)
        assertFalse(l.last().reachable)
        assertEquals("start", CareerFlow.pendingBeat(CareerState())?.id)
    }

    @Test
    fun interpretReturnDetectsBeltBeatAndNewChallenger() {
        var s = CareerState(seenStoryBeats = setOf("start"))
        val league0 = OpponentRoster.inLeague(0)
        for (o in league0.dropLast(1)) s = Career.recordFight(s, o.id, FightOutcome.PLAYER_KO).state
        val boss = league0.last()
        val meta = CareerFightMeta.of(s, boss.id)
        assertEquals(meta, CareerFightMeta.fromMap(meta.toMap()))
        val after = Career.recordFight(s, boss.id, FightOutcome.PLAYER_KO).state
        val ret = CareerFlow.interpretReturn(meta, after, FightOutcome.PLAYER_KO)
        assertTrue(ret.won && ret.firstWin)
        assertEquals(OpponentRoster.leagues[0].beltName, ret.belt)
        assertEquals("league_0", ret.beat?.id)
        assertEquals(OpponentRoster.inLeague(1).first().id, ret.newlyUnlocked.single().id)
        // Recording already marked the league beat seen; nothing else pending.
        assertNull(CareerFlow.pendingBeat(after))
    }

    @Test
    fun lossIsNotABelt() {
        val s = CareerState()
        val id = OpponentRoster.profiles.first().id
        val meta = CareerFightMeta.of(s, id)
        val after = Career.recordFight(s, id, FightOutcome.OPPONENT_KO).state
        val ret = CareerFlow.interpretReturn(meta, after, FightOutcome.OPPONENT_KO)
        assertFalse(ret.won)
        assertNull(ret.belt)
        assertTrue(ret.newlyUnlocked.isEmpty())
    }
}

class RecognitionFlowTest {
    private val ms = 1_000_000L
    private fun upd(t: Long, vararg e: CombatEvent, tracking: TrackingState = TrackingState.GOOD) =
        MotionUpdate(t, e.toList(), DefenseType.NONE, tracking, emptySet(), emptyList())
    private fun jab(t: Long) = CombatEvent.Punch(t, Hand.LEFT, PunchType.JAB, PunchTarget.HEAD, 1f, 1f, 0f, 1f, 0.9f, t - 100 * ms, 40f)
    private fun duck(t: Long) = CombatEvent.DefenseStarted(t, DefenseType.DUCK, 0.9f)

    /** Runs the controller at 20 ms steps; [act] may return events for the given time. */
    private fun run(c: RecognitionTestController, untilMs: Long, lostMs: LongRange? = null, act: (Long) -> List<CombatEvent>) {
        var t = 0L
        while (t <= untilMs && !c.isDone) {
            val now = t * ms
            val lost = lostMs != null && t in lostMs
            c.tick(now, upd(now, *act(t).toTypedArray(), tracking = if (lost) TrackingState.LOST else TrackingState.GOOD))
            t += 20
        }
    }

    @Test
    fun scriptsHaveExpectedCounts() {
        assertEquals(27, RecognitionScript.QUICK.total)
        assertEquals(80, RecognitionScript.FULL.total)
        assertEquals(10, RecognitionScript.FULL.counts.filter { it.first == MovementKind.SLIP_LEFT || it.first == MovementKind.SLIP_RIGHT }.sumOf { it.second })
        val a = RecognitionScript.QUICK.build(5)
        assertEquals(a, RecognitionScript.QUICK.build(5))
        assertEquals(RecognitionScript.QUICK.build(null).groupingBy { it.kind }.eachCount(), a.groupingBy { it.kind }.eachCount())
    }

    @Test
    fun correctMovesInsideWindowsAreScoredAndExtrasAreFalsePositives() {
        val c = RecognitionTestController(listOf(ExpectedMovement(MovementKind.JAB), ExpectedMovement(MovementKind.DUCK)), windowMs = 1000, readyMs = 500, settleMs = 200, countdownMs = 1000, resumeStableMs = 200)
        val promptStarts = mutableListOf<Long>()
        var last = c.phase
        run(c, 20_000) { t ->
            val out = mutableListOf<CombatEvent>()
            if (c.phase == RecognitionTestController.Phase.PROMPT && last != c.phase) promptStarts += t
            last = c.phase
            if (promptStarts.size == 1 && t == promptStarts[0] + 300) out += jab(t * ms)
            if (promptStarts.size == 2 && t == promptStarts[1] + 300) out += duck(t * ms)
            // A stray jab between windows (during GET_READY after the first prompt).
            if (promptStarts.size == 1 && t == promptStarts[0] + 1300) out += jab(t * ms)
            out
        }
        assertTrue(c.isDone)
        val r = c.report()
        assertEquals(2, r.expectedTotal)
        assertEquals(2, r.correct)
        assertEquals(0, r.missed)
        assertTrue(r.falsePositives >= 1)
    }

    @Test
    fun trackingLossVoidsWindowAndRepromptsSameMove() {
        val c = RecognitionTestController(listOf(ExpectedMovement(MovementKind.JAB)), windowMs = 1000, readyMs = 300, settleMs = 100, countdownMs = 300, resumeStableMs = 200)
        // Countdown 200..500, ready 500..800, prompt from ~800; lose tracking at 1000..1400.
        var sawPause = false
        run(c, 10_000, lostMs = 1000L..1400L) { t ->
            if (c.phase == RecognitionTestController.Phase.PAUSED) sawPause = true
            // Event inside the voided range must not count as a false positive.
            if (t == 1200L) listOf(jab(t * ms)) else emptyList()
        }
        assertTrue(sawPause)
        assertTrue(c.isDone)
        val r = c.report()
        assertEquals(1, r.expectedTotal)
        assertEquals(1, r.missed)
        assertEquals(0, r.falsePositives)
    }

    @Test
    fun savedReportRoundTrips() {
        val c = RecognitionTestController(listOf(ExpectedMovement(MovementKind.JAB)), windowMs = 500, readyMs = 100, settleMs = 50, countdownMs = 100, resumeStableMs = 100)
        run(c, 5_000) { emptyList() }
        val saved = SavedRecognitionReport.from(c.report(), "QUICK", 123)
        var raw: String? = null
        repeat(12) { raw = SavedRecognitionReport.appendEncoded(raw, saved.copy(timestampMs = it.toLong())) }
        val list = SavedRecognitionReport.decodeList(raw)
        assertEquals(SavedRecognitionReport.MAX_KEPT, list.size)
        assertEquals(11L, list.first().timestampMs)
        assertEquals("JAB", list.first().rows.single().kind)
        assertTrue(SavedRecognitionReport.decodeList("garbage").isEmpty())
    }
}

class TutorialAndFeedTest {
    @Test
    fun tutorialAdvancesAfterRequiredReps() {
        val f = TutorialFlow()
        assertEquals("guard", f.step?.id)
        repeat(f.steps[0].reps - 1) { assertFalse(f.onSuccess()) }
        assertTrue(f.onSuccess())
        assertEquals("jab", f.step?.id)
        assertEquals(0, f.reps)
        repeat(f.steps.size) { f.skipStep() }
        assertTrue(f.isDone)
        assertFalse(f.onSuccess())
        assertEquals(listOf("guard", "jab", "cross", "hook", "uppercut", "duck", "slip"), Tutorial.steps.map { it.id })
    }

    @Test
    fun promptVisualsCoverEveryMovementKind() {
        for (k in MovementKind.entries) assertNotNull(PromptVisuals.of(k).callout)
        assertEquals(PromptArrow.LEFT, PromptVisuals.of(MovementKind.SLIP_LEFT).arrow)
        assertEquals(PromptArrow.DOWN, PromptVisuals.of(MovementKind.DUCK).arrow)
    }

    @Test
    fun staleOrMissingMotionIsReportedAsLost() {
        val ms = 1_000_000L
        assertEquals(TrackingState.LOST, MotionFeed.compose(null, emptyList(), 0, 400).tracking)
        val good = MotionUpdate(0, emptyList(), DefenseType.NONE, TrackingState.GOOD, emptySet(), emptyList())
        assertEquals(TrackingState.LOST, MotionFeed.compose(good, emptyList(), 500 * ms, 400).tracking)
        val ev = listOf(CombatEvent.DefenseStarted(0, DefenseType.DUCK, 1f))
        val fresh = MotionFeed.compose(good, ev, 100 * ms, 400)
        assertEquals(TrackingState.GOOD, fresh.tracking)
        assertEquals(ev, fresh.events)
    }
}
