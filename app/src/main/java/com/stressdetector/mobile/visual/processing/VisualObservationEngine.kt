package com.stressdetector.mobile.visual.processing

import com.stressdetector.mobile.domain.engine.SessionTimeline
import com.stressdetector.mobile.visual.capture.CameraCapabilitySnapshot
import com.stressdetector.mobile.visual.capture.FrameClockMapper
import com.stressdetector.mobile.visual.data.VisualEvidenceWrite
import com.stressdetector.mobile.visual.data.VisualObservationRepository
import com.stressdetector.mobile.visual.domain.VisualBehavioralState
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualEngineProfile
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualEvidence
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualFrame
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualModality
import com.stressdetector.mobile.visual.domain.VisualOverlaySnapshot
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPipelineState
import com.stressdetector.mobile.visual.domain.VisualPolicy
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRoiLock
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import com.stressdetector.mobile.visual.domain.VisualThermalTier
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

data class VisualSelection(
    val sessionId: String,
    val config: VisualConfig,
    val sessionPaused: Boolean = false,
    val cameraPaused: Boolean = false,
    val thermalPaused: Boolean = false,
    val thermalTier: VisualThermalTier = VisualThermalTier.NOMINAL,
    val thermalManualOverride: Boolean = false
) {
    val userPaused: Boolean get() = sessionPaused || cameraPaused
    val paused: Boolean get() = userPaused || thermalPaused
    val pipelineState: VisualPipelineState
        get() = when {
            thermalPaused -> VisualPipelineState.THERMAL_PAUSED
            paused -> VisualPipelineState.PAUSED
            thermalTier == VisualThermalTier.ADAPTIVE_STEP_DOWN ||
                thermalTier == VisualThermalTier.FACE_ONLY -> VisualPipelineState.THERMAL_ADAPTIVE
            else -> VisualPipelineState.RUNNING
        }
}

data class VisualLiveTelemetry(
    val quality: VisualQuality = VisualQuality.PREPARING,
    val pipelineState: VisualPipelineState = VisualPipelineState.IDLE,
    val faceObserved: Boolean = false,
    val bodyObserved: Boolean = false,
    val faceCalibrated: Boolean = false,
    val bodyCalibrated: Boolean = false,
    val calibrationProgress: Double = 0.0,
    val validFrames: Long = 0L,
    val estimatedFps: Double? = null,
    val faceFps: Double? = null,
    val poseFps: Double? = null,
    val headYawDeg: Double? = null,
    val headPitchDeg: Double? = null,
    val headRollDeg: Double? = null,
    val gazeHorizontal: Double? = null,
    val gazeVertical: Double? = null,
    val blinkCount: Int = 0,
    val blinkRatePerMin: Double? = null,
    val baselineBlinkRatePerMin: Double? = null,
    val bodyOrientationDeg: Double? = null,
    val handsVisible: Boolean = false,
    val torsoVisible: Boolean = false,
    val lowerBodyVisible: Boolean = false,
    val behavioralState: VisualBehavioralState = VisualBehavioralState.BASELINE_CALIBRATING,
    val activeBlockingZone: VisualBlockingZone? = null,
    val activePacifyingGesture: VisualPacifyingGesture? = null,
    val pacifyingEventCount: Int = 0,
    val peakAnchorVelocityPerSec: Double? = null,
    val roiLock: VisualRoiLock? = null,
    val liveFeatures: Map<VisualFeature, Double> = emptyMap(),
    val capability: CameraCapabilitySnapshot? = null,
    val clockUncertaintyMs: Long? = null,
    val thermalTier: VisualThermalTier = VisualThermalTier.NOMINAL,
    val thermalStatusCode: Int = VisualThermalPolicy.STATUS_NONE,
    val thermalPoseSuspended: Boolean = false,
    val pendingWriteCount: Int = 0,
    val liveAuIntensities: Map<Int, Double> = emptyMap(),
    val liveAuPresences: Map<Int, Double> = emptyMap(),
    val auBackendLabel: String = "LibreFace 2.0 INT8 ONNX",
    val poseBackendLabel: String = "MoveNet Lightning INT8",
    val engineNotice: String? = null
)

