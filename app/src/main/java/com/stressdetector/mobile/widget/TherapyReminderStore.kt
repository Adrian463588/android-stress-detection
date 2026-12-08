package com.stressdetector.mobile.widget

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

/**
 * Local-only persistence for scheduled REBT/CBT therapy reminders displayed by the
 * home screen counselor widget and reconciled across reboots.
 */
class TherapyReminderStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val gson = Gson()
    private val lock = Any()

    fun readState(): TherapyReminderState = synchronized(lock) {
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return TherapyReminderState()
        return runCatching { gson.fromJson(raw, TherapyReminderState::class.java) }
            .getOrNull()
            ?: TherapyReminderState()
    }

    fun ensureDefaultScheduled(nowMillis: Long = System.currentTimeMillis()): TherapyReminderState = synchronized(lock) {
        val current = readState()
        if (current.activeReminder != null) return current
        val initial = TherapyReminderPolicy.createInitialReminder(nowMillis)
        val updated = current.copy(activeReminder = initial)
        writeStateLocked(updated)
        updated
    }

    fun markCompletedAndScheduleNext(nowMillis: Long = System.currentTimeMillis()): TherapyReminderState = synchronized(lock) {
        val current = readState()
        val baseReminder = current.activeReminder ?: TherapyReminderPolicy.createInitialReminder(nowMillis)
        val nextReminder = TherapyReminderPolicy.completeAndScheduleNext(baseReminder, nowMillis)
        val updated = TherapyReminderState(
            activeReminder = nextReminder,
            completedCount = current.completedCount + 1,
            lastCompletedAtMillis = nowMillis
        )
        writeStateLocked(updated)
        updated
    }

    fun cycleNextExercise(nowMillis: Long = System.currentTimeMillis()): TherapyReminderState = synchronized(lock) {
        val current = readState()
        val baseReminder = current.activeReminder ?: TherapyReminderPolicy.createInitialReminder(nowMillis)
        val nextReminder = TherapyReminderPolicy.completeAndScheduleNext(baseReminder, nowMillis)
        val updated = current.copy(activeReminder = nextReminder)
        writeStateLocked(updated)
        updated
    }

    fun clear() = synchronized(lock) {
        prefs.edit().remove(KEY_STATE_JSON).apply()
    }

    private fun writeStateLocked(state: TherapyReminderState) {
        prefs.edit().putString(KEY_STATE_JSON, gson.toJson(state)).apply()
    }

    private companion object {
        const val PREFS_NAME = "therapy_widget_reminders_prefs"
        const val KEY_STATE_JSON = "therapy_reminder_state_json"
    }
}
