package com.stressdetector.mobile.visual.processing

import com.stressdetector.mobile.visual.domain.VisualPolicy
import kotlin.math.abs

internal data class MovementEpisode(
    val onsetMs: Long,
    val apexMs: Long,
    val endMs: Long,
    val baseline: Double,
    val apexValue: Double,
    val apexZ: Double,
    val apexAsymmetry: Double? = null,
    val validFrames: Int = VisualPolicy.MIN_FRAMES
)

internal class MovementDetector(
    private val nominalIntervalMs: Long,
    private val noiseFloor: Double,
    private val allowBriefBurst: Boolean = false
) {
    private val samples = mutableListOf<Double>()
    private var calibratedMs = 0L
    private var lastTime: Long? = null
    private var lastValidTime: Long? = null
    private var baseline: Double? = null
    private var scale = noiseFloor
    private var pending: MovementEpisode? = null
    private var validFrames = 0
    var lastZ: Double = 0.0
        private set
    val calibrated: Boolean get() = baseline != null
    val active: MovementEpisode? get() = pending
    val calibrationProgress: Double
        get() = if (calibrated) 1.0 else (calibratedMs.toDouble() / VisualPolicy.CALIBRATION_MS).coerceIn(0.0, 1.0)

    fun add(timeMs: Long, value: Double?, asymmetry: Double? = null): MovementEpisode? {
        val previous = lastTime
        if (previous != null && timeMs <= previous) return null
        val gap = previous?.let { timeMs - it }
        lastTime = timeMs
        val interrupted = value == null || !value.isFinite() || (gap != null && gap > nominalIntervalMs * 2)
        val previousEpisode = if (interrupted) finish() else null
        val lastValid = lastValidTime
        if (lastValid != null && timeMs - lastValid >= VisualPolicy.RESET_GAP_MS) {
            resetBaseline()
            lastValidTime = null
        }
        if (value == null || !value.isFinite()) return previousEpisode
        lastValidTime = timeMs
        val center = baseline
        if (center == null) {
            samples += value
            if (!interrupted && gap != null && lastValid == previous) calibratedMs += gap
            if (calibratedMs >= VisualPolicy.CALIBRATION_MS) calibrate()
            return previousEpisode
        }
        return updateEpisode(timeMs, value, center, asymmetry) ?: previousEpisode
    }

    private fun updateEpisode(timeMs: Long, value: Double, center: Double, asymmetry: Double?): MovementEpisode? {
        val z = abs(value - center) / scale
        lastZ = z
        val candidate = pending
        if (z < VisualPolicy.OFF_Z) return finish()
        if (candidate == null) {
            if (z >= VisualPolicy.ON_Z) {
                pending = MovementEpisode(timeMs, timeMs, timeMs, center, value, z, asymmetry?.takeIf(Double::isFinite), validFrames = 1)
                validFrames = 1
            }
        } else {
            validFrames++
            pending = if (z > candidate.apexZ) {
                candidate.copy(
                    apexMs = timeMs,
                    endMs = timeMs,
                    apexValue = value,
                    apexZ = z,
                    apexAsymmetry = asymmetry?.takeIf(Double::isFinite),
                    validFrames = validFrames
                )
            } else {
                candidate.copy(endMs = timeMs, validFrames = validFrames)
            }
        }
        return null
    }

    fun notifyPaused(): MovementEpisode? {
        val closed = finish()
        lastTime = null
        return closed
    }

    fun notifyResumed(resumeTimeMs: Long) {
        lastTime = resumeTimeMs
        if (baseline != null) {
            lastValidTime = resumeTimeMs
        } else if (lastValidTime != null) {
            lastValidTime = resumeTimeMs
        }
    }

    fun recalibrate() {
        finish()
        resetBaseline()
        lastTime = null
        lastValidTime = null
    }

    fun finish(): MovementEpisode? {
        val accepted = pending?.takeIf { episode ->
            val duration = episode.endMs - episode.onsetMs
            val standard = validFrames >= VisualPolicy.MIN_FRAMES && duration >= VisualPolicy.MIN_DURATION_MS
            val briefBurst = allowBriefBurst &&
                validFrames >= VisualPolicy.BRIEF_SHIFT_MIN_FRAMES &&
                duration in VisualPolicy.MIN_BRIEF_SHIFT_MS..VisualPolicy.BRIEF_SHIFT_MAX_MS &&
                episode.apexZ >= VisualPolicy.BRIEF_SHIFT_ON_Z
            standard || briefBurst
        }
        pending = null
        validFrames = 0
        return accepted
    }

    private fun resetBaseline() {
        baseline = null
        samples.clear()
        calibratedMs = 0
        lastZ = 0.0
    }

    private fun calibrate() {
        val center = median(samples)
        scale = 1.4826 * median(samples.map { abs(it - center) }) + noiseFloor
        baseline = center
        samples.clear()
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2.0
    }
}
