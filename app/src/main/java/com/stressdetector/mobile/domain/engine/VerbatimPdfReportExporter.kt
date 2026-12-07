package com.stressdetector.mobile.domain.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PoincarePoint
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.mobile.visual.domain.VisualDecision
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualModality
import com.stressdetector.mobile.visual.domain.VisualRecord
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import com.stressdetector.shared.PpgType
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal data class PdfChannelSection(
    val channelLabel: String,
    val windowLabel: String,
    val algorithmVersion: String,
    val coverageText: String,
    val rows: List<Pair<String, String>>,
    val spectralNote: String,
    val report: DetailedPrvReport
)

internal data class VerbatimPdfReportModel(
    val headerTitle: String,
    val sessionAlias: String,
    val sessionCode: String,
    val protocolLabel: String,
    val timestampText: String,
    val durationText: String,
    val wearerRoleLabel: String,
    val disclaimerLines: List<String>,
    val deferredMetricsNote: String,
    val channelSections: List<PdfChannelSection>,
    val thermalSummaryText: String?,
    val markerSummaries: List<String>,
    val visualSummaryLines: List<String> = emptyList()
)

/**
 * Generates de-identified single/multi-page clinical PRV + session summary PDF reports
 * using native Android [PdfDocument] with vector Poincaré, Tachogram, and PSD graphics.
 */
