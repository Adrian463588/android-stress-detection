@file:Suppress("MagicNumber", "ComplexCondition")

package com.stressdetector.mobile.domain.engine

import com.stressdetector.mobile.data.db.DivergenceEventEntity
import com.stressdetector.mobile.signal.ClinicalPrvAnalyzer
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.shared.PpgType
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Generates consented, de-identified time-series research artifacts (`research_export.csv`
 * and `session_metadata.json`) without raw speech transcripts, client names, or audio files.
 */
object VerbatimResearchExporter {

    private const val RESEARCH_EXPORT_SCHEMA = "verbatim-research-export-v1"

    fun buildCsv(
        summary: VerbatimSessionSummary,
        events: List<DivergenceEventEntity>,
        prvByChannel: Map<PpgType, PrvMetrics> = emptyMap()
    ): String {
        val header = listOf(
            "elapsed_ms",
            "detected_at_elapsed_ms",
            "marker_type",
            "channel",
            "bpm",
            "baseline_bpm",
            "bpm_delta",
            "prv_rmssd_ms",
            "prv_sdnn_ms",
            "prv_pnn50_pct",
            "signal_quality",
            "speaker_id",
            "baseline_value",
            "observed_value",
            "delta_value",
            "unit",
            "watch_wearer_role"
        ).joinToString(",")

        val sorted = events.distinctBy { it.eventId }.sortedBy { it.markerElapsedMillis }
        val rows = sorted.map { ev ->
            val ppgChannel = PpgType.entries.firstOrNull { it.name.equals(ev.channel, ignoreCase = true) }
            val prv = ppgChannel?.let { prvByChannel[it] }?.takeIf { it.isQualityPassed }
            listOf(
                ev.markerElapsedMillis.toString(),
                ev.detectedAtElapsedMillis.toString(),
                csvCell(ev.markerType),
                csvCell(ev.channel),
                fmtFloat(ev.bpm),
                fmtFloat(ev.baselineBpm),
                fmtFloat(ev.bpmDelta),
                fmtFloat(prv?.rmssdMs),
                fmtFloat(prv?.sdnnMs),
                fmtFloat(prv?.pnn50Pct),
                fmtFloat(ev.signalQuality),
                csvCell(ev.speakerId.orEmpty()),
                fmtFloat(ev.baselineValue),
                fmtFloat(ev.observedValue),
                fmtFloat(ev.deltaValue),
                csvCell(ev.unit.orEmpty()),
                csvCell(summary.watchWearerRole)
            ).joinToString(",")
        }
        return buildString {
            appendLine(header)
            rows.forEach { appendLine(it) }
        }
    }

    @Suppress("LongParameterList")
    fun buildMetadataJson(
        summary: VerbatimSessionSummary,
        events: List<DivergenceEventEntity>,
        prvByChannel: Map<PpgType, PrvMetrics> = emptyMap(),
        clockBindingSource: String = "UNBOUND",
        skinTemperatureSamples: List<SkinTemperatureObservation> = emptyList(),
        thermalAlgorithmVersion: String = ThermalPolicyConfig.DEFAULT_ALGORITHM_VERSION,
        prvReports: List<DetailedPrvReport> = emptyList()
    ): String {
        val mergedPrv = prvByChannel.toMutableMap()
        prvReports.groupBy { it.channel }.forEach { (ch, reports) ->
            if (ch !in mergedPrv) {
                val chosen = reports.firstOrNull { it.windowKind == PrvWindowKind.RESTING_300S }
                    ?: reports.firstOrNull { it.windowKind == PrvWindowKind.STANDARD_300S }
                    ?: reports.firstOrNull { it.windowKind == PrvWindowKind.FULL_SESSION }
                chosen?.let { mergedPrv[ch] = ClinicalPrvAnalyzer.toPrvMetrics(it) }
            }
        }
        val prvList = mergedPrv.values.map { metrics ->
            val matchingReport = prvReports.firstOrNull { it.channel == metrics.channel }
            linkedMapOf<String, Any>(
                "channel" to metrics.channel.name,
                "window_seconds" to metrics.windowSeconds,
                "valid_ibi_count" to metrics.validIbiCount,
                "quality_passed" to metrics.isQualityPassed,
                "sdnn_ddof" to 1,
                "algorithm_version" to metrics.algorithmVersion
            ).apply {
                metrics.rmssdMs?.let { put("rmssd_ms", it.toDouble()) }
                metrics.sdnnMs?.let { put("sdnn_ms", it.toDouble()) }
                metrics.pnn50Pct?.let { put("pnn50_pct", it.toDouble()) }
                metrics.sd1Ms?.let { put("sd1_ms", it.toDouble()) }
                metrics.sd2Ms?.let { put("sd2_ms", it.toDouble()) }
                metrics.sd2Sd1Ratio?.let { put("sd2_sd1_ratio", it.toDouble()) }
                matchingReport?.let { put("spectral_status", it.spectral.status.code) }
            }
        }
        val metadata = linkedMapOf<String, Any>(
            "schema_version" to RESEARCH_EXPORT_SCHEMA,
            "session_id_hash" to summary.sessionId.hashCode().toUInt().toString(16),
            "session_protocol" to summary.sessionProtocol,
            "language_code" to summary.languageCode,
            "watch_wearer_role" to summary.watchWearerRole,
            "duration_seconds" to summary.durationSeconds,
            "audio_duration_ms" to summary.audioDurationMs,
            "finalization_status" to summary.finalizationStatus,
            "clock_binding_source" to clockBindingSource,
            "de_identified" to true,
            "contains_transcript_text" to false,
            "contains_raw_audio" to false,
            "event_count" to events.distinctBy { it.eventId }.size,
            "audio_gap_count" to summary.audioGaps.size,
            "prv_summary" to prvList,
            "prv_window_count" to prvReports.size,
            "thermal_summary" to thermalSummaryMap(skinTemperatureSamples, thermalAlgorithmVersion),
            "clinical_disclaimer" to "Research telemetry only; never a diagnostic finding or deception indicator."
        )
        return com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(metadata)
    }

