package com.agorevski.haymaker.audio

import java.util.EnumMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/** Offline float canvas used to layer procedural sound components into one effect. */
internal class Canvas(seconds: Float, seed: Int) {
    val n = (seconds * SAMPLE_RATE).toInt()
    val buf = FloatArray(n)
    private val rng = Noise(seed)

    private fun idx(t: Float) = (t * SAMPLE_RATE).toInt()

    /** Filtered white-noise burst. Cutoffs sweep exponentially; env is exp decay (tau) or a hann swell. */
    fun noise(
        start: Float, dur: Float, gain: Float, tau: Float,
        lp0: Float = 20000f, lp1: Float = lp0, hp0: Float = 0f, hp1: Float = hp0,
        hann: Boolean = false, attack: Float = 0.001f,
    ) {
        val s0 = idx(start)
        val len = (dur * SAMPLE_RATE).toInt()
        var lp = 0f
        var hpS = 0f
        val lnLp = ln(lp1 / lp0)
        val lnHp = if (hp0 > 0f) ln(hp1 / hp0) else 0f
        for (k in 0 until len) {
            val i = s0 + k
            if (i >= n) break
            val frac = k.toFloat() / len
            val t = k.toFloat() / SAMPLE_RATE
            val fc = lp0 * exp(lnLp * frac)
            val a = 1f - exp(-TWO_PI * fc / SAMPLE_RATE)
            var x = rng.white()
            lp += a * (x - lp)
            x = lp
            if (hp0 > 0f) {
                val fh = hp0 * exp(lnHp * frac)
                val ah = 1f - exp(-TWO_PI * fh / SAMPLE_RATE)
                hpS += ah * (x - hpS)
                x -= hpS
            }
            val env = if (hann) { val w = sin(PI.toFloat() * frac); w * w } else exp(-t / tau) * minOf(1f, t / attack)
            buf[i] += x * env * gain
        }
    }

    /** Oscillator with exponential pitch glide f0->f1 over [dur]; wave: 0 sine, 1 tri, 2 pulse(duty), 3 saw. */
    fun tone(
        start: Float, dur: Float, f0: Float, f1: Float, gain: Float, tau: Float,
        wave: Int = 0, duty: Float = 0.5f, vibHz: Float = 0f, vibSemis: Float = 0f, attack: Float = 0.002f,
    ) {
        val s0 = idx(start)
        val len = (dur * SAMPLE_RATE).toInt()
        val lnR = ln(f1 / f0)
        var ph = 0f
        for (k in 0 until len) {
            val i = s0 + k
            if (i >= n) break
            val t = k.toFloat() / SAMPLE_RATE
            var f = f0 * exp(lnR * k / len)
            if (vibSemis != 0f) f *= exp(0.057762f * vibSemis * sin(TWO_PI * vibHz * t))
            ph += f / SAMPLE_RATE
            if (ph >= 1f) ph -= 1f
            val o = when (wave) {
                0 -> sin(TWO_PI * ph)
                1 -> 4f * abs(ph - 0.5f) - 1f
                2 -> if (ph < duty) 1f else -1f
                else -> 2f * ph - 1f
            }
            val rel = minOf(1f, (len - k) / (0.006f * SAMPLE_RATE))
            buf[i] += o * exp(-t / tau) * minOf(1f, t / attack) * rel * gain
        }
    }

    fun click(start: Float, gain: Float, bright: Boolean = true) {
        noise(start, 0.004f, gain, 0.0012f, lp0 = if (bright) 16000f else 1800f, hp0 = if (bright) 2500f else 0f, attack = 0.0002f)
        tone(start, 0.01f, if (bright) 3200f else 700f, 400f, gain * 0.6f, 0.003f, attack = 0.0002f)
    }

