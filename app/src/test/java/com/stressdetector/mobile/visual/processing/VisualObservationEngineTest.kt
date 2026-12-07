package com.stressdetector.mobile.visual.processing

import com.stressdetector.mobile.domain.engine.SessionTimeline
import com.stressdetector.mobile.visual.data.VisualEvidenceWrite
import com.stressdetector.mobile.visual.domain.VisualBehavioralState
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualEvidence
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualFrame
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualModality
import com.stressdetector.mobile.visual.domain.VisualOverlaySnapshot
import com.stressdetector.mobile.visual.domain.VisualPipelineState
import com.stressdetector.mobile.visual.domain.VisualPoint
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRoiLock
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import com.stressdetector.mobile.visual.domain.VisualThermalTier
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualObservationEngineTest {
    @Test
    fun abstainsOnAbsentMultipleAndObscuredTargetsAndEmitsCandidateOnCalibratedShift() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-1", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = true, lens = VisualLens.BACK)

        engine.configure(timeline, config)
        val token = requireNotNull(engine.bindCamera("s-visual-1"))

        // Calibrate for 31.0 seconds simulating realistic pose decimation (pose runs every 200 ms).
        for (step in 1..620) {
            nowMs = 1_000L + step * 50L
            val tsNs = nowMs * 1_000_000L
            val poseRan = step % 4 == 0
            val values = buildMap {
                put(VisualFeature.BROW_MOVEMENT, 0.10)
                put(VisualFeature.LIP_CORNER_PULL, 0.12)
                if (poseRan) put(VisualFeature.SHOULDER_TILT, 1.0)
            }
            val blink = if (step in listOf(100, 101, 200, 201)) 0.80 else 0.05
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = tsNs,
                    receivedAtElapsedNs = tsNs + 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = values,
                    faceRan = true,
                    poseRan = poseRan,
                    blinkScore = blink,
                    overlay = VisualOverlaySnapshot(nose = VisualPoint(0.5f, 0.4f))
                )
            )
        }
        assertTrue(engine.telemetry.value.faceCalibrated)
        assertTrue(engine.telemetry.value.bodyCalibrated)
        assertTrue((engine.telemetry.value.faceFps ?: 0.0) > (engine.telemetry.value.poseFps ?: 99.0))
        assertEquals(2, engine.telemetry.value.blinkCount)
        assertTrue((engine.telemetry.value.blinkRatePerMin ?: 0.0) > 0.0)
        assertNotNull(engine.overlay.value?.nose)
        assertEquals(VisualQuality.VALID, engine.quality.value)

        // Inject a brief genuine brow + asymmetric lip shift for 300 ms (<= 500 ms -> BRIEF_FACIAL_SHIFT).
        val shiftValues = listOf(0.45, 0.55, 0.50, 0.48, 0.10)
        shiftValues.forEachIndexed { idx, brow ->
            nowMs = 32_100L + idx * 80L
            val tsNs = nowMs * 1_000_000L
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = tsNs,
                    receivedAtElapsedNs = tsNs + 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(
                        VisualFeature.BROW_MOVEMENT to brow,
                        VisualFeature.LIP_CORNER_PULL to if (brow > 0.2) 0.55 else 0.12
                    ),
                    asymmetries = mapOf(VisualFeature.LIP_CORNER_PULL to 0.35),
                    faceRan = true,
                    poseRan = false
                )
            )
        }

        // Absent, multiple, and obscured frames must abstain and record explicit quality gaps.
        listOf(
            VisualQuality.NO_TARGET to 33_000L,
            VisualQuality.MULTIPLE_TARGETS to 33_300L,
            VisualQuality.OBSCURED to 33_600L
        ).forEach { (badQuality, t) ->
            nowMs = t
            val tsNs = nowMs * 1_000_000L
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = tsNs,
                    receivedAtElapsedNs = tsNs + 1_000_000L,
                    realtimeClock = true,
                    quality = badQuality,
                    values = emptyMap()
                )
            )
            assertEquals(badQuality, engine.quality.value)
            assertFalse(engine.telemetry.value.faceObserved)
        }

        nowMs = 34_000L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-1")

        // Stale frame after stop must be ignored completely (exact-once stop cutoff).
        val countAfterStop = persisted.size
        nowMs = 34_500L
        engine.acceptFrame(
            token,
            VisualFrame(
                rawTimestampNs = 34_000_000_000L,
                receivedAtElapsedNs = 34_001_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.90)
            )
        )
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-1")

        assertEquals(countAfterStop, persisted.size)
        assertEquals(1, persisted.count { it.kind == VisualEventKind.STOPPED })
        val closedCandidates = persisted.filter { it.kind == VisualEventKind.CANDIDATE_CLOSED }
        assertEquals(2, closedCandidates.size)
        val browCandidate = closedCandidates.first { it.feature == VisualFeature.BROW_MOVEMENT }
        val lipCandidate = closedCandidates.first { it.feature == VisualFeature.LIP_CORNER_PULL }
        assertEquals(VisualRole.CLIENT, browCandidate.role)
        assertEquals(VisualTemporalClass.BRIEF_FACIAL_SHIFT, browCandidate.temporalClass)
        assertTrue((browCandidate.confidence ?: 0.0) in 0.01..1.0)
        assertEquals(0.35, lipCandidate.asymmetry ?: 0.0, 1e-6)
        assertNull(engine.overlay.value)
        val gaps = persisted.filter { it.kind == VisualEventKind.GAP }.map { it.quality }.toSet()
        assertTrue(VisualQuality.NO_TARGET in gaps)
        assertTrue(VisualQuality.MULTIPLE_TARGETS in gaps)
        assertTrue(VisualQuality.OBSCURED in gaps)
        assertNull(engine.selection.value)
    }

    @Test
    fun pauseResumeAndLensSwitchRejectStaleTokens() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 2_000L
        val timeline = SessionTimeline.start("s-visual-2", { 0L }, { nowMs })

        engine.configure(timeline, VisualConfig(VisualRole.CLINICIAN, face = true, body = false, lens = VisualLens.FRONT))
        val firstToken = requireNotNull(engine.bindCamera("s-visual-2"))

        engine.switchLens("s-visual-2", VisualLens.BACK)
        assertEquals(VisualLens.BACK, engine.selection.value?.config?.lens)

        engine.pause(true, wholeSession = false)
        assertEquals(VisualQuality.PAUSED, engine.quality.value)
        assertNull(engine.bindCamera("s-visual-2"))

        // Stale token from before pause must not produce frames.
        nowMs = 2_500L
        engine.acceptFrame(
            firstToken,
            VisualFrame(
                rawTimestampNs = 2_500_000_000L,
                receivedAtElapsedNs = 2_501_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.20)
            )
        )
        assertEquals(0L, engine.telemetry.value.validFrames)

        engine.pause(false, wholeSession = false)
        val secondToken = engine.bindCamera("s-visual-2")
        assertNotNull(secondToken)
        assertTrue(requireNotNull(secondToken) > firstToken)

        nowMs = 3_000L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-2")
        assertEquals(1, persisted.count { it.kind == VisualEventKind.STOPPED })
    }

    @Test
    fun midSessionEnableStopAndReenablePreservesMonotonicSequence() = runBlocking {
        val ids = CopyOnWriteArrayList<String>()
        val sequences = CopyOnWriteArrayList<Long>()
        val engine = VisualObservationEngine { _, id, evidence ->
            ids += id
            sequences += evidence.sequence
        }
        var nowMs = 5_000L
        val timeline = SessionTimeline.start("s-visual-reenable", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = false)

        // Start session without camera, enable camera mid-session, stop camera, then re-enable.
        engine.configure(timeline, config)
        nowMs = 6_000L
        engine.stop(nowMs)
        nowMs = 7_000L
        engine.configure(timeline, config.copy(lens = VisualLens.BACK))
        nowMs = 8_000L
        engine.stop(nowMs)
        engine.awaitWrites("s-visual-reenable")

        assertEquals(ids.size, ids.distinct().size)
        assertTrue(sequences.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun pauseAndResumePreserveCalibratedBaselineAndEmitResumedWithoutStall() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-pause-fsm", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = false, lens = VisualLens.BACK)

        engine.configure(timeline, config)
        val t1 = requireNotNull(engine.bindCamera("s-visual-pause-fsm"))
        for (step in 1..620) {
            nowMs = 1_000L + step * 50L
            val tsNs = nowMs * 1_000_000L
            engine.acceptFrame(
                t1,
                VisualFrame(
                    rawTimestampNs = tsNs,
                    receivedAtElapsedNs = tsNs + 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_MOVEMENT to 0.10, VisualFeature.LIP_DIMPLER to 0.08),
                    faceRan = true,
                    poseRan = false
                )
            )
        }
        assertTrue(engine.telemetry.value.faceCalibrated)

        // Pause camera for 12 seconds (> RESET_GAP_MS = 5s).
        nowMs = 33_000L
        engine.pause(true, wholeSession = false)
        assertEquals(VisualQuality.PAUSED, engine.quality.value)
        assertEquals(VisualPipelineState.PAUSED, engine.telemetry.value.pipelineState)
        assertTrue(engine.telemetry.value.faceCalibrated)

        // Resume: flips immediately to PREPARING (ready for Preview attachment), then RUNNING on first frame.
        nowMs = 45_000L
        engine.pause(false, wholeSession = false)
        assertEquals(VisualQuality.PREPARING, engine.quality.value)
        assertEquals(VisualPipelineState.PREPARING, engine.telemetry.value.pipelineState)

        val t2 = requireNotNull(engine.bindCamera("s-visual-pause-fsm"))
        assertTrue(t2 > t1)

        // First post-resume frame preserves calibrated baseline (quality=VALID) & transitions FSM to RUNNING!
        nowMs = 45_100L
        engine.acceptFrame(
            t2,
            VisualFrame(
                rawTimestampNs = nowMs * 1_000_000L,
                receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.10, VisualFeature.LIP_DIMPLER to 0.35),
                faceRan = true,
                poseRan = false
            )
        )
        assertTrue(engine.telemetry.value.faceCalibrated)
        assertEquals(VisualQuality.VALID, engine.quality.value)
        assertEquals(VisualPipelineState.RUNNING, engine.telemetry.value.pipelineState)

        nowMs = 45_180L
        engine.acceptFrame(
            t2,
            VisualFrame(
                rawTimestampNs = nowMs * 1_000_000L,
                receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.10, VisualFeature.LIP_DIMPLER to 0.38),
                faceRan = true,
                poseRan = false
            )
        )
        nowMs = 45_260L
        engine.acceptFrame(
            t2,
            VisualFrame(
                rawTimestampNs = nowMs * 1_000_000L,
                receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.10, VisualFeature.LIP_DIMPLER to 0.08),
                faceRan = true,
                poseRan = false
            )
        )

        engine.setRoiLock("s-visual-pause-fsm", VisualRoiLock(0.45f, 0.52f))
        assertNotNull(engine.activeRoiLock())
        engine.recalibrateBaseline("s-visual-pause-fsm")
        assertFalse(engine.telemetry.value.faceCalibrated)

        nowMs = 46_000L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-pause-fsm")

        assertTrue(persisted.any { it.kind == VisualEventKind.RESUMED })
        assertTrue(persisted.any { it.kind == VisualEventKind.BASELINE_RESET })
        val briefBursts = persisted.filter {
            it.kind == VisualEventKind.CANDIDATE_CLOSED &&
                it.feature == VisualFeature.LIP_DIMPLER &&
                it.temporalClass == VisualTemporalClass.BRIEF_FACIAL_SHIFT
        }
        assertEquals(1, briefBursts.size)
        assertEquals(80L, briefBursts.single().durationMs)
    }

    @Test
    fun wholeSessionPausePreservesAudioRelativeSyncDetectsFreezeArousalAndAbstainsMicroClaimsAt30Fps() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-freeze", { 0L }, { nowMs })
        timeline.markAudioStartedAt(1_000L)
        engine.configure(timeline, VisualConfig(VisualRole.CLIENT, face = true, body = false))
        val t1 = requireNotNull(engine.bindCamera("s-visual-freeze"))

        for (step in 1..620) {
            nowMs = 1_000L + step * 50L
            engine.acceptFrame(
                t1,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_LOWER to 0.10),
                    headYawDeg = (step % 5).toDouble(),
                    headPitchDeg = 0.0,
                    faceRan = true,
                    poseRan = false
                )
            )
        }

        // Pause whole session for 10 seconds -> timeline freeze + resume without clock jump.
        nowMs = 33_000L
        timeline.recordPauseStart(32_000L)
        engine.pause(true, wholeSession = true)
        nowMs = 43_000L
        timeline.recordPauseEnd(42_000L)
        engine.pause(false, wholeSession = true)
        val t2 = requireNotNull(engine.bindCamera("s-visual-freeze"))

        // Postural freeze: zero head delta across 7 frames while facial tension elevated (z >= 2.0) -> AUTONOMIC_AROUSAL_SHIFT.
        for (k in 0..7) {
            nowMs = 43_100L + k * 80L
            engine.acceptFrame(
                t2,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_LOWER to 0.17),
                    headYawDeg = 0.0,
                    headPitchDeg = 0.0,
                    faceRan = true,
                    poseRan = false
                )
            )
        }
        assertEquals(
            com.stressdetector.mobile.visual.domain.VisualBehavioralState.AUTONOMIC_AROUSAL_SHIFT,
            engine.telemetry.value.behavioralState
        )

        // High-z brief shift (<500ms) on 30 FPS (HIGH_FPS_SPOTTING_ENABLED=false) must emit BRIEF_FACIAL_SHIFT, never MICRO_EXPRESSION_CANDIDATE.
        nowMs = 44_000L
        listOf(0.45, 0.50, 0.10).forEachIndexed { idx, v ->
            nowMs = 44_000L + idx * 80L
            engine.acceptFrame(
                t2,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_LOWER to v),
                    faceRan = true,
                    poseRan = false
                )
            )
        }
        nowMs = 44_500L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-freeze")

        val closed = persisted.filter { it.kind == VisualEventKind.CANDIDATE_CLOSED }
        assertTrue(closed.none { it.temporalClass == VisualTemporalClass.MICRO_EXPRESSION_CANDIDATE })
        val postResume = closed.first { it.elapsedMs >= 42_000L }
        // Audio offset excludes the 10s whole-session pause [32s..42s].
        assertTrue(requireNotNull(postResume.audioOffsetMs) <= 35_000L)
    }

    @Test
    fun moderateAndSevereThermalKeepCameraRunningAdaptCadenceAndLogPoseCoverageGap() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-thermal-t1", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = true, lens = VisualLens.FRONT)

        engine.configure(timeline, config)
        val token = requireNotNull(engine.bindCamera("s-visual-thermal-t1"))

        for (step in 1..620) {
            nowMs = 1_000L + step * 50L
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(
                        VisualFeature.BROW_MOVEMENT to 0.10,
                        VisualFeature.SHOULDER_TILT to 1.0
                    ),
                    faceRan = true,
                    poseRan = step % 4 == 0
                )
            )
        }
        assertEquals(VisualPipelineState.RUNNING, engine.telemetry.value.pipelineState)

        nowMs = 32_500L
        engine.updateThermalStatus("s-visual-thermal-t1", VisualThermalPolicy.STATUS_MODERATE)
        assertFalse(engine.selection.value?.paused == true)
        assertEquals(VisualThermalTier.ADAPTIVE_STEP_DOWN, engine.currentThermalTier())
        assertEquals(100L, engine.currentThermalTier().faceMinIntervalMs)
        assertTrue(engine.currentThermalTier().poseEnabled)
        assertEquals(VisualPipelineState.THERMAL_ADAPTIVE, engine.telemetry.value.pipelineState)

        nowMs = 33_000L
        engine.acceptFrame(
            token,
            VisualFrame(
                rawTimestampNs = nowMs * 1_000_000L,
                receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.12, VisualFeature.SHOULDER_TILT to 1.2),
                faceRan = true,
                poseRan = true
            )
        )
        assertTrue(engine.telemetry.value.faceObserved)
        assertTrue(engine.telemetry.value.bodyObserved)

        // SEVERE drops Pose only while keeping Face landmarker and camera running continuously.
        nowMs = 33_500L
        engine.updateThermalStatus("s-visual-thermal-t1", VisualThermalPolicy.STATUS_SEVERE)
        assertFalse(engine.selection.value?.paused == true)
        assertEquals(VisualThermalTier.FACE_ONLY, engine.currentThermalTier())
        assertFalse(engine.currentThermalTier().poseEnabled)
        assertTrue(engine.telemetry.value.thermalPoseSuspended)
        assertEquals(VisualPipelineState.THERMAL_ADAPTIVE, engine.telemetry.value.pipelineState)

        listOf(0.55, 0.60, 0.58, 0.10).forEachIndexed { idx, brow ->
            nowMs = 34_000L + idx * 140L
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_MOVEMENT to brow),
                    faceRan = true,
                    poseRan = false
                )
            )
        }
        assertTrue(engine.telemetry.value.faceObserved)
        assertFalse(engine.telemetry.value.bodyObserved)

        nowMs = 35_000L
        engine.updateThermalStatus("s-visual-thermal-t1", VisualThermalPolicy.STATUS_MODERATE)
        assertFalse(engine.telemetry.value.thermalPoseSuspended)

        nowMs = 35_500L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-thermal-t1")

        assertFalse(engine.storageFailed.value)
        assertTrue(
            persisted.any {
                it.kind == VisualEventKind.GAP &&
                    it.quality == VisualQuality.THERMAL &&
                    it.gapModality == VisualModality.BODY &&
                    it.gapReason == VisualThermalPolicy.REASON_THERMAL_THROTTLED
            }
        )
        assertTrue(persisted.any { it.kind == VisualEventKind.CANDIDATE_CLOSED && it.feature == VisualFeature.BROW_MOVEMENT })
    }

    @Test
    fun criticalThermalPausesRecoverablyAutoResumesAtModerateAndSupportsManualOverride() = runBlocking {
        val persisted = CopyOnWriteArrayList<VisualEvidence>()
        val engine = VisualObservationEngine { _, _, evidence -> persisted += evidence }
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-thermal-t3", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = true, lens = VisualLens.FRONT)

        engine.configure(timeline, config)
        val t1 = requireNotNull(engine.bindCamera("s-visual-thermal-t3"))
        for (step in 1..620) {
            nowMs = 1_000L + step * 50L
            engine.acceptFrame(
                t1,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_MOVEMENT to 0.10, VisualFeature.SHOULDER_TILT to 1.0),
                    faceRan = true,
                    poseRan = step % 4 == 0
                )
            )
        }
        assertTrue(engine.telemetry.value.faceCalibrated)

        // CRITICAL enters recoverable THERMAL_PAUSED.
        nowMs = 32_500L
        engine.updateThermalStatus("s-visual-thermal-t3", VisualThermalPolicy.STATUS_CRITICAL)
        assertTrue(engine.selection.value?.thermalPaused == true)
        assertEquals(VisualPipelineState.THERMAL_PAUSED, engine.telemetry.value.pipelineState)
        assertEquals(VisualQuality.THERMAL, engine.quality.value)

        // Hysteresis keeps CRITICAL_PAUSED at SEVERE until cooling reaches MODERATE.
        nowMs = 33_000L
        engine.updateThermalStatus("s-visual-thermal-t3", VisualThermalPolicy.STATUS_SEVERE)
        assertTrue(engine.selection.value?.thermalPaused == true)

        // Cooling to MODERATE automatically resumes without losing baseline calibration.
        nowMs = 34_000L
        engine.updateThermalStatus("s-visual-thermal-t3", VisualThermalPolicy.STATUS_MODERATE)
        assertFalse(engine.selection.value?.paused == true)
        assertEquals(VisualThermalTier.ADAPTIVE_STEP_DOWN, engine.currentThermalTier())
        val t2 = requireNotNull(engine.bindCamera("s-visual-thermal-t3"))
        nowMs = 34_100L
        engine.acceptFrame(
            t2,
            VisualFrame(
                rawTimestampNs = nowMs * 1_000_000L,
                receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                realtimeClock = true,
                quality = VisualQuality.VALID,
                values = mapOf(VisualFeature.BROW_MOVEMENT to 0.11, VisualFeature.SHOULDER_TILT to 1.0),
                faceRan = true,
                poseRan = true
            )
        )
        assertTrue(engine.telemetry.value.faceCalibrated)
        assertEquals(VisualPipelineState.THERMAL_ADAPTIVE, engine.telemetry.value.pipelineState)

        // Trigger CRITICAL again, then manually override via "Lanjutkan observasi".
        nowMs = 35_000L
        engine.updateThermalStatus("s-visual-thermal-t3", VisualThermalPolicy.STATUS_CRITICAL)
        assertTrue(engine.selection.value?.thermalPaused == true)
        nowMs = 35_500L
        engine.resumeFromThermalPause("s-visual-thermal-t3")
        assertFalse(engine.selection.value?.thermalPaused == true)
        assertEquals(VisualThermalTier.FACE_ONLY, engine.currentThermalTier())
        assertEquals(VisualPipelineState.THERMAL_ADAPTIVE, engine.telemetry.value.pipelineState)
        assertNotNull(engine.bindCamera("s-visual-thermal-t3"))

        nowMs = 36_000L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-thermal-t3")
        assertFalse(engine.storageFailed.value)
        assertTrue(persisted.count { it.kind == VisualEventKind.RESUMED } >= 2)
    }

    @Test
    fun rapidThermalTransitionsAndBurstFlushZeroUnsavedObservationsAndOnlyFlagRealWriteError() = runBlocking {
        val persistedBatches = CopyOnWriteArrayList<VisualEvidenceWrite>()
        val engine = VisualObservationEngine(
            persistBatch = { batch -> persistedBatches += batch },
            flushIntervalMs = 2_500L
        )
        var nowMs = 1_000L
        val timeline = SessionTimeline.start("s-visual-burst", { 0L }, { nowMs })
        val config = VisualConfig(VisualRole.CLINICIAN, face = true, body = true, lens = VisualLens.BACK)
        engine.configure(timeline, config)
        var token = requireNotNull(engine.bindCamera("s-visual-burst"))

        for (cycle in 0 until 20) {
            val status = when (cycle % 4) {
                0 -> VisualThermalPolicy.STATUS_NONE
                1 -> VisualThermalPolicy.STATUS_MODERATE
                2 -> VisualThermalPolicy.STATUS_SEVERE
                else -> VisualThermalPolicy.STATUS_MODERATE
            }
            nowMs = 1_500L + cycle * 1_000L
            engine.updateThermalStatus("s-visual-burst", status)
            engine.acceptFrame(
                token,
                VisualFrame(
                    rawTimestampNs = nowMs * 1_000_000L,
                    receivedAtElapsedNs = (nowMs + 1L) * 1_000_000L,
                    realtimeClock = true,
                    quality = VisualQuality.VALID,
                    values = mapOf(VisualFeature.BROW_MOVEMENT to 0.15 + (cycle % 3) * 0.02),
                    faceRan = true,
                    poseRan = status < VisualThermalPolicy.STATUS_SEVERE
                )
            )
        }
        nowMs = 22_000L
        engine.updateThermalStatus("s-visual-burst", VisualThermalPolicy.STATUS_CRITICAL)
        nowMs = 22_500L
        engine.updateThermalStatus("s-visual-burst", VisualThermalPolicy.STATUS_MODERATE)
        token = requireNotNull(engine.bindCamera("s-visual-burst"))
        nowMs = 23_000L
        engine.stopAt(timeline)
        engine.awaitWrites("s-visual-burst")

        assertFalse(engine.storageFailed.value)
        assertEquals(0, engine.telemetry.value.pendingWriteCount)
        assertTrue(persistedBatches.size >= 40)
        assertEquals((1L..persistedBatches.size.toLong()).toList(), persistedBatches.map { it.evidence.sequence })

        // Only a real storage exception flags storageFailed.
        val failingEngine = VisualObservationEngine(
            persistBatch = { throw java.io.IOException("Simulated SQLite disk full") },
            flushIntervalMs = 200L
        )
        var failMs = 500L
        val failTimeline = SessionTimeline.start("s-visual-fail", { 0L }, { failMs })
        failingEngine.configure(failTimeline, config)
        failMs = 1_000L
        failingEngine.stopAt(failTimeline)
        failingEngine.awaitWrites("s-visual-fail")
        assertTrue(failingEngine.storageFailed.value)
    }
}
