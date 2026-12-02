@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "TooManyFunctions")

package com.stressdetector.mobile.signal

import com.stressdetector.mobile.domain.engine.PrvMetrics
import com.stressdetector.shared.PpgType
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal data class BasicPrvStats(
    val meanPpiMs: Float,
    val medianPpiMs: Float,
    val meanHrBpm: Float,
    val medianHrBpm: Float,
    val rmssdMs: Float,
    val sdnnMs: Float,
    val pnn50Pct: Float,
    val sd1Ms: Float?,
    val sd2Ms: Float?,
    val sd2Sd1Ratio: Float?
)

/**
 * Kubios-inspired PPG Pulse Rate Variability (PRV) analyzer with parity-verified time-domain,
 * non-bridging Poincare geometry, and strictly gated 4 Hz Welch frequency-domain analysis.
 */
object ClinicalPrvAnalyzer {
    const val MIN_PLAUSIBLE_PPI_MS = 300.0
    const val MAX_PLAUSIBLE_PPI_MS = 1500.0
    const val PNN50_THRESHOLD_MS = 50.0
    const val MIN_VARIABILITY_INTERVALS = 4
    const val MIN_PREVIEW_INTERVALS = 10
    const val DEFAULT_MIN_COVERAGE_RATIO = 0.70f
    const val SPECTRAL_MIN_DURATION_MS = 300_000L
    const val SPECTRAL_BOUNDARY_BEAT_TOLERANCE_MS = 3_000L
    const val SPECTRAL_MIN_COVERAGE_PCT = 85f
    const val SPECTRAL_MAX_GAP_MS = 5_000L
    private const val MIN_BUCKET_INTERVALS = 10
    private const val MAX_STATIONARY_SHIFT_SD_RATIO = 0.75
    private const val RESAMPLE_FS_HZ = 4.0
    private const val WELCH_NPERSEG = 256
    private const val WELCH_STEP = 128
    private const val LF_MIN_HZ = 0.04
    private const val LF_MAX_HZ = 0.15
    private const val HF_MAX_HZ = 0.40
    private const val PSD_EXPORT_MAX_HZ = 0.45
    private const val MILLIS_PER_SECOND = 1_000.0
    private const val BPM_NUMERATOR = 60_000.0
    private const val PERCENT_SCALE = 100.0
    private val SQRT_TWO = sqrt(2.0)

