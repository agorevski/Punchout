package com.agorevski.haymaker.audio

import kotlin.math.exp

/**
 * Real-time chiptune sequencer + mixer. All voices are preallocated in [Rig]; [render] allocates nothing.
 *
 * Intensity layers (smoothed over ~0.4 s): harmony pulse (0.2..0.4), arpeggio (0.45..0.65),
 * double-time hats + ghost snares (>0.65 / >0.8), tom fills (>0.4), modern kick/snare layer
 * (fades from 30% to 100%), and a tempo nudge of up to +8%.
 */
internal class ChipMusicPlayer : MusicPlayer {
    private class Rig(val song: Song) {
        val st = song.style
        val lead = ToneVoice(WAVE_PULSE, st.leadDuty, Adsr(0.003f, 0.12f, 0.7f, 0.06f), st.leadVibrato, 5.5f, 0.18f, st.leadScoop)
        val harm = ToneVoice(WAVE_PULSE, st.harmonyDuty, Adsr(0.01f, 0.2f, 0.6f, 0.1f))
        val bass = if (st.bassPulse) ToneVoice(WAVE_PULSE, 0.25f, Adsr(0.002f, 0.06f, 0.85f, 0.04f))
        else ToneVoice(WAVE_TRI, 0.5f, Adsr(0.002f, 0.05f, 0.95f, 0.04f))
        val arp = ToneVoice(WAVE_PULSE, st.arpDuty, Adsr(0.002f, 0.07f, 0.25f, 0.03f))
        val kick = KickVoice()
        val snare = SnareVoice()
        val hat = HatVoice(120f, 41)
        val openHat = HatVoice(18f, 43)
        val tomHi = TomVoice(190f)
        val tomLo = TomVoice(125f)
        val crash = HatVoice(5f, 47)
        var leadRem = 0
        var harmRem = 0
        var bassRem = 0
        var arpRem = 0

        fun reset() {
            lead.reset(); harm.reset(); bass.reset(); arp.reset()
            kick.reset(); snare.reset(); hat.reset(); openHat.reset(); tomHi.reset(); tomLo.reset(); crash.reset()
            leadRem = 0; harmRem = 0; bassRem = 0; arpRem = 0
        }

        fun releaseAll() { lead.off(); harm.off(); bass.off(); arp.off() }
    }

    private var rig: Rig? = null
    private var loop = true
    private var step = 0
    private var countdown = 0f
    private var ended = false
    private var tailSamples = 0
    private var gain = 0f
    private var fadingOut = false
    private var active = false
    private var target = 0.5f
    private var smooth = 0.5f

    private val smoothCoef = 1f - exp(-1f / (0.4f * SAMPLE_RATE))
    private val fadeIn = 1f / (0.008f * SAMPLE_RATE)
    private val fadeOut = 1f / (0.04f * SAMPLE_RATE)

    override var intensity: Float
        get() = target
        set(v) { target = v.coerceIn(0f, 1f) }

    override fun play(track: MusicTrack, loop: Boolean) {
        val r = Rig(Songs.get(track))
        r.reset()
        rig = r
        this.loop = loop
        step = 0
        countdown = 0f
        ended = false
        tailSamples = 0
        gain = 0f
        fadingOut = false
        smooth = target
        active = true
    }

    override fun stop() {
        if (active) fadingOut = true
    }

    private fun ramp(x: Float, lo: Float, hi: Float): Float = ((x - lo) / (hi - lo)).coerceIn(0f, 1f)

    private fun advance(ch: ChannelData, s: Int, v: ToneVoice, rem: Int, transpose: Int = 0): Int {
        var r = rem
        if (r > 0) { r--; if (r == 0) v.off() }
        val n = ch.note[s]
        if (n >= 0) { v.on(n + transpose); r = ch.len[s] }
        return r
    }

    private fun doStep(r: Rig) {
        val song = r.song
        val s = step
        r.leadRem = advance(song.lead, s, r.lead, r.leadRem)
        r.harmRem = advance(song.harmony, s, r.harm, r.harmRem)
        r.bassRem = advance(song.bass, s, r.bass, r.bassRem)
        r.arpRem = advance(song.arp, s, r.arp, r.arpRem)

        var bits = song.drums[s].toInt()
        if (smooth > 0.4f) bits = bits or song.fills[s].toInt()
        if (bits and Drum.KICK != 0) r.kick.trigger(1f)
        if (bits and Drum.SNARE != 0) r.snare.trigger(1f)
        else if (smooth > 0.8f && s % 16 == 14 && song.drums[s].toInt() != 0) r.snare.trigger(0.35f)
        if (bits and Drum.HAT != 0) r.hat.trigger(if (s % 4 == 0) 1f else 0.7f)
        else if (smooth > 0.65f && s % 2 == 1 && bits and Drum.OPEN_HAT == 0) r.hat.trigger(0.45f)
        if (bits and Drum.OPEN_HAT != 0) r.openHat.trigger(0.9f)
        if (bits and Drum.CRASH != 0) r.crash.trigger(0.8f)
        if (bits and Drum.TOM_HI != 0) r.tomHi.trigger()
        if (bits and Drum.TOM_LO != 0) r.tomLo.trigger()

        step++
        if (step >= song.steps) {
            step = 0
            if (!loop) { ended = true; r.releaseAll() }
        }
    }

    override fun render(buffer: ShortArray): Int {
        val r = rig
        if (!active || r == null) { java.util.Arrays.fill(buffer, 0.toShort()); return buffer.size }
        val bpm = r.song.bpm
        for (i in buffer.indices) {
            smooth += (target - smooth) * smoothCoef
            if (!ended) {
                if (countdown <= 0f) {
                    doStep(r)
                    countdown += SAMPLE_RATE * 15f / (bpm * (1f + 0.08f * smooth))
                }
                countdown -= 1f
            } else if (++tailSamples > SAMPLE_RATE * 2) {
                active = false
            }
            if (!active) { buffer[i] = 0; continue }

            if (fadingOut) { gain -= fadeOut; if (gain <= 0f) { gain = 0f; active = false; buffer[i] = 0; continue } }
            else if (gain < 1f) gain = minOf(1f, gain + fadeIn)

            val harmG = ramp(smooth, 0.2f, 0.4f)
            val arpG = ramp(smooth, 0.45f, 0.65f)
            val modern = 0.3f + 0.7f * smooth

            val mix = r.lead.next() * 0.26f +
                r.harm.next() * 0.12f * harmG +
                r.bass.next() * 0.34f +
                r.arp.next() * 0.11f * arpG +
                r.kick.next(modern) * 0.55f +
                r.snare.next(modern) * 0.42f +
                r.hat.next() * 0.16f +
                r.openHat.next() * 0.14f +
                r.tomHi.next() * 0.3f +
                r.tomLo.next() * 0.3f +
                r.crash.next() * 0.16f
            buffer[i] = (softLimit(mix * 0.65f * gain) * 32000f).toInt().toShort()
        }
        return buffer.size
    }
}
