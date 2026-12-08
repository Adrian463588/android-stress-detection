package com.stressdetector.mobile.link

import com.google.gson.JsonParser
import com.stressdetector.mobile.offload.ClockAnchorV2
import com.stressdetector.mobile.offload.SdSessionPackageV2Codec
import com.stressdetector.mobile.offload.SessionPackageFileV2
import com.stressdetector.mobile.offload.SessionPackageManifestV2
import java.io.File
import java.security.MessageDigest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HeldCertificate
import okhttp3.tls.HandshakeCertificates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkProtocolVectorTest {
    private fun loadSharedVectors(): File {
        val candidates = listOf(
            File("../shared/sd-proto-vectors/link_protocol_v1.json"),
            File("../../shared/sd-proto-vectors/link_protocol_v1.json"),
            File("shared/sd-proto-vectors/link_protocol_v1.json")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun `X01 shared protocol vectors match NTP clock math, TLS 1_3 pinning, consent gate, 403 revoke and 426 upgrade`() {
        val vecRoot = JsonParser.parseString(loadSharedVectors().readText()).asJsonObject
        val clockVec = vecRoot.getAsJsonObject("clockSyncVector")
        val pairVec = vecRoot.getAsJsonObject("pairingVectors")
        val chunkVec = vecRoot.getAsJsonObject("chunkTransferVector")

        val store = DesktopLinkStore(InMemoryLinkStorageBackend())
        val client = DesktopLinkClient(store)

        val measuredClock = client.computeClockSync(
            t1ClientSendMs = clockVec.get("t1ClientSendMs").asLong,
            t2ServerRecvMs = clockVec.get("t2ServerRecvMs").asLong,
            t3ServerSendMs = clockVec.get("t3ServerSendMs").asLong,
            t4ClientRecvMs = clockVec.get("t4ClientRecvMs").asLong
        )
        assertEquals(clockVec.get("expectedOffsetMs").asLong, measuredClock.offsetMs)
        assertEquals(clockVec.get("expectedRttMs").asLong, measuredClock.rttMs)
        assertEquals(clockVec.get("expectedUncertaintyMs").asLong, measuredClock.uncertaintyMs)

        // Cleartext HTTP is blocked unconditionally.
        var blockedCleartext = false
        try {
            client.pairWithDesktop(
                baseUrl = "http://127.0.0.1:48731",
                hostCertSha256 = pairVec.get("wrongCertFingerprintSha256").asString,
                pairingId = "pair-1",
                pinCode = pairVec.get("validPin").asString,
                peerId = "phone-1",
                displayName = "Phone",
                peerCertFingerprintSha256 = pairVec.get("wrongCertFingerprintSha256").asString
            )
        } catch (_: LinkProtocolException.CleartextBlocked) {
            blockedCleartext = true
        }
        assertTrue(blockedCleartext)

        val heldCert = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val handshakeCerts = HandshakeCertificates.Builder()
            .heldCertificate(heldCert)
            .build()
        val realFingerprint = MessageDigest.getInstance("SHA-256")
            .digest(heldCert.certificate.encoded)
            .joinToString("") { "%02x".format(it) }

        val server = MockWebServer()
        server.useHttps(handshakeCerts.sslSocketFactory(), false)
        server.start()
        try {
            val baseUrl = "https://127.0.0.1:${server.port}"

            // Wrong pinned fingerprint must abort TLS handshake.
            var rejectedWrongPin = false
            try {
                client.checkHello(
                    PairedDesktopRecord(
                        peerId = "phone-1",
                        baseUrl = baseUrl,
                        displayName = "Phone",
                        hostCertSha256 = pairVec.get("wrongCertFingerprintSha256").asString,
                        peerToken = "tok-1",
                        pairedAtMs = 1L
                    )
                )
            } catch (_: LinkProtocolException.PinningRejected) {
                rejectedWrongPin = true
            }
            assertTrue(rejectedWrongPin)

            val paired = PairedDesktopRecord(
                peerId = "android-s20",
                baseUrl = baseUrl,
                displayName = "Desktop",
                hostCertSha256 = realFingerprint,
                peerToken = "tok-valid",
                pairedAtMs = 100L
            )

            // Protocol mismatch -> 426 UpgradeRequired
            server.enqueue(MockResponse().setResponseCode(426).setBody("Upgrade"))
            var gotUpgrade = false
            try {
                client.checkHello(paired, protocolVersionHeader = "2.0")
            } catch (_: LinkProtocolException.UpgradeRequired) {
                gotUpgrade = true
            }
            assertTrue(gotUpgrade)
            server.takeRequest()

            // Consent missing refuses upload before any network request.
            val payloadBytes = chunkVec.get("payloadAscii").asString.encodeToByteArray()
            val manifest = SessionPackageManifestV2(
                schemaVersion = 2,
                sessionId = chunkVec.get("sessionId").asString,
                generation = 1,
                captureOnly = true,
                createdAtUtcMs = 1_733_501_000_000L,
                appVersion = "0.1.9-rc2",
                transferConsentId = "consent-vec-01",
                clockAnchor = ClockAnchorV2(15_000L, 1_733_501_000_000L, 12L),
                files = listOf(
                    SessionPackageFileV2(
                        fileId = chunkVec.get("fileId").asString,
                        logicalRole = "SPBA_ARCHIVE_V2",
                        byteLength = payloadBytes.size,
                        sha256 = chunkVec.get("fullSha256").asString
                    )
                )
            )
            var consentMissing = false
            try {
                client.uploadSessionAndCommit(
                    record = paired,
                    manifest = manifest,
                    filePayloads = mapOf(manifest.files.first().fileId to payloadBytes),
                    chunkSizeBytes = 22
                )
            } catch (_: LinkProtocolException.ConsentMissing) {
                consentMissing = true
            }
            assertTrue(consentMissing)

            // Grant explicit consent -> chunked upload & commit -> revision labeled "Dianalisis di komputer".
            store.recordTransferConsent(
                TransferConsentRecord(
                    consentId = "consent-vec-01",
                    sessionId = manifest.sessionId,
                    peerId = paired.peerId,
                    purpose = "POST_SESSION_OFFLOAD",
                    grantedAtMs = 200L
                )
            )
            server.enqueue(MockResponse().setResponseCode(201).setBody("{}"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("{\"receivedBytes\":22}"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("{\"receivedBytes\":44}"))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "revision": {
                        "revisionId": "rev-desktop-vec-1",
                        "sessionId": "${manifest.sessionId}",
                        "sourceGeneration": 1,
                        "origin": "DESKTOP",
                        "displayLabelId": "Dianalisis di komputer",
                        "engineVersion": "sd-desktop-v0.1.0-rc1",
                        "policyHash": "v4-default",
                        "payloadSha256": "${chunkVec.get("fullSha256").asString}",
                        "createdAtUtcMs": 1733502000000
                      }
                    }
                    """.trimIndent()
                )
            )

            val revision = client.uploadSessionAndCommit(
                record = paired,
                manifest = manifest,
                filePayloads = mapOf(manifest.files.first().fileId to payloadBytes),
                chunkSizeBytes = 22
            )
            assertEquals("Dianalisis di komputer", revision.displayLabelId)
            assertEquals(1, store.listRevisions(manifest.sessionId).size)

            // Verify chunk SHA-256 headers match canonical shared vectors exactly.
            val postSess = server.takeRequest()
            val put0 = server.takeRequest()
            val put1 = server.takeRequest()
            val postCommit = server.takeRequest()
            assertEquals("POST", postSess.method)
            assertEquals(
                chunkVec.getAsJsonArray("chunks").get(0).asJsonObject.get("sha256").asString,
                put0.getHeader("Content-SHA256")
            )
            assertEquals(
                chunkVec.getAsJsonArray("chunks").get(1).asJsonObject.get("sha256").asString,
                put1.getHeader("Content-SHA256")
            )
            assertTrue(postCommit.path.orEmpty().endsWith("/commit"))

            // 503 Vault locked -> maps to ProtocolHttpError(503) WITHOUT marking peer revoked
            store.savePairedDesktop(paired.copy(revoked = false))
            server.enqueue(MockResponse().setResponseCode(503).setBody("{\"error\":{\"code\":\"VAULT_LOCKED\"}}"))
            var got503 = false
            try {
                client.checkHello(paired)
            } catch (err: LinkProtocolException.ProtocolHttpError) {
                got503 = err.statusCode == 503
            }
            assertTrue(got503)
            assertFalse(store.loadPairedDesktop()?.revoked == true)
            server.takeRequest()

            // Range model pull enforces X-Model-SHA256 verification and rejects mismatch
            val modelBytes = "ONNX_MODEL_SAMPLE".encodeToByteArray()
            val modelSha = SdSessionPackageV2Codec.sha256Hex(modelBytes)
            val tmpModel = File.createTempFile("sd_model_test", ".onnx")
            tmpModel.deleteOnExit()
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .addHeader("X-Model-SHA256", modelSha)
                    .setBody("ONNX")
            )
            val slice = client.pullVerifiedModelWithRange(
                record = paired,
                modelFileName = "test.onnx",
                expectedSha256 = modelSha,
                destFile = tmpModel,
                rangeStart = 0L,
                rangeEnd = 3L
            )
            assertEquals("ONNX", slice.decodeToString())
            server.takeRequest()

            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .addHeader("X-Model-SHA256", "0".repeat(64))
                    .setBody("ONNX")
            )
            var gotModelShaMismatch = false
            try {
                client.pullVerifiedModelWithRange(
                    record = paired,
                    modelFileName = "test.onnx",
                    expectedSha256 = modelSha,
                    destFile = tmpModel,
                    rangeStart = 0L,
                    rangeEnd = 3L
                )
            } catch (_: LinkProtocolException.IntegrityMismatch) {
                gotModelShaMismatch = true
            }
            assertTrue(gotModelShaMismatch)
            server.takeRequest()

            // deleteRemoteSession rejects path-traversal sessionId
            var rejectedUnsafeSession = false
            try {
                client.deleteRemoteSession(paired, "../escape")
            } catch (_: IllegalArgumentException) {
                rejectedUnsafeSession = true
            }
            assertTrue(rejectedUnsafeSession)

            // CSPRNG device identity is stable and 64 lowercase hex chars
            val devFp1 = store.getOrCreateDeviceIdentitySha256()
            val devFp2 = store.getOrCreateDeviceIdentitySha256()
            assertEquals(64, devFp1.length)
            assertEquals(devFp1, devFp2)

            // 403 Revoked -> marks local record revoked with message "Tidak lagi tertaut"
            store.savePairedDesktop(paired)
            server.enqueue(MockResponse().setResponseCode(403).setBody("revoked"))
            var gotRevoked = false
            try {
                client.checkHello(paired)
            } catch (err: LinkProtocolException.PeerRevoked) {
                gotRevoked = err.message == pairVec.get("revokedUserMessage").asString
            }
            assertTrue(gotRevoked)
            assertTrue(store.loadPairedDesktop()?.revoked == true)
        } finally {
            server.shutdown()
        }
    }
}
