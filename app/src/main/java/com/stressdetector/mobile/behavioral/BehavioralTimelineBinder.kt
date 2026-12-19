package com.stressdetector.mobile.behavioral

data class BehavioralTimelineUiState(
    val interactionState: VisualInteractionState,
    val statusLabel: String,
    val qualityTier: QualityTier,
    val failureCode: BehavioralFailureCode? = null,
    val effectiveFpsCap: Int,
    val lowPowerMode: Boolean,
    val recordingConsented: Boolean,
    val summary: VisualFeatureSummary? = null,
    val reviewRequired: Boolean = true,
    val evidenceSource: String = BehavioralClaimGuard.REQUIRED_EVIDENCE_SOURCE
)

/** Binds lightweight observable geometry into existing Verbatim+ Live Monitor (no 6th tab). */
class BehavioralTimelineBinder(private val config: BehavioralAnalysisConfig) {
    fun bindState(
        quality: FacialQualityAssessment,
        summary: VisualFeatureSummary?,
        lowPowerMode: Boolean,
        recordingConsented: Boolean
    ): BehavioralTimelineUiState {
        val fpsCap = if (lowPowerMode) config.lowPowerFpsAndroid else config.targetFpsAndroid
        if (!quality.isUsable) {
            val code = quality.failureCode ?: BehavioralFailureCode.INSUFFICIENT_VISUAL_SIGNAL
            val (state, label) = when (code) {
                BehavioralFailureCode.MULTIPLE_FACES ->
                    VisualInteractionState.MULTIPLE_FACES to "MULTIPLE_FACES · Posisikan satu wajah saja"
                BehavioralFailureCode.CAMERA_UNAVAILABLE ->
                    VisualInteractionState.CAMERA_UNAVAILABLE to "CAMERA_UNAVAILABLE · Kamera tidak tersedia"
                BehavioralFailureCode.MODEL_UNAVAILABLE ->
                    VisualInteractionState.MODEL_UNAVAILABLE to "MODEL_UNAVAILABLE · Model belum tersedia"
                else ->
                    VisualInteractionState.INSUFFICIENT_SIGNAL to "INSUFFICIENT_VISUAL_SIGNAL · Perlu pencahayaan lebih jelas"
            }
            return BehavioralTimelineUiState(
                interactionState = state,
                statusLabel = label,
                qualityTier = quality.qualityTier,
                failureCode = code,
                effectiveFpsCap = fpsCap,
                lowPowerMode = lowPowerMode,
                recordingConsented = recordingConsented,
                summary = null
            )
        }
        val state = if (quality.qualityTier == QualityTier.LIMITED) {
            VisualInteractionState.LIMITED_QUALITY
        } else {
            VisualInteractionState.TRACKING
        }
        val status = "Facial movement observation (${quality.qualityTier.name.lowercase()}) · Needs human review"
        BehavioralClaimGuard.validateCue(
            cueCode = "FACIAL_MOVEMENT_CHANGE_CANDIDATE",
            reviewRequired = true,
            evidenceSource = config.evidenceSource,
            note = status
        )
        return BehavioralTimelineUiState(
            interactionState = state,
            statusLabel = status,
            qualityTier = quality.qualityTier,
            failureCode = null,
            effectiveFpsCap = fpsCap,
            lowPowerMode = lowPowerMode,
            recordingConsented = recordingConsented,
            summary = summary
        )
    }
}
