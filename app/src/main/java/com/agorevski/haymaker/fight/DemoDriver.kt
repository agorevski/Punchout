package com.agorevski.haymaker.fight

import com.agorevski.haymaker.game.FightPhase
import com.agorevski.haymaker.game.FightSnapshot
import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.Motion
import com.agorevski.haymaker.motion.MotionEngine
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.synthetic.SyntheticBoxer
import com.agorevski.haymaker.pixelart.OpponentPose
import kotlin.random.Random

/**
 * DEBUG-ONLY QA harness (`--ez demo true`, honoured only when BuildConfig.DEBUG): a synthetic boxer
 * (from :motion's test tooling) "plays" the fight in real time. Its synthetic PoseFrames go through
 * a real :motion engine, so the fight receives genuine MotionUpdates exactly like camera input.
 * It reacts to telegraphs (mostly correctly) and throws punches otherwise. Not a touch control.
 */
class DemoDriver(seed: Long = 11L) {
    private val rng = Random(seed)
    private val engine: MotionEngine = Motion.createEngine(CalibrationProfile())
    private var boxer = newBoxer(1_000_000_000L)
    private var idx = 0
    private var offset: Long? = null
    private var handledTelegraphAt = -1L
    private var lastProgress = 0f
    private var lastName: String? = null
    private var telegraphSerial = 0L

    var lastFrame: PoseFrame? = null; private set
    var lastUpdate: MotionUpdate? = null; private set

    private fun newBoxer(start: Long) = SyntheticBoxer(
        SyntheticBoxer.Config(imageWidth = 480, imageHeight = 640, startNanos = start, noiseXY = 0.0015f, sloppiness = 0.2f),
        rng.nextLong(),
    )

    /** Feed every synthetic frame due by [nowNanos]; returns the merged update (or null if none). */
    fun step(nowNanos: Long, snap: FightSnapshot?): MotionUpdate? {
        if (offset == null) {
            boxer.idle(1000)
            offset = nowNanos - boxer.config.startNanos
        }
        val off = offset!!
        var guard = 0
        while (idx >= boxer.frames.size && guard++ < 4) plan(snap)
        var last: MotionUpdate? = null
        var events: ArrayList<CombatEvent>? = null
        while (idx < boxer.frames.size && boxer.frames[idx].timestampNanos + off <= nowNanos) {
            val fr = boxer.frames[idx++]
            lastFrame = fr
            val u = engine.process(fr)
            if (u.events.isNotEmpty()) (events ?: ArrayList<CombatEvent>().also { events = it }).addAll(u.events)
            last = u
            if (idx >= boxer.frames.size) plan(snap)
        }
        if (last == null) return null
        lastUpdate = last
        return last.copy(events = events ?: emptyList())
    }

    private fun plan(snap: FightSnapshot?) {
        // Keep the frame history bounded: hand over to a fresh boxer every ~20 s of motion.
        if (boxer.frames.size > 600 && idx >= boxer.frames.size) {
            boxer = newBoxer(boxer.timeNanos)
            idx = 0
        }
        val b = boxer
        if (snap == null) { b.idle(150); return }
        when (snap.phase) {
            FightPhase.FIGHTING -> fightingMove(b, snap)
            FightPhase.KNOCKDOWN_COUNT -> {
                val playerDown = snap.opponentPose == OpponentPose.TAUNT && snap.player.knockdownsThisRound > 0
                if (playerDown && (snap.countdownNumber ?: 0) >= 2) b.punch(if (rng.nextBoolean()) b.lead else b.rear, PunchType.JAB) else b.idle(150)
            }
            else -> b.idle(150)
        }
    }

    private fun fightingMove(b: SyntheticBoxer, snap: FightSnapshot) {
        val t = snap.telegraph
        if (t != null) {
            if (t.attackName != lastName || t.progress < lastProgress - 0.2f) telegraphSerial++
            lastName = t.attackName; lastProgress = t.progress
            if (handledTelegraphAt != telegraphSerial) {
                if (t.progress < 0.45f) { b.hold(50); return }
                handledTelegraphAt = telegraphSerial
                if (rng.nextFloat() < 0.18f) { b.hold(300); return } // sometimes eat one, for realism
                val n = t.attackName.lowercase()
                val def = when {
                    "sweep" in n || (t.side == null && !t.low) -> DefenseType.DUCK
                    t.side == Hand.RIGHT -> DefenseType.SLIP_RIGHT
                    else -> DefenseType.SLIP_LEFT
                }
                b.defense(def, holdMs = 650)
                return
            }
        } else lastName = null
        val type = when (rng.nextInt(100)) {
            in 0 until 32 -> PunchType.JAB
            in 32 until 56 -> PunchType.CROSS
            in 56 until 76 -> PunchType.HOOK
            in 76 until 88 -> PunchType.UPPERCUT
            else -> PunchType.BODY
        }
        val hand = when (type) {
            PunchType.JAB -> b.lead
            PunchType.CROSS -> b.rear
            else -> if (rng.nextBoolean()) Hand.LEFT else Hand.RIGHT
        }
        b.punch(hand, type)
        b.idle(40L + rng.nextLong(160))
    }
}
