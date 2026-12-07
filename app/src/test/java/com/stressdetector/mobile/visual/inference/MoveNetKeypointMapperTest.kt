package com.stressdetector.mobile.visual.inference

import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveNetKeypointMapperTest {
    @Test
    fun abstainsCompletelyWhenBlankOrLowConfidenceKeypoints() {
        val lowConfKeypoints = Array(MoveNetKeypointParser.KEYPOINT_COUNT) { floatArrayOf(0.5f, 0.5f, 0.10f) }
        val result = MoveNetKeypointParser.extractPose(
            keypoints = lowConfKeypoints,
            prevWrists = null to null,
            faceAnchors = null,
            faceNoseX = null,
            faceNoseY = null,
            headPitchDeg = null,
            width = 480,
            height = 640
        )

        assertTrue(result.values.isEmpty())
        assertFalse(result.handsVisible)
        assertFalse(result.torsoVisible)
        assertNull(result.blockingZone)
        assertNull(result.pacifyingGesture)
        assertNull(result.bodyOverlay)
    }

    @Test
    fun extractsBodyFeaturesAndForensicBlockingFromValidMoveNetKeypoints() {
        val kp = Array(MoveNetKeypointParser.KEYPOINT_COUNT) { floatArrayOf(0f, 0f, 0f) }
        // MoveNet tensor order is [y, x, score].
        kp[0] = floatArrayOf(0.22f, 0.50f, 0.92f) // nose
        kp[5] = floatArrayOf(0.36f, 0.62f, 0.90f) // left_shoulder (viewer right)
        kp[6] = floatArrayOf(0.36f, 0.38f, 0.90f) // right_shoulder (viewer left)
        kp[7] = floatArrayOf(0.50f, 0.60f, 0.85f) // left_elbow
        kp[8] = floatArrayOf(0.50f, 0.40f, 0.85f) // right_elbow
        // Crossed arms across upper torso (right wrist -> viewer right side, left wrist -> viewer left side).
        kp[9] = floatArrayOf(0.46f, 0.41f, 0.88f) // left_wrist crossed over
        kp[10] = floatArrayOf(0.46f, 0.59f, 0.88f) // right_wrist crossed over
        kp[11] = floatArrayOf(0.68f, 0.58f, 0.82f) // left_hip
        kp[12] = floatArrayOf(0.68f, 0.42f, 0.82f) // right_hip

        val faceAnchors = FaceAnchorSet(nose = VisualPoint(0.50f, 0.22f))
        val res = MoveNetKeypointParser.extractPose(
            keypoints = kp,
            prevWrists = null to null,
            faceAnchors = faceAnchors,
            faceNoseX = 0.50f,
            faceNoseY = 0.22f,
            headPitchDeg = 2.0,
            width = 480,
            height = 640
        )

        assertTrue(res.torsoVisible)
        assertTrue(res.handsVisible)
        assertNotNull(res.values[VisualFeature.SHOULDER_TILT])
        assertNotNull(res.values[VisualFeature.TORSO_LEAN])
        assertNotNull(res.values[VisualFeature.BODY_ORIENTATION])
        assertEquals(VisualBlockingZone.UPPER_BODY_TORSO, res.blockingZone)

        // Move right wrist onto neck notch for self-adaptor pacifying check.
        kp[9] = floatArrayOf(0.55f, 0.62f, 0.85f)
        kp[10] = floatArrayOf(0.32f, 0.50f, 0.90f)
        val pacifying = MoveNetKeypointParser.extractPose(
            keypoints = kp,
            prevWrists = null to null,
            faceAnchors = faceAnchors,
            faceNoseX = 0.50f,
            faceNoseY = 0.22f,
            headPitchDeg = 0.0,
            width = 480,
            height = 640
        )
        assertEquals(VisualPacifyingGesture.NECK_MANIPULATION, pacifying.pacifyingGesture)
    }
}
