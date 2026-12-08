package com.stressdetector.mobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.stressdetector.mobile.MainActivity
import com.stressdetector.mobile.R
import com.stressdetector.mobile.di.AppLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Companion home screen widget providing quick AI psychological check-in prompts and
 * scheduled REBT/CBT exercise reminders.
 */
class CounselorCompanionWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val appContext = context.applicationContext
        AppLocator.therapyReminderScheduler(appContext).reconcile()
        WidgetRefreshCoordinator.ensurePeriodicSync(appContext)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshCoordinator.cancelPeriodicSyncIfNoWidgets(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        providerScope.launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
                AppLocator.therapyReminderScheduler(context.applicationContext).reconcile()
                WidgetRefreshCoordinator.ensurePeriodicSync(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        super.onReceive(context, intent)
        val action = intent?.action ?: return
        if (action != ACTION_COMPLETE_THERAPY_REMINDER && action != ACTION_CYCLE_THERAPY_EXERCISE) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        providerScope.launch {
            try {
                val nowMillis = System.currentTimeMillis()
                val store = AppLocator.therapyReminderStore(appContext)
                val updated = when (action) {
                    ACTION_COMPLETE_THERAPY_REMINDER -> store.markCompletedAndScheduleNext(nowMillis)
                    else -> store.cycleNextExercise(nowMillis)
                }
                updated.activeReminder?.let {
                    AppLocator.therapyReminderScheduler(appContext).schedule(it, nowMillis)
                }
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, CounselorCompanionWidgetProvider::class.java)
                )
                updateWidgets(appContext, manager, ids)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE_THERAPY_REMINDER =
            "com.stressdetector.mobile.widget.ACTION_COMPLETE_THERAPY_REMINDER"
        const val ACTION_CYCLE_THERAPY_EXERCISE =
            "com.stressdetector.mobile.widget.ACTION_CYCLE_THERAPY_EXERCISE"

        private const val REQ_CODE_BASE = 41_000
        private const val REQ_HEADER_CHAT = 1
        private const val REQ_PROMPT_1 = 2
        private const val REQ_PROMPT_2 = 3
        private const val REQ_PROMPT_3 = 4
        private const val REQ_THERAPY_PROMPT = 5
        private const val REQ_COMPLETE_ACTION = 6
        private const val REQ_STRIDE = 10
        private const val WIDGET_ID_MODULUS = 1000

        private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        suspend fun updateWidgets(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
            if (appWidgetIds.isEmpty()) return
            val model = AppLocator.widgetSnapshotLoader(context).loadCounselorCompanionModel()
            appWidgetIds.forEach { widgetId ->
                val views = buildRemoteViews(context, widgetId, model)
                manager.updateAppWidget(widgetId, views)
            }
        }

        internal fun buildRemoteViews(context: Context, appWidgetId: Int, model: CounselorCompanionWidgetUiModel): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_counselor_companion)
            views.setTextViewText(R.id.widget_counselor_subtitle, model.headerSubtitle)
            views.setTextViewText(R.id.widget_therapy_completed_badge, model.completedBadgeLabel)
            views.setTextViewText(R.id.widget_therapy_modality_badge, model.therapyModalityLabel)
            views.setTextViewText(R.id.widget_therapy_schedule_text, model.therapyScheduleLabel)
            views.setTextViewText(R.id.widget_therapy_title, model.therapyTitle)
            views.setTextViewText(R.id.widget_therapy_complete_text, model.actionButtonLabel)

            val baseCode = REQ_CODE_BASE + (appWidgetId.coerceAtLeast(0) % WIDGET_ID_MODULUS) * REQ_STRIDE

            views.setOnClickPendingIntent(
                R.id.widget_counselor_header_tap,
                createChatPendingIntent(context, baseCode + REQ_HEADER_CHAT, promptText = null)
            )

            val chipViews = listOf(
                Triple(R.id.widget_quick_prompt_1, R.id.widget_quick_prompt_1_text, REQ_PROMPT_1),
                Triple(R.id.widget_quick_prompt_2, R.id.widget_quick_prompt_2_text, REQ_PROMPT_2),
                Triple(R.id.widget_quick_prompt_3, R.id.widget_quick_prompt_3_text, REQ_PROMPT_3)
            )
            chipViews.forEachIndexed { idx, (containerId, textId, offset) ->
                val prompt = model.quickPrompts.getOrNull(idx) ?: return@forEachIndexed
                views.setTextViewText(textId, prompt.chipLabel)
                views.setOnClickPendingIntent(
                    containerId,
                    createChatPendingIntent(context, baseCode + offset, prompt.promptText)
                )
            }

            views.setOnClickPendingIntent(
                R.id.widget_therapy_start_tap,
                createChatPendingIntent(context, baseCode + REQ_THERAPY_PROMPT, model.therapyPromptText)
            )

            if (model.actionButtonLabel == "Buka AI+") {
                views.setOnClickPendingIntent(
                    R.id.widget_therapy_complete_btn,
                    createChatPendingIntent(context, baseCode + REQ_COMPLETE_ACTION, model.therapyPromptText)
                )
            } else {
                val completeIntent = Intent(context, CounselorCompanionWidgetProvider::class.java).apply {
                    action = ACTION_COMPLETE_THERAPY_REMINDER
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                views.setOnClickPendingIntent(
                    R.id.widget_therapy_complete_btn,
                    PendingIntent.getBroadcast(
                        context,
                        baseCode + REQ_COMPLETE_ACTION,
                        completeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }

            return views
        }

        private fun createChatPendingIntent(context: Context, requestCode: Int, promptText: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_AI_COUNSELOR_PROMPT
                promptText?.takeIf(String::isNotBlank)?.let {
                    putExtra(MainActivity.EXTRA_COUNSELOR_PROMPT, it)
                }
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
