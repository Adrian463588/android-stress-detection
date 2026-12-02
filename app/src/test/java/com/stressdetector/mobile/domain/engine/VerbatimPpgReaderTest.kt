package com.stressdetector.mobile.domain.engine

import com.google.gson.Gson
import com.stressdetector.mobile.data.WindowSnapshot
import com.stressdetector.mobile.security.EncryptedFileRef
import com.stressdetector.mobile.security.EncryptedStorageService
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.shared.PpgBatch
import com.stressdetector.shared.PpgType
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerbatimPpgReaderTest {
    @Test
    fun extractsIndependentChannelPrvAndBlocksGapBridging() {
        val storage = InMemoryEncryptedStorage()
        val gson = Gson()
        val archive = VerbatimPpgArchive(storage, gson)
        assertTrue(archive.begin(sessionId = "s-prv-1", sessionNonce = "nonce-1", userId = "local").isSuccess)

        // 75s clean 25Hz green PPG with a 2.5s dropout gap around t = 35s..37.5s
        val greenBatches = buildSyntheticPpgBatches(
            sessionId = "s-prv-1",
            sessionNonce = "nonce-1",
            type = PpgType.GREEN,
            durationSec = 75,
            gapStartSec = 35,
            gapDurationMs = 2_500L
        )
        // 75s continuous 100Hz IR PPG
        val irBatches = buildSyntheticPpgBatches(
            sessionId = "s-prv-1",
            sessionNonce = "nonce-1",
            type = PpgType.IR,
            durationSec = 75
        )
        archive.append(greenBatches)
        archive.append(irBatches)
        val result = archive.drainAndFinalize()
        assertNotNull(result.manifestPath)

        // Publish into a synthetic session folder structure mirroring VerbatimSessionFinalizer
        val folder = "verbatim_sessions/session_prv_test"
        result.chunkPaths.zip(result.chunkRelativePaths).forEach { (src, rel) ->
            storage.files["local:$folder/$rel"] = storage.files.getValue("local:$src")
        }
        storage.files["local:$folder/ppg_manifest.json.enc"] = result.manifestJson.toByteArray()

        val reports = VerbatimPpgReader(storage).extractSessionPrv(
            userId = "local",
            folderPath = folder,
            sessionProtocol = "COUNSELING"
        )

        val greenFull = reports.first { it.channel == PpgType.GREEN && it.windowKind == PrvWindowKind.FULL_SESSION }
        val irFull = reports.first { it.channel == PpgType.IR && it.windowKind == PrvWindowKind.FULL_SESSION }
        assertTrue(greenFull.isQualityPassed)
        assertTrue(irFull.isQualityPassed)
        assertTrue((greenFull.meanHrBpm ?: 0f) in 55f..85f)
        assertTrue((irFull.meanHrBpm ?: 0f) in 55f..85f)
        assertTrue(greenFull.ppiSeries.any { !it.isValid && it.rejectionReason == "raw_signal_gap" })
        assertEquals(SpectralStatus.DURATION_BELOW_300S, greenFull.spectral.status)
    }

    @Test
    fun extractsStandardAndResting300sSlicesWithValidSpectralWhenContiguous320s() {
        val storage = InMemoryEncryptedStorage()
        val gson = Gson()
        val archive = VerbatimPpgArchive(storage, gson)
        assertTrue(archive.begin(sessionId = "s-prv-320", sessionNonce = "nonce-2", userId = "local").isSuccess)

        archive.append(
            buildSyntheticPpgBatches(
                sessionId = "s-prv-320",
                sessionNonce = "nonce-2",
                type = PpgType.GREEN,
                durationSec = 320
            )
        )
        val result = archive.drainAndFinalize()
        val folder = "verbatim_sessions/session_prv_320"
        result.chunkPaths.zip(result.chunkRelativePaths).forEach { (src, rel) ->
            storage.files["local:$folder/$rel"] = storage.files.getValue("local:$src")
        }
        storage.files["local:$folder/ppg_manifest.json.enc"] = result.manifestJson.toByteArray()

        val reports = VerbatimPpgReader(storage).extractSessionPrv(
            userId = "local",
            folderPath = folder,
            sessionProtocol = "RESTING_BASELINE_5MIN"
        )
        val restingSlice = reports.firstOrNull { it.windowKind == PrvWindowKind.RESTING_300S }
        assertNotNull(restingSlice)
        assertTrue(restingSlice!!.isQualityPassed)
        assertEquals(SpectralStatus.AVAILABLE, restingSlice.spectral.status)
        assertNotNull(restingSlice.spectral.lfPowerMs2)
        assertNotNull(restingSlice.spectral.hfPowerMs2)
        assertTrue(restingSlice.spectral.psdBins.isNotEmpty())
    }

    @Test
    fun analyzeLiveSnapshotBuildsPreview60sAndRejectsShortSignal() {
        val fs = PpgType.GREEN.sourceRateHz
        val shortSnap = syntheticSnapshot(PpgType.GREEN, durationSec = 8, fs = fs)
        assertEquals(null, VerbatimPpgReader.analyzeLiveSnapshot(PpgType.GREEN, shortSnap))

        val snap45s = syntheticSnapshot(PpgType.GREEN, durationSec = 45, fs = fs)
        val report = VerbatimPpgReader.analyzeLiveSnapshot(PpgType.GREEN, snap45s)
        assertNotNull(report)
        assertEquals(PrvWindowKind.PREVIEW_60S, report!!.windowKind)
        assertTrue(report.isQualityPassed)
        assertFalse(report.ppiSeries.isEmpty())
    }

    private fun syntheticSnapshot(type: PpgType, durationSec: Int, fs: Int): WindowSnapshot {
        val count = durationSec * fs
        val ts = LongArray(count) { i -> 10_000L + (i * 1_000L / fs) }
        val elapsed = LongArray(count) { i -> i * 1_000L / fs }
        var phase = 0.0
        val dt = 1.0 / fs
        val vals = IntArray(count) { i ->
            val t = i.toDouble() / fs
            val hrHz = (68.0 + 4.0 * sin(2.0 * PI * 0.20 * t)) / 60.0
            phase += 2.0 * PI * hrHz * dt
            (20_000.0 + 1_200.0 * sin(phase)).roundToInt()
        }
        return WindowSnapshot(
            type = type,
            timestampsMillis = ts,
            rawValues = vals,
            sessionElapsedStartMillis = 0L,
            sessionElapsedEndMillis = elapsed.last(),
            elapsedTimestampsMillis = elapsed
        )
    }

    private fun buildSyntheticPpgBatches(
        sessionId: String,
        sessionNonce: String,
        type: PpgType,
        durationSec: Int,
        gapStartSec: Int? = null,
        gapDurationMs: Long = 0L
    ): List<PpgBatch> {
        val fs = type.sourceRateHz
        val batchSec = 5
        val batchSamples = fs * batchSec
        val totalSamples = durationSec * fs
        val gapStartMs = gapStartSec?.times(1_000L)
        val gapEndMs = if (gapStartMs != null) gapStartMs + gapDurationMs else null

        val batches = mutableListOf<PpgBatch>()
        var seq = 1L
        var offset = 0
        var phase = 0.0
        val dt = 1.0 / fs
        while (offset < totalSamples) {
            val len = minOf(batchSamples, totalSamples - offset)
            val tsList = mutableListOf<Long>()
            val valList = mutableListOf<Int>()
            for (k in 0 until len) {
                val sampleIdx = offset + k
                val elapsedMs = sampleIdx * 1_000L / fs
                val t = elapsedMs / 1_000.0
                val hrHz = (70.0 + 3.5 * sin(2.0 * PI * 0.22 * t) + 2.5 * sin(2.0 * PI * 0.09 * t)) / 60.0
                phase += 2.0 * PI * hrHz * dt
                if (gapStartMs != null && gapEndMs != null && elapsedMs in gapStartMs until gapEndMs) {
                    continue
                }
                val amp = 1_500.0 * sin(phase) + 300.0 * sin(2.0 * phase)
                tsList += 1_000_000L + elapsedMs
                valList += (50_000.0 + amp).roundToInt()
            }
            if (tsList.isNotEmpty()) {
                val startEl = tsList.first() - 1_000_000L
                val endEl = tsList.last() - 1_000_000L
                batches += PpgBatch(
                    type = type,
                    timestampsMillis = tsList.toLongArray(),
                    rawValues = valList.toIntArray(),
                    sessionId = sessionId,
                    elapsedMillis = endEl,
                    sequenceNumber = seq,
                    elapsedStartMillis = startEl,
                    elapsedEndMillis = endEl,
                    sessionNonce = sessionNonce
                )
            }
            seq++
            offset += len
        }
        return batches
    }

    private class InMemoryEncryptedStorage : EncryptedStorageService {
        val files = linkedMapOf<String, ByteArray>()

        override fun writeEncryptedFile(userId: String, fileName: String, data: InputStream): EncryptedFileRef {
            val bytes = data.readBytes()
            files["$userId:$fileName"] = bytes
            return EncryptedFileRef(fileName, bytes.size.toLong())
        }

        override fun readEncryptedFile(userId: String, relativePath: String): InputStream {
            val bytes = files["$userId:$relativePath"]
                ?: throw java.io.FileNotFoundException("$userId:$relativePath")
            return ByteArrayInputStream(bytes)
        }

        override fun deleteEncryptedFile(userId: String, relativePath: String): Boolean = files.remove("$userId:$relativePath") != null

        override fun listEncryptedFiles(userId: String): List<EncryptedFileRef> = files.entries
            .filter { it.key.startsWith("$userId:") }
            .map { EncryptedFileRef(it.key.removePrefix("$userId:"), it.value.size.toLong()) }

        override fun deleteAllUserFiles(userId: String) {
            files.keys.removeAll { it.startsWith("$userId:") }
        }
    }
}
