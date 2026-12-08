package com.stressdetector.mobile.offload

/**
 * Seam separating Verbatim+ and post-session analysis execution from local engines (`Phase A O1`).
 */
sealed interface AnalysisBackendTarget {
    data object Local : AnalysisBackendTarget
    data class RemoteDesktop(val peerId: String) : AnalysisBackendTarget
}

enum class AnalysisStageStatus {
    COMPLETED_LOCALLY,
    DEFERRED_CAPTURE_ONLY,
    QUEUED_FOR_DESKTOP,
    DESKTOP_REVISION_READY,
    FAILED
}

data class AnalysisExecutionOutcome(
    val sessionId: String,
    val sourceGeneration: Int,
    val target: AnalysisBackendTarget,
    val status: AnalysisStageStatus,
    val summaryText: String,
    val revision: AnalysisRevisionV1? = null
)

interface AnalysisBackend {
    val target: AnalysisBackendTarget

    suspend fun submitSession(
        sessionId: String,
        generation: Int,
        captureOnly: Boolean,
        runLocalPipeline: suspend () -> String
    ): AnalysisExecutionOutcome
}

class LocalAnalysisBackend : AnalysisBackend {
    override val target: AnalysisBackendTarget = AnalysisBackendTarget.Local

    override suspend fun submitSession(
        sessionId: String,
        generation: Int,
        captureOnly: Boolean,
        runLocalPipeline: suspend () -> String
    ): AnalysisExecutionOutcome {
        if (captureOnly) {
            return AnalysisExecutionOutcome(
                sessionId = sessionId,
                sourceGeneration = generation,
                target = target,
                status = AnalysisStageStatus.DEFERRED_CAPTURE_ONLY,
                summaryText = "Analisis belum dijalankan (mode tangkap saja aktif)."
            )
        }
        val summary = runLocalPipeline()
        return AnalysisExecutionOutcome(
            sessionId = sessionId,
            sourceGeneration = generation,
            target = target,
            status = AnalysisStageStatus.COMPLETED_LOCALLY,
            summaryText = summary
        )
    }
}
