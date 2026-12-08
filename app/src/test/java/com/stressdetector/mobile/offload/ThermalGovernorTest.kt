package com.stressdetector.mobile.offload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalGovernorTest {
    @Test
    fun `hysteresis prevents flapping and never stops raw capture`() {
        val governor = ThermalGovernor(
            ThermalGovernorConfig(
                degradedEnterStatus = 2,
                captureOnlyEnterStatus = 3,
                degradedExitStatus = 1,
                captureOnlyExitStatus = 2,
                minHoldMs = 15_000L
            )
        )

        val initial = governor.snapshot()
        assertEquals(GovernorMode.NORMAL, initial.mode)
        assertTrue(initial.captureActive)

        val degraded = governor.onThermalStatus(thermalStatusCode = 2, elapsedMs = 10_000L)
        assertEquals(GovernorMode.DEGRADED, degraded.mode)
        assertTrue(degraded.captureActive)
        assertFalse(degraded.localSttEnabled)

        // Cooling within hold window must NOT drop back to NORMAL immediately (hysteresis).
        val held = governor.onThermalStatus(thermalStatusCode = 0, elapsedMs = 18_000L)
        assertEquals(GovernorMode.DEGRADED, held.mode)

        val captureOnly = governor.onThermalStatus(thermalStatusCode = 4, elapsedMs = 20_000L)
        assertEquals(GovernorMode.CAPTURE_ONLY, captureOnly.mode)
        assertTrue(captureOnly.captureActive)
        assertTrue(captureOnly.announcementId.contains("Analisis belum dijalankan"))
        assertEquals(2, captureOnly.history.size)

        // Hold elapsed + cool status steps down cleanly to DEGRADED first.
        val recovered = governor.onThermalStatus(thermalStatusCode = 1, elapsedMs = 40_000L)
        assertEquals(GovernorMode.DEGRADED, recovered.mode)
        assertTrue(recovered.captureActive)
    }
}
