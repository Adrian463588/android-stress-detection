package com.stressdetector.mobile.visual.domain

enum class VisualRole { CLIENT, CLINICIAN }

enum class VisualLens { FRONT, BACK }

enum class VisualModality { FACE, BODY }

enum class VisualTemporalClass { STANDARD_MOVEMENT, BRIEF_FACIAL_SHIFT, MICRO_EXPRESSION_CANDIDATE }

enum class VisualPipelineState {
    IDLE,
    PREPARING,
    CALIBRATING,
    RUNNING,
    PAUSED,
    LIMITED_QUALITY,
    THERMAL_LIMITED,
    THERMAL_ADAPTIVE,
    THERMAL_PAUSED,
    STOPPED
}

enum class VisualThermalTier(
    val faceMinIntervalMs: Long,
    val poseMinIntervalMs: Long,
    val poseEnabled: Boolean,
    val cameraSuspended: Boolean
) {
    NOMINAL(faceMinIntervalMs = 50L, poseMinIntervalMs = 100L, poseEnabled = true, cameraSuspended = false),
    ADAPTIVE_STEP_DOWN(faceMinIntervalMs = 100L, poseMinIntervalMs = 200L, poseEnabled = true, cameraSuspended = false),
    FACE_ONLY(faceMinIntervalMs = 165L, poseMinIntervalMs = Long.MAX_VALUE, poseEnabled = false, cameraSuspended = false),
    CRITICAL_PAUSED(faceMinIntervalMs = Long.MAX_VALUE, poseMinIntervalMs = Long.MAX_VALUE, poseEnabled = false, cameraSuspended = true)
}

enum class VisualEngineProfile(val label: String) {
    LIBREFACE_2_FAST("LibreFace 2.0 + MoveNet Lightning"),
    LIBREFACE_2_THUNDER("LibreFace 2.0 + MoveNet Thunder"),
    MEDIAPIPE_LIGHTWEIGHT("MediaPipe Ringan"),
    OPENFACE_3_MULTITASK("OpenFace 3.0 (Eksternal)"),
    CONSENSUS_CALIBRATED("Konsensus Py-Feat (Eksternal)")
}

data class VisualCoverageGap(
    val modality: VisualModality,
    val reason: String,
    val startElapsedMs: Long,
    val endElapsedMs: Long? = null
)

enum class VisualBehavioralState {
    BASELINE_CALIBRATING,
    NEUTRAL_BASELINE,
    AUTONOMIC_AROUSAL_SHIFT,
    PACIFYING_SELF_SOOTHE,
    MIXED_SHIFT
}

enum class VisualBlockingZone {
    UPPER_BODY_TORSO,
    HEAD_NECK,
    HAND_FINGER,
    LOWER_BODY,
    OBJECT_OCCLUSION_PROXY
}

enum class VisualPacifyingGesture {
    NECK_MANIPULATION,
    HEAD_RUBBING,
    FACE_TOUCHING,
    NOSE_TOUCHING,
    EYE_RUBBING
}

data class VisualRoiLock(val centerX: Float, val centerY: Float, val radius: Float = 0.28f)

data class VisualRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class VisualConfig(
    val role: VisualRole,
    val face: Boolean,
    val body: Boolean,
    val lens: VisualLens = VisualLens.FRONT,
    val engineProfile: VisualEngineProfile = VisualEngineProfile.LIBREFACE_2_FAST
) {
    init {
        require(face || body)
    }
}

