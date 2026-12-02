@file:Suppress("FunctionNaming", "MagicNumber")

package com.stressdetector.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.MobileUiState
import com.stressdetector.mobile.StressViewModel
import com.stressdetector.mobile.domain.PrvHistoryFilter
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.shared.PpgType
import kotlin.math.roundToInt

private const val COMPARABLE_FIVE_MIN_THRESHOLD_SEC = 295

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ComparablePrvTrendSection(state: MobileUiState, viewModel: StressViewModel) {
    val clinical = MaterialTheme.clinicalColors
    val filtered = remember(state.comparablePrvPoints, state.prvHistoryFilter) {
        when (state.prvHistoryFilter) {
            PrvHistoryFilter.ALL -> state.comparablePrvPoints
            PrvHistoryFilter.FIVE_MIN ->
                state.comparablePrvPoints.filter { it.windowSeconds >= COMPARABLE_FIVE_MIN_THRESHOLD_SEC }
            PrvHistoryFilter.RESTING_BASELINE ->
                state.comparablePrvPoints.filter { it.sessionProtocol == "RESTING_BASELINE_5MIN" }
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { Triple(it.sessionProtocol, it.channel, it.wearerRole) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Medium), verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
            Text("Tren PRV Terbanding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Kelompok sesi dipisahkan ketat menurut protokol, kanal PPG, dan pemakai Watch; hari tanpa sesi dibiarkan kosong.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                PrvHistoryFilter.entries.forEach { filter ->
                    val selected = state.prvHistoryFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setPrvHistoryFilter(filter) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = { Text(filter.label) }
                    )
                }
            }
            if (grouped.isEmpty()) {
                Text(
                    "Belum ada sesi Verbatim+ dengan data PRV tervalidasi untuk filter ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                grouped.forEach { (key, series) ->
                    val (protocol, channel, role) = key
                    val protoLabel = if (protocol == "RESTING_BASELINE_5MIN") "Baseline 5 mnt" else "Konseling"
                    val chLabel = if (channel == PpgType.GREEN) "PPG Green" else "PPG IR"
                    val roleLabel = if (role == "PSYCHOLOGIST") "Psikolog" else "Klien"
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = clinical.surfaceSubtle
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.Small), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "$protoLabel · $chLabel · $roleLabel (${series.size} sesi)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            series.takeLast(5).forEach { point ->
                                val rmssdText = point.rmssdMs?.let { "${it.roundToInt()} ms" } ?: "—"
                                val bpmText = point.meanHrBpm?.let { "${it.roundToInt()} BPM" } ?: "—"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        point.sessionName,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "RMSSD $rmssdText · $bpmText",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = clinical.physiological
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
