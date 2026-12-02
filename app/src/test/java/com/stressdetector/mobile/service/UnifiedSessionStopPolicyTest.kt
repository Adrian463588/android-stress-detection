package com.stressdetector.mobile.service

import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedSessionStopPolicyTest {

    @Test
    fun decideStopsActiveSessionWhenSessionIdMatches() {
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = true,
            isEngineSessionActive = true,
            activeSessionId = "session-a",
            requestedSessionId = "session-a"
        )
        assertEquals(UnifiedSessionStopDecision.STOP_ACTIVE_SESSION, decision)
    }

    @Test
    fun decideStopsActiveSessionWhenRequestedSessionIdIsOmitted() {
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = false,
            isEngineSessionActive = true,
            activeSessionId = "session-a",
            requestedSessionId = null
        )
        assertEquals(UnifiedSessionStopDecision.STOP_ACTIVE_SESSION, decision)
    }

    @Test
    fun decideIgnoresStaleNotificationForDifferentActiveSession() {
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = true,
            isEngineSessionActive = true,
            activeSessionId = "session-new",
            requestedSessionId = "session-old"
        )
        assertEquals(UnifiedSessionStopDecision.IGNORE_STALE_FOR_DIFFERENT_ACTIVE_SESSION, decision)
    }

    @Test
    fun decideClearsOrphanedNotificationWhenNoSessionIsActive() {
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = false,
            isEngineSessionActive = false,
            activeSessionId = null,
            requestedSessionId = "session-crashed"
        )
        assertEquals(UnifiedSessionStopDecision.CLEAR_ORPHANED_NOTIFICATION_ONLY, decision)
    }

    @Test
    fun decideTreatsBlankRequestedSessionIdAsUnscopedStop() {
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = true,
            isEngineSessionActive = true,
            activeSessionId = "session-a",
            requestedSessionId = "   "
        )
        assertEquals(UnifiedSessionStopDecision.STOP_ACTIVE_SESSION, decision)
    }
}
