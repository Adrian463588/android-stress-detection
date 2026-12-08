package com.stressdetector.mobile.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.domain.ComparablePrvSessionPoint
import com.stressdetector.mobile.domain.PrvHistoryFilter
import com.stressdetector.mobile.ui.StressDetectorTheme
import com.stressdetector.shared.PpgType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComparablePrvTrendSectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun segmentedFilterSwitchesAndDisplaysStructuredEmptyAndPopulatedStates() {
        var selectedFilter by mutableStateOf(PrvHistoryFilter.ALL)
        val samplePoints = listOf(
            ComparablePrvSessionPoint(
                sessionId = "s1",
                sessionName = "Sesi Pagi 01",
                startedAtMillis = 1_765_000_000_000L,
                sessionProtocol = "COUNSELING",
                channel = PpgType.GREEN,
                wearerRole = "CLIENT",
                windowSeconds = 300,
                meanHrBpm = 72f,
                rmssdMs = 42f,
                sdnnMs = 54f,
                validCoveragePct = 0.95f
            )
        )
        var points by mutableStateOf<List<ComparablePrvSessionPoint>>(emptyList())

        composeRule.setContent {
            StressDetectorTheme(darkTheme = true) {
                ComparablePrvTrendContent(
                    points = points,
                    selectedFilter = selectedFilter,
                    onSelectFilter = { selectedFilter = it }
                )
            }
        }

        composeRule.onNodeWithText("Tren PRV Terbanding").assertIsDisplayed()
        composeRule.onNodeWithText("0 sesi").assertIsDisplayed()
        composeRule.onNodeWithText("Semua").assertIsDisplayed()
        composeRule.onNodeWithText("5 Menit").assertIsDisplayed()
        composeRule.onNodeWithText("Baseline").assertIsDisplayed()
        composeRule.onNodeWithText("Belum ada data PRV tervalidasi").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Baseline Istirahat").performClick()
        assertEquals(PrvHistoryFilter.RESTING_BASELINE, selectedFilter)

        composeRule.runOnIdle {
            points = samplePoints
            selectedFilter = PrvHistoryFilter.FIVE_MIN
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 sesi").assertIsDisplayed()
        composeRule.onNodeWithText("Sesi Pagi 01").assertIsDisplayed()
        composeRule.onNodeWithText("RMSSD 42 ms · 72 BPM").assertIsDisplayed()
    }
}
