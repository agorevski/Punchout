package com.agorevski.haymaker

import android.util.Log
import com.agorevski.haymaker.audio.ChipAudio
import com.agorevski.haymaker.audio.MusicPlayer
import com.agorevski.haymaker.audio.SfxBank
import com.agorevski.haymaker.game.Game
import com.agorevski.haymaker.game.PlayerArchetype
import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.Calibrator
import com.agorevski.haymaker.motion.FrameQualityChecker
import com.agorevski.haymaker.motion.Motion
import com.agorevski.haymaker.motion.MotionEngine
import com.agorevski.haymaker.pixelart.PixelArt
import com.agorevski.haymaker.pixelart.PixelImage

const val TAG = "Haymaker"

/** Opt-in per-second pose dump: `adb shell setprop log.tag.HaymakerPose DEBUG`. */
const val POSE_TAG = "HaymakerPose"

/**
 * Defensive access to the pure-Kotlin modules. Their factories may still be `TODO()` stubs (or may
 * throw while under development); the app must degrade gracefully instead of crashing.
 */
object Modules {
    sealed interface Result<out T> {
        data class Ok<T>(val value: T) : Result<T>
        data class NotReady(val module: String, val message: String) : Result<Nothing>
    }

    inline fun <T> safe(module: String, block: () -> T): Result<T> = try {
        Result.Ok(block())
    } catch (e: NotImplementedError) {
        Result.NotReady(module, "$module module not ready")
    } catch (e: Throwable) {
        Log.w(TAG, "$module module failed", e)
        Result.NotReady(module, "$module error: ${e.javaClass.simpleName}: ${e.message}")
    }

    fun <T> Result<T>.orNull(): T? = (this as? Result.Ok)?.value

    fun motionEngine(calibration: CalibrationProfile = CalibrationProfile()): Result<MotionEngine> =
        safe("Motion") { Motion.createEngine(calibration) }

    fun calibrator(): Result<Calibrator> = safe("Motion") { Motion.createCalibrator() }

    fun qualityChecker(): Result<FrameQualityChecker> = safe("Motion") { Motion.qualityChecker() }

    fun archetypes(): Result<List<PlayerArchetype>> = safe("Game") { Game.archetypes }

    fun logo(width: Int, height: Int): Result<PixelImage> = safe("PixelArt") { PixelArt.sprites.logo(width, height) }

    fun musicPlayer(): Result<MusicPlayer> = safe("Audio") { ChipAudio.createMusicPlayer() }

    fun sfxBank(): Result<SfxBank> = safe("Audio") { ChipAudio.sfxBank() }
}
