package com.agorevski.haymaker.audio

/*
 * SHARED CONTRACT for original procedural chiptune audio. Pure Kotlin, no Android deps.
 * :app plays output via AudioTrack (16-bit PCM mono @ SAMPLE_RATE). Additive changes OK.
 */

const val SAMPLE_RATE = 44100

enum class MusicTrack { MENU, FIGHT_1, FIGHT_2, FIGHT_3, BOSS, VICTORY, DEFEAT, TRAINING, CAREER_MAP, INTRO }

enum class Sfx {
    PUNCH_LIGHT, PUNCH_MEDIUM, PUNCH_HEAVY, PUNCH_COUNTER, BLOCK, WHIFF, DODGE, PLAYER_HIT, PLAYER_HIT_HEAVY,
    KNOCKDOWN, BELL_START, BELL_END, COUNT_TICK, CROWD_CHEER, CROWD_OOH, CROWD_ROAR, COMBO_2, COMBO_3, COMBO_BIG,
    MENU_MOVE, MENU_SELECT, MENU_BACK, TELEGRAPH, STAR_EARNED, UNLOCK, PAUSE, TRACKING_LOST, TRACKING_OK, KO_FANFARE,
}

/** Streaming music renderer. Not thread-safe; drive from the audio thread. */
interface MusicPlayer {
    fun play(track: MusicTrack, loop: Boolean = true)
    fun stop()
    /** 0 = calm .. 1 = frantic; tracks should respond (extra layers, tempo nudges). */
    var intensity: Float
    /** Fill buffer with next mono 16-bit PCM samples; returns count written (== buffer.size; silence when stopped). */
    fun render(buffer: ShortArray): Int
}

interface SfxBank {
    /** Pre-rendered mono 16-bit PCM for an effect (cached, deterministic). */
    fun get(sfx: Sfx): ShortArray
}

/** Factory entry points implemented by the audio module. */
interface AudioFactory {
    fun createMusicPlayer(): MusicPlayer
    fun sfxBank(): SfxBank
}
