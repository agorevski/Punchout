package com.agorevski.haymaker.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.math.sqrt

class ChipAudioTest {
    private fun renderSeconds(track: MusicTrack, seconds: Float, intensity: Float = 0.5f, loop: Boolean = true): ShortArray {
        val p = ChipAudio.createMusicPlayer()
        p.intensity = intensity
        p.play(track, loop)
        val out = ShortArray((seconds * SAMPLE_RATE).toInt())
        val chunk = ShortArray(1024)
        var off = 0
        while (off < out.size) {
            assertEquals(chunk.size, p.render(chunk))
            System.arraycopy(chunk, 0, out, off, minOf(chunk.size, out.size - off))
            off += chunk.size
        }
        return out
    }

    private fun rms(a: ShortArray): Double = sqrt(a.fold(0.0) { s, v -> s + v.toDouble() * v } / a.size)
    private fun peak(a: ShortArray) = a.maxOf { abs(it.toInt()) }
    private fun maxJump(a: ShortArray, from: Int, to: Int): Int {
        var m = 0
        for (i in maxOf(1, from) until minOf(a.size, to)) m = maxOf(m, abs(a[i] - a[i - 1]))
        return m
    }

    @Test fun allTracksRenderMusicalAudio() {
        for (t in MusicTrack.values()) {
            val pcm = renderSeconds(t, 12f)
            assertTrue("$t silent", rms(pcm) > 1500)
            assertTrue("$t peak", peak(pcm) <= 32767)
            val hot = pcm.count { abs(it.toInt()) >= 30000 }
            assertTrue("$t clips ${hot}", hot < pcm.size / 100)
        }
    }

    @Test fun loopLengthsAreReasonable() {
        for (t in MusicTrack.values()) {
            val s = Songs.get(t)
            val sec = s.steps * 15f / s.bpm
            when (t) {
                MusicTrack.VICTORY, MusicTrack.DEFEAT -> assertTrue("$t $sec", sec in 5f..15f)
                else -> assertTrue("$t $sec", sec in 20f..60f)
            }
            assertTrue("$t lead notes", (0 until s.steps).count { s.lead.note[it] >= 0 } > s.bars * 2)
        }
    }

    @Test fun loopsSeamlessly() {
        for (t in MusicTrack.values()) {
            val s = Songs.get(t)
            val boundary = (s.steps * SAMPLE_RATE * 15f / (s.bpm * 1.04f)).toInt()
            val pcm = renderSeconds(t, boundary * 2f / SAMPLE_RATE + 0.5f)
            val seam = maxJump(pcm, boundary - 400, boundary + 400)
            val elsewhere = maxJump(pcm, SAMPLE_RATE, boundary - 4000)
            assertTrue("$t seam jump $seam vs $elsewhere", seam <= elsewhere * 1.3 + 500 && seam < 20000)
        }
    }

    @Test fun nonLoopingTrackEndsInSilence() {
        val pcm = renderSeconds(MusicTrack.VICTORY, 14f, loop = false)
        assertTrue(rms(pcm.copyOfRange(0, SAMPLE_RATE * 3)) > 1500)
        assertEquals(0, peak(pcm.copyOfRange(pcm.size - SAMPLE_RATE, pcm.size)))
    }

    @Test fun intensityChangesOutputAndAddsLayers() {
        for (t in listOf(MusicTrack.FIGHT_1, MusicTrack.BOSS, MusicTrack.MENU)) {
            val lo = renderSeconds(t, 6f, 0f)
            val hi = renderSeconds(t, 6f, 1f)
            assertFalse("$t identical", lo.contentEquals(hi))
            assertTrue("$t rms ${rms(lo)} vs ${rms(hi)}", rms(hi) > rms(lo) * 1.05)
        }
        // Live change smoothly crosses without exceptions or jumps.
        val p = ChipAudio.createMusicPlayer()
        p.intensity = 0f
        p.play(MusicTrack.FIGHT_2)
        val b = ShortArray(2048)
        repeat(20) { p.render(b) }
        p.intensity = 1f
        repeat(40) { p.render(b); assertTrue(peak(b) <= 32767) }
    }

    @Test fun stopFadesToSilence() {
        val p = ChipAudio.createMusicPlayer()
        p.play(MusicTrack.MENU)
        val b = ShortArray(4096)
        repeat(5) { p.render(b) }
        p.stop()
        p.render(b)
        p.render(b)
        assertEquals(0, peak(b))
    }

    @Test fun renderingIsFastAndAllocationFree() {
        val p = ChipAudio.createMusicPlayer()
        p.intensity = 1f
        MusicTrack.values().forEach { Songs.get(it) }
        p.play(MusicTrack.BOSS)
        val b = ShortArray(2048)
        repeat(300) { p.render(b) }
        val tmx = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val tid = Thread.currentThread().id
        val before = tmx.getThreadAllocatedBytes(tid)
        val t0 = System.nanoTime()
        val chunks = (SAMPLE_RATE * 20) / b.size
        repeat(chunks) { p.render(b) }
        val sec = (System.nanoTime() - t0) / 1e9
        val alloc = tmx.getThreadAllocatedBytes(tid) - before
        val realtime = chunks * b.size.toDouble() / SAMPLE_RATE
        println("render ${"%.3f".format(sec / realtime * 100)}% of real time, allocated $alloc bytes")
        assertTrue("too slow: ${sec / realtime}", sec < realtime * 0.10)
        assertTrue("allocations: $alloc", alloc < 8192)
    }

    @Test fun musicIsDeterministic() {
        for (t in listOf(MusicTrack.FIGHT_3, MusicTrack.INTRO)) {
            assertArrayEquals(renderSeconds(t, 3f), renderSeconds(t, 3f))
        }
    }

    @Test fun sfxAreValidDistinctAndDeterministic() {
        val bank = ChipAudio.sfxBank()
        val fresh = ProceduralSfxBank()
        val long = setOf(Sfx.CROWD_CHEER, Sfx.CROWD_OOH, Sfx.CROWD_ROAR, Sfx.KO_FANFARE)
        for (s in Sfx.values()) {
            val a = bank.get(s)
            assertTrue("$s empty", a.size > 100)
            assertTrue("$s silent", peak(a) > 3000)
            assertTrue("$s peak", peak(a) <= 32767)
            if (s !in long) assertTrue("$s too long ${a.size}", a.size < 3 * SAMPLE_RATE)
            assertTrue("$s too long", a.size <= 3 * SAMPLE_RATE + SAMPLE_RATE / 10)
            assertTrue("$s cached", a === bank.get(s))
            assertArrayEquals("$s deterministic", a, fresh.get(s))
        }
        val all = Sfx.values()
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = bank.get(all[i]); val b = bank.get(all[j])
            val n = minOf(a.size, b.size)
            var same = 0
            for (k in 0 until n) if (a[k] == b[k]) same++
            assertTrue("${all[i]} ~ ${all[j]}", a.size != b.size || same < n * 0.9)
        }
        assertTrue("heavy longer than light", bank.get(Sfx.PUNCH_HEAVY).size > bank.get(Sfx.PUNCH_LIGHT).size)
        assertTrue("bell end has more energy late", rms(bank.get(Sfx.BELL_END)) > rms(bank.get(Sfx.BELL_START)) * 0.9)
    }
}