    /** Inharmonic metallic bell: detuned partial stack with higher partials decaying faster. */
    fun bell(start: Float, base: Float, gain: Float, decay: Float) {
        val ratios = floatArrayOf(0.5f, 1f, 1.004f, 1.19f, 1.56f, 2f, 2.74f, 3.37f, 4.45f, 5.4f)
        val amps = floatArrayOf(0.5f, 1f, 0.7f, 0.6f, 0.5f, 0.45f, 0.35f, 0.25f, 0.18f, 0.12f)
        val dec = floatArrayOf(1.4f, 1f, 1.1f, 0.8f, 0.7f, 0.6f, 0.45f, 0.35f, 0.25f, 0.18f)
        for (p in ratios.indices) {
            tone(start, decay * 4f, base * ratios[p], base * ratios[p], gain * amps[p] * 0.3f, decay * dec[p], attack = 0.0006f)
        }
        click(start, gain * 0.8f)
    }

    /** Crowd-like swell: noise through two moving formant band-pass filters with flutter and claps. */
    fun crowd(
        dur: Float, gain: Float, f1a: Float, f1b: Float, f2a: Float, f2b: Float,
        swell: Float, hold: Float, tau: Float, flutter: Float, claps: Int,
    ) {
        val len = (dur * SAMPLE_RATE).toInt().coerceAtMost(n)
        var low1 = 0f; var band1 = 0f
        var low2 = 0f; var band2 = 0f
        var fl = 0f
        val q = 0.35f
        for (k in 0 until len) {
            val frac = k.toFloat() / len
            val t = k.toFloat() / SAMPLE_RATE
            val x = rng.white()
            fl += 0.0015f * (rng.white() - fl)
            val fc1 = f1a + (f1b - f1a) * frac
            val fc2 = f2a + (f2b - f2a) * frac
            val c1 = 2f * sin(PI.toFloat() * fc1 / SAMPLE_RATE)
            val c2 = 2f * sin(PI.toFloat() * fc2 / SAMPLE_RATE)
            low1 += c1 * band1; val hi1 = x - low1 - q * band1; band1 += c1 * hi1
            low2 += c2 * band2; val hi2 = x - low2 - q * band2; band2 += c2 * hi2
            val env = minOf(1f, t / swell) * exp(-maxOf(0f, t - hold) / tau)
            val mod = 1f + flutter * fl * 25f
            buf[k] += (band1 * 0.8f + band2 * 0.6f) * env * mod * gain * 0.2f
        }
        for (c in 0 until claps) {
            val at = (rng.white() * 0.5f + 0.5f) * (dur * 0.85f)
            val w = minOf(1f, (at / swell)) * exp(-maxOf(0f, at - hold) / tau)
            noise(at, 0.03f, gain * 0.35f * w, 0.007f, lp0 = 9000f, hp0 = 1500f, attack = 0.0005f)
        }
    }

    /** Peak-normalise to [peak], optional saturation, short fade-out; returns 16-bit PCM. */
    fun finish(peak: Float, drive: Float = 1f): ShortArray {
        var m = 0f
        for (v in buf) m = maxOf(m, abs(v))
        val g = if (m > 0f) peak / m else 0f
        val fade = (0.004f * SAMPLE_RATE).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            var v = buf[i] * g
            if (drive > 1f) v = softLimit(v * drive)
            if (i >= n - fade) v *= (n - i).toFloat() / fade
            out[i] = (softLimit(v) * 32000f).toInt().toShort()
        }
        return out
    }
}

internal class ProceduralSfxBank : SfxBank {
    private val cache = EnumMap<Sfx, ShortArray>(Sfx::class.java)

    @Synchronized
    override fun get(sfx: Sfx): ShortArray = cache.getOrPut(sfx) { render(sfx) }

    private fun midi(m: Int) = midiFreq(m)

    private fun arpeggio(c: Canvas, notes: IntArray, spacing: Float, noteDur: Float, gain: Float, wave: Int = 2, duty: Float = 0.25f) {
        for ((i, m) in notes.withIndex()) {
            c.tone(i * spacing, noteDur, midi(m), midi(m), gain, noteDur * 0.6f, wave, duty)
        }
    }

