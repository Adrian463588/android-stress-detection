@file:Suppress("FunctionNaming", "LongParameterList", "LongMethod", "CyclomaticComplexMethod", "MagicNumber", "TooManyFunctions")

package com.stressdetector.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.PsdBin
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.shared.PpgType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PPI_MIN_Y_MS = 300f
private const val PPI_MAX_Y_MS = 1600f
private const val PSD_MAX_FREQ_HZ = 0.45f
private const val PSD_LF_END_HZ = 0.15f
private const val PSD_LF_START_HZ = 0.04f
private const val PSD_HF_END_HZ = 0.40f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun VerbatimPrvAnalysisSurface(
    reports: List<DetailedPrvReport>,
    isLiveSession: Boolean,
    canReviewAudio: Boolean,
    playbackPositionMs: Long,
    onSeekToOffsetMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onExportPdf: (() -> Unit)? = null,
    onExportPpiCsv: (() -> Unit)? = null,
    onExportPrvWindowsCsv: (() -> Unit)? = null,
    onExportZip: (() -> Unit)? = null,
    initialChannel: PpgType? = null
) {
    val clinical = MaterialTheme.clinicalColors
    val availableChannels = remember(reports) {
        listOf(PpgType.GREEN, PpgType.IR).filter { ch -> reports.any { it.channel == ch } }
    }
    var selectedChannel by rememberSaveable { mutableStateOf(initialChannel ?: PpgType.GREEN) }
    LaunchedEffect(availableChannels) {
        if (availableChannels.isNotEmpty() && selectedChannel !in availableChannels) {
            selectedChannel = availableChannels.first()
        }
    }

    val channelReports = remember(reports, selectedChannel) {
        reports.filter { it.channel == selectedChannel }
    }
    var selectedReportIdx by rememberSaveable(selectedChannel, channelReports.size) {
        val preferred = channelReports.indexOfFirst { it.windowKind == PrvWindowKind.RESTING_300S }
            .takeIf { it >= 0 }
            ?: channelReports.indexOfFirst { it.windowKind == PrvWindowKind.STANDARD_300S }.takeIf { it >= 0 }
            ?: 0
        mutableIntStateOf(preferred.coerceAtLeast(0))
    }
    val activeReport = channelReports.getOrNull(selectedReportIdx) ?: channelReports.firstOrNull()
    var showRangeMenu by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var selectedBeatTooltip by remember(activeReport) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Medium)
    ) {
        if (onBack != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                    Column {
                        Text("Analisis PRV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            channelDisplayName(selectedChannel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Strict independent channel selector (Green vs IR never fused)
        if (availableChannels.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
            ) {
                listOf(PpgType.GREEN, PpgType.IR).forEach { ch ->
                    val enabled = ch in availableChannels
                    FilterChip(
                        selected = selectedChannel == ch && enabled,
                        onClick = { if (enabled) selectedChannel = ch },
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = { Text(channelDisplayName(ch)) }
                    )
                }
            }
        }

        if (activeReport == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, clinical.borderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)
                ) {
                    Text(
                        if (isLiveSession) "Mengumpulkan pratinjau PRV PPG…" else "Data PRV PPG tidak tersedia",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (isLiveSession) {
                            "Dibutuhkan minimal 15 detik interval nadi bersih dari Galaxy Watch untuk " +
                                "menampilkan tachogram, Poincaré, dan RMSSD."
                        } else {
                            "Sesi ini direkam tanpa sinyal PPG Galaxy Watch yang lolos kendali mutu."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // Analysis range dropdown + preview indicator
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, clinical.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = channelReports.size > 1) { showRangeMenu = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Rentang analisis",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                activeReport.windowLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (activeReport.isPreview) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    "Pratinjau ${activeReport.windowSeconds} dtk",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (channelReports.size > 1) {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih rentang analisis")
                        }
                    }
                    DropdownMenu(expanded = showRangeMenu, onDismissRequest = { showRangeMenu = false }) {
                        channelReports.forEachIndexed { idx, option ->
                            DropdownMenuItem(
                                text = { Text("${option.windowLabel} (${option.validIntervalCount} ketukan)") },
                                onClick = {
                                    selectedReportIdx = idx
                                    showRangeMenu = false
                                }
                            )
                        }
                    }
                }

                Divider(color = clinical.borderSubtle)

                // Hero KPI row (Rata-rata nadi | RMSSD) matching 04 — Detailed PRV analysis
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.Medium)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Rata-rata nadi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            activeReport.meanHrBpm?.let { "${it.roundToInt()}" } ?: "—",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold
                        )
                        Text("BPM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(
                            "RMSSD",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            activeReport.rmssdMs?.let { "${it.roundToInt()}" } ?: "—",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = clinical.physiological
                        )
                        Text("ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 1. Interactive Pulse Interval (PPI Tachogram)
        PrvTachogramCard(
            report = activeReport,
            playbackPositionMs = playbackPositionMs,
            canSeek = canReviewAudio && !isLiveSession,
            tooltipText = selectedBeatTooltip,
            onTapBeat = { sample ->
                val sec = sample.startElapsedMs / 1_000L
                selectedBeatTooltip = "${formatSecLabel(sec)} · ${sample.ppiMs.roundToInt()} ms · ${sample.hrBpm.roundToInt()} BPM"
                if (canReviewAudio && !isLiveSession) {
                    onSeekToOffsetMs(sample.startElapsedMs.coerceAtLeast(0L))
                }
            }
        )

        // 2. Poincare Plot
        PrvPoincareCard(report = activeReport)

        // 3. Gated Frequency-Domain PRV (Welch PSD)
        PrvFrequencyCard(report = activeReport)

        // 4. Complete Parameter PRV Table
        PrvParametersTableCard(report = activeReport)

        // 5. Export action
        if (onExportPdf != null || onExportPpiCsv != null || onExportPrvWindowsCsv != null || onExportZip != null) {
            Button(
                onClick = { showExportSheet = true },
                enabled = !isLiveSession,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.size(AppSpacing.Compact))
                Text(
                    if (isLiveSession) "Ekspor hasil tersedia setelah sesi disimpan" else "Ekspor hasil",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Explicit scientific scope & deferred notice
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = clinical.surfaceSubtle,
            border = BorderStroke(1.dp, clinical.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Bukan pengganti HRV ECG klinis · Hanya dukungan keputusan",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "PRV diturunkan dari gelombang pulsa optik PPG (${channelDisplayName(activeReport.channel)}, " +
                        "${activeReport.algorithmVersion}) dengan jendela terpisah dari ECG. " +
                        "Indeks PNS/SNS, Readiness %, Physiological Age, dan Laju Pernapasan ditunda hingga tervalidasi klinis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showExportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.Screen, vertical = AppSpacing.Medium),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
            ) {
                Text("Ekspor Analisis PRV", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                onExportPdf?.let { action ->
                    Button(
                        onClick = {
                            showExportSheet = false
                            action()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Laporan ringkas PDF (de-identified)") }
                }
                onExportPpiCsv?.let { action ->
                    OutlinedButton(
                        onClick = {
                            showExportSheet = false
                            action()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Deret interval PPI (ppi.csv)") }
                }
                onExportPrvWindowsCsv?.let { action ->
                    OutlinedButton(
                        onClick = {
                            showExportSheet = false
                            action()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Ringkasan jendela PRV (prv_windows.csv)") }
                }
                onExportZip?.let { action ->
                    OutlinedButton(
                        onClick = {
                            showExportSheet = false
                            action()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Paket sesi lengkap (ZIP v3)") }
                }
                Spacer(Modifier.height(AppSpacing.Medium))
            }
        }
    }
}

@Composable
private fun PrvTachogramCard(
    report: DetailedPrvReport,
    playbackPositionMs: Long,
    canSeek: Boolean,
    tooltipText: String?,
    onTapBeat: (PpiIntervalSample) -> Unit
) {
    val clinical = MaterialTheme.clinicalColors
    val valid = remember(report) { report.ppiSeries.filter { it.isValid } }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pulse interval", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    channelDisplayName(report.channel),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (valid.isEmpty()) {
                Text(
                    "Interval nadi valid belum mencukupi untuk membentuk grafik tachogram.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val minPpi = (valid.minOf { it.ppiMs } - 40f).coerceAtLeast(PPI_MIN_Y_MS)
                val maxPpi = (valid.maxOf { it.ppiMs } + 40f).coerceAtMost(PPI_MAX_Y_MS)
                val ySpan = max(60f, maxPpi - minPpi)
                val startMs = report.rangeStartElapsedMs
                val endMs = max(startMs + 1_000L, report.rangeEndElapsedMs)
                val tSpan = (endMs - startMs).toFloat()

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.height(148.dp).padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${maxPpi.roundToInt()} ms", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                        Text(
                            "${((minPpi + maxPpi) / 2f).roundToInt()} ms",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        )
                        Text("${minPpi.roundToInt()} ms", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                    }
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(148.dp)
                            .pointerInput(report, canSeek) {
                                detectTapGestures { tapOffset ->
                                    if (size.width <= 0) return@detectTapGestures
                                    val fraction = (tapOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val tapMs = startMs + (fraction * tSpan).toLong()
                                    val nearest = valid.minByOrNull { abs(it.startElapsedMs - tapMs) }
                                    if (nearest != null) onTapBeat(nearest)
                                }
                            }
                            .semantics {
                                contentDescription = "Grafik pulse interval ${report.channel.name} dari ${report.windowLabel}"
                            }
                    ) {
                        val h = size.height
                        val w = size.width
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = h * frac
                            drawLine(clinical.borderSubtle, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                        }
                        var prevX: Float? = null
                        var prevY: Float? = null
                        var prevIdx = -10
                        report.ppiSeries.forEach { sample ->
                            if (!sample.isValid) {
                                prevX = null
                                prevY = null
                                return@forEach
                            }
                            val x = ((sample.endElapsedMs - startMs) / tSpan).coerceIn(0f, 1f) * w
                            val y = h - ((sample.ppiMs - minPpi) / ySpan).coerceIn(0f, 1f) * h
                            val px = prevX
                            val py = prevY
                            if (px != null && py != null && sample.peakIndex == prevIdx + 1) {
                                drawLine(clinical.acoustic, Offset(px, py), Offset(x, y), strokeWidth = 2.dp.toPx())
                            }
                            if (valid.size <= 160) {
                                drawCircle(clinical.acoustic, radius = 2.5.dp.toPx(), center = Offset(x, y))
                            }
                            prevX = x
                            prevY = y
                            prevIdx = sample.peakIndex
                        }
                        if (playbackPositionMs in startMs..endMs) {
                            val cursorX = ((playbackPositionMs - startMs) / tSpan).coerceIn(0f, 1f) * w
                            drawLine(clinical.recording, Offset(cursorX, 0f), Offset(cursorX, h), strokeWidth = 2.dp.toPx())
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 54.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatSecLabel(startMs / 1_000L), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                    Text(
                        formatSecLabel(((startMs + endMs) / 2L) / 1_000L),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Text(formatSecLabel(endMs / 1_000L), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                }
                Text(
                    tooltipText ?: if (canSeek) {
                        "Ketuk titik interval pada grafik untuk memutar audio pada momen tersebut."
                    } else {
                        "Grafik terputus pada jeda sinyal; tidak ada bridging antarsegmen."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PrvPoincareCard(report: DetailedPrvReport) {
    val clinical = MaterialTheme.clinicalColors
    val poincare = report.poincare
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
            Text("Poincaré plot", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (poincare == null || poincare.points.isEmpty()) {
                Text(
                    "Pasangan interval berurutan (PPI_n, PPI_n+1) tidak mencukupi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val pMin = max(300f, poincare.points.minOf { min(it.ppiNMs, it.ppiNextMs) } - 45f)
                val pMax = min(1550f, poincare.points.maxOf { max(it.ppiNMs, it.ppiNextMs) } + 45f)
                val span = max(80f, pMax - pMin)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.height(210.dp).padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${pMax.roundToInt()}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                        Text(
                            "${((pMin + pMax) / 2f).roundToInt()}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        )
                        Text("${pMin.roundToInt()}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                    }
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = 220.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .semantics {
                                contentDescription =
                                    "Poincare plot SD1 ${poincare.sd1Ms.roundToInt()} ms SD2 ${poincare.sd2Ms.roundToInt()} ms"
                            }
                    ) {
                        val side = min(size.width, size.height)
                        val left = (size.width - side) / 2f
                        val top = (size.height - side) / 2f
                        val bottom = top + side
                        val right = left + side

                        drawRect(
                            color = clinical.borderSubtle,
                            topLeft = Offset(left, top),
                            size = Size(side, side),
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawLine(clinical.borderSubtle, Offset(left, bottom), Offset(right, top), strokeWidth = 1.dp.toPx())
                        val mid = (pMin + pMax) / 2f
                        val midFrac = ((mid - pMin) / span).coerceIn(0f, 1f)
                        drawLine(
                            clinical.borderSubtle,
                            Offset(left + midFrac * side, top),
                            Offset(left + midFrac * side, bottom),
                            strokeWidth = 0.8.dp.toPx()
                        )
                        drawLine(
                            clinical.borderSubtle,
                            Offset(left, bottom - midFrac * side),
                            Offset(right, bottom - midFrac * side),
                            strokeWidth = 0.8.dp.toPx()
                        )

                        poincare.points.forEach { pt ->
                            val x = left + ((pt.ppiNMs - pMin) / span).coerceIn(0f, 1f) * side
                            val y = bottom - ((pt.ppiNextMs - pMin) / span).coerceIn(0f, 1f) * side
                            drawCircle(clinical.physiological.copy(alpha = 0.65f), radius = 3.dp.toPx(), center = Offset(x, y))
                        }

                        val mean = report.meanPpiMs
                        if (mean != null) {
                            val cos45 = cos(Math.PI / 4.0)
                            val sin45 = sin(Math.PI / 4.0)
                            val path = Path()
                            val steps = 48
                            for (i in 0..steps) {
                                val theta = (2.0 * Math.PI * i) / steps
                                val xLoc = poincare.sd2Ms * cos(theta)
                                val yLoc = poincare.sd1Ms * sin(theta)
                                val pxVal = mean + (xLoc * cos45 - yLoc * sin45).toFloat()
                                val pyVal = mean + (xLoc * sin45 + yLoc * cos45).toFloat()
                                val x = left + ((pxVal - pMin) / span).coerceIn(0f, 1f) * side
                                val y = bottom - ((pyVal - pMin) / span).coerceIn(0f, 1f) * side
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path,
                                color = clinical.physiological,
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                )
                            )
                        }
                    }
                }
                Text(
                    text = "PPI (ms) · n = ${poincare.pairCount} pasangan berurutan " +
                        "(SD1 ${fmt1(poincare.sd1Ms)} ms, SD2 ${fmt1(poincare.sd2Ms)} ms)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PrvFrequencyCard(report: DetailedPrvReport) {
    val clinical = MaterialTheme.clinicalColors
    val spec = report.spectral
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Frequency-domain PRV", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (spec.status == SpectralStatus.AVAILABLE) "Welch 4 Hz" else "Dinonaktifkan",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (spec.status == SpectralStatus.AVAILABLE) {
                        clinical.physiological
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (spec.status == SpectralStatus.AVAILABLE && spec.psdBins.isNotEmpty()) {
                val bins = spec.psdBins.sortedBy { it.frequencyHz }
                val maxP = max(1f, bins.maxOf { it.powerMs2PerHz })
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .semantics { contentDescription = "Power spectral density PRV rentang LF dan HF" }
                ) {
                    val w = size.width
                    val h = size.height
                    val lfX1 = (PSD_LF_START_HZ / PSD_MAX_FREQ_HZ) * w
                    val lfX2 = (PSD_LF_END_HZ / PSD_MAX_FREQ_HZ) * w
                    val hfX2 = (PSD_HF_END_HZ / PSD_MAX_FREQ_HZ) * w
                    drawRect(
                        color = clinical.acoustic.copy(alpha = 0.14f),
                        topLeft = Offset(lfX1, 0f),
                        size = androidx.compose.ui.geometry.Size((lfX2 - lfX1).coerceAtLeast(0f), h)
                    )
                    drawRect(
                        color = clinical.physiological.copy(alpha = 0.14f),
                        topLeft = Offset(lfX2, 0f),
                        size = androidx.compose.ui.geometry.Size((hfX2 - lfX2).coerceAtLeast(0f), h)
                    )
                    listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        drawLine(clinical.borderSubtle, Offset(0f, h * frac), Offset(w, h * frac), strokeWidth = 1.dp.toPx())
                    }
                    val path = Path()
                    bins.forEachIndexed { idx, bin: PsdBin ->
                        val x = (bin.frequencyHz.coerceIn(0f, PSD_MAX_FREQ_HZ) / PSD_MAX_FREQ_HZ) * w
                        val y = h - (bin.powerMs2PerHz / maxP).coerceIn(0f, 1f) * h
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = clinical.physiological, style = Stroke(width = 2.dp.toPx()))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0", style = MaterialTheme.typography.labelMedium)
                    Text("0,04", style = MaterialTheme.typography.labelMedium)
                    Text("0,15 LF|HF", style = MaterialTheme.typography.labelMedium)
                    Text("0,40 Hz", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                val gateReason = when (spec.status) {
                    SpectralStatus.DURATION_BELOW_300S ->
                        "Analisis frekuensi (LF, HF, LF/HF) memerlukan rekaman minimal 5 menit (300 detik)."
                    SpectralStatus.GAP_EXCEEDED ->
                        "Analisis frekuensi ditolak karena terdapat jeda sinyal > 5 detik."
                    SpectralStatus.NON_STATIONARY ->
                        "Analisis frekuensi ditolak karena ritme sinyal berubah signifikan (non-stasioner)."
                    SpectralStatus.INSUFFICIENT_QUALITY,
                    SpectralStatus.AVAILABLE ->
                        "Analisis frekuensi ditolak karena cakupan interval valid < 85%."
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = clinical.surfaceSubtle
                ) {
                    Text(
                        gateReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.Small)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrvParametersTableCard(report: DetailedPrvReport) {
    val clinical = MaterialTheme.clinicalColors
    val spec = report.spectral
    val rows = listOf(
        "Mean PPI" to fmtUnit(report.meanPpiMs, "ms", 0),
        "Median PPI" to fmtUnit(report.medianPpiMs, "ms", 0),
        "SDNN (N-1)" to fmtUnit(report.sdnnMs, "ms", 1),
        "RMSSD" to fmtUnit(report.rmssdMs, "ms", 1),
        "SD1" to fmtUnit(report.poincare?.sd1Ms, "ms", 1),
        "SD2" to fmtUnit(report.poincare?.sd2Ms, "ms", 1),
        "Rasio SD2/SD1" to fmtUnit(report.poincare?.sd2Sd1Ratio, "", 2),
        "pNN50" to fmtUnit(report.pnn50Pct, "%", 1),
        "LF (0,04–0,15 Hz)" to if (spec.status == SpectralStatus.AVAILABLE) fmtUnit(spec.lfPowerMs2, "ms²", 1) else "Terkunci (<300s/gate)",
        "HF (0,15–0,40 Hz)" to if (spec.status == SpectralStatus.AVAILABLE) fmtUnit(spec.hfPowerMs2, "ms²", 1) else "Terkunci (<300s/gate)",
        "Rasio LF/HF" to if (spec.status == SpectralStatus.AVAILABLE) fmtUnit(spec.lfHfRatio, "", 2) else "—",
        "LF n.u. / HF n.u." to if (spec.status == SpectralStatus.AVAILABLE) {
            "${fmt1(spec.lfNormalizedNu)} / ${fmt1(spec.hfNormalizedNu)} n.u."
        } else {
            "—"
        },
        "Cakupan valid" to String.format(
            Locale.US,
            "%.1f%% (%d valid / %d kandidat)",
            report.validCoveragePct,
            report.validIntervalCount,
            report.totalCandidateCount
        ),
        "Versi algoritme" to report.algorithmVersion
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Parameter PRV", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            rows.forEachIndexed { idx, (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (idx < rows.lastIndex) {
                    Divider(color = clinical.borderSubtle)
                }
            }
        }
    }
}

private fun channelDisplayName(channel: PpgType): String = when (channel) {
    PpgType.GREEN -> "PPG Green"
    PpgType.IR -> "PPG IR"
    PpgType.RED -> "PPG Red (Diagnostik)"
}

private fun fmt1(value: Float?): String = value?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

private fun fmtUnit(value: Float?, unit: String, decimals: Int): String {
    if (value == null || !value.isFinite()) return "—"
    val num = String.format(Locale.US, "%.${decimals}f", value)
    return if (unit.isBlank()) num else "$num $unit"
}

private fun formatSecLabel(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", s / 60L, s % 60L)
}
