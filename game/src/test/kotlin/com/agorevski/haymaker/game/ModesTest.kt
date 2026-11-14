package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.BoxerLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CareerTest {
    private val roster = OpponentRoster.profiles

    @Test fun progressionUnlocksInOrderAndAwardsBelts() {
        var s = CareerState()
        assertEquals(listOf(roster[0]), Career.unlockedOpponents(s))
        assertFalse(Career.isUnlocked(s, roster[1].id))
        // Locked opponents can't be recorded.
        assertEquals(s, Career.recordFight(s, roster[3].id, FightOutcome.PLAYER_KO).state)

        val loss = Career.recordFight(s, roster[0].id, FightOutcome.OPPONENT_KO)
        assertFalse(loss.won)
        assertTrue(loss.newlyUnlocked.isEmpty())
        assertEquals(1, loss.state.lossesTo[roster[0].id])
        assertTrue(Career.rivalryLine(loss.state, roster[0].id)!!.contains("Rematch"))
        s = loss.state

        val draw = Career.recordFight(s, roster[0].id, FightOutcome.DRAW)
        assertEquals(1, draw.state.draws)
        assertTrue(draw.newlyUnlocked.isEmpty())

        val win = Career.recordFight(draw.state, roster[0].id, FightOutcome.PLAYER_KO)
        assertTrue(win.won)
        assertEquals(listOf(roster[1]), win.newlyUnlocked)
        s = win.state

        val league0 = OpponentRoster.inLeague(0)
        var last: CareerResult? = null
        for (o in league0.drop(1)) { last = Career.recordFight(s, o.id, FightOutcome.PLAYER_TKO); s = last.state }
        assertNotNull(last!!.leagueCleared)
        assertEquals(OpponentRoster.leagues[0].beltName, last.beltAwarded)
        assertEquals("league_0", last.storyBeat!!.id)
        assertEquals(1, s.currentLeague)
        assertTrue(Career.isLeagueCleared(s, 0))
        assertEquals(OpponentRoster.inLeague(1).first(), Career.nextOpponent(s))

        for (o in roster) if (o.id !in s.defeated) s = Career.recordFight(s, o.id, FightOutcome.PLAYER_KO).state
        assertTrue(s.completed)
        assertEquals(OpponentRoster.leagues.size, s.belts.size)
        assertNull(Career.nextOpponent(s))
        assertEquals(roster.size, Career.unlockedOpponents(s).size)
    }

    @Test fun storyAndRivalryFlavorExists() {
        assertTrue(Career.storyBeats.size >= OpponentRoster.leagues.size + 1)
        assertNotNull(Career.startBeat(CareerState()))
        assertNotNull(Career.rivalryLine(CareerState(), "goliath_kingsley"))
    }
}

class ArcadeTest {
    private fun stats(score: Long, combo: Int = 3) = FightStats(score = score, maxCombo = combo)

    @Test fun scoringStreaksEscalationAndEnd() {
        val run = ArcadeRun(seed = 3)
        val first = run.nextFightConfig(BoxerLook())
        assertEquals(GameMode.ARCADE, first.mode)
        assertEquals(0, first.opponent.league)
        val r1 = run.recordResult(FightOutcome.PLAYER_KO, stats(1000))
        assertEquals(((1000 + 1000 + 2000) * 1.1f).toLong(), r1.points)
        val r2 = run.recordResult(FightOutcome.PLAYER_TKO, stats(1000))
        assertEquals(((1000 + 2000 + 1000) * 1.2f).toLong(), r2.points)
        assertEquals(2, run.streak)
        assertTrue(run.difficultyFor(12) > run.difficultyFor(0))
        assertTrue(run.maxLeagueFor(10) > run.maxLeagueFor(0))
        var guard = 0
        while (!run.isOver && guard++ < 20) {
            run.nextFightConfig(BoxerLook())
            run.recordResult(if (guard < 8) FightOutcome.PLAYER_KO else FightOutcome.OPPONENT_KO, stats(500, combo = guard))
        }
        assertTrue(run.isOver)
        val sum = run.summary()
        assertEquals(run.score, sum.score)
        assertEquals(9, sum.wins)
        assertTrue(sum.bestCombo >= 8)
        try { run.nextFightConfig(BoxerLook()); fail() } catch (_: IllegalStateException) {}
    }

