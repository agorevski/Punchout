package com.agorevski.haymaker.render

import com.agorevski.haymaker.game.FightEvent
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchType
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Where an effect is attached; resolved per render target (phone and external layouts differ). */
enum class Anchor { OPP_HEAD, OPP_BODY, PLAYER_HEAD, SCENE_CENTER, SCENE_TOP }

class SpriteFx(
    val name: String, val anchor: Anchor, var dx: Float, var dy: Float, val scale: Int,
    val frameMs: Int, val lifeMs: Int, val vx: Float = 0f, val vy: Float = 0f, val loop: Boolean = false,
) { var age = 0 }

class TextFx(
    val text: String, val color: Int, val scale: Int, val anchor: Anchor, var dx: Float, var dy: Float,
    val vy: Float, val lifeMs: Int,
) { var age = 0 }

class Bulb(val fx: Float, val fy: Float) { var age = 0 }

/**
 * Game-feel effect state (pure Kotlin, game-loop thread only): sparks, pop-ups, shake, flashes,
 * hit-stop/slow-motion, crowd excitement and flash bulbs. Driven by FightEvents; drawn by
 * [FightRenderer]. [reduceFlashing] removes full-screen white flashes and flash bulbs and softens
 * hit flashes (photosensitivity setting). [quality] 0..2 limits particle counts (adaptive quality).
 */
class FxSystem(private val rng: Random = Random(42)) {
    @Volatile var reduceFlashing = false
    var quality = 2

    val sprites = ArrayList<SpriteFx>()
    val texts = ArrayList<TextFx>()
    val bulbs = ArrayList<Bulb>()

    var shake = 0f; private set
    var shakeX = 0f; private set
    var shakeY = 0f; private set
    /** Full-screen white flash alpha 0..1. */
    var flash = 0f; private set
    /** Red "you got hit" edge vignette 0..1. */
    var hurt = 0f; private set
    var opponentFlashMs = 0; private set
    var blockShieldMs = 0; private set
    var koBurstMs = -1; private set
    var comboCount = 0; private set
    var comboAgeMs = 10_000; private set
    /** Crowd excitement 0..1 (smoothed). */
    var excitement = 0.3f; private set
    private var excitementTarget = 0.3f
    private var freezeMs = 0
    private var slowMs = 0
    private var bulbAcc = 0f
    var timeMs = 0L; private set

    private val maxParticles get() = when (quality) { 0 -> 10; 1 -> 20; else -> 40 }

    fun reset() {
        sprites.clear(); texts.clear(); bulbs.clear()
        shake = 0f; flash = 0f; hurt = 0f; opponentFlashMs = 0; blockShieldMs = 0; koBurstMs = -1
        comboCount = 0; comboAgeMs = 10_000; freezeMs = 0; slowMs = 0
    }

    /** Multiplier for the fight clock: 0 during hit-stop freeze, 0.3 in slow motion, else 1. */
    fun timeScale(): Float = when { freezeMs > 0 -> 0f; slowMs > 0 -> 0.3f; else -> 1f }

    fun setBaseExcitement(v: Float) { excitementTarget = max(excitementTarget * 0.995f, v.coerceIn(0f, 1f)) }

    private fun addSprite(fx: SpriteFx) { if (sprites.size < maxParticles) sprites += fx }
    private fun addText(t: TextFx) { if (texts.size > 6) texts.removeAt(0); texts += t }
    private fun kick(amount: Float) { shake = min(10f, max(shake, amount)) }
    private fun excite(d: Float) { excitementTarget = (excitementTarget + d).coerceIn(0f, 1f) }
    private fun jitter(r: Float) = (rng.nextFloat() * 2 - 1) * r

