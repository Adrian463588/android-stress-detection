package com.stressdetector.mobile.behavioral

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BehavioralPipelineTest {
    private fun loadConfig(): BehavioralAnalysisConfig {
        val path = listOf(
            File("src/main/assets/config/behavioral_analysis.yaml"),
            File("app/src/main/assets/config/behavioral_analysis.yaml")
        ).first { it.isFile }
        return BehavioralAnalysisConfig.fromYaml(path.readText(Charsets.UTF_8))
    }

    private fun syntheticMesh(count: Int = 478, blinkClosed: Boolean = false, visibility: Double = 0.95): List<LandmarkPoint> {
        val list = MutableList(count) { LandmarkPoint(0.5, 0.5, 0.0, visibility) }
        list[10] = LandmarkPoint(0.5, 0.20, 0.0, visibility)
        list[152] = LandmarkPoint(0.5, 0.80, 0.0, visibility)
        list[234] = LandmarkPoint(0.28, 0.50, 0.0, visibility)
        list[454] = LandmarkPoint(0.72, 0.50, 0.0, visibility)
        list[1] = LandmarkPoint(0.50, 0.52, -0.05, visibility)
        list[33] = LandmarkPoint(0.36, 0.40, 0.0, visibility)
        list[133] = LandmarkPoint(0.45, 0.40, 0.0, visibility)
        list[362] = LandmarkPoint(0.55, 0.40, 0.0, visibility)
        list[263] = LandmarkPoint(0.64, 0.40, 0.0, visibility)
        val half = if (blinkClosed) 0.005 else 0.016
        list[159] = LandmarkPoint(0.405, 0.40 - half, 0.0, visibility)
        list[145] = LandmarkPoint(0.405, 0.40 + half, 0.0, visibility)
        list[386] = LandmarkPoint(0.595, 0.40 - half, 0.0, visibility)
        list[374] = LandmarkPoint(0.595, 0.40 + half, 0.0, visibility)
        list[105] = LandmarkPoint(0.405, 0.34, 0.0, visibility)
        list[334] = LandmarkPoint(0.595, 0.34, 0.0, visibility)
        list[107] = LandmarkPoint(0.46, 0.35, 0.0, visibility)
        list[336] = LandmarkPoint(0.54, 0.35, 0.0, visibility)
        list[61] = LandmarkPoint(0.42, 0.65, 0.0, visibility)
        list[291] = LandmarkPoint(0.58, 0.65, 0.0, visibility)
        list[13] = LandmarkPoint(0.50, 0.64, 0.0, visibility)
        list[14] = LandmarkPoint(0.50, 0.66, 0.0, visibility)
        if (count >= 478) {
            list[468] = LandmarkPoint(0.405, 0.40, 0.0, visibility)
            list[473] = LandmarkPoint(0.595, 0.40, 0.0, visibility)
        }
        return list
    }

    @Test
    fun configEnforcesAndroidP0InvariantsAndEnums() {
        val cfg = loadConfig()
        assertEquals(478, cfg.landmarkCount)
        assertEquals("mediapipe_face_landmarker_478_v1", cfg.landmarkTopologyId)
        assertEquals(1, cfg.maxFacesAndroid)
        assertFalse(cfg.enableAuModelAndroid)
        assertFalse(cfg.blendshapesAreFacsAu)
        assertFalse(cfg.gazeP0InferenceEnabled)
        assertFalse(cfg.microExpressionP0Enabled)
        assertFalse(cfg.recordingDefault)
        assertFalse(cfg.videoRecordingDefault)
        assertFalse(cfg.rawLandmarksPersistDefault)
        assertTrue(cfg.reviewRequiredDefault)
        assertEquals(12, BehavioralFailureCode.values().size)
        assertEquals(16, VisualInteractionState.values().size)
        assertEquals(4, QualityTier.values().size)
    }

    @Test
    fun roiTrackerResetsOnRotationAndMultiFaceReturnsExplicitCode() {
        val cfg = loadConfig()
        val adapter = MediaPipeFaceLandmarkAdapter(cfg)
        val sig0 = FaceInputSignature("camera", 1280, 720, 0, false)
        val sig90 = FaceInputSignature("camera", 1280, 720, 90, false)

        val first = adapter.analyzeFrame(sig0, 100L, 1, 0.95, syntheticMesh(), 0.55)
        assertTrue(first is FaceLandmarkResult.Valid)
        assertFalse((first as FaceLandmarkResult.Valid).frame.usedRoiTracking)

        val tracked = adapter.analyzeFrame(sig0, 200L, 1, 0.95, syntheticMesh(), 0.55)
        assertTrue((tracked as FaceLandmarkResult.Valid).frame.usedRoiTracking)

        val rotated = adapter.analyzeFrame(sig90, 300L, 1, 0.95, syntheticMesh(), 0.55)
        assertFalse((rotated as FaceLandmarkResult.Valid).frame.usedRoiTracking)

        val multi = adapter.analyzeFrame(sig90, 400L, 2, 0.95, syntheticMesh(), 0.55)
        assertTrue(multi is FaceLandmarkResult.Failure)
        assertEquals(BehavioralFailureCode.MULTIPLE_FACES, (multi as FaceLandmarkResult.Failure).code)
    }

    @Test
    fun missingLandmarksLowQualityAndTimestampUncertainAbstainCleanly() {
        val cfg = loadConfig()
        val ext = BehavioralFeatureExtractor(cfg)
        val qa = BehavioralQualityAssessor(cfg.qualityThresholds, cfg.maxClockUncertaintyMs)
        val binder = BehavioralTimelineBinder(cfg)

        val mesh = syntheticMesh().toMutableList()
        mesh[159] = LandmarkPoint(Double.NaN, Double.NaN, 0.0, 0.0)
        val sig = FaceInputSignature("camera", 1280, 720, 0, false)
        val frame = FaceMeshFrame(1000L, 1, 0.92, mesh, 0.50, 0.05, sig)
        val obs = ext.extractFrame(frame)
        assertNotNull(obs)
        assertTrue(obs!!.eyelidApertureMean!!.isFinite())

        val poorFrame = FaceMeshFrame(1000L, 1, 0.30, syntheticMesh(visibility = 0.2), 0.05, 0.80, sig)
        val poorQa = qa.assess(poorFrame, maxFaces = 1)
        assertFalse(poorQa.isUsable)
        val ui = binder.bindState(poorQa, null, lowPowerMode = true, recordingConsented = false)
        assertNull(ui.summary)
        assertEquals(VisualInteractionState.INSUFFICIENT_SIGNAL, ui.interactionState)
        assertTrue(ui.statusLabel.contains("INSUFFICIENT_VISUAL_SIGNAL"))
        assertEquals(cfg.lowPowerFpsAndroid, ui.effectiveFpsCap)

        val tsBadFrame = FaceMeshFrame(1000L, 1, 0.95, syntheticMesh(), 0.55, 0.05, sig, clockUncertaintyMs = 250L)
        val tsQa = qa.assess(tsBadFrame, maxFaces = 1)
        assertFalse(tsQa.isUsable)
        assertEquals(BehavioralFailureCode.TIMESTAMP_UNCERTAIN, tsQa.failureCode)
    }

    @Test
    fun claimGuardBlocksDeceptionEmotionArousalAndLegacyCueTerms() {
        val text = "Verdict Locked: LIE DETECTED 99.8% · turtleneck · blood required · SEC compliant · " +
            "AI reads emotions · stress detected from face · eye contact proves engagement · " +
            "behavioral_arousal_cue · gaze_disengagement · head_aversion · micro-expression detected · AU detected · 99.5% accurate"
        val hits = BehavioralClaimGuard.scanForbiddenClaims(text)
        assertTrue(hits.contains("verdict_locked"))
        assertTrue(hits.contains("lie_detected"))
        assertTrue(hits.contains("fabricated_turtleneck"))
        assertTrue(hits.contains("fabricated_blood_required"))
        assertTrue(hits.contains("pseudo_sec_compliant"))
        assertTrue(hits.contains("ai_reads_emotions"))
        assertTrue(hits.contains("stress_detected_from_face"))
        assertTrue(hits.contains("eye_contact_proves_engagement"))
        assertTrue(hits.contains("behavioral_arousal_cue"))
        assertTrue(hits.contains("gaze_disengagement"))
        assertTrue(hits.contains("head_aversion"))
        assertTrue(hits.contains("micro_expression_detected"))
        assertTrue(hits.contains("au_detected"))
        assertTrue(hits.contains("unsupported_99_accurate"))
    }
}
