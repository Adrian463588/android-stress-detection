@file:Suppress("FunctionNaming", "LongParameterList", "LongMethod", "CyclomaticComplexMethod", "MagicNumber")

package com.stressdetector.mobile.visual.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stressdetector.mobile.di.AppLocator
import com.stressdetector.mobile.domain.engine.VerbatimCueAnalyzer
import com.stressdetector.mobile.domain.engine.VerbatimSessionDetail
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.tabular
import com.stressdetector.mobile.visual.data.VisualCsvExport
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualDecision
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualModality
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPolicy
import com.stressdetector.mobile.visual.domain.VisualRecord
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VisualLane(val label: String) {
    ALL("Semua"),
    PHYSIO("Fisiologi"),
    VOICE("Suara"),
    FACE("Wajah"),
    BODY("Tubuh")
}

private enum class TrackTone { PHYSIO, THERMAL, VOICE, FACE, BODY }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VisualReviewPanel(detail: VerbatimSessionDetail, canPlay: Boolean, onPlay: (Long) -> Unit) {
    val context = LocalContext.current
    val clinical = MaterialTheme.clinicalColors
    val sessionId = detail.summary.sessionId
    val repository = remember(context) { AppLocator.visualObservationRepository(context) }
    var loadError by remember(sessionId) { mutableStateOf(false) }
    var actionStatus by remember(sessionId) { mutableStateOf<String?>(null) }
    val records by remember(repository, sessionId) {
        repository.observe(sessionId).catch {
            loadError = true
            emit(emptyList())
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    if (loadError) {
        Text("Bukti visual tidak dapat dibuka.", color = MaterialTheme.colorScheme.error)
        return
    }
    if (records.isEmpty()) return

    var lane by rememberSaveable(sessionId) { mutableStateOf(VisualLane.ALL) }
    var visible by rememberSaveable(sessionId, lane) { mutableStateOf(10) }
    var selectedId by rememberSaveable(sessionId) { mutableStateOf<String?>(null) }
    var lastReviewedId by rememberSaveable(sessionId) { mutableStateOf<String?>(null) }
    var exportConsent by rememberSaveable(sessionId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                actionStatus = runCatching {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri)) { "Destination unavailable" }.use {
                            VisualCsvExport.write(it, records)
                        }
                    }
                }.fold({ "Ringkasan visual tersimpan." }, { "Ringkasan visual tidak dapat disimpan." })
            }
        }
    }

    val totalCandidates = remember(records) {
        records.count { it.evidence.kind == VisualEventKind.CANDIDATE_CLOSED }
    }
    val briefShifts = remember(records) {
        records.count {
            it.evidence.kind == VisualEventKind.CANDIDATE_CLOSED &&
                it.evidence.temporalClass == VisualTemporalClass.BRIEF_FACIAL_SHIFT
        }
    }
    val observedRole = remember(records) { records.firstOrNull()?.evidence?.role }
    val durationMs = (detail.summary.endedAtMillis - detail.summary.startedAtMillis).coerceAtLeast(1L)
    val chart = remember(records, detail) { timelineTracks(records, detail) }
    val cueAnalyses = remember(detail.transcript) { VerbatimCueAnalyzer().analyzeSession(detail.transcript) }
    val candidates = remember(records, lane) {
        records.filter { it.evidence.kind == VisualEventKind.CANDIDATE_CLOSED && it.evidence.feature.lane() in displayed(lane) }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Observasi visual",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        buildString {
                            observedRole?.let { append("Dipantau: ${it.label()} · ") }
                            append("$totalCandidates kandidat gerakan")
                            if (briefShifts > 0) append(" · $briefShifts perubahan singkat (≤500 ms)")
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (records.none { it.evidence.kind == VisualEventKind.STOPPED }) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = clinical.surfaceSubtle
                ) {
                    Text(
                        "Cakupan akhir kamera belum tersedia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = clinical.marker,
                        modifier = Modifier.padding(horizontal = AppSpacing.Small, vertical = AppSpacing.Compact)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
            ) {
                VisualLane.entries.forEach { option ->
                    FilterChip(
                        selected = lane == option,
                        onClick = { lane = option },
                        label = { Text(option.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                chart.filter { lane == VisualLane.ALL || lane == it.lane }.forEach { track ->
                    TimelineTrack(track = track, durationMs = durationMs)
                }
            }

            if (lane == VisualLane.ALL || lane == VisualLane.FACE || lane == VisualLane.BODY) {
                HorizontalDivider(color = clinical.borderSubtle)
                if (candidates.isEmpty()) {
                    Text(
                        "Belum ada kandidat gerakan untuk ditinjau.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                        candidates.take(visible).forEach { record ->
                            val nearbyMarker = remember(record, detail.divergenceEvents, cueAnalyses) {
                                cooccurringMarkerLabel(record, detail, cueAnalyses)
                            }
                            CandidateRow(record = record, nearbyMarker = nearbyMarker, onClick = { selectedId = record.id })
                        }
                    }
                }
                if (candidates.size > visible) {
                    TextButton(
                        onClick = { visible += 10 },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Tampilkan lagi")
                    }
                }
            }

            HorizontalDivider(color = clinical.borderSubtle)

            OutlinedButton(
                onClick = { exportConsent = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpacing.Compact))
                Text("Ekspor ringkasan visual")
            }

            actionStatus?.let { message ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    lastReviewedId?.let { targetId ->
                        TextButton(
                            onClick = {
                                scope.launch {
                                    runCatching { repository.undoLastReview(sessionId, targetId) }
                                        .onSuccess { undone ->
                                            lastReviewedId = null
                                            actionStatus = if (undone) {
                                                "Perubahan tinjauan terakhir dibatalkan."
                                            } else {
                                                "Belum ada perubahan untuk dibatalkan."
                                            }
                                        }
                                        .onFailure {
                                            actionStatus = "Pembatalan tinjauan gagal."
                                        }
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Urungkan")
                        }
                    }
                }
            }
        }
    }

    records.firstOrNull { it.id == selectedId }?.let { record ->
        EvidenceDialog(
            record = record,
            detail = detail,
            canPlay = canPlay,
            onPlay = onPlay,
            onClose = { selectedId = null },
            onUndo = {
                scope.launch {
                    runCatching { repository.undoLastReview(sessionId, record.id) }
                        .onSuccess { undone ->
                            selectedId = null
                            lastReviewedId = null
                            actionStatus = if (undone) {
                                "Perubahan tinjauan terakhir dibatalkan."
                            } else {
                                "Belum ada perubahan untuk dibatalkan."
                            }
                        }
                        .onFailure {
                            selectedId = null
                            actionStatus = "Pembatalan tinjauan gagal."
                        }
                }
            }
        ) { decision, note ->
            scope.launch {
                runCatching { repository.review(sessionId, record.id, decision, note) }
                    .onSuccess {
                        selectedId = null
                        lastReviewedId = record.id
                        actionStatus = "Tinjauan tersimpan."
                    }
                    .onFailure {
                        actionStatus = "Tinjauan tidak dapat disimpan."
                        selectedId = null
                    }
            }
        }
    }
    if (exportConsent) {
        AlertDialog(
            onDismissRequest = { exportConsent = false },
            title = { Text("Ekspor ringkasan visual") },
            text = {
                Text(
                    "Berkas berisi waktu, peran, pengukuran gerakan, cakupan dan status tinjauan. " +
                        "Catatan psikolog, video, dan audio tidak disertakan. Simpan hanya jika semua pihak menyetujui."
                )
            },
            confirmButton = {
                Button(onClick = {
                    exportConsent = false
                    export.launch("ringkasan-visual.zip")
                }) { Text("Saya setuju, ekspor") }
            },
            dismissButton = { TextButton(onClick = { exportConsent = false }) { Text("Batal") } }
        )
    }
}

private data class Track(
    val lane: VisualLane,
    val tone: TrackTone,
    val label: String,
    val coverage: List<LongRange>,
    val markers: List<Long> = emptyList()
)

private fun timelineTracks(records: List<VisualRecord>, detail: VerbatimSessionDetail): List<Track> {
    val voiceCoverage = detail.transcript.mapNotNull { segment ->
        val start = segment.startTimestampUtc - detail.summary.startedAtMillis
        val end = segment.endTimestampUtc - detail.summary.startedAtMillis
        (start..end).takeIf { segment.isFinal && start >= 0 && end >= start }
    }
    val acoustic = detail.divergenceEvents.filter { it.channel.equals("audio", ignoreCase = true) }
    val physio = detail.divergenceEvents - acoustic.toSet()
    val resumeMarkers = records
        .map { it.evidence }
        .filter { it.kind == VisualEventKind.RESUMED || it.kind == VisualEventKind.BASELINE_RESET }
        .map { it.elapsedMs }
    fun visual(modality: VisualModality, tone: TrackTone, label: String): Track {
        val selected = records.map { it.evidence }.filter { it.feature?.modality == modality }
        val modalityMarkers = selected.filter { it.kind == VisualEventKind.CANDIDATE_CLOSED }.mapNotNull { it.apexMs }
        return Track(
            lane = if (modality == VisualModality.BODY) VisualLane.BODY else VisualLane.FACE,
            tone = tone,
            label = label,
            coverage = selected.filter { it.kind == VisualEventKind.OBSERVATION }
                .map { it.elapsedMs..it.endMs }
                .distinct(),
            markers = (modalityMarkers + resumeMarkers).distinct()
        )
    }
    return listOf(
        Track(VisualLane.PHYSIO, TrackTone.PHYSIO, "PPG, detak jantung, dan PRV", emptyList(), physio.map { it.markerElapsedMillis }),
        Track(
            VisualLane.PHYSIO,
            TrackTone.THERMAL,
            "Suhu kulit dan sekitar",
            emptyList(),
            detail.skinTemperatureSamples.filter { it.isValid }.map { it.elapsedMillis }
        ),
        Track(VisualLane.VOICE, TrackTone.VOICE, "Suara dan transkrip", voiceCoverage, acoustic.map { it.markerElapsedMillis }),
        visual(VisualModality.FACE, TrackTone.FACE, "Wajah"),
        visual(VisualModality.BODY, TrackTone.BODY, "Tubuh")
    )
}

@Composable
private fun TimelineTrack(track: Track, durationMs: Long) {
    val clinical = MaterialTheme.clinicalColors
    val neutral = MaterialTheme.colorScheme.outlineVariant
    val accent: Color = when (track.tone) {
        TrackTone.PHYSIO -> clinical.physiologicalChart
        TrackTone.THERMAL -> clinical.thermalChart
        TrackTone.VOICE -> clinical.acousticChart
        TrackTone.FACE -> clinical.prvChart
        TrackTone.BODY -> MaterialTheme.colorScheme.primary
    }
    val observedMs = track.coverage.sumOf { it.last - it.first }.coerceAtMost(durationMs)
    val coverage = when {
        track.coverage.isNotEmpty() -> "Terpantau ${elapsedLabel(observedMs)}"
        track.markers.isNotEmpty() -> "${track.markers.size} titik pengamatan"
        else -> "Data tidak cukup"
    }
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                track.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(AppSpacing.Compact))
            Text(
                coverage,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Canvas(
            Modifier.fillMaxWidth().height(18.dp).semantics {
                contentDescription = "${track.label}. $coverage. Bagian kosong menunjukkan waktu tanpa pengamatan."
            }
        ) {
            fun x(ms: Long) = size.width * (ms.toDouble() / durationMs).coerceIn(0.0, 1.0).toFloat()
            val center = size.height / 2
            drawLine(neutral, Offset(0f, center), Offset(size.width, center), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            track.coverage.forEach { interval ->
                drawLine(accent, Offset(x(interval.first), center), Offset(x(interval.last), center), 4.dp.toPx(), StrokeCap.Round)
            }
            track.markers.forEach { drawCircle(accent, 3.5.dp.toPx(), Offset(x(it), center)) }
        }
    }
}

@Composable
private fun CandidateRow(record: VisualRecord, nearbyMarker: String?, onClick: () -> Unit) {
    val clinical = MaterialTheme.clinicalColors
    val decision = record.review?.decision ?: VisualDecision.PENDING
    val badgeColor = when (decision) {
        VisualDecision.CONFIRMED -> clinical.physiological
        VisualDecision.DISMISSED -> MaterialTheme.colorScheme.onSurfaceVariant
        VisualDecision.PENDING -> clinical.marker
    }
    val durationMs = record.evidence.durationMs ?: (record.evidence.endMs - record.evidence.elapsedMs).coerceAtLeast(0L)
    val subTag = record.evidence.blockingZone?.let { " · ${it.liveLabel()}" }
        ?: record.evidence.pacifyingGesture?.let { " · ${it.liveLabel()}" }
        ?: when (record.evidence.temporalClass) {
            VisualTemporalClass.MICRO_EXPRESSION_CANDIDATE -> " · Kandidat mikro-ekspresi ($durationMs ms)"
            VisualTemporalClass.BRIEF_FACIAL_SHIFT -> " · Perubahan singkat ($durationMs ms)"
            else -> ""
        }
    val briefBadge = subTag
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = clinical.surfaceSubtle,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.Small, vertical = AppSpacing.Compact),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${elapsedLabel(record.evidence.elapsedMs)} · ${record.evidence.feature.label()}",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.Medium
                )
                val notePreview = record.review?.note?.takeIf { it.isNotBlank() }
                Text(
                    if (notePreview != null) {
                        "${decision.label()}$briefBadge · $notePreview"
                    } else {
                        "${decision.label()} · ${record.evidence.role.label()}$briefBadge"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                nearbyMarker?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EvidenceDialog(
    record: VisualRecord,
    detail: VerbatimSessionDetail,
    canPlay: Boolean,
    onPlay: (Long) -> Unit,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onSave: (VisualDecision, String) -> Unit
) {
    val clinical = MaterialTheme.clinicalColors
    val evidence = record.evidence
    val revKey = record.reviewHistory.size
    var note by rememberSaveable(record.id, revKey) { mutableStateOf(record.review?.note.orEmpty()) }
    var decision by rememberSaveable(record.id, revKey) { mutableStateOf(record.review?.decision ?: VisualDecision.PENDING) }
    var technical by rememberSaveable(record.id) { mutableStateOf(false) }
    var historyExpanded by rememberSaveable(record.id) { mutableStateOf(false) }
    val offset = evidence.audioOffsetMs?.takeIf {
        (evidence.clockUncertaintyMs ?: Long.MAX_VALUE) <= VisualPolicy.MAX_SYNC_UNCERTAINTY_MS &&
            it in 0 until detail.summary.audioDurationMs
    }
    val utterance = offset?.let { time ->
        detail.transcript.firstOrNull { it.isFinal && time in it.startOffsetMs..it.endOffsetMs }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(evidence.feature.label()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
                Text(
                    "${elapsedLabel(evidence.elapsedMs)}–${elapsedLabel(evidence.endMs)} · ${evidence.role.label()}",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cooccurringMarkerLabel(record, detail, VerbatimCueAnalyzer().analyzeSession(detail.transcript))?.let { nearby ->
                    Text(
                        nearby,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                utterance?.let {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = clinical.surfaceSubtle
                    ) {
                        Text(
                            it.displayText,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(AppSpacing.Small)
                        )
                    }
                }
                if (offset != null && canPlay) {
                    OutlinedButton(
                        onClick = {
                            onClose()
                            onPlay(offset)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Putar dari waktu ini")
                    }
                } else {
                    Text(
                        "Pemutaran dari waktu ini tidak tersedia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { technical = !technical }
                        .semantics { stateDescription = if (technical) "Terbuka" else "Tertutup" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Detail pengukuran", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Icon(
                        if (technical) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                AnimatedVisibility(visible = technical) {
                    val baseline = evidence.baseline?.let { String.format(Locale.US, "%.3f", it) } ?: "—"
                    val measured = evidence.observed?.let { String.format(Locale.US, "%.3f", it) } ?: "—"
                    val zScore = evidence.robustZ?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
                    val conf = evidence.confidence?.let {
                        String.format(Locale.US, " · Kepercayaan %.0f%%", (it * 100.0).coerceIn(0.0, 100.0))
                    }.orEmpty()
                    val asym = evidence.asymmetry?.let { String.format(Locale.US, " · Asimetri %.3f", it) }.orEmpty()
                    val durationMs = evidence.durationMs ?: (evidence.endMs - evidence.elapsedMs).coerceAtLeast(0L)
                    val riseMs = evidence.riseToApexMs ?: evidence.apexMs?.let { (it - evidence.elapsedMs).coerceAtLeast(0L) }
                    val unitLabel = when (evidence.feature?.unit) {
                        "degrees" -> "°"
                        "ratio" -> "rasio"
                        else -> "indeks"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
                        evidence.feature?.anatomicalRef?.let {
                            Text("Referensi: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        evidence.blockingZone?.let { zone ->
                            Text("Zona blocking: ${zone.liveLabel()}", style = MaterialTheme.typography.bodySmall, color = clinical.marker)
                        }
                        evidence.pacifyingGesture?.let { gesture ->
                            Text("Gestur menenangkan diri: ${gesture.liveLabel()}", style = MaterialTheme.typography.bodySmall, color = clinical.prv)
                        }
                        evidence.behavioralState?.let { state ->
                            Text("Status acuan perilaku: ${state.liveLabel(100)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        evidence.peakVelocityPerSec?.let { vel ->
                            Text(
                                String.format(Locale.US, "Kecepatan puncak titik jangkar: %.2f unit/dtk", vel),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "Acuan $baseline · Puncak $measured $unitLabel · Deviasi z $zScore$conf$asym",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Durasi $durationMs ms · Menuju puncak ${riseMs ?: "—"} ms · Waktu ±${evidence.clockUncertaintyMs ?: "—"} ms",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Estimasi berbasis landmark/blendshape MediaPipe (${evidence.policyVersion}); bukan diagnosis atau FACS AU tervalidasi.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    "Tinjauan klinisi (terpisah dari bukti pengukuran)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                ) {
                    VisualDecision.entries.forEach { choice ->
                        FilterChip(
                            selected = decision == choice,
                            onClick = { decision = choice },
                            label = { Text(choice.label()) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 2_000) note = it },
                    label = { Text("Catatan psikolog") },
                    supportingText = { Text("Tersimpan terenkripsi lokal · tidak ikut diekspor CSV") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (record.reviewHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { historyExpanded = !historyExpanded }
                            .semantics { stateDescription = if (historyExpanded) "Terbuka" else "Tertutup" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Riwayat tinjauan (${record.reviewHistory.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            if (historyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    AnimatedVisibility(visible = historyExpanded) {
                        val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
                            record.reviewHistory.asReversed().forEach { rev ->
                                val stamp = timeFmt.format(Date(rev.updatedAtUtcMs))
                                val summary = buildString {
                                    append("Revisi #${rev.revision} · ${rev.decision.label()} · $stamp")
                                    if (rev.note.isNotBlank()) append(" — ${rev.note}")
                                }
                                Text(
                                    summary,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onUndo,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Urungkan perubahan terakhir")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(decision, note) }) { Text("Simpan tinjauan") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Tutup") } }
    )
}

private fun cooccurringMarkerLabel(
    record: VisualRecord,
    detail: VerbatimSessionDetail,
    cueAnalyses: Map<String, com.stressdetector.mobile.domain.engine.VerbatimCueAnalysis> = emptyMap()
): String? {
    val start = record.evidence.elapsedMs
    val audioOffset = record.evidence.audioOffsetMs
    val nearestEvent = detail.divergenceEvents.minByOrNull { abs(it.markerElapsedMillis - start) }
        ?.takeIf { abs(it.markerElapsedMillis - start) <= 10_000L }
    val nearestCue = if (audioOffset != null) {
        cueAnalyses.values
            .flatMap { it.cues }
            .minByOrNull { abs(it.startOffsetMs - audioOffset) }
            ?.takeIf { abs(it.startOffsetMs - audioOffset) <= 10_000L }
    } else {
        null
    }
    val nearestPause = if (audioOffset != null) {
        detail.transcript
            .filter { it.isFinal && abs(it.startOffsetMs - audioOffset) <= 10_000L }
            .mapNotNull { seg ->
                val item = cueAnalyses[seg.id]
                VerbatimCueAnalyzer.formatPauseMarker(item?.precedingPauseMs, item?.isSpeakerTurnLatency == true)
                    ?.let { marker -> abs(seg.startOffsetMs - audioOffset) to (marker to seg.startOffsetMs) }
            }
            .minByOrNull { it.first }
            ?.second
    } else {
        null
    }
    val parts = buildList {
        nearestEvent?.let {
            val source = if (it.channel.equals("audio", ignoreCase = true)) "suara" else "fisiologis"
            add("penanda $source pada ${elapsedLabel(it.markerElapsedMillis)}")
        }
        nearestCue?.let {
            add("cue ${it.type.label.lowercase()} «${it.matchedText}» (${elapsedLabel(it.startOffsetMs)})")
        }
        nearestPause?.let { (marker, tsMs) ->
            add("jeda respons $marker (${elapsedLabel(tsMs)})")
        }
    }
    if (parts.isEmpty()) return null
    return "Berdekatan dengan ${parts.joinToString(" & ")} — tinjau konteks percakapan"
}

private fun displayed(lane: VisualLane): Set<VisualLane> =
    if (lane == VisualLane.ALL) setOf(VisualLane.ALL, VisualLane.FACE, VisualLane.BODY) else setOf(lane)

private fun VisualFeature?.lane(): VisualLane = if (this?.modality == VisualModality.BODY) {
    VisualLane.BODY
} else {
    VisualLane.FACE
}

private fun VisualFeature?.label(): String = when (this) {
    VisualFeature.BROW_MOVEMENT -> "Gerakan alis teramati"
    VisualFeature.BROW_OUTER_RAISE -> "Angkatan alis luar (AU2)"
    VisualFeature.BROW_LOWER -> "Penurunan alis"
    VisualFeature.BROW_TENSION_COMPOSITE -> "Ketegangan alis (AU1+2+4)"
    VisualFeature.EYE_BLINK_TIGHTEN -> "Kedipan / pengencangan kelopak"
    VisualFeature.LIP_CORNER_PULL -> "Tarikan sudut bibir"
    VisualFeature.LIP_DIMPLER -> "Dimpler sudut bibir (AU14)"
    VisualFeature.LIP_CORNER_DEPRESS -> "Penurunan sudut bibir"
    VisualFeature.LIP_STRETCH -> "Peregangan bibir (AU20)"
    VisualFeature.LIP_PRESS_TIGHTEN -> "Ketegangan bibir"
    VisualFeature.JAW_OPEN -> "Pembukaan rahang"
    VisualFeature.HEAD_YAW -> "Rotasi kepala (menoleh)"
    VisualFeature.HEAD_PITCH -> "Anggukan kepala"
    VisualFeature.HEAD_ROLL -> "Kemiringan kepala"
    VisualFeature.GAZE_HORIZONTAL -> "Pergeseran arah pandang horizontal"
    VisualFeature.GAZE_VERTICAL -> "Pergeseran arah pandang vertikal"
    VisualFeature.SHOULDER_TILT -> "Perubahan kemiringan bahu"
    VisualFeature.SHOULDER_ELEVATION -> "Elevasi bahu"
    VisualFeature.TORSO_LEAN -> "Pergeseran kemiringan torso"
    VisualFeature.BODY_ORIENTATION -> "Rotasi orientasi tubuh"
    VisualFeature.HAND_ACTIVITY -> "Aktivitas gerakan tangan"
    VisualFeature.SELF_CONTACT_PROXIMITY -> "Kontak tangan ke area wajah"
    VisualFeature.BLOCKING_BEHAVIOR -> "Postur penghalang (blocking)"
    VisualFeature.PACIFYING_GESTURE -> "Gestur menenangkan diri (self-adaptor)"
    null -> "Gerakan teramati"
}

private fun VisualDecision.label(): String = when (this) {
    VisualDecision.PENDING -> "Perlu ditinjau"
    VisualDecision.CONFIRMED -> "Dikonfirmasi"
    VisualDecision.DISMISSED -> "Dikesampingkan"
}

private fun elapsedLabel(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1_000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
