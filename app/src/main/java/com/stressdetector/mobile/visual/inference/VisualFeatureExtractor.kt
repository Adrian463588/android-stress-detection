package com.stressdetector.mobile.visual.inference

import com.stressdetector.mobile.visual.domain.VisualFeature
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

internal data class HeadPoseDegrees(val yaw: Double, val pitch: Double, val roll: Double)

internal data class BodyPoint(val x: Float, val y: Float, val visible: Boolean, val z: Float = 0f)

internal data class FaceExtraction(
    val values: Map<VisualFeature, Double>,
    val asymmetries: Map<VisualFeature, Double>,
    val blinkScore: Double? = null
)

internal data class BodyExtraction(
    val values: Map<VisualFeature, Double>,
    val nextWrists: Pair<BodyPoint?, BodyPoint?>,
    val handsVisible: Boolean,
    val torsoVisible: Boolean,
    val lowerBodyVisible: Boolean = false,
    val maxWristSpeedNorm: Double = 0.0
)

internal object VisualFeatureExtractor {
    private const val MIN_SHOULDER_WIDTH_FRACTION = 0.08
    private const val FACE_POSE_NOSE_TOLERANCE = 0.14f
    private const val SELF_CONTACT_SCALE = 1.8

    fun extractHeadPoseDegrees(matrix: FloatArray): HeadPoseDegrees? {
        if (matrix.size < 16) return null
        val r02 = matrix[8].toDouble()
        val r22 = matrix[10].toDouble()
        val r12 = matrix[9].toDouble()
        val r10 = matrix[1].toDouble()
        val r11 = matrix[5].toDouble()
        if (!r02.isFinite() || !r22.isFinite() || !r12.isFinite() || !r10.isFinite() || !r11.isFinite()) {
            return null
        }
        val yaw = Math.toDegrees(atan2(r02, r22))
        val pitch = Math.toDegrees(asin((-r12).coerceIn(-1.0, 1.0)))
        val roll = Math.toDegrees(atan2(r10, r11))
        if (!yaw.isFinite() || !pitch.isFinite() || !roll.isFinite()) return null
        return HeadPoseDegrees(yaw, pitch, roll)
    }

