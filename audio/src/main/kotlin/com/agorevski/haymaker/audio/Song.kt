package com.agorevski.haymaker.audio

/**
 * Pattern-based song format. A song is a grid of 16th-note steps (16 per bar) with one pre-parsed
 * [ChannelData] per melodic channel plus a drum bitmask per step. See audio/README.md.
 */
class ChannelData(val steps: Int) {
    /** MIDI note triggered on this step, or -1 for none. */
    val note = IntArray(steps) { -1 }
    /** Length in steps of the note triggered on this step. */
    val len = IntArray(steps)
}

/** Voice character for a song. */
class SongStyle(
    val leadDuty: Float = 0.5f,
    val harmonyDuty: Float = 0.125f,
    val arpDuty: Float = 0.125f,
    val leadVibrato: Float = 0.25f,
    val bassPulse: Boolean = false,
    val leadScoop: Float = 0f,
)

class Song(
    val name: String,
    val bpm: Float,
    val bars: Int,
    val lead: ChannelData,
    val harmony: ChannelData,
    val bass: ChannelData,
    val arp: ChannelData,
    /** Per-step drum bitmask, see [Drum]. */
    val drums: ByteArray,
    /** Extra drum bits (tom/snare fills) mixed in when intensity is high. */
    val fills: ByteArray,
    val style: SongStyle,
) {
    val steps: Int get() = bars * STEPS_PER_BAR

    companion object { const val STEPS_PER_BAR = 16 }
}

object Drum {
    const val KICK = 1
    const val SNARE = 2
    const val HAT = 4
    const val OPEN_HAT = 8
    const val CRASH = 16
    const val TOM_HI = 32
    const val TOM_LO = 64
}

/** Reusable one-bar patterns (16 chars). */
object Pat {
    // Chord-tone patterns: 0 root, 1 third, 2 fifth, 3 octave, 4 seventh, 5 ninth, '.' rest, '-' sustain.
    const val BASS_EIGHTHS = "0-0-0-0-0-0-0-0-"
    const val BASS_BOUNCE = "0-3-0-3-0-3-0-3-"
    const val BASS_DRIVE = "0-0-0-2-0-0-3-2-"
    const val BASS_GALLOP = "0-000-000-000-00"
    const val BASS_WALK = "0---2---3---2---"
    const val BASS_FUNK = "0-.0-.0-0-.0-.2-"
    const val BASS_PUMP = "0.0.0.0.0.0.0.0."
    const val BASS_HALF = "0-------2-------"
    const val ARP_UPDOWN = "0123210301232103"
    const val ARP_TRIPLET = "0120120120120120"
    const val ARP_SPARSE = "0.2.1.3.0.2.1.3."
    const val ARP_FAST = "0213021302130213"
    const val HARM_PAD = "2-------1-------"
    const val HARM_STAB = "..2-..2-..2-..2-"
    const val HARM_STEP = "1-1-1-1-2-2-2-2-"
    const val HARM_LONG = "1---------------"

    // Drums: k kick, s snare, h hat, o open hat, c crash, t/u toms, K=kick+hat, S=snare+hat, B=kick+snare, C=kick+crash.
    const val ROCK = "K.h.S.h.K.h.S.h."
    const val ROCK_SYNC = "K.h.S.hkK.h.S.h."
    const val DRIVE = "K.hkS.h.KkhkS.hk"
    const val FOUR = "K.h.B.h.K.h.B.h."
    const val FUNK = "K..hS..kK.h.S.hk"
    const val LIGHT = "K.h.h.h.K.h.h.h."
    const val SPARSE = "K..............."
    const val BEAT_O = "K.h.S.h.K.h.S.ho"
    const val NONE = "................"
}

private class Chord(val rootPc: Int, val intervals: IntArray)

private val NOTE_PC = mapOf('c' to 0, 'd' to 2, 'e' to 4, 'f' to 5, 'g' to 7, 'a' to 9, 'b' to 11)

private fun parseChord(tok: String): Chord {
    val pc0 = NOTE_PC[tok[0].lowercaseChar()] ?: error("bad chord '$tok'")
    var i = 1
    var pc = pc0
    if (i < tok.length && tok[i] == '#') { pc++; i++ } else if (i < tok.length && tok[i] == 'b') { pc--; i++ }
    val q = tok.substring(i)
    val (third, fifth, seventh) = when (q) {
        "" -> Triple(4, 7, 11)
        "m" -> Triple(3, 7, 10)
        "7" -> Triple(4, 7, 10)
        "m7" -> Triple(3, 7, 10)
        "dim" -> Triple(3, 6, 9)
        "sus" -> Triple(5, 7, 10)
        else -> error("bad chord quality '$q' in '$tok'")
    }
    return Chord(((pc % 12) + 12) % 12, intArrayOf(0, third, fifth, 12, seventh, 14))
}

private fun parseChords(spec: String): List<Array<Chord>> =
    spec.split(' ', '|', '\n').filter { it.isNotBlank() }.map { tok ->
        tok.split('+').map { parseChord(it) }.let { if (it.size == 1) arrayOf(it[0], it[0]) else it.toTypedArray() }
    }

