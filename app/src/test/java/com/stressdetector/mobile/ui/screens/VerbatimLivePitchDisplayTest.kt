package com.stressdetector.mobile.ui.screens

import com.stressdetector.mobile.domain.engine.LivePitchObservation
import com.stressdetector.mobile.domain.engine.LivePitchStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerbatimLivePitchDisplayTest {

    private fun obs(startMs: Long, endMs: Long, hz: Double?): LivePitchObservation = LivePitchObservation(
        sessionId = "s1",
        startOffsetMs = startMs,
        endOffsetMs = endMs,
        frequencyHz = hz,
        status = if (hz != null) LivePitchStatus.AVAILABLE else LivePitchStatus.UNVOICED,
        voicedFrameCount = if (hz != null) 30 else 0,
        frameCount = 50
    )

    @Test
    fun showsWaitingStatusWhenNoVoicedObservationsExist() {
        val state = resolveLivePitchDisplay(
            observations = listOf(obs(0L, 1_000L, null)),
            isPaused = false,
            baselineHz = null
        )
        assertNull(state.displayedHz)
        assertEquals("Menunggu suara", state.statusText)
    }

    @Test
    fun displaysActiveVoicedFrequencyImmediately() {
        val state = resolveLivePitchDisplay(
            observations = listOf(obs(0L, 1_000L, 134.6)),
            isPaused = false,
            baselineHz = null
        )
        assertEquals(134.6, state.displayedHz!!, 0.01)
        assertEquals("F0 aktif", state.statusText)
    }

    @Test
    fun holdsRecentVoicedFrequencyAcrossShortInterWordPause() {
        val state = resolveLivePitchDisplay(
            observations = listOf(
                obs(10_000L, 11_000L, 128.4),
                obs(11_000L, 12_000L, null),
                obs(12_000L, 13_000L, null)
            ),
            isPaused = false,
            baselineHz = null
        )
        assertEquals(128.4, state.displayedHz!!, 0.01)
        assertEquals("Terakhir 0:11", state.statusText)
    }

    @Test
    fun clearsValueDuringSustainedSilenceWithoutMisleadingPreparingLabel() {
        val state = resolveLivePitchDisplay(
            observations = listOf(
                obs(2_000L, 3_000L, 118.2),
                obs(13_000L, 14_000L, null)
            ),
            isPaused = false,
            baselineHz = null
        )
        assertNull(state.displayedHz)
        assertEquals("Hening · terakhir 118 Hz", state.statusText)
    }

    @Test
    fun preservesAttributedBaselineWhenAvailableAndRespectsPausedState() {
        val active = resolveLivePitchDisplay(
            observations = listOf(obs(5_000L, 6_000L, 152.0)),
            isPaused = false,
            baselineHz = 140.0
        )
        assertEquals(152.0, active.displayedHz!!, 0.01)
        assertEquals("Baseline 140 Hz", active.statusText)

        val paused = resolveLivePitchDisplay(
            observations = listOf(obs(5_000L, 6_000L, 152.0)),
            isPaused = true,
            baselineHz = 140.0
        )
        assertNull(paused.displayedHz)
        assertEquals("Dijeda", paused.statusText)
    }
}
