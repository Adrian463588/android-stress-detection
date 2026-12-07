package com.stressdetector.mobile.visual.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Megc2026TemporalSpotterTest {
    @Test
    fun abstainsWhenEmptyAndDowngradesLabelBelow60Fps() {
        val spotter = Megc2026TemporalSpotter()
        assertNull(
            spotter.pushAndSpot(
                timestampMs = 100L,
                auIntensities = emptyMap(),
                peakAnchorVelocityPerSec = 0.0,
                effectiveFps = 30.0,
                supportsHighSpeedSpotting = false
            )
        )

        // Feed neutral baseline for 10 frames (0.3s at ~30fps).
        for (i in 1..10) {
            spotter.pushAndSpot(
                timestampMs = i * 33L,
                auIntensities = mapOf(1 to 0.2, 4 to 0.3),
                peakAnchorVelocityPerSec = 0.05,
                effectiveFps = 30.0,
                supportsHighSpeedSpotting = false
            )
        }

        // Inject sharp 132ms micro-movement burst (onset -> apex -> offset) at 30 FPS.
        val burst = listOf(0.3, 2.8, 4.1, 2.7, 0.3)
        var spotted: SpottedMicroMovement? = null
        burst.forEachIndexed { idx, au4 ->
            val candidate = spotter.pushAndSpot(
                timestampMs = 400L + idx * 33L,
                auIntensities = mapOf(1 to au4 * 0.5, 4 to au4),
                peakAnchorVelocityPerSec = au4 * 0.3,
                effectiveFps = 30.0,
                supportsHighSpeedSpotting = false
            )
            if (candidate != null) spotted = candidate
        }

        val hit = requireNotNull(spotted) { "Spotter should emit onset-apex-offset window after offset settles" }
        assertTrue(hit.onsetMs < hit.apexMs && hit.apexMs <= hit.offsetMs)
        assertFalse(hit.highFpsQualified)
        assertEquals("Perubahan gerakan wajah singkat (mode standar)", hit.label)
        assertNotNull(hit.peakAuIntensities[4])
    }

    @Test
    fun requestingNeuralTcnWithoutVerifiedAssetFailsFast() {
        val failure = runCatching {
            Megc2026TemporalSpotter(context = null, useNeuralTcn = true)
        }.exceptionOrNull()
        assertTrue(failure is ModelIntegrityException)
    }
}
