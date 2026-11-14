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
)

/**
 * Fight renderer performance, published for the Diagnostics screen / debug overlay
 * (`RenderMetrics.stats`) and logged every few seconds with tag "Haymaker".
 * Also runs the adaptive quality governor: cheap effects are reduced first when frames get slow.
 */
object RenderMetrics {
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
    @Volatile var quality = 2; private set

    fun reset() {
        windowStart = 0; frames = 0; workNs = 0; worstInterval = 0; lastFrame = 0; slowWindows = 0; fastWindows = 0; quality = 2
    }

    fun stopped() { _stats.value = _stats.value.copy(running = false, fps = 0f) }

    /** Call once per rendered frame from the render thread. */
    fun frame(nowNs: Long, workNanos: Long, targets: Int, logical: String) {
        if (windowStart == 0L) { windowStart = nowNs; lastFrame = nowNs; return }
        frames++
        workNs += workNanos
        worstInterval = maxOf(worstInterval, nowNs - lastFrame)
        lastFrame = nowNs
        val span = nowNs - windowStart
        if (span < 500_000_000L) return
        val fps = frames * 1e9f / span
        val ms = workNs / 1e6f / frames
        // Adaptive quality: budget at 60 fps is 16.7 ms; leave headroom for camera/inference threads.
        if (ms > 13f || fps < 53f) { slowWindows++; fastWindows = 0 } else if (ms < 8f && fps > 57f) { fastWindows++; slowWindows = 0 }
        if (slowWindows >= 4 && quality > 0) { quality--; slowWindows = 0; Log.i(TAG, "render quality -> $quality (frame %.1f ms, %.1f fps)".format(ms, fps)) }
        if (fastWindows >= 20 && quality < 2) { quality++; fastWindows = 0; Log.i(TAG, "render quality -> $quality") }
        _stats.value = RenderStats(fps, ms, worstInterval / 1e6f, quality, targets, logical, true)
        if (nowNs - lastLog > 3_000_000_000L) {
            lastLog = nowNs
            Log.i(TAG, "render fps=%.1f frameMs=%.2f worstMs=%.1f quality=%d targets=%d logical=%s".format(fps, ms, worstInterval / 1e6f, quality, targets, logical))
        }
        windowStart = nowNs; frames = 0; workNs = 0; worstInterval = 0
    }
}
