package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.engine.Geometry
import com.agorevski.haymaker.motion.engine.OneEuroFilter
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GeometryTest {
    @Test
    fun angles() {
        assertEquals(90f, Geometry.angleDeg2(1f, 0f, 0f, 0f, 0f, 1f), 1e-3f)
        assertEquals(180f, Geometry.angleDeg2(-1f, 0f, 0f, 0f, 1f, 0f), 1e-3f)
        assertEquals(45f, Geometry.angleDeg(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 1f), 1e-3f)
        assertEquals(180f, Geometry.angleDeg(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f), 1e-3f) // degenerate
    }

    @Test
    fun foreshortening() {
        assertEquals(0.6f, Geometry.foreshortenDepth(1f, 0.8f), 1e-4f)
        assertEquals(0f, Geometry.foreshortenDepth(1f, 1.2f), 0f)
    }

    @Test
    fun distances() {
        assertEquals(5f, Geometry.dist2(0f, 0f, 3f, 4f), 1e-5f)
        assertEquals(3f, Geometry.dist3(0f, 0f, 0f, 1f, 2f, 2f), 1e-5f)
    }

    @Test
    fun oneEuroSmoothsJitterButFollowsFastMotion() {
        val f = OneEuroFilter(2f, 10f, 4f)
        val rnd = java.util.Random(1)
        var t = 0L
        var inSq = 0.0; var outSq = 0.0
        repeat(300) {
            t += 33_333_333
            val n = rnd.nextGaussian() * 0.01
            val v = f.filter(0.5f + n.toFloat(), t)
            if (it > 10) { inSq += n * n; outSq += (v - 0.5) * (v - 0.5) }
        }
        assertTrue("jitter reduced: in=$inSq out=$outSq", outSq < inSq * 0.5)
        // step-like fast motion: should get within 20% of a 0.3 jump in 3 frames
        var v = 0f
        repeat(3) { t += 33_333_333; v = f.filter(0.8f, t) }
        assertTrue("fast follow: $v", v > 0.74f)
    }

    @Test
    fun ikRespectsBoneLengths() {
        val a = SyntheticBoxer.V3(0f, 0f, 0f)
        val c = SyntheticBoxer.V3(1f, 0.5f, -0.4f)
        val e = SyntheticBoxer.ik(a, c, 0.85f, 0.8f, SyntheticBoxer.V3(0f, 1f, 0f))
        assertEquals(0.85f, (e - a).len(), 1e-3f)
        assertEquals(0.8f, (c - e).len(), 1e-3f)
        assertTrue(e.y > 0f) // bends toward pole
    }
}
