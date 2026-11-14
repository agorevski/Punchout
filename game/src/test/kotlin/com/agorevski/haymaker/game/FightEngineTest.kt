package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FightEngineTest {

    private fun fight(cfg: FightConfig) = Game.createFight(cfg)

    /** Run until an attack telegraph begins; returns its effective telegraph duration. */
    private fun Feed.untilTelegraph(maxMs: Long = 20_000): Boolean = runUntil(maxMs) { it.telegraph != null && it.telegraph!!.progress < 0.1f }

    /** Steps through one attack holding [defense] from [fromProgress] until resolution; returns events. */
    private fun Feed.defendNext(defense: DefenseType, fromProgress: Float = 0.8f): List<FightEvent> {
        assertTrue(untilTelegraph())
        val out = mutableListOf<FightEvent>()
        var guard = 0
        while (guard++ < 400) {
            val s = fight.snapshot()
            val d = if ((s.telegraph?.progress ?: 1f) >= fromProgress) defense else DefenseType.NONE
            val ev = step(16, d)
            out += ev
            if (ev.any { it is FightEvent.OpponentPunchLanded || it is FightEvent.OpponentPunchBlocked || it is FightEvent.OpponentPunchDodged }) break
        }
        return out
    }

    @Test fun phasesFlowFromIntroToFighting() {
        val f = fight(TestFights.config())
        assertEquals(FightPhase.INTRO, f.snapshot().phase)
        assertNotNull(f.snapshot().announcerText)
        assertEquals(TestFights.gus.profile.introLine, f.snapshot().tauntText)
        val feed = Feed(f)
        feed.run(FightEngine.INTRO_MS + 16)
        assertEquals(FightPhase.ROUND_START, f.snapshot().phase)
        assertEquals("ROUND 1", f.snapshot().announcerText)
        assertTrue(feed.allEvents.contains(FightEvent.RoundStarted(1)))
        feed.run(FightEngine.ROUND_BANNER_MS)
        assertEquals("FIGHT!", f.snapshot().announcerText)
        feed.run(FightEngine.ROUND_START_MS)
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
    }

    @Test fun correctSlipAvoidsHookWrongSlipGetsHit() {
        val b = TestFights.single(Attacks.hook(Hand.LEFT))
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        val ev = feed.defendNext(DefenseType.SLIP_LEFT)
        assertTrue(ev.any { it is FightEvent.OpponentPunchDodged })
        assertEquals(100f, f.snapshot().player.health, 0.001f)
        val ev2 = feed.defendNext(DefenseType.SLIP_RIGHT)
        assertTrue(ev2.any { it is FightEvent.OpponentPunchLanded })
        assertTrue(f.snapshot().player.health < 100f)
    }

    @Test fun highGuardBlocksHookForChipDamageOnly() {
        val b = TestFights.single(Attacks.hook(Hand.RIGHT, damage = 10f))
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        val ev = feed.defendNext(DefenseType.HIGH_GUARD, 0f)
        val blocked = ev.filterIsInstance<FightEvent.OpponentPunchBlocked>().single()
        assertEquals(10f * 0.2f, blocked.chipDamage, 0.01f)
        assertEquals(98f, f.snapshot().player.health, 0.01f)
        assertEquals(1, f.stats().attacksBlocked)
    }

    @Test fun uppercutMustBeSlippedNotDucked() {
        val b = TestFights.single(Attacks.uppercut(Hand.LEFT))
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.defendNext(DefenseType.DUCK).any { it is FightEvent.OpponentPunchLanded })
        assertTrue(feed.defendNext(DefenseType.SLIP_RIGHT).any { it is FightEvent.OpponentPunchDodged })
    }

    @Test fun bodyShotNeedsBodyGuardNotHighGuard() {
        val b = TestFights.single(Attacks.body(Hand.LEFT))
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.defendNext(DefenseType.HIGH_GUARD, 0f).any { it is FightEvent.OpponentPunchLanded })
        assertTrue(feed.defendNext(DefenseType.BODY_GUARD, 0f).any { it is FightEvent.OpponentPunchBlocked })
        assertTrue(feed.defendNext(DefenseType.DUCK).any { it is FightEvent.OpponentPunchLanded })
    }

    @Test fun defenseResolverRulesPerAttackType() {
        val hookL = Attacks.hook(Hand.LEFT)
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(hookL, listOf(DefenseType.SLIP_LEFT)))
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(hookL, listOf(DefenseType.DUCK)))
        assertEquals(DefenseOutcome.HIT, DefenseResolver.resolve(hookL, listOf(DefenseType.SLIP_RIGHT)))
        assertEquals(DefenseOutcome.BLOCKED, DefenseResolver.resolve(hookL, listOf(DefenseType.HIGH_GUARD)))
        assertEquals(DefenseOutcome.PERFECT_DODGE, DefenseResolver.resolve(hookL, listOf(DefenseType.SLIP_LEFT), listOf(DefenseType.SLIP_LEFT)))
        val jab = Attacks.jab(Hand.RIGHT)
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(jab, listOf(DefenseType.SLIP_LEFT)))
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(jab, listOf(DefenseType.SLIP_RIGHT)))
        val upper = Attacks.uppercut(Hand.RIGHT)
        assertEquals(DefenseOutcome.HIT, DefenseResolver.resolve(upper, listOf(DefenseType.DUCK)))
        val sweep = Attacks.sweep()
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(sweep, listOf(DefenseType.DUCK)))
        assertEquals(DefenseOutcome.HIT, DefenseResolver.resolve(sweep, listOf(DefenseType.SLIP_LEFT)))
        val body = Attacks.body(Hand.RIGHT)
        assertEquals(DefenseOutcome.BLOCKED, DefenseResolver.resolve(body, listOf(DefenseType.BODY_GUARD)))
        assertEquals(DefenseOutcome.DODGED, DefenseResolver.resolve(body, listOf(DefenseType.SLIP_RIGHT)))
        assertEquals(DefenseOutcome.HIT, DefenseResolver.resolve(body, listOf(DefenseType.NONE)))
        // Occluded limbs (DEGRADED): missing guard gets the benefit of the doubt; a wrong dodge does not.
        assertEquals(DefenseOutcome.BLOCKED, DefenseResolver.resolve(body, listOf(DefenseType.NONE), degraded = true))
        assertEquals(DefenseOutcome.HIT, DefenseResolver.resolve(body, listOf(DefenseType.DUCK), degraded = true))
        assertEquals(DefenseOutcome.VOID, DefenseResolver.resolve(body, emptyList(), dataMissing = true))
    }

    @Test fun fairnessWindowAcceptsSlightlyEarlyAndLateRecognition() {
        val atk = Attacks.hook(Hand.LEFT, telegraphMs = 1000)
        val b = TestFights.single(atk)
        // Early: the slip ended ~100ms before impact (recognition said it ended), still counts.
        run {
            val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
            assertTrue(feed.untilTelegraph())
            val tele = atk.effectiveTelegraphMs(Difficulty.NORMAL)
            var t = 0L; val out = mutableListOf<FightEvent>()
            while (t < tele + 400) {
                val d = if (t in (tele - 220)..(tele - 100)) DefenseType.SLIP_LEFT else DefenseType.NONE
                out += feed.step(16, d); t += 16
            }
            assertTrue(out.toString(), out.any { it is FightEvent.OpponentPunchDodged })
        }
        // Late: the motion engine reports the slip ~50ms after the impact frame.
        run {
            val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
            assertTrue(feed.untilTelegraph())
            val tele = atk.effectiveTelegraphMs(Difficulty.NORMAL)
            var t = 0L; val out = mutableListOf<FightEvent>()
            while (t < tele + 400) {
                val d = if (t >= tele + 40) DefenseType.SLIP_LEFT else DefenseType.NONE
                out += feed.step(16, d); t += 16
            }
            assertTrue(out.toString(), out.any { it is FightEvent.OpponentPunchDodged })
        }
        // Way too early: player failed to defend -> hit.
        run {
            val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
            assertTrue(feed.untilTelegraph())
            val tele = atk.effectiveTelegraphMs(Difficulty.NORMAL)
            var t = 0L; val out = mutableListOf<FightEvent>()
            while (t < tele + 400) {
                val d = if (t in (tele - 600)..(tele - 400)) DefenseType.SLIP_LEFT else DefenseType.NONE
                out += feed.step(16, d); t += 16
            }
            assertTrue(out.any { it is FightEvent.OpponentPunchLanded })
        }
    }

    @Test fun successfulDodgeOpensBiggerCounterWindow() {
        val atk = Attacks.hook(Hand.LEFT)
        val b = TestFights.single(atk)
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        feed.defendNext(DefenseType.SLIP_LEFT)
        // Punch during recovery -> lands with recovery vulnerability bonus.
        feed.run(200)
        val ev = feed.step(16, events = listOf(feed.punch(PunchType.CROSS)))
        val landed = ev.filterIsInstance<FightEvent.PlayerPunchLanded>().single()
        val neutral = DamageModel.compute(feed.punch(PunchType.CROSS), OpponentOpening.NEUTRAL, 1f, 1).damage
        assertTrue(landed.damage > neutral * 1.3f)
    }

    @Test fun counterDuringTelegraphInterruptsAndStuns() {
        val atk = Attacks.hook(Hand.RIGHT, telegraphMs = 1000)
        val f = fight(TestFights.config(behavior = TestFights.single(atk))); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.runUntil { (it.telegraph?.progress ?: 0f) >= 0.55f })
        val ev = feed.step(16, events = listOf(feed.punch(PunchType.HOOK)))
        val landed = ev.filterIsInstance<FightEvent.PlayerPunchLanded>().single()
        assertTrue(landed.counter)
        feed.step()
        assertNull(f.snapshot().telegraph)
        feed.run(250)
        assertEquals(com.agorevski.haymaker.pixelart.OpponentPose.STUNNED, f.snapshot().opponentPose)
        // The cancelled attack never lands.
        assertFalse(feed.run(800).any { it is FightEvent.OpponentPunchLanded })
    }

    @Test fun guardedZoneBlocksAndUnguardedZoneLands() {
        val b = TestFights.single(Attacks.jab(Hand.LEFT), defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 1f, blockUnguarded = 0f, dodge = 0f, flurryLimit = 99))
            .copy(idleMinMs = 9_000_000, idleMaxMs = 9_000_000)
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.step(events = listOf(feed.punch(PunchType.JAB))).any { it is FightEvent.PlayerPunchBlocked })
        feed.run(500)
        assertTrue(feed.step(events = listOf(feed.punch(PunchType.BODY))).any { it is FightEvent.PlayerPunchLanded })
    }

    @Test fun comboBuildsMultiplierAndEvents() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag(500f))); val feed = Feed(f); feed.toFighting()
        val dmgs = mutableListOf<Float>()
        repeat(5) {
            val ev = feed.step(16, events = listOf(feed.punch(PunchType.BODY)))
            dmgs += ev.filterIsInstance<FightEvent.PlayerPunchLanded>().single().damage
            feed.run(150)
        }
        assertEquals(5, f.snapshot().comboCount)
        assertTrue(feed.allEvents.contains(FightEvent.Combo(5)))
        assertTrue(dmgs.last() > dmgs.first() * 1.25f)
        assertEquals(5, f.stats().maxCombo)
        feed.run(FightEngine.COMBO_WINDOW_MS + 100)
        assertEquals(0, f.snapshot().comboCount)
        assertEquals(1.0f, DamageModel.comboMultiplier(1), 0f)
        assertEquals(1.5f, DamageModel.comboMultiplier(50), 0f)
    }

    @Test fun staminaDrainsReducesDamageButNeverBlocksPunching() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag(5000f))); val feed = Feed(f); feed.toFighting()
        repeat(40) { feed.step(16, events = listOf(feed.punch(PunchType.UPPERCUT))) }
        val s = f.snapshot()
        assertTrue(s.player.stamina < 5f)
        val ev = feed.step(16, events = listOf(feed.punch(PunchType.UPPERCUT)))
        assertTrue("still lands while exhausted", ev.any { it is FightEvent.PlayerPunchLanded || it is FightEvent.PlayerPunchBlocked })
        assertTrue(DamageModel.staminaFactor(0f) < DamageModel.staminaFactor(1f))
        assertEquals(0.5f, DamageModel.staminaFactor(0f), 0.001f)
        // Regenerates when not punching.
        feed.run(4000)
        assertTrue(f.snapshot().player.stamina > 40f)
    }

    @Test fun damageModelRewardsQualityTimingButToleratesImperfectTechnique() {
        val feed = Feed(fight(TestFights.config()))
        val sloppy = feed.punch(PunchType.CROSS, q = 0.1f)
        val crisp = feed.punch(PunchType.CROSS, q = 1.0f)
        val dSloppy = DamageModel.compute(sloppy, OpponentOpening.NEUTRAL, 1f, 1).damage
        val dCrisp = DamageModel.compute(crisp, OpponentOpening.NEUTRAL, 1f, 1).damage
        assertTrue(dCrisp > dSloppy)
        assertTrue("imperfect technique still does real damage", dSloppy >= DamageModel.baseDamage[PunchType.CROSS]!! * DamageModel.MIN_QUALITY * DamageModel.openingMultiplier(OpponentOpening.NEUTRAL))
        val counter = DamageModel.compute(crisp, OpponentOpening.COUNTER, 1f, 1)
        assertTrue(counter.damage > dCrisp * 1.5f)
        assertTrue(counter.critical)
        assertTrue(DamageModel.baseDamage[PunchType.UPPERCUT]!! > DamageModel.baseDamage[PunchType.JAB]!!)
        assertTrue(DamageModel.compute(crisp, OpponentOpening.STUNNED, 1f, 1).damage > dCrisp)
        assertTrue(DamageModel.compute(crisp, OpponentOpening.NEUTRAL, 0.05f, 1).damage < dCrisp)
    }

    @Test fun opponentDodgeCausesWhiff() {
        val b = TestFights.single(Attacks.jab(Hand.LEFT), defense = DefenseProfile(GuardStance.HIGH, 0f, 0f, dodge = 1f, flurryLimit = 99))
            .copy(idleMinMs = 9_000_000, idleMaxMs = 9_000_000)
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        val ev = feed.step(events = listOf(feed.punch(PunchType.HOOK)))
        assertTrue(ev.any { it is FightEvent.PlayerPunchWhiffed })
        assertEquals(b.maxHealth, f.snapshot().opponent.health, 0.001f)
    }

    // ------------------------------------------------------------------ knockdowns / endings

    private fun Feed.knockDownOpponent(): Boolean {
        var guard = 0
        while (fight.snapshot().phase == FightPhase.FIGHTING && guard++ < 500) {
            step(16, events = listOf(punch(PunchType.BODY)))
            run(260)
        }
        return fight.snapshot().phase == FightPhase.KNOCKDOWN_COUNT || fight.snapshot().phase == FightPhase.ENDED
    }

    @Test fun opponentStaysDownForKnockoutAfterTenCount() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag(20f, getUps = 0))); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.knockDownOpponent())
        assertEquals(FightPhase.KNOCKDOWN_COUNT, f.snapshot().phase)
        assertTrue(feed.allEvents.contains(FightEvent.Knockdown(playerDown = false)))
        feed.run(FightEngine.COUNT_FIRST_MS + 10 * FightEngine.COUNT_TICK_MS)
        val ticks = feed.allEvents.filterIsInstance<FightEvent.CountTick>().map { it.number }
        assertEquals((1..10).toList(), ticks)
        assertEquals(FightPhase.ENDED, f.snapshot().phase)
        assertEquals(FightOutcome.PLAYER_KO, f.snapshot().outcome)
        assertTrue(f.snapshot().outcome.playerWon)
        assertEquals(TestFights.gus.profile.defeatLine, f.snapshot().tauntText)
        assertTrue(feed.allEvents.last() is FightEvent.FightEnded)
    }

    @Test fun threeKnockdownsInARoundIsTko() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag(15f, getUps = 9))); val feed = Feed(f); feed.toFighting()
        repeat(3) { i ->
            assertTrue(feed.knockDownOpponent())
            if (i < 2) {
                assertTrue(feed.runUntil(20_000) { it.phase == FightPhase.FIGHTING })
                assertTrue(feed.allEvents.any { it == FightEvent.GotUp(player = false) })
            }
        }
        assertEquals(FightOutcome.PLAYER_TKO, f.snapshot().outcome)
        assertEquals(3, f.stats().knockdownsScored)
    }

    @Test fun playerGetsUpByPunchingDuringCount() {
        val b = TestFights.single(Attacks.straight(Hand.LEFT, damage = 60f), idle = 500)
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.runUntil(30_000) { it.phase == FightPhase.KNOCKDOWN_COUNT })
        assertEquals(1, f.snapshot().player.knockdownsThisRound)
        assertEquals(com.agorevski.haymaker.pixelart.PlayerPose.KNOCKDOWN, f.snapshot().playerPose)
        assertTrue(feed.runUntil(3000) { it.countdownNumber == 1 })
        repeat(4) { feed.step(16, events = listOf(feed.punch(PunchType.JAB))); feed.run(100) }
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
        assertTrue(feed.allEvents.contains(FightEvent.GotUp(player = true)))
        assertTrue(f.snapshot().player.health > 0f)
    }

    @Test fun timerExpiryAfterFinalRoundIsDraw() {
        val b = TestFights.punchingBag(500f)
        val f = fight(TestFights.config(behavior = b, rounds = 2, roundLengthMs = 5000)); val feed = Feed(f); feed.toFighting()
        feed.run(5100)
        assertEquals(FightPhase.ROUND_BREAK, f.snapshot().phase)
        assertTrue(feed.allEvents.contains(FightEvent.RoundEnded(1)))
        f.skip()
        assertEquals(2, f.snapshot().round)
        assertEquals(FightPhase.ROUND_START, f.snapshot().phase)
        f.skip()
        feed.run(5100)
        assertEquals(FightPhase.ENDED, f.snapshot().phase)
        assertEquals(FightOutcome.DRAW, f.snapshot().outcome)
    }

    @Test fun roundBreakRecoversPlayer() {
        val b = TestFights.single(Attacks.jab(Hand.LEFT, damage = 10f), idle = 600)
        val f = fight(TestFights.config(behavior = b, rounds = 2, roundLengthMs = 8000)); val feed = Feed(f); feed.toFighting()
        feed.run(7800)
        val hurt = f.snapshot().player.health
        assertTrue(hurt < 100f)
        feed.run(300)
        assertEquals(FightPhase.ROUND_BREAK, f.snapshot().phase)
        assertTrue(f.snapshot().player.health > hurt)
        assertEquals(100f, f.snapshot().player.stamina, 0.01f)
        f.skip()
        assertEquals(2, f.snapshot().round)
    }

    // ------------------------------------------------------------------ fairness / tracking

    @Test fun trackingLossPausesFreezesAndCancelsAttack() {
        val b = TestFights.single(Attacks.hook(Hand.LEFT, telegraphMs = 1000, damage = 20f))
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.runUntil { (it.telegraph?.progress ?: 0f) > 0.3f })
        val before = f.snapshot()
        val ev = feed.step(16, tracking = TrackingState.LOST, issues = setOf(TrackingIssue.TOO_CLOSE))
        assertTrue(ev.any { it is FightEvent.TrackingPaused })
        var s = f.snapshot()
        assertEquals(FightPhase.TRACKING_PAUSE, s.phase)
        assertTrue(s.pauseReason!!.contains("Too close"))
        assertNull(s.telegraph)
        assertTrue("pause mid-attack permits a round restart", s.canRestartRound)
        // Long outage: no damage, no time passes.
        val during = feed.run(10_000, tracking = TrackingState.LOST)
        assertFalse(during.any { it is FightEvent.OpponentPunchLanded || it is FightEvent.OpponentPunchBlocked })
        s = f.snapshot()
        assertEquals(before.player.health, s.player.health, 0f)
        assertEquals(before.roundTimeLeftMs, s.roundTimeLeftMs)
        assertEquals(1, f.stats().trackingPauses)
        // Punches while paused are ignored.
        feed.step(16, tracking = TrackingState.LOST, events = listOf(feed.punch(PunchType.HOOK)))
        assertEquals(before.opponent.health, f.snapshot().opponent.health, 0f)
    }

    @Test fun nullMotionBeyondThresholdPauses() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag())); val feed = Feed(f); feed.toFighting()
        feed.stepNull(200)
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
        feed.stepNull(150)
        assertEquals(FightPhase.TRACKING_PAUSE, f.snapshot().phase)
    }

    @Test fun resumeUsesHysteresisAndCountdown() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag())); val feed = Feed(f); feed.toFighting()
        feed.step(16, tracking = TrackingState.LOST)
        // Flicker: brief good tracking does not resume.
        feed.run(500, tracking = TrackingState.GOOD)
        feed.step(16, tracking = TrackingState.LOST)
        feed.run(800, tracking = TrackingState.DEGRADED)
        assertEquals(FightPhase.TRACKING_PAUSE, f.snapshot().phase)
        assertNotNull(f.snapshot().pauseReason)
        feed.run(400, tracking = TrackingState.GOOD)
        // Stable >= 1s -> READY countdown, still paused.
        assertEquals(FightPhase.TRACKING_PAUSE, f.snapshot().phase)
        assertEquals("READY...", f.snapshot().announcerText)
        assertNull(f.snapshot().pauseReason)
        val ev = feed.run(FightEngine.RESUME_COUNTDOWN_MS + 50)
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
        assertTrue(ev.contains(FightEvent.TrackingResumed))
    }

    @Test fun degradedTrackingDoesNotPause() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag())); val feed = Feed(f); feed.toFighting()
        feed.run(3000, tracking = TrackingState.DEGRADED)
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
    }

    @Test fun restartRoundRestoresRoundStartState() {
        val b = TestFights.single(Attacks.jab(Hand.LEFT, damage = 10f), idle = 500)
        val f = fight(TestFights.config(behavior = b)); val feed = Feed(f); feed.toFighting()
        f.restartRound() // not allowed yet
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
        repeat(3) { feed.step(16, events = listOf(feed.punch(PunchType.BODY))); feed.run(300) }
        assertTrue(feed.runUntil { it.player.health < 100f })
        val oppHurt = f.snapshot().opponent.health
        assertTrue(oppHurt < b.maxHealth)
        assertTrue(feed.runUntil { it.telegraph != null })
        feed.step(16, tracking = TrackingState.LOST)
        assertTrue(f.snapshot().canRestartRound)
        f.restartRound()
        val s = f.snapshot()
        assertEquals(FightPhase.ROUND_START, s.phase)
        assertEquals(100f, s.player.health, 0f)
        assertEquals(b.maxHealth, s.opponent.health, 0f)
        assertEquals(120_000L, s.roundTimeLeftMs)
        assertEquals(1, s.round)
        assertEquals(0L, s.score)
    }

    @Test fun manyShortPausesAllowRestart() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag())); val feed = Feed(f); feed.toFighting()
        repeat(3) {
            feed.step(16, tracking = TrackingState.LOST)
            feed.run(1000 + FightEngine.RESUME_COUNTDOWN_MS + 100)
            assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
        }
        assertTrue(f.snapshot().canRestartRound)
        assertEquals(3, f.stats().trackingPauses)
    }

    @Test fun userPauseFreezesAndResumes() {
        val f = fight(TestFights.config(behavior = TestFights.punchingBag())); val feed = Feed(f); feed.toFighting()
        val t = f.snapshot().roundTimeLeftMs
        f.userPause(true)
        assertEquals(FightPhase.USER_PAUSE, f.snapshot().phase)
        feed.run(5000)
        assertEquals(t, f.snapshot().roundTimeLeftMs)
        f.userPause(false)
        feed.run(FightEngine.RESUME_COUNTDOWN_MS + 50)
        assertEquals(FightPhase.FIGHTING, f.snapshot().phase)
    }

    // ------------------------------------------------------------------ determinism & difficulty

    private fun scripted(seed: Long): List<String> {
        val f = fight(TestFights.config(seed = seed)); val feed = Feed(f); feed.toFighting()
        val trace = mutableListOf<String>()
        var t = 0L
        while (t < 60_000) {
            val ev = if (t % 400 == 0L) listOf<CombatEvent>(feed.punch(if (t % 800 == 0L) PunchType.BODY else PunchType.JAB)) else emptyList()
            val d = if (t % 3000 < 600) DefenseType.HIGH_GUARD else DefenseType.NONE
            feed.step(16, d, events = ev).forEach { trace += it.toString() }
            t += 16
        }
        trace += f.snapshot().toString()
        return trace
    }

    @Test fun deterministicGivenSeed() {
        assertEquals(scripted(7), scripted(7))
        assertFalse(scripted(7) == scripted(8))
    }

    @Test fun difficultyChangesTimingComplexityAndFeints() {
        val gus = TestFights.gus.behavior
        val hook = gus.attack("hook_l")
        val easy = hook.effectiveTelegraphMs(Difficulty.EASY)
        val normal = hook.effectiveTelegraphMs(Difficulty.NORMAL)
        val expert = hook.effectiveTelegraphMs(Difficulty.EXPERT)
        assertTrue(easy > normal && normal > expert)
        assertTrue(expert >= MIN_TELEGRAPH_MS)
        assertEquals(MIN_TELEGRAPH_MS, Attacks.jab(Hand.LEFT, telegraphMs = 400).effectiveTelegraphMs(Difficulty.EXPERT))
        assertTrue(gus.patternsFor(Difficulty.EASY).size < gus.patternsFor(Difficulty.EXPERT).size)
        assertEquals(0f, Difficulty.EASY.tuning().feintChance, 0f)
        assertTrue(Difficulty.EXPERT.tuning().feintChance > 0f)
        assertTrue(Difficulty.EASY.tuning().maxPatternSteps < Difficulty.EXPERT.tuning().maxPatternSteps)
        assertTrue(Difficulty.EASY.tuning().windowScale > Difficulty.EXPERT.tuning().windowScale)

        // Observed in-engine: the same attack telegraphs longer on EASY.
        fun observed(d: Difficulty): Int {
            val f = fight(TestFights.config(difficulty = d, behavior = TestFights.single(Attacks.hook(Hand.LEFT, telegraphMs = 1000))))
            val feed = Feed(f); feed.toFighting()
            feed.runUntil { it.telegraph != null }
            var ticks = 0
            while (f.snapshot().telegraph?.progress?.let { it < 1f } == true) { feed.step(); ticks++ }
            return ticks
        }
        assertTrue(observed(Difficulty.EASY) > observed(Difficulty.EXPERT) + 10)
    }

    // ------------------------------------------------------------------ full fights

    private fun perfectPlayer(f: Fight, behavior: OpponentBehavior, maxMs: Long = 900_000, punchEveryMs: Long = 450): Feed {
        val feed = Feed(f)
        var t = 0L
        var lastPunch = -10_000L
        var hand = Hand.LEFT
        while (t < maxMs && f.snapshot().phase != FightPhase.ENDED) {
            val s = f.snapshot()
            var defense = DefenseType.NONE
            val events = mutableListOf<CombatEvent>()
            when (s.phase) {
                FightPhase.FIGHTING -> {
                    val tg = s.telegraph
                    if (tg != null) {
                        val atk = behavior.attacks.first { it.name == tg.attackName && it.side == tg.side }
                        if (tg.progress >= 0.85f) defense = atk.correctDodges.first()
                        val mid = (atk.counterOpenFraction + atk.counterCloseFraction) / 2
                        if (atk.counterOpenFraction < atk.counterCloseFraction && tg.progress in (mid - 0.06f)..(mid + 0.06f) && t - lastPunch >= 200) {
                            events += feed.punch(PunchType.HOOK, hand); lastPunch = t
                        }
                    } else if (t - lastPunch >= punchEveryMs) {
                        // Hit whatever the guard isn't covering.
                        val lowGuard = s.opponentPose == com.agorevski.haymaker.pixelart.OpponentPose.BLOCK_LOW
                        events += feed.punch(if (lowGuard) PunchType.CROSS else PunchType.BODY, hand); lastPunch = t
                        hand = if (hand == Hand.LEFT) Hand.RIGHT else Hand.LEFT
                    }
                }
                FightPhase.KNOCKDOWN_COUNT -> if (t - lastPunch >= 200) { events += feed.punch(PunchType.JAB); lastPunch = t }
                else -> Unit
            }
            feed.step(16, defense, events = events)
            t += 16
        }
        return feed
    }

    @Test fun perfectPlayerKnocksOutTheFirstOpponent() {
        val entry = TestFights.gus
        val f = fight(TestFights.config(seed = 1234))
        perfectPlayer(f, entry.behavior)
        val s = f.snapshot()
        assertEquals(FightPhase.ENDED, s.phase)
        assertTrue("outcome=${s.outcome} stats=${f.stats()}", s.outcome.playerWon)
        val st = f.stats()
        assertEquals(0, st.knockdownsSuffered)
        assertTrue(st.knockdownsScored >= 1)
        assertTrue(st.score > 0)
        assertTrue(st.damageDealt >= entry.behavior.maxHealth)
    }

    @Test fun perfectPlayerBeatsEveryRosterOpponentOnNormal() {
        // Every opponent must be beatable by skill (dodge + counter + punish).
        for (e in OpponentRoster.entries) {
            val f = fight(TestFights.config(opponent = e.profile, seed = 99))
            perfectPlayer(f, e.behavior)
            val o = f.snapshot().outcome
            assertTrue("${e.profile.id}: $o ${f.stats()}", o.playerWon || o == FightOutcome.DRAW)
            assertEquals("${e.profile.id} should never knock down a perfect defender", 0, f.stats().knockdownsSuffered)
        }
    }

    @Test fun passivePlayerLosesToFirstOpponent() {
        val f = fight(TestFights.config(seed = 5))
        val feed = Feed(f)
        var t = 0L
        while (t < 900_000 && f.snapshot().phase != FightPhase.ENDED) { feed.step(); t += 16 }
        assertEquals(FightOutcome.OPPONENT_KO, f.snapshot().outcome)
        assertTrue(f.snapshot().outcome.opponentWon)
        assertEquals(TestFights.gus.profile.victoryLine, f.snapshot().tauntText)
        assertEquals(com.agorevski.haymaker.pixelart.OpponentPose.VICTORY, f.snapshot().opponentPose)
    }

    @Test fun snapshotExposesPosesTelegraphAndTaunts() {
        val f = fight(TestFights.config()); val feed = Feed(f); feed.toFighting()
        assertTrue(feed.runUntil { it.telegraph != null })
        val s = f.snapshot()
        assertTrue(s.opponentPose.name.startsWith("TELEGRAPH"))
        assertTrue(feed.allEvents.any { it is FightEvent.OpponentAttackStarted })
        feed.step(16, DefenseType.DUCK)
        assertEquals(com.agorevski.haymaker.pixelart.PlayerPose.DUCK, f.snapshot().playerPose)
        feed.step(16, events = listOf(feed.punch(PunchType.HOOK, Hand.RIGHT)))
        assertEquals(com.agorevski.haymaker.pixelart.PlayerPose.HOOK_RIGHT, f.snapshot().playerPose)
    }
}