enum class VisualFeature(
    val unit: String,
    val noiseFloor: Double,
    val modality: VisualModality,
    val anatomicalRef: String,
    val bilateral: Boolean = false
) {
    BROW_MOVEMENT("score", 0.025, VisualModality.FACE, "Proxy AU1 · browInnerUp"),
    BROW_OUTER_RAISE("score", 0.025, VisualModality.FACE, "Proxy AU2 · browOuterUp L/R", bilateral = true),
    BROW_LOWER("score", 0.025, VisualModality.FACE, "Proxy AU4 · browDown L/R", bilateral = true),
    BROW_TENSION_COMPOSITE("score", 0.030, VisualModality.FACE, "Proxy AU1+AU2+AU4 · ketegangan alis"),
    EYE_BLINK_TIGHTEN("score", 0.030, VisualModality.FACE, "Proxy AU7/45 · eyeSquint/Blink L/R", bilateral = true),
    LIP_CORNER_PULL("score", 0.025, VisualModality.FACE, "Proxy AU12 · mouthSmile L/R", bilateral = true),
    LIP_DIMPLER("score", 0.025, VisualModality.FACE, "Proxy AU14 · mouthDimple L/R", bilateral = true),
    LIP_CORNER_DEPRESS("score", 0.025, VisualModality.FACE, "Proxy AU15 · mouthFrown L/R", bilateral = true),
    LIP_STRETCH("score", 0.025, VisualModality.FACE, "Proxy AU20 · mouthStretch L/R", bilateral = true),
    LIP_PRESS_TIGHTEN("score", 0.025, VisualModality.FACE, "Proxy AU23/24 · mouthPress L/R", bilateral = true),
    JAW_OPEN("score", 0.025, VisualModality.FACE, "Proxy AU25/26 · jawOpen"),
    HEAD_YAW("degrees", 3.0, VisualModality.FACE, "Orientasi kepala · yaw"),
    HEAD_PITCH("degrees", 3.0, VisualModality.FACE, "Orientasi kepala · pitch"),
    HEAD_ROLL("degrees", 2.5, VisualModality.FACE, "Orientasi kepala · roll"),
    GAZE_HORIZONTAL("score", 0.045, VisualModality.FACE, "Proxy arah pandang horizontal · eyeLookIn/Out L/R", bilateral = true),
    GAZE_VERTICAL("score", 0.045, VisualModality.FACE, "Proxy arah pandang vertikal · eyeLookUp/Down L/R", bilateral = true),
    SHOULDER_TILT("degrees", 2.0, VisualModality.BODY, "BAP · kemiringan bahu"),
    SHOULDER_ELEVATION("ratio", 0.035, VisualModality.BODY, "BAP · elevasi bahu"),
    TORSO_LEAN("degrees", 2.5, VisualModality.BODY, "BAP · kemiringan torso"),
    BODY_ORIENTATION("degrees", 4.0, VisualModality.BODY, "BAP · orientasi rotasi bahu (yaw)"),
    HAND_ACTIVITY("ratio", 0.050, VisualModality.BODY, "BAP · perpindahan tangan"),
    SELF_CONTACT_PROXIMITY("score", 0.040, VisualModality.BODY, "BAP · kedekatan tangan ke wajah"),
    BLOCKING_BEHAVIOR("score", 0.10, VisualModality.BODY, "BAP · postur penghalang (blocking)"),
    PACIFYING_GESTURE("score", 0.10, VisualModality.BODY, "BAP · gestur menenangkan diri (self-adaptor)")
}

data class VisualPoint(val x: Float, val y: Float)

data class VisualOverlaySnapshot(
    val nose: VisualPoint? = null,
    val leftEye: VisualPoint? = null,
    val rightEye: VisualPoint? = null,
    val mouthLeft: VisualPoint? = null,
    val mouthRight: VisualPoint? = null,
    val leftShoulder: VisualPoint? = null,
    val rightShoulder: VisualPoint? = null,
    val leftWrist: VisualPoint? = null,
    val rightWrist: VisualPoint? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val glabella: VisualPoint? = null,
    val leftBrow: VisualPoint? = null,
    val rightBrow: VisualPoint? = null,
    val chin: VisualPoint? = null,
    val leftElbow: VisualPoint? = null,
    val rightElbow: VisualPoint? = null,
    val leftHip: VisualPoint? = null,
    val rightHip: VisualPoint? = null,
    val leftKnee: VisualPoint? = null,
    val rightKnee: VisualPoint? = null,
    val faceBox: VisualRect? = null
)

enum class VisualQuality {
    PREPARING,
    CALIBRATING,
    VALID,
    NO_TARGET,
    MULTIPLE_TARGETS,
    OBSCURED,
    CLOCK,
    PAUSED,
    THERMAL,
    UNAVAILABLE,
    STOPPED
}

enum class VisualEventKind {
    STARTED,
    OBSERVATION,
    GAP,
    CANDIDATE_OPENED,
    CANDIDATE_UPDATED,
    CANDIDATE_CLOSED,
    PAUSED,
    RESUMED,
    BASELINE_RESET,
    STOPPED
}

enum class VisualDecision { PENDING, CONFIRMED, DISMISSED }

