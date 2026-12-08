package com.stressdetector.mobile.link

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.stressdetector.mobile.offload.AnalysisRevisionV1
import com.stressdetector.mobile.offload.SdSessionPackageV2Codec
import com.stressdetector.mobile.offload.SessionPackageManifestV2
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.X509TrustManager
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.TlsVersion

data class ClockSyncMeasurement(
    val offsetMs: Long,
    val rttMs: Long,
    val uncertaintyMs: Long
)

data class PairingQrPayload(
    val v: Int,
    val pairingId: String,
    val endpoint: String,
    val hostCertSha256: String,
    val expiresAtMs: Long
)

sealed class LinkProtocolException(message: String) : Exception(message) {
    class CleartextBlocked(message: String) : LinkProtocolException(message)
    class PinningRejected(message: String) : LinkProtocolException(message)
    class PeerRevoked(message: String = "Tidak lagi tertaut") : LinkProtocolException(message)
    class UpgradeRequired(message: String) : LinkProtocolException(message)
    class RateLimited(message: String) : LinkProtocolException(message)
    class IntegrityMismatch(message: String) : LinkProtocolException(message)
    class ConsentMissing(message: String) : LinkProtocolException(message)
    class ProtocolHttpError(val statusCode: Int, message: String) : LinkProtocolException(message)
}

