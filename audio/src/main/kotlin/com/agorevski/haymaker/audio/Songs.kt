package com.agorevski.haymaker.audio

import java.util.EnumMap

/** Original compositions for every [MusicTrack]. Built lazily from compact notation and cached. */
object Songs {
    private val cache = EnumMap<MusicTrack, Song>(MusicTrack::class.java)

    @Synchronized
    fun get(track: MusicTrack): Song = cache.getOrPut(track) { build(track) }

    /** Build every song now (call off the audio thread to avoid first-play parsing cost). */
    fun preloadAll() { MusicTrack.values().forEach { get(it) } }

    private fun phrases(vararg p: String) = p.joinToString(" | ")

    private fun build(track: MusicTrack): Song = when (track) {
        // Heroic G major anthem: rising fanfare figures, AABA-ish 16 bars.
        MusicTrack.MENU -> buildSong(
            "Haymaker Theme", 132f,
            chords = "G D Em C  G D C D  Em C G D  Em C D G",
            lead = phrases(
                "g4:4 b4:2 d5:2 g5:4 d5:4 | f#5:4 e5:2 d5:2 a4:4 d5:4 | e5:4 g5:2 e5:2 b4:4 e5:4 | c5:4 e5:2 g5:2 e5:4 c5:2 d5:2",
                "b4:2 d5:2 g5:4 b5:4 a5:2 g5:2 | a5:4 f#5:2 d5:2 a4:4 f#4:2 a4:2 | g5:2 e5:2 c5:4 e5:4 g5:4 | a5:4 f#5:4 d5:8",
                "e5:2 g5:2 b5:4 g5:4 e5:4 | c6:4 g5:2 e5:2 c5:4 e5:4 | d5:2 g5:2 b5:4 a5:2 g5:2 d5:4 | f#5:2 a5:2 d6:4 c6:2 a5:2 f#5:4",
                "g5:4 e5:2 g5:2 b5:8 | c6:4 b5:2 a5:2 g5:8 | f#5:2 g5:2 a5:4 b5:2 c6:2 d6:4 | g5:4 d5:4 g5:8",
            ),
            bass = listOf(Pat.BASS_EIGHTHS, Pat.BASS_BOUNCE),
            arp = listOf(Pat.ARP_UPDOWN, Pat.ARP_TRIPLET),
            harmony = listOf(Pat.HARM_PAD, Pat.HARM_STEP),
            drums = listOf(Pat.ROCK, Pat.ROCK, Pat.ROCK, Pat.ROCK_SYNC),
            style = SongStyle(leadDuty = 0.25f, leadVibrato = 0.3f),
        )
        // A minor driving gallop.
        MusicTrack.FIGHT_1 -> buildSong(
            "Left Hook Lightning", 150f,
            chords = "Am F G Am  Am F G E  Dm Am F E  Dm F G Am",
            lead = phrases(
                "a4:2 a4:2 c5:2 e5:2 a5:4 g5:2 e5:2 | f5:2 f5:2 a5:2 c6:2 a5:4 f5:2 e5:2 | g5:2 g5:2 b5:2 d6:2 b5:4 g5:2 a5:2 | a5:4 e5:2 c5:2 a4:8",
                "e5:2 a5:2 c6:2 a5:2 e5:4 c5:2 e5:2 | a5:2 c6:2 f6:4 e6:2 c6:2 a5:4 | b5:2 d6:2 g6:4 f6:2 d6:2 b5:4 | g#5:4 b5:4 e6:4 d6:2 b5:2",
                "d5:2 f5:2 a5:4 f5:2 d5:2 a4:4 | c5:2 e5:2 a5:4 e5:2 c5:2 a4:4 | a4:2 c5:2 f5:4 a5:2 c6:2 a5:4 | b5:4 g#5:2 e5:2 g#5:2 b5:2 e6:4",
                "d6:4 a5:2 f5:2 d6:4 a5:2 f5:2 | c6:4 a5:2 f5:2 c6:4 a5:2 f5:2 | d6:4 b5:2 g5:2 b5:2 d6:2 g6:4 | a5:2 c6:2 e6:4 c6:2 a5:2 e5:4",
            ),
            bass = listOf(Pat.BASS_GALLOP, Pat.BASS_GALLOP, Pat.BASS_DRIVE, Pat.BASS_GALLOP),
            arp = listOf(Pat.ARP_FAST, Pat.ARP_UPDOWN),
            harmony = listOf(Pat.HARM_STAB, Pat.HARM_PAD),
            drums = listOf(Pat.DRIVE, Pat.DRIVE, Pat.ROCK_SYNC, Pat.DRIVE),
            style = SongStyle(leadDuty = 0.25f, leadVibrato = 0.2f),
        )
        // D minor syncopated funk-rock with dotted-eighth lead.
        MusicTrack.FIGHT_2 -> buildSong(
            "Counterpunch Strut", 144f,
            chords = "Dm Bb C Dm  Dm Bb C A  Gm Dm Bb A  Gm Bb C A",
            lead = phrases(
                "d5:3 d5:3 f5:2 a5:4 g5:2 f5:2 | bb4:3 d5:3 f5:2 bb5:4 a5:2 f5:2 | c5:3 e5:3 g5:2 c6:4 bb5:2 g5:2 | a5:3 f5:3 d5:2 a5:8",
                "f5:3 a5:3 d6:2 c6:2 bb5:2 a5:4 | d6:3 bb5:3 f5:2 d6:2 c6:2 bb5:4 | e6:3 c6:3 g5:2 e6:2 d6:2 c6:4 | c#6:3 a5:3 e5:2 a5:4 g5:2 e5:2",
                "g5:4 bb5:4 d6:4 bb5:2 g5:2 | f5:4 a5:4 d6:4 a5:2 f5:2 | f5:4 bb5:4 d6:4 f6:4 | e6:3 c#6:3 a5:2 e5:8",
                "d6:2 bb5:2 g5:2 bb5:2 d6:4 g6:4 | f6:2 d6:2 bb5:2 d6:2 f6:4 d6:4 | g6:2 e6:2 c6:2 e6:2 g6:4 e6:4 | e6:2 c#6:2 a5:2 c#6:2 e6:4 a5:4",
            ),
            bass = listOf(Pat.BASS_FUNK, Pat.BASS_FUNK, Pat.BASS_FUNK, Pat.BASS_DRIVE),
            arp = listOf(Pat.ARP_SPARSE, Pat.ARP_TRIPLET),
            harmony = listOf(Pat.HARM_STAB, Pat.HARM_STEP),
            drums = listOf(Pat.FUNK, Pat.FUNK, Pat.FUNK, Pat.ROCK_SYNC),
            style = SongStyle(leadDuty = 0.125f, leadVibrato = 0.15f, leadScoop = 1f, arpDuty = 0.25f),
        )
        // E minor, relentless four-on-the-floor with pulse-wave bass.
        MusicTrack.FIGHT_3 -> buildSong(
            "Knockout Engine", 158f,
            chords = "Em C D Em  Em C D B  Am Em C B  Am C D B",
            lead = phrases(
                "e5:2 e5:2 g5:2 b5:2 e6:4 d6:2 b5:2 | c6:2 c6:2 b5:2 g5:2 e5:4 g5:2 c6:2 | d6:2 d6:2 c6:2 a5:2 f#5:4 a5:2 d6:2 | b5:4 g5:2 e5:2 b5:8",
                "g5:2 b5:2 e6:2 g6:2 e6:4 b5:4 | g5:2 c6:2 e6:2 g6:2 e6:4 c6:4 | a5:2 d6:2 f#6:2 a6:2 f#6:4 d6:4 | f#5:2 b5:2 d#6:2 f#6:2 d#6:4 b5:2 f#5:2",
                "a5:4 c6:2 e6:2 c6:4 a5:4 | g5:4 b5:2 e6:2 b5:4 g5:4 | g5:4 c6:2 e6:2 g6:4 e6:4 | d#6:4 f#6:4 b5:8",
                "e6:2 c6:2 a5:2 c6:2 e6:4 a6:4 | e6:2 c6:2 g5:2 c6:2 e6:4 g6:4 | f#6:2 d6:2 a5:2 d6:2 f#6:4 a6:4 | b5:2 d#6:2 f#6:2 d#6:2 b5:4 f#5:2 d#5:2",
            ),
            bass = listOf(Pat.BASS_GALLOP),
            arp = listOf(Pat.ARP_FAST, Pat.ARP_UPDOWN),
            harmony = listOf(Pat.HARM_STAB),
            drums = listOf(Pat.FOUR, Pat.FOUR, Pat.FOUR, Pat.DRIVE),
            style = SongStyle(leadDuty = 0.5f, leadVibrato = 0.1f, bassPulse = true),
        )
        // C minor, chromatic tension, heavy gallop and wide vibrato.
        MusicTrack.BOSS -> buildSong(
            "Iron Jaw", 156f,
            chords = "Cm Ab Fm G  Cm Ab Bb G  Fm Cm Ab G  Fm Ab G Cm",
            lead = phrases(
                "c5:4 eb5:2 g5:2 c6:4 bb5:2 g5:2 | ab5:4 c6:2 eb6:2 c6:4 ab5:2 eb5:2 | f5:4 ab5:2 c6:2 f6:4 eb6:2 c6:2 | g5:2 b5:2 d6:4 f6:4 d6:2 b5:2",
                "eb6:2 d6:2 c6:2 g5:2 eb5:4 g5:4 | eb6:2 c6:2 ab5:2 c6:2 eb6:4 c6:4 | d6:2 bb5:2 f5:2 bb5:2 d6:4 f6:4 | g5:2 b5:2 d6:2 g6:2 f6:4 d6:4",
                "c6:2 c6:2 ab5:2 f5:2 c6:4 f6:4 | g5:2 g5:2 eb5:2 c5:2 g5:4 c6:4 | c6:2 c6:2 eb6:2 ab6:2 eb6:4 c6:4 | d6:2 b5:2 g5:2 b5:2 d6:8",
                "f6:4 eb6:2 c6:2 ab5:4 c6:4 | eb6:4 d6:2 c6:2 ab5:4 c6:4 | d6:4 b5:2 d6:2 g6:4 f6:2 d6:2 | c6:2 eb6:2 g6:4 eb6:2 c6:2 g5:4",
            ),
            bass = listOf(Pat.BASS_GALLOP, Pat.BASS_GALLOP, Pat.BASS_GALLOP, Pat.BASS_BOUNCE),
            arp = listOf(Pat.ARP_FAST, Pat.ARP_TRIPLET),
            harmony = listOf(Pat.HARM_STAB, Pat.HARM_PAD),
            drums = listOf(Pat.DRIVE, Pat.FOUR),
            style = SongStyle(leadDuty = 0.25f, leadVibrato = 0.45f, bassPulse = true, arpDuty = 0.25f),
        )
        // A major, upbeat gym montage.
        MusicTrack.TRAINING -> buildSong(
            "Sweat Equity", 140f,
            chords = "A E F#m D  A E D E  F#m D A E  F#m D E A",
            lead = phrases(
                "a4:2 c#5:2 e5:2 a5:2 e5:4 c#5:2 e5:2 | g#4:2 b4:2 e5:2 g#5:2 e5:4 b4:2 g#4:2 | f#5:2 a5:2 c#6:2 a5:2 f#5:4 c#5:2 f#5:2 | d5:2 f#5:2 a5:2 d6:2 a5:4 f#5:4",
                "e5:2 a5:2 c#6:4 b5:2 a5:2 e5:4 | b5:2 g#5:2 e5:2 g#5:2 b5:4 e6:4 | a5:2 f#5:2 d5:2 f#5:2 a5:4 d6:4 | e6:4 d6:2 b5:2 g#5:2 b5:2 e5:4",
                "c#6:4 a5:2 f#5:2 c#6:4 a5:4 | d6:4 a5:2 f#5:2 d6:4 a5:4 | e6:4 c#6:2 a5:2 e6:4 c#6:4 | b5:2 e6:2 g#6:4 e6:2 b5:2 g#5:4",
                "a5:2 c#6:2 f#6:4 c#6:2 a5:2 f#5:4 | a5:2 d6:2 f#6:4 d6:2 a5:2 d5:4 | g#5:2 b5:2 e6:4 b5:2 g#5:2 e5:4 | a5:2 c#6:2 e6:2 a6:2 e6:4 a5:4",
            ),
            bass = listOf(Pat.BASS_FUNK, Pat.BASS_BOUNCE),
            arp = listOf(Pat.ARP_UPDOWN, Pat.ARP_SPARSE),
            harmony = listOf(Pat.HARM_STEP, Pat.HARM_STAB),
            drums = listOf(Pat.FOUR, Pat.ROCK_SYNC),
            style = SongStyle(leadDuty = 0.5f, leadVibrato = 0.2f),
        )
        // F major, relaxed walking bass, light percussion.
        MusicTrack.CAREER_MAP -> buildSong(
            "Road To The Title", 108f,
            chords = "F Dm Bb C  F Dm Gm C  F A Bb C  Dm Gm C F",
            lead = phrases(
                "f5:4 a5:2 c6:2 a5:4 f5:4 | d5:4 f5:2 a5:2 f5:4 d5:4 | bb4:4 d5:2 f5:2 bb5:4 f5:4 | c5:2 e5:2 g5:4 e5:2 c5:2 g4:4",
                "c6:4 a5:2 f5:2 a5:2 c6:2 f6:4 | a5:4 f5:2 d5:2 f5:2 a5:2 d6:4 | d6:4 bb5:2 g5:2 bb5:2 d6:2 g6:4 | g5:2 c6:2 e6:4 d6:2 c6:2 g5:4",
                "a5:2 c6:2 f6:4 c6:2 a5:2 f5:4 | a5:2 c#6:2 e6:4 c#6:2 a5:2 e5:4 | f6:2 d6:2 bb5:4 d6:2 f6:2 bb5:4 | e6:2 g6:2 c6:4 g5:2 e5:2 c5:4",
                "d6:4 a5:2 f5:2 d6:4 a5:4 | g5:2 bb5:2 d6:4 bb5:2 g5:2 d5:4 | e5:2 g5:2 c6:4 e6:2 d6:2 c6:4 | a5:4 c6:2 a5:2 f5:8",
            ),
            bass = listOf(Pat.BASS_WALK, Pat.BASS_HALF),
            arp = listOf(Pat.ARP_SPARSE, Pat.ARP_TRIPLET),
            harmony = listOf(Pat.HARM_PAD, Pat.HARM_LONG),
            drums = listOf(Pat.LIGHT, Pat.LIGHT, Pat.ROCK, Pat.LIGHT),
            style = SongStyle(leadDuty = 0.5f, leadVibrato = 0.15f),
        )
        // B minor ring-entrance anthem.
        MusicTrack.INTRO -> buildSong(
            "Ring Entrance", 140f,
            chords = "Bm G D A  Bm G D A  G D Bm A  G D A Bm",
            lead = phrases(
                "b5:4 b5:2 d6:2 f#6:4 d6:4 | g5:4 g5:2 b5:2 d6:4 b5:4 | a5:4 a5:2 d6:2 f#6:4 d6:4 | e6:4 e6:2 c#6:2 a5:4 e5:4",
                "f#6:2 d6:2 b5:2 d6:2 f#6:4 b5:4 | d6:2 b5:2 g5:2 b5:2 d6:4 g6:4 | f#6:2 d6:2 a5:2 d6:2 f#6:4 a6:4 | e6:2 c#6:2 a5:2 c#6:2 e6:8",
                "g6:4 d6:2 b5:2 g5:4 b5:4 | f#6:4 d6:2 a5:2 f#5:4 a5:4 | d6:4 b5:2 f#5:2 b5:4 d6:4 | e6:4 c#6:2 a5:2 c#6:2 e6:2 a6:4",
                "b5:2 d6:2 g6:4 d6:2 b5:2 g5:4 | a5:2 d6:2 f#6:4 d6:2 a5:2 f#5:4 | c#6:2 e6:2 a6:4 e6:2 c#6:2 a5:4 | b5:2 d6:2 f#6:4 d6:2 b5:2 f#5:4",
            ),
            bass = listOf(Pat.BASS_BOUNCE, Pat.BASS_EIGHTHS, Pat.BASS_DRIVE, Pat.BASS_PUMP),
            arp = listOf(Pat.ARP_UPDOWN, Pat.ARP_FAST),
            harmony = listOf(Pat.HARM_STEP, Pat.HARM_PAD),
            drums = listOf(Pat.FOUR, Pat.FOUR, Pat.BEAT_O, Pat.FOUR),
            style = SongStyle(leadDuty = 0.25f, leadVibrato = 0.3f, leadScoop = 0.7f),
        )
        // C major brass-style fanfare, 4 bars, ends on a held tonic.
        MusicTrack.VICTORY -> buildSong(
            "Champion Fanfare", 140f,
            chords = "C F G C",
            lead = phrases(
                "g5:2 g5:2 g5:2 g5:2 c6:8",
                "a5:2 a5:2 a5:2 a5:2 c6:4 a5:4",
                "b5:2 b5:2 b5:2 b5:2 d6:4 g6:4",
                "c6:2 e6:2 g6:2 e6:2 c7:8",
            ),
            bass = listOf(Pat.BASS_EIGHTHS),
            arp = listOf(Pat.ARP_UPDOWN),
            harmony = listOf(Pat.HARM_STEP, Pat.HARM_PAD),
            drums = listOf(Pat.ROCK),
            style = SongStyle(leadDuty = 0.25f, leadVibrato = 0.3f),
        )
        // A minor, slow, descending, unresolved last bar.
        MusicTrack.DEFEAT -> buildSong(
            "Down For The Count", 100f,
            chords = "Am F E Am",
            lead = phrases(
                "e6:4 d6:4 c6:4 b5:4",
                "a5:4 g5:4 f5:8",
                "g#5:4 b5:4 e5:8",
                "c5:8 a4:8",
            ),
            bass = listOf(Pat.BASS_HALF),
            arp = listOf(Pat.ARP_SPARSE),
            harmony = listOf(Pat.HARM_LONG),
            drums = listOf(Pat.SPARSE),
            style = SongStyle(leadDuty = 0.5f, leadVibrato = 0.5f),
            fills = false,
        )
    }
}
