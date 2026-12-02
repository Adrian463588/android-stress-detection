package com.stressdetector.mobile.signal

import com.stressdetector.shared.PpgType

const val PRV_ALGORITHM_VERSION = "prv-kubios-v1"

enum class PrvWindowKind(val label: String) {
    PREVIEW_60S("Pratinjau 60 dtk"),
    STANDARD_300S("Standar 300 dtk"),
    FULL_SESSION("Sesi penuh"),
    RESTING_300S("Baseline istirahat 5 mnt")
}

enum class SpectralStatus(val code: String) {
    AVAILABLE("available"),
    DURATION_BELOW_300S("duration_below_300s"),
    GAP_EXCEEDED("gap_exceeded"),
    NON_STATIONARY("non_stationary"),
    INSUFFICIENT_QUALITY("insufficient_quality")
}

data class PpiIntervalSample(
    val peakIndex: Int,
    val startElapsedMs: Long,
    val endElapsedMs: Long,
    val ppiMs: Float,
    val hrBpm: Float,
    val isValid: Boolean,
    val isAdjacentPairStart: Boolean,
    val rejectionReason: String? = null
)

data class PoincarePoint(val ppiNMs: Float, val ppiNextMs: Float, val startElapsedMs: Long)

data class PoincareMetrics(val sd1Ms: Float, val sd2Ms: Float, val sd2Sd1Ratio: Float?, val pairCount: Int, val points: List<PoincarePoint>)

data class PsdBin(val frequencyHz: Float, val powerMs2PerHz: Float)

data class SpectralPrvResult(
    val status: SpectralStatus,
    val reason: String? = null,
    val lfPowerMs2: Float? = null,
    val hfPowerMs2: Float? = null,
    val lfHfRatio: Float? = null,
    val lfNormalizedNu: Float? = null,
    val hfNormalizedNu: Float? = null,
    val psdBins: List<PsdBin> = emptyList()
)

data class DetailedPrvReport(
    val channel: PpgType,
    val windowKind: PrvWindowKind,
    val windowLabel: String,
    val rangeStartElapsedMs: Long,
    val rangeEndElapsedMs: Long,
    val windowSeconds: Int,
    val isPreview: Boolean,
    val algorithmVersion: String = PRV_ALGORITHM_VERSION,
    val meanHrBpm: Float? = null,
    val medianHrBpm: Float? = null,
    val meanPpiMs: Float? = null,
    val medianPpiMs: Float? = null,
    val rmssdMs: Float? = null,
    val sdnnMs: Float? = null,
    val pnn50Pct: Float? = null,
    val validIntervalCount: Int = 0,
    val rejectedIntervalCount: Int = 0,
    val totalCandidateCount: Int = 0,
    val validCoveragePct: Float = 0f,
    val isQualityPassed: Boolean = false,
    val insufficiencyReason: String? = null,
    val poincare: PoincareMetrics? = null,
    val spectral: SpectralPrvResult = SpectralPrvResult(
        status = SpectralStatus.INSUFFICIENT_QUALITY,
        reason = "no_data"
    ),
    val ppiSeries: List<PpiIntervalSample> = emptyList()
)
