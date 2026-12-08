package com.stressdetector.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.with
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import com.stressdetector.app.navigation.AppNavGraph
import com.stressdetector.mobile.data.db.StressSessionEntity
import com.stressdetector.mobile.domain.CalendarDayItem
import com.stressdetector.mobile.domain.PredictionAvailability
import com.stressdetector.mobile.domain.history.HistoryResultStatus
import com.stressdetector.mobile.domain.history.HistoryStatusMapper
import com.stressdetector.mobile.navigation.BackNavigationAction
import com.stressdetector.mobile.navigation.BackNavigationPolicy
import com.stressdetector.mobile.ui.APP_DESTINATIONS
import com.stressdetector.mobile.ui.AppBottomNavigation
import com.stressdetector.mobile.ui.AppSpacing
import com.stressdetector.mobile.ui.DualPpgChartSection
import com.stressdetector.mobile.ui.LocalAppMotion
import com.stressdetector.mobile.ui.MonitoringScreen
import com.stressdetector.mobile.ui.PremiumCard
import com.stressdetector.mobile.ui.Screen
import com.stressdetector.mobile.ui.StatusDot
import com.stressdetector.mobile.ui.StressDetectorTheme
import com.stressdetector.mobile.ui.clinicalColors
import com.stressdetector.mobile.ui.home.HomeEvent
import com.stressdetector.mobile.ui.home.HomeLatestSessionSection
import com.stressdetector.mobile.ui.home.HomeSessionStatusCard
import com.stressdetector.mobile.ui.home.HomeUiState
import com.stressdetector.mobile.ui.home.PermissionGateCard
import com.stressdetector.mobile.ui.home.PermissionOnboardingSheet
import com.stressdetector.mobile.ui.home.PermissionOnboardingState
import com.stressdetector.mobile.ui.home.onboardingRuntimePermissions
import com.stressdetector.mobile.ui.home.permissionChecklistEntries
import com.stressdetector.mobile.ui.home.shouldOfferPermissionSettingsRecovery
import com.stressdetector.mobile.ui.home.watchRuntimePermissions
import com.stressdetector.mobile.ui.parentDestinationFor
import com.stressdetector.mobile.ui.screens.AiCounselorScreen
import com.stressdetector.mobile.ui.screens.AssessmentScreen
import com.stressdetector.mobile.ui.screens.CounselorNavigation
import com.stressdetector.mobile.ui.screens.CounselorPersonaScreen
import com.stressdetector.mobile.ui.screens.DocumentLibraryScreen
import com.stressdetector.mobile.ui.screens.HistoryDetailScreen
import com.stressdetector.mobile.ui.screens.ProfileScreen
import com.stressdetector.mobile.ui.tabular
import com.stressdetector.mobile.ui.viewmodels.AiReminderViewModel
import com.stressdetector.mobile.ui.viewmodels.AssessmentViewModel
import com.stressdetector.mobile.ui.viewmodels.CounselorPersonaViewModel
import com.stressdetector.mobile.ui.viewmodels.CounselorViewModel
import com.stressdetector.mobile.ui.viewmodels.DocumentLibraryViewModel
import com.stressdetector.mobile.ui.viewmodels.HistoryDetailViewModel
import com.stressdetector.mobile.ui.viewmodels.ProfileViewModel
import com.stressdetector.mobile.ui.viewmodels.SessionCommandState
import com.stressdetector.shared.PermissionStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private const val STRESS_MODEL_WINDOW_SECONDS = 180
private const val HISTORY_TREND_BAR_MAX_HEIGHT_DP = 44
private const val TREND_BAR_WIDTH_FRACTION = 0.55f
private const val TREND_BAR_MIN_HEIGHT_DP = 6f
private const val TREND_BAR_EMPTY_HEIGHT_DP = 3

