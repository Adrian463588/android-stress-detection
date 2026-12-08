package com.stressdetector.mobile.offload

import com.google.gson.Gson
import java.security.MessageDigest

data class ClockAnchorV2(
    val monotonicMs: Long,
    val wallUtcMs: Long,
    val clockUncertaintyMs: Long
)

data class SessionPackageFileV2(
    val fileId: String,
    val logicalRole: String,
    val byteLength: Int,
    val sha256: String
)

data class SessionPackageManifestV2(
    val schemaVersion: Int = 2,
    val sessionId: String,
    val generation: Int,
    val captureOnly: Boolean,
    val createdAtUtcMs: Long,
    val appVersion: String,
    val transferConsentId: String,
    val clockAnchor: ClockAnchorV2,
    val files: List<SessionPackageFileV2>
)

data class AnalysisRevisionV1(
    val revisionId: String,
    val sessionId: String,
    val sourceGeneration: Int,
    val origin: String,
    val displayLabelId: String,
    val engineVersion: String,
    val policyHash: String,
    val payloadSha256: String,
    val createdAtUtcMs: Long
)

object SdSessionPackageV2Codec {
    private val gson = Gson()
    private val safeIdRegex = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val sha256HexRegex = Regex("^[0-9a-fA-F]{64}$")

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isSafeId(id: String): Boolean = safeIdRegex.matches(id)

    fun toJson(manifest: SessionPackageManifestV2): String = gson.toJson(manifest)

    fun parseAndValidate(
        manifestJson: String,
        filePayloads: Map<String, ByteArray>? = null
    ): SessionPackageManifestV2 {
        val manifest = gson.fromJson(manifestJson, SessionPackageManifestV2::class.java)
            ?: throw IllegalArgumentException("Manifest kosong")
        require(manifest.schemaVersion == 2) {
            "Versi skema paket tidak didukung: ${manifest.schemaVersion}"
        }
        require(isSafeId(manifest.sessionId)) { "sessionId tidak valid" }
        require(isSafeId(manifest.transferConsentId)) { "transferConsentId tidak valid" }
        require(manifest.generation >= 1) { "generation harus >= 1" }
        require(manifest.files.isNotEmpty()) { "Daftar berkas paket kosong" }

        for (file in manifest.files) {
            require(isSafeId(file.fileId)) { "fileId tidak boleh berisi path: ${file.fileId}" }
            require(file.byteLength > 0) { "Ukuran berkas harus > 0" }
            require(sha256HexRegex.matches(file.sha256)) { "Digest SHA-256 tidak valid" }
            if (filePayloads != null) {
                val payload = filePayloads[file.fileId]
                    ?: throw IllegalArgumentException("Berkas hilang: ${file.fileId}")
                require(payload.size == file.byteLength) {
                    "Ukuran berkas tidak cocok untuk ${file.fileId}"
                }
                val actualSha = sha256Hex(payload)
                require(actualSha.equals(file.sha256, ignoreCase = true)) {
                    "Checksum SHA-256 tidak cocok untuk ${file.fileId}"
                }
            }
        }
        return manifest
    }
}
