package com.agorevski.haymaker.tracking

/** Snapshot of pipeline performance (published ~4x/s). Times in ms. */
data class TrackingMetrics(
    val cameraFps: Float = 0f,
    val inferenceFps: Float = 0f,
    /** Average detectAsync -> result time. */
    val inferenceMs: Float = 0f,
    /** Average motion-engine processing time. */
    val motionMs: Float = 0f,
    /** Average sensor capture timestamp -> frame delivered to the analyzer (camera pipeline latency). */
    val cameraLatencyMs: Float = 0f,
    /** Average capture timestamp -> PoseFrame+MotionUpdate published. */
    val endToEndMs: Float = 0f,
    val framesAnalyzed: Long = 0,
    val framesInferred: Long = 0,
    /** Frames skipped because inference was still busy (stale-frame discard). */
    val busyDrops: Long = 0,
    /** Estimated frames the camera never delivered (timestamp gaps). */
    val cameraGapDrops: Long = 0,
    val trackingInterruptions: Int = 0,
    val delegate: String = "-",
    val model: String = "-",
    val analysisSize: String = "-",
    val meanLuma: Float = -1f,
    val motionStatus: String = "-",
) {
    val droppedFrames: Long get() = busyDrops + cameraGapDrops
}

/** Events-per-second counter over a sliding ~1 s window. Not thread-safe. */
class RateCounter(private val windowNanos: Long = 1_000_000_000L) {
    private val times = LongArray(256)
    private var head = 0
    private var count = 0

    fun tick(nowNanos: Long) {
        times[head] = nowNanos
        head = (head + 1) % times.size
        if (count < times.size) count++
    }

    fun rate(nowNanos: Long): Float {
        var n = 0
        var oldest = nowNanos
        for (k in 1..count) {
            val t = times[(head - k + times.size) % times.size]
            if (nowNanos - t > windowNanos) break
            n++; oldest = t
        }
        if (n < 2) return 0f
        return (n - 1) * 1e9f / (nowNanos - oldest).coerceAtLeast(1)
    }
}

/** Exponential moving average. */
class Ema(private val alpha: Float = 0.1f) {
    var value = 0f; private set
    private var init = false
    fun add(v: Float) { value = if (!init) v.also { init = true } else value + alpha * (v - value) }
}
