package com.stressdetector.mobile.visual.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Process
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.stressdetector.mobile.visual.domain.VisualFrame
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRoiLock
import com.stressdetector.mobile.visual.domain.VisualThermalTier
import com.stressdetector.mobile.visual.inference.VisualLandmarkers
import com.stressdetector.mobile.visual.processing.VisualObservationEngine
import com.stressdetector.mobile.visual.processing.VisualSelection
import java.util.concurrent.Executors

/**
 * One owner for the visible preview and analyzer. It never calls unbindAll() or acquires an
 * audio/Watch service. All native inference and close operations use the same worker.
 */
internal class ForegroundVisualCamera(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val previewView: PreviewView,
    private val rotation: Int,
    private val preferredLens: VisualLens = VisualLens.FRONT,
    private val selection: VisualSelection?,
    private val engine: VisualObservationEngine?,
    private val roiLockProvider: () -> VisualRoiLock? = { engine?.activeRoiLock() },
    private val onQuality: (VisualQuality) -> Unit
) : AutoCloseable {
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor { job ->
        Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            job.run()
        }.apply { name = "Verbatim visual inference" }
    }
    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> start()
            Lifecycle.Event.ON_PAUSE -> release(VisualQuality.PAUSED)
            else -> Unit
        }
    }
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var token: Long? = null
    private var bindingVersion = 0
    private var requested = false
    private var closed = false

    @Volatile private var epoch = 0
    private var landmarkers: VisualLandmarkers? = null
    private var lastFrameMs = -1L

    init {
        owner.lifecycle.addObserver(lifecycleObserver)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
    }

    private fun start() {
        if (closed || requested || preview != null || selection?.paused == true) return
        if (!allowed()) {
            release(VisualQuality.UNAVAILABLE)
            return
        }
        requested = true
        val current = ++bindingVersion
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (closed || current != bindingVersion || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                return@addListener
            }
            requested = false
            try {
                bind(future.get(), current)
            } catch (_: Exception) {
                release(VisualQuality.UNAVAILABLE)
            }
        }, main)
    }

    private fun bind(cameraProvider: ProcessCameraProvider, current: Int) {
        provider = cameraProvider
        val primarySelector = if (preferredLens == VisualLens.BACK) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }
        val fallbackSelector = if (preferredLens == VisualLens.BACK) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        val selector = when {
            cameraProvider.hasCamera(primarySelector) -> primarySelector
            cameraProvider.hasCamera(fallbackSelector) -> fallbackSelector
            else -> error("No camera")
        }
        val view = Preview.Builder().setTargetRotation(rotation).build()
        view.surfaceProvider = previewView.surfaceProvider
        preview = view
        if (selection == null || engine == null) {
            cameraProvider.bindToLifecycle(owner, selector, view)
            onQuality(VisualQuality.VALID)
            return
        }
        val binding = engine.bindCamera(selection.sessionId) ?: return release(VisualQuality.PAUSED)
        token = binding
        epoch = current
        val frames = ImageAnalysis.Builder()
            .setTargetRotation(rotation)
            .setOutputImageRotationEnabled(true)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                ).build()
            ).build()
        analysis = frames
        val camera = cameraProvider.bindToLifecycle(owner, selector, view, frames)
        val capability = CaptureCapabilityProbe.probe(camera.cameraInfo, preferredLens)
        engine.reportCapability(binding, capability)
        val realtime = capability.realtimeClock
        frames.setAnalyzer(worker) { frame -> analyze(frame, current, binding, realtime) }
    }

    private fun analyze(frame: ImageProxy, current: Int, binding: Long, realtime: Boolean) {
        val arrivalNs = SystemClock.elapsedRealtimeNanos()
        try {
            if (current != epoch) return
            if (!allowed()) {
                failOnMain(current, VisualQuality.UNAVAILABLE)
                return
            }
            val tier = engine?.currentThermalTier() ?: VisualThermalTier.NOMINAL
            if (tier.cameraSuspended) {
                failOnMain(current, VisualQuality.THERMAL)
                return
            }
            val timestamp = frame.imageInfo.timestamp / 1_000_000L
            if (lastFrameMs >= 0 && timestamp - lastFrameMs < tier.faceMinIntervalMs) return
            lastFrameMs = timestamp
            val analyzer = landmarkers ?: VisualLandmarkers(context, requireNotNull(selection).config).also { landmarkers = it }
            val rotationDegrees = frame.imageInfo.rotationDegrees
            val pixels = copyBitmap(frame)
            try {
                val result = analyzer.analyze(
                    bitmap = pixels,
                    timestampMs = timestamp,
                    rotation = rotationDegrees,
                    roiLock = roiLockProvider(),
                    allowPose = tier.poseEnabled,
                    poseIntervalOverrideMs = tier.poseMinIntervalMs.takeIf { tier.poseEnabled },
                    preferPowerSavePose = tier == VisualThermalTier.ADAPTIVE_STEP_DOWN
                )
                if (current == epoch) {
                    engine?.acceptFrame(
                        binding,
                        VisualFrame(
                            rawTimestampNs = frame.imageInfo.timestamp,
                            receivedAtElapsedNs = arrivalNs,
                            realtimeClock = realtime,
                            quality = result.quality,
                            values = result.values,
                            asymmetries = result.asymmetries,
                            faceRan = result.faceRan,
                            poseRan = result.poseRan,
                            headYawDeg = result.headPose?.yaw,
                            headPitchDeg = result.headPose?.pitch,
                            headRollDeg = result.headPose?.roll,
                            blinkScore = result.blinkScore,
                            handsVisible = result.handsVisible,
                            torsoVisible = result.torsoVisible,
                            overlay = result.overlay,
                            peakAnchorVelocityPerSec = result.peakAnchorVelocityPerSec,
                            blockingZone = result.blockingZone,
                            blockingScore = result.blockingScore,
                            pacifyingGesture = result.pacifyingGesture,
                            pacifyingScore = result.pacifyingScore,
                            lowerBodyVisible = result.lowerBodyVisible,
                            liveAuIntensities = result.liveAuIntensities,
                            liveAuPresences = result.liveAuPresences,
                            auBackendLabel = result.auBackendLabel,
                            poseBackendLabel = result.poseBackendLabel,
                            engineNotice = result.engineNotice
                        )
                    )
                }
            } finally {
                if (!pixels.isRecycled) pixels.recycle()
            }
        } catch (_: Exception) {
            failOnMain(current, VisualQuality.UNAVAILABLE)
        } catch (_: LinkageError) {
            failOnMain(current, VisualQuality.UNAVAILABLE)
        } finally {
            frame.close()
        }
    }

    private fun copyBitmap(frame: ImageProxy): Bitmap {
        val plane = frame.planes[0]
        val paddedWidth = plane.rowStride / plane.pixelStride
        val buffer = plane.buffer
        buffer.rewind()
        val target = Bitmap.createBitmap(paddedWidth, frame.height, Bitmap.Config.ARGB_8888)
        try {
            if (buffer.remaining() >= target.byteCount) {
                target.copyPixelsFromBuffer(buffer)
                if (paddedWidth == frame.width) return target
                return Bitmap.createBitmap(target, 0, 0, frame.width, frame.height).also { target.recycle() }
            }
            // Some HALs omit padding at the end of the last row.
            val packed = java.nio.ByteBuffer.allocate(frame.width * frame.height * plane.pixelStride)
            repeat(frame.height) { row ->
                val start = row * plane.rowStride
                buffer.limit(start + frame.width * plane.pixelStride)
                buffer.position(start)
                packed.put(buffer)
            }
            packed.rewind()
            return Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).apply {
                copyPixelsFromBuffer(packed)
            }.also { target.recycle() }
        } catch (failure: Exception) {
            target.recycle()
            throw failure
        }
    }

    private fun failOnMain(current: Int, quality: VisualQuality) = main.execute {
        if (current == bindingVersion && !closed) release(quality)
    }

    private fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun release(reason: VisualQuality) {
        bindingVersion++
        epoch = 0
        requested = false
        analysis?.clearAnalyzer()
        preview?.surfaceProvider = null
        val owned = listOfNotNull(preview, analysis)
        if (owned.isNotEmpty()) provider?.unbind(*owned.toTypedArray())
        preview = null
        analysis = null
        selection?.let { engine?.cameraEnded(it.sessionId, token, reason) }
        token = null
        worker.execute {
            try {
                landmarkers?.close()
            } finally {
                landmarkers = null
                lastFrameMs = -1L
            }
        }
        onQuality(reason)
    }

    override fun close() {
        if (closed) return
        closed = true
        owner.lifecycle.removeObserver(lifecycleObserver)
        release(VisualQuality.PAUSED)
        worker.shutdown()
    }
}