@Suppress("TooManyFunctions")
class VisualObservationEngine internal constructor(
    private val persistBatch: suspend (List<VisualEvidenceWrite>) -> Unit,
    private val flushIntervalMs: Long = DEFAULT_FLUSH_INTERVAL_MS
) {
    constructor(repository: VisualObservationRepository) : this(repository::saveBatch)

    internal constructor(
        persistEvidence: suspend (String, String, VisualEvidence) -> Unit
    ) : this(
        persistBatch = { batch ->
            batch.forEach { item -> persistEvidence(item.sessionId, item.id, item.evidence) }
        },
        flushIntervalMs = 200L
    )

    private sealed interface WriterCommand {
        data class Enqueue(val write: VisualEvidenceWrite) : WriterCommand
        data class Flush(val sessionId: String, val done: CompletableDeferred<Unit>) : WriterCommand
    }

    private val lock = Any()
    private val writer = Channel<WriterCommand>(Channel.UNLIMITED)
    private val pendingWrites = AtomicInteger(0)
    private val selectionState = MutableStateFlow<VisualSelection?>(null)
    val selection = selectionState.asStateFlow()
    private val qualityState = MutableStateFlow(VisualQuality.PREPARING)
    val quality = qualityState.asStateFlow()
    private val telemetryState = MutableStateFlow(VisualLiveTelemetry())
    val telemetry = telemetryState.asStateFlow()
    private val overlayState = MutableStateFlow<VisualOverlaySnapshot?>(null)
    val overlay = overlayState.asStateFlow()
    private val failureState = MutableStateFlow(false)
    val storageFailed = failureState.asStateFlow()
    private var timeline: SessionTimeline? = null
    private var capture: Capture? = null
    private var preservedCapture: Capture? = null
    @Volatile private var currentRoiLock: VisualRoiLock? = null
    private var lastSessionId: String? = null
    private var sequence = 0L
    private var epoch = 0L
    private var gap: Pair<Long, VisualQuality>? = null
    private var poseGapStartMs: Long? = null
    private var thermalStatusCode = VisualThermalPolicy.STATUS_NONE

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runWriterLoop()
        }
    }

    private suspend fun runWriterLoop() {
        while (true) {
            when (val first = writer.receive()) {
                is WriterCommand.Flush -> {
                    val remaining = pendingWrites.get().coerceAtLeast(0)
                    telemetryState.update { it.copy(pendingWriteCount = remaining) }
                    first.done.complete(Unit)
                }
                is WriterCommand.Enqueue -> {
                    val batch = mutableListOf(first.write)
                    val flushes = mutableListOf<CompletableDeferred<Unit>>()
                    val deadlineMs = System.currentTimeMillis() + flushIntervalMs
                    while (batch.size < MAX_TX_BATCH_SIZE) {
                        var drainedImmediate = true
                        while (batch.size < MAX_TX_BATCH_SIZE) {
                            val next = writer.tryReceive().getOrNull() ?: run {
                                drainedImmediate = false
                                null
                            } ?: break
                            when (next) {
                                is WriterCommand.Enqueue -> batch += next.write
                                is WriterCommand.Flush -> flushes += next.done
                            }
                        }
                        if (flushes.isNotEmpty() || batch.size >= MAX_TX_BATCH_SIZE) break
                        val remainingMs = deadlineMs - System.currentTimeMillis()
                        if (remainingMs <= 0L) break
                        if (!drainedImmediate) {
                            val awaited = withTimeoutOrNull(remainingMs) { writer.receive() } ?: break
                            when (awaited) {
                                is WriterCommand.Enqueue -> batch += awaited.write
                                is WriterCommand.Flush -> {
                                    flushes += awaited.done
                                    break
                                }
                            }
                        }
                    }
                    try {
                        persistBatch(batch)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        val activeId = selection.value?.sessionId ?: synchronized(lock) { lastSessionId }
                        if (batch.any { it.sessionId == activeId }) {
                            failureState.value = true
                        }
                    } finally {
                        val remaining = pendingWrites.addAndGet(-batch.size).coerceAtLeast(0)
                        telemetryState.update { it.copy(pendingWriteCount = remaining) }
                        flushes.forEach { it.complete(Unit) }
                    }
                }
            }
        }
    }

    internal fun configure(clock: SessionTimeline, config: VisualConfig) = synchronized(lock) {
        if (timeline != null) return@synchronized
        timeline = clock
        preservedCapture = null
        currentRoiLock = null
        poseGapStartMs = null
        thermalStatusCode = VisualThermalPolicy.STATUS_NONE
        if (clock.sessionId != lastSessionId) {
            sequence = 0L
            epoch = 0L
            lastSessionId = clock.sessionId
        }
        failureState.value = false
        qualityState.value = VisualQuality.PREPARING
        telemetryState.value = VisualLiveTelemetry(quality = VisualQuality.PREPARING, pipelineState = VisualPipelineState.PREPARING)
        overlayState.value = null
        selectionState.value = VisualSelection(clock.sessionId, config)
        val time = clock.currentElapsedMillis()
        gap = time to VisualQuality.PREPARING
        emit(VisualEventKind.STARTED, time, time, VisualQuality.PREPARING, config = config)
    }

    internal fun switchLens(sessionId: String, lens: VisualLens) = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId } ?: return@synchronized
        if (selected.config.lens == lens) return@synchronized
        val time = timeline?.currentElapsedMillis() ?: 0L
        closePoseCoverageGap(time)
        preservedCapture = null
        currentRoiLock = null
        selectionState.value = selected.copy(config = selected.config.copy(lens = lens))
        enqueueFlush(sessionId)
    }

    internal fun setEngineProfile(sessionId: String, profile: VisualEngineProfile) = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId } ?: return@synchronized
        if (selected.config.engineProfile == profile) return@synchronized
        val time = timeline?.currentElapsedMillis() ?: 0L
        closePoseCoverageGap(time)
        capture?.let { active ->
            flush(active, time)
            capture = null
        }
        preservedCapture = null
        selectionState.value = selected.copy(config = selected.config.copy(engineProfile = profile))
        telemetryState.value = telemetryState.value.copy(
            quality = if (selected.paused) telemetryState.value.quality else VisualQuality.PREPARING,
            liveAuIntensities = emptyMap(),
            liveAuPresences = emptyMap(),
            auBackendLabel = profile.label,
            engineNotice = null
        )
        enqueueFlush(sessionId)
    }

    internal fun setRoiLock(sessionId: String, roiLock: VisualRoiLock?) = synchronized(lock) {
        if (selection.value?.sessionId != sessionId && timeline?.sessionId != sessionId) return@synchronized
        currentRoiLock = roiLock
        telemetryState.value = telemetryState.value.copy(roiLock = roiLock)
    }

    internal fun activeRoiLock(): VisualRoiLock? = currentRoiLock

    internal fun currentThermalTier(): VisualThermalTier =
        selectionState.value?.thermalTier ?: VisualThermalTier.NOMINAL

    internal fun updateThermalStatus(sessionId: String, statusCode: Int) = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId } ?: return@synchronized
        val clock = timeline ?: return@synchronized
        thermalStatusCode = statusCode
        val decision = VisualThermalPolicy.resolve(
            statusCode = statusCode,
            currentlyThermalPaused = selected.thermalPaused,
            manualOverrideActive = selected.thermalManualOverride
        )
        val changed = selected.thermalTier != decision.tier ||
            selected.thermalPaused != decision.thermalPaused ||
            selected.thermalManualOverride != decision.manualOverrideActive
        if (!changed) {
            telemetryState.value = telemetryState.value.copy(
                thermalStatusCode = statusCode,
                pendingWriteCount = pendingWrites.get()
            )
            return@synchronized
        }
        val time = clock.currentElapsedMillis()
        capture?.let { active ->
            active.chunks.forEach { (feature, chunk) -> emitChunk(feature, chunk, active) }
            active.chunks.clear()
        }
        if (decision.tier != VisualThermalTier.FACE_ONLY) {
            closePoseCoverageGap(time)
        }
        val updatedSelection = selected.copy(
            thermalPaused = decision.thermalPaused,
            thermalTier = decision.tier,
            thermalManualOverride = decision.manualOverrideActive
        )
        val poseSuspended = decision.tier == VisualThermalTier.FACE_ONLY && updatedSelection.config.body
        when {
            decision.thermalPaused && !selected.thermalPaused -> {
                detach(time, VisualQuality.THERMAL, preserveForResume = true)
                selectionState.value = updatedSelection
            }
            !decision.thermalPaused && selected.thermalPaused -> {
                closeGap(time)
                emit(VisualEventKind.RESUMED, time, time, VisualQuality.PREPARING)
                gap = time to VisualQuality.PREPARING
                if (poseSuspended) poseGapStartMs = time
                selectionState.value = updatedSelection
                qualityState.value = VisualQuality.PREPARING
                telemetryState.value = telemetryState.value.copy(
                    quality = VisualQuality.PREPARING,
                    pipelineState = pipelineStateFor(VisualQuality.PREPARING, updatedSelection),
                    thermalTier = decision.tier,
                    thermalStatusCode = statusCode,
                    thermalPoseSuspended = poseSuspended,
                    roiLock = currentRoiLock,
                    pendingWriteCount = pendingWrites.get()
                )
            }
            else -> {
                if (poseSuspended && poseGapStartMs == null) {
                    poseGapStartMs = time
                    capture?.clearBodyTransientState()
                }
                selectionState.value = updatedSelection
                telemetryState.value = telemetryState.value.copy(
                    pipelineState = pipelineStateFor(qualityState.value, updatedSelection),
                    thermalTier = decision.tier,
                    thermalStatusCode = statusCode,
                    thermalPoseSuspended = poseSuspended,
                    bodyObserved = if (poseSuspended) false else telemetryState.value.bodyObserved,
                    activeBlockingZone = if (poseSuspended) null else telemetryState.value.activeBlockingZone,
                    activePacifyingGesture = if (poseSuspended) null else telemetryState.value.activePacifyingGesture,
                    pendingWriteCount = pendingWrites.get()
                )
            }
        }
        enqueueFlush(sessionId)
    }

    internal fun resumeFromThermalPause(sessionId: String) = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId } ?: return@synchronized
        val clock = timeline ?: return@synchronized
        if (!selected.thermalPaused) return@synchronized
        val time = clock.currentElapsedMillis()
        val nextTier = if (thermalStatusCode >= VisualThermalPolicy.STATUS_SEVERE) {
            VisualThermalTier.FACE_ONLY
        } else {
            VisualThermalTier.ADAPTIVE_STEP_DOWN
        }
        val poseSuspended = nextTier == VisualThermalTier.FACE_ONLY && selected.config.body
        closeGap(time)
        emit(VisualEventKind.RESUMED, time, time, VisualQuality.PREPARING)
        gap = time to VisualQuality.PREPARING
        if (poseSuspended) poseGapStartMs = time
        val updatedSelection = selected.copy(
            thermalPaused = false,
            thermalTier = nextTier,
            thermalManualOverride = true
        )
        selectionState.value = updatedSelection
        qualityState.value = VisualQuality.PREPARING
        telemetryState.value = telemetryState.value.copy(
            quality = VisualQuality.PREPARING,
            pipelineState = pipelineStateFor(VisualQuality.PREPARING, updatedSelection),
            thermalTier = nextTier,
            thermalStatusCode = thermalStatusCode,
            thermalPoseSuspended = poseSuspended,
            roiLock = currentRoiLock,
            pendingWriteCount = pendingWrites.get()
        )
        enqueueFlush(sessionId)
    }

    internal fun recalibrateBaseline(sessionId: String) = synchronized(lock) {
        val clock = timeline ?: return@synchronized
        if (selection.value?.sessionId != sessionId) return@synchronized
        val time = clock.currentElapsedMillis()
        val activeCapture = capture ?: preservedCapture
        activeCapture?.let { cap ->
            cap.chunks.forEach { (feature, chunk) -> emitChunk(feature, chunk, cap) }
            cap.chunks.clear()
            cap.detectors.values.forEach { it.recalibrate() }
            cap.baselineBlinkRatePerMin = null
            cap.blinkCount = 0
            cap.faceObservedMs = 0L
            cap.pacifyingTimestampsMs.clear()
            cap.pacifyingEventCount = 0
        }
        qualityState.value = VisualQuality.CALIBRATING
        telemetryState.value = telemetryState.value.copy(
            quality = VisualQuality.CALIBRATING,
            faceCalibrated = false,
            bodyCalibrated = false,
            calibrationProgress = 0.0,
            baselineBlinkRatePerMin = null,
            behavioralState = VisualBehavioralState.BASELINE_CALIBRATING,
            pacifyingEventCount = 0
        )
        emit(VisualEventKind.BASELINE_RESET, time, time, VisualQuality.CALIBRATING, active = capture)
        enqueueFlush(sessionId)
    }

    internal fun bindCamera(sessionId: String): Long? = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId && !it.paused } ?: return@synchronized null
        val resumeTime = timeline?.currentElapsedMillis() ?: 0L
        epoch++
        val restored = preservedCapture?.takeIf { it.config == selected.config }
        preservedCapture = null
        capture = if (restored != null) {
            restored.rebind(epoch, resumeTime)
            restored
        } else {
            Capture(epoch, selected.config)
        }
        epoch
    }

    internal fun reportCapability(token: Long, capability: CameraCapabilitySnapshot) = synchronized(lock) {
        val active = capture?.takeIf { it.epoch == token } ?: return@synchronized
        active.capability = capability
        telemetryState.value = telemetryState.value.copy(capability = capability)
    }

    internal fun acceptFrame(token: Long, frame: VisualFrame) = synchronized(lock) {
        val clock = timeline ?: return@synchronized
        val active = capture?.takeIf { it.epoch == token } ?: return@synchronized
        val stamp = active.mapper.map(frame.rawTimestampNs, frame.receivedAtElapsedNs, frame.realtimeClock) ?: return@synchronized
        val time = clock.captureElapsedMillis(stamp.elapsedNs) ?: return@synchronized
        if (time <= active.lastTime) return@synchronized
        if (active.lastTime >= 0L && time - active.lastTime > MAX_FRAME_GAP_MS) {
            changeQuality(active.lastTime, VisualQuality.UNAVAILABLE)
            flush(active, active.lastTime)
        }
        active.lastTime = time
        active.frame = frame
        active.clockNs = stamp.elapsedNs
        active.uncertainty = stamp.uncertaintyMs
        val quality = when {
            frame.quality != VisualQuality.VALID -> frame.quality
            frame.values.isEmpty() -> VisualQuality.OBSCURED
            else -> VisualQuality.VALID
        }
        changeQuality(time, quality)
        val usable = quality == VisualQuality.VALID
        if (usable) {
            if (active.firstValidMs < 0L) active.firstValidMs = time
            active.validFrames++
            if (frame.faceRan) {
                if (active.firstFaceMs < 0L) active.firstFaceMs = time
                active.faceFrames++
                if (active.lastFaceTimeMs >= 0L && time - active.lastFaceTimeMs <= MAX_FRAME_GAP_MS) {
                    active.faceObservedMs += time - active.lastFaceTimeMs
                }
                active.lastFaceTimeMs = time
                updateBlinkTracker(active, time, frame.blinkScore)
                frame.peakAnchorVelocityPerSec?.let { active.lastPeakVelocity = it }
                val yaw = frame.headYawDeg
                val pitch = frame.headPitchDeg
                if (yaw != null && pitch != null && yaw.isFinite() && pitch.isFinite()) {
                    val prevYaw = active.prevHeadYawDeg
                    val prevPitch = active.prevHeadPitchDeg
                    if (prevYaw != null && prevPitch != null) {
                        val delta = abs(yaw - prevYaw) + abs(pitch - prevPitch)
                        if (delta <= FREEZE_HEAD_DELTA_MAX_DEG) {
                            active.freezeLowMotionFrames++
                        } else {
                            active.freezeLowMotionFrames = 0
                        }
                    }
                    active.prevHeadYawDeg = yaw
                    active.prevHeadPitchDeg = pitch
                }
            }
            if (frame.poseRan) {
                if (active.firstPoseMs < 0L) active.firstPoseMs = time
                active.poseFrames++
                active.lastBodyValues = frame.values.filterKeys { it.modality == VisualModality.BODY }
                active.lastHandsVisible = frame.handsVisible
                active.lastTorsoVisible = frame.torsoVisible
                active.lastLowerBodyVisible = frame.lowerBodyVisible
                active.lastBlockingZone = frame.blockingZone
                active.lastPacifyingGesture = frame.pacifyingGesture
                if (frame.pacifyingGesture != null) {
                    val lastPacifying = active.pacifyingTimestampsMs.lastOrNull()
                    if (lastPacifying == null || time - lastPacifying >= PACIFYING_COOLDOWN_MS) {
                        active.pacifyingTimestampsMs += time
                        active.pacifyingEventCount++
                    }
                }
                active.pacifyingTimestampsMs.removeAll { time - it > PACIFYING_WINDOW_MS }
            }
            overlayState.value = frame.overlay
        } else {
            active.lastFaceTimeMs = -1L
            active.blinkActive = false
            active.lastBodyValues = emptyMap()
            active.lastHandsVisible = false
            active.lastTorsoVisible = false
            active.lastLowerBodyVisible = false
            active.lastBlockingZone = null
            active.lastPacifyingGesture = null
            active.lastPeakVelocity = null
            overlayState.value = null
        }

        active.detectors.forEach { (feature, detector) ->
            val modalityRan = when (feature.modality) {
                VisualModality.FACE -> !usable || frame.faceRan
                VisualModality.BODY -> !usable || frame.poseRan
            }
            if (modalityRan) {
                processMeasurement(
                    active = active,
                    feature = feature,
                    detector = detector,
                    time = time,
                    value = frame.values[feature]?.takeIf { usable },
                    asymmetry = frame.asymmetries[feature]?.takeIf { usable }
                )
            }
        }
        publishQuality(active, quality, time, frame)
    }

    private fun processMeasurement(
        active: Capture,
        feature: VisualFeature,
        detector: MovementDetector,
        time: Long,
        value: Double?,
        asymmetry: Double?
    ) {
        val previous = detector.active
        val episode = detector.add(time, value, asymmetry)
        if (episode != null) emitEpisode(feature, episode, active)
        val candidate = detector.active
        if (candidate != null && active.uncertainty <= VisualPolicy.MAX_SYNC_UNCERTAINTY_MS) {
            val kind = when {
                previous?.onsetMs != candidate.onsetMs -> VisualEventKind.CANDIDATE_OPENED
                previous.apexMs != candidate.apexMs && time - (active.lastUpdate[feature] ?: 0L) >= 1_000L ->
                    VisualEventKind.CANDIDATE_UPDATED
                else -> null
            }
            if (kind != null) {
                active.lastUpdate[feature] = time
                emit(kind, candidate.onsetMs, candidate.endMs, VisualQuality.VALID, feature, active, episode = candidate)
            }
        }
        if (value != null) {
            val interval = active.chunks.getOrPut(feature) { Chunk(time) }
            interval.add(time, value)
            if (time - interval.start >= CHUNK_MS) {
                emitChunk(feature, interval, active)
                active.chunks.remove(feature)
            }
        } else {
            active.chunks.remove(feature)?.let { emitChunk(feature, it, active) }
        }
    }

    private fun publishQuality(active: Capture, quality: VisualQuality, time: Long, frame: VisualFrame) {
        val enabledDetectors = active.detectors.entries.filter { (_, det) -> det.calibrated }
        val activeDetectorsCount = enabledDetectors.size
        val anyCalibrated = activeDetectorsCount > 0 || active.detectors.values.all { it.calibrated }
        val publishedQuality = when {
            quality != VisualQuality.VALID -> quality
            active.uncertainty > VisualPolicy.MAX_SYNC_UNCERTAINTY_MS -> VisualQuality.CLOCK
            !anyCalibrated -> VisualQuality.CALIBRATING
            else -> VisualQuality.VALID
        }
        val qualityChanged = qualityState.value != publishedQuality
        val faceDetectors = active.detectors.filterKeys { it.modality == VisualModality.FACE }.values
        val bodyDetectors = active.detectors.filterKeys { it.modality == VisualModality.BODY }.values
        val faceCalibratedNow = faceDetectors.isNotEmpty() && faceDetectors.any { it.calibrated }
        val bodyCalibratedNow = bodyDetectors.isNotEmpty() && bodyDetectors.any { it.calibrated }
        val calibrationChanged = telemetryState.value.faceCalibrated != faceCalibratedNow ||
            telemetryState.value.bodyCalibrated != bodyCalibratedNow
        if (qualityChanged && time - active.lastPublishedMs >= 250L) {
            qualityState.value = publishedQuality
            active.lastPublishedMs = time
        }
        val calibrationProgress = active.detectors.values.maxOfOrNull { it.calibrationProgress } ?: 0.0
        val blinkRate = if (active.faceObservedMs >= MIN_BLINK_RATE_MS) {
            active.blinkCount * 60_000.0 / active.faceObservedMs.toDouble()
        } else {
            null
        }
        if (anyCalibrated && active.baselineBlinkRatePerMin == null && blinkRate != null && active.faceObservedMs >= MIN_BASELINE_BLINK_MS) {
            active.baselineBlinkRatePerMin = blinkRate
        }
        val usable = quality == VisualQuality.VALID
        val arousalShift = if (!anyCalibrated || !usable) {
            false
        } else {
            val blinkBaseline = active.baselineBlinkRatePerMin
            val blinkShift = blinkRate != null && blinkBaseline != null &&
                abs(blinkRate - blinkBaseline) / maxOf(blinkBaseline, 6.0) >= 0.45
            val shoulderZ = active.detectors[VisualFeature.SHOULDER_ELEVATION]?.lastZ ?: 0.0
            val browTensionZ = active.detectors[VisualFeature.BROW_TENSION_COMPOSITE]?.lastZ ?: 0.0
            val browLowerZ = active.detectors[VisualFeature.BROW_LOWER]?.lastZ ?: 0.0
            val lipPressZ = active.detectors[VisualFeature.LIP_PRESS_TIGHTEN]?.lastZ ?: 0.0
            val handsStill = !active.lastHandsVisible ||
                (active.lastBodyValues[VisualFeature.HAND_ACTIVITY] ?: 0.0) <= FREEZE_HAND_ACTIVITY_MAX
            val posturalFreeze = active.freezeLowMotionFrames >= FREEZE_MIN_FRAMES &&
                handsStill &&
                (browTensionZ >= 2.0 || browLowerZ >= 2.0 || lipPressZ >= 2.0 || shoulderZ >= 2.0)
            blinkShift || posturalFreeze || shoulderZ >= 2.5 || browTensionZ >= 3.0 || browLowerZ >= 3.0 || lipPressZ >= 3.0
        }
        val recentPacifying = active.pacifyingTimestampsMs.count { time - it <= PACIFYING_WINDOW_MS }
        val pacifyingActive = usable && (active.lastPacifyingGesture != null || recentPacifying >= 2)
        val behavioralState = when {
            !anyCalibrated -> VisualBehavioralState.BASELINE_CALIBRATING
            arousalShift && pacifyingActive -> VisualBehavioralState.MIXED_SHIFT
            pacifyingActive -> VisualBehavioralState.PACIFYING_SELF_SOOTHE
            arousalShift -> VisualBehavioralState.AUTONOMIC_AROUSAL_SHIFT
            else -> VisualBehavioralState.NEUTRAL_BASELINE
        }
        active.lastBehavioralState = behavioralState
        val selected = selection.value
        val pipelineState = pipelineStateFor(publishedQuality, selected)
        val poseSuspended = selected?.thermalTier == VisualThermalTier.FACE_ONLY && selected.config.body
        if (qualityChanged || calibrationChanged || time - active.lastTelemetryMs >= 500L) {
            val faceObserved = usable && frame.values.keys.any { it.modality == VisualModality.FACE }
            val bodyObserved = usable && !poseSuspended && active.lastBodyValues.isNotEmpty()
            val mergedLive = if (usable) {
                buildMap {
                    if (!poseSuspended) putAll(active.lastBodyValues)
                    frame.values.filterKeys { it.modality == VisualModality.FACE }.forEach { (k, v) -> put(k, v) }
                }
            } else {
                emptyMap()
            }
            telemetryState.value = VisualLiveTelemetry(
                quality = publishedQuality,
                pipelineState = pipelineState,
                faceObserved = faceObserved,
                bodyObserved = bodyObserved,
                faceCalibrated = faceCalibratedNow,
                bodyCalibrated = bodyCalibratedNow,
                calibrationProgress = calibrationProgress,
                validFrames = active.validFrames,
                estimatedFps = computeRate(active.validFrames, active.firstValidMs, time),
                faceFps = computeRate(active.faceFrames, active.firstFaceMs, time),
                poseFps = computeRate(active.poseFrames, active.firstPoseMs, time),
                headYawDeg = if (usable) frame.headYawDeg else null,
                headPitchDeg = if (usable) frame.headPitchDeg else null,
                headRollDeg = if (usable) frame.headRollDeg else null,
                gazeHorizontal = mergedLive[VisualFeature.GAZE_HORIZONTAL],
                gazeVertical = mergedLive[VisualFeature.GAZE_VERTICAL],
                blinkCount = active.blinkCount,
                blinkRatePerMin = blinkRate,
                baselineBlinkRatePerMin = active.baselineBlinkRatePerMin,
                bodyOrientationDeg = mergedLive[VisualFeature.BODY_ORIENTATION],
                handsVisible = usable && !poseSuspended && active.lastHandsVisible,
                torsoVisible = usable && !poseSuspended && active.lastTorsoVisible,
                lowerBodyVisible = usable && !poseSuspended && active.lastLowerBodyVisible,
                behavioralState = behavioralState,
                activeBlockingZone = if (usable && !poseSuspended) active.lastBlockingZone else null,
                activePacifyingGesture = if (usable && !poseSuspended) active.lastPacifyingGesture else null,
                pacifyingEventCount = active.pacifyingEventCount,
                peakAnchorVelocityPerSec = if (usable) active.lastPeakVelocity else null,
                roiLock = currentRoiLock,
                liveFeatures = mergedLive,
                capability = active.capability,
                clockUncertaintyMs = active.uncertainty.takeIf { it < Long.MAX_VALUE },
                thermalTier = selected?.thermalTier ?: VisualThermalTier.NOMINAL,
                thermalStatusCode = thermalStatusCode,
                thermalPoseSuspended = poseSuspended,
                pendingWriteCount = pendingWrites.get(),
                liveAuIntensities = if (usable) frame.liveAuIntensities else emptyMap(),
                liveAuPresences = if (usable) frame.liveAuPresences else emptyMap(),
                auBackendLabel = frame.auBackendLabel,
                poseBackendLabel = if (poseSuspended) "Dijeda hemat panas" else frame.poseBackendLabel,
                engineNotice = frame.engineNotice
            )
            active.lastTelemetryMs = time
        }
    }

    private fun updateBlinkTracker(active: Capture, timeMs: Long, blinkScore: Double?) {
        val score = blinkScore?.takeIf(Double::isFinite) ?: return
        if (!active.blinkActive && score >= BLINK_ON_SCORE && timeMs - active.lastBlinkMs >= BLINK_DEBOUNCE_MS) {
            active.blinkCount++
            active.blinkActive = true
            active.lastBlinkMs = timeMs
        } else if (active.blinkActive && score < BLINK_OFF_SCORE) {
            active.blinkActive = false
        }
    }

    private fun computeRate(count: Long, firstMs: Long, nowMs: Long): Double? {
        if (count < 2L || firstMs < 0L) return null
        val spanMs = nowMs - firstMs
        return if (spanMs >= 250L) (count - 1L) * 1_000.0 / spanMs else null
    }

    internal fun cameraEnded(sessionId: String, token: Long?, reason: VisualQuality) = synchronized(lock) {
        val selected = selection.value?.takeIf { it.sessionId == sessionId && !it.paused } ?: return@synchronized
        if (token != null && capture?.epoch != token) return@synchronized
        if (token == null && (capture != null || gap?.second == reason)) return@synchronized
        if (reason == VisualQuality.THERMAL) {
            updateThermalStatus(sessionId, VisualThermalPolicy.STATUS_CRITICAL)
            return@synchronized
        }
        val time = timeline?.currentElapsedMillis() ?: return@synchronized
        detach(time, reason)
        selectionState.value = selected
        enqueueFlush(sessionId)
    }

    internal fun pause(value: Boolean, wholeSession: Boolean = true) = synchronized(lock) {
        val selected = selection.value ?: return@synchronized
        val time = timeline?.currentElapsedMillis() ?: return@synchronized
        val updated = if (wholeSession) selected.copy(sessionPaused = value) else selected.copy(cameraPaused = value)
        if (updated.paused && !selected.paused) {
            closePoseCoverageGap(time)
            detach(time, VisualQuality.PAUSED, preserveForResume = true)
        } else if (!updated.paused && selected.paused) {
            closeGap(time)
            emit(VisualEventKind.RESUMED, time, time, VisualQuality.PREPARING)
            gap = time to VisualQuality.PREPARING
            qualityState.value = VisualQuality.PREPARING
            telemetryState.value = telemetryState.value.copy(
                quality = VisualQuality.PREPARING,
                pipelineState = pipelineStateFor(VisualQuality.PREPARING, updated),
                roiLock = currentRoiLock,
                thermalTier = updated.thermalTier,
                thermalStatusCode = thermalStatusCode,
                thermalPoseSuspended = updated.thermalTier == VisualThermalTier.FACE_ONLY && updated.config.body,
                pendingWriteCount = pendingWrites.get()
            )
        }
        selectionState.value = updated
        enqueueFlush(selected.sessionId)
    }

    internal fun stopAt(clock: SessionTimeline): Long = synchronized(lock) {
        clock.currentElapsedMillis().also { elapsed -> stop(elapsed) }
    }

    internal fun stop(elapsedMs: Long) = synchronized(lock) {
        val activeSessionId = timeline?.sessionId ?: return@synchronized
        closePoseCoverageGap(elapsedMs)
        preservedCapture = null
        currentRoiLock = null
        detach(elapsedMs, VisualQuality.STOPPED, preserveForResume = false)
        closeGap(elapsedMs)
        emit(VisualEventKind.STOPPED, elapsedMs, elapsedMs, VisualQuality.STOPPED)
        enqueueFlush(activeSessionId)
        timeline = null
        selectionState.value = null
    }

    internal suspend fun awaitWrites(sessionId: String) {
        val barrier = CompletableDeferred<Unit>()
        writer.trySend(WriterCommand.Flush(sessionId, barrier))
        if (withTimeoutOrNull(FLUSH_TIMEOUT_MS) { barrier.await() } == null) {
            failureState.value = true
        }
    }

    private fun detach(time: Long, reason: VisualQuality, preserveForResume: Boolean = false) {
        closePoseCoverageGap(time)
        val existing = capture
        if (preserveForResume && existing != null) {
            existing.chunks.forEach { (feature, chunk) -> emitChunk(feature, chunk, existing) }
            existing.chunks.clear()
            existing.detectors.forEach { (feature, detector) ->
                detector.notifyPaused()?.takeIf { it.endMs <= time }?.let { emitEpisode(feature, it, existing) }
            }
            preservedCapture = existing
        } else {
            existing?.let { flush(it, time) }
            preservedCapture = null
        }
        capture = null
        changeQuality(time, reason)
        qualityState.value = reason
        overlayState.value = null
        val nextPipeline = when (reason) {
            VisualQuality.STOPPED -> VisualPipelineState.STOPPED
            VisualQuality.THERMAL -> VisualPipelineState.THERMAL_PAUSED
            else -> VisualPipelineState.PAUSED
        }
        telemetryState.value = telemetryState.value.copy(
            quality = reason,
            pipelineState = nextPipeline,
            faceObserved = false,
            bodyObserved = false,
            liveFeatures = emptyMap(),
            headYawDeg = null,
            headPitchDeg = null,
            headRollDeg = null,
            gazeHorizontal = null,
            gazeVertical = null,
            bodyOrientationDeg = null,
            handsVisible = false,
            torsoVisible = false,
            lowerBodyVisible = false,
            activeBlockingZone = null,
            activePacifyingGesture = null,
            thermalPoseSuspended = false,
            pendingWriteCount = pendingWrites.get()
        )
        if (reason != VisualQuality.STOPPED) emit(VisualEventKind.PAUSED, time, time, reason)
    }

    private fun closePoseCoverageGap(time: Long) {
        val start = poseGapStartMs ?: return
        if (time > start) {
            emit(
                kind = VisualEventKind.GAP,
                start = start,
                end = time,
                quality = VisualQuality.THERMAL,
                active = capture,
                gapModality = VisualModality.BODY,
                gapReason = VisualThermalPolicy.REASON_THERMAL_THROTTLED
            )
        }
        poseGapStartMs = null
    }

    private fun enqueueFlush(sessionId: String) {
        writer.trySend(WriterCommand.Flush(sessionId, CompletableDeferred()))
    }

    private fun flush(active: Capture, time: Long) {
        active.chunks.forEach { (feature, chunk) -> emitChunk(feature, chunk, active) }
        active.chunks.clear()
        active.detectors.forEach { (feature, detector) ->
            detector.finish()?.takeIf { it.endMs <= time }?.let { emitEpisode(feature, it, active) }
        }
    }

    private fun changeQuality(time: Long, quality: VisualQuality) {
        if (gap?.second == quality) return
        closeGap(time)
        if (quality != VisualQuality.VALID) gap = time to quality
    }

    private fun closeGap(time: Long) {
        val previous = gap ?: return
        if (time > previous.first) emit(VisualEventKind.GAP, previous.first, time, previous.second)
        gap = null
    }

    private fun emitEpisode(feature: VisualFeature, episode: MovementEpisode, active: Capture) {
        if (active.uncertainty > VisualPolicy.MAX_SYNC_UNCERTAINTY_MS) return
        emit(
            VisualEventKind.CANDIDATE_CLOSED,
            episode.onsetMs,
            episode.endMs,
            VisualQuality.VALID,
            feature,
            active,
            episode = episode
        )
    }

    private fun emitChunk(feature: VisualFeature, chunk: Chunk, active: Capture) {
        emit(
            VisualEventKind.OBSERVATION,
            chunk.start,
            chunk.end,
            VisualQuality.VALID,
            feature,
            active,
            observed = chunk.total / chunk.count,
            samples = chunk.count
        )
    }

    @Suppress("LongParameterList")
    private fun emit(
        kind: VisualEventKind,
        start: Long,
        end: Long,
        quality: VisualQuality,
        feature: VisualFeature? = null,
        active: Capture? = null,
        episode: MovementEpisode? = null,
        observed: Double? = null,
        samples: Int? = null,
        config: VisualConfig? = null,
        gapModality: VisualModality? = null,
        gapReason: String? = null
    ) {
        val clock = timeline ?: return
        val role = selection.value?.config?.role ?: return
        val duration = episode?.let { (it.endMs - it.onsetMs).coerceAtLeast(0L) }
        val rise = episode?.let { (it.apexMs - it.onsetMs).coerceAtLeast(0L) }
        val confidence = if (episode != null && active != null && active.uncertainty < Long.MAX_VALUE) {
            val zTerm = ((episode.apexZ - VisualPolicy.OFF_Z) / 6.0).coerceIn(0.0, 1.0)
            val frameTerm = (episode.validFrames.toDouble() / 6.0).coerceIn(0.0, 1.0)
            val syncTerm = (1.0 - (active.uncertainty.toDouble() / VisualPolicy.MAX_SYNC_UNCERTAINTY_MS)).coerceIn(0.0, 1.0)
            (0.50 * zTerm + 0.30 * frameTerm + 0.20 * syncTerm).coerceIn(0.0, 1.0)
        } else {
            null
        }
        val temporalClass = if (kind == VisualEventKind.CANDIDATE_CLOSED && episode != null && feature != null) {
            if (feature.modality == VisualModality.FACE && (duration ?: Long.MAX_VALUE) <= VisualPolicy.BRIEF_SHIFT_MAX_MS) {
                val highFpsQualified = VisualPolicy.HIGH_FPS_SPOTTING_ENABLED &&
                    active?.capability?.supportsHighSpeedSpotting == true &&
                    episode.validFrames >= VisualPolicy.HIGH_FPS_MICRO_MIN_FRAMES
                if (highFpsQualified) {
                    VisualTemporalClass.MICRO_EXPRESSION_CANDIDATE
                } else {
                    VisualTemporalClass.BRIEF_FACIAL_SHIFT
                }
            } else {
                VisualTemporalClass.STANDARD_MOVEMENT
            }
        } else {
            null
        }
        val evidence = VisualEvidence(
            kind = kind,
            elapsedMs = start,
            endMs = end,
            role = role,
            generation = clock.generation,
            targetEpoch = epoch,
            quality = quality,
            feature = feature,
            captureElapsedNs = active?.clockNs,
            rawTimestampNs = active?.frame?.rawTimestampNs,
            clockUncertaintyMs = active?.uncertainty,
            detectedAtElapsedMs = clock.currentElapsedMillis(),
            apexMs = episode?.apexMs,
            baseline = episode?.baseline,
            observed = episode?.apexValue ?: observed,
            robustZ = episode?.apexZ,
            samples = samples,
            config = config,
            audioOffsetMs = clock.audioStartElapsedMillisOrNull()?.takeIf { it <= start }?.let {
                clock.activeRecordingMillis(start) - clock.activeRecordingMillis(it)
            },
            sequence = ++sequence,
            candidateKey = episode?.let { "${epoch}_${feature?.name}_${it.onsetMs}" },
            asymmetry = episode?.apexAsymmetry,
            durationMs = duration,
            riseToApexMs = rise,
            temporalClass = temporalClass,
            confidence = confidence,
            blockingZone = if (feature == VisualFeature.BLOCKING_BEHAVIOR) active?.lastBlockingZone else null,
            pacifyingGesture = if (feature == VisualFeature.PACIFYING_GESTURE) active?.lastPacifyingGesture else null,
            behavioralState = active?.lastBehavioralState,
            peakVelocityPerSec = if (feature?.modality == VisualModality.FACE) active?.lastPeakVelocity else null,
            gapModality = gapModality,
            gapReason = gapReason
        )
        val id = "${clock.sessionId}_${clock.generation}_$sequence"
        val pending = VisualEvidenceWrite(clock.sessionId, id, evidence)
        pendingWrites.incrementAndGet()
        if (!writer.trySend(WriterCommand.Enqueue(pending)).isSuccess) {
            pendingWrites.decrementAndGet()
            failureState.value = true
        }
    }

    private class Capture(var epoch: Long, val config: VisualConfig) {
        var mapper = FrameClockMapper()
        val detectors = VisualFeature.entries
            .filter { (it.modality == VisualModality.FACE && config.face) || (it.modality == VisualModality.BODY && config.body) }
            .associateWith { feature ->
                val nominalMs = if (feature.modality == VisualModality.FACE) 80L else 200L
                val briefBurst = feature.modality == VisualModality.FACE
                MovementDetector(nominalMs, feature.noiseFloor, allowBriefBurst = briefBurst)
            }
        val chunks = mutableMapOf<VisualFeature, Chunk>()
        val lastUpdate = mutableMapOf<VisualFeature, Long>()
        var capability: CameraCapabilitySnapshot? = null
        var frame: VisualFrame? = null
        var clockNs: Long? = null
        var uncertainty = Long.MAX_VALUE
        var lastTime = -1L
        var lastPublishedMs = -250L
        var lastTelemetryMs = -500L
        var firstValidMs = -1L
        var validFrames = 0L
        var firstFaceMs = -1L
        var faceFrames = 0L
        var firstPoseMs = -1L
        var poseFrames = 0L
        var lastBodyValues: Map<VisualFeature, Double> = emptyMap()
        var lastHandsVisible = false
        var lastTorsoVisible = false
        var lastLowerBodyVisible = false
        var lastFaceTimeMs = -1L
        var faceObservedMs = 0L
        var blinkCount = 0
        var blinkActive = false
        var lastBlinkMs = -1_000L
        var baselineBlinkRatePerMin: Double? = null
        var lastBlockingZone: VisualBlockingZone? = null
        var lastPacifyingGesture: VisualPacifyingGesture? = null
        var lastBehavioralState: VisualBehavioralState = VisualBehavioralState.BASELINE_CALIBRATING
        var lastPeakVelocity: Double? = null
        val pacifyingTimestampsMs = mutableListOf<Long>()
        var pacifyingEventCount = 0
        var prevHeadYawDeg: Double? = null
        var prevHeadPitchDeg: Double? = null
        var freezeLowMotionFrames = 0

        fun rebind(newEpoch: Long, resumeTimeMs: Long) {
            epoch = newEpoch
            mapper = FrameClockMapper()
            frame = null
            clockNs = null
            lastTime = -1L
            lastPublishedMs = -250L
            lastTelemetryMs = -500L
            lastFaceTimeMs = -1L
            blinkActive = false
            prevHeadYawDeg = null
            prevHeadPitchDeg = null
            freezeLowMotionFrames = 0
            detectors.values.forEach { it.notifyResumed(resumeTimeMs) }
        }

        fun clearBodyTransientState() {
            lastBodyValues = emptyMap()
            lastHandsVisible = false
            lastTorsoVisible = false
            lastLowerBodyVisible = false
            lastBlockingZone = null
            lastPacifyingGesture = null
        }
    }

    private fun pipelineStateFor(quality: VisualQuality, selected: VisualSelection?): VisualPipelineState = when {
        quality == VisualQuality.STOPPED -> VisualPipelineState.STOPPED
        selected?.thermalPaused == true || quality == VisualQuality.THERMAL -> VisualPipelineState.THERMAL_PAUSED
        selected?.userPaused == true || quality == VisualQuality.PAUSED -> VisualPipelineState.PAUSED
        selected?.thermalTier == VisualThermalTier.ADAPTIVE_STEP_DOWN ||
            selected?.thermalTier == VisualThermalTier.FACE_ONLY -> VisualPipelineState.THERMAL_ADAPTIVE
        quality == VisualQuality.PREPARING -> VisualPipelineState.PREPARING
        quality == VisualQuality.CALIBRATING -> VisualPipelineState.CALIBRATING
        quality == VisualQuality.VALID -> VisualPipelineState.RUNNING
        else -> VisualPipelineState.LIMITED_QUALITY
    }

    private class Chunk(val start: Long) {
        var end = start
        var count = 0
        var total = 0.0
        fun add(time: Long, value: Double) {
            end = time
            count++
            total += value
        }
    }

    private companion object {
        const val MAX_FRAME_GAP_MS = 400L
        const val CHUNK_MS = 3_000L
        const val DEFAULT_FLUSH_INTERVAL_MS = 2_500L
        const val FLUSH_TIMEOUT_MS = 10_000L
        const val MAX_TX_BATCH_SIZE = 32
        const val BLINK_ON_SCORE = 0.55
        const val BLINK_OFF_SCORE = 0.30
        const val BLINK_DEBOUNCE_MS = 120L
        const val MIN_BLINK_RATE_MS = 10_000L
        const val MIN_BASELINE_BLINK_MS = 20_000L
        const val PACIFYING_COOLDOWN_MS = 800L
        const val PACIFYING_WINDOW_MS = 30_000L
        const val FREEZE_HEAD_DELTA_MAX_DEG = 0.4
        const val FREEZE_HAND_ACTIVITY_MAX = 0.015
        const val FREEZE_MIN_FRAMES = 6
    }
}
