package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.BoxerLook

/** Synthetic motion feed for tests: builds MotionUpdates on a monotonic clock. */
class Feed(val fight: Fight) {
    var nanos = 1_000_000_000L
    val allEvents = mutableListOf<FightEvent>()

    fun punch(type: PunchType, hand: Hand = Hand.LEFT, target: PunchTarget = if (type == PunchType.BODY) PunchTarget.BODY else PunchTarget.HEAD, q: Float = 0.9f) =
        CombatEvent.Punch(nanos, hand, type, target, q, q, q, q, 0.95f, nanos - 150_000_000, 40f)

    fun update(defense: DefenseType = DefenseType.NONE, tracking: TrackingState = TrackingState.GOOD,
               events: List<CombatEvent> = emptyList(), issues: Set<TrackingIssue> = emptySet()) =
        MotionUpdate(nanos, events, defense, tracking, issues, emptyList())

    fun step(dt: Long = 16, defense: DefenseType = DefenseType.NONE, tracking: TrackingState = TrackingState.GOOD,
             events: List<CombatEvent> = emptyList(), issues: Set<TrackingIssue> = emptySet()): List<FightEvent> {
        nanos += dt * 1_000_000
        val ev = fight.tick(dt, update(defense, tracking, events, issues))
        allEvents += ev
        return ev
    }

    fun stepNull(dt: Long = 16): List<FightEvent> {
        nanos += dt * 1_000_000
        val ev = fight.tick(dt, null)
        allEvents += ev
        return ev
    }

    fun run(ms: Long, defense: DefenseType = DefenseType.NONE, tracking: TrackingState = TrackingState.GOOD): List<FightEvent> {
        val out = mutableListOf<FightEvent>()
        var t = 0L
        while (t < ms) { out += step(16, defense, tracking); t += 16 }
        return out
    }

    fun runUntil(maxMs: Long = 600_000, cond: (FightSnapshot) -> Boolean): Boolean {
        var t = 0L
        while (t < maxMs) {
            if (cond(fight.snapshot())) return true
            step(); t += 16
        }
        return cond(fight.snapshot())
    }

    fun toFighting() {
        fight.skip() // intro
        fight.skip() // round start
        check(fight.snapshot().phase == FightPhase.FIGHTING)
    }
}

object TestFights {
    val gus get() = OpponentRoster.byId("gus_pemberton")!!

    fun config(
        opponent: OpponentProfile = gus.profile,
        difficulty: Difficulty = Difficulty.NORMAL,
        rounds: Int = 3,
        roundLengthMs: Long = 120_000,
        seed: Long = 42,
        behavior: OpponentBehavior? = null,
    ) = FightConfig(opponent, BoxerLook(), difficulty, GameMode.EXHIBITION, rounds, roundLengthMs, seed, behavior)

    /** One-attack test behavior with a fixed rhythm. */
    fun single(attack: AttackDef, maxHealth: Float = 100f, defense: DefenseProfile = DefenseProfile(GuardStance.HIGH, 0f, 0f, 0f, flurryLimit = 99),
               getUps: Int = 2, idle: Long = 1000) =
        OpponentBehavior("test_${attack.id}", maxHealth, listOf(attack, attack.copy(id = "sig", signature = true)),
            listOf(AttackPattern("p", listOf(AttackStep(attack.id)))), idle, idle, defense,
            taunt = TauntProfile(0f, onPlayerWhiff = 0f), getUps = getUps)

    /** Behavior that never attacks (huge idle) and never defends. */
    fun punchingBag(maxHealth: Float = 30f, getUps: Int = 2) = single(Attacks.jab(Hand.LEFT), maxHealth, getUps = getUps, idle = 10_000_000)
}