// ─── Activity ─────────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {
    private val reminderIntentId = MutableStateFlow<String?>(null)
    private val pendingCounselorPrompt = MutableStateFlow<String?>(null)
    private val pendingDestinationAction = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Suppress("LongMethod")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val hardeningReport = com.stressdetector.mobile.security.AppHardeningManager.performAudit(
            context = this,
            enforceSignatureCheck = !BuildConfig.DEBUG
        )
        if (hardeningReport.isCompromised) {
            android.util.Log.w("AppHardening", "Security posture audit notes: ${hardeningReport.detectedAnomalies}")
        }
        handleReminderIntent(intent)

        setContent {
            val windowSize = calculateWindowSizeClass(this)
            val windowWidthSizeClass = windowSize.widthSizeClass
            StressDetectorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: StressViewModel = viewModel(factory = StressViewModel.Factory)
                    val unifiedSessionViewModel: com.stressdetector.mobile.ui.viewmodels.UnifiedSessionViewModel =
                        viewModel(factory = com.stressdetector.mobile.ui.viewmodels.UnifiedSessionViewModel.Factory(this))
                    val counselorViewModel: CounselorViewModel = viewModel(factory = CounselorViewModel.Factory(this))
                    val profileViewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory(this))
                    var notificationPermissionGranted by remember { mutableStateOf(currentNotificationPermissionGranted()) }
                    var microphonePermissionGranted by remember { mutableStateOf(currentMicrophonePermissionGranted()) }
                    val aiReminderViewModel: AiReminderViewModel = viewModel(
                        factory = AiReminderViewModel.factory(this, notificationPermissionGranted)
                    )
                    val documentLibraryViewModel: DocumentLibraryViewModel = viewModel(factory = DocumentLibraryViewModel.Factory(this))
                    val counselorPersonaViewModel: CounselorPersonaViewModel = viewModel(factory = CounselorPersonaViewModel.Factory(this))
                    val historyDetailViewModel: HistoryDetailViewModel = viewModel(factory = HistoryDetailViewModel.Factory)

                    var permissionStatus by remember { mutableStateOf(currentPermissionStatus()) }
                    var onboardingPermissionsMissing by remember { mutableStateOf(missingOnboardingPermissions()) }
                    var showPermissionSheet by remember { mutableStateOf(false) }
                    var permissionRequestAttempted by remember { mutableStateOf(false) }
                    var pendingReminderEnable by remember { mutableStateOf(false) }
                    val incomingReminderId by reminderIntentId.collectAsState()
                    val incomingCounselorPrompt by pendingCounselorPrompt.collectAsState()
                    val incomingDestinationAction by pendingDestinationAction.collectAsState()

                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) {
                        permissionStatus = currentPermissionStatus()
                        onboardingPermissionsMissing = missingOnboardingPermissions()
                        microphonePermissionGranted = currentMicrophonePermissionGranted()
                        notificationPermissionGranted = currentNotificationPermissionGranted()
                        aiReminderViewModel.setNotificationPermissionGranted(notificationPermissionGranted)
                    }

                    val settingsLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult()
                    ) {
                        permissionStatus = currentPermissionStatus()
                        onboardingPermissionsMissing = missingOnboardingPermissions()
                        microphonePermissionGranted = currentMicrophonePermissionGranted()
                        notificationPermissionGranted = currentNotificationPermissionGranted()
                        aiReminderViewModel.setNotificationPermissionGranted(notificationPermissionGranted)
                        if (pendingReminderEnable) {
                            if (notificationPermissionGranted) aiReminderViewModel.setEnabled(true)
                            pendingReminderEnable = false
                        }
                    }

                    val notificationPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { _ ->
                        notificationPermissionGranted = currentNotificationPermissionGranted()
                        aiReminderViewModel.setNotificationPermissionGranted(notificationPermissionGranted)
                        if (pendingReminderEnable && notificationPermissionGranted) {
                            pendingReminderEnable = false
                            aiReminderViewModel.setEnabled(true)
                        } else {
                            pendingReminderEnable = false
                        }
                    }

                    LaunchedEffect(permissionStatus.allGranted) {
                        viewModel.setPermissionsGranted(permissionStatus.allGranted)
                    }

                    StressDetectorApp(
                        viewModel = viewModel,
                        unifiedSessionViewModel = unifiedSessionViewModel,
                        counselorViewModel = counselorViewModel,
                        profileViewModel = profileViewModel,
                        aiReminderViewModel = aiReminderViewModel,
                        documentLibraryViewModel = documentLibraryViewModel,
                        counselorPersonaViewModel = counselorPersonaViewModel,
                        historyDetailViewModel = historyDetailViewModel,
                        permissionStatus = permissionStatus,
                        microphonePermissionGranted = microphonePermissionGranted,
                        notificationsEnabled = notificationPermissionGranted,
                        showPermissionSheet = showPermissionSheet,
                        onboardingRuntimePermissionsGranted = onboardingPermissionsMissing.isEmpty(),
                        showSettingsRecovery = shouldOfferPermissionSettingsRecovery(
                            requestAttempted = permissionRequestAttempted,
                            shouldShowRationale = onboardingPermissionsMissing.any(::shouldShowRequestPermissionRationale),
                            allGranted = onboardingPermissionsMissing.isEmpty()
                        ),
                        onPermissionSheetDismiss = { showPermissionSheet = false },
                        onRefreshPermissions = {
                            permissionStatus = currentPermissionStatus()
                            onboardingPermissionsMissing = missingOnboardingPermissions()
                            microphonePermissionGranted = currentMicrophonePermissionGranted()
                            notificationPermissionGranted = currentNotificationPermissionGranted()
                        },
                        windowSizeClass = windowWidthSizeClass,
                        onGrantPermissions = {
                            val missing = missingOnboardingPermissions()
                            onboardingPermissionsMissing = missing
                            if (missing.isEmpty()) {
                                permissionStatus = currentPermissionStatus()
                                microphonePermissionGranted = currentMicrophonePermissionGranted()
                                notificationPermissionGranted = currentNotificationPermissionGranted()
                            } else {
                                permissionRequestAttempted = true
                                permissionLauncher.launch(missing.toTypedArray())
                            }
                        },
                        onOpenSettings = {
                            settingsLauncher.launch(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                            )
                        },
                        onOpenPermissionSheet = { showPermissionSheet = true },
                        onRequestNotificationPermission = {
                            pendingReminderEnable = true
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                settingsLauncher.launch(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                    }
                                )
                            }
                        },
                        reminderIntentId = incomingReminderId,
                        onReminderIntentConsumed = { reminderIntentId.value = null },
                        incomingCounselorPrompt = incomingCounselorPrompt,
                        onCounselorPromptConsumed = { pendingCounselorPrompt.value = null },
                        incomingDestinationAction = incomingDestinationAction,
                        onDestinationActionConsumed = { pendingDestinationAction.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_OPEN_AI_PLUS -> {
                reminderIntentId.value = intent.getStringExtra(EXTRA_REMINDER_ID)?.takeIf(String::isNotBlank)
            }
            ACTION_OPEN_AI_COUNSELOR_PROMPT -> {
                val prompt = intent.getStringExtra(EXTRA_COUNSELOR_PROMPT)?.takeIf(String::isNotBlank)
                pendingCounselorPrompt.value = prompt
                pendingDestinationAction.value = ACTION_OPEN_AI_COUNSELOR_PROMPT
            }
            ACTION_OPEN_STRESS_HISTORY -> {
                pendingDestinationAction.value = ACTION_OPEN_STRESS_HISTORY
            }
        }
    }

    private fun currentPermissionStatus(): PermissionStatus {
        val missing = missingWatchPermissions()
        return PermissionStatus(
            allGranted = missing.isEmpty(),
            missingPermissions = missing,
            shouldShowRationale = missing.any { shouldShowRequestPermissionRationale(it) }
        )
    }

    private fun missingWatchPermissions(): List<String> = requiredWatchPermissions().filter {
        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }

    private fun missingOnboardingPermissions(): List<String> = onboardingRuntimePermissions(Build.VERSION.SDK_INT).filter {
        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }

    private fun currentNotificationPermissionGranted(): Boolean = (
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) &&
        NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun currentMicrophonePermissionGranted(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_OPEN_AI_PLUS = "com.stressdetector.mobile.action.OPEN_AI_PLUS"
        const val ACTION_OPEN_AI_COUNSELOR_PROMPT = "com.stressdetector.mobile.action.OPEN_AI_COUNSELOR_PROMPT"
        const val ACTION_OPEN_STRESS_HISTORY = "com.stressdetector.mobile.action.OPEN_STRESS_HISTORY"
        const val EXTRA_REMINDER_ID = "com.stressdetector.mobile.extra.REMINDER_ID"
        const val EXTRA_COUNSELOR_PROMPT = "com.stressdetector.mobile.extra.COUNSELOR_PROMPT"
        const val EXTRA_THERAPY_REMINDER_ID = "com.stressdetector.mobile.extra.THERAPY_REMINDER_ID"
    }
}

