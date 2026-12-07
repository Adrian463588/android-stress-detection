package com.stressdetector.mobile.visual.inference

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualEngineProfile
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualOverlaySnapshot
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPoint
import com.stressdetector.mobile.visual.domain.VisualPolicy
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRect
import com.stressdetector.mobile.visual.domain.VisualRoiLock
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

internal data class VisualMeasurements(
    val quality: VisualQuality,
    val values: Map<VisualFeature, Double> = emptyMap(),
    val asymmetries: Map<VisualFeature, Double> = emptyMap(),
    val faceRan: Boolean = false,
    val poseRan: Boolean = false,
    val headPose: HeadPoseDegrees? = null,
    val blinkScore: Double? = null,
    val handsVisible: Boolean = false,
    val torsoVisible: Boolean = false,
    val overlay: VisualOverlaySnapshot? = null,
    val peakAnchorVelocityPerSec: Double? = null,
    val blockingZone: VisualBlockingZone? = null,
    val blockingScore: Double? = null,
    val pacifyingGesture: VisualPacifyingGesture? = null,
    val pacifyingScore: Double? = null,
    val lowerBodyVisible: Boolean = false,
    val liveAuIntensities: Map<Int, Double> = emptyMap(),
    val liveAuPresences: Map<Int, Double> = emptyMap(),
    val auBackendLabel: String = "MediaPipe 478",
    val poseBackendLabel: String = "MoveNet Lightning INT8",
    val engineNotice: String? = null
)

