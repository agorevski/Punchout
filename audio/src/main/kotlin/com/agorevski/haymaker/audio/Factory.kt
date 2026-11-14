package com.agorevski.haymaker.audio

/** ENTRY POINT: procedural chiptune music + SFX (all original, generated in pure Kotlin). */
object ChipAudio : AudioFactory {
    private val bank by lazy { ProceduralSfxBank() }

    override fun createMusicPlayer(): MusicPlayer = ChipMusicPlayer()
    override fun sfxBank(): SfxBank = bank
}
