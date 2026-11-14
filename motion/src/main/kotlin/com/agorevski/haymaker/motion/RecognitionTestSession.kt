package com.agorevski.haymaker.motion

/** Movement categories scored by the recognition test mode. */
enum class MovementKind(val isPunch: Boolean) {
    JAB(true), CROSS(true), HOOK(true), UPPERCUT(true), BODY(true),
    SLIP_LEFT(false), SLIP_RIGHT(false), DUCK(false), WEAVE_LEFT(false), WEAVE_RIGHT(false),
    HIGH_GUARD(false), BODY_GUARD(false);

    companion object {
        fun of(type: PunchType): MovementKind = valueOf(type.name)
        fun of(type: DefenseType): MovementKind? = if (type == DefenseType.NONE) null else valueOf(type.name)
    }
}

/** One prompted movement. [hand] = null means either hand is accepted. */
data class ExpectedMovement(val kind: MovementKind, val hand: Hand? = null) {
    val label: String get() = if (hand != null) "${hand.name.lowercase()} ${kind.name.lowercase()}" else kind.name.lowercase()
}

/** A movement recognized by the engine. */
data class RecognizedMovement(
    val kind: MovementKind,
    val hand: Hand?,
    val timestampNanos: Long,
    val latencyMs: Float?,
    val confidence: Float,
)

data class MovementStats(val expected: Int, val correct: Int, val missed: Int, val misclassified: Int) {
    val accuracy: Float get() = if (expected == 0) 0f else correct.toFloat() / expected
}

data class RecognitionReport(
    val expectedTotal: Int,
    val correct: Int,
    val missed: Int,
    val misclassified: Int,
    val falsePositives: Int,
    val perMovement: Map<MovementKind, MovementStats>,
    /** expected kind -> (recognized label or "MISSED") -> count. */
    val confusion: Map<MovementKind, Map<String, Int>>,
    val falsePositiveKinds: Map<MovementKind, Int>,
    /** Engine-reported punch recognition latency (emit minus peak capture). */
    val meanPunchLatencyMs: Float,
    val p95PunchLatencyMs: Float,
    /** Mean of (event time - expectation reference time) when references were provided. */
    val meanDetectionDelayMs: Float,
) {
    val accuracy: Float get() = if (expectedTotal == 0) 0f else correct.toFloat() / expectedTotal

    fun format(): String = buildString {
        appendLine("Recognition report: ${"%.1f".format(accuracy * 100)}% correct ($correct/$expectedTotal), " +
            "missed=$missed, misclassified=$misclassified, falsePositives=$falsePositives")
        appendLine("Punch latency: mean=${"%.1f".format(meanPunchLatencyMs)}ms p95=${"%.1f".format(p95PunchLatencyMs)}ms; " +
            "detection delay vs reference: ${"%.1f".format(meanDetectionDelayMs)}ms")
        appendLine(String.format("%-12s %5s %5s %5s %5s %7s  %s", "movement", "exp", "ok", "miss", "wrong", "acc", "confusion"))
        for ((k, s) in perMovement) {
            val conf = confusion[k].orEmpty().entries.joinToString(" ") { "${it.key}:${it.value}" }
            appendLine(String.format("%-12s %5d %5d %5d %5d %6.1f%%  %s", k.name, s.expected, s.correct, s.missed, s.misclassified, s.accuracy * 100, conf))
        }
        if (falsePositiveKinds.isNotEmpty()) appendLine("False positives by kind: $falsePositiveKinds")
    }
}

/**
 * In-app movement-recognition test mode. The UI prompts the player for each scripted movement
 * and calls [open] (window start), feeds every engine update via [onUpdate], and finally reads
 * [report]. Events are matched to prompt windows: an exact match is correct, any other movement
 * inside the window is a misclassification, nothing is a miss, and events outside every window
 * (or surplus events inside one) are false positives.
 *
 * Related defensive events (e.g. a DUCK just before the WEAVE that was asked for, or a duplicate of
 * the matched defense) are not counted as false positives.
 */
