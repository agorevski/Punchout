package com.agorevski.haymaker.render

import android.graphics.Canvas
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import com.agorevski.haymaker.TAG

/**
 * One surface the game loop renders into (the phone's SurfaceView or an external display's).
 * Surface callbacks arrive on the main thread; drawing happens on the render thread; [lock]
 * guarantees a destroyed surface is never drawn to.
 */
class RenderTarget(val name: String, val external: Boolean) : SurfaceHolder.Callback {
    private val lock = Any()
    private var holder: SurfaceHolder? = null
    @Volatile var width = 0; private set
    @Volatile var height = 0; private set
    /** Safe insets in px (left, top, right, bottom), e.g. display cutout. */
    @Volatile var insets: IntArray = IntArray(4)
    var renderer: FightRenderer? = null
    private var layoutKey = ""
    var layout: FightLayout? = null; private set

    val isValid: Boolean get() = holder != null && width > 0 && height > 0

    override fun surfaceCreated(h: SurfaceHolder) {
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching { h.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE) }
        }
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hgt: Int) {
        synchronized(lock) { holder = h; width = w; height = hgt }
        Log.i(TAG, "RenderTarget $name surface ${w}x$hgt")
    }

    override fun surfaceDestroyed(h: SurfaceHolder) {
        synchronized(lock) { holder = null; width = 0; height = 0 }
        Log.i(TAG, "RenderTarget $name surface destroyed")
    }

    fun layoutFor(mode: LayoutMode): FightLayout? {
        val w = width; val h = height
        if (w <= 0 || h <= 0) return null
        val ins = insets
        val key = "$w:$h:$mode:${ins.joinToString(",")}"
        if (key != layoutKey) { layout = FightLayout.compute(w, h, mode, ins); layoutKey = key }
        return layout
    }

    /** Locks the surface and draws; returns false if the surface is not available. Render thread only. */
    fun draw(block: (Canvas) -> Unit): Boolean = synchronized(lock) {
        val h = holder ?: return false
        val canvas = try { h.lockHardwareCanvas() } catch (t: Throwable) { null } ?: return false
        try { block(canvas) } finally {
            try { h.unlockCanvasAndPost(canvas) } catch (t: Throwable) { Log.w(TAG, "unlockCanvasAndPost failed", t) }
        }
        true
    }
}