internal data class VisualFrame(
    val rawTimestampNs: Long,
    val receivedAtElapsedNs: Long,
    val realtimeClock: Boolean,
    val quality: VisualQuality,
    val values: Map<VisualFeature, Double> = emptyMap(),
    val asymmetries: Map<VisualFeature, Double> = emptyMap(),
    val faceRan: Boolean = true,
    val poseRan: Boolean = true,
    val headYawDeg: Double? = null,
    val headPitchDeg: Double? = null,
    val headRollDeg: Double? = null,
    val blinkScore: Double? = null,
    val handsVisible: Boolean = false,
    val torsoVisible: Boolean = false,
    val overlay: VisualOverlaySnapshot? = null,
    val peakAnchorVelocityPerSec: Double? = null,
    val blockingZone: VisualBlockingZone? = null,
    val blockingScore: Double? = null,
    val pacifyingGesture: VisualPacifyingGesture? = null,
    val pacifyingScore: Double? = null,
    val lowerBodyVisible: Boolean = false,
    val liveAuIntensities: Map<Int, Double> = emptyMap(),
    val liveAuPresences: Map<Int, Double> = emptyMap(),
    val auBackendLabel: String = "MediaPipe",
    val poseBackendLabel: String = "MoveNet Lightning INT8",
    val engineNotice: String? = null
)

data class VisualEvidence(
    val kind: VisualEventKind,
    val elapsedMs: Long,
    val endMs: Long,
    val role: VisualRole,
    val generation: Long,
    val targetEpoch: Long,
    val quality: VisualQuality,
    val feature: VisualFeature? = null,
    val captureElapsedNs: Long? = null,
    val rawTimestampNs: Long? = null,
    val clockUncertaintyMs: Long? = null,
    val detectedAtElapsedMs: Long = endMs,
    val apexMs: Long? = null,
    val baseline: Double? = null,
    val observed: Double? = null,
    val robustZ: Double? = null,
    val samples: Int? = null,
    val config: VisualConfig? = null,
    val audioOffsetMs: Long? = null,
    val sequence: Long = 0L,
    val candidateKey: String? = null,
    val schemaVersion: Int = 1,
    val policyVersion: String = VisualPolicy.VERSION,
    val policyHash: String = VisualPolicy.sha256,
    val faceModelHash: String = VisualPolicy.FACE_SHA256,
    val poseModelHash: String = VisualPolicy.POSE_SHA256,
    val asymmetry: Double? = null,
    val durationMs: Long? = null,
    val riseToApexMs: Long? = null,
    val temporalClass: VisualTemporalClass? = null,
    val confidence: Double? = null,
    val blockingZone: VisualBlockingZone? = null,
    val pacifyingGesture: VisualPacifyingGesture? = null,
    val behavioralState: VisualBehavioralState? = null,
    val peakVelocityPerSec: Double? = null,
    val gapModality: VisualModality? = null,
    val gapReason: String? = null
)

data class VisualReview(val decision: VisualDecision, val note: String, val updatedAtUtcMs: Long)

data class VisualReviewRevision(
    val revision: Long,
    val decision: VisualDecision,
    val note: String,
    val updatedAtUtcMs: Long
)

data class VisualRecord(
    val id: String,
    val evidence: VisualEvidence,
    val review: VisualReview? = null,
    val reviewHistory: List<VisualReviewRevision> = emptyList()
)

object VisualPolicy {
    const val VERSION = "multimodal-behavior-v4"
    const val FACE_SHA256 = "64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff"
    const val POSE_SHA256 = "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a"
    const val MAX_SYNC_UNCERTAINTY_MS = 100L
    internal const val ON_Z = 3.5
    internal const val OFF_Z = 2.0
    internal const val CALIBRATION_MS = 30_000L
    internal const val RESET_GAP_MS = 5_000L
    internal const val MIN_DURATION_MS = 200L
    internal const val MIN_BRIEF_SHIFT_MS = 40L
    internal const val BRIEF_SHIFT_ON_Z = 4.0
    internal const val BRIEF_SHIFT_MIN_FRAMES = 2
    internal const val BRIEF_SHIFT_MAX_MS = 500L
    internal const val HIGH_FPS_MICRO_MIN_FRAMES = 5
    internal const val MIN_FRAMES = 3
    val sha256: String by lazy {
        val values = listOf(
            VERSION,
            ON_Z,
            OFF_Z,
            CALIBRATION_MS,
            RESET_GAP_MS,
            MIN_DURATION_MS,
            MIN_BRIEF_SHIFT_MS,
            BRIEF_SHIFT_ON_Z,
            BRIEF_SHIFT_MIN_FRAMES,
            BRIEF_SHIFT_MAX_MS,
            MIN_FRAMES
        ) + VisualFeature.entries.map { "${it.name}=${it.noiseFloor}:${it.modality.name}" }
        java.security.MessageDigest.getInstance("SHA-256").digest(values.joinToString("|").toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
    const val FACS_AU_ENABLED = false
    const val HIGH_FPS_SPOTTING_ENABLED = false
    const val RESEARCH_VIDEO_ENABLED = false
}