    fun analyzePeakTimestamps(
        channel: PpgType,
        peakElapsedMillis: LongArray,
        signalStartElapsedMs: Long? = null,
        signalEndElapsedMs: Long? = null,
        windowKind: PrvWindowKind = PrvWindowKind.FULL_SESSION,
        windowLabel: String = windowKind.label,
        minValidIbiRatio: Float = DEFAULT_MIN_COVERAGE_RATIO,
        minRequiredIntervals: Int = MIN_PREVIEW_INTERVALS,
        maxInternalGapMs: Long = SPECTRAL_MAX_GAP_MS,
        rawMaxDropoutMs: Long = 0L,
        blockedGapIntervals: List<LongRange> = emptyList()
    ): DetailedPrvReport {
        val startMs = signalStartElapsedMs ?: peakElapsedMillis.firstOrNull() ?: 0L
        val endMs = (signalEndElapsedMs ?: peakElapsedMillis.lastOrNull() ?: startMs).coerceAtLeast(startMs)
        val windowSeconds = ((endMs - startMs) / 1_000L).toInt().coerceAtLeast(0)
        val isPreview = windowKind == PrvWindowKind.PREVIEW_60S

        if (peakElapsedMillis.size < 2) {
            return DetailedPrvReport(
                channel = channel,
                windowKind = windowKind,
                windowLabel = windowLabel,
                rangeStartElapsedMs = startMs,
                rangeEndElapsedMs = endMs,
                windowSeconds = windowSeconds,
                isPreview = isPreview,
                insufficiencyReason = "insufficient_peaks",
                spectral = SpectralPrvResult(SpectralStatus.INSUFFICIENT_QUALITY, "insufficient_peaks")
            )
        }

        val rawSeries = buildRawIntervals(peakElapsedMillis, blockedGapIntervals)
        val validIntervals = rawSeries.filter { it.isValid }
        val adjacentPairs = buildAdjacentPairs(rawSeries)
        val ppiSeries = markAdjacentPairStarts(rawSeries)

        val candidateCount = ppiSeries.size
        val rejectedCount = candidateCount - validIntervals.size
        val coverageRatio = if (candidateCount > 0) validIntervals.size.toFloat() / candidateCount else 0f
        val coveragePct = coverageRatio * 100f

        val insufficientTime = validIntervals.size < minRequiredIntervals ||
            coverageRatio < minValidIbiRatio ||
            adjacentPairs.isEmpty()

        val timeStats = if (!insufficientTime) {
            computeIntervalStats(
                validIntervals = validIntervals.map { it.ppiMs.toDouble() },
                adjacentPairs = adjacentPairs.map { it.first.ppiMs.toDouble() to it.second.ppiMs.toDouble() }
            )
        } else {
            null
        }

        val poincare = if (timeStats?.sd1Ms != null && timeStats.sd2Ms != null) {
            PoincareMetrics(
                sd1Ms = timeStats.sd1Ms,
                sd2Ms = timeStats.sd2Ms,
                sd2Sd1Ratio = timeStats.sd2Sd1Ratio,
                pairCount = adjacentPairs.size,
                points = adjacentPairs.map { (first, second) ->
                    PoincarePoint(
                        ppiNMs = first.ppiMs,
                        ppiNextMs = second.ppiMs,
                        startElapsedMs = first.startElapsedMs
                    )
                }
            )
        } else {
            null
        }

        val spectral = evaluateSpectral(
            validIntervals = validIntervals,
            ppiSeries = ppiSeries,
            startMs = startMs,
            endMs = endMs,
            coveragePct = coveragePct,
            sdnnMs = timeStats?.sdnnMs?.toDouble(),
            maxAllowedGapMs = maxInternalGapMs,
            rawMaxDropoutMs = rawMaxDropoutMs
        )

        return DetailedPrvReport(
            channel = channel,
            windowKind = windowKind,
            windowLabel = windowLabel,
            rangeStartElapsedMs = startMs,
            rangeEndElapsedMs = endMs,
            windowSeconds = windowSeconds,
            isPreview = isPreview,
            meanHrBpm = timeStats?.meanHrBpm,
            medianHrBpm = timeStats?.medianHrBpm,
            meanPpiMs = timeStats?.meanPpiMs,
            medianPpiMs = timeStats?.medianPpiMs,
            rmssdMs = timeStats?.rmssdMs,
            sdnnMs = timeStats?.sdnnMs,
            pnn50Pct = timeStats?.pnn50Pct,
            validIntervalCount = validIntervals.size,
            rejectedIntervalCount = rejectedCount,
            totalCandidateCount = candidateCount,
            validCoveragePct = coveragePct,
            isQualityPassed = timeStats != null,
            insufficiencyReason = if (timeStats == null) "insufficient_valid_ppi" else null,
            poincare = poincare,
            spectral = spectral,
            ppiSeries = ppiSeries
        )
    }

