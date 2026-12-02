package com.stressdetector.mobile.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.data.db.StressSessionEntity
import com.stressdetector.mobile.domain.history.HistoryResultStatus
import com.stressdetector.mobile.domain.history.HistoryStatusMapper
import com.stressdetector.mobile.ui.PremiumCard
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.tabular
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L

/** Displays the most recent persisted Watch measurement on Home without synthetic metrics. */
@Composable
internal fun HomeLatestSessionSection(session: StressSessionEntity, onOpenSession: (String) -> Unit, modifier: Modifier = Modifier) {
    val status = HistoryStatusMapper.map(
        finalLabel = session.finalLabel,
        errorReason = session.errorReason,
        reportStatus = null,
        transportIncomplete = session.transportIncomplete
    )
    val (statusLabel, accent) = when (status) {
        HistoryResultStatus.STRESS -> "Stres" to MaterialTheme.colorScheme.error
        HistoryResultStatus.NORMAL -> "Normal" to MaterialTheme.clinicalColors.physiological
        HistoryResultStatus.INVALID -> "Tidak valid" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Pengukuran terakhir",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground
        )
        PremiumCard(
            modifier = Modifier
                .heightIn(min = HOME_MIN_TOUCH_TARGET_DP.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Lihat hasil pengukuran",
                    onClick = { onOpenSession(session.sessionId) }
                )
                .semantics { contentDescription = "Pengukuran terakhir, $statusLabel" }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = formatLatestDate(session.endedAtMillis),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$statusLabel · ${formatDurationLabel(session.durationMillis)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
                        color = accent
                    )
                    Text(
                        text = "Lihat hasil pengukuran",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatLatestDate(endedAtMillis: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = endedAtMillis }
    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    val timeText = SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(endedAtMillis))
    return if (sameDay) {
        "Hari ini · $timeText"
    } else {
        SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("id", "ID")).format(Date(endedAtMillis))
    }
}

private fun formatDurationLabel(durationMillis: Long): String {
    val totalSeconds = (durationMillis / MILLIS_PER_SECOND).coerceAtLeast(0L)
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return if (minutes > 0 && seconds == 0L) "$minutes mnt" else "%02d:%02d".format(minutes, seconds)
}
