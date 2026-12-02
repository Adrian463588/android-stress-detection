package com.stressdetector.mobile.domain

internal object InitialPpgDataTimeoutPolicy {
    // Green uses 300-sample batches at ~25 Hz (~12s) plus Wear Data Layer latency.
    const val INITIAL_DATA_TIMEOUT_MILLIS: Long = 20_000L

    fun hasTimedOutWithoutData(
        elapsedMillis: Long,
        totalGreenSamples: Int,
        totalIrSamples: Int,
        totalRedSamples: Int,
        timeoutMillis: Long = INITIAL_DATA_TIMEOUT_MILLIS
    ): Boolean = elapsedMillis >= timeoutMillis &&
        totalGreenSamples <= 0 &&
        totalIrSamples <= 0 &&
        totalRedSamples <= 0
}
