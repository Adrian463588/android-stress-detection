package com.stressdetector.mobile.widget

import com.stressdetector.mobile.domain.history.HistoryResultStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetUiMapperTest {
    private val nowMillis = 1_765_000_000_000L

    @Test
    fun mapStressStatusWidgetFormatsPopulatedAndEmptyStatesCleanly() {
        val populatedSummary = WidgetStressSummary(
            period = WidgetPeriod.WEEKLY,
            totalSessions = 5,
            validSessions = 4,
            stressSessions = 1,
            normalSessions = 3,
            invalidSessions = 1,
            stressRatePct = 25,
            averageStressProbabilityPct = 34,
            latestStatus = HistoryResultStatus.NORMAL,
            latestTimestampMillis = nowMillis - 120_000L,
            latestProbabilityPct = 22,
            trendDirection = StressTrendDirection.IMPROVING
        )
        val tempSummary = WidgetTemperatureSummary(
            status = WidgetTemperatureStatus.LIVE_RECENT,
            formattedTemperature = "35.4 °C",
            statusLabel = "Watch terhubung · 2m lalu",
            ageLabel = "2m lalu"
        )

        val uiModel = WidgetUiMapper.mapStressStatusWidget(populatedSummary, tempSummary, nowMillis)

        assertEquals("Mingguan", uiModel.periodToggleLabel)
        assertEquals("Normal", uiModel.currentStatusLabel)
        assertEquals(LatestStressBadgeKind.NORMAL, uiModel.latestBadgeKind)
        assertEquals("7 Hari: 25% stres · rerata 34%", uiModel.periodSummaryHeadline)
        assertEquals("1 stres · 3 normal · 1 tdk valid", uiModel.periodBreakdownLine)
        assertEquals("Tren membaik", uiModel.trendLabel)
        assertEquals("35.4 °C", uiModel.formattedTemperature)
    }

    @Test
    fun mapCounselorCompanionWidgetIncludesThreeNonDiagnosticPrompts() {
        val reminder = DisplayTherapyReminder(
            reminderId = "r1",
            modality = TherapyModality.CBT,
            title = "Catatan Pikiran (CBT)",
            scheduleText = "Waktunya latihan",
            promptText = "Bantu saya mengisi Catatan Pikiran CBT",
            status = TherapyReminderStatus.DUE,
            completedCount = 3,
            isFromInAppFollowUp = false
        )

        val uiModel = WidgetUiMapper.mapCounselorCompanionWidget(reminder)

        assertEquals(3, uiModel.quickPrompts.size)
        assertEquals("CBT", uiModel.therapyModalityLabel)
        assertEquals("Selesai", uiModel.actionButtonLabel)
        assertEquals("3 selesai", uiModel.completedBadgeLabel)
        assertTrue(uiModel.isTherapyDue)
    }
}