    @Test fun deterministicRotationAvoidsImmediateRepeats() {
        fun seq(seed: Long) = ArcadeRun(seed).let { r -> (0 until 10).map { r.currentOpponent().id.also { _ -> r.recordResult(FightOutcome.PLAYER_KO, FightStats()) } } }
        assertEquals(seq(11), seq(11))
        val s = seq(11)
        for (i in 1 until s.size) assertTrue(s[i] != s[i - 1])
    }

    @Test fun highScoreTable() {
        var rec = ArcadeRecords()
        for (i in 1..12) rec = ArcadeScores.submit(rec, ArcadeRunSummary(i * 100L, i, i / 2, i, Difficulty.NORMAL, i))
        assertEquals(ArcadeScores.MAX_ENTRIES, rec.highScores.size)
        assertEquals(1200L, rec.bestScore)
        assertEquals(1200L, rec.highScores.first().score)
        assertEquals(12, rec.bestStreak)
        assertEquals(12, rec.totalRuns)
        assertFalse(ArcadeScores.isHighScore(rec, 150))
        assertTrue(ArcadeScores.isHighScore(rec, 5000))
    }
}

class SaveCodecTest {
    private fun sampleProfile(): PlayerProfile {
        val p = PlayerProfile.new("p1", "Rocky Road", "showboat", nowMs = 123)
        return p.copy(
            customization = Customization(gloves = "gloves_blue", hair = "hair_afro", skinTone = 0xFF8D5524.toInt()),
            calibration = CalibrationData.fromProfile(CalibrationProfile(shoulderWidth = 0.21f, calibrated = true)),
            settings = Settings(difficulty = Difficulty.HARD, showSkeletonOverlay = false, orientation = OrientationPref.LANDSCAPE),
            career = CareerState(defeated = setOf("gus_pemberton"), wins = 1, lossesTo = mapOf("biff_lowry" to 2)),
            arcade = ArcadeScores.submit(ArcadeRecords(), ArcadeRunSummary(9000, 4, 2, 7, Difficulty.HARD, 5)),
            training = mapOf("jab_drill" to TrainingRecord("jab_drill", 2, 900, 0.8f, 350)),
            achievements = setOf("first_win"),
        )
    }

    @Test fun roundTrip() {
        val save = SaveFile(profiles = listOf(sampleProfile(), PlayerProfile.new("p2", "Second")), activeProfileId = "p1")
        val text = SaveCodec.encode(save)
        assertEquals(save, SaveCodec.decode(text))
        assertEquals(sampleProfile(), SaveCodec.decodeProfile(SaveCodec.encodeProfile(sampleProfile())))
    }

    @Test fun calibrationConvertsBothWays() {
        val cp = CalibrationProfile(shoulderWidth = 0.2f, torsoLength = 0.33f, punchThresholdScale = 0.8f, calibrated = true)
        assertEquals(cp, CalibrationData.fromProfile(cp).toProfile())
    }

    @Test fun tolerantDecoding() {
        val text = """{"version":1,"futureField":{"x":1},"profiles":[{"id":"a","name":"Ann","settings":{"difficulty":"NIGHTMARE","musicVolume":0.3,"newToggle":true},"career":{"wins":3}}]}"""
        val save = SaveCodec.decode(text)
        val p = save.profiles.single()
        assertEquals("Ann", p.name)
        assertEquals(Difficulty.NORMAL, p.settings.difficulty) // unknown enum -> default
        assertEquals(0.3f, p.settings.musicVolume, 0f)
        assertEquals(3, p.career.wins)
        assertEquals("brawler", p.archetypeId)
        assertTrue(p.unlockedCosmetics.isNotEmpty())
    }

    @Test fun migratesLegacySingleProfileAndRejectsGarbage() {
        val legacy = """{"id":"old","name":"Legacy","achievements":["first_win"]}"""
        val save = SaveCodec.decode(legacy)
        assertEquals("old", save.activeProfileId)
        assertEquals(setOf("first_win"), save.profiles.single().achievements)
        assertEquals(SaveCodec.CURRENT_VERSION, save.version)
        assertNull(SaveCodec.decodeOrNull("{not json"))
        try { SaveCodec.decode("[1,2,3]"); fail() } catch (_: SaveFormatException) {}
    }
}

