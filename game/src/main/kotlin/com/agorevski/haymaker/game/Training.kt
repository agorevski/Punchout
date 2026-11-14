package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingState
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

enum class DrillType { PUNCH, DEFENSE, COMBO, REACTION, TIMING, FREE }

/** What the player is asked to do. */
sealed interface DrillPrompt {
    val label: String

    data class ThrowPunch(val type: PunchType, val hand: Hand? = null) : DrillPrompt {
        override val label: String get() = (hand?.let { "${it.name} " } ?: "") + type.name
    }

    data class Defend(val accepted: Set<DefenseType>, override val label: String) : DrillPrompt

    data class ThrowCombo(val sequence: List<PunchType>) : DrillPrompt {
        override val label: String get() = sequence.joinToString(" - ") { it.name }
    }

    /** Throw any punch exactly on the beat (beat lands at the end of the lead-in). */
    data class OnBeat(val leadInMs: Long) : DrillPrompt {
        override val label: String get() = "ON THE BEAT"
    }
}

data class DrillDefinition(
    val id: String,
    val name: String,
    val description: String,
    val type: DrillType,
    val durationMs: Long,
    val prompts: List<DrillPrompt>,
    /** Time allowed to respond to each prompt. */
    val windowMs: Long = 2000,
    /** Pause between prompts; REACTION drills randomize between restMinMs..restMaxMs. */
    val restMinMs: Long = 600,
    val restMaxMs: Long = 600,
    val randomOrder: Boolean = false,
)

object Drills {
    private fun d(set: Set<DefenseType>, l: String) = DrillPrompt.Defend(set, l)
    private val slipL = d(setOf(DefenseType.SLIP_LEFT), "SLIP LEFT")
    private val slipR = d(setOf(DefenseType.SLIP_RIGHT), "SLIP RIGHT")
    private val duck = d(setOf(DefenseType.DUCK), "DUCK")
    private val high = d(setOf(DefenseType.HIGH_GUARD), "HIGH GUARD")
    private val bodyG = d(setOf(DefenseType.BODY_GUARD), "BODY GUARD")
    private val weaveL = d(setOf(DefenseType.WEAVE_LEFT), "WEAVE LEFT")
    private val weaveR = d(setOf(DefenseType.WEAVE_RIGHT), "WEAVE RIGHT")

