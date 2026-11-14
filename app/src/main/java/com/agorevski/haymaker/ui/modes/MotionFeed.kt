package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.tracking.TrackingHub

/**
 * Per-tick motion input for menu-owned game loops (drills, tutorial, recognition test).
 * Combines the latest continuous state with ALL events since the previous tick (no conflation).
 * Missing/stale motion (camera not running, engine stalled) is reported as LOST so timers pause.
 */
class MotionFeed(private val staleMs: Long = 400) {
    init { TrackingHub.drainEvents() }

    fun next(nowNanos: Long = System.nanoTime()): MotionUpdate = compose(TrackingHub.latestMotion(), TrackingHub.drainEvents(), nowNanos, staleMs)

    companion object {
        fun compose(latest: MotionUpdate?, events: List<CombatEvent>, nowNanos: Long, staleMs: Long): MotionUpdate =
            if (latest == null || nowNanos - latest.timestampNanos > staleMs * 1_000_000L) {
                MotionUpdate(nowNanos, emptyList(), DefenseType.NONE, TrackingState.LOST, latest?.issues?.ifEmpty { null } ?: setOf(TrackingIssue.NO_PERSON), emptyList())
            } else {
                latest.copy(events = events)
            }
    }
}
