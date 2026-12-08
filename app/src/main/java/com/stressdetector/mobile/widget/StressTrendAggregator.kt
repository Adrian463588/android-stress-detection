package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.db.StressSessionEntity
import com.stressdetector.mobile.domain.LocalDayBoundaryProvider
import com.stressdetector.mobile.domain.history.HistoryResultStatus
import com.stressdetector.mobile.domain.history.HistoryStatusMapper
import java.time.ZoneId
import kotlin.math.roundToInt

enum class WidgetPeriod(val days: Int, val shortLabel: String, val toggleActionLabel: String) {
    WEEKLY(days = 7, shortLabel = "7 Hari", toggleActionLabel = "Mingguan"),
    MONTHLY(days = 30, shortLabel = "30 Hari", toggleActionLabel = "Bulanan");

    fun next(): WidgetPeriod = if (this == WEEKLY) MONTHLY else WEEKLY

    companion object {
        fun fromStored(raw: String?): WidgetPeriod = entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: WEEKLY
    }
}

enum class StressTrendDirection {
    IMPROVING,
    STABLE,
    ELEVATED,
    INSUFFICIENT_DATA
}

data class WidgetStressSummary(
    val period: WidgetPeriod,
    val totalSessions: Int,
    val validSessions: Int,
    val stressSessions: Int,
    val normalSessions: Int,
    val invalidSessions: Int,
    val stressRatePct: Int?,
    val averageStressProbabilityPct: Int?,
    val latestStatus: HistoryResultStatus?,
    val latestTimestampMillis: Long?,
    val latestProbabilityPct: Int?,
    val trendDirection: StressTrendDirection
)

/**
 * Pure weekly/monthly stress aggregator backed by persisted [StressSessionEntity] history.
 * Reuses [HistoryStatusMapper] so classification semantics match Home and History screens.
 */
object StressTrendAggregator {
    private const val PERCENT_SCALE = 100f
    private const val TREND_DELTA_THRESHOLD_PCT = 10f

    fun summarize(
        sessions: List<StressSessionEntity>,
        period: WidgetPeriod,
        nowMillis: Long,
        dayBoundaryProvider: LocalDayBoundaryProvider = LocalDayBoundaryProvider(ZoneId.systemDefault())
    ): WidgetStressSummary {
        val currentDay = dayBoundaryProvider.dayFor(nowMillis)
        val windowStartDay = currentDay.minusDays((period.days - 1).toLong())
        val windowStartMillis = dayBoundaryProvider.rangeFor(windowStartDay).startInclusiveMillis
        val windowEndMillis = dayBoundaryProvider.rangeFor(currentDay).endExclusiveMillis

        val latestSession = sessions
            .filter { it.endedAtMillis <= windowEndMillis }
            .maxByOrNull { it.endedAtMillis }
        val latestStatus = latestSession?.let(::classify)
        val latestProbabilityPct = latestSession
            ?.takeIf { classify(it) != HistoryResultStatus.INVALID }
            ?.stressProbability
            ?.takeIf { it.isFinite() && it in 0f..1f }
            ?.let { (it * PERCENT_SCALE).roundToInt() }

        val windowSessions = sessions.filter {
            it.endedAtMillis in windowStartMillis until windowEndMillis
        }

        val classified = windowSessions.map { it to classify(it) }
        val stressCount = classified.count { it.second == HistoryResultStatus.STRESS }
        val normalCount = classified.count { it.second == HistoryResultStatus.NORMAL }
        val validCount = stressCount + normalCount
        val invalidCount = classified.count { it.second == HistoryResultStatus.INVALID }

        val stressRatePct = if (validCount > 0) {
            ((stressCount.toFloat() / validCount.toFloat()) * PERCENT_SCALE).roundToInt()
        } else {
            null
        }

        val validProbabilities = classified
            .filter { it.second != HistoryResultStatus.INVALID }
            .mapNotNull { (entity, _) ->
                entity.stressProbability?.takeIf { it.isFinite() && it in 0f..1f }
            }
        val avgProbabilityPct = if (validProbabilities.isNotEmpty()) {
            (validProbabilities.average() * PERCENT_SCALE).toFloat().roundToInt()
        } else {
            null
        }

        val splitOffsetDays = (period.days / 2).toLong().coerceAtLeast(1L)
        val splitBoundaryMillis = dayBoundaryProvider
            .rangeFor(currentDay.minusDays(splitOffsetDays - 1L))
            .startInclusiveMillis
        val trend = computeTrend(classified, splitBoundaryMillis)

        return WidgetStressSummary(
            period = period,
            totalSessions = windowSessions.size,
            validSessions = validCount,
            stressSessions = stressCount,
            normalSessions = normalCount,
            invalidSessions = invalidCount,
            stressRatePct = stressRatePct,
            averageStressProbabilityPct = avgProbabilityPct,
            latestStatus = latestStatus,
            latestTimestampMillis = latestSession?.endedAtMillis,
            latestProbabilityPct = latestProbabilityPct,
            trendDirection = trend
        )
    }

    private fun computeTrend(
        classified: List<Pair<StressSessionEntity, HistoryResultStatus>>,
        splitBoundaryMillis: Long
    ): StressTrendDirection {
        val valid = classified.filter { it.second != HistoryResultStatus.INVALID }
        val earlier = valid.filter { it.first.endedAtMillis < splitBoundaryMillis }
        val recent = valid.filter { it.first.endedAtMillis >= splitBoundaryMillis }
        if (earlier.isEmpty() || recent.isEmpty()) {
            return StressTrendDirection.INSUFFICIENT_DATA
        }
        val earlierRate = earlier.count { it.second == HistoryResultStatus.STRESS }.toFloat() / earlier.size * PERCENT_SCALE
        val recentRate = recent.count { it.second == HistoryResultStatus.STRESS }.toFloat() / recent.size * PERCENT_SCALE
        val delta = recentRate - earlierRate
        return when {
            delta <= -TREND_DELTA_THRESHOLD_PCT -> StressTrendDirection.IMPROVING
            delta >= TREND_DELTA_THRESHOLD_PCT -> StressTrendDirection.ELEVATED
            else -> StressTrendDirection.STABLE
        }
    }

    private fun classify(entity: StressSessionEntity): HistoryResultStatus = HistoryStatusMapper.map(
        finalLabel = entity.finalLabel,
        errorReason = entity.errorReason,
        reportStatus = null,
        transportIncomplete = entity.transportIncomplete
    )
}
