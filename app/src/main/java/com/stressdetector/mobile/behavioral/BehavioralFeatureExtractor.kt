package com.stressdetector.mobile.behavioral

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

data class FrameObservableMeasurements(
    val timestampMs: Long,
    val faceScale: Double?,
    val eyelidApertureMean: Double?,
    val isBlinkClosure: Boolean?,
    val headPose: HeadPose?,
    val mouthAperture: Double?,
    val mouthWidth: Double?,
    val browEyeDistance: Double?,
    val innerBrowDistance: Double?,
    val noseAnchorX: Double?,
    val noseAnchorY: Double?
)

data class VisualFeatureSummary(
    val faceScale: Double?,
    val headPosePitchMeanDeg: Double?,
    val headPoseRollMeanDeg: Double?,
    val headPoseYawMeanDeg: Double?,
    val eyelidApertureMean: Double?,
    val blinkClosureCount: Int?,
    val mouthApertureMean: Double?,
    val mouthMovementStd: Double?,
    val browEyeDistanceMean: Double?,
    val innerBrowDistanceMean: Double?,
    val landmarkStabilityJitter: Double?,
    val frameMovementMagnitude: Double?,
    val auModelId: String? = null,
    val auModelSha256: String? = null,
    val reviewRequired: Boolean = true,
    val evidenceSource: String = BehavioralClaimGuard.REQUIRED_EVIDENCE_SOURCE,
    val failureCode: BehavioralFailureCode? = null
)

/** Pure FR-S11 observable geometry extractor (no emotion, arousal, or gaze interpretation). */
class BehavioralFeatureExtractor(private val config: BehavioralAnalysisConfig) {
    fun extractHeadPose(frame: FaceMeshFrame): HeadPose? {
        val m = frame.transformationMatrix
        if (m != null && m.size >= MATRIX_SIZE && m.take(MATRIX_SIZE).all(Float::isFinite)) {
            val yaw = Math.toDegrees(atan2(m[8].toDouble(), m[10].toDouble()))
            val pitch = Math.toDegrees(asin((-m[9].toDouble()).coerceIn(-1.0, 1.0)))
            val roll = Math.toDegrees(atan2(m[1].toDouble(), m[5].toDouble()))
            if (yaw.isFinite() && pitch.isFinite() && roll.isFinite()) return HeadPose(pitch, roll, yaw)
        }
        val lm = frame.landmarks
        if (lm.size < MIN_LANDMARKS) return null
        val left = lm[LEFT_EYE_OUTER]
        val right = lm[RIGHT_EYE_OUTER]
        val nose = lm[NOSE_TIP]
        val chin = lm[CHIN]
        if (!isValid(left) || !isValid(right) || !isValid(nose) || !isValid(chin)) return null
        val dx = right.x - left.x
        val dy = right.y - left.y
        val interOcular = hypot(dx, dy)
        if (interOcular <= EPSILON) return null
        val roll = Math.toDegrees(atan2(dy, dx))
        val eyeMidX = (left.x + right.x) * 0.5
        val eyeMidY = (left.y + right.y) * 0.5
        val faceHeight = max(EPSILON, hypot(chin.x - eyeMidX, chin.y - eyeMidY))
        val yaw = Math.toDegrees(atan2(nose.x - eyeMidX, interOcular * 0.5))
        val pitch = Math.toDegrees(atan2((nose.y - eyeMidY) - faceHeight * PITCH_RATIO, faceHeight * 0.5))
        return HeadPose(pitch, roll, yaw)
    }

    fun extractFrame(frame: FaceMeshFrame): FrameObservableMeasurements? {
        val lm = frame.landmarks
        if (lm.size < MIN_LANDMARKS) return null
        val bbox = LandmarkNormalizer.computeBoundingBox(lm)
        val faceScale = bbox.areaRatio.takeIf { it > 0.0 }
        val leftW = dist2d(lm[LEFT_EYE_OUTER], lm[LEFT_EYE_INNER])
        val leftH = dist2d(lm[LEFT_EYE_TOP], lm[LEFT_EYE_BOTTOM])
        val rightW = dist2d(lm[RIGHT_EYE_OUTER], lm[RIGHT_EYE_INNER])
        val rightH = dist2d(lm[RIGHT_EYE_TOP], lm[RIGHT_EYE_BOTTOM])
        val earL = if (leftH != null && leftW != null && leftW > EPSILON) leftH / leftW else null
        val earR = if (rightH != null && rightW != null && rightW > EPSILON) rightH / rightW else null
        val earMean = avgFinite(listOfNotNull(earL, earR))
        val isBlink = earMean?.let { it < config.blinkEarThreshold }

        val pose = extractHeadPose(frame)
        val mouthW = dist2d(lm[MOUTH_LEFT], lm[MOUTH_RIGHT])
        val lipH = dist2d(lm[UPPER_LIP], lm[LOWER_LIP])
        val mouthAperture = if (lipH != null && mouthW != null && mouthW > EPSILON) lipH / mouthW else null

        val interOcular = dist2d(lm[LEFT_EYE_OUTER], lm[RIGHT_EYE_OUTER])
        var browEyeDist: Double? = null
        var innerBrowDist: Double? = null
        if (interOcular != null && interOcular > EPSILON) {
            val lRaise = dist2d(lm[LEFT_BROW_MID], lm[LEFT_EYE_TOP])
            val rRaise = dist2d(lm[RIGHT_BROW_MID], lm[RIGHT_EYE_TOP])
            browEyeDist = avgFinite(listOfNotNull(lRaise, rRaise))?.div(interOcular)
            innerBrowDist = dist2d(lm[LEFT_BROW_INNER], lm[RIGHT_BROW_INNER])?.div(interOcular)
        }
        val nose = lm[NOSE_TIP]
        return FrameObservableMeasurements(
            timestampMs = frame.timestampMs,
            faceScale = faceScale,
            eyelidApertureMean = earMean,
            isBlinkClosure = isBlink,
            headPose = pose,
            mouthAperture = mouthAperture,
            mouthWidth = mouthW,
            browEyeDistance = browEyeDist,
            innerBrowDistance = innerBrowDist,
            noseAnchorX = if (isValid(nose)) nose.x else null,
            noseAnchorY = if (isValid(nose)) nose.y else null
        )
    }

