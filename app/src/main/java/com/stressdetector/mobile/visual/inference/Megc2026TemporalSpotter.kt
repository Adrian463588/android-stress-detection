package com.stressdetector.mobile.visual.inference

import android.content.Context
import com.stressdetector.mobile.visual.domain.VisualPolicy
import kotlin.math.abs

internal data class SpottedMicroMovement(
    val onsetMs: Long,
    val apexMs: Long,
    val offsetMs: Long,
    val peakAuIntensities: Map<Int, Double>,
    val confidence: Double,
    val label: String,
    val frameIntervalMs: Long,
    val highFpsQualified: Boolean
)

/**
 * Sliding 64-frame temporal spotter (MEGC 2026 protocol) operating over real AU trajectories
 * and normalized facial anchor velocity. Never claims high-FPS micro-expressions below 60 FPS,
 * and fails fast via ModelIntegrityException if neural 1D-TCN weights are explicitly requested.
 */
internal class Megc2026TemporalSpotter(
    private val context: Context? = null,
    private val useNeuralTcn: Boolean = false
) {
    private data class TrajectorySample(
        val timestampMs: Long,
        val auIntensities: Map<Int, Double>,
        val peakAnchorVelocityPerSec: Double,
        val summaryScore: Double
    )

    private val ring = ArrayDeque<TrajectorySample>(WINDOW_SIZE)
    private var lastSpottedApexMs = -1L

    init {
        if (useNeuralTcn) {
            val ctx = context ?: throw ModelIntegrityException("Context diperlukan untuk memuat bobot $MODEL_ID")
            VisualModelManifest.loadVerifiedBytes(ctx, MODEL_ID)
        }
    }

    fun reset() {
        ring.clear()
        lastSpottedApexMs = -1L
    }

    fun pushAndSpot(
        timestampMs: Long,
        auIntensities: Map<Int, Double>,
        peakAnchorVelocityPerSec: Double?,
        effectiveFps: Double?,
        supportsHighSpeedSpotting: Boolean
    ): SpottedMicroMovement? {
        if (auIntensities.isEmpty() || timestampMs <= 0L) return null
        val velocity = peakAnchorVelocityPerSec?.takeIf(Double::isFinite) ?: 0.0
        val auEnergy = auIntensities.values.filter(Double::isFinite).maxOrNull() ?: 0.0
        val score = auEnergy + 0.45 * velocity.coerceIn(0.0, 5.0)
        if (ring.size == WINDOW_SIZE) ring.removeFirst()
        ring.addLast(TrajectorySample(timestampMs, auIntensities, velocity, score))
        if (ring.size < MIN_FRAMES) return null

        val list = ring.toList()
        val baselineScores = list.dropLast(1).map { it.summaryScore }.sorted()
        val medianBase = baselineScores[baselineScores.size / 2]
        val deviations = baselineScores.map { abs(it - medianBase) }.sorted()
        val mad = deviations[deviations.size / 2].coerceAtLeast(MIN_MAD)

        val latest = list.last()
        val zLatest = (latest.summaryScore - medianBase) / (1.4826 * mad)
        if (zLatest < PEAK_Z_THRESHOLD) {
            val peakIdx = list.indices.maxByOrNull { list[it].summaryScore } ?: return null
            if (peakIdx !in 1 until list.lastIndex) return null
            val apex = list[peakIdx]
            if (apex.timestampMs <= lastSpottedApexMs) return null
            val apexZ = (apex.summaryScore - medianBase) / (1.4826 * mad)
            if (apexZ < PEAK_Z_THRESHOLD) return null

            var onsetIdx = peakIdx
            while (onsetIdx > 0 && (list[onsetIdx - 1].summaryScore - medianBase) / (1.4826 * mad) >= ONSET_Z_THRESHOLD) {
                onsetIdx--
            }
            var offsetIdx = peakIdx
            while (offsetIdx < list.lastIndex && (list[offsetIdx + 1].summaryScore - medianBase) / (1.4826 * mad) >= ONSET_Z_THRESHOLD) {
                offsetIdx++
            }
            val onsetMs = list[onsetIdx].timestampMs
            val offsetMs = list[offsetIdx].timestampMs
            val durationMs = offsetMs - onsetMs
            if (durationMs !in VisualPolicy.MIN_BRIEF_SHIFT_MS..VisualPolicy.BRIEF_SHIFT_MAX_MS) return null
            val intervalMs = ((offsetMs - onsetMs) / (offsetIdx - onsetIdx).coerceAtLeast(1)).coerceAtLeast(1L)
            val highFps = supportsHighSpeedSpotting &&
                VisualPolicy.HIGH_FPS_SPOTTING_ENABLED &&
                (effectiveFps ?: 0.0) >= 60.0
            lastSpottedApexMs = apex.timestampMs
            return SpottedMicroMovement(
                onsetMs = onsetMs,
                apexMs = apex.timestampMs,
                offsetMs = offsetMs,
                peakAuIntensities = apex.auIntensities,
                confidence = ((apexZ - ONSET_Z_THRESHOLD) / 5.0).coerceIn(0.15, 0.99),
                label = if (highFps) {
                    "Kandidat gerakan wajah singkat ber-FPS tinggi"
                } else {
                    "Perubahan gerakan wajah singkat (mode standar)"
                },
                frameIntervalMs = intervalMs,
                highFpsQualified = highFps
            )
        }
        return null
    }

    companion object {
        const val MODEL_ID = "megc2026_tcn"
        const val WINDOW_SIZE = 64
        const val MIN_FRAMES = 5
        private const val MIN_MAD = 0.08
        private const val PEAK_Z_THRESHOLD = 3.2
        private const val ONSET_Z_THRESHOLD = 1.6
    }
}
