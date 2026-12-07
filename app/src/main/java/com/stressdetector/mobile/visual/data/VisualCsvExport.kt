package com.stressdetector.mobile.visual.data

import com.google.gson.Gson
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualPolicy
import com.stressdetector.mobile.visual.domain.VisualRecord
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object VisualCsvExport {
    fun write(output: OutputStream, records: List<VisualRecord>) {
        val events = records.filter { it.evidence.kind == VisualEventKind.CANDIDATE_CLOSED }
        val quality = records.filter {
            it.evidence.kind == VisualEventKind.GAP ||
                it.evidence.kind == VisualEventKind.OBSERVATION ||
                it.evidence.kind == VisualEventKind.RESUMED ||
                it.evidence.kind == VisualEventKind.BASELINE_RESET
        }
        val files = linkedMapOf(
            "visual_events.csv" to buildString {
                appendLine(
                    "evidence_id,role,feature,anatomical_ref,onset_ms,apex_ms,end_ms,duration_ms," +
                        "rise_to_apex_ms,unit,baseline,apex,robust_z,confidence,asymmetry,temporal_class," +
                        "blocking_zone,pacifying_gesture,behavioral_state,peak_velocity_per_sec,clock_uncertainty_ms,review"
                )
                events.forEach { record ->
                    val e = record.evidence
                    val duration = e.durationMs ?: (e.endMs - e.elapsedMs).coerceAtLeast(0L)
                    val rise = e.riseToApexMs ?: e.apexMs?.let { (it - e.elapsedMs).coerceAtLeast(0L) }
                    appendLine(
                        row(
                            record.id,
                            e.role,
                            e.feature,
                            e.feature?.anatomicalRef,
                            e.elapsedMs,
                            e.apexMs,
                            e.endMs,
                            duration,
                            rise,
                            e.feature?.unit,
                            e.baseline,
                            e.observed,
                            e.robustZ,
                            e.confidence,
                            e.asymmetry,
                            e.temporalClass,
                            e.blockingZone,
                            e.pacifyingGesture,
                            e.behavioralState,
                            e.peakVelocityPerSec,
                            e.clockUncertaintyMs,
                            record.review?.decision
                        )
                    )
                }
            },
            "visual_quality.csv" to buildString {
                appendLine("kind,role,feature,start_ms,end_ms,quality,samples,clock_uncertainty_ms")
                quality.forEach { record ->
                    val e = record.evidence
                    appendLine(row(e.kind, e.role, e.feature, e.elapsedMs, e.endMs, e.quality, e.samples, e.clockUncertaintyMs))
                }
            }
        )
        val manifest = Gson().toJson(
            mapOf(
                "schema_version" to 4,
                "policy_versions" to records.map { it.evidence.policyVersion }.distinct(),
                "policy_sha256" to records.map { it.evidence.policyHash }.distinct(),
                "face_model_sha256" to records.map { it.evidence.faceModelHash }.distinct(),
                "pose_model_sha256" to records.map { it.evidence.poseModelHash }.distinct(),
                "candidate_count" to events.size,
                "quality_interval_count" to quality.size,
                "clock_seek_limit_ms" to VisualPolicy.MAX_SYNC_UNCERTAINTY_MS,
                "sha256" to files.mapValues { (_, value) ->
                    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
                }
            )
        )
        ZipOutputStream(output).use { zip ->
            (files + ("visual_manifest.json" to manifest)).forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun row(vararg fields: Any?): String = fields.joinToString(",") { value ->
        if (value is Number) value.toString() else safeCell(value?.toString().orEmpty())
    }

    internal fun safeCell(raw: String): String {
        val first = raw.trimStart().firstOrNull()
        val safe = if (first != null && first in "=+-@" || raw.firstOrNull() in listOf('\t', '\r', '\n')) "'$raw" else raw
        return "\"${safe.replace("\"", "\"\"")}\""
    }
}
