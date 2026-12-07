package com.stressdetector.mobile.visual

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.ui.StressDetectorTheme
import com.stressdetector.mobile.ui.screens.VerbatimSessionSetupSurface
import com.stressdetector.mobile.ui.viewmodels.UnifiedSessionUiState
import com.stressdetector.mobile.visual.capture.CameraCapabilitySnapshot
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualPipelineState
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualThermalTier
import com.stressdetector.mobile.visual.processing.VisualLiveTelemetry
import com.stressdetector.mobile.visual.processing.VisualSelection
import com.stressdetector.mobile.visual.ui.VisualDraft
import com.stressdetector.mobile.visual.ui.VisualLiveEnableCard
import com.stressdetector.mobile.visual.ui.VisualLivePanel
import com.stressdetector.mobile.visual.ui.VisualSetupSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualSetupComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun visualDefaultsOffAndRequiresSeparateConsentBeforePermission() {
        var capturedDraft: VisualDraft? = null
        compose.setContent {
            val draft = remember { VisualDraft() }.also { capturedDraft = it }
            StressDetectorTheme {
                VisualSetupSection(
                    draft = draft,
                    allowed = false,
                    requestPermission = {},
                    preview = null,
                    quality = VisualQuality.PREPARING
                )
            }
        }
        val toggle = compose.onNodeWithContentDescription("Gunakan kamera sesi ini")
        toggle.assertIsOff()
        compose.onNodeWithText("Izinkan kamera").assertDoesNotExist()
        toggle.performClick()
        compose.onNodeWithText("Klien").performClick()
        compose.onNodeWithText("Kamera belakang").performClick()
        compose.onNodeWithText("Izinkan kamera").assertDoesNotExist()
        compose.onNodeWithContentDescription("Saya menyetujui penggunaan kamera").performClick()
        compose.onNodeWithText("Kamera belum diizinkan. Anda tetap dapat memulai sesi tanpa kamera.").assertExists()
        compose.onNodeWithText("Izinkan kamera").assertExists()
        assertEquals(VisualLens.BACK, capturedDraft?.lens)
        assertEquals(VisualRole.CLIENT, capturedDraft?.role)
    }

    @Test
    fun setupLanguageSelectorStacksCleanlyAt320dpAnd200PercentFont() {
        compose.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 2.0f)) {
                StressDetectorTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        var selectedLang by remember { mutableStateOf("id") }
                        VerbatimSessionSetupSurface(
                            uiState = UnifiedSessionUiState(selectedLanguage = selectedLang),
                            sessionName = "Sesi Verbatim",
                            onSessionNameChange = {},
                            monitoringEnabled = false,
                            onMonitoringEnabledChange = {},
                            consentChecked = false,
                            onConsentCheckedChange = {},
                            microphoneGranted = true,
                            onStartSession = {},
                            onImportAudio = {},
                            onOpenDrawer = {},
                            onSelectSession = {},
                            onSetLanguage = { selectedLang = it },
                            onSetWatchWearerRole = {},
                            onRefreshReadiness = {},
                            onOpenProfile = {},
                            onRequestMicrophonePermission = {},
                            visualSetup = {
                                val draft = remember { VisualDraft() }
                                VisualSetupSection(
                                    draft = draft,
                                    allowed = false,
                                    requestPermission = {},
                                    preview = null,
                                    quality = VisualQuality.PREPARING
                                )
                            }
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Indonesia").assertIsDisplayed()
        compose.onNodeWithText("English").assertIsDisplayed()
        compose.onNodeWithText("Observasi visual").assertExists()
    }

    @Test
    fun livePanelShowsRealModalityStatusAndCollapsedMeasurementDetails() {
        var pauseClicks = 0
        var lensClicks = 0
        var stopClicks = 0
        val selection = VisualSelection(
            sessionId = "s-live-1",
            config = VisualConfig(VisualRole.CLIENT, face = true, body = true, lens = VisualLens.BACK)
        )
        val telemetry = VisualLiveTelemetry(
            quality = VisualQuality.VALID,
            faceObserved = true,
            bodyObserved = true,
            faceCalibrated = true,
            bodyCalibrated = false,
            validFrames = 42L,
            estimatedFps = 12.5,
            faceFps = 16.4,
            poseFps = 5.8,
            headYawDeg = 4.0,
            headPitchDeg = -2.0,
            headRollDeg = 1.0,
            gazeHorizontal = 0.45,
            gazeVertical = 0.0,
            blinkCount = 7,
            blinkRatePerMin = 14.0,
            bodyOrientationDeg = 8.5,
            handsVisible = false,
            torsoVisible = false,
            liveFeatures = mapOf(
                VisualFeature.BROW_MOVEMENT to 0.22,
                VisualFeature.GAZE_HORIZONTAL to 0.45,
                VisualFeature.SHOULDER_TILT to -1.5,
                VisualFeature.SHOULDER_ELEVATION to 0.45,
                VisualFeature.BODY_ORIENTATION to 8.5
            ),
            capability = CameraCapabilitySnapshot(
                lens = VisualLens.BACK,
                maxStandardFps = 30,
                maxHighSpeedFps = 120,
                realtimeClock = true,
                supportsHighSpeedSpotting = false
            ),
            clockUncertaintyMs = 1L
        )
        compose.setContent {
            StressDetectorTheme {
                MaterialTheme {
                    VisualLivePanel(
                        selection = selection,
                        quality = VisualQuality.VALID,
                        preview = null,
                        storageFailed = false,
                        onPause = { pauseClicks++ },
                        onStop = { stopClicks++ },
                        telemetry = telemetry,
                        onSwitchLens = { lensClicks++ }
                    )
                }
            }
        }
        compose.onNodeWithText("Observasi visual").assertIsDisplayed()
        compose.onNodeWithText("Klien · Kamera aktif").assertIsDisplayed()
        compose.onNodeWithText("Wajah: Terpantau · Tubuh: Menyiapkan acuan").assertIsDisplayed()
        compose.onNodeWithText("Frame kamera diproses lokal dan tidak disimpan ke penyimpanan.").assertDoesNotExist()
        compose.onNodeWithText("Detail pengukuran").performClick()
        compose.onNodeWithText("Lensa Belakang · Wajah 16.4 fps · Postur 5.8 fps · Kamera maks 30 fps").assertIsDisplayed()
        compose.onNodeWithText("Observasi gerakan wajah (blendshape; bukan FACS AU tervalidasi)").assertExists()
        compose.onNodeWithText("Arah pandang: Kanan · Kedipan: 7 kedipan (14.0/mnt)").assertExists()
        compose.onNodeWithText("Orientasi tubuh 8.5° · Gerakan tangan Di luar frame · Kontak tangan-wajah Di luar frame").assertExists()
        compose.onNodeWithText("Jeda kamera").performClick()
        compose.onNodeWithText("Ganti kamera").performClick()
        compose.onNodeWithText("Matikan kamera").performClick()
        assertTrue(pauseClicks == 1 && lensClicks == 1 && stopClicks == 1)
    }

    @Test
    fun liveEnableCardRequiresRoleConsentAndPermissionBeforeEnabling() {
        var enabledConfig: VisualConfig? = null
        var allowed by mutableStateOf(false)
        compose.setContent {
            StressDetectorTheme {
                VisualLiveEnableCard(
                    sessionId = "s-mid-enable",
                    allowed = allowed,
                    requestPermission = { allowed = true },
                    onEnable = { enabledConfig = it }
                )
            }
        }
        compose.onNodeWithText("Kamera nonaktif").assertIsDisplayed()
        compose.onNodeWithText("Aktifkan kamera").performClick()
        compose.onNodeWithText("Mulai kamera").assertIsNotEnabled()
        compose.onNodeWithText("Psikolog").performClick()
        compose.onNodeWithText("Kamera belakang").performClick()
        compose.onNodeWithContentDescription("Saya menyetujui penggunaan kamera").performClick()
        compose.onNodeWithText("Izinkan kamera").performClick()
        compose.onNodeWithText("Mulai kamera").assertIsEnabled().performClick()
        assertEquals(VisualConfig(VisualRole.CLINICIAN, face = true, body = true, lens = VisualLens.BACK), enabledConfig)
    }

    @Test
    fun switchTogglesRemainVisibleAndAccessibleInLightAndDarkModesAt600dpAnd200PercentFont() {
        var darkMode by mutableStateOf(false)
        compose.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 2.0f)) {
                StressDetectorTheme(darkTheme = darkMode) {
                    Box(modifier = Modifier.width(600.dp).verticalScroll(rememberScrollState())) {
                        VerbatimSessionSetupSurface(
                            uiState = UnifiedSessionUiState(selectedLanguage = "id"),
                            sessionName = "Sesi Verbatim",
                            onSessionNameChange = {},
                            monitoringEnabled = false,
                            onMonitoringEnabledChange = {},
                            consentChecked = false,
                            onConsentCheckedChange = {},
                            microphoneGranted = true,
                            onStartSession = {},
                            onImportAudio = {},
                            onOpenDrawer = {},
                            onSelectSession = {},
                            onSetLanguage = {},
                            onSetWatchWearerRole = {},
                            onRefreshReadiness = {},
                            onOpenProfile = {},
                            onRequestMicrophonePermission = {},
                            visualSetup = {
                                val draft = remember { VisualDraft() }
                                VisualSetupSection(
                                    draft = draft,
                                    allowed = true,
                                    requestPermission = {},
                                    preview = null,
                                    quality = VisualQuality.PREPARING
                                )
                            }
                        )
                    }
                }
            }
        }
        compose.onNode(hasContentDescription("Aktifkan pemantauan Galaxy Watch"))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        compose.onNode(hasContentDescription("Gunakan kamera sesi ini"))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        darkMode = true
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Aktifkan pemantauan Galaxy Watch"))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        compose.onNode(hasContentDescription("Gunakan kamera sesi ini"))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun thermalAdaptiveAndThermalPausedControlsMatchStateInLightAndDarkModes() {
        var darkMode by mutableStateOf(false)
        var quality by mutableStateOf(VisualQuality.VALID)
        var selection by mutableStateOf(
            VisualSelection(
                sessionId = "s-thermal-ui",
                config = VisualConfig(VisualRole.CLIENT, face = true, body = true, lens = VisualLens.FRONT),
                thermalPaused = false,
                thermalTier = VisualThermalTier.ADAPTIVE_STEP_DOWN
            )
        )
        var telemetry by mutableStateOf(
            VisualLiveTelemetry(
                quality = VisualQuality.VALID,
                pipelineState = VisualPipelineState.THERMAL_ADAPTIVE,
                faceObserved = true,
                bodyObserved = true,
                thermalTier = VisualThermalTier.ADAPTIVE_STEP_DOWN,
                thermalStatusCode = 2
            )
        )
        var storageFailed by mutableStateOf(false)
        var overrideClicks = 0
        var stopClicks = 0

        compose.setContent {
            StressDetectorTheme(darkTheme = darkMode) {
                VisualLivePanel(
                    selection = selection,
                    quality = quality,
                    preview = null,
                    storageFailed = storageFailed,
                    onPause = {},
                    onStop = { stopClicks++ },
                    telemetry = telemetry,
                    onSwitchLens = {},
                    onRecalibrate = {},
                    onResumeThermalOverride = { overrideClicks++ }
                )
            }
        }

        // Light mode Tier 1 ADAPTIVE_STEP_DOWN keeps live analysis active with amber badge and standard controls.
        compose.onNodeWithText("Mode hemat panas aktif · Analisis berlanjut").assertIsDisplayed()
        compose.onNodeWithText("Jeda kamera").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Ganti kamera").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Tangkap acuan").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Lanjutkan observasi").assertDoesNotExist()
        compose.onNodeWithText("Sebagian observasi visual belum tersimpan.").assertDoesNotExist()

        // Tier 2 FACE_ONLY keeps camera/face controls active and clearly shows pose paused temporarily.
        darkMode = true
        selection = selection.copy(thermalTier = VisualThermalTier.FACE_ONLY)
        telemetry = telemetry.copy(
            thermalTier = VisualThermalTier.FACE_ONLY,
            thermalStatusCode = 3,
            thermalPoseSuspended = true,
            bodyObserved = false
        )
        compose.waitForIdle()
        compose.onNodeWithText("Mode hemat panas aktif · Analisis berlanjut").assertIsDisplayed()
        compose.onNodeWithText("Wajah: Menyiapkan acuan · Tubuh: Dijeda sementara (hemat panas)").assertIsDisplayed()
        compose.onNodeWithText("Ganti kamera").assertIsDisplayed()

        // Tier 3 THERMAL_PAUSED replaces dead controls with single recovery CTA + Matikan kamera.
        quality = VisualQuality.THERMAL
        selection = selection.copy(thermalPaused = true, thermalTier = VisualThermalTier.CRITICAL_PAUSED)
        telemetry = telemetry.copy(
            quality = VisualQuality.THERMAL,
            pipelineState = VisualPipelineState.THERMAL_PAUSED,
            thermalTier = VisualThermalTier.CRITICAL_PAUSED,
            thermalStatusCode = 4,
            thermalPoseSuspended = false
        )
        compose.waitForIdle()
        compose.onNodeWithText("Klien · Kamera dijeda sementara (suhu kritis)").assertIsDisplayed()
        compose.onNodeWithText("Lanjutkan observasi").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Matikan kamera").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Jeda kamera").assertDoesNotExist()
        compose.onNodeWithText("Ganti kamera").assertDoesNotExist()
        compose.onNodeWithText("Tangkap acuan").assertDoesNotExist()
        assertEquals(1, overrideClicks)
        assertEquals(1, stopClicks)

        // UNAVAILABLE also hides dead camera buttons and shows error banner only when storageFailed=true.
        quality = VisualQuality.UNAVAILABLE
        selection = selection.copy(thermalPaused = false, thermalTier = VisualThermalTier.NOMINAL)
        telemetry = telemetry.copy(quality = VisualQuality.UNAVAILABLE, pipelineState = VisualPipelineState.LIMITED_QUALITY)
        storageFailed = true
        compose.waitForIdle()
        compose.onNodeWithText("Sebagian observasi visual belum tersimpan.").assertIsDisplayed()
        compose.onNodeWithText("Jeda kamera").assertDoesNotExist()
        compose.onNodeWithText("Ganti kamera").assertDoesNotExist()
        compose.onNodeWithText("Tangkap acuan").assertDoesNotExist()
        compose.onNodeWithText("Matikan kamera").assertIsDisplayed()
    }
}
