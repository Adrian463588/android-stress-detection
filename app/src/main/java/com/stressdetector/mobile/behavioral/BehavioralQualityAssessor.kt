package com.stressdetector.mobile.behavioral

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class FacialQualityAssessment(
    val visualQuality: Double,
    val qualityTier: QualityTier,
    val qualityFlags: List<String>,
    val failureCode: BehavioralFailureCode?,
    val isUsable: Boolean
)

class BehavioralQualityAssessor(private val thresholds: BehavioralQualityThresholds, private val maxClockUncertaintyMs: Long = 100L) {
    fun assess(frame: FaceMeshFrame, maxFaces: Int, headPose: HeadPose? = null): FacialQualityAssessment {
        if (frame.clockUncertaintyMs > maxClockUncertaintyMs) {
            return invalidResult("timestamp_uncertain", BehavioralFailureCode.TIMESTAMP_UNCERTAIN)
        }
        if (frame.faceCount <= 0 || frame.landmarks.size < MIN_LANDMARKS) {
            val code = if (frame.usedRoiTracking) BehavioralFailureCode.TRACKING_LOST else BehavioralFailureCode.NO_FACE
            return invalidResult(code.name.lowercase(), code)
        }
        if (frame.faceCount > maxFaces) {
            return invalidResult("multiple_faces", BehavioralFailureCode.MULTIPLE_FACES)
        }

        val flags = mutableListOf<String>()
        var score = 1.0
        var hardFail = false
        var failure: BehavioralFailureCode? = null

        if (!frame.detectionConfidence.isFinite() || frame.detectionConfidence < thresholds.minFaceConfidence) {
            flags += "low_detection_confidence"
            score -= PENALTY_CONFIDENCE
            hardFail = true
        }
        val visValues = frame.landmarks.mapNotNull { it.visibility.takeIf(Double::isFinite) }
        val meanVis = if (visValues.isNotEmpty()) visValues.average() else 0.0
        if (meanVis < thresholds.minLandmarkVisibility) {
            flags += "low_landmark_visibility"
            score -= PENALTY_VISIBILITY
            hardFail = true
        }
        val box = LandmarkNormalizer.computeBoundingBox(frame.landmarks)
        if (box.areaRatio < thresholds.minFaceSizeRatio) {
            flags += "face_too_small"
            score -= PENALTY_FACE_SIZE
            hardFail = true
            failure = failure ?: BehavioralFailureCode.FACE_TOO_SMALL
        }
        if (frame.occlusionProxy > thresholds.maxOcclusionProxy) {
            flags += "blur_or_occlusion"
            score -= PENALTY_OCCLUSION
            hardFail = true
            failure = failure ?: BehavioralFailureCode.BLUR_OR_OCCLUSION
        }
        if (frame.illuminationProxy < thresholds.minIlluminationProxy) {
            flags += "low_light"
            score -= PENALTY_ILLUMINATION
            hardFail = true
            failure = failure ?: BehavioralFailureCode.LOW_LIGHT
        } else if (frame.illuminationProxy > thresholds.maxIlluminationProxy) {
            flags += "overexposed_light"
            score -= PENALTY_OVEREXPOSED
        }
        if (headPose != null &&
            (abs(headPose.yawDeg) > thresholds.maxHeadYawDeg || abs(headPose.pitchDeg) > thresholds.maxHeadPitchDeg)
        ) {
            flags += "head_pose_out_of_range"
            score -= PENALTY_HEAD_POSE
            hardFail = true
        }

        val clamped = max(0.0, min(1.0, score))
        val tier = when {
            clamped >= thresholds.tierExcellent && !hardFail -> QualityTier.EXCELLENT
            clamped >= thresholds.tierGood && !hardFail -> QualityTier.GOOD
            clamped >= thresholds.tierLimited && !hardFail -> QualityTier.LIMITED
            else -> QualityTier.INVALID
        }
        val usable = tier in setOf(QualityTier.EXCELLENT, QualityTier.GOOD)
        val resolvedFailure = if (usable) null else (failure ?: BehavioralFailureCode.INSUFFICIENT_VISUAL_SIGNAL)
        return FacialQualityAssessment(
            visualQuality = clamped,
            qualityTier = tier,
            qualityFlags = flags,
            failureCode = resolvedFailure,
            isUsable = usable
        )
    }

    private fun invalidResult(flag: String, code: BehavioralFailureCode): FacialQualityAssessment =
        FacialQualityAssessment(0.0, QualityTier.INVALID, listOf(flag), code, isUsable = false)

    private companion object {
        const val MIN_LANDMARKS = 468
        const val PENALTY_CONFIDENCE = 0.35
        const val PENALTY_VISIBILITY = 0.30
        const val PENALTY_FACE_SIZE = 0.25
        const val PENALTY_OCCLUSION = 0.35
        const val PENALTY_ILLUMINATION = 0.30
        const val PENALTY_OVEREXPOSED = 0.20
        const val PENALTY_HEAD_POSE = 0.25
    }
}
