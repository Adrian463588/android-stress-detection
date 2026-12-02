@file:Suppress("FunctionNaming", "LongParameterList", "LongMethod")

package com.stressdetector.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.data.WatchConnectionStatus
import com.stressdetector.mobile.domain.PpgChartData
import com.stressdetector.mobile.domain.PpgChartMode
import com.stressdetector.mobile.ui.components.TransportDiagnosticsCard
import com.stressdetector.mobile.ui.components.TransportUiState
import com.stressdetector.mobile.ui.home.RecordingCompanion

private const val SESSION_DURATION_SEC = 300
private const val FOCUS_RING_SIZE_DP = 156
private const val FOCUS_RING_STROKE_DP = 10
private const val FULL_SWEEP_DEGREES = 360f
private const val START_ANGLE_TOP = -90f

// ─── Root Screen ──────────────────────────────────────────────────────────────

@Composable
fun MonitoringScreen(
    progress: Float,
    elapsedMillis: Long,
    recordingSignalLabel: String,
    greenSamples: Int,
    irSamples: Int,
    redDiagnosticSamples: Int = 0,
    greenChart: PpgChartData = PpgChartData.empty(),
    irChart: PpgChartData = PpgChartData.empty(),
    redChart: PpgChartData = PpgChartData.empty("Menunggu data diagnostik"),
    connectionStatus: WatchConnectionStatus = WatchConnectionStatus.RECORDING,
    connectionPhase: String = "STREAMING",
    phoneMessage: String = "Menunggu status phone",
    terminalReceiptReceived: Boolean = false,
    transportComplete: Boolean = false,
    transportIncomplete: Boolean = false,
    transportFailureReason: String? = null,
    observedDataElapsedMillis: Long = 0L,
    appliedBatchCount: Int = 0,
    duplicateBatchCount: Int = 0,
    outOfOrderBatchCount: Int = 0,
    missingSequenceCount: Long = 0L,
    highestGreenSequence: Long = 0L,
    highestIrSequence: Long = 0L,
    highestRedDiagnosticSequence: Long = 0L,
    modelStatus: String = "Warm-up / menunggu core",
    debugLivePpgCaptureAvailable: Boolean = false,
    debugLivePpgCaptureEnabled: Boolean = false,
    twoColumnLayout: Boolean = false,
    onDebugLivePpgCaptureEnabledChange: (Boolean) -> Unit = {},
    onStop: () -> Unit
) {
    val honestConnectionPhase = honestConnectionPhase(connectionStatus, connectionPhase)
    var diagnosticsExpanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = AppSpacing.Screen, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MonitoringHeader(
            progress = progress,
            elapsedMillis = elapsedMillis,
            connectionPhase = honestConnectionPhase
        )
        StopButton(onStop = onStop)
        RecordingCompanion(recordingSignalLabel)
        SignalStatusCard(
            connectionPhase = honestConnectionPhase,
            modelStatus = modelStatus,
            qualityTier = greenChart.qualityTier ?: irChart.qualityTier,
            observedSamples = maxOf(greenChart.acceptedSampleCount, irChart.acceptedSampleCount)
        )
        MonitoringDiagnosticsDisclosure(
            expanded = diagnosticsExpanded,
            onToggle = { diagnosticsExpanded = !diagnosticsExpanded }
        )
        if (diagnosticsExpanded) {
            TransportDiagnosticsCard(
                state = TransportUiState(
                    connectionStatus = connectionStatus,
                    connectionMessage = phoneMessage,
                    nodeCount = if (connectionStatus == WatchConnectionStatus.DISCONNECTED) 0 else 1,
                    lastNodeIds = emptyList(),
                    isRecording = true,
                    isStreaming = honestConnectionPhase == "STREAMING",
                    appReachable = honestConnectionPhase == "APP_REACHABLE",
                    terminalReceiptReceived = terminalReceiptReceived,
                    transportComplete = transportComplete,
                    transportIncomplete = transportIncomplete,
                    transportFailureReason = transportFailureReason,
                    greenSamples = greenSamples,
                    irSamples = irSamples,
                    redDiagnosticSamples = redDiagnosticSamples,
                    observedDataElapsedMillis = observedDataElapsedMillis,
                    appliedBatchCount = appliedBatchCount,
                    duplicateBatchCount = duplicateBatchCount,
                    outOfOrderBatchCount = outOfOrderBatchCount,
                    missingSequenceCount = missingSequenceCount,
                    highestGreenSequence = highestGreenSequence,
                    highestIrSequence = highestIrSequence,
                    highestRedDiagnosticSequence = highestRedDiagnosticSequence,
                    modelStatus = modelStatus,
                    debugCaptureAvailable = debugLivePpgCaptureAvailable,
                    debugCaptureEnabled = debugLivePpgCaptureEnabled
                ),
                onDebugCaptureEnabledChange = onDebugLivePpgCaptureEnabledChange
            )
            LivePpgChartCard(
                title = "PPG Red · diagnostik",
                labelColor = MaterialTheme.clinicalColors.marker,
                lineColor = MaterialTheme.clinicalColors.thermalChart,
                data = redChart,
                samples = redDiagnosticSamples,
                modifier = Modifier.fillMaxWidth().height(if (redChart.isEmpty) 124.dp else 200.dp)
            )
        }

        DualPpgChartSection(
            green = greenChart,
            ir = irChart,
            greenSamples = greenSamples,
            irSamples = irSamples,
            includeDiagnosticRed = false,
            twoColumnLayout = twoColumnLayout
        )
    }
}

