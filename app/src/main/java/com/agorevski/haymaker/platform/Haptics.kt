package com.agorevski.haymaker.platform

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Game haptics. Uses composition primitives (API 30+) when the vibrator supports them, predefined
 * effects (API 29+) otherwise, and plain one-shots as a last resort. All calls are cheap, safe from
 * any thread, and no-ops when [enabled] is false or no vibrator exists.
 */
class Haptics(context: Context) {
    @Volatile var enabled: Boolean = true

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }?.takeIf { it.hasVibrator() }

    private val primitivesOk: Boolean = Build.VERSION.SDK_INT >= 30 && vibrator?.let {
        it.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_THUD,
            VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
        )
    } == true

    /** Light UI tick (menu navigation). */
    fun tick() = play(prim = { it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f) }, predefined = VibrationEffect.EFFECT_TICK, ms = 8, amp = 60)

    /** Menu confirm. */
    fun click() = play(prim = { it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f) }, predefined = VibrationEffect.EFFECT_CLICK, ms = 15, amp = 120)

    /** Player landed a punch; [strength] 0..1. */
    fun punchLanded(strength: Float = 0.6f, critical: Boolean = false) = play(
        prim = {
            it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, strength.coerceIn(0.2f, 1f))
            if (critical) it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 30)
        },
        predefined = if (critical) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK,
        ms = if (critical) 45 else 20, amp = (80 + 175 * strength).toInt().coerceAtMost(255),
    )

    /** Player's punch was blocked. */
    fun blocked() = play(prim = { it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.9f) }, predefined = VibrationEffect.EFFECT_TICK, ms = 12, amp = 100)

    /** Player got hit. */
    fun hitTaken(heavy: Boolean) = play(
        prim = { it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, if (heavy) 1f else 0.6f) },
        predefined = VibrationEffect.EFFECT_HEAVY_CLICK, ms = if (heavy) 80 else 40, amp = if (heavy) 255 else 160,
    )

    /** Knockdown (either fighter). */
    fun knockdown() = play(
        prim = {
            it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1f)
            it.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 60)
        },
        predefined = VibrationEffect.EFFECT_DOUBLE_CLICK, ms = 200, amp = 255,
    )

    /** Tracking paused/lost warning. */
    fun warning() = play(predefined = VibrationEffect.EFFECT_DOUBLE_CLICK, ms = 60, amp = 120)

    fun cancel() { vibrator?.cancel() }

    private fun play(
        prim: ((VibrationEffect.Composition) -> Unit)? = null,
        predefined: Int,
        ms: Long,
        amp: Int,
    ) {
        val v = vibrator ?: return
        if (!enabled) return
        try {
            val effect = when {
                prim != null && primitivesOk -> VibrationEffect.startComposition().also(prim).compose()
                Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(predefined)
                else -> VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) amp.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE)
            }
            v.vibrate(effect)
        } catch (_: Throwable) {
            // Never let haptics crash gameplay.
        }
    }
}