    /**
     * Analyzes one independent PPG channel across the full session span plus
     * non-overlapping 5-minute (`300s`) clinical slices when duration permits.
     */
    fun analyzeSessionPeaks(
        channel: PpgType,
        peakElapsedMillis: LongArray,
        signalStartElapsedMs: Long,
        signalEndElapsedMs: Long,
        blockedGapIntervals: List<LongRange> = emptyList(),
        sessionProtocol: String = "COUNSELING",
        minValidIbiRatio: Float = DEFAULT_MIN_COVERAGE_RATIO
    ): List<DetailedPrvReport> {
        val reports = mutableListOf<DetailedPrvReport>()
        val fullMaxDropoutMs = blockedGapIntervals.maxOfOrNull { (it.last - it.first).coerceAtLeast(0L) } ?: 0L
        reports += analyzePeakTimestamps(
            channel = channel,
            peakElapsedMillis = peakElapsedMillis,
            signalStartElapsedMs = signalStartElapsedMs,
            signalEndElapsedMs = signalEndElapsedMs,
            windowKind = PrvWindowKind.FULL_SESSION,
            windowLabel = PrvWindowKind.FULL_SESSION.label,
            minValidIbiRatio = minValidIbiRatio,
            rawMaxDropoutMs = fullMaxDropoutMs,
            blockedGapIntervals = blockedGapIntervals
        )
        var sliceStart = signalStartElapsedMs
        var sliceIdx = 0
        while (sliceStart + SPECTRAL_MIN_DURATION_MS <= signalEndElapsedMs) {
            val sliceEnd = sliceStart + SPECTRAL_MIN_DURATION_MS
            val slicePeaks = peakElapsedMillis.filter { it in sliceStart..sliceEnd }.toLongArray()
            val sliceGaps = blockedGapIntervals.filter { it.first < sliceEnd && it.last > sliceStart }
            val sliceMaxDropout = sliceGaps.maxOfOrNull {
                (minOf(it.last, sliceEnd) - maxOf(it.first, sliceStart)).coerceAtLeast(0L)
            } ?: 0L
            val isResting = sessionProtocol == "RESTING_BASELINE_5MIN" && sliceIdx == 0
            val kind = if (isResting) PrvWindowKind.RESTING_300S else PrvWindowKind.STANDARD_300S
            val label = if (isResting) {
                "${PrvWindowKind.RESTING_300S.label} (${formatSliceRange(sliceStart, sliceEnd)})"
            } else {
                formatSliceRange(sliceStart, sliceEnd)
            }
            reports += analyzePeakTimestamps(
                channel = channel,
                peakElapsedMillis = slicePeaks,
                signalStartElapsedMs = sliceStart,
                signalEndElapsedMs = sliceEnd,
                windowKind = kind,
                windowLabel = label,
                minValidIbiRatio = minValidIbiRatio,
                rawMaxDropoutMs = sliceMaxDropout,
                blockedGapIntervals = sliceGaps
            )
            sliceStart = sliceEnd
            sliceIdx++
        }
        return reports
    }

    fun toPrvMetrics(report: DetailedPrvReport): PrvMetrics = PrvMetrics(
        channel = report.channel,
        rmssdMs = report.rmssdMs,
        sdnnMs = report.sdnnMs,
        pnn50Pct = report.pnn50Pct,
        meanPpiMs = report.meanPpiMs,
        medianPpiMs = report.medianPpiMs,
        validIbiCount = report.validIntervalCount,
        candidateIbiCount = report.totalCandidateCount,
        validIbiRatio = (report.validCoveragePct / 100f).coerceIn(0f, 1f),
        windowSeconds = report.windowSeconds,
        isQualityPassed = report.isQualityPassed,
        insufficiencyReason = report.insufficiencyReason,
        sd1Ms = report.poincare?.sd1Ms,
        sd2Ms = report.poincare?.sd2Ms,
        sd2Sd1Ratio = report.poincare?.sd2Sd1Ratio,
        algorithmVersion = report.algorithmVersion
    )

    private fun formatSliceRange(startMs: Long, endMs: Long): String {
        fun fmt(ms: Long): String {
            val totalSec = (ms / 1_000L).coerceAtLeast(0L)
            return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
        }
        return "${fmt(startMs)} – ${fmt(endMs)}"
    }

    internal fun computeIntervalStats(validIntervals: List<Double>, adjacentPairs: List<Pair<Double, Double>>): BasicPrvStats? {
        if (validIntervals.size < 2 || adjacentPairs.isEmpty()) return null
        val meanPpi = validIntervals.average()
        val medianPpi = medianOf(validIntervals)
        val hrs = validIntervals.map { BPM_NUMERATOR / it }
        val meanHr = hrs.average()
        val medianHr = medianOf(hrs)
        val sdnn = sampleStd(validIntervals, meanPpi) ?: return null
        val diffs = adjacentPairs.map { (first, second) -> second - first }
        val rmssd = sqrt(diffs.sumOf { it * it } / diffs.size)
        val pnn50 = (diffs.count { abs(it) > PNN50_THRESHOLD_MS } * PERCENT_SCALE / diffs.size).toFloat()

        val sd1 = if (adjacentPairs.size >= 2) {
            val rotatedPerp = diffs.map { it / SQRT_TWO }
            sampleStd(rotatedPerp, rotatedPerp.average())?.toFloat()
        } else {
            null
        }
        val sd2 = if (adjacentPairs.size >= 2) {
            val rotatedLong = adjacentPairs.map { (first, second) -> (first + second - 2.0 * meanPpi) / SQRT_TWO }
            sampleStd(rotatedLong, rotatedLong.average())?.toFloat()
        } else {
            null
        }
        val ratio = if (sd1 != null && sd2 != null && sd1 > 1e-4f) sd2 / sd1 else null

        return BasicPrvStats(
            meanPpiMs = meanPpi.toFloat(),
            medianPpiMs = medianPpi.toFloat(),
            meanHrBpm = meanHr.toFloat(),
            medianHrBpm = medianHr.toFloat(),
            rmssdMs = rmssd.toFloat(),
            sdnnMs = sdnn.toFloat(),
            pnn50Pct = pnn50,
            sd1Ms = sd1,
            sd2Ms = sd2,
            sd2Sd1Ratio = ratio
        )
    }

