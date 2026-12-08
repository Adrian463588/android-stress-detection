package com.stressdetector.mobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.stressdetector.mobile.MainActivity
import com.stressdetector.mobile.R
import com.stressdetector.mobile.di.AppLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Daily-driver home screen widget displaying latest PPG stress status, toggleable
 * 7-day / 30-day stress summaries, and Galaxy Watch skin temperature.
 */
class StressStatusWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshCoordinator.ensurePeriodicSync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshCoordinator.cancelPeriodicSyncIfNoWidgets(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        AppLocator.widgetPreferencesStore(context).removeWidgets(appWidgetIds)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        providerScope.launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
                WidgetRefreshCoordinator.ensurePeriodicSync(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        super.onReceive(context, intent)
        val action = intent?.action ?: return
        if (action != ACTION_TOGGLE_PERIOD && action != ACTION_REFRESH_NOW) return

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        providerScope.launch {
            try {
                when (action) {
                    ACTION_TOGGLE_PERIOD -> {
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            AppLocator.widgetPreferencesStore(appContext).togglePeriod(appWidgetId)
                        }
                        val manager = AppWidgetManager.getInstance(appContext)
                        val targetIds = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            intArrayOf(appWidgetId)
                        } else {
                            manager.getAppWidgetIds(
                                android.content.ComponentName(appContext, StressStatusWidgetProvider::class.java)
                            )
                        }
                        updateWidgets(appContext, manager, targetIds)
                    }
                    ACTION_REFRESH_NOW -> {
                        WidgetRefreshCoordinator.enqueueManualSync(appContext)
                        WidgetRefreshCoordinator.updateAllWidgetsNow(appContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_PERIOD = "com.stressdetector.mobile.widget.ACTION_TOGGLE_PERIOD"
        const val ACTION_REFRESH_NOW = "com.stressdetector.mobile.widget.ACTION_REFRESH_NOW"

        private const val REQ_CODE_BASE = 31_000
        private const val REQ_OFFSET_TOGGLE = 1
        private const val REQ_OFFSET_REFRESH = 2
        private const val REQ_OFFSET_HISTORY = 3
        private const val REQ_STRIDE = 10
        private const val WIDGET_ID_MODULUS = 1000

        private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        suspend fun updateWidgets(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
            if (appWidgetIds.isEmpty()) return
            val loader = AppLocator.widgetSnapshotLoader(context)
            appWidgetIds.forEach { widgetId ->
                val model = loader.loadStressStatusModel(widgetId)
                val views = buildRemoteViews(context, widgetId, model)
                manager.updateAppWidget(widgetId, views)
            }
        }

        internal fun buildRemoteViews(context: Context, appWidgetId: Int, model: StressStatusWidgetUiModel): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_stress_status)
            views.setTextViewText(R.id.widget_stress_sync_label, model.footerSyncLabel)
            views.setTextViewText(R.id.widget_period_toggle_text, model.periodToggleLabel)
            views.setTextViewText(R.id.widget_latest_status_badge, model.currentStatusLabel)
            views.setTextViewText(R.id.widget_latest_status_detail, model.currentStatusDetail)
            views.setTextViewText(R.id.widget_period_headline, model.periodSummaryHeadline)
            views.setTextViewText(R.id.widget_period_breakdown, model.periodBreakdownLine)
            views.setTextViewText(R.id.widget_temp_value, model.formattedTemperature)
            views.setTextViewText(R.id.widget_temp_status, model.temperatureStatusLabel)
            views.setTextViewText(R.id.widget_trend_badge, model.trendLabel)

            val (badgeBg, badgeFg) = when (model.latestBadgeKind) {
                LatestStressBadgeKind.NORMAL ->
                    R.drawable.widget_status_badge_normal to R.color.widget_status_normal_fg
                LatestStressBadgeKind.STRESS ->
                    R.drawable.widget_status_badge_stress to R.color.widget_status_stress_fg
                LatestStressBadgeKind.NEUTRAL ->
                    R.drawable.widget_status_badge_neutral to R.color.widget_status_neutral_fg
            }
            views.setInt(R.id.widget_latest_status_badge, "setBackgroundResource", badgeBg)
            views.setTextColor(R.id.widget_latest_status_badge, ContextCompat.getColor(context, badgeFg))
            bindClickIntents(context, appWidgetId, views)
            return views
        }

        private fun bindClickIntents(context: Context, appWidgetId: Int, views: RemoteViews) {
            val baseCode = REQ_CODE_BASE + (appWidgetId.coerceAtLeast(0) % WIDGET_ID_MODULUS) * REQ_STRIDE

            val toggleIntent = Intent(context, StressStatusWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_PERIOD
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            views.setOnClickPendingIntent(
                R.id.widget_period_toggle_btn,
                PendingIntent.getBroadcast(
                    context,
                    baseCode + REQ_OFFSET_TOGGLE,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val refreshIntent = Intent(context, StressStatusWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_NOW
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            views.setOnClickPendingIntent(
                R.id.widget_stress_refresh_btn,
                PendingIntent.getBroadcast(
                    context,
                    baseCode + REQ_OFFSET_REFRESH,
                    refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            val historyIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_STRESS_HISTORY
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val historyPending = PendingIntent.getActivity(
                context,
                baseCode + REQ_OFFSET_HISTORY,
                historyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_stress_header_tap, historyPending)
            views.setOnClickPendingIntent(R.id.widget_stress_summary_card, historyPending)
            views.setOnClickPendingIntent(R.id.widget_temp_card, historyPending)
        }
    }
}
