package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.synthetic.Stance
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefenseAndComboTest {

    @Test
    fun eachDefenseRecognizedWithContinuousState() {
        for (d in DefenseType.values().filter { it != DefenseType.NONE }) {
            for (stance in listOf(Stance.ORTHODOX, Stance.SOUTHPAW)) {
                val b = TestUtil.boxer(SyntheticBoxer.Config(stance = stance))
                val a = b.defense(d, holdMs = 500)
                b.idle(800)
                val ups = TestUtil.run(TestUtil.engine(), b.frames)
                val started = TestUtil.defenses(ups)
                assertEquals("$stance $d -> $started", listOf(d), started.map { it.type })
                val ended = TestUtil.events(ups).filterIsInstance<CombatEvent.DefenseEnded>()
                assertEquals(listOf(d), ended.map { it.type })
                // continuous state during the hold
                val mid = ups.first { it.timestampNanos >= a.peakNanos + 250_000_000L }
                assertEquals(d, mid.defense)
                assertEquals(DefenseType.NONE, ups.last().defense)
                assertTrue(TestUtil.punches(ups).isEmpty())
            }
        }
    }

    @Test
    fun slightBendDoesNotDuck() {
        val b = TestUtil.boxer()
        repeat(4) { b.slightBend(700); b.idle(400) }
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertTrue(TestUtil.defenses(ups).toString(), TestUtil.defenses(ups).isEmpty())
        assertTrue(ups.all { it.defense == DefenseType.NONE })
    }

    @Test
    fun duckHysteresisNoFlicker() {
        val b = TestUtil.boxer()
        b.defense(DefenseType.DUCK, holdMs = 2000)
        b.idle(500)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(1, TestUtil.defenses(ups).size)
    }

    @Test
    fun idleSwayProducesNoFalsePositivesOver60s() {
        for ((i, stance) in Stance.values().withIndex()) {
            val b = SyntheticBoxer(SyntheticBoxer.Config(stance = stance, sway = 1.5f, noiseXY = 0.003f, noiseZ = 0.012f), seed = 100L + i)
            b.idle(60_000)
            val ups = TestUtil.run(TestUtil.engine(), b.frames)
            val ev = TestUtil.events(ups).filter { it !is CombatEvent.TrackingChanged }
            assertTrue("$stance: $ev", ev.isEmpty())
        }
    }

    private fun comboOf(script: SyntheticBoxer.() -> Unit): List<CombatEvent.Combo> {
        val b = TestUtil.boxer()
        b.script()
        b.idle(1200)
        return TestUtil.events(TestUtil.run(TestUtil.engine(), b.frames)).filterIsInstance<CombatEvent.Combo>()
    }

    @Test
    fun combos() {
        assertEquals(listOf(PunchType.JAB, PunchType.CROSS), comboOf { jab(); cross() }.last().sequence)
        assertEquals(
            listOf(PunchType.JAB, PunchType.CROSS, PunchType.HOOK),
            comboOf { jab(); cross(); punch(Hand.LEFT, PunchType.HOOK) }.last().sequence,
        )
        val dj = comboOf { jab(); jab(); cross() }
        assertEquals(listOf(PunchType.JAB, PunchType.JAB, PunchType.CROSS), dj.last().sequence)
        assertEquals(listOf(2, 3), dj.map { it.count })
        assertEquals(
            listOf(PunchType.HOOK, PunchType.UPPERCUT),
            comboOf { punch(Hand.LEFT, PunchType.HOOK); punch(Hand.RIGHT, PunchType.UPPERCUT) }.last().sequence,
        )
        assertEquals(
            listOf(PunchType.BODY, PunchType.CROSS),
            comboOf { punch(Hand.LEFT, PunchType.BODY); cross() }.last().sequence,
        )
    }

    @Test
    fun comboBreaksAfterGap() {
        val c = comboOf { jab(); idle(1200); cross() }
        assertTrue(c.toString(), c.isEmpty())
    }

    @Test
    fun punchWhileSlippingStillCounts() {
        val b = TestUtil.boxer()
        b.defense(DefenseType.SLIP_LEFT, holdMs = 100)
        b.cross()
        b.idle(600)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(DefenseType.SLIP_LEFT), TestUtil.defenses(ups).map { it.type })
        assertEquals(listOf(PunchType.CROSS), TestUtil.punches(ups).map { it.type })
    }

    @Test
    fun footworkDetected() {
        val b = TestUtil.boxer()
        b.step(FootworkType.LEFT); b.idle(800)
        b.step(FootworkType.RIGHT); b.idle(800)
        b.step(FootworkType.FORWARD); b.idle(800)
        b.step(FootworkType.BACKWARD); b.idle(800)
        val fw = TestUtil.events(TestUtil.run(TestUtil.engine(), b.frames)).filterIsInstance<CombatEvent.Footwork>()
        assertEquals(listOf(FootworkType.LEFT, FootworkType.RIGHT, FootworkType.FORWARD, FootworkType.BACKWARD), fw.map { it.type })
    }
}
