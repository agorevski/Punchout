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

/** Phantom skeletons modelled on detections logged in an empty room (Pixel 8 Pro, ceiling lamps). */
class PhantomPersonTest {
    private val rnd = java.util.Random(3)

    /** 33 landmarks around the given core; non-core landmarks scattered with mid visibility. */
    private fun skeleton(
        nose: Pair<Float, Float>, ls: Pair<Float, Float>, rs: Pair<Float, Float>, lh: Pair<Float, Float>, rh: Pair<Float, Float>,
        vis: Float = 0.95f, hipPresence: Float = 0.95f,
    ): List<Landmark> = List(PoseIndex.COUNT) { i ->
        val (p, pres) = when (i) {
            PoseIndex.NOSE -> nose to 0.95f
            PoseIndex.LEFT_SHOULDER -> ls to 0.95f
            PoseIndex.RIGHT_SHOULDER -> rs to 0.95f
            PoseIndex.LEFT_HIP -> lh to hipPresence
            PoseIndex.RIGHT_HIP -> rh to hipPresence
            else -> (rnd.nextFloat() to rnd.nextFloat()) to 0.6f
        }
        val v = if (i in listOf(PoseIndex.NOSE, PoseIndex.LEFT_SHOULDER, PoseIndex.RIGHT_SHOULDER, PoseIndex.LEFT_HIP, PoseIndex.RIGHT_HIP)) vis else 0.6f
        Landmark(p.first, p.second, 0f, v, pres)
    }

    private fun run(ms: Int, gen: (Int) -> List<Landmark>): List<MotionUpdate> {
        val e = TestUtil.engine()
        return (0 until ms / 33).map { k -> e.process(PoseFrame(1_000_000_000L + k * 33_333_333L, gen(k), 480, 640)) }
    }

    private fun assertStaysLost(ups: List<MotionUpdate>) {
        assertTrue(ups.all { it.tracking == TrackingState.LOST })
        assertTrue(TestUtil.events(ups).none { it is CombatEvent.TrackingChanged })
    }

    @Test
    fun headOnShoulderLineStaysLost() = assertStaysLost(run(3000) {
        skeleton(0.43f to 0.82f, 0.49f to 0.825f, 0.375f to 0.825f, 0.48f to 0.94f, 0.39f to 0.94f)
    })

    @Test
    fun lowPresenceHipsAndStretchedTorsoStayLost() = assertStaysLost(run(3000) {
        skeleton(0.05f to 0.74f, 0.08f to 0.81f, 0.02f to 0.81f, 0.08f to 1.0f, 0.03f to 1.0f, hipPresence = 0.14f)
    })

    @Test
    fun headOutOfFrameStaysLost() = assertStaysLost(run(3000) {
        skeleton(-0.03f to 0.67f, 0.03f to 0.72f, -0.03f to 0.72f, 0.03f to 0.89f, -0.02f to 0.89f)
    })

    @Test
    fun jitteryPlausibleShapesStayLost() = assertStaysLost(run(3000) {
        // Plausible proportions, but the "body" jumps around the frame every frame.
        val cx = 0.2f + rnd.nextFloat() * 0.6f; val cy = 0.3f + rnd.nextFloat() * 0.3f; val w = 0.08f + rnd.nextFloat() * 0.15f
        skeleton(cx to cy - 0.6f * w, cx + w / 2 to cy, cx - w / 2 to cy, cx + w / 3 to cy + 1.4f * w, cx - w / 3 to cy + 1.4f * w)
    })

    @Test
    fun realPlayerStillAcquiresAndPhantomAfterwardIsDropped() {
        val b = SyntheticBoxer().apply { idle(1500) }
        val e = TestUtil.engine()
        val ups = b.frames.map { e.process(it) }.toMutableList()
        assertEquals(TrackingState.GOOD, ups.last().tracking)
        // The player leaves and MediaPipe latches onto an impossible skeleton (head well below the hips).
        val t0 = b.frames.last().timestampNanos
        repeat(30) { k ->
            ups += e.process(PoseFrame(t0 + (k + 1) * 33_333_333L, skeleton(0.5f to 0.9f, 0.55f to 0.5f, 0.45f to 0.5f, 0.55f to 0.3f, 0.45f to 0.3f), 720, 1280))
        }
        assertEquals(TrackingState.LOST, ups.last().tracking)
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