class RecognitionTestSession(
    val script: List<ExpectedMovement> = emptyList(),
    val windowMs: Long = 2500,
    /** Require the hand to match when the expectation specifies one. */
    val strictHand: Boolean = true,
) {
    private data class Window(val expected: ExpectedMovement, val start: Long, val end: Long, val reference: Long?)

    private val windows = ArrayList<Window>()
    private val events = ArrayList<RecognizedMovement>()
    private var nextIndex = 0

    /** The next scripted movement to prompt, or null when the script is complete. */
    val nextExpected: ExpectedMovement? get() = script.getOrNull(nextIndex)
    val isComplete: Boolean get() = nextIndex >= script.size
    val recognized: List<RecognizedMovement> get() = events

    /** Open the window for the next scripted movement (call when the prompt is shown). */
    fun startNext(nowNanos: Long): ExpectedMovement? {
        val e = script.getOrNull(nextIndex) ?: return null
        nextIndex++
        open(e, nowNanos)
        return e
    }

    /** Open an expectation window explicitly. [referenceNanos] (e.g. ground-truth peak) enables delay stats. */
    fun open(expected: ExpectedMovement, startNanos: Long, endNanos: Long = startNanos + windowMs * 1_000_000L, referenceNanos: Long? = null) {
        windows += Window(expected, startNanos, endNanos, referenceNanos)
    }

    fun onUpdate(update: MotionUpdate) { for (e in update.events) onEvent(e) }

    fun onEvent(event: CombatEvent) {
        when (event) {
            is CombatEvent.Punch -> events += RecognizedMovement(MovementKind.of(event.type), event.hand, event.timestampNanos, event.latencyMs, event.confidence)
            is CombatEvent.DefenseStarted -> MovementKind.of(event.type)?.let {
                events += RecognizedMovement(it, null, event.timestampNanos, null, event.confidence)
            }
            else -> Unit
        }
    }

    fun clear() { windows.clear(); events.clear(); nextIndex = 0 }

    fun report(): RecognitionReport {
        val sortedW = windows.sortedBy { it.start }
        val ev = events.sortedBy { it.timestampNanos }
        val used = BooleanArray(ev.size)
        val ignored = BooleanArray(ev.size)
        val matchedKind = arrayOfNulls<MovementKind>(sortedW.size)
        val exactMatch = BooleanArray(sortedW.size)
        val latencies = ArrayList<Float>()
        val delays = ArrayList<Float>()
        fun inWin(w: Window, e: RecognizedMovement) = e.timestampNanos in w.start..w.end
        fun dist(w: Window, e: RecognizedMovement) = kotlin.math.abs(e.timestampNanos - (w.reference ?: w.start))

        // Pass 1: exact matches (closest to the reference time), windows in chronological order.
        for ((wi, w) in sortedW.withIndex()) {
            val best = ev.indices.filter { !used[it] && inWin(w, ev[it]) && matches(w.expected, ev[it]) }.minByOrNull { dist(w, ev[it]) }
            if (best != null) {
                used[best] = true; exactMatch[wi] = true; matchedKind[wi] = ev[best].kind
                ev[best].latencyMs?.let { latencies += it }
                w.reference?.let { delays += (ev[best].timestampNanos - it) / 1e6f }
            }
        }
        // Pass 2: remaining windows take the closest unused movement of the same category as a misclassification.
        val wrongLabel = arrayOfNulls<String>(sortedW.size)
        for ((wi, w) in sortedW.withIndex()) {
            if (exactMatch[wi]) continue
            val cands = ev.indices.filter { !used[it] && inWin(w, ev[it]) }
            val pick = cands.filter { ev[it].kind.isPunch == w.expected.kind.isPunch }.minByOrNull { dist(w, ev[it]) }
                ?: cands.minByOrNull { dist(w, ev[it]) }
            if (pick != null) {
                used[pick] = true; matchedKind[wi] = ev[pick].kind
                val e = ev[pick]
                wrongLabel[wi] = if (e.kind == w.expected.kind && e.hand != null) "${e.kind.name}(${e.hand})" else e.kind.name
            }
        }
        // Related defensive events inside a matched window are not false positives.
        for (i in ev.indices) if (!used[i]) {
            for ((wi, w) in sortedW.withIndex()) {
                val mk = matchedKind[wi] ?: continue
                if (inWin(w, ev[i]) && (related(mk, ev[i].kind) || related(w.expected.kind, ev[i].kind))) { ignored[i] = true; break }
            }
        }

        val per = LinkedHashMap<MovementKind, IntArray>() // expected, correct, missed, wrong
        val confusion = LinkedHashMap<MovementKind, MutableMap<String, Int>>()
        var correct = 0; var missed = 0; var wrong = 0
        for ((wi, w) in sortedW.withIndex()) {
            val stats = per.getOrPut(w.expected.kind) { IntArray(4) }
            val conf = confusion.getOrPut(w.expected.kind) { LinkedHashMap() }
            stats[0]++
            when {
                exactMatch[wi] -> { correct++; stats[1]++; conf.merge(w.expected.kind.name, 1, Int::plus) }
                wrongLabel[wi] != null -> { wrong++; stats[3]++; conf.merge(wrongLabel[wi]!!, 1, Int::plus) }
                else -> { missed++; stats[2]++; conf.merge("MISSED", 1, Int::plus) }
            }
        }
        val fpKinds = LinkedHashMap<MovementKind, Int>()
        var fp = 0
        for (i in ev.indices) if (!used[i] && !ignored[i]) { fp++; fpKinds.merge(ev[i].kind, 1, Int::plus) }
        latencies.sort()
        return RecognitionReport(
            expectedTotal = sortedW.size, correct = correct, missed = missed, misclassified = wrong, falsePositives = fp,
            perMovement = per.mapValues { (_, a) -> MovementStats(a[0], a[1], a[2], a[3]) },
            confusion = confusion,
            falsePositiveKinds = fpKinds,
            meanPunchLatencyMs = if (latencies.isEmpty()) 0f else latencies.average().toFloat(),
            p95PunchLatencyMs = if (latencies.isEmpty()) 0f else latencies[((latencies.size - 1) * 0.95f).toInt()],
            meanDetectionDelayMs = if (delays.isEmpty()) 0f else delays.average().toFloat(),
        )
    }

    private fun matches(e: ExpectedMovement, r: RecognizedMovement): Boolean =
        e.kind == r.kind && (!strictHand || e.hand == null || r.hand == null || e.hand == r.hand)

    private fun related(expected: MovementKind, other: MovementKind): Boolean {
        if (expected.isPunch || other.isPunch) return false
        if (expected == other) return true
        val duckFamily = setOf(MovementKind.DUCK, MovementKind.WEAVE_LEFT, MovementKind.WEAVE_RIGHT)
        val left = setOf(MovementKind.SLIP_LEFT, MovementKind.WEAVE_LEFT)
        val right = setOf(MovementKind.SLIP_RIGHT, MovementKind.WEAVE_RIGHT)
        return (expected in duckFamily && other in duckFamily) || (expected in left && other in left) || (expected in right && other in right)
    }

    companion object {
        /** Build a script like `script(MovementKind.JAB to 10, MovementKind.CROSS to 10)`. */
        fun script(vararg counts: Pair<MovementKind, Int>, shuffleSeed: Long? = null): List<ExpectedMovement> {
            val l = counts.flatMap { (k, n) -> List(n) { ExpectedMovement(k) } }
            return if (shuffleSeed != null) l.shuffled(java.util.Random(shuffleSeed)) else l
        }
    }
}
