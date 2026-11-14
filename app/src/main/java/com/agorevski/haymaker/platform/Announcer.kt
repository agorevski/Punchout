package com.agorevski.haymaker.platform

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.agorevski.haymaker.TAG
import java.util.Locale

/**
 * Over-the-top ring announcer using the device's on-device TextToSpeech engine (offline voices
 * only: voices that need a network connection are never selected, and the network-synthesis
 * feature is not requested). If no engine/voice is available it stays silent; the fight shows
 * the same lines as on-screen banners regardless. Thread-safe; lines are original.
 */
class Announcer private constructor(context: Context) : TextToSpeech.OnInitListener {
    companion object {
        @Volatile private var instance: Announcer? = null
        fun get(context: Context): Announcer = instance ?: synchronized(this) {
            instance ?: Announcer(context.applicationContext).also { instance = it }
        }
    }

    /** 0..1 (settings.announcerVolume). 0 disables speech. */
    @Volatile var volume: Float = 0.8f
    @Volatile var ready = false; private set
    @Volatile var status = "initializing"; private set
    @Volatile private var speaking = false
    @Volatile private var lowPriorityBlockedUntil = 0L

    private val tts: TextToSpeech? = try { TextToSpeech(context, this) } catch (t: Throwable) {
        Log.w(TAG, "TTS unavailable", t); status = "unavailable"; null
    }

    override fun onInit(result: Int) {
        val engine = tts ?: return
        if (result != TextToSpeech.SUCCESS) { status = "no TTS engine"; Log.i(TAG, "Announcer: $status ($result)"); return }
        try {
            val offline = engine.voices.orEmpty().filter { v ->
                !v.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features &&
                    v.locale.language == Locale.ENGLISH.language
            }
            val pick = offline.sortedWith(
                compareByDescending<android.speech.tts.Voice> { it.locale.country == "US" }
                    .thenByDescending { it.quality }
                    .thenBy { it.latency },
            ).firstOrNull()
            if (pick == null) {
                status = "no offline English voice"; Log.i(TAG, "Announcer: $status"); return
            }
            engine.voice = pick
            engine.setSpeechRate(1.08f)
            engine.setPitch(0.88f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { speaking = true }
                override fun onDone(id: String?) { speaking = false }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { speaking = false }
            })
            ready = true
            status = "ok (${pick.name})"
            Log.i(TAG, "Announcer ready: voice=${pick.name} offline=${!pick.isNetworkConnectionRequired}")
        } catch (t: Throwable) {
            status = "init failed"; Log.w(TAG, "Announcer init failed", t)
        }
    }

    /**
     * [interrupt] = important call (round, knockdown, count, result): flushes the queue.
     * Otherwise the line is dropped when the announcer is busy so commentary never lags the action.
     */
    fun say(text: String, interrupt: Boolean = false) {
        val engine = tts ?: return
        if (!ready || volume <= 0.01f) return
        val now = SystemClock.uptimeMillis()
        if (!interrupt && (speaking || now < lowPriorityBlockedUntil)) return
        if (!interrupt) lowPriorityBlockedUntil = now + 2500
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f)) }
        runCatching { engine.speak(text, if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, params, "hm${now}") }
    }

    /** Queue a multi-part line (e.g. fighter introductions) without interrupting it. */
    fun sayQueued(parts: List<String>) {
        val engine = tts ?: return
        if (!ready || volume <= 0.01f) return
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f)) }
        runCatching {
            engine.speak(parts.first(), TextToSpeech.QUEUE_FLUSH, params, "hm-intro-0")
            parts.drop(1).forEachIndexed { i, p ->
                engine.playSilentUtterance(180, TextToSpeech.QUEUE_ADD, "hm-gap-$i")
                engine.speak(p, TextToSpeech.QUEUE_ADD, params, "hm-intro-${i + 1}")
            }
        }
    }

    fun stop() { runCatching { tts?.stop() }; speaking = false }
}
