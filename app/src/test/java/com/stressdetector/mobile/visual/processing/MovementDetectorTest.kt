package com.stressdetector.mobile.visual.processing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovementDetectorTest {
    @Test
    fun requiresContinuousCalibratedEvidenceAndKeepsApex() {
        val detector = MovementDetector(nominalIntervalMs = 50, noiseFloor = 0.01)
        repeat(601) { detector.add(it * 50L, 0.10) }
        assertNull(detector.add(30_050, 0.16))
        assertNull(detector.add(30_100, 0.20))
        assertNull(detector.add(30_150, 0.18))
        assertNull(detector.add(30_200, 0.19))
        assertNull(detector.add(30_250, 0.15))
        val event = detector.add(30_300, 0.11)
        assertEquals(30_050L, event?.onsetMs)
        assertEquals(30_100L, event?.apexMs)
        assertEquals(30_250L, event?.endMs)
        assertEquals(0.20, event?.apexValue ?: 0.0, 0.00001)
    }

    @Test
    fun rejectsDuplicatesAndNeverBridgesMissingSamples() {
        val detector = MovementDetector(nominalIntervalMs = 50, noiseFloor = 0.01)
        repeat(601) { detector.add(it * 50L, 0.10) }
        assertNull(detector.add(30_050, 0.30))
        assertNull(detector.add(30_050, 0.60))
        assertNull(detector.add(30_100, 0.30))
        assertNull(detector.add(30_250, null))
        assertNull(detector.add(30_300, 0.30))
        assertNull(detector.add(30_350, 0.10))
        assertNull(detector.finish())
    }
}
