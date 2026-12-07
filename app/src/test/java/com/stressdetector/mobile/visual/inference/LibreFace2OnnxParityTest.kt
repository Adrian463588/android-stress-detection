package com.stressdetector.mobile.visual.inference

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.util.Base64
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

private data class ParityReferencePayload(
    val sourceFixture: String,
    val cropSha256: String,
    val rgb224Base64: String,
    @SerializedName("fp32Intensities") val fp32Intensities: Map<String, Double>,
    @SerializedName("fp32Presences") val fp32Presences: Map<String, Double>
)

class LibreFace2OnnxParityTest {
    @Test
    fun int8OnnxMatchesFp32ReferenceWithinMaeBudget() {
        val modelsDir = resolveModelsDir()
        val manifestFile = File(modelsDir, "model_manifest.json")
        val manifest = VisualModelManifest.loadManifest(manifestFile)
        val encoderSpec = VisualModelManifest.requireSpec(manifest, LibreFace2OnnxAnalyzer.MODEL_ID_ENCODER)
        assumeTrue(
            "LibreFace 2.0 INT8 encoder requires Python onnxruntime quantization",
            encoderSpec.availability == VisualModelAvailability.BUNDLED_VERIFIED.name
        )
        val payloadJson = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("visual/libreface2_reference_parity.json")
        ).bufferedReader().use { it.readText() }
        val payload = Gson().fromJson(payloadJson, ParityReferencePayload::class.java)
        val rgbBytes = Base64.getDecoder().decode(payload.rgb224Base64)
        val nchw = normalizeRgbBytesToNchw(rgbBytes)

        val result = LibreFace2OnnxAnalyzer(modelsDir, manifestFile).use { analyzer ->
            analyzer.analyzeAlignedNchw(nchw)
        }

        val intensityErrors = payload.fp32Intensities.map { (auKey, expected) ->
            val au = auKey.toInt()
            val actual = requireNotNull(result.auIntensities[au]) { "Missing AU$au intensity" }
            abs(actual - expected)
        }
        val intensityMae = intensityErrors.average()
        assertTrue("AU intensity MAE $intensityMae must stay <= 0.25", intensityMae <= 0.25)

        val binaryMatches = payload.fp32Presences.count { (auKey, expectedProb) ->
            val au = auKey.toInt()
            val actualProb = requireNotNull(result.auPresences[au]) { "Missing AU$au presence" }
            (actualProb >= 0.5) == (expectedProb >= 0.5)
        }
        val agreementRatio = binaryMatches.toDouble() / payload.fp32Presences.size.toDouble()
        assertTrue("Binary AU agreement $agreementRatio must be >= 0.90", agreementRatio >= 0.90)
    }

    @Test
    fun unbundledOrCorruptedModelsFailFastWithModelIntegrityException() {
        val modelsDir = resolveModelsDir()
        val manifestFile = File(modelsDir, "model_manifest.json")
        val manifest = VisualModelManifest.loadManifest(manifestFile)

        // OpenFace 3.0 & Py-Feat external weights must throw ModelIntegrityException instead of returning fake numbers.
        val ofFailure = runCatching { OpenFace3OnnxAnalyzer(modelsDir, manifestFile) }.exceptionOrNull()
        assertTrue(ofFailure is ModelIntegrityException)

        val pfFailure = runCatching {
            VisualModelManifest.loadVerifiedFileBytes(modelsDir, manifest, OpenFace3OnnxAnalyzer.PYFEAT_MODEL_ID)
        }.exceptionOrNull()
        assertTrue(pfFailure is ModelIntegrityException)

        // Tampered checksum fails fast.
        val intensitySpec = VisualModelManifest.requireSpec(manifest, LibreFace2OnnxAnalyzer.MODEL_ID_INTENSITY)
        val corrupted = ByteArray(intensitySpec.bytes.toInt()) { 0x5A }
        val tamperFailure = runCatching {
            VisualModelManifest.verifyBytes(corrupted, intensitySpec)
        }.exceptionOrNull()
        assertTrue(tamperFailure is ModelIntegrityException)
        assertEquals(10, manifest.size)
    }

    private fun normalizeRgbBytesToNchw(rgb: ByteArray): FloatArray {
        val plane = 224 * 224
        require(rgb.size == plane * 3)
        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        val out = FloatArray(plane * 3)
        for (i in 0 until plane) {
            val base = i * 3
            val r = (rgb[base].toInt() and 0xFF) / 255.0f
            val g = (rgb[base + 1].toInt() and 0xFF) / 255.0f
            val b = (rgb[base + 2].toInt() and 0xFF) / 255.0f
            out[i] = (r - mean[0]) / std[0]
            out[plane + i] = (g - mean[1]) / std[1]
            out[2 * plane + i] = (b - mean[2]) / std[2]
        }
        return out
    }

    private fun resolveModelsDir(): File {
        val candidates = listOf(
            File("build/generated/visualAssets/models"),
            File("app/build/generated/visualAssets/models"),
            File("android/app/build/generated/visualAssets/models")
        )
        return candidates.firstOrNull { File(it, "model_manifest.json").isFile }
            ?: error("Missing generated visualAssets/models directory; run :app:prepareVisualModels")
    }
}
