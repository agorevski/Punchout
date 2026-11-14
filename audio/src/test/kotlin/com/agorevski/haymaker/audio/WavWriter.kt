package com.agorevski.haymaker.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal 16-bit mono PCM WAV writer for auditioning. */
object WavWriter {
    fun write(file: File, pcm: ShortArray, sampleRate: Int = SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        val data = pcm.size * 2
        val bb = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sampleRate)
            .putInt(sampleRate * 2).putShort(2).putShort(16)
        bb.put("data".toByteArray()).putInt(data)
        for (s in pcm) bb.putShort(s)
        file.writeBytes(bb.array())
    }
}

/**
 * Writes a WAV for every track (first 20 s, mid intensity plus a full-intensity variant) and every SFX.
 * Run: ./gradlew :audio:exportWav [-Pdir=/some/dir]. Default output: audio/build/haymaker-audio/.
 */
object AuditionExport {
    @JvmStatic
    fun main(args: Array<String>) {
        val dir = File(args.firstOrNull() ?: "build/haymaker-audio")
        val player = ChipAudio.createMusicPlayer()
        for (t in MusicTrack.values()) for ((label, inten) in listOf("" to 0.5f, "_max" to 1f)) {
            player.intensity = inten
            player.play(t, loop = true)
            val pcm = ShortArray(SAMPLE_RATE * 20)
            var off = 0
            val chunk = ShortArray(2048)
            while (off < pcm.size) { player.render(chunk); val n = minOf(chunk.size, pcm.size - off); System.arraycopy(chunk, 0, pcm, off, n); off += n }
            WavWriter.write(File(dir, "music_${t.name.lowercase()}$label.wav"), pcm)
        }
        for (s in Sfx.values()) WavWriter.write(File(dir, "sfx_${s.name.lowercase()}.wav"), ChipAudio.sfxBank().get(s))
        println("Wrote ${MusicTrack.values().size * 2 + Sfx.values().size} files to ${dir.absolutePath}")
    }
}