    fun buildSkinTemperatureCsv(observations: List<SkinTemperatureObservation>): String {
        val header = listOf(
            "elapsed_ms",
            "sensor_timestamp_ms",
            "received_timestamp_ms",
            "sequence",
            "skin_c",
            "ambient_c",
            "status",
            "valid",
            "wearer_role",
            "source",
            "clock_uncertainty_ms",
            "is_paused"
        ).joinToString(",")
        val sorted = observations.sortedWith(
            compareBy(SkinTemperatureObservation::elapsedMillis, SkinTemperatureObservation::sequenceNumber)
        )
        return buildString {
            appendLine(header)
            sorted.forEach { obs ->
                appendLine(
                    listOf(
                        obs.elapsedMillis.toString(),
                        obs.sensorTimestampMs.toString(),
                        obs.receivedTimestampMs.toString(),
                        obs.sequenceNumber.toString(),
                        obs.skinTemperatureC?.takeIf { it.isFinite() }?.toString() ?: "",
                        obs.ambientTemperatureC?.takeIf { it.isFinite() }?.toString() ?: "",
                        obs.measurementStatus.toString(),
                        obs.isValid.toString(),
                        csvCell(obs.wearerRole),
                        csvCell(obs.source),
                        obs.clockUncertaintyMs?.toString() ?: "",
                        obs.isPaused.toString()
                    ).joinToString(",")
                )
            }
        }
    }

