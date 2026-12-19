package com.stressdetector.mobile.behavioral

import com.google.gson.JsonParser
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BehavioralParityTest {
    private fun loadConfig(): BehavioralAnalysisConfig {
        val file = listOf(
            File("src/main/assets/config/behavioral_analysis.yaml"),
            File("app/src/main/assets/config/behavioral_analysis.yaml")
        ).first { it.isFile }
        return BehavioralAnalysisConfig.fromYaml(file.readText(Charsets.UTF_8))
    }

    @Test
    fun normalizedLandmarksObservablesAndAbstentionsMatchDesktopParityVectors() {
        val cfg = loadConfig()
        val ext = BehavioralFeatureExtractor(cfg)
        val qa = BehavioralQualityAssessor(cfg.qualityThresholds, cfg.maxClockUncertaintyMs)
        val raw = javaClass.classLoader!!.getResource("behavioral/parity_vectors.json")!!.readText(Charsets.UTF_8)
        val root = JsonParser.parseString(raw).asJsonObject
        val tol = root.get("tolerance").asDouble
        assertEquals(cfg.landmarkTopologyId, root.get("landmark_topology_id").asString)
        assertEquals(cfg.claimGuardVersion, root.get("claim_guard_version").asString)
        val vectors = root.getAsJsonArray("vectors")
        assertTrue(vectors.size() >= 6)

        for (elem in vectors) {
            val v = elem.asJsonObject
            val name = v.get("name").asString
            val lm = v.getAsJsonArray("landmarks").map { pt ->
                val a = pt.asJsonArray
                LandmarkPoint(a[0].asDouble, a[1].asDouble, a[2].asDouble, a[3].asDouble)
            }
            val norm = LandmarkNormalizer.normalize(lm)
            assertNotNull("normalize failed for $name", norm)
            val expNorm = v.getAsJsonObject("expected_normalized_indices")
            for (key in expNorm.keySet()) {
                val arr = expNorm.getAsJsonArray(key)
                val actual = norm!![key.toInt()]
                assertTrue(abs(actual.x - arr[0].asDouble) <= tol)
                assertTrue(abs(actual.y - arr[1].asDouble) <= tol)
                assertTrue(abs(actual.z - arr[2].asDouble) <= tol)
            }

            val frame = FaceMeshFrame(
                timestampMs = 1000L,
                faceCount = v.get("face_count").asInt,
                detectionConfidence = v.get("detection_confidence").asDouble,
                landmarks = lm,
                illuminationProxy = v.get("illumination_proxy").asDouble,
                occlusionProxy = v.get("occlusion_proxy").asDouble,
                inputSignature = FaceInputSignature("parity_video", 1280, 720, 0, false),
                clockUncertaintyMs = v.get("clock_uncertainty_ms").asLong
            )
            val obs = ext.extractFrame(frame)!!
            val expObs = v.getAsJsonObject("expected_observables")
            assertTrue(abs((obs.faceScale ?: 0.0) - expObs.get("face_scale").asDouble) <= tol)
            assertTrue(abs((obs.eyelidApertureMean ?: 0.0) - expObs.get("eyelid_aperture_mean").asDouble) <= tol)
            assertTrue(abs((obs.mouthAperture ?: 0.0) - expObs.get("mouth_aperture").asDouble) <= tol)
            assertTrue(abs((obs.browEyeDistance ?: 0.0) - expObs.get("brow_eye_distance").asDouble) <= tol)
            assertTrue(abs((obs.innerBrowDistance ?: 0.0) - expObs.get("inner_brow_distance").asDouble) <= tol)
            assertEquals(expObs.get("is_blink_closure").asBoolean, obs.isBlinkClosure)
            assertTrue(abs(obs.headPose!!.pitchDeg - expObs.get("head_pitch_deg").asDouble) <= tol)
            assertTrue(abs(obs.headPose.rollDeg - expObs.get("head_roll_deg").asDouble) <= tol)
            assertTrue(abs(obs.headPose.yawDeg - expObs.get("head_yaw_deg").asDouble) <= tol)

            val q = qa.assess(frame, maxFaces = cfg.maxFacesAndroid, headPose = obs.headPose)
            assertEquals(name, v.get("expected_android_usable").asBoolean, q.isUsable)
            assertEquals(name, v.get("expected_android_quality_tier").asString, q.qualityTier.name.lowercase())
            val expCode = if (v.get("expected_android_abstention_code").isJsonNull) {
                null
            } else {
                v.get("expected_android_abstention_code").asString
            }
            assertEquals(name, expCode, q.failureCode?.name)
        }
    }
}
