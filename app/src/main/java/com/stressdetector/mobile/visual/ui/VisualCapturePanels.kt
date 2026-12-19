@file:Suppress("FunctionNaming", "LongParameterList", "LongMethod", "CyclomaticComplexMethod", "MagicNumber")

package com.stressdetector.mobile.visual.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.LocalAppMotion
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.clinicalSwitchColors
import com.stressdetector.mobile.ui.tabular
import com.stressdetector.mobile.visual.capture.ForegroundVisualCamera
import com.stressdetector.mobile.visual.domain.VisualBehavioralState
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualEngineProfile
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualOverlaySnapshot
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPipelineState
import com.stressdetector.mobile.visual.domain.VisualPoint
import com.stressdetector.mobile.visual.domain.VisualPolicy
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualRoiLock
import com.stressdetector.mobile.visual.domain.VisualThermalTier
import com.stressdetector.mobile.visual.processing.VisualLiveTelemetry
import com.stressdetector.mobile.visual.processing.VisualObservationEngine
import com.stressdetector.mobile.visual.processing.VisualSelection
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PREFS_VISUAL_PERMISSION = "verbatim_visual_permissions"
private const val KEY_CAMERA_REQUESTED_ONCE = "camera_permission_requested_once"
private const val VISUAL_MOTION_MS = 180

@Stable
internal class VisualDraft {
    var enabled by mutableStateOf(false)
    var consent by mutableStateOf(false)
    var face by mutableStateOf(true)
    var body by mutableStateOf(true)
    var role by mutableStateOf<VisualRole?>(null)
    var lens by mutableStateOf(VisualLens.FRONT)

    fun config(allowed: Boolean): VisualConfig? {
        val selected = role ?: return null
        return if (enabled && consent && allowed && (face || body)) {
            VisualConfig(selected, face, body, lens)
        } else {
            null
        }
    }

    fun reset() {
        enabled = false
        consent = false
        face = true
        body = true
        role = null
        lens = VisualLens.FRONT
    }

    companion object {
        val Saver = listSaver(
            save = { draft: VisualDraft ->
                listOf(draft.enabled, draft.consent, draft.face, draft.body, draft.role?.name.orEmpty(), draft.lens.name)
            },
            restore = { values ->
                VisualDraft().apply {
                    enabled = values[0] as Boolean
                    consent = values[1] as Boolean
                    face = values[2] as Boolean
                    body = values[3] as Boolean
                    role = VisualRole.entries.firstOrNull { it.name == values[4] }
                    lens = VisualLens.entries.firstOrNull { it.name == values.getOrNull(5) } ?: VisualLens.FRONT
                }
            }
        )
    }
}

internal data class VisualCameraPermissionState(
    val allowed: Boolean,
    val permanentlyDenied: Boolean,
    val requestPermission: () -> Unit,
    val openSettings: () -> Unit
)

@Composable
internal fun rememberVisualCameraPermission(): VisualCameraPermissionState {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_VISUAL_PERMISSION, Context.MODE_PRIVATE)
    }
    var allowed by remember { mutableStateOf(context.hasCameraPermission()) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    fun syncState() {
        val granted = context.hasCameraPermission()
        if (granted) prefs.edit().putBoolean(KEY_CAMERA_REQUESTED_ONCE, false).apply()
        val activity = context.findHostActivity()
        val showRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        allowed = granted
        permanentlyDenied = !granted && !showRationale && prefs.getBoolean(KEY_CAMERA_REQUESTED_ONCE, false)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) prefs.edit().putBoolean(KEY_CAMERA_REQUESTED_ONCE, true).apply()
        syncState()
    }
    DisposableEffect(owner, context) {
        syncState()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) syncState()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val openSettings = {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        )
    }
    return VisualCameraPermissionState(
        allowed = allowed,
        permanentlyDenied = permanentlyDenied,
        requestPermission = {
            syncState()
            if (permanentlyDenied) openSettings() else launcher.launch(Manifest.permission.CAMERA)
        },
        openSettings = openSettings
    )
}

@Composable
internal fun rememberVisualPreview(
    enabled: Boolean,
    lens: VisualLens = VisualLens.FRONT,
    selection: VisualSelection? = null,
    engine: VisualObservationEngine? = null
): Pair<PreviewView?, VisualQuality> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val orientation = LocalConfiguration.current.orientation
    val view = remember(context, selection?.sessionId) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }
    var quality by remember(view, enabled, lens) { mutableStateOf(VisualQuality.PREPARING) }
    DisposableEffect(
        owner,
        view,
        enabled,
        lens,
        selection?.sessionId,
        selection?.config,
        selection?.paused,
        orientation
    ) {
        @Suppress("DEPRECATION")
        val rotation = context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation
            ?: AndroidSurface.ROTATION_0
        val camera = if (enabled) {
            ForegroundVisualCamera(context, owner, view, rotation, lens, selection, engine) {
                quality = it
            }
        } else {
            null
        }
        onDispose { camera?.close() }
    }
    return view.takeIf { enabled } to quality
}

