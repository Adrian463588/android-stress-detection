@file:Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod", "MagicNumber")

package com.stressdetector.mobile.signal

import com.stressdetector.mobile.domain.engine.PrvMetrics
import com.stressdetector.shared.PpgType

/**
 * Extracts quality-gated Pulse Rate Variability (PRV) evidence from peak intervals.
 * Refuses to emit fabricated zero metrics when the beat series fails plausibility gates.
 */
class PrvFeatureExtractor(
    private val minValidIbiRatio: Float = DEFAULT_MIN_VALID_IBI_RATIO,
    private val minIntervalsShortWindow: Int = DEFAULT_MIN_INTERVALS_SHORT,
    private val minIntervalsCanonicalWindow: Int = DEFAULT_MIN_INTERVALS_CANONICAL
) {
    fun extract(
        channel: PpgType,
        values: DoubleArray,
        peaks: IntArray,
        samplingRateHz: Double,
        windowSeconds: Int,
        isSqaValid: Boolean
    ): PrvMetrics {
        if (!isSqaValid || windowSeconds < MIN_PRV_WINDOW_SECONDS || samplingRateHz <= 0.0) {
            val reason = if (!isSqaValid) "sqa_failed" else "window_too_short"
            return PrvMetrics(channel = channel, windowSeconds = windowSeconds, isQualityPassed = false, insufficiencyReason = reason)
        }
        val candidateCount = (peaks.size - 1).coerceAtLeast(0)
        val validIntervals = mutableListOf<Double>()
        val adjacentPairs = mutableListOf<Pair<Double, Double>>()
        var previousValidPeakIndex: Int? = null

        for (index in 0 until peaks.lastIndex) {
            val intervalMs = (peaks[index + 1] - peaks[index]) * 1_000.0 / samplingRateHz
            if (intervalMs in MIN_PLAUSIBLE_PPI_MS..MAX_PLAUSIBLE_PPI_MS) {
                if (previousValidPeakIndex == index && validIntervals.isNotEmpty()) {
                    adjacentPairs.add(validIntervals.last() to intervalMs)
                }
                validIntervals.add(intervalMs)
                previousValidPeakIndex = index + 1
            }
        }

        val ratio = if (candidateCount > 0) validIntervals.size.toFloat() / candidateCount else 0f
        val requiredIntervals = if (windowSeconds >= CANONICAL_WINDOW_SECONDS) minIntervalsCanonicalWindow else minIntervalsShortWindow
        val stats = if (validIntervals.size >= requiredIntervals && ratio >= minValidIbiRatio && adjacentPairs.isNotEmpty()) {
            ClinicalPrvAnalyzer.computeIntervalStats(validIntervals, adjacentPairs)
        } else {
            null
        }
        return if (stats == null) {
            PrvMetrics(
                channel = channel,
                validIbiCount = validIntervals.size,
                candidateIbiCount = candidateCount,
                validIbiRatio = ratio,
                windowSeconds = windowSeconds,
                isQualityPassed = false,
                insufficiencyReason = "insufficient_valid_ppi"
            )
        } else {
            val ampMedian = computeTroughToPeakMedian(values, peaks, samplingRateHz)

            PrvMetrics(
                channel = channel,
                rmssdMs = stats.rmssdMs,
                sdnnMs = stats.sdnnMs,
                pnn50Pct = stats.pnn50Pct,
                meanPpiMs = stats.meanPpiMs,
                medianPpiMs = stats.medianPpiMs,
                pulseAmplitudeMedian = ampMedian,
                validIbiCount = validIntervals.size,
                candidateIbiCount = candidateCount,
                validIbiRatio = ratio,
                windowSeconds = windowSeconds,
                isQualityPassed = true,
                sd1Ms = stats.sd1Ms,
                sd2Ms = stats.sd2Ms,
                sd2Sd1Ratio = stats.sd2Sd1Ratio
            )
        }
    }

    private fun computeTroughToPeakMedian(values: DoubleArray, peaks: IntArray, samplingRateHz: Double): Float? {
        if (values.isEmpty() || peaks.isEmpty()) return null
        val lookbackSamples = (samplingRateHz * TROUGH_LOOKBACK_SECONDS).toInt().coerceAtLeast(2)
        val amplitudes = peaks.asList().mapNotNull { peakIndex ->
            if (peakIndex !in values.indices || !values[peakIndex].isFinite()) return@mapNotNull null
            val start = (peakIndex - lookbackSamples).coerceAtLeast(0)
            var trough = values[peakIndex]
            for (idx in start until peakIndex) {
                val sample = values[idx]
                if (sample.isFinite() && sample < trough) trough = sample
            }
            (values[peakIndex] - trough).takeIf { it.isFinite() && it > 0.0 }
        }.sorted()
        return if (amplitudes.isEmpty()) {
            null
        } else if (amplitudes.size % 2 == 0) {
            ((amplitudes[amplitudes.size / 2 - 1] + amplitudes[amplitudes.size / 2]) / 2.0).toFloat()
        } else {
            amplitudes[amplitudes.size / 2].toFloat()
        }
    }

    companion object {
        const val MIN_PRV_WINDOW_SECONDS = 10
        const val CANONICAL_WINDOW_SECONDS = 30
        const val DEFAULT_MIN_VALID_IBI_RATIO = 0.70f
        const val DEFAULT_MIN_INTERVALS_SHORT = 5
        const val DEFAULT_MIN_INTERVALS_CANONICAL = 10
        const val MIN_PLAUSIBLE_PPI_MS = 300.0
        const val MAX_PLAUSIBLE_PPI_MS = 1500.0
        const val PNN50_THRESHOLD_MS = 50.0
        private const val TROUGH_LOOKBACK_SECONDS = 0.40
    }
}