internal class VisualLandmarkers(
    private val context: Context,
    private val config: VisualConfig,
    private val delegate: Delegate = Delegate.CPU,
    private val poseDecimationMs: Long = DEFAULT_POSE_DECIMATION_MS
) : AutoCloseable {
    private val face = FaceLandmarker.createFromOptions(
        context,
        FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(options(context, "face_landmarker.task", VisualPolicy.FACE_SHA256, delegate))
            .setRunningMode(RunningMode.VIDEO)
            .setNumFaces(2)
            .setMinFaceDetectionConfidence(0.4f)
            .setMinFacePresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.4f)
            .setOutputFaceBlendshapes(config.face)
            .setOutputFacialTransformationMatrixes(config.face)
            .build()
    )

    private val libreFace: LibreFace2OnnxAnalyzer?
    private val openFace3: OpenFace3OnnxAnalyzer?
    private var moveNetLightning: MoveNetLiteRtAnalyzer? = null
    private var moveNetThunder: MoveNetLiteRtAnalyzer? = null
    private var fallbackPose: PoseLandmarker? = null
    private val megcSpotter = Megc2026TemporalSpotter()
    private val startupNotice: String?
    private val activeAuBackendLabel: String

    private val alignPixels = IntArray(FaceImageAligner.OUTPUT_SIZE * FaceImageAligner.OUTPUT_SIZE)
    private val alignNchw = FloatArray(LibreFace2OnnxAnalyzer.EXPECTED_INPUT_FLOATS)
    private val alignScratchBitmap = Bitmap.createBitmap(
        FaceImageAligner.OUTPUT_SIZE,
        FaceImageAligner.OUTPUT_SIZE,
        Bitmap.Config.ARGB_8888
    )

    init {
        var notice: String? = null
        var of3: OpenFace3OnnxAnalyzer? = null
        if (config.face &&
            (config.engineProfile == VisualEngineProfile.OPENFACE_3_MULTITASK ||
                config.engineProfile == VisualEngineProfile.CONSENSUS_CALIBRATED)
        ) {
            try {
                of3 = OpenFace3OnnxAnalyzer(context)
            } catch (missing: ModelIntegrityException) {
                notice = "Bobot eksternal ${config.engineProfile.label} belum terpasang · " +
                    "memakai LibreFace 2.0 INT8 lokal (${missing.message})"
            }
        }
        openFace3 = of3
        libreFace = if (config.face && config.engineProfile != VisualEngineProfile.MEDIAPIPE_LIGHTWEIGHT) {
            try {
                LibreFace2OnnxAnalyzer(context)
            } catch (missing: ModelIntegrityException) {
                if (notice == null) {
                    notice = "LibreFace ONNX tidak tersedia · memakai MediaPipe 478 (${missing.message})"
                }
                null
            }
        } else {
            null
        }
        activeAuBackendLabel = when {
            of3 != null -> "OpenFace 3.0 ONNX"
            libreFace != null -> "LibreFace 2.0 INT8 ONNX"
            else -> "MediaPipe 478"
        }
        startupNotice = notice
    }

    private var lastPoseMs = -1L
    private var prevWrists: Pair<BodyPoint?, BodyPoint?> = null to null
    private var lastBodyOverlay: VisualOverlaySnapshot? = null
    private var lastUserRoiLock: VisualRoiLock? = null
    private var trackedRoi: VisualRoiLock? = null
    private var prevFaceAnchors: FaceAnchorSet? = null
    private var prevFaceTimestampMs = -1L
    private var lastBlockingZone: VisualBlockingZone? = null
    private var lastBlockingScore: Double? = null
    private var lastPacifyingGesture: VisualPacifyingGesture? = null
    private var lastPacifyingScore: Double? = null
    private var lastLowerBodyVisible = false

    @Suppress("ComplexCondition", "CyclomaticComplexMethod", "LongMethod", "ReturnCount")
    fun analyze(
        bitmap: Bitmap,
        timestampMs: Long,
        rotation: Int,
        roiLock: VisualRoiLock? = null,
        allowPose: Boolean = true,
        poseIntervalOverrideMs: Long? = null,
        preferPowerSavePose: Boolean = false
    ): VisualMeasurements {
        if (roiLock != lastUserRoiLock) {
            lastUserRoiLock = roiLock
            trackedRoi = roiLock
        }
        val uprightW = if (rotation % 180 != 0) bitmap.height else bitmap.width
        val uprightH = if (rotation % 180 != 0) bitmap.width else bitmap.height
        if (!usableImage(bitmap)) {
            resetTransientState()
            return VisualMeasurements(VisualQuality.OBSCURED)
        }
        val image = BitmapImageBuilder(bitmap).build()
        try {
            val transform = ImageProcessingOptions.builder().setRotationDegrees(rotation).build()
            val faces = face.detectForVideo(image, transform, timestampMs)
            val allFaces = faces.faceLandmarks()
            if (allFaces.isEmpty()) {
                resetTransientState()
                return VisualMeasurements(VisualQuality.NO_TARGET, faceRan = true)
            }
            val selectedFaceIdx: Int
            if (trackedRoi == null) {
                if (allFaces.size > 1) {
                    resetTransientState()
                    return VisualMeasurements(VisualQuality.MULTIPLE_TARGETS, faceRan = true)
                }
                selectedFaceIdx = 0
            } else {
                val anchor = requireNotNull(trackedRoi)
                val match = allFaces.withIndex()
                    .mapNotNull { (idx, pts) ->
                        val n = pts.getOrNull(1)?.takeIf { it.inFrame() } ?: return@mapNotNull null
                        val d = hypot(n.x() - anchor.centerX, n.y() - anchor.centerY)
                        if (d <= anchor.radius) idx to d else null
                    }
                    .minByOrNull { it.second }
                if (match == null) {
                    resetTransientState()
                    return VisualMeasurements(VisualQuality.NO_TARGET, faceRan = true)
                }
                selectedFaceIdx = match.first
            }

            val facePoints = allFaces[selectedFaceIdx]
            val nose = facePoints.getOrNull(1)?.takeIf { it.inFrame() } ?: run {
                resetTransientState()
                return VisualMeasurements(VisualQuality.OBSCURED, faceRan = true)
            }
            if (nose.x() !in 0.08f..0.92f || nose.y() !in 0.06f..0.94f) {
                resetTransientState()
                return VisualMeasurements(VisualQuality.OBSCURED, faceRan = true)
            }
            trackedRoi = trackedRoi?.let {
                it.copy(
                    centerX = it.centerX * 0.85f + nose.x() * 0.15f,
                    centerY = it.centerY * 0.85f + nose.y() * 0.15f
                )
            }

            val leftEye = facePoints.facePoint(159)
            val rightEye = facePoints.facePoint(386)
            val mouthLeft = facePoints.facePoint(61)
            val mouthRight = facePoints.facePoint(291)
            val mouthCenter = if (mouthLeft != null && mouthRight != null) {
                VisualPoint((mouthLeft.x + mouthRight.x) / 2f, (mouthLeft.y + mouthRight.y) / 2f)
            } else {
                null
            }
            val faceAnchors = FaceAnchorSet(
                nose = VisualPoint(nose.x(), nose.y()),
                glabella = facePoints.facePoint(168),
                leftEye = leftEye,
                rightEye = rightEye,
                leftBrow = facePoints.facePoint(105),
                rightBrow = facePoints.facePoint(334),
                mouthCenter = mouthCenter,
                chin = facePoints.facePoint(152)
            )
            val iod = if (leftEye != null && rightEye != null) {
                hypot(leftEye.x - rightEye.x, leftEye.y - rightEye.y)
            } else {
                0.08f
            }
            val peakVelocity = ForensicBehaviorClassifier.computeAnchorVelocityPerSec(
                prev = prevFaceAnchors,
                curr = faceAnchors,
                dtMs = timestampMs - prevFaceTimestampMs,
                interOcularDist = iod
            )
            prevFaceAnchors = faceAnchors
            prevFaceTimestampMs = timestampMs

            val faceBox = computeFaceBox(facePoints)
            val values = linkedMapOf<VisualFeature, Double>()
            val asymmetries = linkedMapOf<VisualFeature, Double>()
            var headPose: HeadPoseDegrees? = null
            var blinkScore: Double? = null
            var liveAuIntensities: Map<Int, Double> = emptyMap()
            var liveAuPresences: Map<Int, Double> = emptyMap()
            if (config.face) {
                val blendshapeScores = faces.faceBlendshapes().orElse(emptyList())
                    .getOrNull(selectedFaceIdx)
                    .orEmpty()
                    .associate { it.categoryName() to it.score().toDouble() }
                val matrix = faces.facialTransformationMatrixes().orElse(emptyList()).getOrNull(selectedFaceIdx)
                headPose = matrix?.let(VisualFeatureExtractor::extractHeadPoseDegrees)
                val faceResult = VisualFeatureExtractor.extractFaceFeatures(blendshapeScores, headPose)
                values += faceResult.values
                asymmetries += faceResult.asymmetries
                blinkScore = faceResult.blinkScore

                val lf = libreFace
                if (lf != null && FaceImageAligner.alignAndNormalize(
                        source = bitmap,
                        landmarks = facePoints,
                        rotationDegrees = rotation,
                        outPixels = alignPixels,
                        outNchw = alignNchw,
                        scratchBitmap = alignScratchBitmap
                    )
                ) {
                    val auResult = lf.analyzeAlignedNchw(alignNchw)
                    liveAuIntensities = auResult.auIntensities
                    liveAuPresences = auResult.auPresences
                    auResult.auIntensities[1]?.let { values[VisualFeature.BROW_MOVEMENT] = (it / 5.0).coerceIn(0.0, 1.0) }
                    auResult.auIntensities[2]?.let { values[VisualFeature.BROW_OUTER_RAISE] = (it / 5.0).coerceIn(0.0, 1.0) }
                    auResult.auIntensities[4]?.let { values[VisualFeature.BROW_LOWER] = (it / 5.0).coerceIn(0.0, 1.0) }
                    val tensionMax = listOfNotNull(
                        values[VisualFeature.BROW_MOVEMENT],
                        values[VisualFeature.BROW_OUTER_RAISE],
                        values[VisualFeature.BROW_LOWER]
                    ).maxOrNull()
                    if (tensionMax != null) values[VisualFeature.BROW_TENSION_COMPOSITE] = tensionMax
                    auResult.auPresences[7]?.let { p7 ->
                        values[VisualFeature.EYE_BLINK_TIGHTEN] = max(p7, blinkScore ?: 0.0)
                    }
                    auResult.auIntensities[12]?.let {
                        values[VisualFeature.LIP_CORNER_PULL] = (it / 5.0).coerceIn(0.0, 1.0)
                    }
                    auResult.auPresences[14]?.let { values[VisualFeature.LIP_DIMPLER] = it }
                    auResult.auIntensities[15]?.let {
                        values[VisualFeature.LIP_CORNER_DEPRESS] = (it / 5.0).coerceIn(0.0, 1.0)
                    }
                    auResult.auIntensities[20]?.let {
                        values[VisualFeature.LIP_STRETCH] = (it / 5.0).coerceIn(0.0, 1.0)
                    }
                    val lipPress = listOfNotNull(auResult.auPresences[23], auResult.auPresences[24]).maxOrNull()
                    if (lipPress != null) values[VisualFeature.LIP_PRESS_TIGHTEN] = lipPress
                    val jaw = listOfNotNull(auResult.auIntensities[25], auResult.auIntensities[26]).maxOrNull()
                    if (jaw != null) values[VisualFeature.JAW_OPEN] = (jaw / 5.0).coerceIn(0.0, 1.0)

                    megcSpotter.pushAndSpot(
                        timestampMs = timestampMs,
                        auIntensities = liveAuIntensities,
                        peakAnchorVelocityPerSec = peakVelocity,
                        effectiveFps = null,
                        supportsHighSpeedSpotting = false
                    )
                }
            }

            var poseRan = false
            var handsVisible = false
            var torsoVisible = false
            var poseBackend = if (config.body) "MoveNet Lightning INT8" else "Nonaktif"
            val effectivePoseIntervalMs = poseIntervalOverrideMs ?: poseDecimationMs
            if (!allowPose) {
                lastBodyOverlay = null
                lastBlockingZone = null
                lastBlockingScore = null
                lastPacifyingGesture = null
                lastPacifyingScore = null
                lastLowerBodyVisible = false
                prevWrists = null to null
                poseBackend = "Dijeda hemat panas"
            }
            val shouldRunPose = allowPose &&
                config.body &&
                (effectivePoseIntervalMs <= 0L || lastPoseMs < 0L || timestampMs - lastPoseMs >= effectivePoseIntervalMs)
            if (shouldRunPose) {
                lastPoseMs = timestampMs
                poseRan = true
                val moveNet = selectMoveNetAnalyzer(preferPowerSavePose)
                if (moveNet != null) {
                    poseBackend = moveNet.variant.label
                    val poseRes = moveNet.analyze(
                        bitmap = bitmap,
                        rotationDegrees = rotation,
                        prevWrists = prevWrists,
                        faceAnchors = faceAnchors,
                        faceNoseX = nose.x(),
                        faceNoseY = nose.y(),
                        headPitchDeg = headPose?.pitch,
                        uprightWidth = uprightW,
                        uprightHeight = uprightH
                    )
                    prevWrists = poseRes.nextWrists
                    handsVisible = poseRes.handsVisible
                    torsoVisible = poseRes.torsoVisible
                    lastLowerBodyVisible = poseRes.lowerBodyVisible
                    lastBlockingZone = poseRes.blockingZone
                    lastBlockingScore = poseRes.blockingScore
                    lastPacifyingGesture = poseRes.pacifyingGesture
                    lastPacifyingScore = poseRes.pacifyingScore
                    lastBodyOverlay = poseRes.bodyOverlay
                    values += poseRes.values
                } else {
                    poseBackend = "MediaPipe Pose Lite"
                    val mpPose = getOrCreateFallbackPose()
                    val poses = mpPose.detectForVideo(image, transform, timestampMs).landmarks()
                    if (poses.size > 1 && trackedRoi == null) {
                        resetTransientState()
                        return VisualMeasurements(VisualQuality.MULTIPLE_TARGETS, faceRan = config.face, poseRan = true)
                    }
                    val landmarks = if (poses.size <= 1) {
                        poses.singleOrNull().orEmpty()
                    } else {
                        poses.minByOrNull { pts ->
                            val pNose = pts.getOrNull(0)
                            if (pNose != null) hypot(pNose.x() - nose.x(), pNose.y() - nose.y()) else Float.MAX_VALUE
                        }.orEmpty()
                    }
                    val leftShoulder = landmarks.point(11)
                    val rightShoulder = landmarks.point(12)
                    val leftElbow = landmarks.point(13)
                    val rightElbow = landmarks.point(14)
                    val leftWrist = landmarks.point(15)
                    val rightWrist = landmarks.point(16)
                    val leftHip = landmarks.point(23)
                    val rightHip = landmarks.point(24)
                    val leftKnee = landmarks.point(25)
                    val rightKnee = landmarks.point(26)
                    val leftAnkle = landmarks.point(27)
                    val rightAnkle = landmarks.point(28)
                    val body = VisualFeatureExtractor.extractBodyFeatures(
                        nose = landmarks.point(0),
                        leftShoulder = leftShoulder,
                        rightShoulder = rightShoulder,
                        leftHip = leftHip,
                        rightHip = rightHip,
                        leftWrist = leftWrist,
                        rightWrist = rightWrist,
                        prevWrists = prevWrists,
                        faceNoseX = nose.x(),
                        faceNoseY = nose.y(),
                        width = uprightW,
                        height = uprightH,
                        leftKnee = leftKnee,
                        rightKnee = rightKnee,
                        leftAnkle = leftAnkle,
                        rightAnkle = rightAnkle
                    )
                    prevWrists = body.nextWrists
                    handsVisible = body.handsVisible
                    torsoVisible = body.torsoVisible
                    lastLowerBodyVisible = body.lowerBodyVisible
                    values += body.values

                    val poseAnchors = PoseAnchorSet(
                        nose = landmarks.point(0),
                        leftShoulder = leftShoulder,
                        rightShoulder = rightShoulder,
                        leftElbow = leftElbow,
                        rightElbow = rightElbow,
                        leftWrist = leftWrist,
                        rightWrist = rightWrist,
                        leftHip = leftHip,
                        rightHip = rightHip,
                        leftKnee = leftKnee,
                        rightKnee = rightKnee,
                        leftAnkle = leftAnkle,
                        rightAnkle = rightAnkle,
                        headPitchDeg = headPose?.pitch,
                        bodyYawDeg = body.values[VisualFeature.BODY_ORIENTATION],
                        width = uprightW,
                        height = uprightH
                    )
                    val blocking = ForensicBehaviorClassifier.classifyBlocking(poseAnchors, faceAnchors)
                    val pacifying = ForensicBehaviorClassifier.classifyPacifying(poseAnchors, faceAnchors, body.maxWristSpeedNorm)
                    lastBlockingZone = blocking?.zone
                    lastBlockingScore = blocking?.score
                    lastPacifyingGesture = pacifying?.gesture
                    lastPacifyingScore = pacifying?.score
                    if (blocking != null) values[VisualFeature.BLOCKING_BEHAVIOR] = blocking.score
                    if (pacifying != null) values[VisualFeature.PACIFYING_GESTURE] = pacifying.score

                    lastBodyOverlay = VisualOverlaySnapshot(
                        leftShoulder = leftShoulder?.toVisualPoint(),
                        rightShoulder = rightShoulder?.toVisualPoint(),
                        leftElbow = leftElbow?.toVisualPoint(),
                        rightElbow = rightElbow?.toVisualPoint(),
                        leftWrist = leftWrist?.toVisualPoint(),
                        rightWrist = rightWrist?.toVisualPoint(),
                        leftHip = leftHip?.toVisualPoint(),
                        rightHip = rightHip?.toVisualPoint(),
                        leftKnee = leftKnee?.toVisualPoint(),
                        rightKnee = rightKnee?.toVisualPoint()
                    )
                }
            }

            val faceUpdated = config.face &&
                values.keys.any {
                    it.modality == com.stressdetector.mobile.visual.domain.VisualModality.FACE
                }
            val poseUpdated = poseRan &&
                values.keys.any {
                    it.modality == com.stressdetector.mobile.visual.domain.VisualModality.BODY
                }
            val expectedAny = faceUpdated || (!shouldRunPose && !config.face) || poseUpdated
            val finalQuality = if (values.isNotEmpty() || expectedAny) VisualQuality.VALID else VisualQuality.OBSCURED
            val bodyOverlay = if (config.body && allowPose) lastBodyOverlay else null
            val overlay = if (finalQuality == VisualQuality.VALID) {
                VisualOverlaySnapshot(
                    nose = faceAnchors.nose,
                    leftEye = leftEye,
                    rightEye = rightEye,
                    mouthLeft = mouthLeft,
                    mouthRight = mouthRight,
                    leftShoulder = bodyOverlay?.leftShoulder,
                    rightShoulder = bodyOverlay?.rightShoulder,
                    leftWrist = bodyOverlay?.leftWrist,
                    rightWrist = bodyOverlay?.rightWrist,
                    imageWidth = uprightW,
                    imageHeight = uprightH,
                    glabella = faceAnchors.glabella,
                    leftBrow = faceAnchors.leftBrow,
                    rightBrow = faceAnchors.rightBrow,
                    chin = faceAnchors.chin,
                    leftElbow = bodyOverlay?.leftElbow,
                    rightElbow = bodyOverlay?.rightElbow,
                    leftHip = bodyOverlay?.leftHip,
                    rightHip = bodyOverlay?.rightHip,
                    leftKnee = bodyOverlay?.leftKnee,
                    rightKnee = bodyOverlay?.rightKnee,
                    faceBox = faceBox
                )
            } else {
                null
            }
            return VisualMeasurements(
                quality = finalQuality,
                values = values,
                asymmetries = asymmetries,
                faceRan = config.face,
                poseRan = poseRan,
                headPose = headPose,
                blinkScore = blinkScore,
                handsVisible = handsVisible,
                torsoVisible = torsoVisible,
                overlay = overlay,
                peakAnchorVelocityPerSec = peakVelocity,
                blockingZone = lastBlockingZone,
                blockingScore = lastBlockingScore,
                pacifyingGesture = lastPacifyingGesture,
                pacifyingScore = lastPacifyingScore,
                lowerBodyVisible = lastLowerBodyVisible,
                liveAuIntensities = if (finalQuality == VisualQuality.VALID) liveAuIntensities else emptyMap(),
                liveAuPresences = if (finalQuality == VisualQuality.VALID) liveAuPresences else emptyMap(),
                auBackendLabel = activeAuBackendLabel,
                poseBackendLabel = poseBackend,
                engineNotice = startupNotice
            )
        } finally {
            image.close()
        }
    }

    private fun selectMoveNetAnalyzer(preferPowerSavePose: Boolean): MoveNetLiteRtAnalyzer? {
        if (config.engineProfile == VisualEngineProfile.MEDIAPIPE_LIGHTWEIGHT) return null
        val wantThunder = config.engineProfile == VisualEngineProfile.LIBREFACE_2_THUNDER && !preferPowerSavePose
        if (wantThunder) {
            moveNetThunder?.let { return it }
            runCatching { MoveNetLiteRtAnalyzer(context, MoveNetVariant.THUNDER_FP16) }
                .onSuccess { moveNetThunder = it; return it }
        }
        moveNetLightning?.let { return it }
        return runCatching { MoveNetLiteRtAnalyzer(context, MoveNetVariant.LIGHTNING_INT8) }
            .onSuccess { moveNetLightning = it }
            .getOrNull()
    }

    private fun getOrCreateFallbackPose(): PoseLandmarker =
        fallbackPose ?: PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(options(context, "pose_landmarker_lite.task", VisualPolicy.POSE_SHA256, delegate))
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(2)
                .setMinPoseDetectionConfidence(0.4f)
                .setMinPosePresenceConfidence(0.4f)
                .setMinTrackingConfidence(0.4f)
                .build()
        ).also { fallbackPose = it }

    private fun resetTransientState() {
        prevWrists = null to null
        lastBodyOverlay = null
        prevFaceAnchors = null
        prevFaceTimestampMs = -1L
        lastBlockingZone = null
        lastBlockingScore = null
        lastPacifyingGesture = null
        lastPacifyingScore = null
        lastLowerBodyVisible = false
    }

    private fun computeFaceBox(points: List<NormalizedLandmark>): VisualRect? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        points.forEach { pt ->
            if (pt.inFrame()) {
                if (pt.x() < minX) minX = pt.x()
                if (pt.y() < minY) minY = pt.y()
                if (pt.x() > maxX) maxX = pt.x()
                if (pt.y() > maxY) maxY = pt.y()
            }
        }
        if (!minX.isFinite() || maxX <= minX || maxY <= minY) return null
        return VisualRect(minX, minY, maxX, maxY)
    }

    override fun close() {
        resetTransientState()
        megcSpotter.reset()
        try {
            fallbackPose?.close()
            moveNetLightning?.close()
            moveNetThunder?.close()
            libreFace?.close()
            openFace3?.close()
        } finally {
            if (!alignScratchBitmap.isRecycled) alignScratchBitmap.recycle()
            face.close()
        }
    }

    private fun List<NormalizedLandmark>.point(index: Int): BodyPoint? = getOrNull(index)?.let {
        BodyPoint(it.x(), it.y(), it.visible(), it.z())
    }

    private fun List<NormalizedLandmark>.facePoint(index: Int): VisualPoint? =
        getOrNull(index)?.takeIf { it.inFrame() }?.let { VisualPoint(it.x(), it.y()) }

    private fun BodyPoint.toVisualPoint(): VisualPoint? = takeIf { visible }?.let { VisualPoint(it.x, it.y) }

    private fun NormalizedLandmark.inFrame() = x() in 0f..1f && y() in 0f..1f
    private fun NormalizedLandmark.visible() = inFrame() &&
        visibility().orElse(0f) >= 0.65f &&
        presence().orElse(0f) >= 0.65f

    private fun usableImage(bitmap: Bitmap): Boolean {
        var total = 0
        var edge = 0
        var count = 0
        val xStep = (bitmap.width / 20).coerceAtLeast(1)
        val yStep = (bitmap.height / 20).coerceAtLeast(1)
        for (y in yStep until bitmap.height - yStep step yStep) {
            for (x in xStep until bitmap.width - xStep step xStep) {
                val current = gray(bitmap.getPixel(x, y))
                total += current
                edge += abs(current - gray(bitmap.getPixel(x + 2, y)))
                count++
            }
        }
        return count > 0 && total / count in 30..235 && edge.toDouble() / count >= 1.5
    }

    private fun gray(argb: Int) = (((argb shr 16) and 255) + ((argb shr 8) and 255) + (argb and 255)) / 3

    companion object {
        const val DEFAULT_POSE_DECIMATION_MS = 125L

        fun options(context: Context, name: String, expected: String, delegate: Delegate): BaseOptions {
            val bytes = context.assets.open("visual/$name").use { it.readBytes() }
            val checksum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(checksum == expected) { "Visual model checksum mismatch" }
            val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() }
            return BaseOptions.builder().setDelegate(delegate).setModelAssetBuffer(buffer).build()
        }
    }
}
