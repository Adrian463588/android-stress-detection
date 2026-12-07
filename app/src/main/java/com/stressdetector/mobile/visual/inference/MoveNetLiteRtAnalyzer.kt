package com.stressdetector.mobile.visual.inference

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualOverlaySnapshot
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPoint
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.Interpreter

internal enum class MoveNetVariant(val modelId: String, val inputSize: Int, val label: String) {
    LIGHTNING_INT8("movenet_lightning_int8", 192, "MoveNet Lightning INT8"),
    THUNDER_FP16("movenet_thunder_fp16", 256, "MoveNet Thunder FP16")
}

internal data class MoveNetPoseResult(
    val values: Map<VisualFeature, Double>,
    val handsVisible: Boolean,
    val torsoVisible: Boolean,
    val lowerBodyVisible: Boolean,
    val blockingZone: VisualBlockingZone?,
    val blockingScore: Double?,
    val pacifyingGesture: VisualPacifyingGesture?,
    val pacifyingScore: Double?,
    val bodyOverlay: VisualOverlaySnapshot?,
    val nextWrists: Pair<BodyPoint?, BodyPoint?>
)

internal object MoveNetKeypointParser {
    const val KEYPOINT_COUNT = 17
    const val MIN_CONFIDENCE = 0.35f

    private const val IDX_NOSE = 0
    private const val IDX_LEFT_SHOULDER = 5
    private const val IDX_RIGHT_SHOULDER = 6
    private const val IDX_LEFT_ELBOW = 7
    private const val IDX_RIGHT_ELBOW = 8
    private const val IDX_LEFT_WRIST = 9
    private const val IDX_RIGHT_WRIST = 10
    private const val IDX_LEFT_HIP = 11
    private const val IDX_RIGHT_HIP = 12
    private const val IDX_LEFT_KNEE = 13
    private const val IDX_RIGHT_KNEE = 14
    private const val IDX_LEFT_ANKLE = 15
    private const val IDX_RIGHT_ANKLE = 16

