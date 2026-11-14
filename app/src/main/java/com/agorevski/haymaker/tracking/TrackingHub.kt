package com.agorevski.haymaker.tracking

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.agorevski.haymaker.Modules
import com.agorevski.haymaker.POSE_TAG
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.camera.CameraController
import com.agorevski.haymaker.data.CameraResolution
import com.agorevski.haymaker.data.GameSettings
import com.agorevski.haymaker.motion.CalibrationProfile
import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.Landmark
import com.agorevski.haymaker.motion.MotionEngine
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PoseFrame
import com.agorevski.haymaker.motion.TrackingState
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToLong

/** A CombatEvent plus wall-clock arrival time for logs. */
data class LoggedEvent(val event: CombatEvent, val receivedNanos: Long)

sealed interface CameraStatus {
    data object Idle : CameraStatus
    data object Starting : CameraStatus
    data object Running : CameraStatus
    data class Error(val message: String, val recoverable: Boolean) : CameraStatus
}

/**
 * Process-wide hub for the camera -> MediaPipe -> motion pipeline.
 *
 * Threads: CameraX analyzer runs on [analysisExecutor]; MediaPipe results arrive on its own
 * callback thread where the PoseFrame is built and the MotionEngine is run (single-threaded).
 * Consumers either collect the StateFlows (UI) or poll the lock-free [latestFrame]/[latestMotion]
 * accessors and [drainEvents] (game loop / render thread) — nothing here blocks callers.
 */
