package com.stressdetector.wear.service

import com.stressdetector.shared.SessionCommand
import com.stressdetector.shared.SessionCommandCodec
import com.stressdetector.shared.SessionConfig
import com.stressdetector.shared.WearSessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PpgSessionControllerTest {
    @Test
    fun clampsElapsedToFiveMinutes() {
        val session = PpgSessionState("s1", startedAtMillis = 1000L)

        assertEquals(SessionConfig.SESSION_DURATION_MILLIS, session.elapsed(1000L + SessionConfig.SESSION_DURATION_MILLIS + 1))
    }

    @Test
    fun completesAtFiveMinutes() {
        val session = PpgSessionState("s1", startedAtMillis = 1000L)

        assertFalse(session.isComplete(1000L + SessionConfig.SESSION_DURATION_MILLIS - 1))
        assertTrue(session.isComplete(1000L + SessionConfig.SESSION_DURATION_MILLIS))
    }

    @Test
    fun verbatimElapsedPassesFiveMinutesWithoutClamping() {
        val session = PpgSessionState(
            sessionId = "s1",
            mode = WearSessionMode.VERBATIM_AROUSAL,
            startedAtMillis = 1000L
        )

        assertEquals(
            SessionConfig.SESSION_DURATION_MILLIS + 1_000L,
            session.elapsed(1000L + SessionConfig.SESSION_DURATION_MILLIS + 1_000L)
        )
        assertFalse(session.isComplete(1000L + SessionConfig.SESSION_DURATION_MILLIS + 1_000L))
    }

    @Test
    fun duplicateStartIsIgnoredWhileDifferentSessionSupersedesActiveWatchSession() {
        val current = PpgSessionState(
            sessionId = "verbatim-old",
            sessionNonce = "nonce-old",
            mode = WearSessionMode.VERBATIM_AROUSAL,
            peerNodeId = "phone-1",
            generation = 1L,
            startedAtMillis = 1000L
        )
        val duplicateBytes = SessionCommandCodec.encode(
            SessionCommand(
                sessionId = "verbatim-old",
                mode = WearSessionMode.VERBATIM_AROUSAL,
                sessionNonce = "nonce-old",
                peerNodeId = "phone-1",
                generation = 1L
            )
        )
        val replacementBytes = SessionCommandCodec.encode(
            SessionCommand(
                sessionId = "home-new",
                mode = WearSessionMode.HOME_STRESS,
                sessionNonce = "nonce-new",
                peerNodeId = "phone-1",
                generation = 2L
            )
        )

        assertTrue(resolveWatchStartDecision(current, duplicateBytes, "phone-1") is WatchStartDecision.DuplicateActive)
        val replaceDecision = resolveWatchStartDecision(current, replacementBytes, "phone-1")
        assertTrue(replaceDecision is WatchStartDecision.ReplaceActive)
        assertEquals("home-new", (replaceDecision as WatchStartDecision.ReplaceActive).command.sessionId)
        assertTrue(resolveWatchStartDecision(null, replacementBytes, "phone-1") is WatchStartDecision.Start)
        assertTrue(resolveWatchStartDecision(current, byteArrayOf(), "phone-1") is WatchStartDecision.Invalid)
    }
}
