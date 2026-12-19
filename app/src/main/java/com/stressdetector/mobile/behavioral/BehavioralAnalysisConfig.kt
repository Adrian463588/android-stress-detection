package com.stressdetector.mobile.behavioral

import java.io.InputStream

data class BehavioralQualityThresholds(
    val minFaceConfidence: Double,
    val minLandmarkVisibility: Double,
    val minFaceSizeRatio: Double,
    val maxHeadYawDeg: Double,
    val maxHeadPitchDeg: Double,
    val maxOcclusionProxy: Double,
    val minIlluminationProxy: Double,
    val maxIlluminationProxy: Double,
    val tierExcellent: Double,
    val tierGood: Double,
    val tierLimited: Double
)

data class BehavioralAnalysisConfig(
    val schemaVersion: Int,
    val featureSchemaVersion: String,
    val qualityPolicyVersion: String,
    val visualPolicyVersion: String,
    val claimGuardVersion: String,
    val evidenceSource: String,
    val reviewRequiredDefault: Boolean,
    val landmarkModelId: String,
    val landmarkModelVersion: String,
    val landmarkModelSha256: String,
    val landmarkTopologyId: String,
    val coordinateSpace: String,
    val landmarkCount: Int,
    val landmarkCountFallback: Int,
    val maxFacesAndroid: Int,
    val targetFpsAndroid: Int,
    val lowPowerFpsAndroid: Int,
    val maxClockUncertaintyMs: Long,
    val fullDetectionEveryNFramesAndroid: Int,
    val roiReuseEnabled: Boolean,
    val roiPaddingRatio: Double,
    val windowSeconds: Double,
    val blinkEarThreshold: Double,
    val qualityThresholds: BehavioralQualityThresholds,
    val enableAuModelAndroid: Boolean,
    val blendshapesAreFacsAu: Boolean,
    val gazeP0InferenceEnabled: Boolean,
    val microExpressionP0Enabled: Boolean,
    val recordingDefault: Boolean,
    val videoRecordingDefault: Boolean,
    val rawLandmarksPersistDefault: Boolean,
    val parityToleranceLandmarks: Double,
    val parityToleranceFeatures: Double
) {
    companion object {
        const val ASSET_PATH = "config/behavioral_analysis.yaml"

        fun fromAsset(openAsset: (String) -> InputStream): BehavioralAnalysisConfig {
            val raw = openAsset(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            return fromYaml(raw)
        }

        fun fromYaml(yaml: String): BehavioralAnalysisConfig {
            val flat = parseFlatYaml(yaml)
            val enableAu = flat.bool("enable_au_model_android")
            require(!enableAu) { "P0 invariant violation: enable_au_model_android must be false" }
            val blendshapesAsAu = flat.bool("blendshapes_are_facs_au")
            require(!blendshapesAsAu) { "P0 invariant violation: blendshapes_are_facs_au must be false" }
            val maxFaces = flat.int("max_faces_android")
            require(maxFaces == 1) { "P0 invariant violation: max_faces_android must be 1" }
            val reviewRequired = flat.bool("review_required_default")
            require(reviewRequired) { "P0 invariant violation: review_required_default must be true" }
            val recording = flat.bool("recording_default")
            val videoRecording = flat.bool("video_recording_default")
            val rawLandmarks = flat.bool("raw_landmarks_persist_default")
            require(!recording && !videoRecording && !rawLandmarks) {
                "P0 invariant violation: raw recording/landmark defaults must be false"
            }

            return BehavioralAnalysisConfig(
                schemaVersion = flat.int("schema_version"),
                featureSchemaVersion = flat.str("feature_schema_version"),
                qualityPolicyVersion = flat.str("quality_policy_version"),
                visualPolicyVersion = flat.str("visual_policy_version"),
                claimGuardVersion = flat.str("claim_guard_version"),
                evidenceSource = flat.str("evidence_source"),
                reviewRequiredDefault = reviewRequired,
                landmarkModelId = flat.str("landmark_model_id"),
                landmarkModelVersion = flat.str("landmark_model_version"),
                landmarkModelSha256 = flat.str("landmark_model_sha256"),
                landmarkTopologyId = flat.str("landmark_topology_id"),
                coordinateSpace = flat.str("coordinate_space"),
                landmarkCount = flat.int("landmark_count"),
                landmarkCountFallback = flat.int("landmark_count_fallback"),
                maxFacesAndroid = maxFaces,
                targetFpsAndroid = flat.int("target_fps_android"),
                lowPowerFpsAndroid = flat.int("low_power_fps_android"),
                maxClockUncertaintyMs = flat.str("max_clock_uncertainty_ms").toLong(),
                fullDetectionEveryNFramesAndroid = flat.int("full_detection_every_n_frames_android"),
                roiReuseEnabled = flat.bool("roi_reuse_enabled"),
                roiPaddingRatio = flat.double("roi_padding_ratio"),
                windowSeconds = flat.double("window_seconds"),
                blinkEarThreshold = flat.double("blink_ear_threshold"),
                qualityThresholds = BehavioralQualityThresholds(
                    minFaceConfidence = flat.double("quality_thresholds.min_face_confidence"),
                    minLandmarkVisibility = flat.double("quality_thresholds.min_landmark_visibility"),
                    minFaceSizeRatio = flat.double("quality_thresholds.min_face_size_ratio"),
                    maxHeadYawDeg = flat.double("quality_thresholds.max_head_yaw_deg"),
                    maxHeadPitchDeg = flat.double("quality_thresholds.max_head_pitch_deg"),
                    maxOcclusionProxy = flat.double("quality_thresholds.max_occlusion_proxy"),
                    minIlluminationProxy = flat.double("quality_thresholds.min_illumination_proxy"),
                    maxIlluminationProxy = flat.double("quality_thresholds.max_illumination_proxy"),
                    tierExcellent = flat.double("quality_thresholds.tier_excellent"),
                    tierGood = flat.double("quality_thresholds.tier_good"),
                    tierLimited = flat.double("quality_thresholds.tier_limited")
                ),
                enableAuModelAndroid = enableAu,
                blendshapesAreFacsAu = blendshapesAsAu,
                gazeP0InferenceEnabled = flat.bool("gaze_p0_inference_enabled"),
                microExpressionP0Enabled = flat.bool("micro_expression_p0_enabled"),
                recordingDefault = recording,
                videoRecordingDefault = videoRecording,
                rawLandmarksPersistDefault = rawLandmarks,
                parityToleranceLandmarks = flat.double("parity_tolerance_landmarks"),
                parityToleranceFeatures = flat.double("parity_tolerance_features")
            )
        }

        private fun parseFlatYaml(yaml: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            var section = ""
            yaml.lineSequence().forEach { rawLine ->
                val line = rawLine.substringBefore("#").trimEnd()
                if (line.isBlank() || line.trimStart().startsWith("-")) return@forEach
                val indent = line.indexOfFirst { !it.isWhitespace() }
                val trimmed = line.trim()
                val idx = trimmed.indexOf(':')
                if (idx <= 0) return@forEach
                val key = trimmed.substring(0, idx).trim()
                val value = trimmed.substring(idx + 1).trim()
                if (value.isEmpty()) {
                    if (indent == 0) section = key
                } else {
                    val fullKey = if (indent > 0 && section.isNotEmpty()) "$section.$key" else key
                    if (indent == 0) section = ""
                    result[fullKey] = value
                }
            }
            return result
        }

        private fun Map<String, String>.str(key: String): String = this[key] ?: error("Missing behavioral config key: $key")

        private fun Map<String, String>.int(key: String): Int = str(key).toInt()

        private fun Map<String, String>.double(key: String): Double = str(key).toDouble()

        private fun Map<String, String>.bool(key: String): Boolean = str(key).equals("true", ignoreCase = true)
    }
}
