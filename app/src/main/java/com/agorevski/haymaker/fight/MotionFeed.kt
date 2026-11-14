package com.agorevski.haymaker.fight

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.MotionUpdate

/**
 * Turns TrackingHub's two lock-free outputs (the latest [MotionUpdate] and the queue of every
 * [CombatEvent]) into the `MotionUpdate?` that `Fight.tick` expects, at render rate (60 fps) while
 * inference runs at ~30 fps:
 *  - every drained event is delivered exactly once (never lost, never duplicated), even if it
 *    arrives on a tick where the latest update is unchanged;
 *  - `null` is returned when nothing new arrived, so the fight engine can detect a stalled camera
 *    feed (it pauses after 300 ms without motion) instead of re-reading a stale update forever.
 *
 * Callers must drain the event queue BEFORE reading the latest update (the producer publishes the
 * update before queueing its events, so the update read afterwards is at least as new as every
 * drained event). Single-threaded (game loop).
 */
class MotionFeed {
    private var lastTimestamp = Long.MIN_VALUE
    private val pending = ArrayList<CombatEvent>()

    fun next(drained: List<CombatEvent>, latest: MotionUpdate?): MotionUpdate? {
        if (drained.isNotEmpty()) pending.addAll(drained)
        if (latest == null) return null
        val fresh = latest.timestampNanos != lastTimestamp
        if (!fresh && pending.isEmpty()) return null
        lastTimestamp = latest.timestampNanos
        val events = if (pending.isEmpty()) emptyList() else ArrayList(pending)
        pending.clear()
        return latest.copy(events = events)
    }

    /** Forget queued events (e.g. stale input from before the fight started). */
    fun reset(currentLatest: MotionUpdate? = null) {
        pending.clear()
        lastTimestamp = currentLatest?.timestampNanos ?: Long.MIN_VALUE
    }
}
