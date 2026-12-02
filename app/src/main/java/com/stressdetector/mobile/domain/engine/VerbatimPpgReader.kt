package com.stressdetector.mobile.domain.engine

import com.google.gson.JsonParser
import com.stressdetector.inference.BackendPpgPeakDetector
import com.stressdetector.inference.PpgDetectorContract
import com.stressdetector.mobile.data.WindowSnapshot
import com.stressdetector.mobile.security.EncryptedStorageService
import com.stressdetector.mobile.signal.ClinicalPrvAnalyzer
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PpgBpmEstimator
import com.stressdetector.mobile.signal.PpgPreprocessResult
import com.stressdetector.mobile.signal.PpgPreprocessingContract
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.WearablePpgWindowPreprocessor
import com.stressdetector.shared.PpgFilterContract
import com.stressdetector.shared.PpgType
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlin.math.abs

/**
 * Decodes encrypted raw Watch PPG chunks written by [VerbatimPpgArchive] and extracts
 * non-bridged pulse peak timestamps per independent channel (`PPG_GREEN`, `PPG_IR`) using
 * the canonical filter and detector contracts without ever fusing channels or inventing samples.
 */
@Suppress("TooManyFunctions")
class VerbatimPpgReader(private val encryptedStorage: EncryptedStorageService) {
    /**
     * Reads `$folderPath/ppg_manifest.json.enc` and raw encrypted chunk files in `ppg_raw`
     * to produce full-session + 5-minute clinical PRV reports per independent channel.
     */
    fun extractSessionPrv(
        userId: String,
        folderPath: String,
        sessionProtocol: String = "COUNSELING",
        ppgElapsedToSessionElapsed: (Long) -> Long = { it }
    ): List<DetailedPrvReport> {
        val manifestText = runCatching {
            encryptedStorage.readEncryptedFile(userId, "$folderPath/ppg_manifest.json.enc")
                .bufferedReader(StandardCharsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return emptyList()

        val manifest = runCatching { JsonParser.parseString(manifestText).asJsonObject }
            .getOrNull() ?: return emptyList()
        if (manifest.get("status")?.asString == PpgCaptureStatus.UNAVAILABLE.name) return emptyList()

        val chunkPaths = manifest.getAsJsonArray("chunkFiles")
            ?.mapNotNull { it.asString?.trim() }
            ?.filter(::isSafeChunkRelativePath)
            .orEmpty()
        if (chunkPaths.isEmpty()) return emptyList()

        val batchesByChannel = linkedMapOf<PpgType, MutableList<ArchivedBatch>>()
        chunkPaths.forEach { relPath ->
            runCatching {
                encryptedStorage.readEncryptedFile(userId, "$folderPath/$relPath").use { stream ->
                    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).useLines { lines ->
                        lines.forEach { line ->
                            val parsed = parseBatchLine(line) ?: return@forEach
                            if (parsed.channel == PpgType.GREEN || parsed.channel == PpgType.IR) {
                                batchesByChannel.getOrPut(parsed.channel) { mutableListOf() }.add(parsed)
                            }
                        }
                    }
                }
            }
        }

        val reports = mutableListOf<DetailedPrvReport>()
        listOf(PpgType.GREEN, PpgType.IR).forEach { channel ->
            val batches = batchesByChannel[channel].orEmpty()
            if (batches.isNotEmpty()) {
                reports += analyzeArchivedChannel(
                    channel = channel,
                    batches = batches,
                    sessionProtocol = sessionProtocol,
                    ppgElapsedToSessionElapsed = ppgElapsedToSessionElapsed
                )
            }
        }
        return reports
    }

    private fun analyzeArchivedChannel(
        channel: PpgType,
        batches: List<ArchivedBatch>,
        sessionProtocol: String,
        ppgElapsedToSessionElapsed: (Long) -> Long
    ): List<DetailedPrvReport> {
        val ordered = batches
            .distinctBy { it.sequence }
            .sortedWith(compareBy({ it.sequence }, { it.sensorTimestampsMillis.firstOrNull() ?: 0L }))
        val runs = splitBatchesIntoContiguousRuns(channel, ordered, ppgElapsedToSessionElapsed)
        if (runs.isEmpty()) return emptyList()

        val signalStart = runs.first().elapsedTimestamps.first()
        val signalEnd = runs.last().elapsedTimestamps.last()
        val gapIntervals = mutableListOf<LongRange>()
        for (i in 0 until runs.lastIndex) {
            val prevEnd = runs[i].elapsedTimestamps.last()
            val nextStart = runs[i + 1].elapsedTimestamps.first()
            if (nextStart > prevEnd) gapIntervals += prevEnd..nextStart
        }

        val allPeaks = mutableListOf<Long>()
        runs.forEach { run ->
            allPeaks.addAll(detectPeaksInContiguousRun(channel, run).asIterable())
        }
        val dedupPeaks = deduplicateClosePeaks(allPeaks.sorted())
        return ClinicalPrvAnalyzer.analyzeSessionPeaks(
            channel = channel,
            peakElapsedMillis = dedupPeaks,
            signalStartElapsedMs = signalStart,
            signalEndElapsedMs = signalEnd,
            blockedGapIntervals = gapIntervals,
            sessionProtocol = sessionProtocol
        )
    }

    private fun splitBatchesIntoContiguousRuns(
        channel: PpgType,
        ordered: List<ArchivedBatch>,
        ppgElapsedToSessionElapsed: (Long) -> Long
    ): List<ContiguousRun> {
        val runs = mutableListOf<ContiguousRun>()
        var curSensor = mutableListOf<Long>()
        var curElapsed = mutableListOf<Long>()
        var curValues = mutableListOf<Int>()
        var prevBatchSeq: Long? = null
        var prevSensorTs: Long? = null
        var runBaseSensorTs = 0L
        var runBaseSessionElapsed = 0L
        val maxSeqGapDeltaMs = MAX_CONTINUOUS_GAP_MS.coerceAtMost(((1_000.0 / channel.sourceRateHz) * SEQ_GAP_MULT).toLong())

        fun flushRun() {
            if (curSensor.size >= channel.sourceRateHz * MIN_RUN_SECONDS) {
                runs += ContiguousRun(
                    sensorTimestamps = curSensor.toLongArray(),
                    elapsedTimestamps = curElapsed.toLongArray(),
                    rawValues = curValues.toIntArray()
                )
            }
            curSensor = mutableListOf()
            curElapsed = mutableListOf()
            curValues = mutableListOf()
        }

        ordered.forEach { batch ->
            val seqBreak = prevBatchSeq?.let { prev -> batch.sequence > prev + 1 } ?: false
            for (i in batch.sensorTimestampsMillis.indices) {
                val ts = batch.sensorTimestampsMillis[i]
                val raw = batch.rawValues[i]
                val lastTs = prevSensorTs
                if (lastTs != null && ts == lastTs) continue

                val delta = if (lastTs != null) ts - lastTs else 0L
                val isGap = lastTs == null ||
                    delta <= 0L ||
                    delta > MAX_CONTINUOUS_GAP_MS ||
                    (seqBreak && i == 0 && delta > maxSeqGapDeltaMs)
                if (isGap) {
                    if (lastTs != null) flushRun()
                    runBaseSensorTs = ts
                    runBaseSessionElapsed = ppgElapsedToSessionElapsed(batch.elapsedStartMillis.coerceAtLeast(0L))
                }
                val sampleElapsed = (runBaseSessionElapsed + (ts - runBaseSensorTs)).coerceAtLeast(0L)
                curSensor.add(ts)
                curElapsed.add(sampleElapsed)
                curValues.add(raw)
                prevSensorTs = ts
            }
            prevBatchSeq = batch.sequence
        }
        flushRun()
        return runs
    }

    private fun detectPeaksInContiguousRun(channel: PpgType, run: ContiguousRun): LongArray =
        Companion.detectPeaksInContiguousRun(channel, run)

    private fun parseBatchLine(line: String): ArchivedBatch? {
        if (line.isBlank()) return null
        val obj = runCatching { JsonParser.parseString(line).asJsonObject }.getOrNull() ?: return null
        val channelName = obj.get("channel")?.asString ?: return null
        val channel = PpgType.entries.firstOrNull { it.assetSuffix == channelName } ?: return null
        val tsArr = obj.getAsJsonArray("sensorTimestampsMillis") ?: return null
        val valArr = obj.getAsJsonArray("rawValues") ?: return null
        if (tsArr.size() == 0 || tsArr.size() != valArr.size()) return null
        val sensorTs = LongArray(tsArr.size()) { i -> tsArr[i].asLong }
        val rawVals = IntArray(valArr.size()) { i -> valArr[i].asInt }
        val sequence = obj.get("sequence")?.asLong ?: 0L
        val elapsedStart = obj.get("elapsedStartMillis")?.asLong
            ?: obj.get("elapsedMillis")?.asLong
            ?: 0L
        return ArchivedBatch(
            channel = channel,
            sequence = sequence,
            elapsedStartMillis = elapsedStart,
            sensorTimestampsMillis = sensorTs,
            rawValues = rawVals
        )
    }

    private fun isSafeChunkRelativePath(relPath: String): Boolean = relPath.startsWith("ppg_raw/") &&
        !relPath.contains("..") &&
        !relPath.startsWith("/") &&
        !relPath.contains("\\") &&
        relPath.endsWith(".jsonl.enc")

    private data class ArchivedBatch(
        val channel: PpgType,
        val sequence: Long,
        val elapsedStartMillis: Long,
        val sensorTimestampsMillis: LongArray,
        val rawValues: IntArray
    )

    private data class ContiguousRun(val sensorTimestamps: LongArray, val elapsedTimestamps: LongArray, val rawValues: IntArray)

    private data class PeakExtractionOutcome(val peakElapsedMillis: LongArray, val blockedGaps: List<LongRange>)

    companion object {
        private const val MAX_CONTINUOUS_GAP_MS = 500L
        private const val SEQ_GAP_MULT = 4.0
        private const val MIN_RUN_SECONDS = 5
        private const val MIN_RUN_SAMPLES = 15
        private const val MIN_LIVE_PREVIEW_SECONDS = 15
        private const val LIVE_PREVIEW_WINDOW_MS = 60_000L
        private const val PEAK_CHUNK_SECONDS = 60.0
        private const val PEAK_OVERLAP_SECONDS = 4.0
        private const val MIN_PEAK_SEPARATION_MS = 280L

        /** Computes a bounded live PRV preview report (trailing 60s or 300s) for one channel. */
        fun analyzeLiveSnapshot(
            channel: PpgType,
            snapshot: WindowSnapshot,
            ppgElapsedToSessionElapsed: (Long) -> Long = { it }
        ): DetailedPrvReport? {
            if (channel != PpgType.GREEN && channel != PpgType.IR) return null
            val minSamples = channel.sourceRateHz * MIN_LIVE_PREVIEW_SECONDS
            if (snapshot.size < minSamples || snapshot.timestampsMillis.size != snapshot.rawValues.size) return null

            val lastTs = snapshot.timestampsMillis.last()
            val desiredWindowMs = if (lastTs - snapshot.timestampsMillis.first() >= ClinicalPrvAnalyzer.SPECTRAL_MIN_DURATION_MS) {
                ClinicalPrvAnalyzer.SPECTRAL_MIN_DURATION_MS
            } else {
                LIVE_PREVIEW_WINDOW_MS
            }
            val startIndex = snapshot.timestampsMillis.indexOfFirst { it >= lastTs - desiredWindowMs }.coerceAtLeast(0)
            val hasElapsed = snapshot.elapsedTimestampsMillis.size == snapshot.timestampsMillis.size
            val firstElapsed = if (hasElapsed) snapshot.elapsedTimestampsMillis[startIndex] else snapshot.sessionElapsedStartMillis
            val baseSessionElapsed = ppgElapsedToSessionElapsed(firstElapsed.coerceAtLeast(0L))
            val firstSensorTs = snapshot.timestampsMillis[startIndex]
            val slicedCount = snapshot.size - startIndex
            if (slicedCount < minSamples) return null

            val sensorTs = snapshot.timestampsMillis.copyOfRange(startIndex, snapshot.size)
            val values = snapshot.rawValues.copyOfRange(startIndex, snapshot.size)
            val elapsedTs = LongArray(slicedCount) { idx ->
                baseSessionElapsed + (sensorTs[idx] - firstSensorTs).coerceAtLeast(0L)
            }
            val extracted = extractPeaksFromAlignedArrays(
                channel = channel,
                sensorTimestamps = sensorTs,
                elapsedTimestamps = elapsedTs,
                rawValues = values
            )
            val startMs = elapsedTs.first()
            val endMs = elapsedTs.last()
            val kind = if (endMs - startMs >= ClinicalPrvAnalyzer.SPECTRAL_MIN_DURATION_MS) {
                PrvWindowKind.STANDARD_300S
            } else {
                PrvWindowKind.PREVIEW_60S
            }
            val maxGap = extracted.blockedGaps.maxOfOrNull { (it.last - it.first).coerceAtLeast(0L) } ?: 0L
            return ClinicalPrvAnalyzer.analyzePeakTimestamps(
                channel = channel,
                peakElapsedMillis = extracted.peakElapsedMillis,
                signalStartElapsedMs = startMs,
                signalEndElapsedMs = endMs,
                windowKind = kind,
                windowLabel = kind.label,
                rawMaxDropoutMs = maxGap,
                blockedGapIntervals = extracted.blockedGaps
            )
        }

        private fun extractPeaksFromAlignedArrays(
            channel: PpgType,
            sensorTimestamps: LongArray,
            elapsedTimestamps: LongArray,
            rawValues: IntArray
        ): PeakExtractionOutcome {
            val runs = mutableListOf<ContiguousRun>()
            val gaps = mutableListOf<LongRange>()
            var runStart = 0
            for (i in 1 until sensorTimestamps.size) {
                val dt = sensorTimestamps[i] - sensorTimestamps[i - 1]
                if (dt <= 0L || dt > MAX_CONTINUOUS_GAP_MS) {
                    if (i - runStart >= MIN_RUN_SAMPLES) {
                        runs += ContiguousRun(
                            sensorTimestamps = sensorTimestamps.copyOfRange(runStart, i),
                            elapsedTimestamps = elapsedTimestamps.copyOfRange(runStart, i),
                            rawValues = rawValues.copyOfRange(runStart, i)
                        )
                    }
                    if (dt > MAX_CONTINUOUS_GAP_MS) {
                        gaps += elapsedTimestamps[i - 1]..elapsedTimestamps[i]
                    }
                    runStart = i
                }
            }
            if (sensorTimestamps.size - runStart >= MIN_RUN_SAMPLES) {
                runs += ContiguousRun(
                    sensorTimestamps = sensorTimestamps.copyOfRange(runStart, sensorTimestamps.size),
                    elapsedTimestamps = elapsedTimestamps.copyOfRange(runStart, elapsedTimestamps.size),
                    rawValues = rawValues.copyOfRange(runStart, rawValues.size)
                )
            }
            val peaks = mutableListOf<Long>()
            runs.forEach { run ->
                peaks.addAll(detectPeaksInContiguousRun(channel, run).asIterable())
            }
            return PeakExtractionOutcome(
                peakElapsedMillis = deduplicateClosePeaks(peaks.sorted()),
                blockedGaps = gaps
            )
        }

        private fun detectPeaksInContiguousRun(channel: PpgType, run: ContiguousRun): LongArray {
            if (run.rawValues.size < MIN_RUN_SAMPLES) return LongArray(0)
            val snapshot = WindowSnapshot(
                type = channel,
                timestampsMillis = run.sensorTimestamps,
                rawValues = run.rawValues,
                sessionElapsedStartMillis = run.elapsedTimestamps.first(),
                sessionElapsedEndMillis = run.elapsedTimestamps.last(),
                elapsedTimestampsMillis = run.elapsedTimestamps
            )
            val preprocessor = WearablePpgWindowPreprocessor(
                contract = PpgPreprocessingContract(
                    windowSeconds = ((run.elapsedTimestamps.last() - run.elapsedTimestamps.first()) / 1_000L)
                        .toInt()
                        .coerceAtLeast(1),
                    sourceRateHz = channel.sourceRateHz.toDouble(),
                    modelRateHz = channel.modelRateHz.toDouble(),
                    filterContract = PpgFilterContract.forChannel(channel.assetSuffix)
                )
            )
            val prepared = (preprocessor.prepareSession(snapshot) as? PpgPreprocessResult.Ready)?.window
                ?: return LongArray(0)
            val fs = prepared.sourceRateHz
            val detectorContract = PpgDetectorContract.defaultFor(channel.assetSuffix, fs)
            val chunkSamples = (fs * PEAK_CHUNK_SECONDS).toInt().coerceAtLeast(MIN_RUN_SAMPLES)
            val stepSamples = (fs * (PEAK_CHUNK_SECONDS - PEAK_OVERLAP_SECONDS)).toInt().coerceAtLeast(1)

            val peakCandidates = mutableListOf<Pair<Long, Double>>()
            var start = 0
            while (start < prepared.filteredValues.size) {
                val end = minOf(prepared.filteredValues.size, start + chunkSamples)
                val slice = prepared.filteredValues.copyOfRange(start, end)
                if (slice.size >= MIN_RUN_SAMPLES && slice.any { abs(it - slice.first()) > 1e-9 }) {
                    val localPeaks = runCatching {
                        BackendPpgPeakDetector.detectRawPeaks(slice, fs, detectorContract).first
                    }.getOrElse {
                        val subPrepared = prepared.copy(
                            filteredValues = slice,
                            timestampsMillis = prepared.timestampsMillis.copyOfRange(start, end),
                            elapsedTimestampsMillis = prepared.elapsedTimestampsMillis.copyOfRange(start, end)
                        )
                        val approxSec = (slice.size / fs).toInt().coerceAtLeast(1)
                        PpgBpmEstimator(approxSec).extractPeaks(subPrepared)?.peaks ?: IntArray(0)
                    }
                    localPeaks.forEach { localIdx ->
                        val globalIdx = start + localIdx
                        if (globalIdx in prepared.elapsedTimestampsMillis.indices) {
                            peakCandidates += prepared.elapsedTimestampsMillis[globalIdx] to prepared.filteredValues[globalIdx]
                        }
                    }
                }
                if (end == prepared.filteredValues.size) break
                start += stepSamples
            }
            return filterOverlapPeaks(peakCandidates)
        }

        private fun filterOverlapPeaks(candidates: List<Pair<Long, Double>>): LongArray {
            if (candidates.isEmpty()) return LongArray(0)
            val sorted = candidates.sortedBy { it.first }
            val kept = mutableListOf<Pair<Long, Double>>()
            sorted.forEach { current ->
                val last = kept.lastOrNull()
                if (last == null || current.first - last.first >= MIN_PEAK_SEPARATION_MS) {
                    kept += current
                } else if (current.second > last.second) {
                    kept[kept.lastIndex] = current
                }
            }
            return LongArray(kept.size) { idx -> kept[idx].first }
        }

        private fun deduplicateClosePeaks(sortedPeaks: List<Long>): LongArray {
            if (sortedPeaks.isEmpty()) return LongArray(0)
            val out = ArrayList<Long>(sortedPeaks.size)
            sortedPeaks.forEach { peak ->
                val last = out.lastOrNull()
                if (last == null || peak - last >= MIN_PEAK_SEPARATION_MS) {
                    out.add(peak)
                }
            }
            return out.toLongArray()
        }
    }
}
