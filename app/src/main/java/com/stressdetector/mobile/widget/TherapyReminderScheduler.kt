package com.stressdetector.mobile.widget

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stressdetector.mobile.MainActivity
import com.stressdetector.mobile.R
import com.stressdetector.mobile.di.AppLocator
import java.util.concurrent.TimeUnit

const val THERAPY_REMINDER_CHANNEL_ID = "therapy_reminder_channel"
private const val THERAPY_REMINDER_WORK_NAME = "therapy_session_reminder_delivery"
private const val THERAPY_NOTIFICATION_ID = 2_401_001
private const val NO_DELAY_MILLIS = 0L

/**
 * Schedules REBT/CBT companion reminders via WorkManager and reconciles them across
 * boot, clock, and timezone changes.
 */
class TherapyReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    fun schedule(reminder: TherapySessionReminder, nowMillis: Long = System.currentTimeMillis()) {
        if (reminder.status == TherapyReminderStatus.COMPLETED || reminder.status == TherapyReminderStatus.SKIPPED) {
            workManager.cancelUniqueWork(THERAPY_REMINDER_WORK_NAME)
            return
        }
        val delayMillis = (reminder.scheduledAtMillis - nowMillis).coerceAtLeast(NO_DELAY_MILLIS)
        val request = OneTimeWorkRequestBuilder<TherapyReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(THERAPY_REMINDER_WORK_NAME)
            .build()
        workManager.enqueueUniqueWork(
            THERAPY_REMINDER_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun reconcile(nowMillis: Long = System.currentTimeMillis()) {
        val state = AppLocator.therapyReminderStore(appContext).ensureDefaultScheduled(nowMillis)
        val active = state.activeReminder ?: return
        schedule(active, nowMillis)
    }
}

class TherapyReminderWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val nowMillis = System.currentTimeMillis()
        val store = AppLocator.therapyReminderStore(applicationContext)
        val active = store.ensureDefaultScheduled(nowMillis).activeReminder
        if (active != null) {
            val effective = TherapyReminderPolicy.resolveEffectiveStatus(active, nowMillis)
            if (effective != TherapyReminderStatus.DUE) {
                AppLocator.therapyReminderScheduler(applicationContext).schedule(active, nowMillis)
            } else if (canPostNotification()) {
                postReminderNotification(active)
            }
            WidgetRefreshCoordinator.requestRefresh(applicationContext)
        }
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun postReminderNotification(active: TherapySessionReminder) {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_AI_COUNSELOR_PROMPT
            putExtra(MainActivity.EXTRA_COUNSELOR_PROMPT, active.promptTemplate)
            putExtra(MainActivity.EXTRA_THERAPY_REMINDER_ID, active.id)
            setPackage(applicationContext.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            THERAPY_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = "${active.modality.badgeLabel}: ${active.title}"
        val publicVersion = NotificationCompat.Builder(applicationContext, THERAPY_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pengingat Latihan REBT/CBT")
            .setContentText("Ada sesi refleksi harian siap dimulai.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .build()
        val notification = NotificationCompat.Builder(applicationContext, THERAPY_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(active.subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(active.subtitle))
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(THERAPY_NOTIFICATION_ID, notification)
    }

    private fun canPostNotification(): Boolean {
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        val manager = NotificationManagerCompat.from(applicationContext)
        val systemManager = applicationContext.getSystemService(NotificationManager::class.java)
        val channelEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            systemManager?.getNotificationChannel(THERAPY_REMINDER_CHANNEL_ID)?.importance !=
            NotificationManager.IMPORTANCE_NONE
        return permissionGranted && manager.areNotificationsEnabled() && channelEnabled
    }
}
