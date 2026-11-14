package com.agorevski.haymaker.fight

import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.game.FightEvent
import com.agorevski.haymaker.game.FightOutcome
import kotlin.random.Random

enum class HapticCue { PUNCH, PUNCH_CRITICAL, BLOCKED, HIT, HIT_HEAVY, KNOCKDOWN, WARNING }

/** Announcer priority: HIGH lines interrupt (round calls, knockdowns, counts, results); LOW lines are dropped when busy. */
enum class AnnouncePriority { LOW, HIGH }

data class Cue(
    val sfx: List<Pair<Sfx, Float>> = emptyList(),
    val haptic: HapticCue? = null,
    val haptStrength: Float = 0.6f,
    val announce: String? = null,
    val priority: AnnouncePriority = AnnouncePriority.LOW,
)

/**
 * Pure mapping FightEvent -> sound effects, haptics and announcer lines (all lines original).
 * Kept free of Android types so it can be unit-tested; the session dispatches the [Cue]s.
 */
object FightCues {
    const val LIGHT_DAMAGE = 4f
    const val HEAVY_DAMAGE = 7.5f

    fun punchSfx(damage: Float, counter: Boolean, critical: Boolean): Sfx = when {
        counter -> Sfx.PUNCH_COUNTER
        critical || damage >= HEAVY_DAMAGE -> Sfx.PUNCH_HEAVY
        damage >= LIGHT_DAMAGE -> Sfx.PUNCH_MEDIUM
        else -> Sfx.PUNCH_LIGHT
    }

