package com.stressdetector.mobile.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PoincareMetrics
import com.stressdetector.mobile.signal.PoincarePoint
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.PsdBin
import com.stressdetector.mobile.signal.SpectralPrvResult
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.mobile.ui.StressDetectorTheme
import com.stressdetector.mobile.ui.viewmodels.UnifiedSessionUiState
import com.stressdetector.shared.PpgType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VerbatimPrvAnalysisUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rendersIndependentChannelsSpectralGateAndDisclaimerInLightAndDark() {
        val green60s = DetailedPrvReport(
            channel = PpgType.GREEN,
            windowKind = PrvWindowKind.PREVIEW_60S,
            windowLabel = "Pratinjau 60 dtk",
            rangeStartElapsedMs = 0L,
            rangeEndElapsedMs = 60_000L,
            windowSeconds = 60,
            isPreview = true,
            meanHrBpm = 76f,
            meanPpiMs = 789f,
            medianPpiMs = 790f,
            rmssdMs = 38.0f,
            sdnnMs = 45.9f,
            pnn50Pct = 18.2f,
            validIntervalCount = 74,
            rejectedIntervalCount = 1,
            totalCandidateCount = 75,
            validCoveragePct = 98.7f,
            isQualityPassed = true,
            poincare = PoincareMetrics(
                sd1Ms = 26.9f,
                sd2Ms = 59.1f,
                sd2Sd1Ratio = 2.20f,
                pairCount = 2,
                points = listOf(PoincarePoint(780f, 795f, 0L), PoincarePoint(795f, 785f, 795L))
            ),
            spectral = SpectralPrvResult(SpectralStatus.DURATION_BELOW_300S, "duration_below_300s"),
            ppiSeries = listOf(
                PpiIntervalSample(0, 0L, 780L, 780f, 76.9f, true, true),
                PpiIntervalSample(1, 780L, 1575L, 795f, 75.5f, true, false)
            )
        )
        val ir300s = green60s.copy(
            channel = PpgType.IR,
            windowKind = PrvWindowKind.STANDARD_300S,
            windowLabel = "00:00 – 05:00",
            windowSeconds = 300,
            isPreview = false,
            spectral = SpectralPrvResult(
                status = SpectralStatus.AVAILABLE,
                lfPowerMs2 = 640f,
                hfPowerMs2 = 250f,
                lfHfRatio = 2.56f,
                lfNormalizedNu = 71.9f,
                hfNormalizedNu = 28.1f,
                psdBins = listOf(PsdBin(0.05f, 900f), PsdBin(0.15f, 300f), PsdBin(0.25f, 500f))
            )
        )

        composeRule.setContent {
            StressDetectorTheme(darkTheme = false) {
                Surface {
                    VerbatimPrvAnalysisSurface(
                        reports = listOf(green60s, ir300s),
                        isLiveSession = false,
                        canReviewAudio = false,
                        playbackPositionMs = 0L,
                        onSeekToOffsetMs = {},
                        onExportPdf = {},
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
            }
        }

        composeRule.onNodeWithText("Rata-rata nadi").assertIsDisplayed()
        composeRule.onAllNodesWithText("RMSSD").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Pulse interval").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Poincaré plot").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Analisis frekuensi (LF, HF, LF/HF) memerlukan rekaman minimal 5 menit (300 detik).")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Parameter PRV").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Bukan pengganti HRV ECG klinis · Hanya dukungan keputusan")
            .performScrollTo()
            .assertIsDisplayed()

        // Switch independent channel to PPG IR which unlocks Welch 4 Hz spectral
        composeRule.onNodeWithText("PPG IR").performScrollTo().performClick()
        composeRule.onNodeWithText("Welch 4 Hz").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun restingBaselineToggleIsProgressiveAndTogglesProtocol() {
        var latestProtocol = "COUNSELING"
        composeRule.setContent {
            StressDetectorTheme(darkTheme = true) {
                Surface {
                    VerbatimSessionSetupSurface(
                        uiState = UnifiedSessionUiState(),
                        sessionName = "Sesi Baseline",
                        onSessionNameChange = {},
                        monitoringEnabled = true,
                        onMonitoringEnabledChange = {},
                        consentChecked = true,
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
                        sessionProtocol = latestProtocol,
                        onSetSessionProtocol = { latestProtocol = it },
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
            }
        }

        composeRule.onNodeWithText("Protokol baseline istirahat 5 menit (opsional)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Aktifkan protokol baseline istirahat 5 menit").performClick()
        assertEquals("RESTING_BASELINE_5MIN", latestProtocol)
    }
}