private fun requiredWatchPermissions(): List<String> = watchRuntimePermissions(Build.VERSION.SDK_INT)

// ─── Root App Scaffold ────────────────────────────────────────────────────────

@Composable
@Suppress("FunctionNaming", "LongMethod", "LongParameterList", "CyclomaticComplexMethod")
private fun StressDetectorApp(
    viewModel: StressViewModel,
    unifiedSessionViewModel: com.stressdetector.mobile.ui.viewmodels.UnifiedSessionViewModel,
    counselorViewModel: CounselorViewModel,
    profileViewModel: ProfileViewModel,
    aiReminderViewModel: AiReminderViewModel,
    documentLibraryViewModel: DocumentLibraryViewModel,
    counselorPersonaViewModel: CounselorPersonaViewModel,
    historyDetailViewModel: HistoryDetailViewModel,
    permissionStatus: PermissionStatus,
    microphonePermissionGranted: Boolean,
    notificationsEnabled: Boolean,
    showPermissionSheet: Boolean,
    onboardingRuntimePermissionsGranted: Boolean,
    showSettingsRecovery: Boolean,
    onPermissionSheetDismiss: () -> Unit,
    onRefreshPermissions: () -> Unit,
    windowSizeClass: WindowWidthSizeClass,
    onOpenPermissionSheet: () -> Unit,
    onGrantPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    reminderIntentId: String?,
    onReminderIntentConsumed: () -> Unit,
    incomingCounselorPrompt: String?,
    onCounselorPromptConsumed: () -> Unit,
    incomingDestinationAction: String?,
    onDestinationActionConsumed: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val verbatimState by unifiedSessionViewModel.uiState.collectAsState()
    val navController = androidx.navigation.compose.rememberNavController()
    var showVerbatimExitDialog by remember { mutableStateOf(false) }
    var requestedProfileDetail by rememberSaveable { mutableStateOf<String?>(null) }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val selectedDestination = parentDestinationFor(currentRoute)
    val lifecycleOwner = LocalLifecycleOwner.current
    val refreshPermissions by rememberUpdatedState(onRefreshPermissions)
    val verbatimCommandBusy = verbatimState.sessionCommandState !is SessionCommandState.Idle &&
        verbatimState.sessionCommandState !is SessionCommandState.Error
    val verbatimBusy = verbatimState.isSessionActive ||
        verbatimState.isFinalizing ||
        verbatimCommandBusy

    if (showPermissionSheet) {
        PermissionOnboardingSheet(
            state = PermissionOnboardingState(
                entries = permissionChecklistEntries(
                    apiLevel = Build.VERSION.SDK_INT,
                    watchPermissionsGranted = permissionStatus.allGranted,
                    microphoneGranted = microphonePermissionGranted,
                    notificationsEnabled = notificationsEnabled
                ),
                runtimePermissionsGranted = onboardingRuntimePermissionsGranted,
                showSettingsRecovery = showSettingsRecovery
            ),
            onRequestAppPermissions = onGrantPermissions,
            onOpenSettings = onOpenSettings,
            onDismiss = onPermissionSheetDismiss
        )
    }

    fun navigateToRoot(destination: Screen) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = false }
            launchSingleTop = true
            restoreState = false
        }
    }

    fun navigateHome() = navigateToRoot(Screen.Home)

    fun openModelSetup() {
        requestedProfileDetail = "MODELS"
        navigateToRoot(Screen.Profile)
    }

    LaunchedEffect(currentRoute, permissionStatus.allGranted) {
        if (currentRoute == Screen.Home.route && permissionStatus.allGranted) {
            viewModel.onHomeResumed()
        }
    }

    DisposableEffect(lifecycleOwner, currentRoute, permissionStatus.allGranted) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                if (currentRoute == Screen.Home.route && permissionStatus.allGranted) {
                    viewModel.onHomeResumed()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reminderIntentId) {
        reminderIntentId?.takeIf(String::isNotBlank)?.let { id ->
            aiReminderViewModel.markOpened(id)
            navigateToRoot(Screen.Chat)
            onReminderIntentConsumed()
        }
    }

    LaunchedEffect(incomingDestinationAction) {
        when (incomingDestinationAction) {
            MainActivity.ACTION_OPEN_AI_COUNSELOR_PROMPT -> {
                navigateToRoot(Screen.Chat)
                onDestinationActionConsumed()
            }
            MainActivity.ACTION_OPEN_STRESS_HISTORY -> {
                navigateToRoot(Screen.History)
                onDestinationActionConsumed()
            }
        }
    }

    val verbatimRouteBackEnabled = currentRoute == Screen.Verbatim.route && verbatimBusy
    val backEnabled = state.isRecording || currentRoute != Screen.Home.route || verbatimRouteBackEnabled
    BackHandler(enabled = backEnabled) {
        if (currentRoute == Screen.Verbatim.route && verbatimBusy) {
            showVerbatimExitDialog = true
            return@BackHandler
        }
        when (BackNavigationPolicy.decide(currentRoute, documentLibraryVisible = false, state.isRecording)) {
            BackNavigationAction.DISMISS_OVERLAY -> Unit
            BackNavigationAction.POP_NESTED -> navController.popBackStack()
            BackNavigationAction.GO_HOME -> navigateHome()
            BackNavigationAction.STAY -> Unit
        }
    }

    if (showVerbatimExitDialog) {
        AlertDialog(
            onDismissRequest = { showVerbatimExitDialog = false },
            title = { Text("Sesi Verbatim+ masih aktif") },
            text = { Text("Pilih Stop dan simpan untuk menutup service dengan aman, atau batal untuk tetap di sesi.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showVerbatimExitDialog = false
                        unifiedSessionViewModel.stopSession()
                    },
                    enabled = verbatimState.isSessionActive
                ) { Text("Stop dan simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showVerbatimExitDialog = false }) { Text("Batal") }
            }
        )
    }

    val motion = LocalAppMotion.current
    @OptIn(ExperimentalAnimationApi::class)
    @Suppress("DEPRECATION")
    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.isRecording,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                fadeIn(tween(motion.duration(300))) with fadeOut(tween(motion.duration(200)))
            },
            label = "monitoringNav"
        ) { isRecording ->
            if (isRecording) {
                MonitoringScreen(
                    progress = state.progress,
                    elapsedMillis = state.elapsedMillis,
                    recordingSignalLabel = HomeUiState.from(state, permissionStatus).recordingSignalLabel,
                    greenSamples = state.greenSamples,
                    irSamples = state.irSamples,
                    redDiagnosticSamples = state.redDiagnosticSamples,
                    greenChart = state.greenChart,
                    irChart = state.irChart,
                    redChart = state.redChart,
                    connectionStatus = state.connectionState.status,
                    connectionPhase = state.connectionState.reachabilityPhase.name,
                    phoneMessage = state.connectionState.message,
                    terminalReceiptReceived = state.terminalReceiptReceived,
                    transportComplete = state.transportComplete,
                    transportIncomplete = state.transportIncomplete,
                    transportFailureReason = state.transportFailureReason,
                    observedDataElapsedMillis = state.observedDataElapsedMillis,
                    appliedBatchCount = state.appliedBatchCount,
                    duplicateBatchCount = state.duplicateBatchCount,
                    outOfOrderBatchCount = state.outOfOrderBatchCount,
                    missingSequenceCount = state.missingSequenceCount,
                    highestGreenSequence = state.highestGreenSequence,
                    highestIrSequence = state.highestIrSequence,
                    highestRedDiagnosticSequence = state.highestRedDiagnosticSequence,
                    modelStatus = modelStatusFor(state),
                    debugLivePpgCaptureAvailable = BuildConfig.DEBUG,
                    debugLivePpgCaptureEnabled = state.debugLivePpgCaptureEnabled,
                    twoColumnLayout = windowSizeClass != WindowWidthSizeClass.Compact,
                    onDebugLivePpgCaptureEnabledChange = viewModel::setDebugLivePpgCaptureEnabled,
                    onStop = viewModel::stopWatchTracking
                )
            } else {
                Scaffold(
                    bottomBar = {
                        val isRootDestination = currentRoute in setOf(
                            Screen.Home.route,
                            Screen.History.route,
                            Screen.Verbatim.route,
                            Screen.Chat.route,
                            Screen.Profile.route
                        )
                        if (windowSizeClass == WindowWidthSizeClass.Compact && isRootDestination) {
                            AppBottomNav(
                                selectedDestination = selectedDestination,
                                onSelect = ::navigateToRoot
                            )
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (windowSizeClass != WindowWidthSizeClass.Compact) {
                            AppNavigationRail(
                                selectedDestination = selectedDestination,
                                onSelect = ::navigateToRoot
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = AppSpacing.ReadableContent)
                            ) {
                                AppNavGraph(
                                    navController = navController,
                                    innerPadding = PaddingValues(),
                                    homeScreen = {
                                        sessionTab(
                                            viewModel = viewModel,
                                            config = SessionUi(
                                                state = state,
                                                permissionStatus = permissionStatus,
                                                windowSizeClass = windowSizeClass
                                            ),
                                            onOpenPermissionSheet = onOpenPermissionSheet,
                                            onNavigateToProfile = ::openModelSetup,
                                            onSessionSelected = { sessionId ->
                                                navController.navigate(Screen.HistoryDetail.createRoute(sessionId)) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    },
                                    historyScreen = {
                                        reportTab(
                                            viewModel = viewModel,
                                            windowSizeClass = windowSizeClass,
                                            onStartSession = { navigateToRoot(Screen.Home) },
                                            onOpenVerbatim = { navigateToRoot(Screen.Verbatim) },
                                            onSessionSelected = { sessionId ->
                                                navController.navigate(Screen.HistoryDetail.createRoute(sessionId)) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    },
                                    historyDetailScreen = { sessionId ->
                                        HistoryDetailScreen(
                                            sessionId = sessionId,
                                            viewModel = historyDetailViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    },
                                    verbatimScreen = {
                                        com.stressdetector.mobile.ui.screens.UnifiedSessionScreen(
                                            viewModel = unifiedSessionViewModel,
                                            windowWidthSizeClass = windowSizeClass,
                                            onNavigateToProfile = ::openModelSetup
                                        )
                                    },
                                    counselorScreen = {
                                        AiCounselorScreen(
                                            viewModel = counselorViewModel,
                                            aiReminderViewModel = aiReminderViewModel,
                                            pendingPrompt = incomingCounselorPrompt,
                                            onPendingPromptConsumed = onCounselorPromptConsumed,
                                            navigation = CounselorNavigation(
                                                windowSizeClass = windowSizeClass,
                                                onNavigateToLibrary = {
                                                    navController.navigate(Screen.DocumentLibrary.route) {
                                                        launchSingleTop = true
                                                    }
                                                },
                                                onNavigateToProfile = ::openModelSetup,
                                                onRequestNotificationPermission = onRequestNotificationPermission,
                                                onOpenAssessments = {
                                                    navController.navigate(Screen.AssessmentCatalog.route) { launchSingleTop = true }
                                                },
                                                onOpenAssessment = { id ->
                                                    navController.navigate(Screen.AssessmentDetail.createRoute(id)) {
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        )
                                    },
                                    counselorPersonaScreen = {
                                        CounselorPersonaScreen(
                                            viewModel = counselorPersonaViewModel,
                                            onBack = { navController.popBackStack() },
                                            onConnectStorage = {
                                                navController.navigate(Screen.Profile.route) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    },
                                    profileScreen = {
                                        ProfileScreen(
                                            viewModel = profileViewModel,
                                            documentLibraryViewModel = documentLibraryViewModel,
                                            aiReminderViewModel = aiReminderViewModel,
                                            onNavigateToLibrary = {
                                                navController.navigate(Screen.DocumentLibrary.route) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onNavigateToPersona = {
                                                navController.navigate(Screen.CounselorPersona.route) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onRequestNotificationPermission = onRequestNotificationPermission,
                                            initialDetailKey = requestedProfileDetail,
                                            onInitialDetailConsumed = { requestedProfileDetail = null }
                                        )
                                    },
                                    documentLibraryScreen = {
                                        DocumentLibraryScreen(
                                            viewModel = documentLibraryViewModel,
                                            windowSizeClass = windowSizeClass,
                                            onBack = { navController.popBackStack() },
                                            onDocumentSelected = { documentId ->
                                                navController.navigate(Screen.DocumentDetail.createRoute(documentId)) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    },
                                    assessmentScreen = { id ->
                                        val context = androidx.compose.ui.platform.LocalContext.current
                                        val assessmentViewModel: AssessmentViewModel = viewModel(
                                            factory = AssessmentViewModel.Factory(context, id)
                                        )
                                        AssessmentScreen(
                                            isCatalog = id == null,
                                            viewModel = assessmentViewModel,
                                            onOpenInstrument = { instrumentId ->
                                                navController.navigate(Screen.AssessmentDetail.createRoute(instrumentId)) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onOpenResult = { instrumentId, resultId ->
                                                navController.navigate(Screen.AssessmentResult.createRoute(instrumentId, resultId)) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onDiscussWithAi = { prompt ->
                                                counselorViewModel.sendMessage(prompt)
                                                navigateToRoot(Screen.Chat)
                                            },
                                            onDiscussResult = { request ->
                                                counselorViewModel.discussAssessmentResult(request)
                                                navigateToRoot(Screen.Chat)
                                            },
                                            onBack = { navController.popBackStack() }
                                        )
                                    },
                                    assessmentResultScreen = { instrumentId, resultId ->
                                        val context = androidx.compose.ui.platform.LocalContext.current
                                        val resultViewModel: AssessmentViewModel = viewModel(
                                            factory = AssessmentViewModel.Factory(context, instrumentId, resultId)
                                        )
                                        com.stressdetector.mobile.ui.screens.AssessmentResultRouteScreen(
                                            viewModel = resultViewModel,
                                            onDiscussResult = { request ->
                                                counselorViewModel.discussAssessmentResult(request)
                                                navigateToRoot(Screen.Chat)
                                            },
                                            onBack = { navController.popBackStack() }
                                        )
                                    },
                                    documentDetailScreen = { documentId ->
                                        com.stressdetector.mobile.ui.screens.DocumentDetailScreen(
                                            documentId = documentId,
                                            viewModel = documentLibraryViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── 5-Destination Bottom Navigation ───────────────────────────────────────────

@Composable
@Suppress("FunctionNaming")
private fun AppBottomNav(selectedDestination: Screen?, onSelect: (Screen) -> Unit) {
    AppBottomNavigation(selectedDestination, onSelect)
}

@Composable
@Suppress("FunctionNaming")
private fun AppNavigationRail(selectedDestination: Screen?, onSelect: (Screen) -> Unit) {
    val railColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    NavigationRail(
        modifier = Modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        APP_DESTINATIONS.forEach { destination ->
            NavigationRailItem(
                modifier = Modifier.semantics {
                    selected = selectedDestination == destination
                    stateDescription = if (selectedDestination == destination) {
                        "Tab aktif"
                    } else {
                        "Tab tidak aktif"
                    }
                },
                selected = selectedDestination == destination,
                onClick = { onSelect(destination) },
                colors = railColors,
                icon = {
                    androidx.compose.material3.Icon(
                        destination.icon,
                        contentDescription = destination.label
                    )
                },
                label = { Text(destination.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                alwaysShowLabel = true
            )
        }
    }
}

// ─── Session Tab ──────────────────────────────────────────────────────────────

@Composable
private fun sessionTab(
    viewModel: StressViewModel,
    config: SessionUi,
    onOpenPermissionSheet: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onSessionSelected: (String) -> Unit
) {
    val homeState = HomeUiState.from(config.state, config.permissionStatus)
    val horizontalPadding = when (config.windowSizeClass) {
        WindowWidthSizeClass.Expanded -> AppSpacing.Large
        WindowWidthSizeClass.Medium -> AppSpacing.ExtraLarge
        else -> AppSpacing.Screen
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            sessionHeader()
        }

        if (!config.permissionStatus.allGranted) {
            item {
                PermissionGateCard(onOpenPermissionSheet = onOpenPermissionSheet)
            }
        }

        if (config.permissionStatus.allGranted) {
            item {
                HomeSessionStatusCard(
                    state = homeState,
                    onEvent = { event -> handleHomeEvent(viewModel, event, onNavigateToProfile) }
                )
            }
        }

        config.state.history.firstOrNull()?.let { latest ->
            item {
                HomeLatestSessionSection(
                    session = latest,
                    onOpenSession = onSessionSelected
                )
            }
        }

        if (config.state.hasChartData()) {
            item {
                sessionCharts(config.state, config.windowSizeClass != WindowWidthSizeClass.Compact)
            }
        }
    }
}

private data class SessionUi(val state: MobileUiState, val permissionStatus: PermissionStatus, val windowSizeClass: WindowWidthSizeClass)

@Composable
private fun sessionHeader() {
    Column(modifier = Modifier.padding(bottom = 2.dp)) {
        Text(
            text = "Beranda",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

private fun handleHomeEvent(viewModel: StressViewModel, event: HomeEvent, onNavigateToProfile: () -> Unit) {
    when (event) {
        HomeEvent.Start -> viewModel.startWatchTracking()
        HomeEvent.Stop -> viewModel.stopWatchTracking()
        HomeEvent.RefreshConnection -> viewModel.refreshWatchConnection()
        HomeEvent.RetryFinalization -> viewModel.retryFinalization()
        HomeEvent.OpenProfile -> onNavigateToProfile()
    }
}

@Composable
private fun sessionCharts(state: MobileUiState, twoColumnLayout: Boolean) {
    DualPpgChartSection(
        green = state.greenChart,
        ir = state.irChart,
        red = state.redChart,
        greenSamples = state.greenSamples,
        irSamples = state.irSamples,
        redSamples = state.redDiagnosticSamples,
        twoColumnLayout = twoColumnLayout
    )
}

private fun MobileUiState.hasChartData(): Boolean = isRecording ||
    !greenChart.isEmpty ||
    !irChart.isEmpty ||
    !redChart.isEmpty

private fun modelStatusFor(state: MobileUiState): String = "Green: ${predictionStatus(state.primaryPredictionState)} · " +
    "IR: ${predictionStatus(state.irPredictionState)}"

private fun predictionStatus(availability: PredictionAvailability): String = when (availability) {
    is PredictionAvailability.WarmingUp -> modelWindowStatus(availability)
    is PredictionAvailability.Ready -> availability.prediction.modelVersion ?: "ready"
    is PredictionAvailability.Rejected -> "rejected"
    is PredictionAvailability.Unavailable -> "unavailable"
    is PredictionAvailability.InferenceError -> "error"
}

private fun modelWindowStatus(availability: PredictionAvailability.WarmingUp): String {
    val required = availability.requiredSamples.coerceAtLeast(1)
    val seconds = ((availability.currentSamples.toFloat() / required.toFloat()) * STRESS_MODEL_WINDOW_SECONDS)
        .toInt()
        .coerceIn(0, STRESS_MODEL_WINDOW_SECONDS)
    return "jendela $seconds/$STRESS_MODEL_WINDOW_SECONDS d"
}

// ─── Report Tab ───────────────────────────────────────────────────────────────

@Composable
private fun reportTab(
    viewModel: StressViewModel,
    windowSizeClass: WindowWidthSizeClass = WindowWidthSizeClass.Compact,
    onStartSession: () -> Unit = {},
    onOpenVerbatim: () -> Unit = {},
    onSessionSelected: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val motion = LocalAppMotion.current
    var calendarExpanded by rememberSaveable { mutableStateOf(false) }
    val hasAnyHistory = state.history.isNotEmpty() || state.comparablePrvPoints.isNotEmpty()
    val horizontalPadding = when (windowSizeClass) {
        WindowWidthSizeClass.Expanded -> AppSpacing.Large
        WindowWidthSizeClass.Medium -> AppSpacing.ExtraLarge
        else -> AppSpacing.Screen
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = AppSpacing.Medium),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Medium)
    ) {
        item {
            reportHeader(
                showCalendarToggle = hasAnyHistory,
                calendarExpanded = calendarExpanded,
                onToggleCalendar = { calendarExpanded = !calendarExpanded }
            )
        }
        if (!hasAnyHistory) {
            item {
                UnifiedEmptyOverviewCard(state)
            }
            item {
                EmptyHistoryPrompt(
                    onStartSession = onStartSession,
                    onOpenVerbatim = onOpenVerbatim
                )
            }
        } else {
            if (calendarExpanded) {
                item {
                    val motionMs = motion.crossfadeDuration(com.stressdetector.mobile.ui.AppMotionSpec.STATE_MS)
                    val exitMs = motion.crossfadeDuration(com.stressdetector.mobile.ui.AppMotionSpec.INSTANT_MS)
                    AnimatedVisibility(
                        visible = calendarExpanded,
                        enter = if (motion.enabled) {
                            fadeIn(tween(motionMs)) + expandVertically(tween(motionMs))
                        } else {
                            fadeIn(tween(motionMs))
                        },
                        exit = if (motion.enabled) {
                            fadeOut(tween(exitMs)) + shrinkVertically(tween(exitMs))
                        } else {
                            fadeOut(tween(exitMs))
                        }
                    ) {
                        CalendarCard(state = state, viewModel = viewModel)
                    }
                }
            }
            item { selectedDaySummaryCard(state) }
            item { weeklyTrendCard(state) }
            item {
                com.stressdetector.mobile.ui.screens.ComparablePrvTrendSection(state, viewModel)
            }
            item { sessionHistoryCard(state, onSessionSelected) }
        }
    }
}

@Composable
private fun reportHeader(showCalendarToggle: Boolean, calendarExpanded: Boolean, onToggleCalendar: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.Micro),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Riwayat",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (showCalendarToggle) {
            TextButton(
                onClick = onToggleCalendar,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        stateDescription = if (calendarExpanded) "Kalender terbuka" else "Kalender tertutup"
                    }
            ) {
                androidx.compose.material3.Icon(
                    Icons.Default.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Text("Kalender")
                androidx.compose.material3.Icon(
                    if (calendarExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun UnifiedEmptyOverviewCard(state: MobileUiState) {
    PremiumCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Medium)) {
            DaySummaryContent(state)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            WeeklyTrendContent(state)
        }
    }
}

@Composable
private fun EmptyHistoryPrompt(onStartSession: () -> Unit, onOpenVerbatim: () -> Unit) {
    PremiumCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
            Text(
                text = "Belum ada sesi tersimpan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Mulai pengukuran 5 menit bersama Galaxy Watch untuk melihat tren stres dan riwayat harian.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onStartSession,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Mulai sesi")
            }
            TextButton(
                onClick = onOpenVerbatim,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Buka Verbatim+")
            }
        }
    }
}

@Composable
private fun selectedDaySummaryCard(state: MobileUiState) {
    PremiumCard {
        DaySummaryContent(state)
    }
}

@Composable
private fun DaySummaryContent(state: MobileUiState) {
    val summary = state.selectedDaySummary
    val clinical = MaterialTheme.clinicalColors
    val ratioPct = "%.0f".format(summary.stressRate * 100)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ringkasan hari",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = formatDate(state.selectedReportDateMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Medium)
        ) {
            SummaryPrimaryKpi(
                label = "Total sesi",
                value = "${summary.total}",
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            SummaryPrimaryKpi(
                label = "Rasio stres",
                value = "$ratioPct%",
                valueColor = if (summary.stressCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Medium)
        ) {
            SummaryBreakdownItem(
                label = "Stres",
                value = "${summary.stressCount}",
                dotColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            SummaryBreakdownItem(
                label = "Normal",
                value = "${summary.normalCount}",
                dotColor = clinical.physiological,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryPrimaryKpi(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = valueColor
        )
    }
}

@Composable
private fun SummaryBreakdownItem(label: String, value: String, dotColor: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusDot(color = dotColor, size = 8.dp)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun weeklyTrendCard(state: MobileUiState) {
    PremiumCard {
        WeeklyTrendContent(state)
    }
}

@Composable
private fun WeeklyTrendContent(state: MobileUiState) {
    val maxTotal = state.weeklyTrend.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
    val allEmpty = state.weeklyTrend.isEmpty() || state.weeklyTrend.all { it.total == 0 }
    val barAreaHeight = if (allEmpty) 12 else HISTORY_TREND_BAR_MAX_HEIGHT_DP
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tren mingguan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "7 hari terakhir",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.weeklyTrend.isEmpty()) {
            Text(
                text = "Belum ada data mingguan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                state.weeklyTrend.forEach { item ->
                    WeeklyTrendDayBar(
                        dayLabel = item.dayLabel,
                        total = item.total,
                        stressCount = item.stressCount,
                        maxTotal = maxTotal,
                        barAreaHeightDp = barAreaHeight,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (allEmpty) {
                Text(
                    text = "Belum ada sesi dalam 7 hari terakhir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WeeklyTrendDayBar(
    dayLabel: String,
    total: Int,
    stressCount: Int,
    maxTotal: Int,
    barAreaHeightDp: Int = HISTORY_TREND_BAR_MAX_HEIGHT_DP,
    modifier: Modifier = Modifier
) {
    val clinical = MaterialTheme.clinicalColors
    val ratio = total.toFloat() / maxTotal.toFloat()
    val normalCount = (total - stressCount).coerceAtLeast(0)
    val barColor = if (stressCount > normalCount) MaterialTheme.colorScheme.error else clinical.physiologicalChart
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barAreaHeightDp.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(TREND_BAR_WIDTH_FRACTION)
                    .height(
                        if (total > 0) {
                            (barAreaHeightDp * ratio).coerceAtLeast(TREND_BAR_MIN_HEIGHT_DP).dp
                        } else {
                            TREND_BAR_EMPTY_HEIGHT_DP.dp
                        }
                    )
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(if (total > 0) barColor else MaterialTheme.colorScheme.outlineVariant)
            )
        }
        Text(
            text = dayLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = if (total > 0) "$stressCount/$total" else "—",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = if (total > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun sessionHistoryCard(state: MobileUiState, onSessionSelected: (String) -> Unit) {
    PremiumCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daftar sesi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${state.selectedDayHistory.size} sesi",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.selectedDayHistory.isEmpty()) {
                Text(
                    text = "Tidak ada sesi pada tanggal ini. Pilih tanggal lain di Kalender.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                state.selectedDayHistory.forEach { session ->
                    HistoryRow(session = session, onClick = { onSessionSelected(session.sessionId) })
                }
            }
        }
    }
}

// ─── Calendar Card ────────────────────────────────────────────────────────────

@Composable
private fun CalendarCard(state: MobileUiState, viewModel: StressViewModel) {
    PremiumCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.IconButton(onClick = {
                    viewModel.changeReportMonth(-1)
                }, modifier = Modifier.semantics { contentDescription = "Bulan sebelumnya" }) {
                    androidx.compose.material3.Icon(Icons.Default.ChevronLeft, contentDescription = null)
                }
                Text(
                    formatMonth(state.reportMonthMillis),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                androidx.compose.material3.IconButton(onClick = {
                    viewModel.changeReportMonth(1)
                }, modifier = Modifier.semantics { contentDescription = "Bulan berikutnya" }) {
                    androidx.compose.material3.Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
            Button(
                onClick = viewModel::selectToday,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) { Text("Hari ini") }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab").forEach { label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            state.calendarDays.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        CalendarDayCell(
                            day = day,
                            selected = sameDay(day.dateMillis, state.selectedReportDateMillis),
                            onClick = { viewModel.selectReportDate(day.dateMillis) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(day: CalendarDayItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val clinical = MaterialTheme.clinicalColors
    val bgColor = when {
        selected -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val textColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        !day.inCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(
                role = Role.Button,
                onClickLabel = "Pilih ${day.dayOfMonth}",
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                stateDescription = if (selected) "Dipilih" else "Tidak dipilih"
                contentDescription = "${day.dayOfMonth}, ${day.total} sesi, ${day.stressCount} stres"
            }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "${day.dayOfMonth}",
            color = textColor,
            style = MaterialTheme.typography.bodySmall.tabular(),
            fontWeight = FontWeight.Medium
        )
        if (day.total > 0) {
            Text(
                "${day.stressCount}/${day.total}",
                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f) else clinical.marker,
                style = MaterialTheme.typography.labelSmall.tabular()
            )
        }
    }
}

// ─── Session History Row ──────────────────────────────────────────────────────

@Composable
private fun HistoryRow(session: StressSessionEntity, onClick: () -> Unit) {
    val clinical = MaterialTheme.clinicalColors
    val status = HistoryStatusMapper.map(
        finalLabel = session.finalLabel,
        errorReason = session.errorReason,
        reportStatus = null,
        transportIncomplete = session.transportIncomplete
    )
    val (statusLabel, accent, containerColor) = when (status) {
        HistoryResultStatus.STRESS -> Triple(
            "Stres",
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
        )
        HistoryResultStatus.NORMAL -> Triple(
            "Normal",
            clinical.physiological,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        )
        HistoryResultStatus.INVALID -> Triple(
            "Tidak valid",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Buka laporan sesi ${session.sessionId}" }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            session.formatTime(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall.tabular()
        )
        Text(
            statusLabel,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

// ─── Format Helpers ───────────────────────────────────────────────────────────

private fun StressSessionEntity.formatTime(): String = SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(endedAtMillis))

private fun formatDate(timeMillis: Long): String = SimpleDateFormat("EEE, dd MMM yyyy", Locale("id", "ID")).format(Date(timeMillis))

private fun formatMonth(timeMillis: Long): String = SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date(timeMillis))

private fun sameDay(left: Long, right: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = left }
    val b = Calendar.getInstance().apply { timeInMillis = right }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
