package com.stressdetector.mobile.offload

/**
 * Deterministic thermal governor with hysteresis (`NORMAL -> DEGRADED -> CAPTURE_ONLY`).
 * Audio and Galaxy Watch PPG/temperature capture never stop when heavy analysis is deferred.
 */
enum class GovernorMode {
    NORMAL,
    DEGRADED,
    CAPTURE_ONLY
}

data class ThermalGovernorConfig(
    val degradedEnterStatus: Int = 2,
    val captureOnlyEnterStatus: Int = 3,
    val degradedExitStatus: Int = 1,
    val captureOnlyExitStatus: Int = 2,
    val minHoldMs: Long = 15_000L
)

data class ThermalTransitionEvent(
    val elapsedMs: Long,
    val from: GovernorMode,
    val to: GovernorMode,
    val thermalStatusCode: Int,
    val coverageGapReason: String,
    val userAnnouncementId: String
)

data class GovernorSnapshot(
    val mode: GovernorMode,
    val captureActive: Boolean = true,
    val localSttEnabled: Boolean,
    val localLlmSummaryEnabled: Boolean,
    val visualObservationEnabled: Boolean,
    val announcementId: String,
    val history: List<ThermalTransitionEvent> = emptyList()
)

class ThermalGovernor(
    private val config: ThermalGovernorConfig = ThermalGovernorConfig()
) {
    private var currentMode: GovernorMode = GovernorMode.NORMAL
    private var lastTransitionElapsedMs: Long = Long.MIN_VALUE / 4
    private val transitions = mutableListOf<ThermalTransitionEvent>()

    fun snapshot(): GovernorSnapshot = buildSnapshot(announcementFor(currentMode))

    fun onThermalStatus(thermalStatusCode: Int, elapsedMs: Long): GovernorSnapshot {
        val next = resolveNextMode(thermalStatusCode, elapsedMs)
        if (next != currentMode) {
            val prev = currentMode
            currentMode = next
            lastTransitionElapsedMs = elapsedMs
            transitions.add(
                ThermalTransitionEvent(
                    elapsedMs = elapsedMs,
                    from = prev,
                    to = next,
                    thermalStatusCode = thermalStatusCode,
                    coverageGapReason = gapReasonFor(prev, next, thermalStatusCode),
                    userAnnouncementId = announcementFor(next)
                )
            )
        }
        return buildSnapshot(announcementFor(currentMode))
    }

    private fun resolveNextMode(status: Int, elapsedMs: Long): GovernorMode {
        val holdSatisfied = (elapsedMs - lastTransitionElapsedMs) >= config.minHoldMs
        return when (currentMode) {
            GovernorMode.NORMAL -> when {
                status >= config.captureOnlyEnterStatus -> GovernorMode.CAPTURE_ONLY
                status >= config.degradedEnterStatus -> GovernorMode.DEGRADED
                else -> GovernorMode.NORMAL
            }
            GovernorMode.DEGRADED -> when {
                status >= config.captureOnlyEnterStatus -> GovernorMode.CAPTURE_ONLY
                holdSatisfied && status <= config.degradedExitStatus -> GovernorMode.NORMAL
                else -> GovernorMode.DEGRADED
            }
            GovernorMode.CAPTURE_ONLY -> {
                if (holdSatisfied && status <= config.captureOnlyExitStatus) {
                    GovernorMode.DEGRADED
                } else {
                    GovernorMode.CAPTURE_ONLY
                }
            }
        }
    }

    private fun buildSnapshot(announcement: String): GovernorSnapshot = GovernorSnapshot(
        mode = currentMode,
        captureActive = true,
        localSttEnabled = currentMode == GovernorMode.NORMAL,
        localLlmSummaryEnabled = currentMode == GovernorMode.NORMAL,
        visualObservationEnabled = false,
        announcementId = announcement,
        history = transitions.toList()
    )

    private fun announcementFor(mode: GovernorMode): String = when (mode) {
        GovernorMode.NORMAL -> "Suhu perangkat normal. Perekaman dan analisis lokal berjalan."
        GovernorMode.DEGRADED ->
            "Perangkat hangat: analisis berat diturunkan sementara, rekaman audio & Watch tetap berjalan."
        GovernorMode.CAPTURE_ONLY ->
            "Analisis belum dijalankan karena perangkat panas. Rekaman tetap aman dan dapat dianalisis di komputer."
    }

    private fun gapReasonFor(from: GovernorMode, to: GovernorMode, code: Int): String =
        "THERMAL_${from.name}_TO_${to.name}_CODE_$code"
}