    fun extractFaceFeatures(scores: Map<String, Double>, headPose: HeadPoseDegrees?): FaceExtraction {
        val values = linkedMapOf<VisualFeature, Double>()
        val asymmetries = linkedMapOf<VisualFeature, Double>()

        fun finiteScore(name: String): Double? = scores[name]?.takeIf { it.isFinite() }

        fun addBilateral(feature: VisualFeature, left: Double?, right: Double?) {
            if (left != null && right != null) {
                values[feature] = (left + right) / 2.0
                asymmetries[feature] = abs(left - right)
            } else {
                val single = left ?: right ?: return
                values[feature] = single
            }
        }

        val browInner = finiteScore("browInnerUp")
        browInner?.let { values[VisualFeature.BROW_MOVEMENT] = it }
        addBilateral(VisualFeature.BROW_OUTER_RAISE, finiteScore("browOuterUpLeft"), finiteScore("browOuterUpRight"))
        addBilateral(VisualFeature.BROW_LOWER, finiteScore("browDownLeft"), finiteScore("browDownRight"))
        val browParts = listOfNotNull(
            browInner,
            values[VisualFeature.BROW_OUTER_RAISE],
            values[VisualFeature.BROW_LOWER]
        )
        if (browParts.isNotEmpty()) {
            values[VisualFeature.BROW_TENSION_COMPOSITE] = browParts.average()
        }
        val leftEye = maxFinite(finiteScore("eyeBlinkLeft"), finiteScore("eyeSquintLeft"))
        val rightEye = maxFinite(finiteScore("eyeBlinkRight"), finiteScore("eyeSquintRight"))
        addBilateral(VisualFeature.EYE_BLINK_TIGHTEN, leftEye, rightEye)
        addBilateral(VisualFeature.LIP_CORNER_PULL, finiteScore("mouthSmileLeft"), finiteScore("mouthSmileRight"))
        addBilateral(VisualFeature.LIP_DIMPLER, finiteScore("mouthDimpleLeft"), finiteScore("mouthDimpleRight"))
        addBilateral(VisualFeature.LIP_CORNER_DEPRESS, finiteScore("mouthFrownLeft"), finiteScore("mouthFrownRight"))
        addBilateral(VisualFeature.LIP_STRETCH, finiteScore("mouthStretchLeft"), finiteScore("mouthStretchRight"))
        addBilateral(VisualFeature.LIP_PRESS_TIGHTEN, finiteScore("mouthPressLeft"), finiteScore("mouthPressRight"))
        finiteScore("jawOpen")?.let { values[VisualFeature.JAW_OPEN] = it }

        val lookOutRight = finiteScore("eyeLookOutRight")
        val lookInLeft = finiteScore("eyeLookInLeft")
        val lookOutLeft = finiteScore("eyeLookOutLeft")
        val lookInRight = finiteScore("eyeLookInRight")
        val rightward = avgFinite(lookOutRight, lookInLeft)
        val leftward = avgFinite(lookOutLeft, lookInRight)
        if (rightward != null || leftward != null) {
            values[VisualFeature.GAZE_HORIZONTAL] = ((rightward ?: 0.0) - (leftward ?: 0.0)).coerceIn(-1.0, 1.0)
            if (lookOutRight != null && lookInRight != null && lookOutLeft != null && lookInLeft != null) {
                val rightEyeShift = lookOutRight - lookInRight
                val leftEyeShift = lookInLeft - lookOutLeft
                asymmetries[VisualFeature.GAZE_HORIZONTAL] = abs(rightEyeShift - leftEyeShift)
            }
        }

        val lookUpLeft = finiteScore("eyeLookUpLeft")
        val lookUpRight = finiteScore("eyeLookUpRight")
        val lookDownLeft = finiteScore("eyeLookDownLeft")
        val lookDownRight = finiteScore("eyeLookDownRight")
        val upward = avgFinite(lookUpLeft, lookUpRight)
        val downward = avgFinite(lookDownLeft, lookDownRight)
        if (upward != null || downward != null) {
            values[VisualFeature.GAZE_VERTICAL] = ((upward ?: 0.0) - (downward ?: 0.0)).coerceIn(-1.0, 1.0)
            if (lookUpLeft != null && lookDownLeft != null && lookUpRight != null && lookDownRight != null) {
                val leftEyePitch = lookUpLeft - lookDownLeft
                val rightEyePitch = lookUpRight - lookDownRight
                asymmetries[VisualFeature.GAZE_VERTICAL] = abs(leftEyePitch - rightEyePitch)
            }
        }

        val blinkScore = avgFinite(finiteScore("eyeBlinkLeft"), finiteScore("eyeBlinkRight"))

        if (headPose != null) {
            values[VisualFeature.HEAD_YAW] = headPose.yaw
            values[VisualFeature.HEAD_PITCH] = headPose.pitch
            values[VisualFeature.HEAD_ROLL] = headPose.roll
        }
        return FaceExtraction(values, asymmetries, blinkScore)
    }

