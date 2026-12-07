package com.stressdetector.mobile.visual.processing

import com.stressdetector.mobile.visual.domain.VisualThermalTier

internal object VisualThermalPolicy {
    const val STATUS_NONE = 0
    const val STATUS_LIGHT = 1
    const val STATUS_MODERATE = 2
    const val STATUS_SEVERE = 3
    const val STATUS_CRITICAL = 4
    const val STATUS_EMERGENCY = 5
    const val STATUS_SHUTDOWN = 6

    const val REASON_THERMAL_THROTTLED = "THERMAL_THROTTLED"

    data class ThermalDecision(
        val tier: VisualThermalTier,
        val thermalPaused: Boolean,
        val manualOverrideActive: Boolean
    )

    fun resolve(
        statusCode: Int,
        currentlyThermalPaused: Boolean,
        manualOverrideActive: Boolean
    ): ThermalDecision = when {
        statusCode <= STATUS_LIGHT -> ThermalDecision(
            tier = VisualThermalTier.NOMINAL,
            thermalPaused = false,
            manualOverrideActive = false
        )
        statusCode == STATUS_MODERATE -> ThermalDecision(
            tier = VisualThermalTier.ADAPTIVE_STEP_DOWN,
            thermalPaused = false,
            manualOverrideActive = false
        )
        statusCode == STATUS_SEVERE -> {
            if (currentlyThermalPaused && !manualOverrideActive) {
                ThermalDecision(
                    tier = VisualThermalTier.CRITICAL_PAUSED,
                    thermalPaused = true,
                    manualOverrideActive = false
                )
            } else {
                ThermalDecision(
                    tier = VisualThermalTier.FACE_ONLY,
                    thermalPaused = false,
                    manualOverrideActive = manualOverrideActive
                )
            }
        }
        else -> {
            if (manualOverrideActive) {
                ThermalDecision(
                    tier = VisualThermalTier.FACE_ONLY,
                    thermalPaused = false,
                    manualOverrideActive = true
                )
            } else {
                ThermalDecision(
                    tier = VisualThermalTier.CRITICAL_PAUSED,
                    thermalPaused = true,
                    manualOverrideActive = false
                )
            }
        }
    }
}