    private fun render(s: Sfx): ShortArray = when (s) {
        Sfx.PUNCH_LIGHT -> Canvas(0.22f, 101).run {
            noise(0f, 0.09f, 0.8f, 0.022f, 6500f, 1800f)
            tone(0f, 0.14f, 230f, 95f, 0.9f, 0.05f)
            click(0f, 0.55f)
            finish(0.85f)
        }
        Sfx.PUNCH_MEDIUM -> Canvas(0.32f, 102).run {
            noise(0f, 0.14f, 0.85f, 0.04f, 5200f, 900f)
            tone(0f, 0.2f, 165f, 58f, 1f, 0.08f)
            tone(0f, 0.12f, 82f, 50f, 0.5f, 0.06f, wave = 1)
            click(0f, 0.6f)
            finish(0.92f)
        }
        Sfx.PUNCH_HEAVY -> Canvas(0.6f, 103).run {
            noise(0f, 0.3f, 0.9f, 0.09f, 4200f, 450f)
            tone(0f, 0.4f, 125f, 38f, 1f, 0.16f)
            tone(0f, 0.5f, 55f, 40f, 0.7f, 0.25f)
            noise(0.005f, 0.05f, 0.4f, 0.02f, 1500f, 300f)
            click(0f, 0.7f)
            finish(0.97f, drive = 1.6f)
        }
        Sfx.PUNCH_COUNTER -> Canvas(0.8f, 104).run {
            noise(0f, 0.28f, 0.9f, 0.08f, 5000f, 500f)
            tone(0f, 0.35f, 140f, 42f, 1f, 0.14f)
            noise(0f, 0.06f, 0.9f, 0.014f, 16000f, 12000f, hp0 = 3500f)
            click(0f, 0.9f)
            for ((i, f) in floatArrayOf(2093f, 2637f, 3136f, 4186f).withIndex()) {
                tone(0.06f + i * 0.04f, 0.2f, f, f * 1.01f, 0.28f, 0.07f, wave = 0)
            }
            finish(0.97f, drive = 1.4f)
        }
        Sfx.BLOCK -> Canvas(0.22f, 105).run {
            noise(0f, 0.08f, 0.8f, 0.035f, 900f, 450f)
            tone(0f, 0.15f, 105f, 62f, 1f, 0.06f)
            click(0f, 0.5f, bright = false)
            finish(0.8f)
        }
        Sfx.WHIFF -> Canvas(0.36f, 106).run {
            noise(0f, 0.34f, 1f, 1f, 500f, 5500f, 350f, 1400f, hann = true)
            finish(0.6f)
        }
        Sfx.DODGE -> Canvas(0.3f, 107).run {
            noise(0f, 0.26f, 1f, 1f, 4800f, 900f, 500f, 250f, hann = true)
            tone(0.02f, 0.2f, 700f, 350f, 0.08f, 0.1f, wave = 1)
            finish(0.55f)
        }
        Sfx.PLAYER_HIT -> Canvas(0.4f, 108).run {
            noise(0f, 0.16f, 0.8f, 0.05f, 3200f, 700f)
            tone(0f, 0.2f, 150f, 55f, 1f, 0.08f)
            tone(0.01f, 0.25f, 440f, 170f, 0.3f, 0.09f, wave = 2, duty = 0.25f)
            click(0f, 0.6f)
            finish(0.92f, drive = 1.3f)
        }
        Sfx.PLAYER_HIT_HEAVY -> Canvas(0.8f, 109).run {
            noise(0f, 0.35f, 0.9f, 0.11f, 3000f, 300f)
            tone(0f, 0.5f, 110f, 30f, 1f, 0.2f)
            tone(0f, 0.6f, 48f, 34f, 0.8f, 0.3f)
            tone(0.01f, 0.4f, 520f, 120f, 0.35f, 0.14f, wave = 2, duty = 0.125f)
            tone(0.01f, 0.4f, 523f, 118f, 0.2f, 0.14f, wave = 3)
            click(0f, 0.8f)
            finish(0.98f, drive = 1.8f)
        }
        Sfx.KNOCKDOWN -> Canvas(1.7f, 110).run {
            noise(0f, 0.8f, 1f, 0.28f, 2600f, 140f)
            tone(0f, 0.9f, 95f, 26f, 1f, 0.35f)
            tone(0f, 1f, 46f, 30f, 0.8f, 0.5f)
            click(0f, 0.8f)
            tone(0.12f, 1.2f, 620f, 110f, 0.3f, 0.6f, wave = 2, duty = 0.25f, vibHz = 7f, vibSemis = 0.5f)
            noise(0.4f, 0.4f, 0.55f, 0.12f, 1600f, 200f)
            tone(0.4f, 0.4f, 80f, 32f, 0.7f, 0.15f)
            finish(0.98f, drive = 1.3f)
        }
        Sfx.BELL_START -> Canvas(2.0f, 111).run { bell(0f, 1240f, 1f, 0.55f); finish(0.85f) }
        Sfx.BELL_END -> Canvas(2.6f, 112).run {
            bell(0f, 1240f, 1f, 0.5f); bell(0.5f, 1240f, 1f, 0.5f); bell(1f, 1240f, 1f, 0.6f)
            finish(0.85f)
        }
        Sfx.COUNT_TICK -> Canvas(0.09f, 113).run {
            tone(0f, 0.06f, 1050f, 980f, 0.8f, 0.018f, wave = 2, duty = 0.5f)
            click(0f, 0.4f)
            finish(0.6f)
        }
        Sfx.CROWD_CHEER -> Canvas(2.2f, 114).run {
            crowd(2.2f, 1f, 650f, 950f, 1700f, 2300f, 0.35f, 0.7f, 0.5f, 1f, 70)
            finish(0.75f)
        }
        Sfx.CROWD_OOH -> Canvas(1.3f, 115).run {
            crowd(1.3f, 1f, 420f, 300f, 900f, 650f, 0.25f, 0.4f, 0.3f, 0.5f, 0)
            finish(0.7f)
        }
        Sfx.CROWD_ROAR -> Canvas(3.0f, 116).run {
            crowd(3.0f, 1f, 480f, 780f, 1300f, 2100f, 0.5f, 1.8f, 0.5f, 1.4f, 130)
            noise(0f, 3f, 0.25f, 1f, 1500f, 3500f, hann = true)
            finish(0.85f)
        }
        Sfx.COMBO_2 -> Canvas(0.25f, 117).run { arpeggio(this, intArrayOf(79, 86), 0.06f, 0.12f, 0.8f); finish(0.7f) }
        Sfx.COMBO_3 -> Canvas(0.35f, 118).run { arpeggio(this, intArrayOf(76, 83, 88), 0.06f, 0.14f, 0.8f); finish(0.75f) }
        Sfx.COMBO_BIG -> Canvas(0.8f, 119).run {
            arpeggio(this, intArrayOf(72, 76, 79, 84, 88, 91, 96), 0.055f, 0.2f, 0.7f)
            arpeggio(this, intArrayOf(60, 64, 67, 72, 76, 79, 84), 0.055f, 0.2f, 0.3f, wave = 1)
            tone(0f, 0.3f, 130f, 50f, 0.6f, 0.12f)
            noise(0.38f, 0.4f, 0.3f, 0.12f, 14000f, 9000f, hp0 = 4000f)
            finish(0.9f)
        }
        Sfx.MENU_MOVE -> Canvas(0.07f, 120).run { tone(0f, 0.05f, 880f, 880f, 0.8f, 0.03f, 2, 0.125f); finish(0.45f) }
        Sfx.MENU_SELECT -> Canvas(0.2f, 121).run {
            tone(0f, 0.07f, 660f, 660f, 0.8f, 0.05f, 2, 0.25f)
            tone(0.07f, 0.12f, 990f, 990f, 0.8f, 0.07f, 2, 0.25f)
            finish(0.55f)
        }
        Sfx.MENU_BACK -> Canvas(0.2f, 122).run {
            tone(0f, 0.07f, 660f, 660f, 0.8f, 0.05f, 2, 0.5f)
            tone(0.07f, 0.12f, 440f, 440f, 0.8f, 0.07f, 2, 0.5f)
            finish(0.5f)
        }
        Sfx.TELEGRAPH -> Canvas(0.3f, 123).run {
            for (k in 0..1) {
                tone(k * 0.12f, 0.1f, 1760f, 1760f, 0.8f, 0.05f)
                tone(k * 0.12f, 0.1f, 3520f, 3520f, 0.25f, 0.03f)
                tone(k * 0.12f, 0.1f, 2637f, 2637f, 0.12f, 0.03f, wave = 1)
            }
            finish(0.6f)
        }
        Sfx.STAR_EARNED -> Canvas(0.9f, 124).run {
            for ((i, m) in intArrayOf(88, 91, 95, 100).withIndex()) {
                tone(i * 0.08f, 0.5f, midi(m), midi(m), 0.6f, 0.2f)
                tone(i * 0.08f, 0.5f, midi(m + 12), midi(m + 12), 0.15f, 0.12f)
            }
            bell(0.3f, 2400f, 0.2f, 0.25f)
            finish(0.7f)
        }
        Sfx.UNLOCK -> Canvas(1.1f, 125).run {
            arpeggio(this, intArrayOf(72, 76, 79, 84), 0.09f, 0.15f, 0.7f)
            for (m in intArrayOf(72, 76, 79, 84)) tone(0.38f, 0.6f, midi(m), midi(m), 0.3f, 0.3f, 2, 0.25f)
            tone(0.38f, 0.5f, midi(48), midi(48), 0.5f, 0.3f, 1)
            finish(0.8f)
        }
        Sfx.PAUSE -> Canvas(0.25f, 126).run {
            tone(0f, 0.09f, 523f, 523f, 0.9f, 0.06f, 1)
            tone(0.09f, 0.14f, 392f, 392f, 0.9f, 0.09f, 1)
            finish(0.5f)
        }
        Sfx.TRACKING_LOST -> Canvas(0.75f, 127).run {
            tone(0f, 0.7f, 880f, 200f, 0.9f, 0.5f, 2, 0.5f, vibHz = 13f, vibSemis = 2.5f)
            finish(0.6f)
        }
        Sfx.TRACKING_OK -> Canvas(0.35f, 128).run {
            tone(0f, 0.12f, 660f, 660f, 0.8f, 0.08f)
            tone(0.1f, 0.22f, 1320f, 1320f, 0.8f, 0.12f)
            tone(0.1f, 0.22f, 1980f, 1980f, 0.2f, 0.08f)
            finish(0.55f)
        }
        Sfx.KO_FANFARE -> Canvas(2.9f, 129).run {
            tone(0f, 0.9f, 90f, 28f, 1f, 0.3f)
            noise(0f, 0.9f, 0.9f, 0.3f, 3500f, 200f)
            noise(0f, 2.4f, 0.4f, 0.7f, 14000f, 9000f, hp0 = 3500f)
            for ((i, m) in intArrayOf(67, 72, 76).withIndex()) {
                tone(0.45f + i * 0.15f, 0.2f, midi(m), midi(m), 0.5f, 0.12f, 3)
                tone(0.45f + i * 0.15f, 0.2f, midi(m), midi(m + 0), 0.4f, 0.12f, 2, 0.25f)
            }
            for (m in intArrayOf(60, 64, 67, 72)) {
                tone(0.95f, 1.8f, midi(m), midi(m), 0.4f, 0.9f, 3, vibHz = 5.5f, vibSemis = 0.2f, attack = 0.01f)
                tone(0.95f, 1.8f, midi(m + 12), midi(m + 12), 0.2f, 0.7f, 2, 0.25f, attack = 0.01f)
            }
            finish(0.92f)
        }
    }
}