    fun writeSkinTemperatureCsv(output: OutputStream, observations: List<SkinTemperatureObservation>) {
        output.write(buildSkinTemperatureCsv(observations).toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    fun buildThermalMetadataJson(
        sessionId: String,
        observations: List<SkinTemperatureObservation>,
        algorithmVersion: String = ThermalPolicyConfig.DEFAULT_ALGORITHM_VERSION
    ): String {
        val payload = thermalSummaryMap(observations, algorithmVersion).toMutableMap().apply {
            put("session_id", sessionId)
            put("units", "Celsius")
        }
        return com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(payload)
    }

    private fun thermalSummaryMap(observations: List<SkinTemperatureObservation>, algorithmVersion: String): Map<String, Any> {
        val stats = computeSkinTemperatureStatistics(observations)
        return linkedMapOf<String, Any>(
            "total_samples" to stats.totalCount,
            "valid_samples" to stats.validCount,
            "coverage_ratio" to stats.coverageRatio.toDouble(),
            "algorithm_version" to algorithmVersion
        ).apply {
            stats.medianC?.let { put("median_skin_c", it.toDouble()) }
            stats.meanC?.let { put("mean_skin_c", it.toDouble()) }
            stats.minC?.let { put("min_skin_c", it.toDouble()) }
            stats.maxC?.let { put("max_skin_c", it.toDouble()) }
            stats.latestAmbientC?.let { put("latest_ambient_c", it.toDouble()) }
        }
    }

    fun writeCsv(
        output: OutputStream,
        summary: VerbatimSessionSummary,
        events: List<DivergenceEventEntity>,
        prvByChannel: Map<PpgType, PrvMetrics> = emptyMap()
    ) {
        output.write(buildCsv(summary, events, prvByChannel).toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    /** Exports per-beat non-bridged PPI series (preferring full-session series per channel). */
    fun buildPpiCsv(reports: List<DetailedPrvReport>): String = buildString {
        appendLine(
            "channel,window_kind,peak_index,start_elapsed_ms,end_elapsed_ms,ppi_ms," +
                "hr_bpm,is_valid,is_adjacent_pair_start,rejection_reason,algorithm_version"
        )
        val primaryPerChannel = reports
            .groupBy { it.channel }
            .values
            .mapNotNull { channelReports ->
                channelReports.firstOrNull { it.windowKind == PrvWindowKind.FULL_SESSION }
                    ?: channelReports.firstOrNull()
            }
        primaryPerChannel.forEach { report ->
            report.ppiSeries.forEach { sample ->
                append(csvCell(report.channel.assetSuffix)).append(',')
                append(csvCell(report.windowKind.name)).append(',')
                append(sample.peakIndex).append(',')
                append(sample.startElapsedMs).append(',')
                append(sample.endElapsedMs).append(',')
                append(fmtFloat(sample.ppiMs)).append(',')
                append(fmtFloat(sample.hrBpm)).append(',')
                append(sample.isValid).append(',')
                append(sample.isAdjacentPairStart).append(',')
                append(csvCell(sample.rejectionReason.orEmpty())).append(',')
                appendLine(csvCell(report.algorithmVersion))
            }
        }
    }

    /** Exports window-level PRV time, non-linear Poincare, and gated spectral results. */
    fun buildPrvWindowsCsv(reports: List<DetailedPrvReport>): String = buildString {
        appendLine(
            "channel,window_kind,window_label,range_start_elapsed_ms,range_end_elapsed_ms," +
                "window_seconds,is_preview,mean_hr_bpm,median_hr_bpm,mean_ppi_ms,median_ppi_ms," +
                "rmssd_ms,sdnn_ms,pnn50_pct,sd1_ms,sd2_ms,sd2_sd1_ratio,spectral_status," +
                "spectral_reason,lf_power_ms2,hf_power_ms2,lf_hf_ratio,lf_nu,hf_nu," +
                "valid_interval_count,rejected_interval_count,total_candidate_count," +
                "valid_coverage_pct,is_quality_passed,insufficiency_reason,algorithm_version"
        )
        reports.forEach { r ->
            append(csvCell(r.channel.assetSuffix)).append(',')
            append(csvCell(r.windowKind.name)).append(',')
            append(csvCell(r.windowLabel)).append(',')
            append(r.rangeStartElapsedMs).append(',')
            append(r.rangeEndElapsedMs).append(',')
            append(r.windowSeconds).append(',')
            append(r.isPreview).append(',')
            append(fmtFloat(r.meanHrBpm)).append(',')
            append(fmtFloat(r.medianHrBpm)).append(',')
            append(fmtFloat(r.meanPpiMs)).append(',')
            append(fmtFloat(r.medianPpiMs)).append(',')
            append(fmtFloat(r.rmssdMs)).append(',')
            append(fmtFloat(r.sdnnMs)).append(',')
            append(fmtFloat(r.pnn50Pct)).append(',')
            append(fmtFloat(r.poincare?.sd1Ms)).append(',')
            append(fmtFloat(r.poincare?.sd2Ms)).append(',')
            append(fmtFloat(r.poincare?.sd2Sd1Ratio)).append(',')
            append(csvCell(r.spectral.status.code)).append(',')
            append(csvCell(r.spectral.reason.orEmpty())).append(',')
            append(fmtFloat(r.spectral.lfPowerMs2)).append(',')
            append(fmtFloat(r.spectral.hfPowerMs2)).append(',')
            append(fmtFloat(r.spectral.lfHfRatio)).append(',')
            append(fmtFloat(r.spectral.lfNormalizedNu)).append(',')
            append(fmtFloat(r.spectral.hfNormalizedNu)).append(',')
            append(r.validIntervalCount).append(',')
            append(r.rejectedIntervalCount).append(',')
            append(r.totalCandidateCount).append(',')
            append(fmtFloat(r.validCoveragePct)).append(',')
            append(r.isQualityPassed).append(',')
            append(csvCell(r.insufficiencyReason.orEmpty())).append(',')
            appendLine(csvCell(r.algorithmVersion))
        }
    }

    fun writePpiCsv(output: OutputStream, reports: List<DetailedPrvReport>) {
        output.write(buildPpiCsv(reports).toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    fun writePrvWindowsCsv(output: OutputStream, reports: List<DetailedPrvReport>) {
        output.write(buildPrvWindowsCsv(reports).toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    private fun fmtFloat(value: Float?): String = value?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.4f", it) } ?: ""

    private fun csvCell(raw: String): String {
        val sanitized = if (raw.startsWith("=") || raw.startsWith("+") || raw.startsWith("-") || raw.startsWith("@")) {
            "'$raw"
        } else {
            raw
        }
        return "\"${sanitized.replace("\"", "\"\"")}\""
    }
}