    fun onEvent(e: FightEvent) {
        when (e) {
            is FightEvent.PlayerPunchLanded -> {
                // Player is seen from behind: his LEFT glove is on screen-left and lands on the screen-left side of the opponent.
                val side = if (e.hand == Hand.LEFT) -1f else 1f
                val reach = when (e.type) { PunchType.HOOK -> 16f; PunchType.UPPERCUT -> 4f; else -> 8f }
                val anchor = if (e.type == PunchType.BODY) Anchor.OPP_BODY else Anchor.OPP_HEAD
                val heavy = e.critical || e.counter || e.damage >= 7.5f
                addSprite(SpriteFx("spark", anchor, side * reach + jitter(3f), jitter(3f), if (heavy) 2 else 1, 45, 180))
                if (heavy) addSprite(SpriteFx(if (rng.nextBoolean()) "pow" else "bam", anchor, side * (reach + 14), -22f, 1, 70, 520, vy = -0.02f))
                if (e.counter) addText(TextFx("COUNTER!", 0xFFFFE040.toInt(), 2, Anchor.OPP_HEAD, 0f, -44f, -0.02f, 900))
                else if (e.critical) addText(TextFx("CRITICAL!", 0xFFFF8040.toInt(), 1, Anchor.OPP_HEAD, side * 24, -36f, -0.03f, 700))
                kick(1.5f + e.damage * (if (heavy) 0.45f else 0.25f))
                opponentFlashMs = if (reduceFlashing) 50 else 90
                excite(if (heavy) 0.12f else 0.04f)
            }
            is FightEvent.PlayerPunchBlocked -> {
                addSprite(SpriteFx("block", Anchor.OPP_HEAD, (if (e.hand == Hand.LEFT) -8f else 8f), 6f, 1, 50, 200))
            }
            is FightEvent.PlayerPunchWhiffed -> {
                addSprite(SpriteFx("whoosh", Anchor.OPP_HEAD, if (e.hand == Hand.LEFT) -18f else 18f, 0f, 1, 60, 180))
            }
            is FightEvent.OpponentPunchLanded -> {
                addSprite(SpriteFx("spark", Anchor.PLAYER_HEAD, jitter(8f), jitter(4f), if (e.heavy) 2 else 1, 45, 180))
                if (e.heavy) addSprite(SpriteFx("bam", Anchor.PLAYER_HEAD, jitter(10f), -30f, 1, 70, 500, vy = -0.02f))
                kick(3f + e.damage * (if (e.heavy) 0.4f else 0.2f))
                hurt = if (e.heavy) 1f else 0.6f
                excite(0.06f)
            }
            is FightEvent.OpponentPunchBlocked -> {
                addSprite(SpriteFx("block", Anchor.PLAYER_HEAD, 0f, -6f, 2, 50, 220))
                blockShieldMs = 220
                kick(1.2f)
                addText(TextFx("BLOCK", 0xFF80D0FF.toInt(), 1, Anchor.PLAYER_HEAD, 0f, -34f, -0.03f, 500))
            }
            is FightEvent.OpponentPunchDodged -> {
                addSprite(SpriteFx("whoosh", Anchor.PLAYER_HEAD, jitter(16f), -10f, 2, 55, 200))
                addText(TextFx(if (e.perfect) "PERFECT DODGE!" else "DODGE!", if (e.perfect) 0xFF60FFB0.toInt() else 0xFFFFFFFF.toInt(),
                    if (e.perfect) 2 else 1, Anchor.PLAYER_HEAD, 0f, -40f, -0.03f, 650))
                excite(if (e.perfect) 0.1f else 0.04f)
            }
            is FightEvent.Combo -> {
                comboCount = e.count; comboAgeMs = 0
                excite(0.04f * e.count)
            }
            is FightEvent.Knockdown -> {
                freezeMs = 160; slowMs = 900
                if (!reduceFlashing) flash = 0.85f
                kick(7f)
                repeat(if (quality > 0) 6 else 3) { i ->
                    addSprite(SpriteFx("star", if (e.playerDown) Anchor.PLAYER_HEAD else Anchor.OPP_HEAD, jitter(26f), jitter(12f) - 8f, 1, 90, 900 + i * 60,
                        vx = jitter(0.05f), vy = -0.03f - rng.nextFloat() * 0.03f))
                }
                if (!e.playerDown) addSprite(SpriteFx("dust", Anchor.OPP_BODY, 0f, 40f, 2, 90, 400))
                excitementTarget = 1f
                if (!reduceFlashing) repeat(10) { bulbs += Bulb(rng.nextFloat(), rng.nextFloat()) }
            }
            is FightEvent.GotUp -> excite(0.2f)
            is FightEvent.FightEnded -> {
                if (e.outcome.playerWon) {
                    koBurstMs = 0; freezeMs = 200; slowMs = 1200
                    if (!reduceFlashing) flash = 1f
                    kick(8f)
                    excitementTarget = 1f
                }
            }
            is FightEvent.RoundStarted -> { comboCount = 0 }
            else -> Unit
        }
    }

    /** Advance by real (unscaled) frame time. */
    fun update(dtMs: Int) {
        timeMs += dtMs
        if (freezeMs > 0) freezeMs -= dtMs else if (slowMs > 0) slowMs -= dtMs
        // Effects keep animating at a slowed pace during hit-stop for a "freeze frame" feel.
        val fxDt = if (freezeMs > 0) 0 else if (slowMs > 0) max(1, dtMs / 2) else dtMs
        sprites.removeAll { s -> s.age += fxDt; s.dx += s.vx * fxDt; s.dy += s.vy * fxDt; s.age >= s.lifeMs }
        texts.removeAll { t -> t.age += fxDt; t.dy += t.vy * fxDt; t.age >= t.lifeMs }
        shake = max(0f, shake - dtMs * 0.03f)
        shakeX = if (shake > 0.2f) jitter(shake) else 0f
        shakeY = if (shake > 0.2f) jitter(shake * 0.6f) else 0f
        flash = max(0f, flash - dtMs / 220f)
        hurt = max(0f, hurt - dtMs / 380f)
        opponentFlashMs = max(0, opponentFlashMs - dtMs)
        blockShieldMs = max(0, blockShieldMs - dtMs)
        if (koBurstMs >= 0) koBurstMs += dtMs
        comboAgeMs += dtMs
        excitementTarget = max(0.15f, excitementTarget - dtMs * 0.00005f)
        excitement += (excitementTarget - excitement) * min(1f, dtMs / 400f)
        // Camera flash bulbs in the crowd, more as the fight heats up.
        bulbs.removeAll { b -> b.age += dtMs; b.age > 140 }
        if (!reduceFlashing && quality > 0) {
            bulbAcc += dtMs / 1000f * (excitement * excitement * (if (quality == 2) 7f else 3f))
            while (bulbAcc >= 1f) { bulbAcc -= 1f; if (bulbs.size < 12) bulbs += Bulb(rng.nextFloat(), rng.nextFloat()) }
        } else bulbAcc = 0f
    }
}
