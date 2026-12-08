@file:Suppress("FunctionNaming", "LongParameterList", "LongMethod", "CyclomaticComplexMethod", "MagicNumber")

package com.stressdetector.mobile.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.data.WatchConnectionStatus
import com.stressdetector.mobile.domain.engine.SpeechRuntimeState
import com.stressdetector.mobile.domain.engine.VerbatimSessionSummary
import com.stressdetector.mobile.domain.engine.WatchWearerRole
import com.stressdetector.mobile.ui.AppMotionSpec
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.LocalAppMotion
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.clinicalSwitchColors
import com.stressdetector.mobile.ui.viewmodels.UnifiedSessionUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_SESSION_NAME_LEN = 80
private const val RECENT_SESSIONS_PREVIEW = 3

internal fun defaultVerbatimSessionName(nowMillis: Long = System.currentTimeMillis()): String =
    "Sesi ${SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(nowMillis))}"

internal fun formatWatchReadinessLabel(watchReady: Boolean, monitoringEnabled: Boolean): String = when {
    watchReady -> "Galaxy Watch · Terhubung"
    monitoringEnabled -> "Galaxy Watch · Belum terhubung"
    else -> "Galaxy Watch · Nonaktif"
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun VerbatimSessionSetupSurface(
    uiState: UnifiedSessionUiState,
    sessionName: String,
    onSessionNameChange: (String) -> Unit,
    monitoringEnabled: Boolean,
    onMonitoringEnabledChange: (Boolean) -> Unit,
    consentChecked: Boolean,
    onConsentCheckedChange: (Boolean) -> Unit,
    microphoneGranted: Boolean,
    microphonePermanentlyDenied: Boolean = false,
    onStartSession: () -> Unit,
    onImportAudio: () -> Unit,
    onOpenDrawer: () -> Unit,
    onSelectSession: (String) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetWatchWearerRole: (WatchWearerRole) -> Unit,
    onRefreshReadiness: () -> Unit,
    onOpenProfile: () -> Unit,
    onRequestMicrophonePermission: () -> Unit,
    modifier: Modifier = Modifier,
    onImportPackage: (() -> Unit)? = null,
    sessionProtocol: String = "COUNSELING",
    onSetSessionProtocol: (String) -> Unit = {},
    visualSetup: (@Composable () -> Unit)? = null
) {
    val clinical = MaterialTheme.clinicalColors
    val motion = LocalAppMotion.current
    val canStart = consentChecked && uiState.canStartNewSession && sessionName.isNotBlank()
    var researchInfoExpanded by rememberSaveable { mutableStateOf(false) }
    var editingSessionName by rememberSaveable { mutableStateOf(false) }
    var draftSessionName by rememberSaveable(sessionName) { mutableStateOf(sessionName) }

    if (editingSessionName) {
        AlertDialog(
            onDismissRequest = { editingSessionName = false },
            title = { Text("Nama sesi") },
            text = {
                OutlinedTextField(
                    value = draftSessionName,
                    onValueChange = { draftSessionName = it.take(MAX_SESSION_NAME_LEN) },
                    label = { Text("Nama sesi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = draftSessionName.trim()
                        if (trimmed.isNotEmpty()) onSessionNameChange(trimmed)
                        editingSessionName = false
                    },
                    enabled = draftSessionName.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingSessionName = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Batal") }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Sesi baru", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) {
                    draftSessionName = sessionName
                    editingSessionName = true
                },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.Small, vertical = AppSpacing.Compact),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Nama sesi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        sessionName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(AppSpacing.Compact))
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Ubah nama sesi",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
            Text(
                "Bahasa transkripsi",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LanguageSegmentedSelector(
                selectedLanguage = uiState.selectedLanguage,
                onSelect = onSetLanguage
            )
        }

        HorizontalDivider(color = clinical.borderSubtle)

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Galaxy Watch",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Pantau denyut nadi selama sesi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(AppSpacing.Compact))
                Switch(
                    checked = monitoringEnabled,
                    onCheckedChange = { enabled ->
                        onMonitoringEnabledChange(enabled)
                        if (!enabled) {
                            onSetWatchWearerRole(WatchWearerRole.UNSPECIFIED)
                        } else if (uiState.watchWearerRole == WatchWearerRole.UNSPECIFIED) {
                            onSetWatchWearerRole(WatchWearerRole.CLIENT)
                        }
                    },
                    colors = clinicalSwitchColors(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Aktifkan pemantauan Galaxy Watch" }
                )
            }

            AnimatedVisibility(
                visible = monitoringEnabled,
                enter = fadeIn(tween(motion.crossfadeDuration(AppMotionSpec.STATE_MS))) +
                    if (motion.enabled) expandVertically(tween(AppMotionSpec.STATE_MS)) else EnterTransition.None,
                exit = fadeOut(tween(motion.crossfadeDuration(AppMotionSpec.INSTANT_MS))) +
                    if (motion.enabled) shrinkVertically(tween(AppMotionSpec.INSTANT_MS)) else ExitTransition.None
            ) {
                val activeRole = if (uiState.watchWearerRole == WatchWearerRole.PSYCHOLOGIST) {
                    WatchWearerRole.PSYCHOLOGIST
                } else {
                    WatchWearerRole.CLIENT
                }
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                    WatchWearerDropdownRow(
                        selectedRole = activeRole,
                        onSelectRole = onSetWatchWearerRole
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Baseline istirahat 5 menit",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Tandai sesi tenang agar tren ketenangan sebanding.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(AppSpacing.Compact))
                        Switch(
                            checked = sessionProtocol == "RESTING_BASELINE_5MIN",
                            onCheckedChange = { checked ->
                                onSetSessionProtocol(if (checked) "RESTING_BASELINE_5MIN" else "COUNSELING")
                            },
                            colors = clinicalSwitchColors(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Aktifkan protokol baseline istirahat 5 menit"
                                }
                        )
                    }
                }
            }
        }

        if (visualSetup != null) {
            HorizontalDivider(color = clinical.borderSubtle)
            visualSetup()
        }

        val sttReady = uiState.speechRuntimeState is SpeechRuntimeState.Ready
        val watchReady = uiState.wearConnectionState.status == WatchConnectionStatus.APP_REACHABLE ||
            uiState.wearConnectionState.status == WatchConnectionStatus.RECORDING
        val watchStatusColor = when {
            watchReady -> clinical.physiological
            monitoringEnabled -> clinical.marker
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(horizontal = AppSpacing.Small, vertical = AppSpacing.Compact),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Watch, contentDescription = null, tint = watchStatusColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppSpacing.Compact))
                    Text(
                        formatWatchReadinessLabel(watchReady = watchReady, monitoringEnabled = monitoringEnabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = watchStatusColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = onRefreshReadiness, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Periksa ulang kesiapan perangkat")
                    }
                }

                if (!microphoneGranted) {
                    ReadinessStatusRow(
                        icon = Icons.Default.Mic,
                        label = "Mikrofon",
                        statusText = if (microphonePermanentlyDenied) "Perlu setelan" else "Perlu izin",
                        statusColor = clinical.marker,
                        actionLabel = if (microphonePermanentlyDenied) "Buka Setelan" else "Izinkan",
                        onAction = onRequestMicrophonePermission,
                        onRowClick = onRequestMicrophonePermission
                    )
                }

                if (!sttReady) {
                    ReadinessStatusRow(
                        icon = Icons.Default.Warning,
                        label = "Transkripsi lokal",
                        statusText = when (uiState.speechRuntimeState) {
                            SpeechRuntimeState.Checking -> "Memeriksa…"
                            is SpeechRuntimeState.Unavailable -> "Belum siap"
                            is SpeechRuntimeState.Failed -> "Gagal"
                            SpeechRuntimeState.Ready -> "Siap"
                        },
                        statusColor = if (uiState.speechRuntimeState is SpeechRuntimeState.Checking) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            clinical.recording
                        },
                        actionLabel = if (uiState.speechRuntimeState is SpeechRuntimeState.Checking) null else "Unduh Transkripsi",
                        onAction = if (uiState.speechRuntimeState is SpeechRuntimeState.Checking) null else onOpenProfile
                    )
                }

                if (microphoneGranted && sttReady) {
                    ReadinessStatusRow(
                        icon = Icons.Default.CheckCircle,
                        label = "Mikrofon & transkripsi",
                        statusText = "Siap",
                        statusColor = clinical.physiological
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Checkbox) { onConsentCheckedChange(!consentChecked) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = consentChecked,
                onCheckedChange = onConsentCheckedChange,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.width(AppSpacing.Compact))
            Text(
                "Persetujuan perekaman telah diberikan.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = onStartSession,
            enabled = canStart,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(AppSpacing.Compact))
            Text("Mulai sesi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        val blockReason = uiState.startBlockMessage ?: if (!consentChecked) {
            "Centang persetujuan perekaman untuk memulai."
        } else {
            null
        }
        blockReason?.let { blocked ->
            Text(
                blocked,
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.startBlockMessage != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Medium, Alignment.CenterHorizontally)
        ) {
            TextButton(onClick = onImportAudio, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Impor audio")
            }
            if (onImportPackage != null) {
                TextButton(onClick = onImportPackage, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Impor sesi")
                }
            }
            TextButton(onClick = onOpenDrawer, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Riwayat")
            }
        }

        if (uiState.sessionHistory.isNotEmpty()) {
            HorizontalDivider(color = clinical.borderSubtle)
            RecentSessionsQuickAccess(
                sessions = uiState.sessionHistory.take(RECENT_SESSIONS_PREVIEW),
                onSelectSession = onSelectSession
            )
        }

        VerbatimDisclosure(
            label = "Informasi penggunaan",
            expanded = researchInfoExpanded,
            onExpandedChange = { researchInfoExpanded = it }
        ) {
            Text(
                "Verbatim+ mencatat percakapan, suara, dan denyut nadi secara lokal sebagai pendukung refleksi klinis, bukan diagnosis medis.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LanguageSegmentedSelector(selectedLanguage: String, onSelect: (String) -> Unit) {
    val clinical = MaterialTheme.clinicalColors
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackVertically = maxWidth < 340.dp || fontScale >= 1.4f
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, clinical.borderSubtle)
        ) {
            if (stackVertically) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LanguageSegmentOption(
                        label = "Indonesia",
                        selected = selectedLanguage == "id",
                        onClick = { onSelect("id") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(color = clinical.borderSubtle)
                    LanguageSegmentOption(
                        label = "English",
                        selected = selectedLanguage == "en",
                        onClick = { onSelect("en") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    LanguageSegmentOption(
                        label = "Indonesia",
                        selected = selectedLanguage == "id",
                        onClick = { onSelect("id") },
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        modifier = Modifier.width(1.dp).height(48.dp),
                        color = clinical.borderSubtle
                    ) {}
                    LanguageSegmentOption(
                        label = "English",
                        selected = selectedLanguage == "en",
                        onClick = { onSelect("en") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageSegmentOption(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.Small, vertical = AppSpacing.Compact),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchWearerDropdownRow(selectedRole: WatchWearerRole, onSelectRole: (WatchWearerRole) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(WatchWearerRole.CLIENT, WatchWearerRole.PSYCHOLOGIST)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Small)
    ) {
        Text(
            "Dipakai oleh",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(0.55f)
        ) {
            OutlinedTextField(
                value = selectedRole.uiLabel(),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .menuAnchor()
                    .semantics { stateDescription = if (expanded) "Terbuka" else "Tertutup" }
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { role ->
                    DropdownMenuItem(
                        text = { Text(role.uiLabel()) },
                        onClick = {
                            onSelectRole(role)
                            expanded = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadinessStatusRow(
    icon: ImageVector,
    label: String,
    statusText: String,
    statusColor: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onRowClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onRowClick != null) Modifier.clickable(role = Role.Button, onClick = onRowClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.Small))
        if (actionLabel != null && onAction != null) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(AppSpacing.Compact))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel, maxLines = 1, softWrap = false)
            }
        } else {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                statusText,
                style = MaterialTheme.typography.labelLarge,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentSessionsQuickAccess(sessions: List<VerbatimSessionSummary>, onSelectSession: (String) -> Unit) {
    val clinical = MaterialTheme.clinicalColors
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
        Text(
            "Akses cepat sesi sebelumnya",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        sessions.forEachIndexed { index, session ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onSelectSession(session.sessionId) }
                    .padding(vertical = AppSpacing.Compact),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        session.sessionName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${formatQuickDate(session.startedAtMillis)} · ${formatQuickDuration(session.durationSeconds)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(AppSpacing.Compact))
                Box(modifier = Modifier.heightIn(min = 32.dp), contentAlignment = Alignment.Center) {
                    Text("Tinjau", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (index < sessions.lastIndex) {
                HorizontalDivider(color = clinical.borderSubtle)
            }
        }
    }
}

private fun WatchWearerRole.uiLabel(): String = when (this) {
    WatchWearerRole.CLIENT -> "Klien"
    WatchWearerRole.PSYCHOLOGIST -> "Psikolog"
    WatchWearerRole.UNSPECIFIED -> "Tidak ada"
}

private fun formatQuickDuration(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

private fun formatQuickDate(timestamp: Long): String = SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(timestamp))
