package com.agorevski.haymaker.fight

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MotionFeedTest {
    private fun update(ts: Long, vararg events: CombatEvent) =
        MotionUpdate(ts, events.toList(), DefenseType.NONE, TrackingState.GOOD, emptySet(), emptyList())

    private fun def(ts: Long) = CombatEvent.DefenseStarted(ts, DefenseType.DUCK, 1f)

    @Test fun deliversEachEventExactlyOnceAcrossRenderTicks() {
        val feed = MotionFeed()
        val e1 = def(1); val e2 = def(2); val e3 = def(3)
        val u1 = update(10, e1, e2)
        // Render tick 1: update published, events queued.
        assertEquals(listOf(e1, e2), feed.next(listOf(e1, e2), u1)!!.events)
        // Render tick 2 (no new camera frame): nothing new -> null, so the engine can detect stalls.
        assertNull(feed.next(emptyList(), u1))
        // Event arrives late (queued after we read u1's timestamp): still delivered once with the same update.
        assertEquals(listOf(e3), feed.next(listOf(e3), u1)!!.events)
        assertNull(feed.next(emptyList(), u1))
    }

    @Test fun freshUpdateWithoutEventsIsDeliveredWithEmptyEvents() {
        val feed = MotionFeed()
        feed.next(emptyList(), update(10))
        val out = feed.next(emptyList(), update(43))
        assertNotNull(out)
        assertEquals(0, out!!.events.size)
        assertEquals(43, out.timestampNanos)
    }

    @Test fun eventsBeforeFirstUpdateAreKeptUntilAnUpdateExists() {
        val feed = MotionFeed()
        val e = def(1)
        assertNull(feed.next(listOf(e), null))
        assertEquals(listOf(e), feed.next(emptyList(), update(5))!!.events)
    }

    @Test fun resetDropsStaleInputAndTreatsCurrentUpdateAsSeen() {
        val feed = MotionFeed()
        val u = update(10, def(1))
        feed.next(listOf(def(1)), null)
        feed.reset(u)
        assertNull(feed.next(emptyList(), u))
    }
}
