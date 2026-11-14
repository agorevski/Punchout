package com.agorevski.haymaker.tracking

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.data.ModelQuality
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult

data class LandmarkerConfig(
    val model: ModelQuality = ModelQuality.FULL,
    val useGpu: Boolean = true,
    val minDetectionConfidence: Float = 0.5f,
    val minTrackingConfidence: Float = 0.5f,
    val minPresenceConfidence: Float = 0.5f,
)

/** Thin wrapper over MediaPipe PoseLandmarker in LIVE_STREAM mode, GPU with CPU fallback. */
class PoseLandmarkerHelper(
    private val context: Context,
    val config: LandmarkerConfig,
    private val onResult: (PoseLandmarkerResult) -> Unit,
    private val onError: (RuntimeException, Delegate) -> Unit,
) {
    private var landmarker: PoseLandmarker? = null
    var delegate: Delegate = Delegate.CPU; private set

    /** Creates the landmarker; tries GPU first when requested. Returns false if everything failed. */
    fun setup(allowCpuFallback: Boolean = true): Boolean {
        val order = when {
            !config.useGpu -> listOf(Delegate.CPU)
            allowCpuFallback -> listOf(Delegate.GPU, Delegate.CPU)
            else -> listOf(Delegate.GPU)
        }
        for (d in order) {
            try {
                landmarker = create(d)
                delegate = d
                Log.i(TAG, "PoseLandmarker ready: model=${config.model} delegate=$d")
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "PoseLandmarker init failed on $d", t)
            }
        }
        return false
    }

    private fun create(d: Delegate): PoseLandmarker {
        val base = BaseOptions.builder()
            .setModelAssetPath(config.model.assetPath)
            .setDelegate(d)
            .build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(config.minDetectionConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .setMinPosePresenceConfidence(config.minPresenceConfidence)
            .setOutputSegmentationMasks(false)
            .setResultListener { result, _ -> onResult(result) }
            .setErrorListener { e -> onError(e, d) }
            .build()
        return PoseLandmarker.createFromOptions(context, options)
    }

    /** [bitmap] must be upright and un-mirrored. [timestampMs] must strictly increase. */
    fun detectAsync(bitmap: Bitmap, timestampMs: Long) {
        val lm = landmarker ?: return
        lm.detectAsync(BitmapImageBuilder(bitmap).build(), timestampMs)
    }

    val isReady: Boolean get() = landmarker != null

    fun close() {
        try { landmarker?.close() } catch (t: Throwable) { Log.w(TAG, "landmarker close", t) }
        landmarker = null
    }
}
