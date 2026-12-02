package com.stressdetector.wear.service

import android.os.SystemClock
import com.stressdetector.shared.SessionCommand
import com.stressdetector.shared.SessionCommandCodec
import com.stressdetector.shared.SessionConfig
import com.stressdetector.shared.SessionIdentity
import com.stressdetector.shared.WearSessionMode

internal sealed interface WatchStartDecision {
    data class Start(val command: SessionCommand, val phoneNodeId: String) : WatchStartDecision
    data object DuplicateActive : WatchStartDecision
    data class ReplaceActive(val command: SessionCommand, val phoneNodeId: String) : WatchStartDecision
    data class Invalid(val reason: String) : WatchStartDecision
}

internal fun resolveWatchStartDecision(current: PpgSessionState?, commandBytes: ByteArray?, replyNodeId: String?): WatchStartDecision {
    val decoded = decodeStartCommand(commandBytes)
    val command = decoded.getOrNull()
        ?: return WatchStartDecision.Invalid("SESSION_START ignored: ${decoded.exceptionOrNull()?.message ?: "invalid command"}")
    val phoneNodeId = command.peerNodeId.ifBlank { replyNodeId.orEmpty() }
    val invalidIdentity = phoneNodeId.isBlank() || (replyNodeId != null && phoneNodeId != replyNodeId)
    return when {
        invalidIdentity -> WatchStartDecision.Invalid("SESSION_START phone identity unavailable")
        command.sessionNonce.isBlank() -> WatchStartDecision.Invalid("SESSION_START ignored: missing session identity")
        current == null -> WatchStartDecision.Start(command, phoneNodeId)
        current.matchesStartCommand(command, phoneNodeId) -> WatchStartDecision.DuplicateActive
        else -> WatchStartDecision.ReplaceActive(command, phoneNodeId)
    }
}

private fun decodeStartCommand(commandBytes: ByteArray?): Result<SessionCommand> = runCatching {
    commandBytes?.takeIf { it.isNotEmpty() }?.let(SessionCommandCodec::decode)
        ?: error("missing session command")
}

private fun PpgSessionState.matchesStartCommand(command: SessionCommand, phoneNodeId: String): Boolean =
    identity.matches(command.sessionIdentity) &&
        generation == command.generation &&
        peerNodeId == phoneNodeId

data class PpgSessionState(
    val sessionId: String,
    val sessionNonce: String = "",
    val protocolVersion: Int = SessionIdentity.CURRENT_PROTOCOL_VERSION,
    val protocolBuildFingerprint: String = SessionIdentity.CURRENT_PROTOCOL_BUILD,
    val mode: WearSessionMode = WearSessionMode.HOME_STRESS,
    val peerNodeId: String = "",
    val generation: Long = 0L,
    val startedAtMillis: Long,
    val startedElapsedRealtimeMillis: Long = startedAtMillis
) {
    val identity: SessionIdentity
        get() = SessionIdentity(sessionId, sessionNonce, protocolVersion)

    fun elapsed(nowElapsedRealtimeMillis: Long = SystemClock.elapsedRealtime()): Long {
        val elapsed = (nowElapsedRealtimeMillis - startedElapsedRealtimeMillis).coerceAtLeast(0L)
        return if (mode == WearSessionMode.HOME_STRESS) {
            elapsed.coerceAtMost(SessionConfig.SESSION_DURATION_MILLIS)
        } else {
            elapsed
        }
    }

    fun isComplete(nowElapsedRealtimeMillis: Long = SystemClock.elapsedRealtime()): Boolean = mode == WearSessionMode.HOME_STRESS &&
        elapsed(nowElapsedRealtimeMillis) >= SessionConfig.SESSION_DURATION_MILLIS
}
