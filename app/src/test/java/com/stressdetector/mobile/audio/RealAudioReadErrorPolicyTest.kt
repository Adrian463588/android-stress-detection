package com.stressdetector.mobile.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class RealAudioReadErrorPolicyTest {
    @Test
    fun pausedLiveCaptureRetriesInsteadOfFailingOnNegativeRead() {
        val action = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = false,
            allowPause = true,
            capturePaused = true,
            captureActive = true
        )

        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.RETRY_PAUSED, action)
    }

    @Test
    fun inactiveCaptureOrNormalEndStopsCleanly() {
        val stopped = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = false,
            allowPause = true,
            capturePaused = false,
            captureActive = false
        )
        val stoppedWhilePaused = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = false,
            allowPause = true,
            capturePaused = true,
            captureActive = false
        )
        val normalEnd = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = true,
            allowPause = false,
            capturePaused = false,
            captureActive = true
        )

        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.STOP_CLEANLY, stopped)
        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.STOP_CLEANLY, stoppedWhilePaused)
        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.STOP_CLEANLY, normalEnd)
    }

    @Test
    fun activeCaptureNegativeReadWithoutPauseFailsExplicitly() {
        val activeError = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = false,
            allowPause = true,
            capturePaused = false,
            captureActive = true
        )
        val pauseDisallowed = RealAudioIntelligenceEngine.classifyNegativeRead(
            endOfInputIsNormal = false,
            allowPause = false,
            capturePaused = true,
            captureActive = true
        )

        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.FAIL, activeError)
        assertEquals(RealAudioIntelligenceEngine.NegativeReadAction.FAIL, pauseDisallowed)
    }
}