private fun chordChannel(chords: List<Array<Chord>>, patterns: List<String>, lowest: Int): ChannelData {
    val bars = chords.size
    val ch = ChannelData(bars * 16)
    for (bar in 0 until bars) {
        val p = patterns[bar % patterns.size]
        require(p.length == 16) { "chord pattern '$p' must be 16 chars" }
        for (i in 0 until 16) {
            val c = p[i]
            if (c !in '0'..'5') continue
            var j = i + 1
            while (j < 16 && p[j] == '-') j++
            val chord = chords[bar][i / 8]
            val root = lowest + ((chord.rootPc - lowest % 12 + 12) % 12)
            ch.note[bar * 16 + i] = root + chord.intervals[c - '0']
            ch.len[bar * 16 + i] = j - i
        }
    }
    return ch
}

private fun noteMidi(name: String): Int {
    val pc0 = NOTE_PC[name[0]] ?: error("bad note '$name'")
    var i = 1
    var pc = pc0
    if (name[i] == '#') { pc++; i++ } else if (name[i] == 'b') { pc--; i++ }
    val oct = name.substring(i).toIntOrNull() ?: error("bad octave in '$name'")
    return 12 * (oct + 1) + pc
}

/** Note-string melody: bars separated by '|', tokens `c#5:4` (name, octave, ':'length in 16ths, default 2), `r:n` rest. */
private fun parseMelody(spec: String, bars: Int, what: String): ChannelData {
    val barStrs = spec.split('|').map { it.trim() }
    require(barStrs.size == bars) { "$what: expected $bars bars, got ${barStrs.size}" }
    val ch = ChannelData(bars * 16)
    for ((b, s) in barStrs.withIndex()) {
        var pos = 0
        for (tok in s.split(' ', '\n').filter { it.isNotBlank() }) {
            val parts = tok.split(':')
            val len = if (parts.size > 1) parts[1].toInt() else 2
            if (parts[0] != "r") {
                ch.note[b * 16 + pos] = noteMidi(parts[0])
                ch.len[b * 16 + pos] = len
            }
            pos += len
        }
        require(pos == 16) { "$what bar ${b + 1} has $pos steps (need 16): '$s'" }
    }
    return ch
}

private fun drumBits(c: Char): Int = when (c) {
    '.' -> 0
    'k' -> Drum.KICK
    's' -> Drum.SNARE
    'h' -> Drum.HAT
    'o' -> Drum.OPEN_HAT
    'c' -> Drum.CRASH
    'K' -> Drum.KICK or Drum.HAT
    'S' -> Drum.SNARE or Drum.HAT
    'B' -> Drum.KICK or Drum.SNARE
    'C' -> Drum.KICK or Drum.CRASH
    't' -> Drum.TOM_HI
    'u' -> Drum.TOM_LO
    else -> error("bad drum char '$c'")
}

/**
 * Build a [Song] from compact notation.
 * @param chords one chord per bar (`Am F C G`), `+` splits a bar in halves (`C+G`); defines the bar count.
 * @param lead melody note string, one `|`-separated bar per chord bar (each must total 16 steps).
 * @param bass/arp/harmony chord-tone patterns cycled per bar.
 * @param drums drum patterns cycled per bar; crash is added every 8 bars, tom fills every 4th bar.
 */
fun buildSong(
    name: String,
    bpm: Float,
    chords: String,
    lead: String,
    bass: List<String>,
    arp: List<String>,
    harmony: List<String>,
    drums: List<String>,
    style: SongStyle = SongStyle(),
    drumStartBar: Int = 0,
    fills: Boolean = true,
): Song {
    val cs = parseChords(chords)
    val bars = cs.size
    val dr = ByteArray(bars * 16)
    val fl = ByteArray(bars * 16)
    for (bar in drumStartBar until bars) {
        val p = drums[bar % drums.size]
        require(p.length == 16) { "$name: drum pattern '$p' must be 16 chars" }
        for (i in 0 until 16) dr[bar * 16 + i] = drumBits(p[i]).toByte()
        if (bar % 8 == 0) dr[bar * 16] = (dr[bar * 16].toInt() or Drum.CRASH).toByte()
    }
    if (fills) for (bar in 0 until bars) if (bar % 4 == 3 && bar >= drumStartBar) {
        fl[bar * 16 + 12] = Drum.TOM_HI.toByte()
        fl[bar * 16 + 13] = Drum.TOM_HI.toByte()
        fl[bar * 16 + 14] = Drum.TOM_LO.toByte()
        fl[bar * 16 + 15] = (Drum.TOM_LO or Drum.SNARE).toByte()
    }
    return Song(
        name, bpm, bars,
        lead = parseMelody(lead, bars, "$name lead"),
        harmony = chordChannel(cs, harmony, 60),
        bass = chordChannel(cs, bass, 40),
        arp = chordChannel(cs, arp, 57),
        drums = dr, fills = fl, style = style,
    )
}
