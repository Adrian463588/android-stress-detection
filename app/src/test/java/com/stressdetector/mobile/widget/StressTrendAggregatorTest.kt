package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.db.StressSessionEntity
import com.stressdetector.mobile.domain.LocalDayBoundaryProvider
import com.stressdetector.mobile.domain.history.HistoryResultStatus
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StressTrendAggregatorTest {
    private val zoneId = ZoneId.of("Asia/Jakarta")
    private val boundaryProvider = LocalDayBoundaryProvider(zoneId)
    private val nowMillis = ZonedDateTime.of(2026, 12, 8, 18, 0, 0, 0, zoneId).toInstant().toEpochMilli()

    private fun session(id: String, daysAgo: Long, label: String, probability: Float?, errorReason: String? = null): StressSessionEntity {
        val endedAt = nowMillis - daysAgo * 86_400_000L
        return StressSessionEntity(
            sessionId = id,
            startedAtMillis = endedAt - 300_000L,
            endedAtMillis = endedAt,
            durationMillis = 300_000L,
            primarySensor = "green",
            finalLabel = label,
            confidence = 0.88f,
            qualityTier = "good",
            stressProbability = probability,
            greenSampleCount = 7500,
            irSampleCount = 7500,
            errorReason = errorReason,
            transportIncomplete = false,
            transportFailureReason = null
        )
    }

    @Test
    fun summarizeWeeklyExcludesOlderAndInvalidSessionsFromRates() {
        val sessions = listOf(
            session("s1", daysAgo = 0, label = "Stress", probability = 0.80f),
            session("s2", daysAgo = 2, label = "Normal", probability = 0.20f),
            session("s3", daysAgo = 5, label = "Normal", probability = 0.40f),
            session("s4", daysAgo = 1, label = "Signal unavailable", probability = null, errorReason = "bad_sqa"),
            session("s5", daysAgo = 14, label = "Stress", probability = 0.90f)
        )

        val weekly = StressTrendAggregator.summarize(sessions, WidgetPeriod.WEEKLY, nowMillis, boundaryProvider)

        assertEquals(WidgetPeriod.WEEKLY, weekly.period)
        assertEquals(4, weekly.totalSessions)
        assertEquals(3, weekly.validSessions)
        assertEquals(1, weekly.stressSessions)
        assertEquals(2, weekly.normalSessions)
        assertEquals(1, weekly.invalidSessions)
        assertEquals(33, weekly.stressRatePct)
        assertEquals(47, weekly.averageStressProbabilityPct)
        assertEquals(HistoryResultStatus.STRESS, weekly.latestStatus)
        assertEquals(80, weekly.latestProbabilityPct)
    }

    @Test
    fun summarizeMonthlyIncludesAllThirtyDaysAndDetectsImprovingTrend() {
        val sessions = listOf(
            // Earlier half (15..29 days ago): 2 stress, 0 normal -> 100% stress
            session("old1", daysAgo = 20, label = "Stress", probability = 0.85f),
            session("old2", daysAgo = 22, label = "Stress", probability = 0.75f),
            // Recent half (0..14 days ago): 0 stress, 2 normal -> 0% stress
            session("new1", daysAgo = 1, label = "Normal", probability = 0.25f),
            session("new2", daysAgo = 3, label = "Normal", probability = 0.15f),
            // Outside 30 days: excluded from monthly counts
            session("tooOld", daysAgo = 35, label = "Stress", probability = 0.95f)
        )

        val monthly = StressTrendAggregator.summarize(sessions, WidgetPeriod.MONTHLY, nowMillis, boundaryProvider)

        assertEquals(4, monthly.validSessions)
        assertEquals(2, monthly.stressSessions)
        assertEquals(2, monthly.normalSessions)
        assertEquals(50, monthly.stressRatePct)
        assertEquals(StressTrendDirection.IMPROVING, monthly.trendDirection)
        assertEquals(HistoryResultStatus.NORMAL, monthly.latestStatus)
    }

    @Test
    fun summarizeEmptySessionsReturnsNullLatestAndZeroCounts() {
        val empty = StressTrendAggregator.summarize(emptyList(), WidgetPeriod.WEEKLY, nowMillis, boundaryProvider)
        assertEquals(0, empty.totalSessions)
        assertEquals(0, empty.validSessions)
        assertNull(empty.latestStatus)
        assertNull(empty.stressRatePct)
        assertNull(empty.averageStressProbabilityPct)
        assertEquals(StressTrendDirection.INSUFFICIENT_DATA, empty.trendDirection)
    }
}
