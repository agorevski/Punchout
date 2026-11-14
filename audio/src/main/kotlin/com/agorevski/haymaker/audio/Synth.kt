package com.agorevski.haymaker.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/* Low-level synth building blocks. Everything here is allocation-free once constructed. */

internal const val TWO_PI = 6.2831855f

internal fun midiFreq(m: Int): Float = (440.0 * 2.0.pow((m - 69) / 12.0)).toFloat()

/** Transparent below 0.5, then a smooth knee that asymptotically approaches 1.0. */
internal fun softLimit(x: Float): Float {
    val a = abs(x)
    if (a < 0.5f) return x
    val u = (a - 0.5f) * 2f
    val y = 0.5f + 0.5f * u / (1f + u)
    return if (x < 0f) -y else y
}

/** Deterministic xorshift white noise in [-1, 1). */
internal class Noise(seed: Int) {
    private var s = if (seed == 0) 0x9E3779B9.toInt() else seed
    fun reset(seed: Int) { s = if (seed == 0) 0x9E3779B9.toInt() else seed }
    fun white(): Float {
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        return s * 4.656613e-10f
    }
}

/** NES-style 15-bit LFSR noise; [short] selects the metallic 93-step mode. */
internal class Lfsr(private val short: Boolean) {
    private var reg = 1
    private var acc = 0f
    private var out = 1f
    fun reset() { reg = 1; acc = 0f; out = 1f }
    fun next(clockHz: Float): Float {
        acc += clockHz / SAMPLE_RATE
        while (acc >= 1f) {
            acc -= 1f
            val fb = (reg xor (reg shr (if (short) 6 else 1))) and 1
            reg = (reg shr 1) or (fb shl 14)
            out = if (reg and 1 == 0) 1f else -1f
        }
        return out
    }
}

internal class OnePole {
    private var y = 0f
    private var a = 1f
    fun reset() { y = 0f }
    fun setCutoff(fc: Float) { a = 1f - exp(-TWO_PI * fc / SAMPLE_RATE) }
    fun lp(x: Float): Float { y += a * (x - y); return y }
    fun hp(x: Float): Float = x - lp(x)
}

/** Attack (linear) / decay (exponential to sustain) / release (exponential). */
internal class Adsr(attackS: Float, decayS: Float, private val sustain: Float, releaseS: Float) {
    private val atkInc = 1f / (maxOf(attackS, 0.0005f) * SAMPLE_RATE)
    private val decCoef = exp(-3f / (maxOf(decayS, 0.001f) * SAMPLE_RATE))
    private val relCoef = exp(-5f / (maxOf(releaseS, 0.001f) * SAMPLE_RATE))
    private var state = IDLE
    var level = 0f
        private set
    val idle: Boolean get() = state == IDLE

    fun reset() { state = IDLE; level = 0f }
    fun gateOn() { state = ATTACK }
    fun gateOff() { if (state != IDLE) state = RELEASE }

    fun next(): Float {
        when (state) {
            ATTACK -> { level += atkInc; if (level >= 1f) { level = 1f; state = DECAY } }
            DECAY -> level = sustain + (level - sustain) * decCoef
            RELEASE -> { level *= relCoef; if (level < 0.0005f) { level = 0f; state = IDLE } }
        }
        return level
    }

    private companion object { const val IDLE = 0; const val ATTACK = 1; const val DECAY = 2; const val RELEASE = 4 }
}

internal const val WAVE_PULSE = 0
internal const val WAVE_TRI = 1
internal const val WAVE_SAW = 2

/** Monophonic band-limited oscillator voice with ADSR, scoop-bend and delayed vibrato. */
internal class ToneVoice(
    private val wave: Int,
    private val duty: Float,
    private val env: Adsr,
    private val vibDepth: Float = 0f,
    private val vibRate: Float = 5.5f,
    private val vibDelay: Float = 0.15f,
    private val scoopSemis: Float = 0f,
) {
    private var phase = 0f
    private var baseFreq = 440f
    private var dt = 440f / SAMPLE_RATE
    private var ctrl = 0
    private var vibT = 0f
    private var bend = 0f

    fun reset() { phase = 0f; ctrl = 0; vibT = 0f; bend = 0f; env.reset() }

    fun on(midi: Int) {
        baseFreq = midiFreq(midi)
        bend = scoopSemis
        vibT = 0f
        ctrl = 0
        dt = freqAt(bend) / SAMPLE_RATE
        env.gateOn()
    }

    fun off() = env.gateOff()

    private fun freqAt(semis: Float): Float = if (semis == 0f) baseFreq else baseFreq * 2f.pow(semis / 12f)

    fun next(): Float {
        if (env.idle) return 0f
        if (++ctrl >= 32) {
            ctrl = 0
            vibT += 32f / SAMPLE_RATE
            bend *= 0.97f
            var semis = bend
            if (vibDepth > 0f && vibT > vibDelay) semis += vibDepth * sin(TWO_PI * vibRate * (vibT - vibDelay))
            dt = freqAt(semis) / SAMPLE_RATE
        }
        phase += dt
        if (phase >= 1f) phase -= 1f
        val v = when (wave) {
            WAVE_PULSE -> {
                var o = if (phase < duty) 1f else -1f
                o += polyBlep(phase, dt)
                var q = phase - duty
                if (q < 0f) q += 1f
                o -= polyBlep(q, dt)
                o
            }
            WAVE_TRI -> {
                val t = 4f * abs(phase - 0.5f) - 1f
                Math.round(t * 7.5f) / 7.5f
            }
            else -> 2f * phase - 1f - polyBlep(phase, dt)
        }
        return v * env.next()
    }

    private fun polyBlep(t: Float, dt: Float): Float {
        if (t < dt) { val x = t / dt; return x + x - x * x - 1f }
        if (t > 1f - dt) { val x = (t - 1f) / dt; return x * x + x + x + 1f }
        return 0f
    }
}