    private fun buildRawIntervals(peaksMs: LongArray, blockedGapIntervals: List<LongRange> = emptyList()): List<PpiIntervalSample> {
        val result = ArrayList<PpiIntervalSample>(peaksMs.size - 1)
        for (i in 0 until peaksMs.lastIndex) {
            val start = peaksMs[i]
            val end = peaksMs[i + 1]
            val ppi = (end - start).toDouble()
            val spansRawGap = blockedGapIntervals.any { gap -> start < gap.last && end > gap.first }
            val reason = when {
                ppi <= 0.0 -> "non_monotonic_peak"
                spansRawGap -> "raw_signal_gap"
                ppi < MIN_PLAUSIBLE_PPI_MS -> "ppi_below_min"
                ppi > MAX_PLAUSIBLE_PPI_MS -> "ppi_above_max"
                else -> null
            }
            val valid = reason == null
            val hr = if (ppi > 0.0) (BPM_NUMERATOR / ppi).toFloat() else 0f
            result.add(
                PpiIntervalSample(
                    peakIndex = i,
                    startElapsedMs = start,
                    endElapsedMs = end,
                    ppiMs = ppi.toFloat(),
                    hrBpm = hr,
                    isValid = valid,
                    isAdjacentPairStart = false,
                    rejectionReason = reason
                )
            )
        }
        return result
    }

    private fun buildAdjacentPairs(raw: List<PpiIntervalSample>): List<Pair<PpiIntervalSample, PpiIntervalSample>> {
        val pairs = ArrayList<Pair<PpiIntervalSample, PpiIntervalSample>>()
        for (i in 0 until raw.lastIndex) {
            val cur = raw[i]
            val next = raw[i + 1]
            if (cur.isValid && next.isValid && next.peakIndex == cur.peakIndex + 1) {
                pairs.add(cur to next)
            }
        }
        return pairs
    }

    private fun markAdjacentPairStarts(raw: List<PpiIntervalSample>): List<PpiIntervalSample> = raw.mapIndexed { idx, sample ->
        val next = raw.getOrNull(idx + 1)
        val isStart = sample.isValid && next != null && next.isValid && next.peakIndex == sample.peakIndex + 1
        sample.copy(isAdjacentPairStart = isStart)
    }

    private fun evaluateSpectral(
        validIntervals: List<PpiIntervalSample>,
        ppiSeries: List<PpiIntervalSample>,
        startMs: Long,
        endMs: Long,
        coveragePct: Float,
        sdnnMs: Double?,
        maxAllowedGapMs: Long,
        rawMaxDropoutMs: Long
    ): SpectralPrvResult {
        if (validIntervals.size < MIN_PREVIEW_INTERVALS || sdnnMs == null) {
            return SpectralPrvResult(SpectralStatus.INSUFFICIENT_QUALITY, "insufficient_valid_ppi")
        }
        val validDurationMs = (validIntervals.last().endElapsedMs - validIntervals.first().startElapsedMs)
            .coerceAtLeast(0L)
        val totalSpanMs = maxOf(endMs - startMs, validDurationMs)
        val leadingGapMs = (validIntervals.first().startElapsedMs - startMs).coerceAtLeast(0L)
        val trailingGapMs = (endMs - validIntervals.last().endElapsedMs).coerceAtLeast(0L)
        if (totalSpanMs < SPECTRAL_MIN_DURATION_MS ||
            validDurationMs < SPECTRAL_MIN_DURATION_MS - SPECTRAL_BOUNDARY_BEAT_TOLERANCE_MS
        ) {
            return SpectralPrvResult(SpectralStatus.DURATION_BELOW_300S, "duration_below_300s")
        }
        val internalGapMs = maxOf(
            rawMaxDropoutMs,
            leadingGapMs,
            trailingGapMs,
            maxValidGapMs(ppiSeries, validIntervals)
        )
        if (internalGapMs > maxAllowedGapMs) {
            return SpectralPrvResult(SpectralStatus.GAP_EXCEEDED, "gap_exceeded")
        }
        if (coveragePct < SPECTRAL_MIN_COVERAGE_PCT) {
            return SpectralPrvResult(SpectralStatus.INSUFFICIENT_QUALITY, "coverage_below_85pct")
        }
        if (!isStationary(validIntervals, sdnnMs)) {
            return SpectralPrvResult(SpectralStatus.NON_STATIONARY, "non_stationary")
        }
        return computeWelchSpectral(validIntervals)
    }

