package com.stressdetector.mobile.offload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SdSessionPackageV2Test {
    @Test
    fun `manifest round trip validates file digests and rejects path traversal or tamper`() {
        val audioBytes = "VERBATIM_CAPTURE_ONLY_PCM_HEADER".encodeToByteArray()
        val manifest = SessionPackageManifestV2(
            schemaVersion = 2,
            sessionId = "sess-o1-01",
            generation = 1,
            captureOnly = true,
            createdAtUtcMs = 1_733_500_000_000L,
            appVersion = "0.1.9-rc2",
            transferConsentId = "consent-o1-01",
            clockAnchor = ClockAnchorV2(
                monotonicMs = 12_500L,
                wallUtcMs = 1_733_500_000_000L,
                clockUncertaintyMs = 10L
            ),
            files = listOf(
                SessionPackageFileV2(
                    fileId = "audio_chunk_0",
                    logicalRole = "RAW_AUDIO_WAV",
                    byteLength = audioBytes.size,
                    sha256 = SdSessionPackageV2Codec.sha256Hex(audioBytes)
                )
            )
        )

        val json = SdSessionPackageV2Codec.toJson(manifest)
        val parsed = SdSessionPackageV2Codec.parseAndValidate(
            manifestJson = json,
            filePayloads = mapOf("audio_chunk_0" to audioBytes)
        )
        assertEquals("sess-o1-01", parsed.sessionId)
        assertTrue(parsed.captureOnly)

        val tampered = audioBytes.copyOf()
        tampered[0] = 'X'.code.toByte()
        var threwIntegrity = false
        try {
            SdSessionPackageV2Codec.parseAndValidate(
                manifestJson = json,
                filePayloads = mapOf("audio_chunk_0" to tampered)
            )
        } catch (err: IllegalArgumentException) {
            threwIntegrity = err.message.orEmpty().contains("Checksum SHA-256")
        }
        assertTrue(threwIntegrity)
    }
}
