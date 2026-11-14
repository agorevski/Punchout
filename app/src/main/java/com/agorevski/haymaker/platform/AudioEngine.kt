package com.agorevski.haymaker.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import com.agorevski.haymaker.Modules
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.audio.MusicPlayer
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.audio.SAMPLE_RATE
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.audio.SfxBank
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Single AudioTrack stream (16-bit mono @ [SAMPLE_RATE]) driven by a dedicated thread that pulls
 * music from ChipAudio's MusicPlayer and mixes SFX voices from the SfxBank into the same buffer.
 * All public methods are thread-safe (commands are queued to the audio thread, where the
 * non-thread-safe MusicPlayer lives). If :audio is still a stub, the engine plays silence.
 */
class AudioEngine {
    @Volatile var musicVolume: Float = 0.6f
    @Volatile var sfxVolume: Float = 0.9f
    /** Forwarded to MusicPlayer.intensity (0 calm .. 1 frantic). */
    @Volatile var intensity: Float = 0f
    /** Extra music gain multiplier for ducking (e.g. 0.3 while a fight is paused); 1 = normal. */
    @Volatile var musicDuck: Float = 1f

    @Volatile var status: String = "stopped"; private set

    private sealed interface Cmd {
        data class Play(val track: MusicTrack, val loop: Boolean) : Cmd
        data object StopMusic : Cmd
        data class PlaySfx(val sfx: Sfx, val gain: Float) : Cmd
        data object StopSfx : Cmd
    }

    private class Voice(val pcm: ShortArray, val gain: Float) { var pos = 0 }

    private val commands = ConcurrentLinkedQueue<Cmd>()
    @Volatile private var running = false
    private var thread: Thread? = null

    fun playMusic(track: MusicTrack, loop: Boolean = true) { commands += Cmd.Play(track, loop) }
    fun stopMusic() { commands += Cmd.StopMusic }
    fun playSfx(sfx: Sfx, gain: Float = 1f) { commands += Cmd.PlaySfx(sfx, gain) }
    fun stopAllSfx() { commands += Cmd.StopSfx }

    /** Starts the output thread (call from onStart). Idempotent. */
    @Synchronized fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "haymaker-audio").also { it.start() }
    }

    /** Stops output (call from onStop). Queued commands are kept; music position is retained. */
    @Synchronized fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    private var music: MusicPlayer? = null
    private var bank: SfxBank? = null
    private var modulesTried = false
    private val sfxCache = java.util.concurrent.ConcurrentHashMap<Sfx, ShortArray>()

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        if (!modulesTried) {
            modulesTried = true
            music = Modules.musicPlayer().let { (it as? Modules.Result.Ok)?.value }
            bank = Modules.sfxBank().let { (it as? Modules.Result.Ok)?.value }
            status = if (music == null || bank == null) "audio module not ready" else "ok"
            Log.i(TAG, "AudioEngine: $status")
            bank?.let { b ->
                // Pre-render every SFX off the audio thread (~2 s total) so hits never stall the
                // stream. The bank is only touched by this thread; the mixer reads the concurrent cache.
                Thread({
                    val t0 = System.nanoTime()
                    for (sfx in Sfx.entries) {
                        try { sfxCache[sfx] = b.get(sfx) } catch (t: Throwable) { Log.w(TAG, "sfx $sfx failed", t) }
                    }
                    Log.i(TAG, "AudioEngine: ${sfxCache.size} sfx prerendered in ${(System.nanoTime() - t0) / 1_000_000} ms")
                }, "haymaker-sfx-prerender").apply { priority = Thread.MIN_PRIORITY }.start()
            }
        }
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(SAMPLE_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minBuf, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (t: Throwable) {
            Log.e(TAG, "AudioTrack create failed", t); status = "audio output failed"; running = false; return
        }
        val chunk = 512 // ~11.6 ms per write
        val musicBuf = ShortArray(chunk)
        val out = ShortArray(chunk)
        val mix = FloatArray(chunk)
        val voices = ArrayList<Voice>()
        try {
            track.play()
            while (running) {
                while (true) {
                    when (val c = commands.poll() ?: break) {
                        is Cmd.Play -> safeMusic { it.play(c.track, c.loop) }
                        Cmd.StopMusic -> safeMusic { it.stop() }
                        is Cmd.PlaySfx -> sfxPcm(c.sfx)?.let { if (voices.size < 12) voices += Voice(it, c.gain) }
                        Cmd.StopSfx -> voices.clear()
                    }
                }
                val mv = musicVolume.coerceIn(0f, 1f) * musicDuck.coerceIn(0f, 1f)
                java.util.Arrays.fill(mix, 0f)
                if (music != null && mv > 0f) {
                    safeMusic { it.intensity = intensity; it.render(musicBuf) }
                    for (i in 0 until chunk) mix[i] = musicBuf[i] * mv
                }
                val sv = sfxVolume.coerceIn(0f, 1f)
                val it = voices.iterator()
                while (it.hasNext()) {
                    val v = it.next()
                    val g = v.gain * sv
                    val n = minOf(chunk, v.pcm.size - v.pos)
                    for (i in 0 until n) mix[i] += v.pcm[v.pos + i] * g
                    v.pos += n
                    if (v.pos >= v.pcm.size) it.remove()
                }
                for (i in 0 until chunk) out[i] = mix[i].coerceIn(-32768f, 32767f).toInt().toShort()
                track.write(out, 0, chunk) // blocks ~one buffer: paces the loop
            }
        } catch (t: Throwable) {
            Log.e(TAG, "audio loop failed", t); status = "audio error: ${t.message}"
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private inline fun safeMusic(block: (MusicPlayer) -> Unit) {
        val m = music ?: return
        try { block(m) } catch (t: Throwable) {
            Log.w(TAG, "music player failed; disabling music", t); music = null; status = "music error"
        }
    }

    /** Null until prerendered (the first ~2 s after launch); the effect is then simply skipped. */
    private fun sfxPcm(sfx: Sfx): ShortArray? = sfxCache[sfx]
}
