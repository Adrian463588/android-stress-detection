package com.stressdetector.mobile.visual.inference

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.FloatBuffer

internal data class LibreFaceAuResult(
    val auIntensities: Map<Int, Double>,
    val auPresences: Map<Int, Double>
) {
    fun binaryActivatedAus(threshold: Double = 0.5): Set<Int> =
        auPresences.filterValues { it >= threshold }.keys
}

internal class LibreFace2OnnxAnalyzer private constructor(
    private val env: OrtEnvironment,
    private val encoder: OrtSession,
    private val intensityHead: OrtSession,
    private val presenceHead: OrtSession
) : AutoCloseable {

    constructor(context: Context) : this(
        env = OrtEnvironment.getEnvironment(),
        encoderBytes = VisualModelManifest.loadVerifiedBytes(context, MODEL_ID_ENCODER),
        intensityBytes = VisualModelManifest.loadVerifiedBytes(context, MODEL_ID_INTENSITY),
        presenceBytes = VisualModelManifest.loadVerifiedBytes(context, MODEL_ID_PRESENCE)
    )

    internal constructor(modelsDir: File, manifestFile: File) : this(
        env = OrtEnvironment.getEnvironment(),
        manifest = VisualModelManifest.loadManifest(manifestFile),
        modelsDir = modelsDir
    )

    private constructor(
        env: OrtEnvironment,
        manifest: List<VisualModelSpec>,
        modelsDir: File
    ) : this(
        env = env,
        encoderBytes = VisualModelManifest.loadVerifiedFileBytes(modelsDir, manifest, MODEL_ID_ENCODER),
        intensityBytes = VisualModelManifest.loadVerifiedFileBytes(modelsDir, manifest, MODEL_ID_INTENSITY),
        presenceBytes = VisualModelManifest.loadVerifiedFileBytes(modelsDir, manifest, MODEL_ID_PRESENCE)
    )

    private constructor(
        env: OrtEnvironment,
        encoderBytes: ByteArray,
        intensityBytes: ByteArray,
        presenceBytes: ByteArray
    ) : this(
        env = env,
        encoder = createSession(env, encoderBytes),
        intensityHead = createSession(env, intensityBytes),
        presenceHead = createSession(env, presenceBytes)
    )

    fun analyzeAlignedNchw(nchw: FloatArray): LibreFaceAuResult {
        require(nchw.size == EXPECTED_INPUT_FLOATS) {
            "Expected $EXPECTED_INPUT_FLOATS float32 elements, got ${nchw.size}"
        }
        val imageTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(nchw),
            longArrayOf(1L, 3L, FaceImageAligner.OUTPUT_SIZE.toLong(), FaceImageAligner.OUTPUT_SIZE.toLong())
        )
        return imageTensor.use { img ->
            encoder.run(mapOf(INPUT_IMAGE to img)).use { encOut ->
                val rawFeature = extractFloatVector(encOut[0].value, FEATURE_DIM)
                val featureTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(rawFeature),
                    longArrayOf(1L, FEATURE_DIM.toLong())
                )
                featureTensor.use { feat ->
                    val rawIntensity = intensityHead.run(mapOf(INPUT_FEATURE to feat)).use { res ->
                        extractFloatVector(res[0].value, INTENSITY_AUS.size)
                    }
                    val rawPresence = presenceHead.run(mapOf(INPUT_FEATURE to feat)).use { res ->
                        extractFloatVector(res[0].value, PRESENCE_AUS.size)
                    }
                    val intensityMap = linkedMapOf<Int, Double>()
                    INTENSITY_AUS.forEachIndexed { idx, au ->
                        intensityMap[au] = (rawIntensity[idx].toDouble() * INTENSITY_SCALE).coerceIn(0.0, 5.0)
                    }
                    val presenceMap = linkedMapOf<Int, Double>()
                    PRESENCE_AUS.forEachIndexed { idx, au ->
                        presenceMap[au] = rawPresence[idx].toDouble().coerceIn(0.0, 1.0)
                    }
                    LibreFaceAuResult(
                        auIntensities = intensityMap,
                        auPresences = presenceMap
                    )
                }
            }
        }
    }

    override fun close() {
        runCatching { presenceHead.close() }
        runCatching { intensityHead.close() }
        runCatching { encoder.close() }
    }

    private fun extractFloatVector(value: Any?, expectedLen: Int): FloatArray {
        val flat = when (value) {
            is FloatArray -> value
            is Array<*> -> {
                val out = FloatArray(expectedLen)
                var cursor = 0
                fun collect(node: Any?) {
                    when (node) {
                        is FloatArray -> node.forEach { if (cursor < expectedLen) out[cursor++] = it }
                        is Array<*> -> node.forEach(::collect)
                    }
                }
                collect(value)
                out
            }
            else -> throw ModelIntegrityException("Output ONNX tidak valid: ${value?.javaClass?.name}")
        }
        if (flat.size != expectedLen) {
            throw ModelIntegrityException("Dimensi output ONNX tidak cocok: ${flat.size} != $expectedLen")
        }
        return flat
    }

    companion object {
        const val MODEL_ID_ENCODER = "libreface_au_encoder_int8"
        const val MODEL_ID_INTENSITY = "libreface_au_intensity"
        const val MODEL_ID_PRESENCE = "libreface_au_presence"

        const val INPUT_IMAGE = "image"
        const val INPUT_FEATURE = "feature"
        const val FEATURE_DIM = 512
        const val INTENSITY_SCALE = 5.0
        const val EXPECTED_INPUT_FLOATS = 3 * FaceImageAligner.OUTPUT_SIZE * FaceImageAligner.OUTPUT_SIZE

        val INTENSITY_AUS = intArrayOf(1, 2, 4, 5, 6, 9, 12, 15, 17, 20, 25, 26)
        val PRESENCE_AUS = intArrayOf(1, 2, 4, 6, 7, 10, 12, 14, 15, 17, 23, 24)

        private fun createSession(env: OrtEnvironment, modelBytes: ByteArray): OrtSession {
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            return opts.use { env.createSession(modelBytes, it) }
        }
    }
}
