package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingTest {
    private fun states(ups: List<MotionUpdate>) =
        TestUtil.events(ups).filterIsInstance<CombatEvent.TrackingChanged>().map { it.state }

    @Test
    fun startsLostThenGoodAfterStableFrames() {
        val b = SyntheticBoxer().apply { idle(1500) }
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(TrackingState.LOST, ups.first().tracking)
        assertEquals(listOf(TrackingState.GOOD), states(ups))
        val goodAt = ups.first { it.tracking == TrackingState.GOOD }.timestampNanos - ups.first().timestampNanos
        assertTrue(goodAt / 1e6 in 650.0..800.0)
    }

    @Test
    fun shortDropoutDoesNotLoseTracking() {
        val b = TestUtil.boxer()
        b.dropout(200)
        b.idle(500)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD), states(ups))
    }

    @Test
    fun longDropoutLosesAndRecoversWithHysteresis() {
        val b = TestUtil.boxer()
        b.dropout(1000)
        b.idle(400) // not enough to recover (700ms)
        val ups1 = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD, TrackingState.LOST), states(ups1))
        assertTrue(ups1.last().tracking == TrackingState.LOST)
        b.idle(500)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD, TrackingState.LOST, TrackingState.GOOD), states(ups))
        val lostAt = TestUtil.events(ups).filterIsInstance<CombatEvent.TrackingChanged>()[1]
        assertTrue(TrackingIssue.NO_PERSON in lostAt.issues)
    }

    @Test
    fun flickeringDetectionDoesNotOscillate() {
        val b = TestUtil.boxer()
        repeat(10) { b.dropout(150); b.idle(200) }
        b.idle(1000)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD), states(ups))
    }

    @Test
    fun cameraStallGapLosesTrackingAndResetsMotionHistory() {
        val b = TestUtil.boxer()
        b.punch(Hand.LEFT, PunchType.JAB, retract = false)
        b.hold(300)
        b.gap(1500)
        b.idle(1500) // retracts after the gap: no phantom punch
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD, TrackingState.LOST, TrackingState.GOOD), states(ups))
        assertEquals(1, TestUtil.punches(ups).size)
        assertTrue(TrackingIssue.HIGH_LATENCY in ups.first { it.tracking == TrackingState.LOST && it.timestampNanos > 3_000_000_000L }.issues)
    }

    @Test
    fun occludedWristDegradesAndIgnoresThatLimbOnly() {
        val b = TestUtil.boxer()
        b.occluded(setOf(PoseIndex.RIGHT_WRIST, PoseIndex.RIGHT_ELBOW)) {
            idle(500)
            punch(Hand.RIGHT, PunchType.CROSS) // invisible: must not be recognized
            jab()
            idle(500)
        }
        b.idle(1000)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertEquals(listOf(TrackingState.GOOD, TrackingState.DEGRADED, TrackingState.GOOD), states(ups))
        assertEquals(listOf(Hand.LEFT to PunchType.JAB), TestUtil.punches(ups).map { it.hand to it.type })
    }

    @Test
    fun recoveryAfterOcclusionRecognizesAgain() {
        val b = TestUtil.boxer()
        b.occluded(setOf(PoseIndex.LEFT_WRIST)) { idle(800) }
        b.idle(300)
        b.jab()
        b.idle(500)
        val p = TestUtil.punches(TestUtil.run(TestUtil.engine(), b.frames))
        assertEquals(listOf(PunchType.JAB), p.map { it.type })
    }

    @Test
    fun lostTrackingEndsDefenseAndClearsCombos() {
        val b = TestUtil.boxer()
        b.moveTo(b.guardPose().copy(drop = 0.85f, hipDrop = 0.3f), 200)
        b.hold(400)
        b.dropout(800)
        b.idle(1000)
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        val ev = TestUtil.events(ups)
        assertTrue(ev.any { it is CombatEvent.DefenseEnded && it.type == DefenseType.DUCK })
        assertEquals(DefenseType.NONE, ups.last().defense)
    }

    @Test
    fun feetOutOfFrameIsWarningOnly() {
        val b = SyntheticBoxer(SyntheticBoxer.Config(hipY = 0.82f)).apply { idle(1500); jab(); idle(500) }
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        assertTrue(TrackingIssue.FEET_OUT_OF_FRAME in ups.last().issues)
        assertEquals(TrackingState.GOOD, ups.last().tracking)
        assertEquals(1, TestUtil.punches(ups).size)
    }

    @Test
    fun debugAndSmoothedOutputs() {
        val b = TestUtil.boxer()
        val ups = TestUtil.run(TestUtil.engine(), b.frames)
        val u = ups.last()
        assertEquals(PoseIndex.COUNT, u.smoothed.size)
        for (k in listOf("lElbowAngle", "rElbowAngle", "lWristSpeed", "duckDrop", "lateral", "yawDeg", "fps")) assertTrue(k, k in u.debug)
        assertTrue(u.debug["fps"]!! in 25f..35f)
    }
}

class PerformanceTest {
    @Test
    fun processingIsCheap() {
        val b = SyntheticBoxer(SyntheticBoxer.Config(sloppiness = 0.5f))
        b.idle(1000)
        repeat(60) { b.jab(); b.cross(); b.punch(Hand.LEFT, PunchType.HOOK); b.defense(DefenseType.DUCK, 200) }
        val frames = b.frames
        val e = TestUtil.engine()
        for (f in frames.take(300)) e.process(f) // warm up JIT
        e.reset()
        val t0 = System.nanoTime()
        for (f in frames) e.process(f)
        val usPerFrame = (System.nanoTime() - t0) / 1000.0 / frames.size
        println("Engine cost: %.1f us/frame over %d frames (debug map on)".format(usPerFrame, frames.size))
        assertTrue("too slow: $usPerFrame us/frame", usPerFrame < 1000.0)
    }
}
