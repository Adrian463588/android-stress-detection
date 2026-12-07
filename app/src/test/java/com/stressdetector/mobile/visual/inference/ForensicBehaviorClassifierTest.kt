package com.stressdetector.mobile.visual.inference

import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForensicBehaviorClassifierTest {
    private val defaultFace = FaceAnchorSet(
        nose = VisualPoint(0.50f, 0.28f),
        glabella = VisualPoint(0.50f, 0.23f),
        leftEye = VisualPoint(0.54f, 0.25f),
        rightEye = VisualPoint(0.46f, 0.25f),
        mouthCenter = VisualPoint(0.50f, 0.33f),
        chin = VisualPoint(0.50f, 0.37f)
    )

    @Test
    fun detectsUpperBodyCrossedArmsAndAbstainsLowerBodyWhenInvisible() {
        val basePose = PoseAnchorSet(
            nose = BodyPoint(0.50f, 0.28f, true),
            leftShoulder = BodyPoint(0.65f, 0.48f, true),
            rightShoulder = BodyPoint(0.35f, 0.48f, true),
            leftWrist = BodyPoint(0.42f, 0.60f, true),
            rightWrist = BodyPoint(0.58f, 0.60f, true),
            width = 640,
            height = 480
        )
        val blocking = ForensicBehaviorClassifier.classifyBlocking(basePose, defaultFace)
        assertNotNull(blocking)
        assertEquals(VisualBlockingZone.UPPER_BODY_TORSO, requireNotNull(blocking).zone)

        // When wrists are neutral and knees are invisible, lower body blocking abstains.
        val neutralPose = basePose.copy(
            leftWrist = BodyPoint(0.72f, 0.75f, true),
            rightWrist = BodyPoint(0.28f, 0.75f, true),
            leftHip = BodyPoint(0.60f, 0.78f, true),
            rightHip = BodyPoint(0.40f, 0.78f, true),
            leftKnee = BodyPoint(0.40f, 0.90f, false),
            rightKnee = BodyPoint(0.60f, 0.90f, false)
        )
        assertNull(ForensicBehaviorClassifier.classifyBlocking(neutralPose, defaultFace))

        // When knees become clearly visible & crossed, LOWER_BODY triggers.
        val crossedLegsPose = neutralPose.copy(
            leftKnee = BodyPoint(0.42f, 0.90f, true),
            rightKnee = BodyPoint(0.58f, 0.90f, true)
        )
        assertEquals(
            VisualBlockingZone.LOWER_BODY,
            ForensicBehaviorClassifier.classifyBlocking(crossedLegsPose, defaultFace)?.zone
        )
    }

    @Test
    fun detectsAllFiveSelfAdaptorPacifyingGestures() {
        fun poseWithRightWrist(x: Float, y: Float) = PoseAnchorSet(
            nose = BodyPoint(0.50f, 0.28f, true),
            leftShoulder = BodyPoint(0.65f, 0.48f, true),
            rightShoulder = BodyPoint(0.35f, 0.48f, true),
            rightWrist = BodyPoint(x, y, true),
            width = 640,
            height = 480
        )
        assertEquals(
            VisualPacifyingGesture.EYE_RUBBING,
            ForensicBehaviorClassifier.classifyPacifying(poseWithRightWrist(0.46f, 0.25f), defaultFace, 0.08)?.gesture
        )
        assertEquals(
            VisualPacifyingGesture.NOSE_TOUCHING,
            ForensicBehaviorClassifier.classifyPacifying(poseWithRightWrist(0.50f, 0.29f), defaultFace, 0.05)?.gesture
        )
        assertEquals(
            VisualPacifyingGesture.NECK_MANIPULATION,
            ForensicBehaviorClassifier.classifyPacifying(poseWithRightWrist(0.50f, 0.42f), defaultFace, 0.05)?.gesture
        )
        assertEquals(
            VisualPacifyingGesture.HEAD_RUBBING,
            ForensicBehaviorClassifier.classifyPacifying(poseWithRightWrist(0.52f, 0.16f), defaultFace, 0.05)?.gesture
        )
        assertEquals(
            VisualPacifyingGesture.FACE_TOUCHING,
            ForensicBehaviorClassifier.classifyPacifying(poseWithRightWrist(0.58f, 0.34f), defaultFace, 0.02)?.gesture
        )
    }

    @Test
    fun computesNormalizedAnchorPointVelocityPerSecond() {
        val nextFace = defaultFace.copy(glabella = VisualPoint(0.50f, 0.21f))
        val vel = ForensicBehaviorClassifier.computeAnchorVelocityPerSec(
            prev = defaultFace,
            curr = nextFace,
            dtMs = 100L,
            interOcularDist = 0.08f
        )
        assertNotNull(vel)
        assertTrue(requireNotNull(vel) > 2.0)
    }
}
