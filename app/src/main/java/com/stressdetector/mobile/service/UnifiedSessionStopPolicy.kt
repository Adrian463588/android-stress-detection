package com.stressdetector.mobile.service

internal enum class UnifiedSessionStopDecision {
    STOP_ACTIVE_SESSION,
    CLEAR_ORPHANED_NOTIFICATION_ONLY,
    IGNORE_STALE_FOR_DIFFERENT_ACTIVE_SESSION
}

internal object UnifiedSessionStopPolicy {
    fun decide(
        isServiceStarted: Boolean,
        isEngineSessionActive: Boolean,
        activeSessionId: String?,
        requestedSessionId: String?
    ): UnifiedSessionStopDecision {
        val normalizedActive = activeSessionId?.takeIf(String::isNotBlank)
        val normalizedRequested = requestedSessionId?.takeIf(String::isNotBlank)
        val hasActiveSession = isServiceStarted || isEngineSessionActive
        if (!hasActiveSession) {
            return UnifiedSessionStopDecision.CLEAR_ORPHANED_NOTIFICATION_ONLY
        }
        if (normalizedRequested != null &&
            normalizedActive != null &&
            normalizedRequested != normalizedActive
        ) {
            return UnifiedSessionStopDecision.IGNORE_STALE_FOR_DIFFERENT_ACTIVE_SESSION
        }
        return UnifiedSessionStopDecision.STOP_ACTIVE_SESSION
    }
}
