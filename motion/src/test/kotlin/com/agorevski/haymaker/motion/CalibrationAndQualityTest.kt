package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationAndQualityTest {

    @Test
    fun guidedCalibrationCompletesWithSyntheticPlayer() {
        val b = SyntheticBoxer(SyntheticBoxer.Config(sway = 0.5f))
        b.idle(3800)                      // positioning (1s) + neutral (2s)
        b.defense(DefenseType.HIGH_GUARD, 1600)
        b.tPose(1200)
        b.idle(300)
        b.defense(DefenseType.DUCK, 300)
        b.idle(500)
        val cal = Motion.createCalibrator()
        val steps = LinkedHashSet<CalibrationStep>()
        var last: CalibrationStatus? = null
        var lastProgress = 0f
        for (f in b.frames) {
            val s = cal.feed(f)
            steps += s.step
            assertTrue("progress monotonic", s.progress >= lastProgress - 0.31f)
            lastProgress = s.progress
            assertTrue(s.instruction.isNotBlank())
            last = s
        }
        assertEquals(CalibrationStep.values().toList(), steps.toList())
        assertTrue(last!!.done)
        assertEquals(1f, last.progress, 1e-6f)
        val p = cal.result()
        assertTrue(p.calibrated)
        val sw = 0.11f
        assertEquals(sw, p.shoulderWidth, sw * 0.15f)
        assertEquals(1.3f * sw, p.torsoLength, sw * 0.25f)
        assertTrue("arm ${p.leftArmLength}", p.leftArmLength in 1.4f * sw..1.8f * sw)
        assertTrue("arm ${p.rightArmLength}", p.rightArmLength in 1.4f * sw..1.8f * sw)
        assertTrue(p.guardWristY < p.neutralWristY)
        assertTrue("duck ${p.duckDepth}", p.duckDepth in 0.4f..0.9f)
        assertTrue(p.bodyHeight in 0.35f..0.6f)

        // the calibrated profile drives an engine that still recognizes everything
        val e = Motion.createEngine(p)
        val g = TestUtil.boxer()
        g.jab(); g.cross(); g.defense(DefenseType.HIGH_GUARD); g.defense(DefenseType.DUCK); g.idle(500)
        val ups = TestUtil.run(e, g.frames)
        assertEquals(listOf(PunchType.JAB, PunchType.CROSS), TestUtil.punches(ups).map { it.type })
        assertEquals(listOf(DefenseType.HIGH_GUARD, DefenseType.DUCK), TestUtil.defenses(ups).map { it.type })
    }

    @Test
    fun calibrationWaitsWhilePlayerIsMissingOrBadlyPlaced() {
        val cal = Motion.createCalibrator()
        val b = SyntheticBoxer(SyntheticBoxer.Config(shoulderWidth = 0.3f, hipY = 0.75f)) // far too close
        b.idle(3000)
        var s: CalibrationStatus? = null
        for (f in b.frames) s = cal.feed(f)
        assertEquals(CalibrationStep.POSITIONING, s!!.step)
        assertTrue(TrackingIssue.TOO_CLOSE in s.issues)
        assertTrue(s.instruction.contains("Step back"))
        val empty = SyntheticBoxer().apply { dropout(500) }.frames
        for (f in empty) s = cal.feed(f)
        assertTrue(TrackingIssue.NO_PERSON in s!!.issues)
        assertFalse(s.done)
        cal.reset()
        assertFalse(cal.result().calibrated)
    }

    private fun issues(cfg: SyntheticBoxer.Config): Set<TrackingIssue> {
        val b = SyntheticBoxer(cfg).apply { hold(100) }
        return Motion.qualityChecker().check(b.frames.last())
    }

    @Test
    fun qualityChecker() {
        val good = issues(SyntheticBoxer.Config())
        assertTrue(good.toString(), good.isEmpty())
        assertTrue(TrackingIssue.TOO_FAR in issues(SyntheticBoxer.Config(shoulderWidth = 0.05f)))
        assertTrue(TrackingIssue.TOO_CLOSE in issues(SyntheticBoxer.Config(shoulderWidth = 0.25f)))
        assertTrue(TrackingIssue.OFF_CENTER in issues(SyntheticBoxer.Config(centerX = 0.15f)))
        assertTrue(TrackingIssue.POOR_LIGHTING in issues(SyntheticBoxer.Config(meanLuma = 20f)))
        assertFalse(TrackingIssue.POOR_LIGHTING in issues(SyntheticBoxer.Config(meanLuma = -1f)))
        assertTrue(TrackingIssue.HEAD_OUT_OF_FRAME in issues(SyntheticBoxer.Config(hipY = 0.2f)))
        val lowCam = issues(SyntheticBoxer.Config(hipY = 0.82f))
        assertTrue(TrackingIssue.FEET_OUT_OF_FRAME in lowCam)
        assertTrue(TrackingIssue.LOW_VISIBILITY in issues(SyntheticBoxer.Config(visibility = 0.4f)))
        assertTrue(TrackingIssue.ARMS_OUT_OF_FRAME in issues(SyntheticBoxer.Config(centerX = 0.08f)))
        assertTrue(TrackingIssue.HIGH_LATENCY in issues(SyntheticBoxer.Config(inferenceMs = 150f)))
        val none = Motion.qualityChecker().check(PoseFrame(0, emptyList(), 720, 1280))
        assertEquals(setOf(TrackingIssue.NO_PERSON), none)
    }

    @Test
    fun cameraPitchHeuristics() {
        // camera high & tilted down: legs foreshortened relative to torso
        val b = SyntheticBoxer()
        b.hold(50)
        val f = b.frames.last()
        val hipY = (f.landmarks[PoseIndex.LEFT_HIP].y + f.landmarks[PoseIndex.RIGHT_HIP].y) / 2
        val squash = f.copy(landmarks = f.landmarks.mapIndexed { i, l ->
            if (i >= PoseIndex.LEFT_KNEE) l.copy(y = hipY + (l.y - hipY) * 0.55f) else l
        })
        assertTrue(TrackingIssue.CAMERA_TOO_HIGH in Motion.qualityChecker().check(squash))
        val stretch = f.copy(landmarks = f.landmarks.mapIndexed { i, l ->
            if (i >= PoseIndex.LEFT_KNEE) l.copy(y = hipY + (l.y - hipY) * 1.5f) else l
        })
        assertTrue(TrackingIssue.CAMERA_TOO_LOW in Motion.qualityChecker().check(stretch))
    }
}