    val all: List<DrillDefinition> = listOf(
        DrillDefinition("jab_drill", "Jab Factory", "Throw jabs with either hand as prompted. Snap them out and back.", DrillType.PUNCH, 45_000,
            listOf(DrillPrompt.ThrowPunch(PunchType.JAB, Hand.LEFT), DrillPrompt.ThrowPunch(PunchType.JAB, Hand.RIGHT)), 1800, randomOrder = true),
        DrillDefinition("power_drill", "Power Shots", "Crosses, hooks and uppercuts. Rotate those hips!", DrillType.PUNCH, 60_000,
            listOf(DrillPrompt.ThrowPunch(PunchType.CROSS), DrillPrompt.ThrowPunch(PunchType.HOOK), DrillPrompt.ThrowPunch(PunchType.UPPERCUT)), 2000, randomOrder = true),
        DrillDefinition("body_drill", "Body Work", "Dig to the body. Bend the knees, not the back.", DrillType.PUNCH, 45_000,
            listOf(DrillPrompt.ThrowPunch(PunchType.BODY, Hand.LEFT), DrillPrompt.ThrowPunch(PunchType.BODY, Hand.RIGHT)), 2000, randomOrder = true),
        DrillDefinition("slip_drill", "Slip 'n' Slide", "Slip left and right as called.", DrillType.DEFENSE, 45_000,
            listOf(slipL, slipR), 1500, randomOrder = true),
        DrillDefinition("guard_drill", "Shell Game", "High guard or body guard — react to the call.", DrillType.DEFENSE, 45_000,
            listOf(high, bodyG), 1500, randomOrder = true),
        DrillDefinition("full_defense", "Full Defense", "Slips, ducks, weaves and guards, all mixed up.", DrillType.DEFENSE, 60_000,
            listOf(slipL, slipR, duck, high, bodyG, weaveL, weaveR), 1500, randomOrder = true),
        DrillDefinition("combo_12", "The One-Two", "Jab then cross. The bread and butter.", DrillType.COMBO, 45_000,
            listOf(DrillPrompt.ThrowCombo(listOf(PunchType.JAB, PunchType.CROSS))), 2500),
        DrillDefinition("combo_123", "One-Two-Hook", "Jab, cross, hook. Finish strong.", DrillType.COMBO, 60_000,
            listOf(DrillPrompt.ThrowCombo(listOf(PunchType.JAB, PunchType.CROSS, PunchType.HOOK)),
                DrillPrompt.ThrowCombo(listOf(PunchType.JAB, PunchType.BODY, PunchType.HOOK))), 3000),
        DrillDefinition("combo_master", "Combo Master", "Long strings. Breathe!", DrillType.COMBO, 75_000,
            listOf(DrillPrompt.ThrowCombo(listOf(PunchType.JAB, PunchType.JAB, PunchType.CROSS, PunchType.HOOK)),
                DrillPrompt.ThrowCombo(listOf(PunchType.BODY, PunchType.HOOK, PunchType.UPPERCUT, PunchType.CROSS))), 4000, randomOrder = true),
        DrillDefinition("reaction", "Lightning Reflexes", "Prompts appear at random times. React as fast as you can.", DrillType.REACTION, 45_000,
            listOf(DrillPrompt.ThrowPunch(PunchType.JAB), slipL, slipR, duck), 1200, restMinMs = 700, restMaxMs = 2500, randomOrder = true),
        DrillDefinition("timing", "Metronome", "Punch exactly on the beat.", DrillType.TIMING, 45_000,
            listOf(DrillPrompt.OnBeat(1000)), 1400, restMinMs = 300, restMaxMs = 300),
        DrillDefinition("free", "Free Practice", "No prompts, no pressure. Hit the bag and watch your numbers.", DrillType.FREE, 120_000, emptyList()),
    )

    fun byId(id: String): DrillDefinition? = all.firstOrNull { it.id == id }
}

sealed interface DrillEvent {
    data class PromptShown(val prompt: DrillPrompt) : DrillEvent
    data class Success(val prompt: DrillPrompt?, val reactionMs: Long, val points: Int, val feedback: String) : DrillEvent
    data class Miss(val prompt: DrillPrompt, val reason: String) : DrillEvent
    data class Paused(val reason: String) : DrillEvent
    data object Resumed : DrillEvent
    data class Finished(val result: DrillResult) : DrillEvent
}

data class DrillSnapshot(
    val drill: DrillDefinition,
    val timeLeftMs: Long,
    val prompt: DrillPrompt?,
    /** 0..1 elapsed fraction of the current prompt's window (for timing bars). */
    val promptProgress: Float,
    val comboProgress: Int,
    val score: Int,
    val hits: Int,
    val misses: Int,
    val streak: Int,
    val feedback: String?,
    val paused: Boolean,
    val pauseReason: String?,
    val finished: Boolean,
)

@Serializable
data class DrillResult(
    val drillId: String,
    val score: Int,
    val hits: Int,
    val misses: Int,
    val accuracy: Float,
    val avgReactionMs: Int?,
    val bestStreak: Int,
    val punchCounts: Map<String, Int>,
    val durationMs: Long,
)

/**
 * Training drill engine. Consumes MotionUpdates like the fight engine. Tracking loss pauses the
 * drill (no misses counted) and resumes after 1 s of stable tracking. Deterministic given seed.
 */
class DrillSession(val drill: DrillDefinition, seed: Long = 0) {
    companion object {
        const val RESUME_STABLE_MS = 1000L
        const val BEAT_TOLERANCE_MS = 200L
    }

    private val rng = Random(seed)
    private var elapsed = 0L
    private var promptIndex = 0
    private var prompt: DrillPrompt? = null
    private var promptMs = 0L
    private var restLeft = 800L
    private var comboProgress = 0
    private var score = 0
    private var hits = 0
    private var misses = 0
    private var streak = 0
    private var bestStreak = 0
    private val reactions = mutableListOf<Long>()
    private val punchCounts = mutableMapOf<String, Int>()
    private var feedback: String? = null
    private var feedbackMs = 0L
    private var paused = false
    private var pauseReason: String? = null
    private var stableMs = 0L
    private var finished = false
    private var events = mutableListOf<DrillEvent>()