    @Suppress("LongParameterList")
    fun extractBodyFeatures(
        nose: BodyPoint?,
        leftShoulder: BodyPoint?,
        rightShoulder: BodyPoint?,
        leftHip: BodyPoint?,
        rightHip: BodyPoint?,
        leftWrist: BodyPoint?,
        rightWrist: BodyPoint?,
        prevWrists: Pair<BodyPoint?, BodyPoint?>,
        faceNoseX: Float,
        faceNoseY: Float,
        width: Int,
        height: Int,
        leftKnee: BodyPoint? = null,
        rightKnee: BodyPoint? = null,
        leftAnkle: BodyPoint? = null,
        rightAnkle: BodyPoint? = null
    ): BodyExtraction {
        val missingShoulder = nose == null ||
            !nose.visible ||
            leftShoulder == null ||
            !leftShoulder.visible ||
            rightShoulder == null ||
            !rightShoulder.visible
        if (width <= 0 || height <= 0 || missingShoulder) {
            return BodyExtraction(emptyMap(), null to null, handsVisible = false, torsoVisible = false, lowerBodyVisible = false)
        }
        if (abs(faceNoseX - nose.x) >= FACE_POSE_NOSE_TOLERANCE || abs(faceNoseY - nose.y) >= FACE_POSE_NOSE_TOLERANCE) {
            return BodyExtraction(emptyMap(), null to null, handsVisible = false, torsoVisible = false, lowerBodyVisible = false)
        }
        val dx = abs(leftShoulder.x - rightShoulder.x) * width.toDouble()
        if (!dx.isFinite() || dx < width * MIN_SHOULDER_WIDTH_FRACTION) {
            return BodyExtraction(emptyMap(), null to null, handsVisible = false, torsoVisible = false, lowerBodyVisible = false)
        }
        val values = linkedMapOf<VisualFeature, Double>()
        val dy = (leftShoulder.y - rightShoulder.y) * height.toDouble()
        values[VisualFeature.SHOULDER_TILT] = Math.toDegrees(atan2(dy, dx))
        if (leftShoulder.z.isFinite() && rightShoulder.z.isFinite()) {
            val dz = (leftShoulder.z - rightShoulder.z).toDouble() * width.toDouble()
            val bodyYaw = Math.toDegrees(atan2(dz, dx)).coerceIn(-90.0, 90.0)
            if (bodyYaw.isFinite()) values[VisualFeature.BODY_ORIENTATION] = bodyYaw
        }

        val midShoulderX = (leftShoulder.x + rightShoulder.x) / 2.0
        val midShoulderY = (leftShoulder.y + rightShoulder.y) / 2.0
        val elevation = ((midShoulderY - nose.y.toDouble()) * height.toDouble()) / dx
        if (elevation.isFinite()) values[VisualFeature.SHOULDER_ELEVATION] = elevation

        val validHips = leftHip != null && leftHip.visible && rightHip != null && rightHip.visible
        if (validHips) {
            val midHipX = (requireNotNull(leftHip).x + requireNotNull(rightHip).x) / 2.0
            val midHipY = (leftHip.y + rightHip.y) / 2.0
            val torsoHeight = (midHipY - midShoulderY) * height.toDouble()
            if (torsoHeight > dx * 0.25) {
                val torsoOffset = (midShoulderX - midHipX) * width.toDouble()
                values[VisualFeature.TORSO_LEAN] = Math.toDegrees(atan2(torsoOffset, torsoHeight))
            }
        }

        val activeLeft = leftWrist?.takeIf { it.visible }
        val activeRight = rightWrist?.takeIf { it.visible }
        val handsVisible = activeLeft != null || activeRight != null
        var maxWristSpeed = 0.0
        if (handsVisible) {
            val leftDisp = displacementNorm(activeLeft, prevWrists.first, width, height, dx)
            val rightDisp = displacementNorm(activeRight, prevWrists.second, width, height, dx)
            maxWristSpeed = maxOf(leftDisp, rightDisp)
            values[VisualFeature.HAND_ACTIVITY] = maxWristSpeed

            val minFaceDist = listOfNotNull(activeLeft, activeRight).minOf { pt ->
                hypot((pt.x - faceNoseX) * width.toDouble(), (pt.y - faceNoseY) * height.toDouble())
            }
            values[VisualFeature.SELF_CONTACT_PROXIMITY] = (1.0 - minFaceDist / (dx * SELF_CONTACT_SCALE)).coerceIn(0.0, 1.0)
        }
        val lowerBodyVisible = (leftKnee?.visible == true && rightKnee?.visible == true) ||
            (leftAnkle?.visible == true && rightAnkle?.visible == true)
        return BodyExtraction(
            values = values,
            nextWrists = activeLeft to activeRight,
            handsVisible = handsVisible,
            torsoVisible = values.containsKey(VisualFeature.TORSO_LEAN),
            lowerBodyVisible = lowerBodyVisible,
            maxWristSpeedNorm = maxWristSpeed
        )
    }

    private fun maxFinite(a: Double?, b: Double?): Double? = when {
        a != null && b != null -> maxOf(a, b)
        else -> a ?: b
    }

    private fun avgFinite(a: Double?, b: Double?): Double? = when {
        a != null && b != null -> (a + b) / 2.0
        else -> a ?: b
    }

    private fun displacementNorm(current: BodyPoint?, previous: BodyPoint?, width: Int, height: Int, shoulderPx: Double): Double {
        if (current == null || previous == null) return 0.0
        val distPx = hypot((current.x - previous.x) * width.toDouble(), (current.y - previous.y) * height.toDouble())
        return (distPx / shoulderPx).takeIf { it.isFinite() } ?: 0.0
    }
}
