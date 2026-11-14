package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.synthetic.Stance
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PunchRecognitionTest {

    private fun single(stance: Stance, hand: Hand, type: PunchType, cfg: SyntheticBoxer.Config = SyntheticBoxer.Config(stance = stance), seed: Long = 7L): List<CombatEvent.Punch> {
        val b = TestUtil.boxer(cfg, seed)
        b.punch(hand, type); b.idle(800)
        return TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
    }

    /** Expected label for a straight punch: lead hand = jab, rear hand = cross. */
    private fun cases(stance: Stance): List<Triple<Hand, PunchType, PunchType>> {
        val lead = if (stance == Stance.SOUTHPAW) Hand.RIGHT else Hand.LEFT
        val rear = if (lead == Hand.LEFT) Hand.RIGHT else Hand.LEFT
        val l = mutableListOf(Triple(lead, PunchType.JAB, PunchType.JAB), Triple(rear, PunchType.CROSS, PunchType.CROSS))
        for (h in Hand.values()) for (t in listOf(PunchType.HOOK, PunchType.UPPERCUT, PunchType.BODY)) l += Triple(h, t, t)
        return l
    }

    @Test
    fun everyPunchTypeEachHandOrthodoxAndSouthpaw() {
        for (stance in listOf(Stance.ORTHODOX, Stance.SOUTHPAW)) {
            for ((hand, thrown, expected) in cases(stance)) {
                val p = single(stance, hand, thrown)
                assertEquals("$stance $hand $thrown -> $p", 1, p.size)
                assertEquals("$stance $hand $thrown", expected, p[0].type)
                assertEquals(hand, p[0].hand)
                assertEquals(if (expected == PunchType.BODY) PunchTarget.BODY else PunchTarget.HEAD, p[0].target)
            }
        }
    }

    @Test
    fun squareStanceUsesRotationForCross() {
        for (hand in Hand.values()) {
            assertEquals(PunchType.JAB, single(Stance.SQUARE, hand, PunchType.JAB).single().type)
            assertEquals(PunchType.CROSS, single(Stance.SQUARE, hand, PunchType.CROSS).single().type)
        }
    }

    @Test
    fun metricsAreSaneAndCrossRotatesMoreThanJab() {
        val jab = single(Stance.ORTHODOX, Hand.LEFT, PunchType.JAB).single()
        val cross = single(Stance.ORTHODOX, Hand.RIGHT, PunchType.CROSS).single()
        for (p in listOf(jab, cross)) {
            assertTrue(p.speed in 0.2f..1.5f)
            assertTrue(p.extension in 0.6f..1.2f)
            assertTrue(p.technique in 0.2f..1f)
            assertTrue(p.confidence in 0.3f..1f)
            assertTrue("latency ${p.latencyMs}", p.latencyMs in 0f..120f)
            assertTrue(p.startNanos < p.timestampNanos)
        }
        assertTrue("cross rot ${cross.rotation} vs jab ${jab.rotation}", cross.rotation > jab.rotation)
    }

    @Test
    fun worksAtDifferentDistancesAndAspect() {
        for (sw in listOf(0.07f, 0.11f, 0.16f)) {
            for ((w, h) in listOf(720 to 1280, 1280 to 720)) {
                val cfg = SyntheticBoxer.Config(shoulderWidth = sw, imageWidth = w, imageHeight = h, hipY = if (h < w) 0.55f else 0.6f)
                for (type in PunchType.values()) {
                    val hand = if (type == PunchType.CROSS) Hand.RIGHT else Hand.LEFT
                    val p = single(Stance.ORTHODOX, hand, type, cfg)
                    assertEquals("sw=$sw ${w}x$h $type -> $p", listOf(type), p.map { it.type })
                }
            }
        }
    }

    @Test
    fun heldExtendedArmCountsOnce() {
        val b = TestUtil.boxer()
        b.punch(Hand.LEFT, PunchType.JAB, retract = false)
        b.hold(3000)
        b.idle(1000) // finally retract (idle returns to guard)
        val p = TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
        assertEquals(p.toString(), 1, p.size)
    }

    @Test
    fun rapidRepeatedJabsEachCount() {
        val b = TestUtil.boxer()
        repeat(5) { b.jab() }
        b.idle(800)
        val p = TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
        assertEquals(p.toString(), List(5) { PunchType.JAB }, p.map { it.type })
    }

    @Test
    fun bothHandsIndependentInCombination() {
        val b = TestUtil.boxer()
        b.jab(); b.cross(); b.punch(Hand.LEFT, PunchType.HOOK); b.punch(Hand.RIGHT, PunchType.UPPERCUT); b.idle(800)
        val p = TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
        assertEquals(listOf(Hand.LEFT, Hand.RIGHT, Hand.LEFT, Hand.RIGHT), p.map { it.hand })
        assertEquals(listOf(PunchType.JAB, PunchType.CROSS, PunchType.HOOK, PunchType.UPPERCUT), p.map { it.type })
    }

    @Test
    fun guardChangesAreNotPunches() {
        val b = TestUtil.boxer()
        b.defense(DefenseType.BODY_GUARD, 600)
        b.defense(DefenseType.HIGH_GUARD, 600)
        b.relaxedArms(800)
        b.tPose(500)
        b.idle(800)
        val p = TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
        assertTrue(p.toString(), p.isEmpty())
    }

    @Test
    fun sensitivityScaleAffectsThresholds() {
        val b = TestUtil.boxer(SyntheticBoxer.Config(tempo = 1.6f))
        b.jab(); b.idle(600)
        val strict = TestUtil.engine().apply { calibration = calibration.copy(punchThresholdScale = 2f) }
        val easy = TestUtil.engine().apply { calibration = calibration.copy(punchThresholdScale = 0.7f) }
        val nStrict = TestUtil.punches(TestUtil.run(strict, b.frames)).size
        val nEasy = TestUtil.punches(TestUtil.run(easy, b.frames)).size
        assertEquals(1, nEasy)
        assertEquals(0, nStrict)
    }
}