    val isFinished: Boolean get() = finished

    fun tick(dtMs: Long, motion: MotionUpdate?): List<DrillEvent> {
        events = mutableListOf()
        if (finished) return events
        if (handlePause(dtMs, motion)) return events
        elapsed += dtMs
        if (feedbackMs > 0) { feedbackMs -= dtMs; if (feedbackMs <= 0) feedback = null }
        motion?.events?.forEach { e -> if (e is CombatEvent.Punch) punchCounts[e.type.name] = (punchCounts[e.type.name] ?: 0) + 1 }

        if (drill.type == DrillType.FREE) {
            motion?.events?.forEach { e ->
                if (e is CombatEvent.Punch) {
                    val pts = (DamageModel.quality(e) * 100).toInt()
                    score += pts; hits++
                    streak++; bestStreak = maxOf(bestStreak, streak)
                    say("${e.type.name} +$pts")
                    events += DrillEvent.Success(null, 0, pts, "${e.type.name}!")
                }
            }
        } else {
            val p = prompt
            if (p == null) {
                restLeft -= dtMs
                if (restLeft <= 0) showNextPrompt()
            } else {
                promptMs += dtMs
                evaluate(p, motion)
                val current = prompt
                if (current != null && current === p && promptMs >= windowFor(p)) miss(p, "Too slow")
            }
        }
        if (elapsed >= drill.durationMs) finish()
        return events
    }

    private fun handlePause(dt: Long, motion: MotionUpdate?): Boolean {
        val lost = motion != null && motion.tracking == TrackingState.LOST
        if (!paused && lost) {
            paused = true
            stableMs = 0
            pauseReason = if (motion!!.issues.isEmpty()) "Tracking lost" else motion.issues.joinToString(" • ") { issueText(it) }
            events += DrillEvent.Paused(pauseReason!!)
            // Current prompt is voided, never counted as a miss.
            prompt = null
            restLeft = 800
            return true
        }
        if (paused) {
            if (motion != null && !lost) stableMs += dt else if (lost) stableMs = 0
            if (stableMs >= RESUME_STABLE_MS) {
                paused = false
                pauseReason = null
                events += DrillEvent.Resumed
            }
            return true
        }
        return false
    }

    private fun windowFor(p: DrillPrompt): Long = when (p) {
        is DrillPrompt.OnBeat -> p.leadInMs + BEAT_TOLERANCE_MS
        else -> drill.windowMs
    }

    private fun showNextPrompt() {
        if (drill.prompts.isEmpty()) return
        val next = if (drill.randomOrder) drill.prompts[rng.nextInt(drill.prompts.size)] else drill.prompts[promptIndex % drill.prompts.size]
        promptIndex++
        prompt = next
        promptMs = 0
        comboProgress = 0
        events += DrillEvent.PromptShown(next)
    }

    private fun evaluate(p: DrillPrompt, motion: MotionUpdate?) {
        if (motion == null) return
        when (p) {
            is DrillPrompt.ThrowPunch -> motion.events.filterIsInstance<CombatEvent.Punch>().firstOrNull()?.let { e ->
                if (e.type == p.type && (p.hand == null || p.hand == e.hand)) success(p, e, 100)
                else miss(p, "Wrong punch: ${e.type.name}")
            }
            is DrillPrompt.Defend -> {
                val started = motion.events.filterIsInstance<CombatEvent.DefenseStarted>().map { it.type }
                if (started.any { it in p.accepted } || motion.defense in p.accepted) success(p, null, 100)
            }
            is DrillPrompt.ThrowCombo -> motion.events.filterIsInstance<CombatEvent.Punch>().forEach { e ->
                if (prompt !== p) return@forEach
                if (e.type == p.sequence[comboProgress]) {
                    comboProgress++
                    if (comboProgress >= p.sequence.size) success(p, e, 100 + 50 * p.sequence.size)
                } else {
                    comboProgress = if (e.type == p.sequence[0]) 1 else 0
                    say("Restart the combo")
                }
            }
            is DrillPrompt.OnBeat -> motion.events.filterIsInstance<CombatEvent.Punch>().firstOrNull()?.let {
                val off = promptMs - p.leadInMs
                if (abs(off) <= BEAT_TOLERANCE_MS) {
                    val pts = 100 + ((BEAT_TOLERANCE_MS - abs(off)) * 100 / BEAT_TOLERANCE_MS).toInt()
                    success(p, null, pts, if (abs(off) <= 50) "PERFECT!" else if (off < 0) "Slightly early" else "Slightly late")
                } else miss(p, if (off < 0) "Too early" else "Too late")
            }
        }
    }