    fun aggregateWindow(obs: List<FrameObservableMeasurements>, assessments: List<FacialQualityAssessment>): VisualFeatureSummary {
        val usable = obs.zip(assessments).filter { (_, q) -> q.isUsable }.map { (o, _) -> o }
        if (usable.isEmpty()) {
            val code = assessments.firstNotNullOfOrNull { it.failureCode }
                ?: BehavioralFailureCode.INSUFFICIENT_VISUAL_SIGNAL
            return VisualFeatureSummary(
                faceScale = null,
                headPosePitchMeanDeg = null,
                headPoseRollMeanDeg = null,
                headPoseYawMeanDeg = null,
                eyelidApertureMean = null,
                blinkClosureCount = null,
                mouthApertureMean = null,
                mouthMovementStd = null,
                browEyeDistanceMean = null,
                innerBrowDistanceMean = null,
                landmarkStabilityJitter = null,
                frameMovementMagnitude = null,
                failureCode = code
            )
        }
        var blinks = 0
        var prev = false
        usable.forEach { o ->
            val cur = o.isBlinkClosure == true
            if (cur && !prev) blinks += 1
            prev = cur
        }
        val posed = usable.filter { it.headPose != null }
        val motion = if (posed.size >= 2) {
            posed.zipWithNext { a, b ->
                val dt = max(1e-3, abs(b.timestampMs - a.timestampMs) / 1000.0)
                val pa = checkNotNull(a.headPose)
                val pb = checkNotNull(b.headPose)
                sqrt(sq(pb.pitchDeg - pa.pitchDeg) + sq(pb.rollDeg - pa.rollDeg) + sq(pb.yawDeg - pa.yawDeg)) / dt
            }.average()
        } else {
            null
        }
        val anchors = usable.mapNotNull { o ->
            if (o.noseAnchorX != null && o.noseAnchorY != null) o.noseAnchorX to o.noseAnchorY else null
        }
        val jitter = if (anchors.size >= 2) {
            anchors.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }.average()
        } else {
            null
        }
        val mouths = usable.mapNotNull { it.mouthAperture }
        return VisualFeatureSummary(
            faceScale = avgFinite(usable.mapNotNull { it.faceScale }),
            headPosePitchMeanDeg = avgFinite(posed.mapNotNull { it.headPose?.pitchDeg }),
            headPoseRollMeanDeg = avgFinite(posed.mapNotNull { it.headPose?.rollDeg }),
            headPoseYawMeanDeg = avgFinite(posed.mapNotNull { it.headPose?.yawDeg }),
            eyelidApertureMean = avgFinite(usable.mapNotNull { it.eyelidApertureMean }),
            blinkClosureCount = if (usable.any { it.isBlinkClosure != null }) blinks else null,
            mouthApertureMean = avgFinite(mouths),
            mouthMovementStd = stdFinite(mouths),
            browEyeDistanceMean = avgFinite(usable.mapNotNull { it.browEyeDistance }),
            innerBrowDistanceMean = avgFinite(usable.mapNotNull { it.innerBrowDistance }),
            landmarkStabilityJitter = jitter,
            frameMovementMagnitude = motion,
            auModelId = null,
            auModelSha256 = null
        )
    }

    private fun isValid(pt: LandmarkPoint): Boolean =
        pt.x.isFinite() && pt.y.isFinite() && pt.z.isFinite() && pt.visibility.isFinite() && pt.visibility > 0.0

    private fun dist2d(a: LandmarkPoint, b: LandmarkPoint): Double? =
        if (isValid(a) && isValid(b)) hypot(a.x - b.x, a.y - b.y).takeIf(Double::isFinite) else null

    private fun avgFinite(vals: List<Double>): Double? {
        val clean = vals.filter(Double::isFinite)
        return if (clean.isEmpty()) null else clean.average()
    }

    private fun stdFinite(vals: List<Double>): Double? {
        val clean = vals.filter(Double::isFinite)
        if (clean.isEmpty()) return null
        if (clean.size == 1) return 0.0
        val mean = clean.average()
        return sqrt(clean.sumOf { sq(it - mean) } / clean.size)
    }

    private fun sq(v: Double): Double = v * v

    private companion object {
        const val MIN_LANDMARKS = 468
        const val MATRIX_SIZE = 16
        const val EPSILON = 1e-6
        const val PITCH_RATIO = 0.42
        const val LEFT_EYE_OUTER = 33
        const val LEFT_EYE_INNER = 133
        const val LEFT_EYE_TOP = 159
        const val LEFT_EYE_BOTTOM = 145
        const val RIGHT_EYE_OUTER = 263
        const val RIGHT_EYE_INNER = 362
        const val RIGHT_EYE_TOP = 386
        const val RIGHT_EYE_BOTTOM = 374
        const val NOSE_TIP = 1
        const val CHIN = 152
        const val UPPER_LIP = 13
        const val LOWER_LIP = 14
        const val MOUTH_LEFT = 61
        const val MOUTH_RIGHT = 291
        const val LEFT_BROW_INNER = 107
        const val RIGHT_BROW_INNER = 336
        const val LEFT_BROW_MID = 105
        const val RIGHT_BROW_MID = 334
    }
}
