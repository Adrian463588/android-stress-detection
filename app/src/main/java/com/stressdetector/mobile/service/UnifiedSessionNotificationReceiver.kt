package com.stressdetector.mobile.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.stressdetector.mobile.di.AppLocator
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Explicit non-exported receiver for Verbatim+ notification actions.
 *
 * Android 12+ can block `PendingIntent.getService` from background or stale
 * notifications. Routing the notification Stop action through an explicit
 * broadcast guarantees immediate dismissal of orphaned notifications and
 * idempotent session-scoped teardown of active capture resources.
 */
class UnifiedSessionNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != UnifiedSessionService.ACTION_NOTIFICATION_STOP) return
        val appContext = context.applicationContext
        val requestedSessionId = intent.getStringExtra(UnifiedSessionService.EXTRA_SESSION_ID)
        val engine = AppLocator.unifiedSessionEngine(appContext)
        val decision = UnifiedSessionStopPolicy.decide(
            isServiceStarted = engine.isSessionActive.value,
            isEngineSessionActive = engine.isSessionActive.value,
            activeSessionId = engine.activeSessionId(),
            requestedSessionId = requestedSessionId
        )

        if (decision == UnifiedSessionStopDecision.IGNORE_STALE_FOR_DIFFERENT_ACTIVE_SESSION) {
            return
        }

        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        if (decision == UnifiedSessionStopDecision.CLEAR_ORPHANED_NOTIFICATION_ONLY) {
            notificationManager?.cancel(UnifiedSessionService.NOTIFICATION_ID)
            runCatching { appContext.stopService(Intent(appContext, UnifiedSessionService::class.java)) }
            val pendingResult = goAsync()
            receiverScope.launch {
                try {
                    runCatching {
                        AppLocator.unifiedSessionRepository(appContext).recoverInterruptedSessions()
                    }
                } finally {
                    notificationManager?.cancel(UnifiedSessionService.NOTIFICATION_ID)
                    pendingResult.finish()
                }
            }
            return
        }

        notificationManager?.notify(
            UnifiedSessionService.NOTIFICATION_ID,
            NotificationCompat.Builder(appContext, UnifiedSessionService.CHANNEL_ID)
                .setContentTitle("Verbatim+")
                .setContentText("Menghentikan & menyimpan sesi…")
                .setSmallIcon(com.stressdetector.mobile.R.drawable.ic_verbatim_notification)
                .setOngoing(false)
                .build()
        )

        val stopServiceIntent = Intent(appContext, UnifiedSessionService::class.java).apply {
            action = UnifiedSessionService.ACTION_STOP_SESSION
            putExtra(UnifiedSessionService.EXTRA_COMMAND_ID, UUID.randomUUID().toString())
            if (!requestedSessionId.isNullOrBlank()) {
                putExtra(UnifiedSessionService.EXTRA_SESSION_ID, requestedSessionId)
            }
        }
        val routedToService = runCatching {
            appContext.startService(stopServiceIntent) != null
        }.getOrDefault(false)

        if (!routedToService) {
            val pendingResult = goAsync()
            receiverScope.launch {
                try {
                    runCatching { engine.stopSession() }
                } finally {
                    runCatching { appContext.stopService(Intent(appContext, UnifiedSessionService::class.java)) }
                    notificationManager?.cancel(UnifiedSessionService.NOTIFICATION_ID)
                    pendingResult.finish()
                }
            }
        }
    }

    private companion object {
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