@Suppress("MagicNumber", "TooManyFunctions", "LongMethod")
object VerbatimPdfReportExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    fun tryExportToStream(detail: VerbatimSessionDetail, output: OutputStream, visualRecords: List<VisualRecord> = emptyList()): Boolean =
        try {
            exportToStream(detail, null, null, output, visualRecords)
            true
        } catch (_: LinkageError) {
            false
        } catch (_: RuntimeException) {
            false
        }

    fun exportToStream(
        detail: VerbatimSessionDetail,
        preferredChannel: PpgType? = null,
        selectedWindowKind: PrvWindowKind? = null,
        output: OutputStream,
        visualRecords: List<VisualRecord> = emptyList()
    ) {
        val model = buildReportModel(detail, preferredChannel, selectedWindowKind, visualRecords)
        val document = PdfDocument()
        try {
            renderPages(document, model)
            document.writeTo(output)
            output.flush()
        } finally {
            document.close()
        }
    }

    internal fun buildReportModel(
        detail: VerbatimSessionDetail,
        preferredChannel: PpgType? = null,
        selectedWindowKind: PrvWindowKind? = null,
        visualRecords: List<VisualRecord> = emptyList()
    ): VerbatimPdfReportModel {
        val summary = detail.summary
        val dateText = SimpleDateFormat("dd MMM yyyy, HH:mm 'UTC'", Locale("id", "ID"))
            .format(Date(summary.startedAtMillis))
        val protocolLabel = if (summary.sessionProtocol == "RESTING_BASELINE_5MIN") {
            "Baseline Istirahat 5 Menit (Standar PRV)"
        } else {
            "Sesi Konseling Multimodal"
        }
        val wearerLabel = when (summary.watchWearerRole) {
            WatchWearerRole.PSYCHOLOGIST.name -> "Dipakai Psikolog"
            WatchWearerRole.UNSPECIFIED.name -> "Tanpa Galaxy Watch"
            else -> "Dipakai Klien"
        }

        val orderedChannels = buildList {
            preferredChannel?.let(::add)
            if (PpgType.GREEN !in this) add(PpgType.GREEN)
            if (PpgType.IR !in this) add(PpgType.IR)
        }
        val sections = orderedChannels.mapNotNull { channel ->
            val candidates = detail.prvAnalyses.filter { it.channel == channel }
            if (candidates.isEmpty()) return@mapNotNull null
            val chosen = (selectedWindowKind?.let { kind -> candidates.firstOrNull { it.windowKind == kind } })
                ?: candidates.firstOrNull { it.windowKind == PrvWindowKind.RESTING_300S }
                ?: candidates.firstOrNull { it.windowKind == PrvWindowKind.STANDARD_300S }
                ?: candidates.firstOrNull { it.windowKind == PrvWindowKind.FULL_SESSION }
                ?: candidates.first()
            toChannelSection(chosen)
        }

        val validTemps = detail.skinTemperatureSamples.filter { it.isValid && it.skinTemperatureC != null }
        val thermalText = if (validTemps.isNotEmpty()) {
            val values = validTemps.mapNotNull { it.skinTemperatureC }
            String.format(
                Locale.US,
                "Suhu kulit: rata-rata %.2f °C (min %.2f °C – maks %.2f °C, n=%d sampel valid)",
                values.average(),
                values.minOrNull() ?: 0f,
                values.maxOrNull() ?: 0f,
                values.size
            )
        } else {
            null
        }

        val markerSummaries = detail.divergenceEvents.take(24).map { ev ->
            val min = ev.markerElapsedMillis / 60_000L
            val sec = (ev.markerElapsedMillis / 1_000L) % 60L
            val timeStr = String.format(Locale.US, "%02d:%02d", min, sec)
            "$timeStr · [${ev.markerType}] ${ev.copyText.take(86)}"
        }

        val visualSummaryLines = buildVisualSummaryLines(visualRecords)

        return VerbatimPdfReportModel(
            headerTitle = "Laporan Ringkasan Sesi & Analisis PRV PPG",
            sessionAlias = sanitizeAlias(summary.sessionName),
            sessionCode = summary.sessionId.take(12),
            protocolLabel = protocolLabel,
            timestampText = dateText,
            durationText = formatDuration(summary.durationSeconds),
            wearerRoleLabel = wearerLabel,
            disclaimerLines = listOf(
                "PRV PPG Galaxy Watch bukan pengganti elektrokardiografi (ECG) HRV.",
                "Dokumen ini merupakan dukungan keputusan klinis non-diagnostik, bukan alat diagnosis atau pendeteksi kebohongan.",
                "Kanal PPG Green dan PPG IR dianalisis secara independen dan tidak pernah digabungkan."
            ),
            deferredMetricsNote = "Metrik ditunda (deferred): PNS/SNS index, Readiness %, " +
                "Physiological Age, Stress Index, dan Laju Pernapasan (EDR).",
            channelSections = sections,
            thermalSummaryText = thermalText,
            markerSummaries = markerSummaries,
            visualSummaryLines = visualSummaryLines
        )
    }

    private fun buildVisualSummaryLines(records: List<VisualRecord>): List<String> {
        if (records.isEmpty()) return emptyList()
        val closed = records.filter { it.evidence.kind == VisualEventKind.CANDIDATE_CLOSED }
        val firstEvidence = records.first().evidence
        val roleText = if (firstEvidence.role == VisualRole.CLINICIAN) "Psikolog" else "Klien"
        val briefCount = closed.count { it.evidence.temporalClass == VisualTemporalClass.BRIEF_FACIAL_SHIFT }
        val confirmedCount = closed.count { it.review?.decision == VisualDecision.CONFIRMED }
        val dismissedCount = closed.count { it.review?.decision == VisualDecision.DISMISSED }
        val pendingCount = closed.size - confirmedCount - dismissedCount
        return buildList {
            add(
                "Target: $roleText · Kebijakan: ${firstEvidence.policyVersion} · " +
                    "Kandidat: ${closed.size} ($briefCount pergeseran singkat <=500 ms)"
            )
            add("Status tinjauan: Dikonfirmasi $confirmedCount · Perlu ditinjau $pendingCount · Dikesampingkan $dismissedCount")
            closed.take(12).forEach { record ->
                val e = record.evidence
                val min = e.elapsedMs.coerceAtLeast(0L) / 60_000L
                val sec = (e.elapsedMs.coerceAtLeast(0L) / 1_000L) % 60L
                val lane = if (e.feature?.modality == VisualModality.BODY) "Tubuh" else "Wajah"
                val featureLabel = buildString {
                    append(visualFeaturePdfLabel(e.feature))
                    e.blockingZone?.let { append(" [${it.name}]") }
                    e.pacifyingGesture?.let { append(" [${it.name}]") }
                }
                val durationMs = e.durationMs ?: (e.endMs - e.elapsedMs).coerceAtLeast(0L)
                val zStr = e.robustZ?.let { String.format(Locale.US, "z=%.1f", it) } ?: "z=-"
                val confStr = e.confidence?.let {
                    String.format(Locale.US, " · kepercayaan %.0f%%", (it * 100.0).coerceIn(0.0, 100.0))
                }.orEmpty()
                val decisionLabel = when (record.review?.decision ?: VisualDecision.PENDING) {
                    VisualDecision.CONFIRMED -> "Dikonfirmasi"
                    VisualDecision.DISMISSED -> "Dikesampingkan"
                    VisualDecision.PENDING -> "Perlu ditinjau"
                }
                add(
                    String.format(
                        Locale.US,
                        "%02d:%02d · [%s] %s · %d ms · %s%s · %s",
                        min,
                        sec,
                        lane,
                        featureLabel,
                        durationMs,
                        zStr,
                        confStr,
                        decisionLabel
                    )
                )
            }
            add(
                "Observasi visual berbasis landmark/blendshape MediaPipe; bukan FACS AU tervalidasi, " +
                    "bukan diagnosis, bukan identifikasi biometrik; catatan psikolog & video tidak disertakan."
            )
        }
    }

    private fun visualFeaturePdfLabel(feature: VisualFeature?): String = when (feature) {
        VisualFeature.BROW_MOVEMENT -> "Gerakan alis (AU1)"
        VisualFeature.BROW_OUTER_RAISE -> "Angkatan alis luar (AU2)"
        VisualFeature.BROW_LOWER -> "Penurunan alis (AU4)"
        VisualFeature.BROW_TENSION_COMPOSITE -> "Ketegangan alis (AU1+2+4)"
        VisualFeature.EYE_BLINK_TIGHTEN -> "Kedipan/kelopak"
        VisualFeature.LIP_CORNER_PULL -> "Tarikan sudut bibir (AU12)"
        VisualFeature.LIP_DIMPLER -> "Dimpler bibir (AU14)"
        VisualFeature.LIP_CORNER_DEPRESS -> "Penurunan sudut bibir (AU15)"
        VisualFeature.LIP_STRETCH -> "Peregangan bibir (AU20)"
        VisualFeature.LIP_PRESS_TIGHTEN -> "Ketegangan bibir (AU23/24)"
        VisualFeature.JAW_OPEN -> "Pembukaan rahang (AU25/26)"
        VisualFeature.HEAD_YAW -> "Rotasi kepala"
        VisualFeature.HEAD_PITCH -> "Anggukan kepala"
        VisualFeature.HEAD_ROLL -> "Kemiringan kepala"
        VisualFeature.GAZE_HORIZONTAL -> "Arah pandang horizontal"
        VisualFeature.GAZE_VERTICAL -> "Arah pandang vertikal"
        VisualFeature.SHOULDER_TILT -> "Kemiringan bahu"
        VisualFeature.SHOULDER_ELEVATION -> "Elevasi bahu"
        VisualFeature.TORSO_LEAN -> "Kemiringan torso"
        VisualFeature.BODY_ORIENTATION -> "Orientasi tubuh"
        VisualFeature.HAND_ACTIVITY -> "Aktivitas tangan"
        VisualFeature.SELF_CONTACT_PROXIMITY -> "Kontak tangan-wajah"
        VisualFeature.BLOCKING_BEHAVIOR -> "Postur penghalang (blocking)"
        VisualFeature.PACIFYING_GESTURE -> "Gestur menenangkan diri"
        null -> "Gerakan teramati"
    }

    private fun toChannelSection(r: DetailedPrvReport): PdfChannelSection {
        val chLabel = when (r.channel) {
            PpgType.GREEN -> "PPG Green (25 Hz)"
            PpgType.IR -> "PPG IR (100 Hz)"
            PpgType.RED -> "PPG Red (Diagnostik)"
        }
        val specNote = when (r.spectral.status) {
            SpectralStatus.AVAILABLE -> String.format(
                Locale.US,
                "Welch 4 Hz tersedia — LF: %.1f ms² (%.1f n.u.) | HF: %.1f ms² (%.1f n.u.) | LF/HF: %.2f",
                r.spectral.lfPowerMs2 ?: 0f,
                r.spectral.lfNormalizedNu ?: 0f,
                r.spectral.hfPowerMs2 ?: 0f,
                r.spectral.hfNormalizedNu ?: 0f,
                r.spectral.lfHfRatio ?: 0f
            )
            SpectralStatus.DURATION_BELOW_300S ->
                "Analisis frekuensi dinonaktifkan: durasi segmen < 300 detik."
            SpectralStatus.GAP_EXCEEDED ->
                "Analisis frekuensi dinonaktifkan: terdapat jeda/gap > 5 detik."
            SpectralStatus.NON_STATIONARY ->
                "Analisis frekuensi dinonaktifkan: ritme sinyal non-stasioner."
            SpectralStatus.INSUFFICIENT_QUALITY ->
                "Analisis frekuensi dinonaktifkan: cakupan interval valid < 85%."
        }
        val rows = buildList {
            add("Rata-rata nadi" to fmtOpt(r.meanHrBpm, "BPM", 1))
            add("Median nadi" to fmtOpt(r.medianHrBpm, "BPM", 1))
            add("Mean PPI" to fmtOpt(r.meanPpiMs, "ms", 1))
            add("Median PPI" to fmtOpt(r.medianPpiMs, "ms", 1))
            add("RMSSD" to fmtOpt(r.rmssdMs, "ms", 1))
            add("SDNN (N-1)" to fmtOpt(r.sdnnMs, "ms", 1))
            add("pNN50" to fmtOpt(r.pnn50Pct, "%", 1))
            add("SD1 (Poincaré)" to fmtOpt(r.poincare?.sd1Ms, "ms", 1))
            add("SD2 (Poincaré)" to fmtOpt(r.poincare?.sd2Ms, "ms", 1))
            add("Rasio SD2/SD1" to fmtOpt(r.poincare?.sd2Sd1Ratio, "", 2))
            if (r.spectral.status == SpectralStatus.AVAILABLE) {
                add("LF (0,04–0,15 Hz)" to fmtOpt(r.spectral.lfPowerMs2, "ms²", 1))
                add("HF (0,15–0,40 Hz)" to fmtOpt(r.spectral.hfPowerMs2, "ms²", 1))
                add("Rasio LF/HF" to fmtOpt(r.spectral.lfHfRatio, "", 2))
                add("LF n.u. / HF n.u." to "${fmtOpt(r.spectral.lfNormalizedNu, "", 1)} / ${fmtOpt(r.spectral.hfNormalizedNu, "", 1)} n.u.")
            }
        }
        val cov = String.format(
            Locale.US,
            "Cakupan valid: %.1f%% (%d valid / %d kandidat) · %s",
            r.validCoveragePct,
            r.validIntervalCount,
            r.totalCandidateCount,
            r.windowLabel
        )
        return PdfChannelSection(
            channelLabel = chLabel,
            windowLabel = r.windowLabel,
            algorithmVersion = r.algorithmVersion,
            coverageText = cov,
            rows = rows,
            spectralNote = specNote,
            report = r
        )
    }

    private fun renderPages(document: PdfDocument, model: VerbatimPdfReportModel) {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 25, 24)
            textSize = 16f
            isFakeBoldText = true
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 122, 102)
            textSize = 11.5f
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 42, 41)
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(92, 104, 102)
            textSize = 8.5f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 224, 222)
            strokeWidth = 0.8f
        }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 248, 247)
            style = Paint.Style.FILL
        }

        var pageNum = 1
        val page1 = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum++).create())
        var c = page1.canvas
        var y = MARGIN + 8f

        c.drawText(model.headerTitle, MARGIN, y, titlePaint)
        y += 16f
        c.drawText(
            "Sesi: ${model.sessionAlias} · ID: ${model.sessionCode} · ${model.timestampText}",
            MARGIN,
            y,
            mutedPaint
        )
        y += 12f
        c.drawText(
            "Protokol: ${model.protocolLabel} · Durasi: ${model.durationText} · Perangkat: ${model.wearerRoleLabel}",
            MARGIN,
            y,
            mutedPaint
        )
        y += 12f
        val discRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 46f)
        c.drawRoundRect(discRect, 6f, 6f, boxPaint)
        var dy = y + 13f
        model.disclaimerLines.forEach { dLine ->
            c.drawText("• $dLine", MARGIN + 8f, dy, mutedPaint)
            dy += 12f
        }
        y = discRect.bottom + 14f

        val primary = model.channelSections.firstOrNull()
        if (primary == null) {
            c.drawText("Belum ada rekaman PPG Galaxy Watch yang memenuhi kualitas pada sesi ini.", MARGIN, y, bodyPaint)
            y += 16f
        } else {
            y = drawChannelBlock(c, primary, MARGIN, y, CONTENT_WIDTH, sectionPaint, bodyPaint, mutedPaint, linePaint, boxPaint)
            y += 10f
            // Vector charts side-by-side: Tachogram left, Poincare right
            val chartH = 148f
            val chartW = (CONTENT_WIDTH - 12f) / 2f
            if (y + chartH + 40f < PAGE_HEIGHT - MARGIN) {
                drawTachogramBox(c, primary.report.ppiSeries, MARGIN, y, chartW, chartH, sectionPaint, mutedPaint, linePaint, boxPaint)
                drawPoincareBox(
                    c,
                    primary.report,
                    MARGIN + chartW + 12f,
                    y,
                    chartW,
                    chartH,
                    sectionPaint,
                    mutedPaint,
                    linePaint,
                    boxPaint
                )
                y += chartH + 14f
            }
            if (primary.report.spectral.status == SpectralStatus.AVAILABLE &&
                primary.report.spectral.psdBins.isNotEmpty() &&
                y + 110f < PAGE_HEIGHT - MARGIN
            ) {
                drawPsdBox(
                    c,
                    primary.report.spectral.psdBins,
                    MARGIN,
                    y,
                    CONTENT_WIDTH,
                    96f,
                    sectionPaint,
                    mutedPaint,
                    linePaint,
                    boxPaint
                )
                y += 106f
            }
        }
        c.drawText(model.deferredMetricsNote, MARGIN, PAGE_HEIGHT - MARGIN + 8f, mutedPaint)
        document.finishPage(page1)

        // Optional Page 2 for secondary independent channel or clinical session timeline
        val secondary = model.channelSections.drop(1)
        if (secondary.isNotEmpty() ||
            model.thermalSummaryText != null ||
            model.markerSummaries.isNotEmpty() ||
            model.visualSummaryLines.isNotEmpty()
        ) {
            val page2 = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            c = page2.canvas
            y = MARGIN + 8f
            c.drawText("Lampiran Kanal Independen & Ringkasan Penanda Sesi", MARGIN, y, titlePaint)
            y += 18f

            secondary.forEach { sec ->
                y = drawChannelBlock(c, sec, MARGIN, y, CONTENT_WIDTH, sectionPaint, bodyPaint, mutedPaint, linePaint, boxPaint)
                y += 12f
            }
            model.thermalSummaryText?.let { thermal ->
                c.drawText("Ringkasan Termal Kulit", MARGIN, y, sectionPaint)
                y += 14f
                c.drawText(thermal, MARGIN, y, bodyPaint)
                y += 18f
            }
            if (model.markerSummaries.isNotEmpty()) {
                c.drawText("Penanda Terobservasi (${model.markerSummaries.size})", MARGIN, y, sectionPaint)
                y += 14f
                model.markerSummaries.forEach { line ->
                    if (y < PAGE_HEIGHT - MARGIN - 20f) {
                        c.drawText(line, MARGIN + 4f, y, bodyPaint)
                        y += 13f
                    }
                }
                y += 8f
            }
            if (model.visualSummaryLines.isNotEmpty() && y < PAGE_HEIGHT - MARGIN - 30f) {
                c.drawText("Ringkasan Observasi Visual (Opt-In)", MARGIN, y, sectionPaint)
                y += 14f
                model.visualSummaryLines.forEachIndexed { idx, line ->
                    if (y < PAGE_HEIGHT - MARGIN - 20f) {
                        val paint = if (idx == model.visualSummaryLines.lastIndex) mutedPaint else bodyPaint
                        c.drawText(line, MARGIN + 4f, y, paint)
                        y += 12f
                    }
                }
            }
            c.drawText(model.deferredMetricsNote, MARGIN, PAGE_HEIGHT - MARGIN + 8f, mutedPaint)
            document.finishPage(page2)
        }
    }

    private fun drawChannelBlock(
        c: Canvas,
        sec: PdfChannelSection,
        left: Float,
        startY: Float,
        width: Float,
        sectionPaint: Paint,
        bodyPaint: Paint,
        mutedPaint: Paint,
        linePaint: Paint,
        boxPaint: Paint
    ): Float {
        var y = startY
        c.drawText("${sec.channelLabel} · ${sec.algorithmVersion}", left, y, sectionPaint)
        y += 13f
        c.drawText(sec.coverageText, left, y, mutedPaint)
        y += 10f
        c.drawLine(left, y, left + width, y, linePaint)
        y += 12f

        val colW = width / 2f
        val valuePaint = Paint(bodyPaint).apply { isFakeBoldText = true }
        val half = (sec.rows.size + 1) / 2
        val rowHeight = 14f
        for (i in 0 until half) {
            val leftPair = sec.rows[i]
            c.drawText(leftPair.first, left, y, bodyPaint)
            c.drawText(leftPair.second, left + colW - 24f, y, valuePaint.apply { textAlign = Paint.Align.RIGHT })
            valuePaint.textAlign = Paint.Align.LEFT

            sec.rows.getOrNull(i + half)?.let { rightPair ->
                c.drawText(rightPair.first, left + colW + 8f, y, bodyPaint)
                c.drawText(rightPair.second, left + width, y, valuePaint.apply { textAlign = Paint.Align.RIGHT })
                valuePaint.textAlign = Paint.Align.LEFT
            }
            y += rowHeight
        }
        val banner = RectF(left, y + 2f, left + width, y + 20f)
        c.drawRoundRect(banner, 4f, 4f, boxPaint)
        c.drawText(sec.spectralNote, left + 8f, y + 14f, mutedPaint)
        return banner.bottom
    }

    private fun drawTachogramBox(
        c: Canvas,
        series: List<PpiIntervalSample>,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        titlePaint: Paint,
        labelPaint: Paint,
        gridPaint: Paint,
        bgPaint: Paint
    ) {
        c.drawRoundRect(RectF(left, top, left + width, top + height), 6f, 6f, bgPaint)
        c.drawText("Pulse Interval (ms)", left + 8f, top + 14f, titlePaint)
        val valid = series.filter { it.isValid }
        if (valid.isEmpty()) {
            c.drawText("Data PPI tidak memadai", left + 8f, top + height / 2f, labelPaint)
            return
        }
        val plotLeft = left + 30f
        val plotTop = top + 24f
        val plotRight = left + width - 10f
        val plotBottom = top + height - 18f
        c.drawRect(plotLeft, plotTop, plotRight, plotBottom, Paint(gridPaint).apply { style = Paint.Style.STROKE })

        val minY = (valid.minOf { it.ppiMs } - 40f).coerceAtLeast(300f)
        val maxY = (valid.maxOf { it.ppiMs } + 40f).coerceAtMost(1600f)
        val spanY = max(60f, maxY - minY)
        val minT = series.first().startElapsedMs
        val maxT = max(minT + 1_000L, series.last().endElapsedMs)
        val spanT = (maxT - minT).toFloat()

        c.drawText("${maxY.toInt()}", left + 4f, plotTop + 8f, labelPaint)
        c.drawText("${minY.toInt()}", left + 4f, plotBottom, labelPaint)

        val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 122, 102)
            strokeWidth = 1.4f
            style = Paint.Style.STROKE
        }
        var prevX: Float? = null
        var prevY: Float? = null
        var prevIdx = -10
        series.forEach { sample ->
            if (!sample.isValid) {
                prevX = null
                prevY = null
                return@forEach
            }
            val x = plotLeft + ((sample.endElapsedMs - minT) / spanT) * (plotRight - plotLeft)
            val y = plotBottom - ((sample.ppiMs - minY) / spanY) * (plotBottom - plotTop)
            val px = prevX
            val py = prevY
            if (px != null && py != null && sample.peakIndex == prevIdx + 1) {
                c.drawLine(px, py, x, y, tracePaint)
            }
            prevX = x
            prevY = y
            prevIdx = sample.peakIndex
        }
    }

    private fun drawPoincareBox(
        c: Canvas,
        report: DetailedPrvReport,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        titlePaint: Paint,
        labelPaint: Paint,
        gridPaint: Paint,
        bgPaint: Paint
    ) {
        c.drawRoundRect(RectF(left, top, left + width, top + height), 6f, 6f, bgPaint)
        c.drawText("Poincaré Plot (SD1 / SD2)", left + 8f, top + 14f, titlePaint)
        val poincare = report.poincare
        if (poincare == null || poincare.points.isEmpty()) {
            c.drawText("Pasangan berturutan tidak tersedia", left + 8f, top + height / 2f, labelPaint)
            return
        }
        val side = min(width - 42f, height - 38f)
        val pLeft = left + 32f
        val pTop = top + 24f
        val pRight = pLeft + side
        val pBottom = pTop + side
        val pMin = max(300f, poincare.points.minOf { min(it.ppiNMs, it.ppiNextMs) } - 40f)
        val pMax = min(1550f, poincare.points.maxOf { max(it.ppiNMs, it.ppiNextMs) } + 40f)
        val span = max(80f, pMax - pMin)

        c.drawRect(pLeft, pTop, pRight, pBottom, Paint(gridPaint).apply { style = Paint.Style.STROKE })
        c.drawLine(pLeft, pBottom, pRight, pTop, gridPaint)
        c.drawText("${pMax.toInt()}", left + 4f, pTop + 8f, labelPaint)
        c.drawText("${pMin.toInt()}", left + 4f, pBottom, labelPaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 11, 122, 102)
            style = Paint.Style.FILL
        }
        poincare.points.forEach { pt: PoincarePoint ->
            val x = pLeft + ((pt.ppiNMs - pMin) / span) * side
            val y = pBottom - ((pt.ppiNextMs - pMin) / span) * side
            c.drawCircle(x, y, 1.8f, dotPaint)
        }
        report.meanPpiMs?.let { mean ->
            drawPoincareEllipse(c, mean, poincare.sd1Ms, poincare.sd2Ms, pMin, span, pLeft, pBottom, side)
        }
    }

    private fun drawPoincareEllipse(
        c: Canvas,
        meanMs: Float,
        sd1Ms: Float,
        sd2Ms: Float,
        pMin: Float,
        span: Float,
        pLeft: Float,
        pBottom: Float,
        side: Float
    ) {
        val ellipsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 92, 112)
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        val path = Path()
        val cos45 = cos(Math.PI / 4.0)
        val sin45 = sin(Math.PI / 4.0)
        val steps = 48
        for (i in 0..steps) {
            val theta = (2.0 * Math.PI * i) / steps
            val xLocal = sd2Ms * cos(theta)
            val yLocal = sd1Ms * sin(theta)
            val ppiN = meanMs + (xLocal * cos45 - yLocal * sin45).toFloat()
            val ppiNext = meanMs + (xLocal * sin45 + yLocal * cos45).toFloat()
            val px = pLeft + ((ppiN - pMin) / span) * side
            val py = pBottom - ((ppiNext - pMin) / span) * side
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        c.drawPath(path, ellipsePaint)
    }

    private fun drawPsdBox(
        c: Canvas,
        bins: List<com.stressdetector.mobile.signal.PsdBin>,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        titlePaint: Paint,
        labelPaint: Paint,
        gridPaint: Paint,
        bgPaint: Paint
    ) {
        c.drawRoundRect(RectF(left, top, left + width, top + height), 6f, 6f, bgPaint)
        c.drawText("Frequency-domain PRV (Welch PSD · LF 0,04–0,15 Hz | HF 0,15–0,40 Hz)", left + 8f, top + 14f, titlePaint)
        val pLeft = left + 10f
        val pTop = top + 22f
        val pRight = left + width - 10f
        val pBottom = top + height - 16f
        val maxF = 0.45f
        val maxP = max(1f, bins.maxOfOrNull { it.powerMs2PerHz } ?: 1f)

        val lfX1 = pLeft + (0.04f / maxF) * (pRight - pLeft)
        val lfX2 = pLeft + (0.15f / maxF) * (pRight - pLeft)
        val hfX2 = pLeft + (0.40f / maxF) * (pRight - pLeft)
        c.drawRect(lfX1, pTop, lfX2, pBottom, Paint().apply { color = Color.argb(30, 52, 130, 210) })
        c.drawRect(lfX2, pTop, hfX2, pBottom, Paint().apply { color = Color.argb(30, 11, 122, 102) })
        c.drawRect(pLeft, pTop, pRight, pBottom, Paint(gridPaint).apply { style = Paint.Style.STROKE })

        val curve = Path()
        bins.sortedBy { it.frequencyHz }.forEachIndexed { idx, bin ->
            val x = pLeft + (bin.frequencyHz.coerceIn(0f, maxF) / maxF) * (pRight - pLeft)
            val y = pBottom - (bin.powerMs2PerHz / maxP) * (pBottom - pTop)
            if (idx == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
        }
        c.drawPath(
            curve,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(11, 122, 102)
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
            }
        )
        c.drawText("0 Hz", pLeft, top + height - 4f, labelPaint)
        c.drawText("0,15 Hz", lfX2 - 12f, top + height - 4f, labelPaint)
        c.drawText("0,40 Hz", hfX2 - 22f, top + height - 4f, labelPaint)
    }

    private fun fmtOpt(v: Float?, unit: String, decimals: Int): String = if (v == null || !v.isFinite()) {
        "—"
    } else {
        val num = String.format(Locale.US, "%.${decimals}f", v)
        if (unit.isBlank()) num else "$num $unit"
    }

    private fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val m = s / 60L
        val r = s % 60L
        return String.format(Locale.US, "%02d:%02d", m, r)
    }

    private fun sanitizeAlias(raw: String): String = raw.trim().take(48).ifBlank { "Sesi Verbatim" }
}