class DesktopLinkClient(
    private val store: DesktopLinkStore
) {
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val octetMedia = "application/octet-stream".toMediaType()

    fun computeClockSync(
        t1ClientSendMs: Long,
        t2ServerRecvMs: Long,
        t3ServerSendMs: Long,
        t4ClientRecvMs: Long
    ): ClockSyncMeasurement {
        val offset = ((t2ServerRecvMs - t1ClientSendMs) + (t3ServerSendMs - t4ClientRecvMs)) / 2L
        val rtt = maxOf(0L, (t4ClientRecvMs - t1ClientSendMs) - (t3ServerSendMs - t2ServerRecvMs))
        return ClockSyncMeasurement(
            offsetMs = offset,
            rttMs = rtt,
            uncertaintyMs = rtt / 2L
        )
    }

    fun parseQrPayload(qrJson: String): PairingQrPayload =
        gson.fromJson(qrJson, PairingQrPayload::class.java)
            ?: throw IllegalArgumentException("Payload QR tidak valid")

    fun buildPinnedTls13Client(pinnedCertSha256: String): OkHttpClient {
        val expectedBytes = hexToBytes(pinnedCertSha256)
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("Sertifikat desktop kosong")
                val actual = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                if (!MessageDigest.isEqual(actual, expectedBytes)) {
                    throw CertificateException("Fingerprint sertifikat desktop tidak cocok")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLSv1.3")
        sslContext.init(null, arrayOf(trustManager), null)

        val tls13Spec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_3)
            .build()

        val localHostVerifier = HostnameVerifier { host, _ ->
            isLoopbackOrPrivateHost(host)
        }

        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier(localHostVerifier)
            .connectionSpecs(listOf(tls13Spec))
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun pairWithDesktop(
        baseUrl: String,
        hostCertSha256: String,
        pairingId: String,
        pinCode: String,
        peerId: String,
        displayName: String,
        peerCertFingerprintSha256: String
    ): PairedDesktopRecord {
        requireHttpsUrl(baseUrl)
        val client = buildPinnedTls13Client(hostCertSha256)
        val bodyJson = gson.toJson(
            mapOf(
                "pairingId" to pairingId,
                "pinCode" to pinCode,
                "peerId" to peerId,
                "displayName" to displayName,
                "peerCertFingerprintSha256" to peerCertFingerprintSha256
            )
        )
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/pair")
            .header("X-SD-Protocol-Version", "1.0")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()

        val pinnedFp = hostCertSha256.trim().lowercase()
        val respBody = executeChecked(client, req)
        val root = JsonParser.parseString(respBody).asJsonObject
        val respFp = root.get("hostCertFingerprintSha256")?.asString?.trim().orEmpty()
        if (!respFp.equals(pinnedFp, ignoreCase = true)) {
            throw LinkProtocolException.PinningRejected(
                "Fingerprint sertifikat respon pairing tidak cocok"
            )
        }
        val record = PairedDesktopRecord(
            peerId = root.get("peerId").asString,
            baseUrl = baseUrl.trimEnd('/'),
            displayName = displayName,
            hostCertSha256 = pinnedFp,
            peerToken = root.get("peerToken").asString,
            pairedAtMs = System.currentTimeMillis(),
            revoked = false
        )
        store.savePairedDesktop(record)
        return record
    }

    fun checkHello(
        record: PairedDesktopRecord,
        protocolVersionHeader: String = "1.0"
    ): String {
        requireHttpsUrl(record.baseUrl)
        val client = buildPinnedTls13Client(record.hostCertSha256)
        val req = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/hello")
            .header("X-SD-Protocol-Version", protocolVersionHeader)
            .header("Authorization", "Bearer ${record.peerToken}")
            .get()
            .build()
        return executeChecked(client, req)
    }

    fun syncClock(record: PairedDesktopRecord, nowWallMs: () -> Long = System::currentTimeMillis): ClockSyncMeasurement {
        requireHttpsUrl(record.baseUrl)
        val client = buildPinnedTls13Client(record.hostCertSha256)
        val t1 = nowWallMs()
        val body = gson.toJson(mapOf("t1ClientSendMs" to t1))
        val req = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/clock/sync")
            .header("X-SD-Protocol-Version", "1.0")
            .header("Authorization", "Bearer ${record.peerToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        val resp = JsonParser.parseString(executeChecked(client, req)).asJsonObject
        val t4 = nowWallMs()
        return computeClockSync(
            t1ClientSendMs = t1,
            t2ServerRecvMs = resp.get("t2ServerRecvMs").asLong,
            t3ServerSendMs = resp.get("t3ServerSendMs").asLong,
            t4ClientRecvMs = t4
        )
    }

    fun uploadSessionAndCommit(
        record: PairedDesktopRecord,
        manifest: SessionPackageManifestV2,
        filePayloads: Map<String, ByteArray>,
        chunkSizeBytes: Int = 65_536
    ): AnalysisRevisionV1 {
        requireHttpsUrl(record.baseUrl)
        val consent = store.findConsent(manifest.sessionId, record.peerId)
            ?: throw LinkProtocolException.ConsentMissing(
                "Persetujuan transfer sesi diperlukan sebelum mengirim data."
            )
        require(consent.consentId == manifest.transferConsentId) {
            "ID persetujuan transfer tidak cocok"
        }
        val manifestJson = SdSessionPackageV2Codec.toJson(manifest)
        SdSessionPackageV2Codec.parseAndValidate(manifestJson, filePayloads)

        val client = buildPinnedTls13Client(record.hostCertSha256)
        val createReq = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/sessions")
            .header("X-SD-Protocol-Version", "1.0")
            .header("Authorization", "Bearer ${record.peerToken}")
            .header("Idempotency-Key", manifest.transferConsentId)
            .post(manifestJson.toRequestBody(jsonMedia))
            .build()
        executeChecked(client, createReq)

        val safeChunk = maxOf(1, chunkSizeBytes)
        for (decl in manifest.files) {
            val bytes = filePayloads.getValue(decl.fileId)
            var offset = 0
            var chunkIndex = 0
            while (offset < bytes.size) {
                val end = minOf(bytes.size, offset + safeChunk)
                val slice = bytes.copyOfRange(offset, end)
                val chunkSha = SdSessionPackageV2Codec.sha256Hex(slice)
                val putReq = Request.Builder()
                    .url("${record.baseUrl.trimEnd('/')}/v1/sessions/${manifest.sessionId}/files/${decl.fileId}/chunks/$chunkIndex")
                    .header("X-SD-Protocol-Version", "1.0")
                    .header("Authorization", "Bearer ${record.peerToken}")
                    .header("Content-SHA256", chunkSha)
                    .header("X-Chunk-Offset", offset.toString())
                    .put(slice.toRequestBody(octetMedia))
                    .build()
                executeChecked(client, putReq)
                offset = end
                chunkIndex += 1
            }
        }

        val commitReq = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/sessions/${manifest.sessionId}/commit")
            .header("X-SD-Protocol-Version", "1.0")
            .header("Authorization", "Bearer ${record.peerToken}")
            .post(ByteArray(0).toRequestBody(null))
            .build()
        val commitBody = executeChecked(client, commitReq)
        val revEl = JsonParser.parseString(commitBody).asJsonObject.getAsJsonObject("revision")
        val revision = gson.fromJson(revEl, AnalysisRevisionV1::class.java)
        store.saveDesktopRevision(revision)
        return revision
    }

    fun deleteRemoteSession(record: PairedDesktopRecord, sessionId: String) {
        requireHttpsUrl(record.baseUrl)
        require(SdSessionPackageV2Codec.isSafeId(sessionId)) { "sessionId tidak valid" }
        val client = buildPinnedTls13Client(record.hostCertSha256)
        val req = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/sessions/$sessionId")
            .header("X-SD-Protocol-Version", "1.0")
            .header("Authorization", "Bearer ${record.peerToken}")
            .delete()
            .build()
        executeChecked(client, req)
        store.deleteRevisions(sessionId)
    }

    fun pullVerifiedModelWithRange(
        record: PairedDesktopRecord,
        modelFileName: String,
        expectedSha256: String,
        destFile: File,
        rangeStart: Long? = null,
        rangeEnd: Long? = null
    ): ByteArray {
        requireHttpsUrl(record.baseUrl)
        require(!modelFileName.contains("..") && !modelFileName.contains("/") && !modelFileName.contains("\\")) {
            "Nama berkas model tidak boleh mengandung path"
        }
        val client = buildPinnedTls13Client(record.hostCertSha256)
        val builder = Request.Builder()
            .url("${record.baseUrl.trimEnd('/')}/v1/models/$modelFileName")
            .header("X-SD-Protocol-Version", "1.0")
            .header("Authorization", "Bearer ${record.peerToken}")
        if (rangeStart != null) {
            val endStr = rangeEnd?.toString() ?: ""
            builder.header("Range", "bytes=$rangeStart-$endStr")
        }
        executeRaw(client, builder.build()).use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful && resp.code != 206) {
                throw mapHttpError(resp.code, bytes.decodeToString())
            }
            val headerSha = resp.header("X-Model-SHA256")?.trim().orEmpty()
            if (!headerSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                throw LinkProtocolException.IntegrityMismatch(
                    "Header X-Model-SHA256 tidak cocok atau hilang: $headerSha"
                )
            }
            if (rangeStart == null && rangeEnd == null) {
                val actualSha = SdSessionPackageV2Codec.sha256Hex(bytes)
                if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                    throw LinkProtocolException.IntegrityMismatch(
                        "Hash model tidak cocok: diharapkan $expectedSha256, didapat $actualSha"
                    )
                }
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(bytes)
            }
            return bytes
        }
    }

    private fun executeChecked(client: OkHttpClient, request: Request): String {
        executeRaw(client, request).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw mapHttpError(resp.code, text)
            }
            return text
        }
    }

    private fun executeRaw(client: OkHttpClient, request: Request): okhttp3.Response {
        try {
            return client.newCall(request).execute()
        } catch (sslErr: SSLPeerUnverifiedException) {
            throw LinkProtocolException.PinningRejected(sslErr.message ?: "Pinning TLS ditolak")
        } catch (handshakeErr: SSLHandshakeException) {
            if (isPinningFailure(handshakeErr)) {
                throw LinkProtocolException.PinningRejected(
                    handshakeErr.message ?: "Pinning TLS ditolak"
                )
            }
            throw handshakeErr
        }
    }

    private fun isPinningFailure(err: Throwable): Boolean =
        generateSequence(err) { it.cause }.any {
            it is SSLPeerUnverifiedException || it is CertificateException
        }

    private fun mapHttpError(code: Int, body: String): LinkProtocolException = when (code) {
        403 -> {
            store.markRevoked()
            LinkProtocolException.PeerRevoked("Tidak lagi tertaut")
        }
        426 -> LinkProtocolException.UpgradeRequired(body)
        429 -> LinkProtocolException.RateLimited(body)
        422 -> LinkProtocolException.IntegrityMismatch(body)
        else -> LinkProtocolException.ProtocolHttpError(code, "HTTP $code: $body")
    }

    private fun requireHttpsUrl(url: String) {
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw LinkProtocolException.CleartextBlocked(
                "Lalu lintas cleartext ditolak. Gunakan https:// dengan pinning sertifikat."
            )
        }
    }

    private fun isLoopbackOrPrivateHost(host: String): Boolean {
        if (host == "localhost" || host == "127.0.0.1") return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.mapNotNull { it.toIntOrNull() }
        if (octets.size != 4) return false
        return octets[0] == 10 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length == 64) { "Fingerprint SHA-256 harus 64 karakter heksadesimal" }
        return ByteArray(32) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }
}
