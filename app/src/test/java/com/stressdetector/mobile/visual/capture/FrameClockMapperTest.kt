package com.stressdetector.mobile.visual.capture

import com.stressdetector.mobile.domain.engine.SessionTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameClockMapperTest {
    @Test
    fun hardwareTimeMapsToSessionAndRejectsPauseReorderAndFuture() {
        var now = 1_000L
        val clock = SessionTimeline.start("fixture", { 0 }, { now })
        val mapper = FrameClockMapper()
        now = 1_120
        val first = mapper.map(1_100_000_000, 1_120_000_000, true)!!
        assertEquals(100L, clock.captureElapsedMillis(first.elapsedNs))
        assertEquals(1L, first.uncertaintyMs)
        assertNull(mapper.map(1_099_000_000, 1_120_000_000, true))
        assertNull(mapper.map(1_130_000_000, 1_120_000_000, true))

        clock.recordPauseStart()
        now = 1_400
        val paused = mapper.map(1_250_000_000, 1_400_000_000, true)!!
        assertNull(clock.captureElapsedMillis(paused.elapsedNs))
        clock.recordPauseEnd()
        now = 1_420
        val resumed = mapper.map(1_410_000_000, 1_420_000_000, true)!!
        assertEquals(410L, clock.captureElapsedMillis(resumed.elapsedNs))
        assertEquals(130L, clock.activeRecordingMillis(410))
    }

    @Test
    fun unknownClockUsesAnOffsetBoundAndNeverClaimsSynchronizedEvidence() {
        val mapper = FrameClockMapper()
        val first = mapper.map(20_000_000, 1_000_000_000, false)!!
        val noisy = mapper.map(40_000_000, 1_050_000_000, false)!!
        assertEquals(1_000_000_000L, first.elapsedNs)
        assertEquals(1_020_000_000L, noisy.elapsedNs)
        assertTrue(first.uncertaintyMs > 100)
        assertTrue(noisy.uncertaintyMs > first.uncertaintyMs)
        assertNull(mapper.map(40_000_000, 1_070_000_000, false))
    }
}
