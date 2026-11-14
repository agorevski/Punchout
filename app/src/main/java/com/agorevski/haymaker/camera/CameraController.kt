package com.agorevski.haymaker.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.data.CameraResolution
import java.util.concurrent.Executor

/**
 * CameraX front-camera binding: ImageAnalysis (RGBA_8888, KEEP_ONLY_LATEST, rotated upright by
 * CameraX, ~30 fps AE range) plus an optional Preview for the calibration screen. Main thread only.
 */
class CameraController(
    private val context: Context,
    private val analysisExecutor: Executor,
    private val analyzer: (ImageProxy) -> Unit,
    private val onStateChanged: (CameraEvent) -> Unit,
) {
    sealed interface CameraEvent {
        data object Opened : CameraEvent
        data object Closed : CameraEvent
        data class Error(val message: String, val recoverable: Boolean) : CameraEvent
    }

    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var camera: Camera? = null
    private var owner: LifecycleOwner? = null
    private var stateObserver: Observer<CameraState>? = null
    private var displayListenerRegistered = false
    private var generation = 0

    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) updateRotation()
        }
    }

    private fun displayRotation(): Int =
        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    fun updateRotation() {
        val r = displayRotation()
        val a = analysis ?: return
        if (a.targetRotation != r) {
            a.targetRotation = r
            preview?.targetRotation = r
            Log.i(TAG, "Camera target rotation -> ${r * 90} deg")
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun bind(owner: LifecycleOwner, previewView: PreviewView?, resolution: CameraResolution, targetFps: Int = 30) {
        val gen = ++generation
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (gen != generation) return@addListener // unbound/rebound meanwhile
            val p = try { future.get() } catch (t: Throwable) {
                onStateChanged(CameraEvent.Error("Camera unavailable: ${t.message}", false)); return@addListener
            }
            provider = p
            val selector = CameraSelector.DEFAULT_FRONT_CAMERA
            if (!runCatching { p.hasCamera(selector) }.getOrDefault(false)) {
                onStateChanged(CameraEvent.Error("No front camera on this device", false)); return@addListener
            }
            val resSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(Size(resolution.width, resolution.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                ).build()
            val analysisBuilder = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setOutputImageRotationEnabled(true)
                .setTargetRotation(displayRotation())
            Camera2Interop.Extender(analysisBuilder)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(targetFps, targetFps))
            val a = analysisBuilder.build().also { it.setAnalyzer(analysisExecutor, analyzer) }
            val pv = previewView?.let { view ->
                Preview.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
                    )
                    .setTargetRotation(displayRotation())
                    .build().also { it.setSurfaceProvider(view.surfaceProvider) }
            }
            try {
                p.unbindAll()
                val cam = if (pv != null) p.bindToLifecycle(owner, selector, a, pv) else p.bindToLifecycle(owner, selector, a)
                camera = cam; analysis = a; preview = pv; this.owner = owner
                observeState(cam, owner)
                if (!displayListenerRegistered) {
                    displayManager?.registerDisplayListener(displayListener, null)
                    displayListenerRegistered = true
                }
                Log.i(TAG, "Camera bound: analysis=${a.resolutionInfo?.resolution} preview=${pv != null}")
            } catch (t: Throwable) {
                Log.e(TAG, "Camera bind failed", t)
                onStateChanged(CameraEvent.Error("Camera bind failed: ${t.message}", true))
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun observeState(cam: Camera, owner: LifecycleOwner) {
        stateObserver?.let { old -> camera?.cameraInfo?.cameraState?.removeObserver(old) }
        val obs = Observer<CameraState> { state ->
            val err = state.error
            when {
                err != null -> onStateChanged(
                    CameraEvent.Error(cameraErrorText(err.code), err.type == CameraState.ErrorType.RECOVERABLE)
                )
                state.type == CameraState.Type.OPEN -> onStateChanged(CameraEvent.Opened)
                state.type == CameraState.Type.CLOSED -> onStateChanged(CameraEvent.Closed)
                else -> {}
            }
        }
        stateObserver = obs
        cam.cameraInfo.cameraState.observe(owner, obs)
    }

    private fun cameraErrorText(code: Int) = when (code) {
        CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> "Camera in use by another app"
        CameraState.ERROR_CAMERA_DISABLED -> "Camera disabled by device policy"
        CameraState.ERROR_CAMERA_FATAL_ERROR -> "Camera fatal error - restart the app"
        CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> "Camera blocked by Do Not Disturb"
        CameraState.ERROR_STREAM_CONFIG -> "Camera configuration error"
        CameraState.ERROR_OTHER_RECOVERABLE_ERROR -> "Camera interrupted - retrying"
        else -> "Camera error $code"
    }

    val analysisResolution: Size? get() = analysis?.resolutionInfo?.resolution

    fun unbind() {
        generation++
        stateObserver?.let { obs -> camera?.cameraInfo?.cameraState?.removeObserver(obs) }
        stateObserver = null
        analysis?.clearAnalyzer()
        runCatching { provider?.unbindAll() }
        analysis = null; preview = null; camera = null; owner = null
        if (displayListenerRegistered) {
            displayManager?.unregisterDisplayListener(displayListener)
            displayListenerRegistered = false
        }
    }
}
