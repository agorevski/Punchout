package com.agorevski.haymaker.fight

import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.game.FightEvent
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FightCuesTest {
    private fun cue(e: FightEvent) = FightCues.forEvent(e, "Gus", 3, Random(1))

    @Test fun punchImpactScalesWithDamage() {
        assertEquals(Sfx.PUNCH_LIGHT, FightCues.punchSfx(3f, counter = false, critical = false))
        assertEquals(Sfx.PUNCH_MEDIUM, FightCues.punchSfx(5f, counter = false, critical = false))
        assertEquals(Sfx.PUNCH_HEAVY, FightCues.punchSfx(9f, counter = false, critical = false))
        assertEquals(Sfx.PUNCH_HEAVY, FightCues.punchSfx(2f, counter = false, critical = true))
        assertEquals(Sfx.PUNCH_COUNTER, FightCues.punchSfx(2f, counter = true, critical = false))
        assertEquals(HapticCue.PUNCH_CRITICAL, cue(FightEvent.PlayerPunchLanded(PunchType.HOOK, Hand.LEFT, 9f, counter = true, critical = false)).haptic)
    }

    @Test fun playerWinUsesFanfareButPlayerLossDoesNot() {
        // PLAYER_KO means the PLAYER won.
        val win = cue(FightEvent.FightEnded(FightOutcome.PLAYER_KO)).sfx.map { it.first }
        val loss = cue(FightEvent.FightEnded(FightOutcome.OPPONENT_KO)).sfx.map { it.first }
        assertTrue(Sfx.KO_FANFARE in win)
        assertTrue(Sfx.KO_FANFARE !in loss)
        assertTrue(cue(FightEvent.FightEnded(FightOutcome.OPPONENT_KO)).announce!!.contains("Gus"))
    }

    @Test fun combosEscalate() {
        assertEquals(Sfx.COMBO_2, cue(FightEvent.Combo(2)).sfx.first().first)
        assertEquals(Sfx.COMBO_3, cue(FightEvent.Combo(3)).sfx.first().first)
        assertEquals(Sfx.COMBO_BIG, cue(FightEvent.Combo(5)).sfx.first().first)
        assertNull(cue(FightEvent.Combo(2)).announce)
    }

    @Test fun roundCallsAndCountsInterruptTheAnnouncer() {
        val round = cue(FightEvent.RoundStarted(1))
        assertEquals(Sfx.BELL_START, round.sfx.first().first)
        assertEquals("Round one... Fight!", round.announce)
        assertEquals(AnnouncePriority.HIGH, round.priority)
        assertEquals("Final round! Fight!", cue(FightEvent.RoundStarted(3)).announce)
        val count = cue(FightEvent.CountTick(7))
        assertEquals(Sfx.COUNT_TICK, count.sfx.first().first)
        assertEquals("Seven!", count.announce)
    }

    @Test fun trackingPauseWarns() {
        val c = cue(FightEvent.TrackingPaused("No player"))
        assertEquals(Sfx.TRACKING_LOST, c.sfx.first().first)
        assertEquals(HapticCue.WARNING, c.haptic)
        assertEquals(Sfx.TRACKING_OK, cue(FightEvent.TrackingResumed).sfx.first().first)
    }
}