class TrainingTest {
    private var nanos = 0L
    private fun upd(events: List<CombatEvent> = emptyList(), defense: DefenseType = DefenseType.NONE, tracking: TrackingState = TrackingState.GOOD): MotionUpdate {
        nanos += 16_000_000
        return MotionUpdate(nanos, events, defense, tracking, emptySet(), emptyList())
    }
    private fun punch(type: PunchType, hand: Hand = Hand.LEFT) =
        CombatEvent.Punch(nanos, hand, type, PunchTarget.HEAD, 0.9f, 0.9f, 0.9f, 0.9f, 1f, nanos, 30f)

    private fun DrillSession.until(cond: (DrillSnapshot) -> Boolean, maxMs: Long = 10_000): Boolean {
        var t = 0L
        while (t < maxMs) { if (cond(snapshot())) return true; tick(16, upd()); t += 16 }
        return cond(snapshot())
    }

    @Test fun punchDrillScoresCorrectPunchesAndMissesWrongOnes() {
        val s = DrillSession(Drills.byId("power_drill")!!, seed = 1)
        assertTrue(s.until({ it.prompt != null }))
        val p = s.snapshot().prompt as DrillPrompt.ThrowPunch
        s.tick(16, upd()); s.tick(16, upd())
        val ev = s.tick(16, upd(listOf(punch(p.type))))
        assertTrue(ev.any { it is DrillEvent.Success })
        assertTrue(s.snapshot().score > 100)
        assertTrue(s.until({ it.prompt != null }))
        val wrong = PunchType.entries.first { it != (s.snapshot().prompt as DrillPrompt.ThrowPunch).type }
        assertTrue(s.tick(16, upd(listOf(punch(wrong)))).any { it is DrillEvent.Miss })
        assertTrue(s.until({ it.prompt != null }))
        assertTrue(s.until({ it.misses == 2 }, 3000)) // timeout miss
        val r = s.stop()
        assertEquals(1, r.hits)
        assertEquals(2, r.misses)
        assertEquals(1f / 3f, r.accuracy, 0.001f)
        assertNotNull(r.avgReactionMs)
    }

    @Test fun defenseDrillAcceptsHeldDefense() {
        val s = DrillSession(Drills.byId("guard_drill")!!, seed = 2)
        assertTrue(s.until({ it.prompt != null }))
        val p = s.snapshot().prompt as DrillPrompt.Defend
        assertTrue(s.tick(16, upd(defense = p.accepted.first())).any { it is DrillEvent.Success })
    }

    @Test fun comboDrillRequiresSequence() {
        val s = DrillSession(Drills.byId("combo_12")!!)
        assertTrue(s.until({ it.prompt != null }))
        s.tick(16, upd(listOf(punch(PunchType.JAB))))
        assertEquals(1, s.snapshot().comboProgress)
        val ev = s.tick(16, upd(listOf(punch(PunchType.CROSS, Hand.RIGHT))))
        val succ = ev.filterIsInstance<DrillEvent.Success>().single()
        assertTrue(succ.points >= 200)
    }

    @Test fun timingDrillRewardsOnBeat() {
        val s = DrillSession(Drills.byId("timing")!!)
        assertTrue(s.until({ it.prompt != null }))
        var t = 0L
        while (t < 990) { s.tick(16, upd()); t += 16 }
        assertTrue(s.tick(16, upd(listOf(punch(PunchType.JAB)))).any { it is DrillEvent.Success })
        assertTrue(s.until({ it.prompt != null }))
        assertTrue(s.tick(16, upd(listOf(punch(PunchType.JAB)))).any { it is DrillEvent.Miss && it.reason == "Too early" })
    }

    @Test fun trackingLossPausesWithoutPenalty() {
        val s = DrillSession(Drills.byId("slip_drill")!!)
        assertTrue(s.until({ it.prompt != null }))
        assertTrue(s.tick(16, upd(tracking = TrackingState.LOST)).any { it is DrillEvent.Paused })
        repeat(400) { s.tick(16, upd(tracking = TrackingState.LOST)) }
        assertEquals(0, s.snapshot().misses)
        assertTrue(s.snapshot().paused)
        val left = s.snapshot().timeLeftMs
        repeat(70) { s.tick(16, upd()) }
        assertFalse(s.snapshot().paused)
        assertTrue(s.snapshot().timeLeftMs >= left - 200)
    }

