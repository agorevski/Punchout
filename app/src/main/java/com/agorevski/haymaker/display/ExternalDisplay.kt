package com.agorevski.haymaker.display

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.SurfaceView
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.render.RenderTarget

/** Full-screen game scene on a secondary display (TV/monitor via USB-C DisplayPort, Miracast, etc.). */
class FightPresentation(context: Context, display: Display, private val target: RenderTarget) : Presentation(context, display) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(SurfaceView(context).apply { holder.addCallback(target) })
        window?.let { w ->
            WindowCompat.setDecorFitsSystemWindows(w, false)
            WindowCompat.getInsetsController(w, w.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/**
 * External display support (INSTRUCTIONS §9): watches DisplayManager for presentation-capable
 * displays and, when one is connected and enabled in settings, shows the fight scene on it via
 * [Presentation] while the phone keeps the camera + a compact HUD. Connect/disconnect is handled
 * live; the fight state is unaffected (both surfaces are just render targets of the same loop).
 * Phones without display output simply never report a presentation display (graceful fallback).
 */
class ExternalDisplayController(
    private val activity: Activity,
    private val target: RenderTarget,
    private val enabled: () -> Boolean,
) : DisplayManager.DisplayListener {
    private val dm = activity.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var presentation: FightPresentation? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        dm.registerDisplayListener(this, handler)
        refresh()
    }

    fun stop() {
        if (!started) return
        started = false
        dm.unregisterDisplayListener(this)
        dismiss()
    }

    fun refresh() {
        if (!started) return
        val display = if (enabled()) dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull { it.isValid } else null
        val current = presentation
        if (display == null) { dismiss(); return }
        if (current != null && current.display.displayId == display.displayId) return
        dismiss()
        try {
            val p = FightPresentation(activity, display, target)
            p.setOnDismissListener { if (presentation === p) presentation = null }
            p.show()
            presentation = p
            Log.i(TAG, "External display: presenting on '${display.name}' id=${display.displayId} ${display.mode.physicalWidth}x${display.mode.physicalHeight}")
        } catch (t: WindowManager.InvalidDisplayException) {
            Log.w(TAG, "External display went away", t)
        } catch (t: Throwable) {
            Log.w(TAG, "External display failed", t)
        }
    }

    private fun dismiss() {
        presentation?.let { p ->
            presentation = null
            runCatching { p.dismiss() }
            Log.i(TAG, "External display: presentation dismissed")
        }
    }

    override fun onDisplayAdded(displayId: Int) = refresh()
    override fun onDisplayRemoved(displayId: Int) = refresh()
    override fun onDisplayChanged(displayId: Int) = refresh()
}
