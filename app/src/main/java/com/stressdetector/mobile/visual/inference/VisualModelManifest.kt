package com.stressdetector.mobile.visual.inference

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.security.MessageDigest

class ModelIntegrityException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

enum class VisualModelAvailability {
    BUNDLED_VERIFIED,
    EXTERNAL_WEIGHT_REQUIRED
}

data class VisualModelSpec(
    val modelId: String = "",
    val assetPath: String = "",
    val sourceRepo: String = "",
    val version: String = "",
    val sha256: String = "",
    val bytes: Long = 0L,
    val inputTensorShape: String = "",
    val licenseId: String = "",
    val nonCommercialResearchOnly: Boolean = false,
    val minDeviceTier: String = "STANDARD",
    val availability: String = VisualModelAvailability.EXTERNAL_WEIGHT_REQUIRED.name
)

internal data class VisualModelManifestPayload(
    @SerializedName("schemaVersion") val schemaVersion: Int = 1,
    val models: List<VisualModelSpec> = emptyList()
)

object VisualModelManifest {
    const val MANIFEST_ASSET_PATH = "models/model_manifest.json"
    private val gson = Gson()

    fun parse(jsonText: String): List<VisualModelSpec> =
        runCatching { gson.fromJson(jsonText, VisualModelManifestPayload::class.java)?.models.orEmpty() }
            .getOrElse { failure -> throw ModelIntegrityException("Manifest model visual rusak", failure) }

    fun loadManifest(context: Context): List<VisualModelSpec> = try {
        val text = context.assets.open(MANIFEST_ASSET_PATH).bufferedReader().use { it.readText() }
        parse(text)
    } catch (failure: ModelIntegrityException) {
        throw failure
    } catch (failure: Exception) {
        throw ModelIntegrityException("Manifest $MANIFEST_ASSET_PATH tidak ditemukan", failure)
    }

    fun loadManifest(manifestFile: File): List<VisualModelSpec> {
        if (!manifestFile.isFile) {
            throw ModelIntegrityException("File manifest tidak ditemukan: ${manifestFile.name}")
        }
        return parse(manifestFile.readText(Charsets.UTF_8))
    }

    fun requireSpec(manifest: List<VisualModelSpec>, modelId: String): VisualModelSpec =
        manifest.firstOrNull { it.modelId == modelId }
            ?: throw ModelIntegrityException("Model $modelId tidak terdaftar di $MANIFEST_ASSET_PATH")

    fun loadVerifiedBytes(context: Context, modelId: String): ByteArray {
        val spec = requireSpec(loadManifest(context), modelId)
        if (spec.availability != VisualModelAvailability.BUNDLED_VERIFIED.name) {
            throw ModelIntegrityException("Bobot eksternal diperlukan untuk $modelId (${spec.licenseId})")
        }
        val bytes = try {
            context.assets.open(spec.assetPath).use { it.readBytes() }
        } catch (failure: Exception) {
            throw ModelIntegrityException("Aset model ${spec.assetPath} tidak tersedia", failure)
        }
        verifyBytes(bytes, spec)
        return bytes
    }

    fun loadVerifiedFileBytes(modelsDir: File, manifest: List<VisualModelSpec>, modelId: String): ByteArray {
        val spec = requireSpec(manifest, modelId)
        if (spec.availability != VisualModelAvailability.BUNDLED_VERIFIED.name) {
            throw ModelIntegrityException("Bobot eksternal diperlukan untuk $modelId (${spec.licenseId})")
        }
        val file = File(modelsDir, File(spec.assetPath).name)
        if (!file.isFile) {
            throw ModelIntegrityException("File model ${file.name} tidak ditemukan")
        }
        val bytes = file.readBytes()
        verifyBytes(bytes, spec)
        return bytes
    }

    fun verifyBytes(bytes: ByteArray, spec: VisualModelSpec) {
        if (spec.bytes <= 0L || spec.sha256.isBlank()) {
            throw ModelIntegrityException("Metadata integritas ${spec.modelId} tidak valid")
        }
        if (bytes.size.toLong() != spec.bytes) {
            throw ModelIntegrityException(
                "Ukuran ${spec.modelId} tidak cocok: ${bytes.size} != ${spec.bytes}"
            )
        }
        val digest = sha256Hex(bytes)
        if (!digest.equals(spec.sha256, ignoreCase = true)) {
            throw ModelIntegrityException(
                "SHA-256 ${spec.modelId} tidak cocok: $digest != ${spec.sha256}"
            )
        }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
