package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.synthetic.Stance
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class RecognitionAccuracyTest {

    private fun expectationFor(a: SyntheticBoxer.ScriptedAction): ExpectedMovement? = when (a.kind) {
        SyntheticBoxer.ActionKind.PUNCH -> ExpectedMovement(MovementKind.of(a.punch!!), a.hand)
        SyntheticBoxer.ActionKind.DEFENSE -> MovementKind.of(a.defense!!)?.let { ExpectedMovement(it) }
        else -> null
    }

    /** Randomized synthetic sessions with noise, sloppiness, varied distance/stance/tempo. */
    private fun randomizedSession(session: RecognitionTestSession, seed: Long, actions: Int, startNanos: Long): Long {
        val r = Random(seed)
        val stance = Stance.values()[r.nextInt(3)]
        val cfg = SyntheticBoxer.Config(
            stance = stance,
            shoulderWidth = 0.075f + r.nextFloat() * 0.07f,
            centerX = 0.4f + r.nextFloat() * 0.2f,
            noiseXY = 0.0015f + r.nextFloat() * 0.0025f,
            noiseZ = 0.006f + r.nextFloat() * 0.01f,
            zScale = 0.5f + r.nextFloat() * 0.5f,
            tempo = 0.85f + r.nextFloat() * 0.45f,
            sloppiness = 0.4f + r.nextFloat() * 0.6f,
            sway = 0.5f + r.nextFloat(),
            imageWidth = if (r.nextBoolean()) 720 else 1280,
            imageHeight = 1280,
            startNanos = startNanos,
        )
        val b = SyntheticBoxer(cfg, seed)
        b.idle(1500)
        val punchTypes = PunchType.values()
        val defenses = DefenseType.values().filter { it != DefenseType.NONE }
        repeat(actions) {
            when {
                r.nextFloat() < 0.65f -> {
                    val type = punchTypes[r.nextInt(punchTypes.size)]
                    val hand = when {
                        stance == Stance.SQUARE -> if (r.nextBoolean()) Hand.LEFT else Hand.RIGHT
                        type == PunchType.JAB -> b.lead
                        type == PunchType.CROSS -> b.rear
                        else -> if (r.nextBoolean()) Hand.LEFT else Hand.RIGHT
                    }
                    b.punch(hand, type)
                    // sometimes chain straight into the next punch (combo), otherwise idle
                    if (r.nextFloat() < 0.6f) b.idle(250L + r.nextInt(700))
                }
                else -> {
                    b.defense(defenses[r.nextInt(defenses.size)], holdMs = 250L + r.nextInt(500))
                    b.idle(300L + r.nextInt(600))
                }
            }
        }
        b.idle(1000)
        for (a in b.actions) {
            val e = expectationFor(a) ?: continue
            session.open(e, a.startNanos - 50_000_000L, a.endNanos + 300_000_000L, a.peakNanos)
        }
        val engine = Motion.createEngine()
        for (f in b.frames) session.onUpdate(engine.process(f))
        return b.timeNanos - cfg.startNanos
    }

    @Test
    fun randomizedAccuracyReport() {
        val session = RecognitionTestSession()
        var totalNs = 0L
        for (seed in 1L..12L) totalNs += randomizedSession(session, seed * 7919L, 40, seed * 10_000_000_000_000L)
        val report = session.report()
        println("=== Synthetic randomized recognition accuracy (${"%.1f".format(totalNs / 1e9)}s of motion) ===")
        println(report.format())
        val fpPerMin = report.falsePositives / (totalNs / 6e10)
        println("False positives per minute: ${"%.2f".format(fpPerMin)}")
        assertTrue("accuracy ${report.accuracy}", report.accuracy >= 0.9f)
        assertTrue("FP rate ${report.falsePositives}/${report.expectedTotal}", report.falsePositives <= report.expectedTotal * 0.05f)
        for ((k, s) in report.perMovement) assertTrue("$k accuracy ${s.accuracy}", s.accuracy >= 0.75f)
        assertTrue(report.meanPunchLatencyMs < 80f)
    }

    @Test
    fun sessionScoringLogic() {
        val s = RecognitionTestSession(script = RecognitionTestSession.script(MovementKind.JAB to 2, MovementKind.DUCK to 1, MovementKind.HOOK to 1))
        val ms = 1_000_000L
        assertEquals(ExpectedMovement(MovementKind.JAB), s.startNext(0))
        s.onEvent(CombatEvent.Punch(500 * ms, Hand.LEFT, PunchType.JAB, PunchTarget.HEAD, .5f, .8f, 0f, .7f, .9f, 400 * ms, 30f))
        s.startNext(3000 * ms) // second jab: player throws a cross instead
        s.onEvent(CombatEvent.Punch(3500 * ms, Hand.RIGHT, PunchType.CROSS, PunchTarget.HEAD, .5f, .8f, 0f, .7f, .9f, 3400 * ms, 50f))
        s.startNext(6000 * ms) // duck: recognized weave family -> duck then weave, duck matches
        s.onEvent(CombatEvent.DefenseStarted(6400 * ms, DefenseType.DUCK, .8f))
        s.onEvent(CombatEvent.DefenseStarted(6500 * ms, DefenseType.WEAVE_LEFT, .8f))
        s.startNext(9000 * ms) // hook: missed
        assertTrue(s.isComplete)
        s.onEvent(CombatEvent.Punch(20_000 * ms, Hand.LEFT, PunchType.UPPERCUT, PunchTarget.HEAD, .5f, .8f, 0f, .7f, .9f, 19_900 * ms, 10f)) // stray
        val r = s.report()
        assertEquals(4, r.expectedTotal)
        assertEquals(2, r.correct)
        assertEquals(1, r.misclassified)
        assertEquals(1, r.missed)
        assertEquals(1, r.falsePositives)
        assertEquals(mapOf(MovementKind.UPPERCUT to 1), r.falsePositiveKinds)
        assertEquals(30f, r.meanPunchLatencyMs, 1e-3f)
        assertEquals(1, r.confusion[MovementKind.JAB]!!["CROSS"])
        assertEquals(0.5f, r.perMovement[MovementKind.JAB]!!.accuracy, 1e-6f)
        assertTrue(r.format().contains("JAB"))
    }
}
