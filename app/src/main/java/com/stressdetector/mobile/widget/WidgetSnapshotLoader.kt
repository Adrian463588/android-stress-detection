package com.stressdetector.mobile.widget

import android.content.Context
import com.stressdetector.mobile.di.AppLocator
import kotlinx.coroutines.flow.first

/**
 * Loads persisted stress sessions, Galaxy Watch skin temperature readings, and
 * REBT/CBT reminder state to render home screen widgets without hardcoded data.
 */
class WidgetSnapshotLoader(context: Context) {
    private val appContext = context.applicationContext

    suspend fun loadStressStatusModel(appWidgetId: Int, nowMillis: Long = System.currentTimeMillis()): StressStatusWidgetUiModel {
        val prefs = AppLocator.widgetPreferencesStore(appContext)
        val period = prefs.getPeriod(appWidgetId)
        val db = AppLocator.database(appContext)
        val sessions = db.stressSessionDao().latest(MAX_SESSIONS_WINDOW).first()
        val stressSummary = StressTrendAggregator.summarize(
            sessions = sessions,
            period = period,
            nowMillis = nowMillis
        )
        val latestDbTemp = db.skinTemperatureDao().getLatestValidOnce()
        val bestTemp = WidgetTemperatureFormatter.selectBestReading(
            dbSample = latestDbTemp,
            liveCached = prefs.readLiveTemperature()
        )
        val watchStatus = AppLocator.wearConnectionRepository.state.value.status
        val tempSummary = WidgetTemperatureFormatter.format(
            reading = bestTemp,
            watchStatus = watchStatus,
            nowMillis = nowMillis
        )
        return WidgetUiMapper.mapStressStatusWidget(
            stressSummary = stressSummary,
            temperatureSummary = tempSummary,
            nowMillis = nowMillis
        )
    }

    suspend fun loadCounselorCompanionModel(nowMillis: Long = System.currentTimeMillis()): CounselorCompanionWidgetUiModel {
        val therapyStore = AppLocator.therapyReminderStore(appContext)
        val therapyState = therapyStore.ensureDefaultScheduled(nowMillis)
        val reminderRepo = AppLocator.aiReminderRepository(appContext)
        val pendingInApp = reminderRepo.getPending().firstOrNull()
        val followUpNote = pendingInApp?.let {
            runCatching { reminderRepo.readPayload(it.reminderId)?.message }.getOrNull()
        }
        val displayReminder = TherapyReminderPolicy.selectDisplayReminder(
            therapyState = therapyState,
            inAppReminder = pendingInApp,
            inAppFollowUpNote = followUpNote,
            nowMillis = nowMillis
        )
        return WidgetUiMapper.mapCounselorCompanionWidget(displayReminder)
    }

    private companion object {
        const val MAX_SESSIONS_WINDOW = 250
    }
}
