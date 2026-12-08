package com.stressdetector.mobile.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.stressdetector.mobile.di.AppLocator
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val WIDGET_PERIODIC_SYNC_WORK = "stress_detector_widget_periodic_sync"
private const val WIDGET_MANUAL_SYNC_WORK = "stress_detector_widget_manual_sync"
private const val PERIODIC_INTERVAL_MINUTES = 30L
private const val WATCH_PING_TIMEOUT_MS = 2_500L

/**
 * Coordinates battery-efficient periodic sync and immediate home screen widget updates
 * across both [StressStatusWidgetProvider] and [CounselorCompanionWidgetProvider].
 */
object WidgetRefreshCoordinator {
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val stressIds = manager.getAppWidgetIds(ComponentName(appContext, StressStatusWidgetProvider::class.java))
        val counselorIds = manager.getAppWidgetIds(ComponentName(appContext, CounselorCompanionWidgetProvider::class.java))
        return stressIds.isNotEmpty() || counselorIds.isNotEmpty()
    }

    fun requestRefresh(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        refreshScope.launch {
            updateAllWidgetsNow(appContext)
        }
    }

    fun enqueueManualSync(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        val request = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setInputData(workDataOf(WidgetSyncWorker.KEY_PING_WATCH to true))
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            WIDGET_MANUAL_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun ensurePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        val request = PeriodicWorkRequestBuilder<WidgetSyncWorker>(PERIODIC_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setInputData(workDataOf(WidgetSyncWorker.KEY_PING_WATCH to false))
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            WIDGET_PERIODIC_SYNC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodicSyncIfNoWidgets(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            WorkManager.getInstance(appContext).cancelUniqueWork(WIDGET_PERIODIC_SYNC_WORK)
        }
    }

    suspend fun updateAllWidgetsNow(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val stressIds = manager.getAppWidgetIds(ComponentName(appContext, StressStatusWidgetProvider::class.java))
        if (stressIds.isNotEmpty()) {
            StressStatusWidgetProvider.updateWidgets(appContext, manager, stressIds)
        }
        val counselorIds = manager.getAppWidgetIds(ComponentName(appContext, CounselorCompanionWidgetProvider::class.java))
        if (counselorIds.isNotEmpty()) {
            CounselorCompanionWidgetProvider.updateWidgets(appContext, manager, counselorIds)
        }
    }
}

class WidgetSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!WidgetRefreshCoordinator.hasAnyActiveWidgets(applicationContext)) {
            return Result.success()
        }
        val pingWatch = inputData.getBoolean(KEY_PING_WATCH, false)
        if (pingWatch) {
            runCatching {
                withTimeoutOrNull(WATCH_PING_TIMEOUT_MS) {
                    AppLocator.wearConnectionRepository.refreshAndPing(applicationContext)
                }
            }
        }
        AppLocator.therapyReminderScheduler(applicationContext).reconcile()
        WidgetRefreshCoordinator.updateAllWidgetsNow(applicationContext)
        return Result.success()
    }

    companion object {
        const val KEY_PING_WATCH = "ping_watch"
    }
}
