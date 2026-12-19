package com.stressdetector.mobile.behavioral

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class BehavioralFailureCode {
    NO_FACE,
    MULTIPLE_FACES,
    LOW_LIGHT,
    BLUR_OR_OCCLUSION,
    FACE_TOO_SMALL,
    TRACKING_LOST,
    TIMESTAMP_UNCERTAIN,
    FRAME_CADENCE_LOW,
    MODEL_UNAVAILABLE,
    CAMERA_UNAVAILABLE,
    INSUFFICIENT_VISUAL_SIGNAL,
    PROCESSING_BACKPRESSURE
}

enum class VisualInteractionState {
    OFF,
    CONSENT_REQUIRED,
    PERMISSION_REQUIRED,
    INITIALIZING,
    FRAMING_REQUIRED,
    TRACKING,
    LIMITED_QUALITY,
    MULTIPLE_FACES,
    PAUSED,
    THERMAL_LIMITED,
    CAMERA_UNAVAILABLE,
    MODEL_UNAVAILABLE,
    INSUFFICIENT_SIGNAL,
    STOPPING,
    COMPLETED,
    ERROR
}

enum class QualityTier {
    EXCELLENT,
    GOOD,
    LIMITED,
    INVALID
}

data class LandmarkPoint(val x: Double, val y: Double, val z: Double, val visibility: Double = 1.0)

data class FaceRoiBox(val xMin: Double, val yMin: Double, val xMax: Double, val yMax: Double) {
    val width: Double get() = max(0.0, xMax - xMin)
    val height: Double get() = max(0.0, yMax - yMin)
    val areaRatio: Double get() = width * height
}

data class FaceInputSignature(val inputType: String, val width: Int, val height: Int, val rotationDeg: Int, val mirrored: Boolean)

data class HeadPose(val pitchDeg: Double, val rollDeg: Double, val yawDeg: Double)

data class FaceMeshFrame(
    val timestampMs: Long,
    val faceCount: Int,
    val detectionConfidence: Double,
    val landmarks: List<LandmarkPoint>,
    val illuminationProxy: Double,
    val occlusionProxy: Double = 0.0,
    val inputSignature: FaceInputSignature,
    val clockUncertaintyMs: Long = 0L,
    val transformationMatrix: FloatArray? = null,
    val executionProvider: String = "cpu",
    val usedRoiTracking: Boolean = false
)

sealed interface FaceLandmarkResult {
    data class Valid(val frame: FaceMeshFrame) : FaceLandmarkResult
    data class Failure(val code: BehavioralFailureCode, val reason: String) : FaceLandmarkResult
}

/** Pure domain interface. Domain code never imports MediaPipe, Room, or ONNX concretes. */
interface FaceLandmarkAdapter {
    fun analyzeFrame(
        inputSignature: FaceInputSignature,
        timestampMs: Long,
        rawFaceCount: Int,
        detectionConfidence: Double,
        rawLandmarks: List<LandmarkPoint>,
        illuminationProxy: Double,
        occlusionProxy: Double = 0.0,
        clockUncertaintyMs: Long = 0L,
        transformationMatrix: FloatArray? = null
    ): FaceLandmarkResult
}

object LandmarkNormalizer {
    private const val MIN_MESH_LANDMARKS = 468
    private const val LEFT_EYE_OUTER = 33
    private const val RIGHT_EYE_OUTER = 263
    private const val NOSE_TIP = 1
    private const val MIN_SCALE = 1e-6

    fun computeBoundingBox(landmarks: List<LandmarkPoint>): FaceRoiBox {
        val xs = landmarks.mapNotNull { it.x.takeIf(Double::isFinite) }
        val ys = landmarks.mapNotNull { it.y.takeIf(Double::isFinite) }
        if (xs.isEmpty() || ys.isEmpty()) return FaceRoiBox(0.0, 0.0, 0.0, 0.0)
        return FaceRoiBox(
            xMin = max(0.0, xs.min()),
            yMin = max(0.0, ys.min()),
            xMax = min(1.0, xs.max()),
            yMax = min(1.0, ys.max())
        )
    }