    private fun maxValidGapMs(allSeries: List<PpiIntervalSample>, valid: List<PpiIntervalSample>): Long {
        var maxGap = 0L
        allSeries.filter { !it.isValid }.forEach { invalid ->
            if (invalid.ppiMs > maxGap) maxGap = invalid.ppiMs.toLong()
        }
        for (i in 0 until valid.lastIndex) {
            val gap = (valid[i + 1].startElapsedMs - valid[i].endElapsedMs).coerceAtLeast(0L)
            if (gap > maxGap) maxGap = gap
        }
        return maxGap
    }

    private fun isStationary(valid: List<PpiIntervalSample>, sdnnMs: Double): Boolean {
        val firstMs = valid.first().endElapsedMs
        val lastMs = valid.last().endElapsedMs
        val spanMs = lastMs - firstMs
        if (spanMs < SPECTRAL_MIN_DURATION_MS - SPECTRAL_BOUNDARY_BEAT_TOLERANCE_MS) return false
        val bucketCount = 5
        val bucketMeans = mutableListOf<Double>()
        for (b in 0 until bucketCount) {
            val lo = firstMs + (spanMs * b) / bucketCount
            val hi = firstMs + (spanMs * (b + 1)) / bucketCount
            val slice = valid.filter { sample ->
                if (b == bucketCount - 1) {
                    sample.endElapsedMs in lo..lastMs
                } else {
                    sample.endElapsedMs in lo until hi
                }
            }
            if (slice.size < MIN_BUCKET_INTERVALS) return false
            bucketMeans.add(slice.map { it.ppiMs.toDouble() }.average())
        }
        val shift = (bucketMeans.max() - bucketMeans.min())
        val denom = sdnnMs.coerceAtLeast(1.0)
        return (shift / denom) <= MAX_STATIONARY_SHIFT_SD_RATIO
    }

