package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.ExpectedMovement
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.MovementKind
import com.agorevski.haymaker.motion.RecognitionReport
import com.agorevski.haymaker.motion.RecognitionTestSession
import com.agorevski.haymaker.motion.TrackingState
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Selectable recognition-test scripts (INSTRUCTIONS §7). */
enum class RecognitionScript(val title: String, val description: String, val counts: List<Pair<MovementKind, Int>>) {
    QUICK("QUICK CHECK", "3 of each: jab, cross, hook, uppercut, body, duck, slip L/R, guard", every(3)),
    FULL("FULL TEST", "10 of each: jab, cross, hook, uppercut, body, duck, slips (5 L + 5 R), guard", every(10)),
    PUNCHES("PUNCHES ONLY", "10 each of jab, cross, hook, uppercut, body", punches(10)),
    DEFENSE("DEFENSE ONLY", "10 ducks, 10 slips (5 L + 5 R), 10 guards", defense(10)),
    ;

    val total: Int get() = counts.sumOf { it.second }

    /** Ordered (grouped) or shuffled with a seed; same seed gives the same order. */
    fun build(shuffleSeed: Long? = null): List<ExpectedMovement> =
        RecognitionTestSession.script(*counts.toTypedArray(), shuffleSeed = shuffleSeed)
}

private fun punches(n: Int) = listOf(MovementKind.JAB to n, MovementKind.CROSS to n, MovementKind.HOOK to n, MovementKind.UPPERCUT to n, MovementKind.BODY to n)
private fun defense(n: Int): List<Pair<MovementKind, Int>> {
    val l = (n + 1) / 2
    return listOf(MovementKind.DUCK to n, MovementKind.SLIP_LEFT to l, MovementKind.SLIP_RIGHT to n - l, MovementKind.HIGH_GUARD to n)
}
private fun every(n: Int): List<Pair<MovementKind, Int>> =
    if (n < 10) punches(n) + listOf(MovementKind.DUCK to n, MovementKind.SLIP_LEFT to n, MovementKind.SLIP_RIGHT to n, MovementKind.HIGH_GUARD to n)
    else punches(n) + defense(n)

/**
 * Drives the prompt sequence of a recognition test and produces a [RecognitionReport].
 * Fairness: a prompt window interrupted by tracking loss is voided (its time range is excluded from
 * scoring, including false positives) and the same movement is prompted again after tracking is stable.
 * All times are in the System.nanoTime() domain used by MotionUpdate/CombatEvent timestamps.
 */
