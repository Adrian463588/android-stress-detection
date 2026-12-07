package com.stressdetector.mobile.visual.inference

import com.stressdetector.mobile.visual.domain.VisualFeature
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualFeatureExtractorTest {
    @Test
    fun extractsEulerHeadPoseFromColumnMajorRotationMatrix() {
        // Pure yaw of +30 degrees around Y axis (column-major 4x4).
        val rad = Math.toRadians(30.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val matrix = floatArrayOf(
            c, 0f, -s, 0f,
            0f, 1f, 0f, 0f,
            s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
        val pose = VisualFeatureExtractor.extractHeadPoseDegrees(matrix)
        assertNotNull(pose)
        assertEquals(30.0, requireNotNull(pose).yaw, 0.05)
        assertEquals(0.0, pose.pitch, 0.05)
        assertEquals(0.0, pose.roll, 0.05)

        val invalid = matrix.copyOf().apply { this[8] = Float.NaN }
        assertNull(VisualFeatureExtractor.extractHeadPoseDegrees(invalid))
    }

    @Test
    fun extractsBilateralFacialFeaturesAndAsymmetry() {
        val scores = mapOf(
            "browInnerUp" to 0.42,
            "browOuterUpLeft" to 0.30,
            "browOuterUpRight" to 0.10,
            "browDownLeft" to 0.60,
            "browDownRight" to 0.20,
            "eyeBlinkLeft" to 0.80,
            "eyeSquintLeft" to 0.10,
            "eyeBlinkRight" to 0.20,
            "eyeSquintRight" to 0.50,
            "mouthSmileLeft" to 0.30,
            "mouthSmileRight" to 0.30,
            "mouthDimpleLeft" to 0.45,
            "mouthDimpleRight" to 0.05,
            "mouthFrownLeft" to 0.10,
            "mouthFrownRight" to 0.20,
            "mouthStretchLeft" to 0.20,
            "mouthStretchRight" to 0.20,
            "mouthPressLeft" to 0.25,
            "mouthPressRight" to 0.15,
            "jawOpen" to 0.18,
            "eyeLookOutRight" to 0.60,
            "eyeLookInLeft" to 0.50,
            "eyeLookOutLeft" to 0.05,
            "eyeLookInRight" to 0.05,
            "eyeLookUpLeft" to 0.30,
            "eyeLookUpRight" to 0.30,
            "eyeLookDownLeft" to 0.05,
            "eyeLookDownRight" to 0.05
        )
        val extracted = VisualFeatureExtractor.extractFaceFeatures(scores, HeadPoseDegrees(10.0, -5.0, 2.0))
        assertEquals(0.42, extracted.values.getValue(VisualFeature.BROW_MOVEMENT), 1e-6)
        assertEquals(0.20, extracted.values.getValue(VisualFeature.BROW_OUTER_RAISE), 1e-6)
        assertEquals(0.40, extracted.values.getValue(VisualFeature.BROW_LOWER), 1e-6)
        assertEquals(0.34, extracted.values.getValue(VisualFeature.BROW_TENSION_COMPOSITE), 1e-6)
        assertEquals(0.25, extracted.values.getValue(VisualFeature.LIP_DIMPLER), 1e-6)
        assertEquals(0.40, extracted.asymmetries.getValue(VisualFeature.LIP_DIMPLER), 1e-6)
        assertEquals(0.20, extracted.values.getValue(VisualFeature.LIP_STRETCH), 1e-6)
        assertEquals(0.40, extracted.asymmetries.getValue(VisualFeature.BROW_LOWER), 1e-6)
        assertEquals(0.65, extracted.values.getValue(VisualFeature.EYE_BLINK_TIGHTEN), 1e-6)
        assertEquals(0.30, extracted.asymmetries.getValue(VisualFeature.EYE_BLINK_TIGHTEN), 1e-6)
        assertEquals(0.50, extracted.blinkScore ?: 0.0, 1e-6)
        assertEquals(0.50, extracted.values.getValue(VisualFeature.GAZE_HORIZONTAL), 1e-6)
        assertEquals(0.25, extracted.values.getValue(VisualFeature.GAZE_VERTICAL), 1e-6)
        assertEquals(10.0, extracted.values.getValue(VisualFeature.HEAD_YAW), 1e-6)
        assertEquals(-5.0, extracted.values.getValue(VisualFeature.HEAD_PITCH), 1e-6)
        assertEquals(2.0, extracted.values.getValue(VisualFeature.HEAD_ROLL), 1e-6)
    }

    @Test
    fun abstainsOccludedTorsoAndHandsInsteadOfImputingZeros() {
        val body = VisualFeatureExtractor.extractBodyFeatures(
            nose = BodyPoint(0.50f, 0.25f, true),
            leftShoulder = BodyPoint(0.65f, 0.45f, true, z = 0.05f),
            rightShoulder = BodyPoint(0.35f, 0.45f, true, z = -0.05f),
            leftHip = null,
            rightHip = null,
            leftWrist = BodyPoint(0.51f, 0.28f, true),
            rightWrist = BodyPoint(0.40f, 0.80f, false),
            prevWrists = BodyPoint(0.41f, 0.28f, true) to null,
            faceNoseX = 0.50f,
            faceNoseY = 0.25f,
            width = 640,
            height = 480
        )
        assertFalse(body.torsoVisible)
        assertFalse(body.lowerBodyVisible)
        assertFalse(body.values.containsKey(VisualFeature.TORSO_LEAN))
        assertTrue(body.values.getValue(VisualFeature.BODY_ORIENTATION) > 10.0)
        assertTrue(body.handsVisible)
        assertTrue(body.values.getValue(VisualFeature.HAND_ACTIVITY) > 0.2)
        assertTrue(body.values.getValue(VisualFeature.SELF_CONTACT_PROXIMITY) > 0.7)
    }
}
