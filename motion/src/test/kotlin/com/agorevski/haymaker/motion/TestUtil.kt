package com.agorevski.haymaker.motion

import com.agorevski.haymaker.motion.engine.GeometricMotionEngine
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer

/** Shared helpers for motion tests. */
object TestUtil {
    fun run(engine: MotionEngine, frames: List<PoseFrame>): List<MotionUpdate> = frames.map { engine.process(it) }

    fun events(updates: List<MotionUpdate>): List<CombatEvent> = updates.flatMap { it.events }

    fun punches(updates: List<MotionUpdate>): List<CombatEvent.Punch> = events(updates).filterIsInstance<CombatEvent.Punch>()

    fun defenses(updates: List<MotionUpdate>): List<CombatEvent.DefenseStarted> =
        events(updates).filterIsInstance<CombatEvent.DefenseStarted>()

    fun boxer(cfg: SyntheticBoxer.Config = SyntheticBoxer.Config(), seed: Long = 7L, warmupMs: Long = 1500): SyntheticBoxer =
        SyntheticBoxer(cfg, seed).apply { idle(warmupMs) }

    fun engine(): GeometricMotionEngine = GeometricMotionEngine()
}