@Composable
private fun MonitoringDiagnosticsDisclosure(expanded: Boolean, onToggle: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                stateDescription = if (expanded) "Diperluas" else "Diciutkan"
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.Medium, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Detail pengukuran",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal fun honestConnectionPhase(status: WatchConnectionStatus, requestedPhase: String): String {
    val canonical = setOf(
        "NODE_DISCOVERED",
        "APP_REACHABLE",
        "STREAMING",
        "DRAINING",
        "OFFLINE",
        "PROTOCOL_ERROR"
    )
    if (requestedPhase in canonical) return requestedPhase
    return when (status) {
        WatchConnectionStatus.DISCONNECTED -> "OFFLINE"
        WatchConnectionStatus.NODE_ONLY -> "NODE_DISCOVERED"
        WatchConnectionStatus.APP_REACHABLE -> "APP_REACHABLE"
        WatchConnectionStatus.RECORDING -> "STREAMING"
        WatchConnectionStatus.ERROR -> "PROTOCOL_ERROR"
    }
}

/**
 * Shows both acquired channels without overlaying their amplitudes or mixing
 * their inference state. Each panel keeps its own real timestamps, quality,
 * and gap rendering.
 */
@Composable
fun DualPpgChartSection(
    green: PpgChartData,
    ir: PpgChartData,
    greenSamples: Int,
    irSamples: Int,
    red: PpgChartData = PpgChartData.empty("Menunggu data diagnostik"),
    redSamples: Int = 0,
    includeDiagnosticRed: Boolean = true,
    twoColumnLayout: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clinical = MaterialTheme.clinicalColors
    val greenHeight = if (green.isEmpty) 124.dp else 204.dp
    val irHeight = if (ir.isEmpty) 124.dp else 204.dp
    val redHeight = if (red.isEmpty) 124.dp else 204.dp
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (twoColumnLayout) {
            val pairedHeight = if (green.isEmpty && ir.isEmpty) 124.dp else 204.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LivePpgChartCard(
                    title = "Sinyal nadi Green",
                    labelColor = clinical.physiological,
                    lineColor = clinical.physiologicalChart,
                    data = green,
                    samples = greenSamples,
                    modifier = Modifier.weight(1f).height(pairedHeight)
                )
                LivePpgChartCard(
                    title = "Sinyal nadi IR",
                    labelColor = clinical.acoustic,
                    lineColor = clinical.acousticChart,
                    data = ir,
                    samples = irSamples,
                    modifier = Modifier.weight(1f).height(pairedHeight)
                )
            }
        } else {
            LivePpgChartCard(
                title = "Sinyal nadi Green",
                labelColor = clinical.physiological,
                lineColor = clinical.physiologicalChart,
                data = green,
                samples = greenSamples,
                modifier = Modifier.fillMaxWidth().height(greenHeight)
            )
            LivePpgChartCard(
                title = "Sinyal nadi IR",
                labelColor = clinical.acoustic,
                lineColor = clinical.acousticChart,
                data = ir,
                samples = irSamples,
                modifier = Modifier.fillMaxWidth().height(irHeight)
            )
        }
        if (includeDiagnosticRed) {
            LivePpgChartCard(
                title = "PPG Red · diagnostik",
                labelColor = clinical.marker,
                lineColor = clinical.thermalChart,
                data = red,
                samples = redSamples,
                modifier = Modifier.fillMaxWidth().height(redHeight)
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun SignalStatusCard(connectionPhase: String, modelStatus: String, qualityTier: String?, observedSamples: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = recordingStatusLabel(connectionPhase),
                style = MaterialTheme.typography.labelLarge,
                color = recordingStatusColor(connectionPhase)
            )
            Text(
                modelStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val qualityText = qualityTier ?: if (observedSamples > 0) "mengumpulkan (pratinjau awal)" else "belum ada data"
            Text(
                "Kualitas sinyal: $qualityText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ─── Header ───────────────────────────────────────────────────────────────────

@Composable
private fun MonitoringHeader(progress: Float, elapsedMillis: Long, connectionPhase: String) {
    val accent = recordingStatusColor(connectionPhase)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeStroke = MaterialTheme.clinicalColors.physiological
    val clampedProgress = progress.coerceIn(0f, 1f)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                    Text(
                        text = recordingStatusLabel(connectionPhase),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                }
                Text(
                    text = "${(clampedProgress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier.size(FOCUS_RING_SIZE_DP.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(FOCUS_RING_SIZE_DP.dp)) {
                    val strokePx = FOCUS_RING_STROKE_DP.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = FULL_SWEEP_DEGREES,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = activeStroke,
                        startAngle = START_ANGLE_TOP,
                        sweepAngle = FULL_SWEEP_DEGREES * clampedProgress,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val remaining = (SESSION_DURATION_SEC - (elapsedMillis / 1_000L).toInt()).coerceIn(0, SESSION_DURATION_SEC)
                    Text(
                        text = formatElapsed(elapsedMillis),
                        style = MaterialTheme.typography.displayMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sisa ${formatElapsed(remaining * 1_000L)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "Sesi 300 detik · inti analisis 30–270 detik",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatElapsed(millis: Long): String {
    val s = (millis / 1000).toInt()
    return "%02d:%02d".format(s / 60, s % 60)
}

// ─── Generic single-signal chart card (SRP + DRY) ────────────────────────────

/**
 * Self-contained real-time chart card for one PPG signal channel.
 *
 * Responsibilities:
 * - Renders bounded chart data projected by HomePpgProcessingCoordinator.
 * - Renders clean-signal range, or explicitly labeled raw diagnostic range.
 * - Shares same X-axis duration between channel cards.
 *
 * @param title       Display name (e.g. "PPG Green").
 * @param color       Line and accent color.
 * @param data Latest projected [PpgChartData] for this channel.
 * @param samples Raw sample count shown in subtitle.
 */
@Composable
private fun LivePpgChartCard(
    title: String,
    labelColor: Color,
    lineColor: Color,
    data: PpgChartData,
    samples: Int,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val interpolatedColor = MaterialTheme.clinicalColors.thermalChart
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "$title ${chartAccessibilityStatus(data)}"
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(labelColor))
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = labelColor
                )
                Spacer(Modifier.weight(1f))
                val accepted = data.acceptedSampleCount.takeIf { it > 0 } ?: samples
                val sampleBadge = if (accepted <= 0 && data.renderedPointCount <= 0) {
                    "Menunggu data"
                } else {
                    "$accepted sampel"
                }
                Text(
                    sampleBadge,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = chartStatus(data),
                style = MaterialTheme.typography.labelSmall,
                color = chartStatusColor(data),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!data.isEmpty) {
                Text(
                    text = chartTelemetry(data),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier = Modifier.width(46.dp).fillMaxHeight(),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (data.isEmpty) "—" else formatSignal(data.max),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = labelColor,
                        maxLines = 1
                    )
                    Text(
                        if (data.isEmpty) "—" else formatSignal(data.min),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = labelColor,
                        maxLines = 1
                    )
                }

                Spacer(Modifier.width(4.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    drawChartGrid(gridColor)
                    if (!data.isEmpty) {
                        val normalized = data.normalizedValues
                            .takeIf { it.size == data.values.size }
                            ?: return@Canvas
                        drawSignalPath(
                            normalized,
                            data.timestampsMillis,
                            lineColor,
                            data.axisStartMillis,
                            data.axisEndMillis,
                            data.gapThresholdMillis
                        )
                        drawInterpolatedPoints(
                            normalized,
                            data.timestampsMillis,
                            data.interpolatedMask,
                            data.axisStartMillis,
                            data.axisEndMillis,
                            interpolatedColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            val windowSec = if (data.axisStartMillis != null && data.axisEndMillis != null) {
                (data.axisEndMillis - data.axisStartMillis) / 1_000f
            } else if (data.isEmpty || data.timestampsMillis.size < 2) {
                10f
            } else {
                (data.timestampsMillis.last() - data.timestampsMillis.first()) / 1000f
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 50.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "0s",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatSec(windowSec / 2),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatSec(windowSec),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ─── Canvas helpers ───────────────────────────────────────────────────────────

private fun DrawScope.drawChartGrid(gridColor: Color) {
    // 3 horizontal guide lines
    listOf(0.25f, 0.5f, 0.75f).forEach { ratio ->
        val y = size.height * (1f - ratio)
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    // 1 vertical centre line
    drawLine(gridColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1f)
}

private fun DrawScope.drawSignalPath(
    points: FloatArray,
    timestampsMillis: LongArray,
    color: Color,
    axisStartMillis: Long?,
    axisEndMillis: Long?,
    gapThresholdMillis: Long
) {
    val pointCount = minOf(points.size, timestampsMillis.size)
    if (pointCount < 2) return
    val firstTimestamp = axisStartMillis ?: timestampsMillis.first()
    val lastTimestamp = axisEndMillis ?: timestampsMillis[pointCount - 1]
    val span = (lastTimestamp - firstTimestamp).coerceAtLeast(1L).toFloat()
    fun x(index: Int): Float = ((timestampsMillis[index] - firstTimestamp).toFloat() / span * size.width)
    val path = Path().apply {
        moveTo(x(0), size.height * (1f - points[0]))
        for (i in 1 until pointCount) {
            val gap = (timestampsMillis[i] - timestampsMillis[i - 1]).toFloat()
            if (gap <= 0f || gap > gapThresholdMillis.toFloat()) {
                moveTo(x(i), size.height * (1f - points[i]))
            } else {
                lineTo(x(i), size.height * (1f - points[i]))
            }
        }
    }
    drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawInterpolatedPoints(
    points: FloatArray,
    timestampsMillis: LongArray,
    mask: BooleanArray,
    axisStartMillis: Long?,
    axisEndMillis: Long?,
    markerColor: Color
) {
    val pointCount = minOf(points.size, timestampsMillis.size, mask.size)
    if (pointCount == 0) return
    val firstTimestamp = axisStartMillis ?: timestampsMillis.first()
    val span = ((axisEndMillis ?: timestampsMillis[pointCount - 1]) - firstTimestamp)
        .coerceAtLeast(1L).toFloat()
    for (index in 0 until pointCount) {
        if (!mask[index]) continue
        drawCircle(
            color = markerColor,
            radius = 2.5.dp.toPx(),
            center = Offset(
                ((timestampsMillis[index] - firstTimestamp).toFloat() / span * size.width),
                size.height * (1f - points[index])
            )
        )
    }
}

// ─── Format helpers ───────────────────────────────────────────────────────────

private fun formatSignal(v: Float): String = when {
    v >= 1_000_000 -> "%.1fM".format(v / 1_000_000)
    v >= 1_000 -> "%.1fk".format(v / 1_000)
    else -> "%.0f".format(v)
}

private fun recordingStatusLabel(phase: String): String = when (phase.uppercase()) {
    "OFFLINE" -> "Jam terputus"
    "NODE_DISCOVERED" -> "Jam ditemukan · Buka aplikasi di Watch"
    "APP_REACHABLE" -> "Jam terhubung · Menunggu sinyal"
    "DISCOVERING" -> "Mencari Galaxy Watch"
    "PHONE_REACHABLE" -> "Ponsel tersambung"
    "SENSOR_READY" -> "Sensor siap"
    "STREAMING" -> "Menerima sinyal Green + IR"
    "DRAINING" -> "Menyelesaikan data"
    "COMPLETE" -> "Sesi selesai"
    "FAILED" -> "Koneksi gagal"
    else -> phase.ifBlank { "Menunggu koneksi" }
}

@Composable
private fun recordingStatusColor(phase: String): Color = when (phase.uppercase()) {
    "FAILED", "PROTOCOL_ERROR", "OFFLINE" -> MaterialTheme.colorScheme.error
    "DRAINING" -> MaterialTheme.clinicalColors.marker
    "COMPLETE", "STREAMING" -> MaterialTheme.clinicalColors.physiological
    "PHONE_REACHABLE", "APP_REACHABLE", "SENSOR_READY" -> MaterialTheme.clinicalColors.acoustic
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun chartAccessibilityStatus(data: PpgChartData): String = buildString {
    append(chartStatus(data))
    append(", durasi ")
    val duration = data.axisStartMillis?.let { start ->
        data.axisEndMillis?.let { end -> ((end - start).coerceAtLeast(0L) / 1_000f) }
    } ?: data.timestampsMillis.firstOrNull()?.let { first ->
        data.timestampsMillis.lastOrNull()?.let { last -> ((last - first).coerceAtLeast(0L) / 1_000f) }
    } ?: 0f
    append(formatSec(duration))
    append(", ").append(data.values.size).append(" titik")
}

private fun chartStatus(data: PpgChartData): String {
    val cleanMessage = data.statusMessage?.takeUnless {
        it.startsWith("PREVIEW /") || it.startsWith("CLEANED_CORE /") || it.startsWith("RAW / DIAGNOSTIC")
    }
    val base = when (data.mode) {
        PpgChartMode.FULL_SESSION_PREVIEW -> cleanMessage ?: "Pratinjau sinyal langsung"
        PpgChartMode.CLEANED_CORE -> cleanMessage ?: "Inti bersih · 30–270d"
        PpgChartMode.CLEANED_PARTIAL -> cleanMessage ?: "Terfilter parsial"
        PpgChartMode.RAW_DIAGNOSTIC -> cleanMessage ?: "Sinyal mentah diagnostik"
        PpgChartMode.EMPTY -> cleanMessage ?: "Menunggu data sensor"
    }
    return data.qualityTier
        ?.takeIf(String::isNotBlank)
        ?.let { "$base · kualitas $it" }
        ?: base
}

internal fun chartTelemetry(data: PpgChartData): String = buildString {
    val rangeLabel = when (data.mode) {
        PpgChartMode.CLEANED_CORE, PpgChartMode.CLEANED_PARTIAL -> "terfilter"
        PpgChartMode.FULL_SESSION_PREVIEW, PpgChartMode.RAW_DIAGNOSTIC -> "raw"
        PpgChartMode.EMPTY -> "rentang"
    }
    append(rangeLabel).append(" ").append(formatSignal(data.observedMin)).append("–")
        .append(formatSignal(data.observedMax))
    data.actualCadenceHz?.let { append(" · laju ").append("%.1f".format(it)).append(" Hz") }
    append(" · jeda ").append(data.significantGapCount).append(" (maks ").append(data.largestGapMillis).append(" ms)")
}

@Composable
private fun chartStatusColor(data: PpgChartData): Color = when (data.mode) {
    PpgChartMode.FULL_SESSION_PREVIEW -> MaterialTheme.clinicalColors.acoustic
    PpgChartMode.CLEANED_CORE -> MaterialTheme.clinicalColors.physiological
    PpgChartMode.CLEANED_PARTIAL -> MaterialTheme.clinicalColors.physiological
    PpgChartMode.RAW_DIAGNOSTIC -> MaterialTheme.clinicalColors.marker
    PpgChartMode.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun formatSec(sec: Float): String = if (sec == sec.toLong().toFloat()) "${sec.toInt()}d" else "%.1fd".format(sec)

// ─── Stop button ──────────────────────────────────────────────────────────────

@Composable
private fun StopButton(onStop: () -> Unit) {
    Button(
        onClick = onStop,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .semantics { contentDescription = "Hentikan sesi stress detection" },
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    ) {
        Icon(Icons.Default.Stop, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Hentikan pengukuran", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
    }
}