    fun forEvent(e: FightEvent, opponentName: String, maxRounds: Int, rng: Random = Random.Default): Cue = when (e) {
        is FightEvent.PlayerPunchLanded -> {
            val sfx = buildList {
                add(punchSfx(e.damage, e.counter, e.critical) to 1f)
                if (e.counter) add(Sfx.PUNCH_HEAVY to 0.6f)
                if (e.critical || e.counter) add(Sfx.CROWD_OOH to 0.5f)
            }
            Cue(
                sfx, if (e.critical || e.counter) HapticCue.PUNCH_CRITICAL else HapticCue.PUNCH,
                haptStrength = (e.damage / 10f).coerceIn(0.25f, 1f),
                announce = if (e.counter && rng.nextFloat() < 0.35f) pick(rng, "Counter!", "Right on the button!", "Timing, baby!") else null,
            )
        }
        is FightEvent.PlayerPunchBlocked -> Cue(listOf(Sfx.BLOCK to 0.8f), HapticCue.BLOCKED)
        is FightEvent.PlayerPunchWhiffed -> Cue(listOf(Sfx.WHIFF to 0.7f))
        is FightEvent.OpponentAttackStarted -> Cue(listOf(Sfx.TELEGRAPH to if (e.isSignature) 1f else 0.55f),
            announce = if (e.isSignature && rng.nextFloat() < 0.5f) pick(rng, "Here comes the big one!", "Look out!", "Uh oh, watch this!") else null)
        is FightEvent.OpponentPunchLanded -> if (e.heavy) {
            Cue(listOf(Sfx.PLAYER_HIT_HEAVY to 1f, Sfx.CROWD_OOH to 0.6f), HapticCue.HIT_HEAVY,
                announce = if (rng.nextFloat() < 0.3f) pick(rng, "Ooh, that one stung!", "Big shot lands!") else null)
        } else Cue(listOf(Sfx.PLAYER_HIT to 0.9f), HapticCue.HIT)
        is FightEvent.OpponentPunchBlocked -> Cue(listOf(Sfx.BLOCK to 1f), HapticCue.BLOCKED)
        is FightEvent.OpponentPunchDodged -> Cue(
            buildList { add(Sfx.DODGE to 0.9f); if (e.perfect) add(Sfx.CROWD_CHEER to 0.35f) },
            announce = if (e.perfect && rng.nextFloat() < 0.2f) pick(rng, "Slick!", "Can't hit what you can't see!", "Matrix moves!") else null,
        )
        is FightEvent.Combo -> Cue(
            buildList {
                add(when { e.count >= 4 -> Sfx.COMBO_BIG; e.count == 3 -> Sfx.COMBO_3; else -> Sfx.COMBO_2 } to 0.8f)
                if (e.count >= 5) add(Sfx.CROWD_CHEER to 0.7f)
            },
            announce = when {
                e.count >= 6 -> pick(rng, "Unbelievable flurry!", "Somebody stop this!", "He's on fire!")
                e.count == 4 -> pick(rng, "What a combination!", "Beautiful combination!", "One-two, three-four!")
                else -> null
            },
        )
        is FightEvent.Knockdown -> Cue(
            listOf(Sfx.KNOCKDOWN to 1f, Sfx.CROWD_ROAR to 0.9f), HapticCue.KNOCKDOWN,
            announce = if (e.playerDown) pick(rng, "You're down! Get up, champ!", "Down goes the challenger!", "Timber! Shake it off!")
            else pick(rng, "Down goes $opponentName!", "$opponentName hits the canvas!", "Timber! $opponentName is down!"),
            priority = AnnouncePriority.HIGH,
        )
        is FightEvent.CountTick -> Cue(listOf(Sfx.COUNT_TICK to 1f), announce = countWord(e.number), priority = AnnouncePriority.HIGH)
        is FightEvent.GotUp -> Cue(listOf(Sfx.CROWD_CHEER to 0.8f),
            announce = if (e.player) pick(rng, "You're back up!", "The challenger beats the count!") else pick(rng, "$opponentName beats the count!", "He's up! Can you believe it?"))
        is FightEvent.RoundStarted -> Cue(listOf(Sfx.BELL_START to 1f),
            announce = if (e.round == maxRounds && maxRounds > 1) "Final round! Fight!" else "Round ${numberWord(e.round)}... Fight!",
            priority = AnnouncePriority.HIGH)
        is FightEvent.RoundEnded -> Cue(listOf(Sfx.BELL_END to 1f), announce = "That's the bell!")
        is FightEvent.Taunt -> Cue(listOf(Sfx.CROWD_OOH to 0.35f))
        is FightEvent.FightEnded -> when (e.outcome) {
            FightOutcome.PLAYER_KO -> Cue(listOf(Sfx.BELL_END to 1f, Sfx.KO_FANFARE to 1f, Sfx.CROWD_ROAR to 1f), HapticCue.KNOCKDOWN,
                announce = "K.O.! It's all over! What a knockout!", priority = AnnouncePriority.HIGH)
            FightOutcome.PLAYER_TKO -> Cue(listOf(Sfx.BELL_END to 1f, Sfx.KO_FANFARE to 1f, Sfx.CROWD_ROAR to 1f), HapticCue.KNOCKDOWN,
                announce = "T.K.O.! The referee waves it off!", priority = AnnouncePriority.HIGH)
            FightOutcome.OPPONENT_KO -> Cue(listOf(Sfx.BELL_END to 1f, Sfx.CROWD_OOH to 1f), HapticCue.KNOCKDOWN,
                announce = "Lights out! $opponentName wins by knockout!", priority = AnnouncePriority.HIGH)
            FightOutcome.OPPONENT_TKO -> Cue(listOf(Sfx.BELL_END to 1f, Sfx.CROWD_OOH to 1f), HapticCue.KNOCKDOWN,
                announce = "That's a T.K.O.! $opponentName takes it!", priority = AnnouncePriority.HIGH)
            FightOutcome.DRAW -> Cue(listOf(Sfx.BELL_END to 1f, Sfx.CROWD_CHEER to 0.6f),
                announce = "Time! This one goes down as a draw!", priority = AnnouncePriority.HIGH)
            else -> Cue(listOf(Sfx.BELL_END to 1f))
        }
        is FightEvent.TrackingPaused -> Cue(listOf(Sfx.TRACKING_LOST to 1f), HapticCue.WARNING)
        FightEvent.TrackingResumed -> Cue(listOf(Sfx.TRACKING_OK to 1f))
    }

    fun numberWord(n: Int): String = when (n) {
        1 -> "one"; 2 -> "two"; 3 -> "three"; 4 -> "four"; 5 -> "five"; 6 -> "six"
        7 -> "seven"; 8 -> "eight"; 9 -> "nine"; 10 -> "ten"; 11 -> "eleven"; 12 -> "twelve"
        else -> n.toString()
    }

    private fun countWord(n: Int): String = numberWord(n).replaceFirstChar { it.uppercase() } + "!"

    private fun pick(rng: Random, vararg lines: String): String = lines[rng.nextInt(lines.size)]
}