    private fun success(p: DrillPrompt, punch: CombatEvent.Punch?, base: Int, fb: String? = null) {
        val reaction = promptMs
        val speedBonus = if (p is DrillPrompt.OnBeat) 0 else ((drill.windowMs - reaction).coerceAtLeast(0) * 100 / drill.windowMs).toInt()
        val qualityBonus = punch?.let { ((DamageModel.quality(it) - DamageModel.MIN_QUALITY) * 100).toInt() } ?: 0
        streak++
        bestStreak = maxOf(bestStreak, streak)
        val pts = ((base + speedBonus + qualityBonus) * (1f + 0.05f * (streak - 1).coerceAtMost(10))).toInt()
        score += pts
        hits++
        if (p !is DrillPrompt.OnBeat) reactions += reaction
        val text = fb ?: if (reaction < 400) "LIGHTNING!" else if (reaction < 800) "GREAT!" else "GOOD"
        say(text)
        events += DrillEvent.Success(p, reaction, pts, text)
        clearPrompt()
    }

    private fun miss(p: DrillPrompt, reason: String) {
        misses++
        streak = 0
        say(reason)
        events += DrillEvent.Miss(p, reason)
        clearPrompt()
    }

    private fun clearPrompt() {
        prompt = null
        comboProgress = 0
        restLeft = drill.restMinMs + if (drill.restMaxMs > drill.restMinMs) rng.nextLong(drill.restMaxMs - drill.restMinMs) else 0
    }

    private fun say(text: String) { feedback = text; feedbackMs = 900 }

    private fun finish() {
        finished = true
        prompt = null
        events += DrillEvent.Finished(result())
    }

    fun result(): DrillResult {
        val attempts = hits + misses
        return DrillResult(
            drillId = drill.id, score = score, hits = hits, misses = misses,
            accuracy = if (attempts == 0) (if (drill.type == DrillType.FREE && hits > 0) 1f else 0f) else hits.toFloat() / attempts,
            avgReactionMs = reactions.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            bestStreak = bestStreak, punchCounts = punchCounts.toMap(), durationMs = elapsed,
        )
    }

    fun snapshot(): DrillSnapshot = DrillSnapshot(
        drill = drill,
        timeLeftMs = (drill.durationMs - elapsed).coerceAtLeast(0),
        prompt = prompt,
        promptProgress = prompt?.let { (promptMs.toFloat() / windowFor(it)).coerceIn(0f, 1f) } ?: 0f,
        comboProgress = comboProgress,
        score = score, hits = hits, misses = misses, streak = streak,
        feedback = feedback, paused = paused, pauseReason = pauseReason, finished = finished,
    )

    /** Ends early (user quit) and returns the result so far. */
    fun stop(): DrillResult { if (!finished) finish(); return result() }
}

object Training {
    fun record(existing: TrainingRecord?, r: DrillResult): TrainingRecord {
        val base = existing ?: TrainingRecord(r.drillId)
        return base.copy(
            sessions = base.sessions + 1,
            bestScore = maxOf(base.bestScore, r.score),
            bestAccuracy = maxOf(base.bestAccuracy, r.accuracy),
            bestReactionMs = listOfNotNull(base.bestReactionMs, r.avgReactionMs).minOrNull(),
            lastScore = r.score,
        )
    }
}