    private fun computeWelchSpectral(valid: List<PpiIntervalSample>): SpectralPrvResult {
        val tSec = DoubleArray(valid.size) { idx -> valid[idx].endElapsedMs / MILLIS_PER_SECOND }
        val yPpi = DoubleArray(valid.size) { idx -> valid[idx].ppiMs.toDouble() }
        val uniform = resampleLinear4Hz(tSec, yPpi)
        if (uniform.size < WELCH_NPERSEG) {
            return SpectralPrvResult(SpectralStatus.DURATION_BELOW_300S, "resampled_points_insufficient")
        }

        val hann = DoubleArray(WELCH_NPERSEG) { n -> 0.5 * (1.0 - cos(2.0 * PI * n / WELCH_NPERSEG)) }
        val winSumSq = hann.sumOf { it * it }
        val scale = 1.0 / (RESAMPLE_FS_HZ * winSumSq)
        val halfBins = WELCH_NPERSEG / 2 + 1
        val accPsd = DoubleArray(halfBins)
        var segCount = 0

        val real = DoubleArray(WELCH_NPERSEG)
        val imag = DoubleArray(WELCH_NPERSEG)
        var start = 0
        while (start + WELCH_NPERSEG <= uniform.size) {
            var segMean = 0.0
            for (i in 0 until WELCH_NPERSEG) segMean += uniform[start + i]
            segMean /= WELCH_NPERSEG
            for (i in 0 until WELCH_NPERSEG) {
                real[i] = (uniform[start + i] - segMean) * hann[i]
                imag[i] = 0.0
            }
            fftRadix2(real, imag)
            for (k in 0 until halfBins) {
                val magSq = real[k] * real[k] + imag[k] * imag[k]
                val factor = if (k == 0 || k == halfBins - 1) 1.0 else 2.0
                accPsd[k] += magSq * scale * factor
            }
            segCount++
            start += WELCH_STEP
        }
        if (segCount == 0) {
            return SpectralPrvResult(SpectralStatus.INSUFFICIENT_QUALITY, "zero_welch_segments")
        }
        val df = RESAMPLE_FS_HZ / WELCH_NPERSEG
        val freqs = DoubleArray(halfBins) { k -> k * df }
        val psd = DoubleArray(halfBins) { k -> accPsd[k] / segCount }

        val lfPower = integrateMask(freqs, psd) { f -> f >= LF_MIN_HZ && f < LF_MAX_HZ }
        val hfPower = integrateMask(freqs, psd) { f -> f >= LF_MAX_HZ && f <= HF_MAX_HZ }
        val totalLfHf = lfPower + hfPower
        val lfHfRatio = if (hfPower > 1e-6) (lfPower / hfPower).toFloat() else null
        val lfNu = if (totalLfHf > 1e-6) (lfPower / totalLfHf * PERCENT_SCALE).toFloat() else null
        val hfNu = if (totalLfHf > 1e-6) (hfPower / totalLfHf * PERCENT_SCALE).toFloat() else null

        val bins = freqs.indices
            .filter { freqs[it] <= PSD_EXPORT_MAX_HZ }
            .map { PsdBin(freqs[it].toFloat(), psd[it].toFloat()) }

        return SpectralPrvResult(
            status = SpectralStatus.AVAILABLE,
            reason = null,
            lfPowerMs2 = lfPower.toFloat(),
            hfPowerMs2 = hfPower.toFloat(),
            lfHfRatio = lfHfRatio,
            lfNormalizedNu = lfNu,
            hfNormalizedNu = hfNu,
            psdBins = bins
        )
    }

    private fun resampleLinear4Hz(tSec: DoubleArray, values: DoubleArray): DoubleArray {
        val dt = 1.0 / RESAMPLE_FS_HZ
        val start = tSec.first()
        val end = tSec.last()
        val count = ((end - start) / dt).toInt().coerceAtLeast(0)
        val grid = DoubleArray(count)
        var srcIdx = 0
        for (i in 0 until count) {
            val t = start + i * dt
            while (srcIdx + 1 < tSec.lastIndex && tSec[srcIdx + 1] < t) {
                srcIdx++
            }
            val t0 = tSec[srcIdx]
            val t1 = tSec.getOrElse(srcIdx + 1) { t0 }
            val span = (t1 - t0).takeIf { it > 1e-9 }
            grid[i] = if (span == null) {
                values[srcIdx]
            } else {
                val frac = ((t - t0) / span).coerceIn(0.0, 1.0)
                values[srcIdx] + frac * (values[srcIdx + 1] - values[srcIdx])
            }
        }
        return grid
    }

    private fun integrateMask(freqs: DoubleArray, psd: DoubleArray, predicate: (Double) -> Boolean): Double {
        val indices = freqs.indices.filter { predicate(freqs[it]) }
        if (indices.size < 2) return 0.0
        var area = 0.0
        for (i in 0 until indices.lastIndex) {
            val a = indices[i]
            val b = indices[i + 1]
            area += 0.5 * (psd[a] + psd[b]) * (freqs[b] - freqs[a])
        }
        return area
    }

    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmpR = real[i]
                real[i] = real[j]
                real[j] = tmpR
                val tmpI = imag[i]
                imag[i] = imag[j]
                imag[j] = tmpI
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until half) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val tR = real[i + k + half] * wR - imag[i + k + half] * wI
                    val tI = real[i + k + half] * wI + imag[i + k + half] * wR
                    real[i + k] = uR + tR
                    imag[i + k] = uI + tI
                    real[i + k + half] = uR - tR
                    imag[i + k + half] = uI - tI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun sampleStd(values: List<Double>, mean: Double): Double? {
        if (values.size < 2) return null
        val sumSq = values.sumOf { (it - mean) * (it - mean) }
        return sqrt(sumSq / (values.size - 1))
    }

    private fun medianOf(values: List<Double>): Double {
        val sorted = values.sorted()
        return if (sorted.size % 2 == 0) {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        } else {
            sorted[sorted.size / 2]
        }
    }
}
