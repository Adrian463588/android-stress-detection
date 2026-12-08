@file:Suppress("FunctionNaming", "MagicNumber")

package com.stressdetector.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.MobileUiState
import com.stressdetector.mobile.StressViewModel
import com.stressdetector.mobile.domain.ComparablePrvSessionPoint
import com.stressdetector.mobile.domain.PrvHistoryFilter
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.tabular
import com.stressdetector.shared.PpgType
import kotlin.math.roundToInt

private const val COMPARABLE_FIVE_MIN_THRESHOLD_SEC = 295

@Composable
internal fun ComparablePrvTrendSection(state: MobileUiState, viewModel: StressViewModel) {
    ComparablePrvTrendContent(
        points = state.comparablePrvPoints,
        selectedFilter = state.prvHistoryFilter,
        onSelectFilter = viewModel::setPrvHistoryFilter
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComparablePrvTrendContent(
    points: List<ComparablePrvSessionPoint>,
    selectedFilter: PrvHistoryFilter,
    onSelectFilter: (PrvHistoryFilter) -> Unit
) {
    val filtered = remember(points, selectedFilter) {
        when (selectedFilter) {
            PrvHistoryFilter.ALL -> points
            PrvHistoryFilter.FIVE_MIN ->
                points.filter { it.windowSeconds >= COMPARABLE_FIVE_MIN_THRESHOLD_SEC }
            PrvHistoryFilter.RESTING_BASELINE ->
                points.filter { it.sessionProtocol == "RESTING_BASELINE_5MIN" }
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { Triple(it.sessionProtocol, it.channel, it.wearerRole) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
        ) {
            ComparablePrvHeader(filteredCount = filtered.size)
            PrvFilterSegmentedRow(
                selectedFilter = selectedFilter,
                onSelectFilter = onSelectFilter
            )
            if (grouped.isEmpty()) {
                ComparablePrvEmptyState(filterLabel = selectedFilter.label)
            } else {
                ComparablePrvGroupedList(grouped = grouped)
            }
            Text(
                text = "Dipisahkan menurut protokol, kanal PPG, dan pemakai Watch; hari tanpa sesi dibiarkan kosong.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
            )
        }
    }
}

@Composable
private fun ComparablePrvHeader(filteredCount: Int) {
    val clinical = MaterialTheme.clinicalColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Tren PRV Terbanding",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(clinical.surfaceSubtle)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "$filteredCount sesi",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrvFilterSegmentedRow(selectedFilter: PrvHistoryFilter, onSelectFilter: (PrvHistoryFilter) -> Unit) {
    val options = PrvHistoryFilter.entries
    val segmentColors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        activeBorderColor = MaterialTheme.colorScheme.outline,
        inactiveContainerColor = MaterialTheme.colorScheme.surface,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, filter ->
            SegmentedButton(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {},
                colors = segmentColors,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = filter.label },
                label = {
                    Text(
                        text = filter.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun ComparablePrvEmptyState(filterLabel: String) {
    val clinical = MaterialTheme.clinicalColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(clinical.surfaceSubtle)
            .padding(AppSpacing.Small),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Timeline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Belum ada data PRV tervalidasi",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Rekam sesi Verbatim+ dengan Galaxy Watch untuk melihat tren ($filterLabel).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ComparablePrvGroupedList(grouped: Map<Triple<String, PpgType, String>, List<ComparablePrvSessionPoint>>) {
    val clinical = MaterialTheme.clinicalColors
    val entries = grouped.entries.toList()
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
        entries.forEachIndexed { idx, (key, series) ->
            val (protocol, channel, role) = key
            val protoLabel = if (protocol == "RESTING_BASELINE_5MIN") "Baseline 5 mnt" else "Konseling"
            val chLabel = if (channel == PpgType.GREEN) "PPG Green" else "PPG IR"
            val roleLabel = if (role == "PSYCHOLOGIST") "Psikolog" else "Klien"
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "$protoLabel · $chLabel · $roleLabel (${series.size} sesi)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                series.takeLast(5).forEach { point ->
                    val rmssdText = point.rmssdMs?.let { "${it.roundToInt()} ms" } ?: "—"
                    val bpmText = point.meanHrBpm?.let { "${it.roundToInt()} BPM" } ?: "—"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = point.sessionName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "RMSSD $rmssdText · $bpmText",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = clinical.physiological
                        )
                    }
                }
            }
        }
    }
}