    @Test fun freePracticeAndFinish() {
        val s = DrillSession(Drills.byId("free")!!)
        s.tick(16, upd(listOf(punch(PunchType.HOOK))))
        s.tick(16, upd(listOf(punch(PunchType.JAB))))
        var finished: DrillResult? = null
        var t = 0L
        while (finished == null && t < 130_000) { s.tick(100, upd()).filterIsInstance<DrillEvent.Finished>().firstOrNull()?.let { finished = it.result }; t += 100 }
        assertEquals(2, finished!!.hits)
        assertEquals(mapOf("HOOK" to 1, "JAB" to 1), finished!!.punchCounts)
        assertTrue(Drills.all.map { it.type }.toSet().size == DrillType.entries.size)
    }
}

class ProgressionTest {
    @Test fun careerWinUnlocksCosmeticsAndAchievements() {
        val p = PlayerProfile.new("x", "X")
        assertFalse("gloves_newsprint" in p.unlockedCosmetics)
        val stats = FightStats(maxCombo = 6, hitsTaken = 0, fightDurationMs = 60_000)
        val up = Progression.recordFight(p, FightRecord("gus_pemberton", GameMode.CAREER, Difficulty.NORMAL, FightOutcome.PLAYER_KO, stats))
        val np = up.profile
        assertTrue("gus_pemberton" in np.career.defeated)
        assertTrue(up.newCosmetics.any { it.id == "gloves_newsprint" })
        assertTrue("gloves_newsprint" in np.unlockedCosmetics)
        assertTrue(np.achievements.containsAll(listOf("first_win", "first_ko", "untouchable", "combo_5")))
        assertTrue(up.newCosmetics.any { it.id == "acc_mask" }) // untouchable reward
        assertEquals(1, np.lifetime.wins)
        // Exhibition fights don't touch the career.
        val ex = Progression.recordFight(np, FightRecord("biff_lowry", GameMode.EXHIBITION, Difficulty.NORMAL, FightOutcome.PLAYER_KO, stats))
        assertFalse("biff_lowry" in ex.profile.career.defeated)
        assertTrue(ex.newAchievements.isEmpty())
    }

    @Test fun cosmeticsApplyOnlyWhenUnlocked() {
        val base = PlayerArchetypes.byId("brawler").look
        val c = Customization(gloves = "gloves_gold", trunks = "trunks_black", hair = "hair_afro")
        val locked = Cosmetics.applyTo(base, c, Cosmetics.defaults)
        assertEquals(base.gloves, locked.gloves)
        assertEquals(0xFF212121.toInt(), locked.trunks)
        assertEquals(com.agorevski.haymaker.pixelart.HairStyle.AFRO, locked.hair)
        val unlocked = Cosmetics.applyTo(base, c, Cosmetics.defaults + "gloves_gold")
        assertEquals(0xFFFFD700.toInt(), unlocked.gloves)
        assertTrue(Cosmetics.all.map { it.slot }.toSet().size == CosmeticSlot.entries.size)
        assertEquals(Cosmetics.all.size, Cosmetics.all.map { it.id }.toSet().size)
        Cosmetics.all.forEach { assertTrue(it.unlock.describe().isNotBlank()) }
    }

    @Test fun drillsAndArcadeFeedProfile() {
        var p = PlayerProfile.new("y", "Y")
        val r = DrillResult("jab_drill", 1500, 10, 2, 10 / 12f, 420, 6, mapOf("JAB" to 12), 45_000)
        val up = Progression.recordDrill(p, r)
        p = up.profile
        assertEquals(1, p.training["jab_drill"]!!.sessions)
        assertTrue("training_first" in p.achievements)
        assertTrue(up.newCosmetics.any { it.id == "entrance_shadowbox" })
        val a = Progression.recordArcadeRun(p, ArcadeRunSummary(60_000, 6, 4, 9, Difficulty.HARD, 7))
        assertEquals(60_000L, a.profile.arcade.bestScore)
        assertTrue(a.profile.achievements.containsAll(listOf("arcade_10k", "arcade_50k", "arcade_streak_5")))
        assertTrue("gloves_arcade" in a.profile.unlockedCosmetics)
        assertTrue("entrance_fireworks" in a.profile.unlockedCosmetics)
    }
}