    /** Matches desktop/behavioral/landmarks/adapter.py normalize_landmarks exactly. */
    fun normalize(landmarks: List<LandmarkPoint>): List<LandmarkPoint>? {
        if (landmarks.size < MIN_MESH_LANDMARKS) return null
        val left = landmarks[LEFT_EYE_OUTER]
        val right = landmarks[RIGHT_EYE_OUTER]
        val nose = landmarks[NOSE_TIP]
        val anchors = listOf(left.x, left.y, left.z, right.x, right.y, right.z, nose.x, nose.y, nose.z)
        if (!anchors.all(Double::isFinite)) return null
        val centerX = (left.x + right.x) * 0.5
        val centerY = (left.y + right.y) * 0.5
        val centerZ = nose.z
        val scale = hypot(right.x - left.x, right.y - left.y)
        if (scale <= MIN_SCALE || !scale.isFinite()) return null
        return landmarks.map { pt ->
            if (!pt.x.isFinite() || !pt.y.isFinite() || !pt.z.isFinite()) {
                LandmarkPoint(Double.NaN, Double.NaN, Double.NaN, 0.0)
            } else {
                LandmarkPoint(
                    x = (pt.x - centerX) / scale,
                    y = (pt.y - centerY) / scale,
                    z = (pt.z - centerZ) / scale,
                    visibility = pt.visibility
                )
            }
        }
    }
}

class FaceRoiTracker(fullDetectionEveryNFrames: Int, private val paddingRatio: Double) {
    private val fullEvery = max(1, fullDetectionEveryNFrames)
    private var lastSignature: FaceInputSignature? = null
    private var currentRoi: FaceRoiBox? = null
    private var framesSinceFull = 0

    fun activeRoi(): FaceRoiBox? = currentRoi

    fun reset() {
        currentRoi = null
        framesSinceFull = 0
    }

    fun nextRoi(signature: FaceInputSignature): FaceRoiBox? {
        if (lastSignature != signature) {
            lastSignature = signature
            reset()
            return null
        }
        val roi = currentRoi
        if (roi == null || framesSinceFull >= fullEvery) {
            framesSinceFull = 0
            return null
        }
        framesSinceFull += 1
        return roi
    }

    fun update(landmarks: List<LandmarkPoint>, faceFound: Boolean) {
        if (!faceFound || landmarks.size < 468) {
            reset()
            return
        }
        val box = LandmarkNormalizer.computeBoundingBox(landmarks)
        val padX = box.width * paddingRatio
        val padY = box.height * paddingRatio
        currentRoi = FaceRoiBox(
            xMin = max(0.0, box.xMin - padX),
            yMin = max(0.0, box.yMin - padY),
            xMax = min(1.0, box.xMax + padX),
            yMax = min(1.0, box.yMax + padY)
        )
    }
}

/** Lightweight Android FaceLandmarker pipeline wrapper (AU disabled, maxFaces = 1). */
class MediaPipeFaceLandmarkAdapter(private val config: BehavioralAnalysisConfig, private val executionProvider: String = "cpu") :
    FaceLandmarkAdapter {
    private val roiTracker = FaceRoiTracker(
        fullDetectionEveryNFrames = config.fullDetectionEveryNFramesAndroid,
        paddingRatio = config.roiPaddingRatio
    )

    override fun analyzeFrame(
        inputSignature: FaceInputSignature,
        timestampMs: Long,
        rawFaceCount: Int,
        detectionConfidence: Double,
        rawLandmarks: List<LandmarkPoint>,
        illuminationProxy: Double,
        occlusionProxy: Double,
        clockUncertaintyMs: Long,
        transformationMatrix: FloatArray?
    ): FaceLandmarkResult {
        val reusedRoi = if (config.roiReuseEnabled) roiTracker.nextRoi(inputSignature) else null
        if (rawFaceCount > config.maxFacesAndroid) {
            roiTracker.reset()
            return FaceLandmarkResult.Failure(
                BehavioralFailureCode.MULTIPLE_FACES,
                "Multiple faces detected beyond Android P0 limit (${config.maxFacesAndroid})"
            )
        }
        if (rawFaceCount <= 0 || rawLandmarks.size < config.landmarkCountFallback) {
            val code = if (reusedRoi != null) BehavioralFailureCode.TRACKING_LOST else BehavioralFailureCode.NO_FACE
            roiTracker.reset()
            return FaceLandmarkResult.Failure(code, "No valid 478/468-landmark face mesh detected")
        }
        roiTracker.update(rawLandmarks, true)
        return FaceLandmarkResult.Valid(
            FaceMeshFrame(
                timestampMs = timestampMs,
                faceCount = rawFaceCount,
                detectionConfidence = detectionConfidence,
                landmarks = rawLandmarks,
                illuminationProxy = illuminationProxy,
                occlusionProxy = occlusionProxy,
                inputSignature = inputSignature,
                clockUncertaintyMs = clockUncertaintyMs,
                transformationMatrix = transformationMatrix,
                executionProvider = executionProvider,
                usedRoiTracking = reusedRoi != null
            )
        )
    }
}