/* ---- Drum voices (chip + modern layer) ---- */

internal class KickVoice {
    private var t = 0
    private var active = false
    private var amp = 0f
    private var fenv = 0f
    private var phaseA = 0f
    private var phaseSub = 0f
    private val rng = Noise(11)
    fun reset() { active = false }
    fun trigger(vel: Float) { active = true; t = 0; amp = vel; fenv = 1f; phaseA = 0f; phaseSub = 0f }

    /** [modern] 0..1 fades in the pitch-drop sine, sub and click over the plain chip thump. */
    fun next(modern: Float): Float {
        if (!active) return 0f
        val sec = t.toFloat() / SAMPLE_RATE
        fenv *= 0.9985f
        val f = 46f + 140f * fenv
        phaseA += f / SAMPLE_RATE
        if (phaseA >= 1f) phaseA -= 1f
        phaseSub += 52f / SAMPLE_RATE
        if (phaseSub >= 1f) phaseSub -= 1f
        val chip = (4f * abs(phaseA - 0.5f) - 1f) * exp(-sec * 22f)
        val body = sin(TWO_PI * phaseA) * exp(-sec * 16f)
        val sub = sin(TWO_PI * phaseSub) * exp(-sec * 9f)
        val click = if (t < 90) rng.white() * (1f - t / 90f) else 0f
        t++
        if (sec > 0.5f) active = false
        return amp * (chip * (0.55f - 0.25f * modern) + modern * (body * 0.7f + sub * 0.55f + click * 0.35f))
    }
}

internal class SnareVoice {
    private var t = 0
    private var active = false
    private var amp = 0f
    private var phase = 0f
    private val lfsr = Lfsr(false)
    private val rng = Noise(23)
    private val hp = OnePole().also { it.setCutoff(1800f) }
    fun reset() { active = false; lfsr.reset(); hp.reset() }
    fun trigger(vel: Float) { active = true; t = 0; amp = vel; phase = 0f }

    fun next(modern: Float): Float {
        if (!active) return 0f
        val sec = t.toFloat() / SAMPLE_RATE
        val chipN = lfsr.next(9000f) * exp(-sec * 24f)
        val whiteN = hp.hp(rng.white()) * exp(-sec * (14f - 6f * modern))
        phase += (170f + 90f * exp(-sec * 40f)) / SAMPLE_RATE
        if (phase >= 1f) phase -= 1f
        val tone = sin(TWO_PI * phase) * exp(-sec * 30f)
        t++
        if (sec > 0.4f) active = false
        return amp * (chipN * (0.55f - 0.3f * modern) + whiteN * (0.35f + 0.5f * modern) + tone * (0.35f + 0.25f * modern))
    }
}

internal class HatVoice(private val decay: Float, seed: Int) {
    private var t = 0
    private var active = false
    private var amp = 0f
    private val lfsr = Lfsr(true)
    private val rng = Noise(seed)
    private val hp = OnePole().also { it.setCutoff(5500f) }
    fun reset() { active = false; lfsr.reset(); hp.reset() }
    fun trigger(vel: Float) { active = true; t = 0; amp = vel }
    fun next(): Float {
        if (!active) return 0f
        val sec = t.toFloat() / SAMPLE_RATE
        val n = hp.hp(lfsr.next(16000f) * 0.5f + rng.white() * 0.5f) * exp(-sec * decay)
        t++
        if (sec > 0.9f) active = false
        return amp * n
    }
}

internal class TomVoice(private val f0: Float) {
    private var t = 0
    private var active = false
    private var phase = 0f
    fun reset() { active = false }
    fun trigger() { active = true; t = 0; phase = 0f }
    fun next(): Float {
        if (!active) return 0f
        val sec = t.toFloat() / SAMPLE_RATE
        phase += f0 * (0.6f + 0.4f * exp(-sec * 18f)) / SAMPLE_RATE
        if (phase >= 1f) phase -= 1f
        t++
        if (sec > 0.5f) active = false
        return sin(TWO_PI * phase) * exp(-sec * 9f)
    }
}
