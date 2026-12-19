package com.stressdetector.mobile.behavioral

object BehavioralClaimGuard {
    const val REQUIRED_EVIDENCE_SOURCE = "face_landmarks"

    private val FORBIDDEN_PATTERNS: List<Pair<String, Regex>> = listOf(
        "lie_detected" to Regex("\\blie\\s+detected\\b", RegexOption.IGNORE_CASE),
        "deception_detected" to Regex("\\bdeception\\s+detected\\b", RegexOption.IGNORE_CASE),
        "truth_score" to Regex("\\btruth\\s+score\\b", RegexOption.IGNORE_CASE),
        "patient_is_lying" to Regex("\\bpatient\\s+is\\s+lying\\b", RegexOption.IGNORE_CASE),
        "verdict_locked" to Regex("\\bverdict\\s+locked\\b", RegexOption.IGNORE_CASE),
        "lie_probability" to Regex("\\blie\\s+probability\\b", RegexOption.IGNORE_CASE),
        "deception_analysis" to Regex("\\bdeception\\s+analysis\\b", RegexOption.IGNORE_CASE),
        "truthful_label" to Regex("\\btruthful\\b", RegexOption.IGNORE_CASE),
        "deceptive_label" to Regex("\\bdeceptive\\b", RegexOption.IGNORE_CASE),
        "fabricated_turtleneck" to Regex("\\bturtleneck\\b", RegexOption.IGNORE_CASE),
        "fabricated_blood_required" to Regex("\\bblood\\s+required\\b", RegexOption.IGNORE_CASE),
        "pseudo_sec_compliant" to Regex("\\bsec\\s+compliant\\b", RegexOption.IGNORE_CASE),
        "ai_reads_emotions" to Regex("\\bai\\s+reads\\s+emotions\\b", RegexOption.IGNORE_CASE),
        "stress_detected_from_face" to Regex("\\bstress\\s+detected\\s+from\\s+face\\b", RegexOption.IGNORE_CASE),
        "eye_contact_proves_engagement" to Regex("\\beye\\s+contact\\s+proves\\s+engagement\\b", RegexOption.IGNORE_CASE),
        "facially_inferred_arousal" to Regex(
            "\\bfacially\\s+inferred\\s+arousal\\b|\\bfacial\\s+arousal\\s+score\\b",
            RegexOption.IGNORE_CASE
        ),
        "behavioral_arousal_cue" to Regex("\\bbehavioral_arousal_cue\\b", RegexOption.IGNORE_CASE),
        "gaze_disengagement" to Regex("\\bgaze_disengagement\\b", RegexOption.IGNORE_CASE),
        "head_aversion" to Regex("\\bhead_aversion\\b", RegexOption.IGNORE_CASE),
        "micro_expression_detected" to Regex("\\bmicro-expression\\s+detected\\b", RegexOption.IGNORE_CASE),
        "au_detected" to Regex("\\bau\\s+detected\\b", RegexOption.IGNORE_CASE),
        "emotion_detected" to Regex("\\bemotion\\s+detected\\b", RegexOption.IGNORE_CASE),
        "unsupported_99_accurate" to Regex("\\b99(?:\\.\\d+)?%\\s+accurate\\b", RegexOption.IGNORE_CASE),
        "fake_precision_deception" to Regex(
            "\\b(?:lie|deception|truth|verdict)\\b[^.\\n]{0,24}\\b9\\d(?:\\.\\d+)?%",
            RegexOption.IGNORE_CASE
        )
    )

    fun scanForbiddenClaims(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return FORBIDDEN_PATTERNS.mapNotNull { (code, pattern) ->
            if (pattern.containsMatchIn(text)) code else null
        }
    }

    fun validateCue(cueCode: String, reviewRequired: Boolean, evidenceSource: String, note: String) {
        require(reviewRequired) { "Visual observation candidate must set reviewRequired = true" }
        require(evidenceSource == REQUIRED_EVIDENCE_SOURCE) {
            "evidenceSource must be $REQUIRED_EVIDENCE_SOURCE"
        }
        val hits = scanForbiddenClaims("$cueCode $note")
        require(hits.isEmpty()) { "Forbidden claim-guard terms detected: $hits" }
    }
}