object TrackingHub {
    private lateinit var appContext: Context
    private val analysisExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "haymaker-analysis") }
    private var controller: CameraController? = null

    // ---------------------------------------------------------------- public state
    private val _frame = MutableStateFlow<PoseFrame?>(null)
    val poseFrame: StateFlow<PoseFrame?> = _frame.asStateFlow()

    private val _motion = MutableStateFlow<MotionUpdate?>(null)
    val motionUpdate: StateFlow<MotionUpdate?> = _motion.asStateFlow()

    private val _metrics = MutableStateFlow(TrackingMetrics())
    val metrics: StateFlow<TrackingMetrics> = _metrics.asStateFlow()

    private val _status = MutableStateFlow<CameraStatus>(CameraStatus.Idle)
    val status: StateFlow<CameraStatus> = _status.asStateFlow()

    private val _eventLog = MutableStateFlow<List<LoggedEvent>>(emptyList())
    /** Most recent combat events (newest first, capped) for diagnostics. */
    val eventLog: StateFlow<List<LoggedEvent>> = _eventLog.asStateFlow()

    private val latestFrameRef = AtomicReference<PoseFrame?>(null)
    private val latestMotionRef = AtomicReference<MotionUpdate?>(null)
    private val eventQueue = ConcurrentLinkedQueue<CombatEvent>()
    private val frameListeners = CopyOnWriteArrayList<(PoseFrame) -> Unit>()

    fun latestFrame(): PoseFrame? = latestFrameRef.get()
    fun latestMotion(): MotionUpdate? = latestMotionRef.get()

    /** All CombatEvents since the previous call (for the fight loop). Never blocks. */
    fun drainEvents(): List<CombatEvent> {
        val out = ArrayList<CombatEvent>()
        while (true) out += eventQueue.poll() ?: break
        return out
    }

    /** Called on the inference thread for every PoseFrame (e.g. Calibrator feeding). Keep it fast. */
    fun addFrameListener(l: (PoseFrame) -> Unit) { frameListeners += l }
    fun removeFrameListener(l: (PoseFrame) -> Unit) { frameListeners -= l }

    // ---------------------------------------------------------------- motion engine
    private val engineLock = Any()
    private var engine: MotionEngine? = null
    @Volatile private var motionStatus = "not started"
    @Volatile private var calibrationProfile = CalibrationProfile()

    /** Calibration used by the motion engine (thread-safe). */
    var calibration: CalibrationProfile
        get() = calibrationProfile
        set(value) {
            calibrationProfile = value
            synchronized(engineLock) { runCatching { engine?.calibration = value } }
        }

    fun resetMotion() = synchronized(engineLock) { runCatching { engine?.reset() }; Unit }

    // ---------------------------------------------------------------- configuration
    @Volatile private var settings = GameSettings()
    private var landmarker: PoseLandmarkerHelper? = null // analysis thread only

    fun init(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
    }

    /** Applies model/threshold/resolution settings; takes effect immediately if running. */
    fun applySettings(s: GameSettings) {
        val old = settings
        settings = s
        val landmarkerChanged = old.modelQuality != s.modelQuality || old.useGpu != s.useGpu ||
            old.minDetectionConfidence != s.minDetectionConfidence ||
            old.minTrackingConfidence != s.minTrackingConfidence ||
            old.minPresenceConfidence != s.minPresenceConfidence
        if (landmarkerChanged) analysisExecutor.execute { closeLandmarker() } // lazily recreated
        if (old.cameraResolution != s.cameraResolution) {
            val o = boundOwner; val p = boundPreview
            if (o != null) start(o, p)
        }
    }

    // ---------------------------------------------------------------- lifecycle
    private var boundOwner: LifecycleOwner? = null
    private var boundPreview: PreviewView? = null

    val isRunning: Boolean get() = boundOwner != null

    /**
     * Starts the front camera + inference bound to [owner] (main thread). [previewView] is optional
     * (calibration only). Calling again rebinds (e.g. to attach/detach a preview).
     */
    fun start(owner: LifecycleOwner, previewView: PreviewView? = null) {
        check(::appContext.isInitialized) { "TrackingHub.init() not called" }
        boundOwner = owner; boundPreview = previewView
        _status.value = CameraStatus.Starting
        ensureEngine()
        mainHandler.removeCallbacks(idleRelease)
        analysisExecutor.execute { ensureLandmarker() } // warm up while the camera opens
        val c = controller ?: CameraController(appContext, analysisExecutor, ::analyze, ::onCameraEvent).also { controller = it }
        c.bind(owner, previewView, settings.cameraResolution)
        resetCounters()
        Log.i(TAG, "Tracking start (preview=${previewView != null}, res=${settings.cameraResolution.label})")
    }

    /** Stops camera capture and releases the landmarker (main thread). */
    fun stop() {
        if (boundOwner == null && _status.value == CameraStatus.Idle) return
        controller?.unbind()
        boundOwner = null; boundPreview = null
        _status.value = CameraStatus.Idle
        // Keep the (slow to initialize, esp. GPU) landmarker warm briefly for screen-to-screen hops.
        mainHandler.removeCallbacks(idleRelease)
        mainHandler.postDelayed(idleRelease, LANDMARKER_IDLE_RELEASE_MS)
        latestFrameRef.set(null); _frame.value = null
        Log.i(TAG, "Tracking stop")
    }

    fun updateRotation() { controller?.updateRotation() }

    private const val LANDMARKER_IDLE_RELEASE_MS = 20_000L
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val idleRelease = Runnable { if (boundOwner == null) analysisExecutor.execute { closeLandmarker() } }

    private fun onCameraEvent(e: CameraController.CameraEvent) {
        when (e) {
            CameraController.CameraEvent.Opened -> _status.value = CameraStatus.Running
            CameraController.CameraEvent.Closed -> if (boundOwner != null && _status.value !is CameraStatus.Error) _status.value = CameraStatus.Starting
            is CameraController.CameraEvent.Error -> {
                Log.w(TAG, "Camera error: ${e.message}")
                _status.value = CameraStatus.Error(e.message, e.recoverable)
            }
        }
    }

    private fun ensureEngine() = synchronized(engineLock) {
        if (engine != null) return@synchronized
        when (val r = Modules.motionEngine(calibrationProfile)) {
            is Modules.Result.Ok -> { engine = r.value; motionStatus = "OK" }
            is Modules.Result.NotReady -> { motionStatus = r.message }
        }
    }

    // ---------------------------------------------------------------- analysis thread
    /**
     * Double-buffered "latest frame mailbox": one bitmap may be in flight in MediaPipe while the
     * newest camera frame waits in the other slot and is submitted the moment inference frees up
     * (stale queued frames are overwritten and counted as busy drops). MediaPipe LIVE_STREAM
     * ignores input while busy, so exactly one frame is ever in flight.
     */
    private class Slot(val bitmap: Bitmap, var captureNanos: Long = 0, var tsMs: Long = 0, var luma: Float = -1f)
    private val slots = arrayOfNulls<Slot>(2)
    private var inFlightSlot = -1
    private var queuedSlot = -1
    private var rowBuffer: ByteArray? = null
    @Volatile private var inFlight = false
    @Volatile private var inFlightSince = 0L
    private var lastTimestampMs = 0L
    private var lastCaptureNanos = 0L
    private val frameInterval = Ema(0.05f)

    /** Info about the frame currently in MediaPipe (written on analysis thread, read on result thread). */
    private class InFlightInfo(val captureNanos: Long, val w: Int, val h: Int, val luma: Float, val sendNanos: Long)
    @Volatile private var inFlightInfo: InFlightInfo? = null

    // counters
    private val cameraRate = RateCounter()
    private val inferRate = RateCounter()
    private val inferMs = Ema(0.1f)
    private val motionMsEma = Ema(0.1f)
    private val e2eMs = Ema(0.1f)
    private val camLatMs = Ema(0.1f)
    @Volatile private var analyzed = 0L
    @Volatile private var inferred = 0L
    @Volatile private var busyDrops = 0L
    @Volatile private var gapDrops = 0L
    @Volatile private var interruptions = 0
    private var hadPerson = false
    private var lastTracking: TrackingState? = null
    private var lastPublishNanos = 0L
    private var lastLogNanos = 0L
    private var lastPoseLogNanos = 0L

    private fun resetCounters() = analysisExecutor.execute {
        analyzed = 0; inferred = 0; busyDrops = 0; gapDrops = 0; interruptions = 0
        lastCaptureNanos = 0; hadPerson = false; lastTracking = null
    }

    private fun closeLandmarker() {
        landmarkerGen++
        landmarker?.close(); landmarker = null
        pendingSwap?.close(); pendingSwap = null
        modelLoadFailed = false
        inFlight = false; inFlightSlot = -1; queuedSlot = -1
    }

    private var landmarkerGen = 0 // analysis thread only
    private var modelLoadFailed = false
    /** GPU landmarker that finished initializing in the background; swapped in between frames. */
    private var pendingSwap: PoseLandmarkerHelper? = null
    private val gpuInitExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "haymaker-gpu-init") }

    /**
     * GPU init takes several seconds (OpenCL kernel compilation) while CPU init takes ~0.2 s, so when
     * GPU is requested we start on CPU immediately and hot-swap to GPU once it is ready.
     */
    private fun ensureLandmarker(): PoseLandmarkerHelper? {
        landmarker?.let { return it }
        if (modelLoadFailed) return null
        val s = settings
        val cfg = LandmarkerConfig(s.modelQuality, s.useGpu, s.minDetectionConfidence, s.minTrackingConfidence, s.minPresenceConfidence)
        val cpu = PoseLandmarkerHelper(appContext, cfg.copy(useGpu = false), ::onResult, ::onLandmarkerError)
        if (!cpu.setup()) {
            modelLoadFailed = true
            _status.value = CameraStatus.Error("Pose model failed to load", false)
            return null
        }
        landmarker = cpu
        if (cfg.useGpu) {
            val gen = landmarkerGen
            gpuInitExecutor.execute {
                val t0 = System.nanoTime()
                val gpu = PoseLandmarkerHelper(appContext, cfg, ::onResult, ::onLandmarkerError)
                val ok = gpu.setup(allowCpuFallback = false)
                Log.i(TAG, "GPU landmarker init ${if (ok) "ok" else "FAILED (staying on CPU)"} in ${(System.nanoTime() - t0) / 1_000_000} ms")
                analysisExecutor.execute {
                    if (ok && gen == landmarkerGen && landmarker != null) { pendingSwap?.close(); pendingSwap = gpu; trySwap() }
                    else if (ok) gpu.close()
                }
            }
        }
        return cpu
    }

    /** Analysis thread: swap to the warmed-up GPU landmarker when nothing is in flight. */
    private fun trySwap() {
        val next = pendingSwap ?: return
        if (inFlight) return
        landmarker?.close()
        landmarker = next
        pendingSwap = null
        Log.i(TAG, "Switched to ${next.delegate} landmarker")
    }

    private fun onLandmarkerError(e: RuntimeException, d: Delegate) {
        Log.e(TAG, "PoseLandmarker error on $d", e)
        analysisExecutor.execute {
            closeLandmarker()
            if (d == Delegate.GPU) settings = settings.copy(useGpu = false) // retry on CPU
        }
    }

    /** Camera capture timestamps may be in elapsedRealtime or uptime; convert to System.nanoTime(). */
    private fun toMonotonic(ts: Long, nowMono: Long): Long {
        val nowReal = SystemClock.elapsedRealtimeNanos()
        val captured = if (abs(nowReal - ts) < abs(nowMono - ts)) ts - (nowReal - nowMono) else ts
        return captured.coerceAtMost(nowMono)
    }

    private fun analyze(image: ImageProxy) {
        val now = System.nanoTime()
        try {
            analyzed++
            cameraRate.tick(now)
            val capture = toMonotonic(image.imageInfo.timestamp, now)
            if (lastCaptureNanos != 0L) {
                val dt = (capture - lastCaptureNanos).toFloat()
                val expected = frameInterval.value
                if (expected > 0f && dt > expected * 1.6f) gapDrops += ((dt / expected).roundToLong() - 1).coerceAtLeast(0)
                if (dt > 0) frameInterval.add(if (expected > 0f) minOf(dt, expected * 1.6f) else dt)
            }
            lastCaptureNanos = capture
            camLatMs.add((now - capture) / 1e6f)

            if (inFlight && now - inFlightSince > 1_000_000_000L) {
                Log.w(TAG, "inference result lost; recovering")
                inFlight = false; inFlightSlot = -1
            }
            ensureLandmarker() ?: return
            val w = image.width; val h = image.height
            if (slots.any { it != null && (it.bitmap.width != w || it.bitmap.height != h) } && !inFlight) {
                slots.fill(null); queuedSlot = -1
            }
            val idx = if (inFlightSlot == 0) 1 else 0
            if (queuedSlot == idx) busyDrops++ // overwrite a stale queued frame
            val slot = slots[idx]?.takeIf { it.bitmap.width == w && it.bitmap.height == h }
                ?: Slot(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)).also { slots[idx] = it }
            copyInto(image, slot.bitmap)?.let { slot.luma = it }
            var tsMs = capture / 1_000_000L
            if (tsMs <= lastTimestampMs) tsMs = lastTimestampMs + 1
            lastTimestampMs = tsMs
            slot.captureNanos = capture; slot.tsMs = tsMs
            queuedSlot = idx
            if (!inFlight) submitQueued()
        } catch (t: Throwable) {
            inFlight = false; inFlightSlot = -1
            Log.e(TAG, "analyze failed", t)
        } finally {
            image.close()
        }
    }

    /** Copies the RGBA ImageProxy into [bmp]; returns mean luma. */
    private fun copyInto(image: ImageProxy, bmp: Bitmap): Float? {
        val w = image.width; val h = image.height
        val plane = image.planes[0]
        val buf = plane.buffer
        val stride = plane.rowStride
        buf.rewind()
        val luma = PoseMath.meanLumaRgba(w, h, stride) { buf.get(it) }
        buf.rewind()
        if (stride == w * 4) {
            bmp.copyPixelsFromBuffer(buf)
        } else {
            val packed = rowBuffer?.takeIf { it.size == w * h * 4 } ?: ByteArray(w * h * 4).also { rowBuffer = it }
            for (row in 0 until h) {
                buf.position(row * stride)
                buf.get(packed, row * w * 4, w * 4)
            }
            bmp.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(packed))
        }
        return luma
    }

    /** Analysis thread only. */
    private fun submitQueued() {
        trySwap()
        val helper = landmarker
        val idx = queuedSlot
        if (idx < 0 || inFlight || helper == null) return
        val slot = slots[idx] ?: return
        queuedSlot = -1
        val send = System.nanoTime()
        inFlightInfo = InFlightInfo(slot.captureNanos, slot.bitmap.width, slot.bitmap.height, slot.luma, send)
        inFlightSlot = idx
        inFlightSince = send
        inFlight = true
        try {
            helper.detectAsync(slot.bitmap, slot.tsMs)
        } catch (t: Throwable) {
            inFlight = false; inFlightSlot = -1
            Log.e(TAG, "detectAsync failed", t)
        }
    }

    // ---------------------------------------------------------------- result thread
    private fun onResult(result: PoseLandmarkerResult) {
        val now = System.nanoTime()
        val info = inFlightInfo ?: return
        val capture = info.captureNanos
        val inferenceMs = (now - info.sendNanos) / 1e6f
        val pose = result.landmarks().firstOrNull()
        val landmarks: List<Landmark> = pose?.map { l ->
            Landmark(
                x = PoseMath.mirrorX(l.x()), y = l.y(), z = l.z(),
                visibility = l.visibility().orElse(0f), presence = l.presence().orElse(0f),
            )
        } ?: emptyList()
        val frame = PoseFrame(capture, landmarks, info.w, info.h, inferenceMs, info.luma)
        inFlight = false // bitmap is free again
        analysisExecutor.execute { if (!inFlight) { inFlightSlot = -1; submitQueued() } }

        inferred++
        inferRate.tick(now)
        inferMs.add(inferenceMs)
        if (hadPerson && !frame.hasPerson) interruptions++
        hadPerson = frame.hasPerson

        if (frame.hasPerson && now - lastPoseLogNanos > 1_000_000_000L && Log.isLoggable(POSE_TAG, Log.DEBUG)) {
            lastPoseLogNanos = now
            Log.d(POSE_TAG, PoseMath.describeCore(landmarks) + " engine=" + lastTracking)
        }
        latestFrameRef.set(frame)
        _frame.value = frame
        for (l in frameListeners) runCatching { l(frame) }.onFailure { Log.w(TAG, "frame listener", it) }

        val t0 = System.nanoTime()
        val update = synchronized(engineLock) {
            val e = engine ?: return@synchronized null
            try { e.process(frame) } catch (t: NotImplementedError) {
                engine = null; motionStatus = "Motion module not ready"; null
            } catch (t: Throwable) {
                Log.w(TAG, "motion engine failed", t); motionStatus = "Motion error: ${t.message}"; null
            }
        }
        val done = System.nanoTime()
        if (update != null) {
            motionMsEma.add((done - t0) / 1e6f)
            if (lastTracking == TrackingState.GOOD && update.tracking == TrackingState.LOST) interruptions++
            lastTracking = update.tracking
            latestMotionRef.set(update)
            _motion.value = update
            if (update.events.isNotEmpty()) {
                for (ev in update.events) {
                    eventQueue.offer(ev)
                }
                while (eventQueue.size > 512) eventQueue.poll()
                _eventLog.value = (update.events.reversed().map { LoggedEvent(it, done) } + _eventLog.value).take(60)
            }
        }
        e2eMs.add((done - capture) / 1e6f)

        if (done - lastPublishNanos > 250_000_000L) {
            lastPublishNanos = done
            val m = TrackingMetrics(
                cameraFps = cameraRate.rate(done), inferenceFps = inferRate.rate(done),
                inferenceMs = inferMs.value, motionMs = motionMsEma.value, cameraLatencyMs = camLatMs.value, endToEndMs = e2eMs.value,
                framesAnalyzed = analyzed, framesInferred = inferred, busyDrops = busyDrops, cameraGapDrops = gapDrops,
                trackingInterruptions = interruptions,
                delegate = landmarker?.delegate?.name ?: "-", model = settings.modelQuality.label,
                analysisSize = "${frame.imageWidth}x${frame.imageHeight}", meanLuma = frame.meanLuma,
                motionStatus = motionStatus,
            )
            _metrics.value = m
            if (done - lastLogNanos > 2_000_000_000L) {
                lastLogNanos = done
                Log.i(
                    TAG, "metrics camFps=%.1f infFps=%.1f infMs=%.1f motionMs=%.2f camLatMs=%.1f e2eMs=%.1f analyzed=%d inferred=%d busyDrops=%d gapDrops=%d person=%b lm=%d luma=%.0f delegate=%s model=%s size=%s motion=%s".format(
                        m.cameraFps, m.inferenceFps, m.inferenceMs, m.motionMs, m.cameraLatencyMs, m.endToEndMs, m.framesAnalyzed, m.framesInferred,
                        m.busyDrops, m.cameraGapDrops, frame.hasPerson, frame.landmarks.size, m.meanLuma, m.delegate, m.model,
                        m.analysisSize, m.motionStatus,
                    )
                )
            }
        }
    }
}
