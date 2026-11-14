package com.agorevski.haymaker.tracking

import com.agorevski.haymaker.motion.Landmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseMathTest {
    @Test fun mirrorFlipsX() {
        assertEquals(0.75f, PoseMath.mirrorX(0.25f), 1e-6f)
    }

    @Test fun angleUsesAspectCorrection() {
        val a = Landmark(0.5f, 0.0f, 0f); val b = Landmark(0.5f, 0.5f, 0f); val c = Landmark(1.0f, 0.5f, 0f)
        assertEquals(90f, PoseMath.angle(a, b, c, aspect = 0.75f), 1e-3f)
        val straight = PoseMath.angle(Landmark(0f, 0.5f, 0f), b, c)
        assertEquals(180f, straight, 1e-3f)
        assertTrue(PoseMath.angle(b, b, c).isNaN())
    }

    @Test fun meanLumaHonorsRowStride() {
        val w = 4; val h = 2; val stride = 20 // 4 px * 4 bytes + 4 padding
        val bytes = ByteArray(stride * h)
        for (y in 0 until h) for (x in 0 until w) {
            val o = y * stride + x * 4
            bytes[o] = 200.toByte(); bytes[o + 1] = 200.toByte(); bytes[o + 2] = 200.toByte(); bytes[o + 3] = -1
        }
        for (y in 0 until h) for (p in 16 until 20) bytes[y * stride + p] = 0 // padding must be skipped
        assertEquals(199f, PoseMath.meanLumaRgba(w, h, stride, step = 1) { bytes[it] }, 1.5f)
    }

    @Test fun rateCounterMeasuresFps() {
        val rc = RateCounter()
        var t = 0L
        repeat(40) { rc.tick(t); t += 33_333_333L }
        assertEquals(30f, rc.rate(t - 33_333_333L), 0.5f)
    }
}