    fun extractPose(
        keypoints: Array<FloatArray>,
        prevWrists: Pair<BodyPoint?, BodyPoint?>,
        faceAnchors: FaceAnchorSet?,
        faceNoseX: Float?,
        faceNoseY: Float?,
        headPitchDeg: Double?,
        width: Int,
        height: Int
    ): MoveNetPoseResult {
        if (keypoints.size < KEYPOINT_COUNT) {
            return emptyPose(prevWrists)
        }
        fun kp(index: Int): BodyPoint? {
            val raw = keypoints.getOrNull(index) ?: return null
            if (raw.size < 3) return null
            val y = raw[0]
            val x = raw[1]
            val score = raw[2]
            if (!x.isFinite() || !y.isFinite() || !score.isFinite()) return null
            if (score < MIN_CONFIDENCE || x !in 0f..1f || y !in 0f..1f) return null
            return BodyPoint(x = x, y = y, visible = true, z = 0f)
        }

        val nose = kp(IDX_NOSE)
        val leftShoulder = kp(IDX_LEFT_SHOULDER)
        val rightShoulder = kp(IDX_RIGHT_SHOULDER)
        val leftElbow = kp(IDX_LEFT_ELBOW)
        val rightElbow = kp(IDX_RIGHT_ELBOW)
        val leftWrist = kp(IDX_LEFT_WRIST)
        val rightWrist = kp(IDX_RIGHT_WRIST)
        val leftHip = kp(IDX_LEFT_HIP)
        val rightHip = kp(IDX_RIGHT_HIP)
        val leftKnee = kp(IDX_LEFT_KNEE)
        val rightKnee = kp(IDX_RIGHT_KNEE)
        val leftAnkle = kp(IDX_LEFT_ANKLE)
        val rightAnkle = kp(IDX_RIGHT_ANKLE)

        if (leftShoulder == null && rightShoulder == null) {
            return emptyPose(null to null)
        }
        val refNoseX = faceNoseX ?: nose?.x ?: return emptyPose(null to null)
        val refNoseY = faceNoseY ?: nose?.y ?: return emptyPose(null to null)

        val body = VisualFeatureExtractor.extractBodyFeatures(
            nose = nose,
            leftShoulder = leftShoulder,
            rightShoulder = rightShoulder,
            leftHip = leftHip,
            rightHip = rightHip,
            leftWrist = leftWrist,
            rightWrist = rightWrist,
            prevWrists = prevWrists,
            faceNoseX = refNoseX,
            faceNoseY = refNoseY,
            width = width,
            height = height,
            leftKnee = leftKnee,
            rightKnee = rightKnee,
            leftAnkle = leftAnkle,
            rightAnkle = rightAnkle
        )

        val poseAnchors = PoseAnchorSet(
            nose = nose,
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
            headPitchDeg = headPitchDeg,
            bodyYawDeg = body.values[VisualFeature.BODY_ORIENTATION],
            width = width,
            height = height
        )
        val blocking = ForensicBehaviorClassifier.classifyBlocking(poseAnchors, faceAnchors)
        val pacifying = ForensicBehaviorClassifier.classifyPacifying(poseAnchors, faceAnchors, body.maxWristSpeedNorm)
        val mergedValues = linkedMapOf<VisualFeature, Double>().apply {
            putAll(body.values)
            if (blocking != null) put(VisualFeature.BLOCKING_BEHAVIOR, blocking.score)
            if (pacifying != null) put(VisualFeature.PACIFYING_GESTURE, pacifying.score)
        }

        val overlay = VisualOverlaySnapshot(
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
        return MoveNetPoseResult(
            values = mergedValues,
            handsVisible = body.handsVisible,
            torsoVisible = body.torsoVisible,
            lowerBodyVisible = body.lowerBodyVisible,
            blockingZone = blocking?.zone,
            blockingScore = blocking?.score,
            pacifyingGesture = pacifying?.gesture,
            pacifyingScore = pacifying?.score,
            bodyOverlay = overlay,
            nextWrists = body.nextWrists
        )
    }

    private fun BodyPoint.toVisualPoint(): VisualPoint? = takeIf { visible }?.let { VisualPoint(x, y) }

    private fun emptyPose(nextWrists: Pair<BodyPoint?, BodyPoint?>) = MoveNetPoseResult(
        values = emptyMap(),
        handsVisible = false,
        torsoVisible = false,
        lowerBodyVisible = false,
        blockingZone = null,
        blockingScore = null,
        pacifyingGesture = null,
        pacifyingScore = null,
        bodyOverlay = null,
        nextWrists = nextWrists
    )
}

internal class MoveNetLiteRtAnalyzer(
    context: Context,
    val variant: MoveNetVariant = MoveNetVariant.LIGHTNING_INT8
) : AutoCloseable {
    private val interpreter: Interpreter
    private val inputBuffer: ByteBuffer
    private val pixelScratch: IntArray
    private val outputBuffer = Array(1) { Array(1) { Array(MoveNetKeypointParser.KEYPOINT_COUNT) { FloatArray(3) } } }

    init {
        val modelBytes = VisualModelManifest.loadVerifiedBytes(context, variant.modelId)
        val directModel = ByteBuffer.allocateDirect(modelBytes.size).order(ByteOrder.nativeOrder())
        directModel.put(modelBytes)
        directModel.rewind()
        val options = Interpreter.Options().apply {
            setNumThreads(2)
            setUseXNNPACK(true)
        }
        interpreter = Interpreter(directModel, options)
        val size = variant.inputSize
        inputBuffer = ByteBuffer.allocateDirect(size * size * 3).order(ByteOrder.nativeOrder())
        pixelScratch = IntArray(size * size)
    }

    fun analyze(
        bitmap: Bitmap,
        rotationDegrees: Int,
        prevWrists: Pair<BodyPoint?, BodyPoint?>,
        faceAnchors: FaceAnchorSet?,
        faceNoseX: Float?,
        faceNoseY: Float?,
        headPitchDeg: Double?,
        uprightWidth: Int,
        uprightHeight: Int
    ): MoveNetPoseResult {
        val upright = if (rotationDegrees % 360 != 0) {
            val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        } else {
            bitmap
        }
        val size = variant.inputSize
        val scaled = if (upright.width == size && upright.height == size) {
            upright
        } else {
            Bitmap.createScaledBitmap(upright, size, size, true)
        }
        try {
            scaled.getPixels(pixelScratch, 0, size, 0, 0, size, size)
            inputBuffer.rewind()
            for (pixel in pixelScratch) {
                inputBuffer.put(((pixel shr 16) and 0xFF).toByte())
                inputBuffer.put(((pixel shr 8) and 0xFF).toByte())
                inputBuffer.put((pixel and 0xFF).toByte())
            }
            inputBuffer.rewind()
            interpreter.run(inputBuffer, outputBuffer)
            return MoveNetKeypointParser.extractPose(
                keypoints = outputBuffer[0][0],
                prevWrists = prevWrists,
                faceAnchors = faceAnchors,
                faceNoseX = faceNoseX,
                faceNoseY = faceNoseY,
                headPitchDeg = headPitchDeg,
                width = uprightWidth,
                height = uprightHeight
            )
        } finally {
            if (scaled !== upright && !scaled.isRecycled) scaled.recycle()
            if (upright !== bitmap && !upright.isRecycled) upright.recycle()
        }
    }

    override fun close() {
        runCatching { interpreter.close() }
    }
}