class RecognitionTestController(
    val script: List<ExpectedMovement>,
    val windowMs: Long = 2500,
    val readyMs: Long = 1300,
    /** Wait after a window closes so late-delivered events (pipeline latency) still land in it. */
    val settleMs: Long = 400,
    val countdownMs: Long = 3000,
    val resumeStableMs: Long = 1000,
) {
    enum class Phase { WAITING_TRACKING, COUNTDOWN, GET_READY, PROMPT, PAUSED, DONE }

    private data class Win(val expected: ExpectedMovement, val start: Long, val end: Long)

    var phase: Phase = Phase.WAITING_TRACKING; private set
    var index: Int = 0; private set
    private var phaseStart = 0L
    private var stableSince = -1L
    private var voidStart = -1L
    private val windows = ArrayList<Win>()
    private val voids = ArrayList<LongRange>()
    private val events = ArrayList<CombatEvent>()
    private var started = false
    /** Movement recognized (exactly as asked) in the current prompt, for instant UI feedback. */
    var currentHit: Boolean = false; private set
    var lastRecognizedLabel: String? = null; private set

    val current: ExpectedMovement? get() = script.getOrNull(index)
    val completed: Int get() = windows.size
    val isDone: Boolean get() = phase == Phase.DONE

    /** 0..1 progress inside the current phase (countdown / ready gap / prompt window). */
    fun phaseProgress(now: Long): Float {
        val len = when (phase) {
            Phase.COUNTDOWN -> countdownMs
            Phase.GET_READY -> readyMs
            Phase.PROMPT -> windowMs
            else -> return 0f
        }
        return ((now - phaseStart) / 1e6f / len).coerceIn(0f, 1f)
    }

    fun countdownNumber(now: Long): Int = if (phase != Phase.COUNTDOWN) 0 else (((countdownMs - (now - phaseStart) / 1_000_000L) + 999) / 1000).toInt().coerceAtLeast(1)

    fun tick(now: Long, update: MotionUpdate?) {
        if (phase == Phase.DONE) return
        val lost = update == null || update.tracking == TrackingState.LOST
        if (update != null) for (e in update.events) {
            events += e
            if (phase == Phase.PROMPT) {
                val k = kindOf(e)
                if (k != null) {
                    lastRecognizedLabel = k.name.replace('_', ' ')
                    if (k == current?.kind) currentHit = true
                }
            }
        }
        if (lost) stableSince = -1L else if (stableSince < 0) stableSince = now
        val stableMs = if (stableSince < 0) 0L else (now - stableSince) / 1_000_000L

        when (phase) {
            Phase.WAITING_TRACKING -> if (stableMs >= resumeStableMs) enter(Phase.COUNTDOWN, now)
            Phase.PAUSED -> if (stableMs >= resumeStableMs) {
                voids += voidStart..now
                enter(if (started) Phase.GET_READY else Phase.COUNTDOWN, now)
            }
            Phase.COUNTDOWN -> when {
                lost -> pause(now, now)
                elapsed(now) >= countdownMs -> { started = true; enter(Phase.GET_READY, now) }
            }
            Phase.GET_READY -> when {
                lost -> pause(now, now)
                elapsed(now) >= readyMs -> { currentHit = false; lastRecognizedLabel = null; enter(Phase.PROMPT, now) }
            }
            Phase.PROMPT -> when {
                lost -> pause(now, phaseStart)
                elapsed(now) >= windowMs + settleMs -> {
                    windows += Win(current!!, phaseStart, phaseStart + windowMs * 1_000_000L)
                    index++
                    if (index >= script.size) enter(Phase.DONE, now) else enter(Phase.GET_READY, now)
                }
            }
            Phase.DONE -> Unit
        }
    }

    private fun pause(now: Long, voidFrom: Long) {
        voidStart = voidFrom
        enter(Phase.PAUSED, now)
    }

    private fun enter(p: Phase, now: Long) { phase = p; phaseStart = now }
    private fun elapsed(now: Long) = (now - phaseStart) / 1_000_000L

    /** Report over completed windows only. Events inside voided (tracking-lost) ranges are ignored. */
    fun report(): RecognitionReport {
        val s = RecognitionTestSession(windowMs = windowMs, strictHand = false)
        for (w in windows) s.open(w.expected, w.start, w.end)
        for (e in events) if (voids.none { e.timestampNanos in it } && e.timestampNanos >= (windows.firstOrNull()?.start ?: Long.MIN_VALUE)) s.onEvent(e)
        return s.report()
    }

    private fun kindOf(e: CombatEvent): MovementKind? = when (e) {
        is CombatEvent.Punch -> MovementKind.of(e.type)
        is CombatEvent.DefenseStarted -> MovementKind.of(e.type)
        else -> null
    }
}

@Serializable
data class SavedMovementRow(val kind: String, val expected: Int, val correct: Int, val missed: Int, val misclassified: Int, val accuracy: Float, val confusion: Map<String, Int> = emptyMap())

/** Persisted summary of one recognition test (profile section [SECTION]). */
@Serializable
data class SavedRecognitionReport(
    val timestampMs: Long,
    val script: String,
    val expected: Int,
    val correct: Int,
    val missed: Int,
    val misclassified: Int,
    val falsePositives: Int,
    val accuracy: Float,
    val meanLatencyMs: Float,
    val p95LatencyMs: Float,
    val rows: List<SavedMovementRow>,
    val falsePositiveKinds: Map<String, Int> = emptyMap(),
) {
    companion object {
        const val SECTION = "recognitionTests"
        const val MAX_KEPT = 10
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        private val listSer = ListSerializer(serializer())

        fun from(r: RecognitionReport, script: String, nowMs: Long) = SavedRecognitionReport(
            nowMs, script, r.expectedTotal, r.correct, r.missed, r.misclassified, r.falsePositives, r.accuracy,
            r.meanPunchLatencyMs, r.p95PunchLatencyMs,
            r.perMovement.map { (k, s) -> SavedMovementRow(k.name, s.expected, s.correct, s.missed, s.misclassified, s.accuracy, r.confusion[k].orEmpty()) },
            r.falsePositiveKinds.mapKeys { it.key.name },
        )

        fun decodeList(raw: String?): List<SavedRecognitionReport> =
            raw?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()

        /** Newest first, capped at [MAX_KEPT]. */
        fun appendEncoded(existingRaw: String?, report: SavedRecognitionReport): String =
            json.encodeToString(listSer, (listOf(report) + decodeList(existingRaw)).take(MAX_KEPT))
    }
}
