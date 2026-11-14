package com.agorevski.haymaker.render

import android.util.Log
import com.agorevski.haymaker.TAG
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RenderStats(
    val fps: Float = 0f,
    /** Mean CPU time per frame spent in tick + render (ms). */
    val frameMs: Float = 0f,
    /** Worst frame interval in the last window (ms). */
    val worstIntervalMs: Float = 0f,
    val quality: Int = 2,
    val targets: Int = 0,
    val logical: String = "-",
    val running: Boolean = false,
    /** Frame interval percentiles over the last ~[RenderMetrics.HISTORY] frames (ms). */
    val intervalP50Ms: Float = 0f,
    val intervalP95Ms: Float = 0f,
    /** Tick + render CPU time percentiles over the same frames (ms). */
    val workP50Ms: Float = 0f,
    val workP95Ms: Float = 0f,
    /** Frames rendered since the fight session started. */
    val totalFrames: Long = 0,
)

/**
 * Fight renderer performance, published for the Diagnostics screen / debug overlay
 * (`RenderMetrics.stats`) and logged every few seconds with tag "Haymaker".
 * After a fight ends the last values stay published with `running = false`.
 * Also runs the adaptive quality governor: cheap effects are reduced first when frames get slow.
 */
object RenderMetrics {
    const val HISTORY = 600

    private val _stats = MutableStateFlow(RenderStats())
    val stats: StateFlow<RenderStats> = _stats.asStateFlow()

    private var windowStart = 0L
    private var frames = 0
    private var workNs = 0L
    private var worstInterval = 0L
    private var lastFrame = 0L
    private var lastLog = 0L
    private var slowWindows = 0
    private var fastWindows = 0
    private var total = 0L
    private val intervals = FloatArray(HISTORY)
    private val works = FloatArray(HISTORY)
    private val scratch = FloatArray(HISTORY)
    private var histCount = 0
    private var histPos = 0
    @Volatile var quality = 2; private set

    fun reset() {
        windowStart = 0; frames = 0; workNs = 0; worstInterval = 0; lastFrame = 0; slowWindows = 0; fastWindows = 0; quality = 2
        total = 0; histCount = 0; histPos = 0
    }

    fun stopped() { _stats.value = _stats.value.copy(running = false) }

    /** Call once per rendered frame from the render thread. */
    fun frame(nowNs: Long, workNanos: Long, targets: Int, logical: String) {
        if (windowStart == 0L) { windowStart = nowNs; lastFrame = nowNs; return }
        frames++
        total++
        workNs += workNanos
        val interval = nowNs - lastFrame
        worstInterval = maxOf(worstInterval, interval)
        lastFrame = nowNs
        intervals[histPos] = interval / 1e6f
        works[histPos] = workNanos / 1e6f
        histPos = (histPos + 1) % HISTORY
        if (histCount < HISTORY) histCount++
        val span = nowNs - windowStart
        if (span < 500_000_000L) return
        val fps = frames * 1e9f / span
        val ms = workNs / 1e6f / frames
        // Adaptive quality: budget at 60 fps is 16.7 ms; leave headroom for camera/inference threads.
        if (ms > 13f || fps < 53f) { slowWindows++; fastWindows = 0 } else if (ms < 8f && fps > 57f) { fastWindows++; slowWindows = 0 }
        if (slowWindows >= 4 && quality > 0) { quality--; slowWindows = 0; Log.i(TAG, "render quality -> $quality (frame %.1f ms, %.1f fps)".format(ms, fps)) }
        if (fastWindows >= 20 && quality < 2) { quality++; fastWindows = 0; Log.i(TAG, "render quality -> $quality") }
        val iP50 = percentile(intervals, 0.5f); val iP95 = percentile(intervals, 0.95f)
        val wP50 = percentile(works, 0.5f); val wP95 = percentile(works, 0.95f)
        _stats.value = RenderStats(fps, ms, worstInterval / 1e6f, quality, targets, logical, true, iP50, iP95, wP50, wP95, total)
        if (nowNs - lastLog > 3_000_000_000L) {
            lastLog = nowNs
            Log.i(
                TAG,
                "render fps=%.1f frameMs=%.2f worstMs=%.1f intervalP50=%.1f p95=%.1f workP50=%.2f p95=%.2f quality=%d targets=%d logical=%s frames=%d"
                    .format(fps, ms, worstInterval / 1e6f, iP50, iP95, wP50, wP95, quality, targets, logical, total),
            )
        }
        windowStart = nowNs; frames = 0; workNs = 0; worstInterval = 0
    }

    private fun percentile(src: FloatArray, p: Float): Float {
        val n = histCount
        if (n == 0) return 0f
        System.arraycopy(src, 0, scratch, 0, n)
        java.util.Arrays.sort(scratch, 0, n)
        return scratch[((n - 1) * p).toInt()]
    }
}
