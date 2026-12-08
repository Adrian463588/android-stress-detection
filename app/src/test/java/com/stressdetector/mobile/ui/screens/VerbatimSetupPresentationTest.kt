package com.stressdetector.mobile.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerbatimSetupPresentationTest {
    @Test
    fun defaultSessionNameUsesHumanTimestampFormat() {
        val name = defaultVerbatimSessionName(1_765_200_000_000L)
        assertTrue(name.startsWith("Sesi "))
        assertTrue(name.length > "Sesi ".length)
    }

    @Test
    fun watchReadinessLabelHidesRawHardwareIds() {
        assertEquals("Galaxy Watch · Terhubung", formatWatchReadinessLabel(watchReady = true, monitoringEnabled = true))
        assertEquals(
            "Galaxy Watch · Belum terhubung",
            formatWatchReadinessLabel(watchReady = false, monitoringEnabled = true)
        )
        assertEquals("Galaxy Watch · Nonaktif", formatWatchReadinessLabel(watchReady = false, monitoringEnabled = false))
        assertFalse(formatWatchReadinessLabel(watchReady = true, monitoringEnabled = false).contains("d469"))
    }
}
