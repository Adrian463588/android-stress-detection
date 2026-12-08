package com.stressdetector.mobile.widget

import com.stressdetector.mobile.domain.history.HistoryResultStatus

enum class LatestStressBadgeKind {
    NORMAL,
    STRESS,
    NEUTRAL
}

data class StressStatusWidgetUiModel(
    val period: WidgetPeriod,
    val periodToggleLabel: String,
    val currentStatusLabel: String,
    val currentStatusDetail: String,
    val latestBadgeKind: LatestStressBadgeKind,
    val periodSummaryHeadline: String,
    val periodBreakdownLine: String,
    val trendLabel: String,
    val formattedTemperature: String,
    val temperatureStatusLabel: String,
    val footerSyncLabel: String
)

data class CounselorCompanionWidgetUiModel(
    val headerSubtitle: String,
    val quickPrompts: List<QuickCounselorPrompt>,
    val therapyModalityLabel: String,
    val therapyTitle: String,
    val therapyScheduleLabel: String,
    val therapyPromptText: String,
    val isTherapyDue: Boolean,
    val actionButtonLabel: String,
    val completedBadgeLabel: String
)

/**
 * Pure mapper converting aggregated stress, skin temperature, and therapy reminder
 * domain states into immutable display models for Android RemoteViews widgets.
 */
object WidgetUiMapper {
    fun mapStressStatusWidget(
        stressSummary: WidgetStressSummary,
        temperatureSummary: WidgetTemperatureSummary,
        nowMillis: Long
    ): StressStatusWidgetUiModel {
        val (statusLabel, badgeKind) = resolveStatusBadge(stressSummary.latestStatus)
        val detail = formatLatestDetail(stressSummary, nowMillis)
        val (headline, breakdown) = formatPeriodText(stressSummary)
        val updatedTimeLabel = WidgetTemperatureFormatter.formatRelativeAge(nowMillis, nowMillis)
        return StressStatusWidgetUiModel(
            period = stressSummary.period,
            periodToggleLabel = stressSummary.period.toggleActionLabel,
            currentStatusLabel = statusLabel,
            currentStatusDetail = detail,
            latestBadgeKind = badgeKind,
            periodSummaryHeadline = headline,
            periodBreakdownLine = breakdown,
            trendLabel = formatTrendLabel(stressSummary.trendDirection),
            formattedTemperature = temperatureSummary.formattedTemperature,
            temperatureStatusLabel = temperatureSummary.statusLabel,
            footerSyncLabel = "Diperbarui $updatedTimeLabel"
        )
    }

    private fun resolveStatusBadge(status: HistoryResultStatus?): Pair<String, LatestStressBadgeKind> = when (status) {
        HistoryResultStatus.NORMAL -> "Normal" to LatestStressBadgeKind.NORMAL
        HistoryResultStatus.STRESS -> "Stres Terdeteksi" to LatestStressBadgeKind.STRESS
        HistoryResultStatus.INVALID -> "Sinyal Tidak Valid" to LatestStressBadgeKind.NEUTRAL
        null -> "Belum Ada Sesi" to LatestStressBadgeKind.NEUTRAL
    }

    private fun formatLatestDetail(summary: WidgetStressSummary, nowMillis: Long): String {
        val ts = summary.latestTimestampMillis ?: return "Rekam 5 mnt di app"
        val age = WidgetTemperatureFormatter.formatRelativeAge(ts, nowMillis)
        return summary.latestProbabilityPct?.let { "Prob $it% · $age" } ?: age
    }

    private fun formatPeriodText(summary: WidgetStressSummary): Pair<String, String> {
        if (summary.validSessions == 0) {
            return "0 sesi valid · ${summary.period.shortLabel}" to "Sesi valid muncul setelah sinkronisasi PPG"
        }
        val ratePart = summary.stressRatePct?.let { "$it% stres" } ?: "0% stres"
        val probPart = summary.averageStressProbabilityPct?.let { " · rerata $it%" }.orEmpty()
        val headline = "${summary.period.shortLabel}: $ratePart$probPart"
        val invalidSuffix = if (summary.invalidSessions > 0) " · ${summary.invalidSessions} tdk valid" else ""
        val breakdown = "${summary.stressSessions} stres · ${summary.normalSessions} normal$invalidSuffix"
        return headline to breakdown
    }

    private fun formatTrendLabel(direction: StressTrendDirection): String = when (direction) {
        StressTrendDirection.IMPROVING -> "Tren membaik"
        StressTrendDirection.ELEVATED -> "Tren meningkat"
        StressTrendDirection.STABLE -> "Tren stabil"
        StressTrendDirection.INSUFFICIENT_DATA -> "Data minimal"
    }

    fun mapCounselorCompanionWidget(reminder: DisplayTherapyReminder): CounselorCompanionWidgetUiModel {
        val isDue = reminder.status == TherapyReminderStatus.DUE
        val actionLabel = when {
            reminder.reminderId == null -> "Jadwalkan"
            reminder.isFromInAppFollowUp -> "Buka AI+"
            else -> "Selesai"
        }
        val completedBadge = if (reminder.completedCount > 0) {
            "${reminder.completedCount} selesai"
        } else {
            "Harian"
        }
        return CounselorCompanionWidgetUiModel(
            headerSubtitle = "Pendamping REBT/CBT lokal",
            quickPrompts = TherapyReminderTemplates.QUICK_PROMPTS,
            therapyModalityLabel = reminder.modality.badgeLabel,
            therapyTitle = reminder.title,
            therapyScheduleLabel = reminder.scheduleText,
            therapyPromptText = reminder.promptText,
            isTherapyDue = isDue,
            actionButtonLabel = actionLabel,
            completedBadgeLabel = completedBadge
        )
    }
}