@Composable
internal fun VisualThermalEffect(
    sessionId: String?,
    onThermalStatus: (Int) -> Unit
) {
    if (sessionId == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val context = LocalContext.current
    DisposableEffect(context, sessionId) {
        val power = context.getSystemService(PowerManager::class.java)
        if (power == null) {
            onDispose { }
        } else {
            onThermalStatus(power.currentThermalStatus)
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                onThermalStatus(status)
            }
            power.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
            onDispose { power.removeThermalStatusListener(listener) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VisualSetupSection(
    draft: VisualDraft,
    allowed: Boolean,
    requestPermission: () -> Unit,
    preview: PreviewView?,
    quality: VisualQuality,
    permanentlyDenied: Boolean = false,
    onOpenSettings: (() -> Unit)? = null
) {
    val clinical = MaterialTheme.clinicalColors
    val motion = LocalAppMotion.current.enabled
    val enabled = draft.enabled
    val granted = draft.consent

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Observasi visual",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "Analisis ekspresi & gestur kamera",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { if (it) draft.enabled = true else draft.reset() },
                colors = clinicalSwitchColors(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Gunakan kamera sesi ini" }
            )
        }

        AnimatedVisibility(
            visible = enabled,
            enter = if (motion) fadeIn(tween(VISUAL_MOTION_MS)) + expandVertically(tween(VISUAL_MOTION_MS)) else EnterTransition.None,
            exit = if (motion) fadeOut(tween(VISUAL_MOTION_MS)) + shrinkVertically(tween(VISUAL_MOTION_MS)) else ExitTransition.None
        ) {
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
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
                        Text(
                            "Cakupan pengamatan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CheckOption("Gerakan wajah", draft.face) { draft.face = it }
                        CheckOption("Gerakan tubuh", draft.body) { draft.body = it }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                        Text(
                            "Target kamera",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                        ) {
                            VisualRole.entries.forEach { role ->
                                FilterChip(
                                    selected = draft.role == role,
                                    onClick = { draft.role = role },
                                    label = { Text(role.label()) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                        Text(
                            "Lensa kamera",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                        ) {
                            VisualLens.entries.forEach { option ->
                                FilterChip(
                                    selected = draft.lens == option,
                                    onClick = { draft.lens = option },
                                    label = { Text(option.label()) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = clinical.borderSubtle)

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = clinical.surfaceSubtle
                    ) {
                        Text(
                            "Kamera digunakan untuk mengamati gerakan wajah dan tubuh. Video tidak disimpan secara default. " +
                                "Anda dapat menghentikan kamera kapan saja.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppSpacing.Small)
                        )
                    }

                    CheckOption("Saya menyetujui penggunaan kamera", granted) { draft.consent = it }

                    if (granted && !allowed) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                            Text(
                                "Kamera belum diizinkan. Anda tetap dapat memulai sesi tanpa kamera.",
                                style = MaterialTheme.typography.bodySmall,
                                color = clinical.marker
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                            ) {
                                OutlinedButton(
                                    onClick = requestPermission,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (permanentlyDenied) "Buka Setelan" else "Izinkan kamera")
                                }
                                if (permanentlyDenied && onOpenSettings != null) {
                                    TextButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Periksa izin aplikasi")
                                    }
                                }
                            }
                        }
                    }

                    if (granted && allowed && preview != null) {
                        if (quality == VisualQuality.UNAVAILABLE) {
                            Text(
                                "Kamera tidak dapat dibuka. Anda tetap dapat memulai sesi tanpa kamera.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            VisualPreview(
                                preview = preview,
                                badgeLabel = listOfNotNull(draft.role?.label(), draft.lens.shortLabel()).joinToString(" · ")
                            )
                            Text(
                                "Posisikan satu orang di tengah. Pastikan wajah dan bahu terlihat jelas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (draft.role == null || (!draft.face && !draft.body)) {
                        Text(
                            "Pilih target dan jenis gerakan untuk mengaktifkan kamera saat sesi dimulai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = clinical.marker
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VisualLiveEnableCard(
    sessionId: String,
    allowed: Boolean,
    requestPermission: () -> Unit,
    onEnable: (VisualConfig) -> Unit,
    permanentlyDenied: Boolean = false,
    onOpenSettings: (() -> Unit)? = null
) {
    val clinical = MaterialTheme.clinicalColors
    val motion = LocalAppMotion.current.enabled
    var open by rememberSaveable(sessionId) { mutableStateOf(false) }
    var face by rememberSaveable(sessionId) { mutableStateOf(true) }
    var body by rememberSaveable(sessionId) { mutableStateOf(true) }
    var role by rememberSaveable(sessionId) { mutableStateOf<VisualRole?>(null) }
    var lens by rememberSaveable(sessionId) { mutableStateOf(VisualLens.FRONT) }
    var consent by rememberSaveable(sessionId) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, clinical.borderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Observasi visual",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Kamera nonaktif",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "Kamera belum aktif. Aktifkan untuk mengamati ekspresi wajah & gestur secara lokal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!open) {
                OutlinedButton(
                    onClick = { open = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Aktifkan kamera")
                }
            }
            AnimatedVisibility(
                visible = open,
                enter = if (motion) fadeIn(tween(VISUAL_MOTION_MS)) + expandVertically(tween(VISUAL_MOTION_MS)) else EnterTransition.None,
                exit = if (motion) fadeOut(tween(VISUAL_MOTION_MS)) + shrinkVertically(tween(VISUAL_MOTION_MS)) else ExitTransition.None
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                    HorizontalDivider(color = clinical.borderSubtle)
                    Text(
                        "Target kamera",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                    ) {
                        VisualRole.entries.forEach { option ->
                            FilterChip(
                                selected = role == option,
                                onClick = { role = option },
                                label = { Text(option.label()) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Text(
                        "Lensa kamera",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                    ) {
                        VisualLens.entries.forEach { option ->
                            FilterChip(
                                selected = lens == option,
                                onClick = { lens = option },
                                label = { Text(option.label()) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    CheckOption("Gerakan wajah", face) { face = it }
                    CheckOption("Gerakan tubuh", body) { body = it }
                    Text(
                        "Video diproses lokal dan tidak disimpan ke penyimpanan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CheckOption("Saya menyetujui penggunaan kamera", consent) { consent = it }
                    if (consent && !allowed) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                        ) {
                            OutlinedButton(
                                onClick = requestPermission,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (permanentlyDenied) "Buka Setelan" else "Izinkan kamera")
                            }
                            if (permanentlyDenied && onOpenSettings != null) {
                                TextButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Periksa izin aplikasi")
                                }
                            }
                        }
                    }
                    val canStart = consent && allowed && role != null && (face || body)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
                    ) {
                        Button(
                            onClick = {
                                val selectedRole = role ?: return@Button
                                open = false
                                onEnable(VisualConfig(selectedRole, face, body, lens))
                            },
                            enabled = canStart,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Mulai kamera")
                        }
                        TextButton(
                            onClick = { open = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Batal")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VisualLivePanel(
    selection: VisualSelection,
    quality: VisualQuality,
    preview: PreviewView?,
    storageFailed: Boolean,
    onPause: () -> Unit,
    onStop: () -> Unit,
    telemetry: VisualLiveTelemetry = VisualLiveTelemetry(quality = quality),
    overlay: VisualOverlaySnapshot? = null,
    onSwitchLens: (() -> Unit)? = null,
    onRecalibrate: (() -> Unit)? = null,
    onTapLockRoi: ((VisualPoint) -> Unit)? = null,
    onClearRoiLock: (() -> Unit)? = null,
    onResumeThermalOverride: (() -> Unit)? = null,
    onSelectEngineProfile: ((VisualEngineProfile) -> Unit)? = null
) {
    val clinical = MaterialTheme.clinicalColors
    var expanded by rememberSaveable(selection.sessionId) { mutableStateOf(true) }
    var detailsExpanded by rememberSaveable(selection.sessionId) { mutableStateOf(false) }
    var showOverlay by rememberSaveable(selection.sessionId) { mutableStateOf(true) }
    val motion = LocalAppMotion.current.enabled
    val isThermalPaused = selection.thermalPaused ||
        telemetry.pipelineState == VisualPipelineState.THERMAL_PAUSED ||
        quality == VisualQuality.THERMAL
    val isThermalAdaptive = !selection.paused &&
        !isThermalPaused &&
        (telemetry.pipelineState == VisualPipelineState.THERMAL_ADAPTIVE ||
            selection.thermalTier == VisualThermalTier.ADAPTIVE_STEP_DOWN ||
            selection.thermalTier == VisualThermalTier.FACE_ONLY)
    val isCameraActive = !selection.paused &&
        !isThermalPaused &&
        quality !in setOf(VisualQuality.UNAVAILABLE, VisualQuality.STOPPED)
    val statusColor = when {
        isThermalAdaptive || isThermalPaused -> clinical.thermal
        quality == VisualQuality.VALID -> clinical.physiological
        quality == VisualQuality.UNAVAILABLE -> clinical.recording
        quality == VisualQuality.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> clinical.marker
    }
    val previewVisible = expanded && preview != null && isCameraActive
    val poseSuspended = telemetry.thermalPoseSuspended ||
        (!isThermalPaused && selection.thermalTier == VisualThermalTier.FACE_ONLY)
    val modalitySummary = buildList {
        if (selection.config.face) {
            add("Wajah: ${modalityStatusLabel(quality, telemetry.faceObserved, telemetry.faceCalibrated)}")
        }
        if (selection.config.body) {
            val bodyLabel = if (isCameraActive && poseSuspended) {
                "Dijeda sementara (hemat panas)"
            } else {
                modalityStatusLabel(quality, telemetry.bodyObserved, telemetry.bodyCalibrated)
            }
            add("Tubuh: $bodyLabel")
        }
    }.joinToString(" · ")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                isThermalAdaptive -> clinical.thermal.copy(alpha = 0.5f)
                quality == VisualQuality.VALID -> clinical.physiological.copy(alpha = 0.4f)
                else -> clinical.borderSubtle
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Observasi visual",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${selection.config.role.label()} · ${quality.label()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (expanded) "Ciutkan" else "Tampilkan")
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (modalitySummary.isNotEmpty()) {
                Text(
                    modalitySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isThermalAdaptive) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = clinical.surfaceSubtle,
                    border = BorderStroke(1.dp, clinical.thermal.copy(alpha = 0.55f))
                ) {
                    Text(
                        "Mode hemat panas aktif · Analisis berlanjut",
                        style = MaterialTheme.typography.labelSmall,
                        color = clinical.thermal,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = AppSpacing.Compact, vertical = AppSpacing.Micro)
                    )
                }
            } else if (isThermalPaused) {
                Text(
                    "Suhu perangkat kritis. Observasi dijeda sementara dan akan aktif kembali otomatis saat suhu turun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = clinical.thermal
                )
            }

            if (quality == VisualQuality.VALID || quality == VisualQuality.CALIBRATING) {
                val contextCaption = liveOrientationCaption(selection.config, telemetry)
                if (contextCaption.isNotBlank()) {
                    Text(
                        contextCaption,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val baselinePercent = (telemetry.calibrationProgress * 100.0).roundToInt().coerceIn(0, 100)
                val stateLabel = telemetry.behavioralState.liveLabel(baselinePercent)
                val stateTint = when (telemetry.behavioralState) {
                    VisualBehavioralState.AUTONOMIC_AROUSAL_SHIFT,
                    VisualBehavioralState.MIXED_SHIFT -> clinical.marker
                    VisualBehavioralState.PACIFYING_SELF_SOOTHE -> clinical.prv
                    VisualBehavioralState.NEUTRAL_BASELINE -> clinical.physiological
                    VisualBehavioralState.BASELINE_CALIBRATING -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stateLabel,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = stateTint,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (telemetry.pacifyingEventCount > 0) {
                        Text(
                            "Self-adaptor: ${telemetry.pacifyingEventCount}x",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = clinical.prv
                        )
                    }
                }
                if (telemetry.activeBlockingZone != null || telemetry.activePacifyingGesture != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)
                    ) {
                        telemetry.activeBlockingZone?.let { zone ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = clinical.surfaceSubtle,
                                border = BorderStroke(1.dp, clinical.marker.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    "Blocking: ${zone.liveLabel()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = clinical.marker,
                                    modifier = Modifier.padding(horizontal = AppSpacing.Compact, vertical = AppSpacing.Micro)
                                )
                            }
                        }
                        telemetry.activePacifyingGesture?.let { gesture ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = clinical.surfaceSubtle,
                                border = BorderStroke(1.dp, clinical.prv.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    "Self-adaptor: ${gesture.liveLabel()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = clinical.prv,
                                    modifier = Modifier.padding(horizontal = AppSpacing.Compact, vertical = AppSpacing.Micro)
                                )
                            }
                        }
                    }
                }
            }

            if (storageFailed) {
                Text(
                    "Sebagian observasi visual belum tersimpan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            AnimatedVisibility(
                visible = previewVisible,
                enter = if (motion) fadeIn(tween(VISUAL_MOTION_MS)) + expandVertically(tween(VISUAL_MOTION_MS)) else EnterTransition.None,
                exit = if (motion) fadeOut(tween(VISUAL_MOTION_MS)) + shrinkVertically(tween(VISUAL_MOTION_MS)) else ExitTransition.None
            ) {
                if (preview != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)) {
                        VisualPreview(
                            preview = preview,
                            badgeLabel = "${selection.config.role.label()} · ${selection.config.lens.shortLabel()}",
                            overlay = if (showOverlay) overlay else null,
                            mirrorHorizontal = selection.config.lens == VisualLens.FRONT,
                            roiLock = telemetry.roiLock,
                            onTapLockRoi = onTapLockRoi
                        )
                        Text(
                            if (telemetry.roiLock != null) {
                                "Target terkunci pada titik ketukan · ketuk area lain untuk memindah."
                            } else {
                                "Ketuk subjek pada pratinjau untuk mengunci target (opsional)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)
            ) {
                if (isThermalPaused) {
                    if (onResumeThermalOverride != null) {
                        Button(
                            onClick = onResumeThermalOverride,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lanjutkan observasi")
                        }
                    }
                } else {
                    if (!selection.sessionPaused && (isCameraActive || selection.cameraPaused)) {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                if (selection.cameraPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (selection.cameraPaused) "Lanjutkan kamera" else "Jeda kamera")
                        }
                    }
                    if (isCameraActive && onSwitchLens != null) {
                        OutlinedButton(
                            onClick = onSwitchLens,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ganti kamera")
                        }
                    }
                    if (previewVisible) {
                        FilterChip(
                            selected = showOverlay,
                            onClick = { showOverlay = !showOverlay },
                            label = { Text("Panduan landmark") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (isCameraActive && telemetry.roiLock != null && onClearRoiLock != null) {
                        FilterChip(
                            selected = true,
                            onClick = onClearRoiLock,
                            leadingIcon = { Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Buka kunci target") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (isCameraActive && onRecalibrate != null) {
                        OutlinedButton(
                            onClick = onRecalibrate,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tangkap acuan")
                        }
                    }
                }
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.VideocamOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Matikan kamera")
                }
            }

            HorizontalDivider(color = clinical.borderSubtle)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { detailsExpanded = !detailsExpanded }
                    .semantics {
                        stateDescription = if (detailsExpanded) "Terbuka" else "Tertutup"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Detail pengukuran",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    if (detailsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = detailsExpanded,
                enter = if (motion) fadeIn(tween(VISUAL_MOTION_MS)) + expandVertically(tween(VISUAL_MOTION_MS)) else EnterTransition.None,
                exit = if (motion) fadeOut(tween(VISUAL_MOTION_MS)) + shrinkVertically(tween(VISUAL_MOTION_MS)) else ExitTransition.None
            ) {
                val faceFpsLabel = telemetry.faceFps?.let { String.format(Locale.US, "%.1f fps", it) } ?: "—"
                val poseFpsLabel = telemetry.poseFps?.let { String.format(Locale.US, "%.1f fps", it) } ?: "—"
                val capMaxLabel = telemetry.capability?.let { "${it.maxStandardFps} fps" } ?: "—"
                val clockLabel = telemetry.clockUncertaintyMs?.let { "±$it ms" } ?: "—"
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact)) {
                    Text(
                        "Lensa ${selection.config.lens.shortLabel()} · Wajah $faceFpsLabel · Postur $poseFpsLabel · Kamera maks $capMaxLabel",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Frame valid ${telemetry.validFrames} · Ketidakpastian waktu $clockLabel · Kebijakan ${VisualPolicy.VERSION}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val diagParts = buildList {
                        add("FSM: ${telemetry.pipelineState.name}")
                        add("Thermal: ${telemetry.thermalTier.name} (OS=${telemetry.thermalStatusCode})")
                        add("Antrean: ${telemetry.pendingWriteCount}")
                        overlay?.takeIf { it.imageWidth > 0 && it.imageHeight > 0 }?.let { ov ->
                            add("Buffer ${ov.imageWidth}×${ov.imageHeight} (FIT_CENTER)")
                            ov.nose?.let { n -> add(String.format(Locale.US, "Hidung (%.2f,%.2f)", n.x, n.y)) }
                        }
                        telemetry.roiLock?.let { roi ->
                            add(String.format(Locale.US, "ROI (%.2f,%.2f)", roi.centerX, roi.centerY))
                        }
                    }.joinToString(" · ")
                    Text(
                        diagParts,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Mesin aktif: ${telemetry.auBackendLabel} · Postur: ${telemetry.poseBackendLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    telemetry.engineNotice?.let { notice ->
                        Text(
                            notice,
                            style = MaterialTheme.typography.labelSmall,
                            color = clinical.thermal
                        )
                    }
                    if (onSelectEngineProfile != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.Micro)
                        ) {
                            VisualEngineProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = selection.config.engineProfile == profile,
                                    onClick = { onSelectEngineProfile(profile) },
                                    label = { Text(profile.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    if (selection.config.face) {
                        HorizontalDivider(color = clinical.borderSubtle)
                        Text(
                            if (telemetry.liveAuIntensities.isNotEmpty()) {
                                "Observasi FACS AU (${telemetry.auBackendLabel} · USC Non-Commercial Research)"
                            } else {
                                "Observasi gerakan wajah (blendshape; bukan FACS AU tervalidasi)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (telemetry.liveAuIntensities.isNotEmpty()) {
                            val topAus = telemetry.liveAuIntensities.entries
                                .sortedByDescending { it.value }
                                .take(6)
                                .joinToString(" · ") { (au, score) ->
                                    String.format(Locale.US, "AU%d %.2f/5", au, score)
                                }
                            val activeBinary = telemetry.liveAuPresences
                                .filterValues { it >= 0.5 }
                                .keys
                                .sorted()
                                .joinToString(", ") { "AU$it" }
                                .ifEmpty { "Tidak ada" }
                            Text(
                                "Intensitas (0–5): $topAus",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Aktivasi biner: $activeBinary",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val yaw = telemetry.headYawDeg?.let { "${it.roundToInt()}°" } ?: "—"
                        val pitch = telemetry.headPitchDeg?.let { "${it.roundToInt()}°" } ?: "—"
                        val roll = telemetry.headRollDeg?.let { "${it.roundToInt()}°" } ?: "—"
                        Text(
                            "Orientasi kepala: Yaw $yaw · Pitch $pitch · Roll $roll",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val gazeDesc = gazeDirectionLabel(telemetry.gazeHorizontal, telemetry.gazeVertical)
                        val baselineBlink = telemetry.baselineBlinkRatePerMin?.let {
                            String.format(Locale.US, " · acuan %.1f/mnt", it)
                        }.orEmpty()
                        val blinkDesc = telemetry.blinkRatePerMin?.let { rate ->
                            String.format(Locale.US, "%d kedipan (%.1f/mnt%s)", telemetry.blinkCount, rate, baselineBlink)
                        } ?: "${telemetry.blinkCount} kedipan"
                        Text(
                            "Arah pandang: $gazeDesc · Kedipan: $blinkDesc",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        telemetry.peakAnchorVelocityPerSec?.let { vel ->
                            Text(
                                String.format(Locale.US, "Kecepatan puncak titik jangkar: %.2f unit/dtk", vel),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        listOf(
                            VisualFeature.BROW_MOVEMENT to "Alis naik dalam (AU1 · browInnerUp)",
                            VisualFeature.BROW_OUTER_RAISE to "Alis naik luar (AU2 · browOuterUp)",
                            VisualFeature.BROW_LOWER to "Alis turun (AU4 · browDown)",
                            VisualFeature.BROW_TENSION_COMPOSITE to "Ketegangan alis (AU1+AU2+AU4)",
                            VisualFeature.EYE_BLINK_TIGHTEN to "Kedipan / kelopak mata (AU7/45)",
                            VisualFeature.LIP_CORNER_PULL to "Tarikan sudut bibir (AU12)",
                            VisualFeature.LIP_DIMPLER to "Dimpler sudut bibir (AU14)",
                            VisualFeature.LIP_CORNER_DEPRESS to "Penurunan sudut bibir (AU15)",
                            VisualFeature.LIP_STRETCH to "Peregangan bibir (AU20)",
                            VisualFeature.LIP_PRESS_TIGHTEN to "Ketegangan bibir (AU23/24)",
                            VisualFeature.JAW_OPEN to "Pembukaan rahang (AU25/26)"
                        ).forEach { (feature, title) ->
                            FeatureScoreMeterRow(
                                label = title,
                                value = telemetry.liveFeatures[feature],
                                accent = clinical.prv
                            )
                        }
                    }
                    if (selection.config.body) {
                        HorizontalDivider(color = clinical.borderSubtle)
                        Text(
                            "Observasi bahasa tubuh (BAP)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val rawTilt = telemetry.liveFeatures[VisualFeature.SHOULDER_TILT]
                        val tilt = rawTilt?.let { String.format(Locale.US, "%.1f°", it) } ?: "—"
                        val rawElev = telemetry.liveFeatures[VisualFeature.SHOULDER_ELEVATION]
                        val elev = rawElev?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
                        val torso = if (telemetry.torsoVisible) {
                            telemetry.liveFeatures[VisualFeature.TORSO_LEAN]?.let { angle ->
                                String.format(Locale.US, "%.1f°", angle)
                            } ?: "—"
                        } else {
                            "Di luar frame"
                        }
                        val handActivity = if (telemetry.handsVisible) {
                            telemetry.liveFeatures[VisualFeature.HAND_ACTIVITY]?.let { amount ->
                                String.format(Locale.US, "%.2f", amount)
                            } ?: "—"
                        } else {
                            "Di luar frame"
                        }
                        val selfContact = if (telemetry.handsVisible) {
                            telemetry.liveFeatures[VisualFeature.SELF_CONTACT_PROXIMITY]?.let { score ->
                                String.format(Locale.US, "%.2f", score)
                            } ?: "—"
                        } else {
                            "Di luar frame"
                        }
                        Text(
                            "Bahu miring $tilt · Elevasi $elev · Torso $torso",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val bodyYaw = telemetry.bodyOrientationDeg?.let { String.format(Locale.US, "%.1f°", it) } ?: "—"
                        Text(
                            "Orientasi tubuh $bodyYaw · Gerakan tangan $handActivity · Kontak tangan-wajah $selfContact",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val lowerBodyStatus = if (telemetry.lowerBodyVisible) "Terlihat di frame" else "Di luar frame (abstensi)"
                        Text(
                            "Tubuh bagian bawah: $lowerBodyStatus",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "Frame kamera diproses lokal dan tidak disimpan ke penyimpanan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckOption(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.size(48.dp)
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun VisualPreview(
    preview: PreviewView,
    badgeLabel: String = "",
    overlay: VisualOverlaySnapshot? = null,
    mirrorHorizontal: Boolean = true,
    roiLock: VisualRoiLock? = null,
    onTapLockRoi: ((VisualPoint) -> Unit)? = null
) {
    val outline = MaterialTheme.colorScheme.inverseOnSurface
    val faceAccent = MaterialTheme.clinicalColors.prv
    val bodyAccent = MaterialTheme.clinicalColors.physiological
    val roiAccent = MaterialTheme.clinicalColors.marker
    val orientation = LocalConfiguration.current.orientation
    var lastImageSize by remember { mutableStateOf(0 to 0) }
    var previewCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    if (overlay != null && overlay.imageWidth > 0 && overlay.imageHeight > 0) {
        lastImageSize = overlay.imageWidth to overlay.imageHeight
    }
    val imgW = lastImageSize.first.takeIf { it > 0 }
        ?: if (orientation == Configuration.ORIENTATION_LANDSCAPE) 640 else 480
    val imgH = lastImageSize.second.takeIf { it > 0 }
        ?: if (orientation == Configuration.ORIENTATION_LANDSCAPE) 480 else 640

    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(1.55f),
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = MaterialTheme.shapes.medium
    ) {
        Box(
            Modifier
                .onSizeChanged { previewCanvasSize = it }
                .semantics { contentDescription = "Pratinjau kamera. Ketuk subjek untuk mengunci target." }
                .then(
                    if (onTapLockRoi != null) {
                        Modifier.pointerInput(imgW, imgH, mirrorHorizontal, previewCanvasSize, onTapLockRoi) {
                            detectTapGestures { tap ->
                                val w = previewCanvasSize.width.takeIf { it > 0 }?.toFloat() ?: size.width.toFloat()
                                val h = previewCanvasSize.height.takeIf { it > 0 }?.toFloat() ?: size.height.toFloat()
                                val vp = VisualOverlayMapper.computeViewport(w, h, imgW, imgH, OverlayScaleMode.FIT_CENTER)
                                VisualOverlayMapper.mapCanvasToNormalized(tap.x, tap.y, vp, mirrorHorizontal)
                                    ?.let(onTapLockRoi)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            AndroidView(factory = { preview }, modifier = Modifier.matchParentSize())
            Canvas(Modifier.matchParentSize()) {
                val canvasW = previewCanvasSize.width.takeIf { it > 0 }?.toFloat() ?: size.width
                val canvasH = previewCanvasSize.height.takeIf { it > 0 }?.toFloat() ?: size.height
                val viewport = VisualOverlayMapper.computeViewport(canvasW, canvasH, imgW, imgH, OverlayScaleMode.FIT_CENTER)
                fun pt(p: VisualPoint): Offset {
                    val mapped = VisualOverlayMapper.mapPointToCanvas(p, viewport, mirrorHorizontal)
                    return Offset(mapped.x, mapped.y)
                }
                val guidePadX = viewport.drawWidth * 0.14f
                val guidePadY = viewport.drawHeight * 0.10f
                drawRoundRect(
                    color = outline.copy(alpha = 0.65f),
                    topLeft = Offset(viewport.offsetX + guidePadX, viewport.offsetY + guidePadY),
                    size = Size(viewport.drawWidth - 2f * guidePadX, viewport.drawHeight - 2f * guidePadY),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(1.5.dp.toPx())
                )
                if (roiLock != null) {
                    val c = pt(VisualPoint(roiLock.centerX, roiLock.centerY))
                    val r = 14.dp.toPx()
                    drawCircle(roiAccent.copy(alpha = 0.9f), r, c, style = Stroke(2.dp.toPx()))
                    drawLine(roiAccent, Offset(c.x - r * 1.3f, c.y), Offset(c.x + r * 1.3f, c.y), strokeWidth = 1.5.dp.toPx())
                    drawLine(roiAccent, Offset(c.x, c.y - r * 1.3f), Offset(c.x, c.y + r * 1.3f), strokeWidth = 1.5.dp.toPx())
                }
                if (overlay != null) {
                    val dotRadius = 3.dp.toPx()
                    overlay.faceBox?.let { box ->
                        val tl = pt(VisualPoint(box.left, box.top))
                        val br = pt(VisualPoint(box.right, box.bottom))
                        val boxLeft = minOf(tl.x, br.x)
                        val boxTop = minOf(tl.y, br.y)
                        val boxW = abs(br.x - tl.x)
                        val boxH = abs(br.y - tl.y)
                        drawRoundRect(
                            color = faceAccent.copy(alpha = 0.72f),
                            topLeft = Offset(boxLeft, boxTop),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            style = Stroke(1.5.dp.toPx())
                        )
                    }
                    listOfNotNull(
                        overlay.glabella,
                        overlay.leftBrow,
                        overlay.rightBrow,
                        overlay.leftEye,
                        overlay.rightEye,
                        overlay.nose,
                        overlay.mouthLeft,
                        overlay.mouthRight,
                        overlay.chin
                    ).forEach { p -> drawCircle(faceAccent.copy(alpha = 0.92f), dotRadius, pt(p)) }

                    val ls = overlay.leftShoulder
                    val rs = overlay.rightShoulder
                    val stroke = 2.dp.toPx()
                    if (ls != null && rs != null) {
                        val p1 = pt(ls)
                        val p2 = pt(rs)
                        drawLine(bodyAccent.copy(alpha = 0.85f), p1, p2, strokeWidth = stroke, cap = StrokeCap.Round)
                        drawCircle(bodyAccent.copy(alpha = 0.95f), dotRadius, p1)
                        drawCircle(bodyAccent.copy(alpha = 0.95f), dotRadius, p2)
                    }
                    fun drawArm(shoulder: VisualPoint?, elbow: VisualPoint?, wrist: VisualPoint?) {
                        val sPt = shoulder?.let(::pt)
                        val ePt = elbow?.let(::pt)
                        val wPt = wrist?.let(::pt)
                        if (sPt != null && ePt != null) drawLine(bodyAccent.copy(alpha = 0.8f), sPt, ePt, strokeWidth = stroke)
                        if (ePt != null && wPt != null) drawLine(bodyAccent.copy(alpha = 0.85f), ePt, wPt, strokeWidth = stroke)
                        if (ePt != null) drawCircle(bodyAccent.copy(alpha = 0.85f), dotRadius, ePt)
                        if (wPt != null) drawCircle(bodyAccent.copy(alpha = 0.95f), dotRadius * 1.15f, wPt)
                    }
                    drawArm(ls, overlay.leftElbow, overlay.leftWrist)
                    drawArm(rs, overlay.rightElbow, overlay.rightWrist)
                    listOfNotNull(overlay.leftHip, overlay.rightHip, overlay.leftKnee, overlay.rightKnee).forEach { p ->
                        drawCircle(bodyAccent.copy(alpha = 0.85f), dotRadius, pt(p))
                    }
                }
            }
            if (badgeLabel.isNotBlank()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(AppSpacing.Compact),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.78f)
                ) {
                    Text(
                        badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = AppSpacing.Compact, vertical = AppSpacing.Micro)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureScoreMeterRow(label: String, value: Double?, accent: androidx.compose.ui.graphics.Color) {
    val fraction = value?.toFloat()?.coerceIn(0f, 1f) ?: 0f
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = accent,
            trackColor = MaterialTheme.clinicalColors.surfaceSubtle,
            strokeCap = StrokeCap.Round
        )
    }
}

private fun gazeDirectionLabel(horizontal: Double?, vertical: Double?): String {
    if (horizontal == null && vertical == null) return "—"
    val h = horizontal ?: 0.0
    val v = vertical ?: 0.0
    return when {
        abs(h) >= 0.25 && abs(h) >= abs(v) -> if (h > 0) "Kanan" else "Kiri"
        abs(v) >= 0.25 -> if (v > 0) "Atas" else "Bawah"
        else -> "Tengah"
    }
}

private fun liveOrientationCaption(config: VisualConfig, telemetry: VisualLiveTelemetry): String {
    val parts = buildList {
        if (config.face) {
            val yaw = telemetry.headYawDeg
            val pitch = telemetry.headPitchDeg
            if (yaw != null && pitch != null) {
                val headText = when {
                    abs(yaw) >= 18.0 -> if (yaw > 0) "Menoleh kanan" else "Menoleh kiri"
                    pitch >= 15.0 -> "Menunduk"
                    pitch <= -15.0 -> "Menengadah"
                    else -> "Lurus"
                }
                add("Kepala: $headText")
            }
            if (telemetry.gazeHorizontal != null || telemetry.gazeVertical != null) {
                add("Pandangan: ${gazeDirectionLabel(telemetry.gazeHorizontal, telemetry.gazeVertical)}")
            }
        }
        if (config.body && telemetry.bodyObserved) {
            add(
                when {
                    telemetry.handsVisible && telemetry.torsoVisible -> "Bahu, torso & tangan"
                    telemetry.handsVisible -> "Bahu & tangan"
                    telemetry.torsoVisible -> "Bahu & torso"
                    else -> "Bahu saja"
                }
            )
        }
    }
    return parts.joinToString(" · ")
}

private fun modalityStatusLabel(quality: VisualQuality, observed: Boolean, calibrated: Boolean): String = when {
    quality == VisualQuality.PAUSED -> "Dijeda"
    quality == VisualQuality.STOPPED -> "Dimatikan"
    quality == VisualQuality.THERMAL -> "Dijeda (suhu kritis)"
    quality == VisualQuality.UNAVAILABLE -> "Tidak tersedia"
    quality == VisualQuality.PREPARING -> "Menyiapkan"
    observed && calibrated -> "Terpantau"
    observed -> "Menyiapkan acuan"
    else -> "Belum terlihat"
}

private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

internal fun VisualRole.label(): String = if (this == VisualRole.CLIENT) "Klien" else "Psikolog"

internal fun VisualLens.label(): String = if (this == VisualLens.BACK) "Kamera belakang" else "Kamera depan"

internal fun VisualLens.shortLabel(): String = if (this == VisualLens.BACK) "Belakang" else "Depan"

internal fun VisualBehavioralState.liveLabel(progressPercent: Int): String = when (this) {
    VisualBehavioralState.BASELINE_CALIBRATING -> "Tangkap acuan (0–30 dtk) · $progressPercent%"
    VisualBehavioralState.NEUTRAL_BASELINE -> "Acuan terkalibrasi · dalam rentang"
    VisualBehavioralState.AUTONOMIC_AROUSAL_SHIFT -> "Indikator pergeseran arousal (non-diagnostik)"
    VisualBehavioralState.PACIFYING_SELF_SOOTHE -> "Peningkatan gestur menenangkan diri (self-adaptor)"
    VisualBehavioralState.MIXED_SHIFT -> "Pergeseran arousal & gestur menenangkan diri"
}

internal fun VisualBlockingZone.liveLabel(): String = when (this) {
    VisualBlockingZone.UPPER_BODY_TORSO -> "Torso / lengan menyilang"
    VisualBlockingZone.HEAD_NECK -> "Kepala / leher"
    VisualBlockingZone.HAND_FINGER -> "Tangan / menutup wajah"
    VisualBlockingZone.LOWER_BODY -> "Tubuh bawah / kaki menyilang"
    VisualBlockingZone.OBJECT_OCCLUSION_PROXY -> "Proksi penghalang depan"
}

internal fun VisualPacifyingGesture.liveLabel(): String = when (this) {
    VisualPacifyingGesture.NECK_MANIPULATION -> "Manipulasi leher / kerah"
    VisualPacifyingGesture.HEAD_RUBBING -> "Mengusap kepala / dahi"
    VisualPacifyingGesture.FACE_TOUCHING -> "Menyentuh wajah / rahang"
    VisualPacifyingGesture.NOSE_TOUCHING -> "Menyentuh hidung"
    VisualPacifyingGesture.EYE_RUBBING -> "Menggosok mata"
}

internal fun VisualQuality.label(): String = when (this) {
    VisualQuality.PREPARING -> "Menyiapkan kamera"
    VisualQuality.CALIBRATING -> "Menyiapkan acuan gerakan"
    VisualQuality.VALID -> "Kamera aktif"
    VisualQuality.NO_TARGET -> "Wajah belum terlihat (INSUFFICIENT_VISUAL_SIGNAL)"
    VisualQuality.MULTIPLE_TARGETS -> "Posisikan satu orang saja (MULTIPLE_FACES)"
    VisualQuality.OBSCURED -> "Wajah atau tubuh belum jelas (INSUFFICIENT_VISUAL_SIGNAL)"
    VisualQuality.CLOCK -> "Waktu kamera belum selaras (TIMESTAMP_UNCERTAIN)"
    VisualQuality.PAUSED -> "Kamera dijeda"
    VisualQuality.THERMAL -> "Kamera dijeda sementara (suhu kritis)"
    VisualQuality.UNAVAILABLE -> "Kamera tidak tersedia"
    VisualQuality.STOPPED -> "Kamera dimatikan"
}
