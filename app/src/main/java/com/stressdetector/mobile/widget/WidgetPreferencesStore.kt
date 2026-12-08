package com.stressdetector.mobile.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores per-widget display preferences (Weekly/Monthly period) and the latest
 * validated Watch skin temperature reading received asynchronously.
 */
class WidgetPreferencesStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getPeriod(appWidgetId: Int): WidgetPeriod = WidgetPeriod.fromStored(prefs.getString("$KEY_PERIOD_PREFIX$appWidgetId", null))

    fun setPeriod(appWidgetId: Int, period: WidgetPeriod) {
        prefs.edit().putString("$KEY_PERIOD_PREFIX$appWidgetId", period.name).apply()
    }

    fun togglePeriod(appWidgetId: Int): WidgetPeriod {
        val next = getPeriod(appWidgetId).next()
        setPeriod(appWidgetId, next)
        return next
    }

    fun removeWidgets(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = prefs.edit()
        appWidgetIds.forEach { editor.remove("$KEY_PERIOD_PREFIX$it") }
        editor.apply()
    }

    fun saveLiveTemperature(temperatureC: Float, timestampMillis: Long, sourceLabel: String) {
        if (!WidgetTemperatureFormatter.isPlausibleTemperature(temperatureC) || timestampMillis <= 0L) return
        prefs.edit()
            .putFloat(KEY_LIVE_TEMP_C, temperatureC)
            .putLong(KEY_LIVE_TEMP_TS_MS, timestampMillis)
            .putString(KEY_LIVE_TEMP_SOURCE, sourceLabel.ifBlank { "WATCH_SDK_SKIN_TEMP" })
            .apply()
    }

    fun readLiveTemperature(): WidgetTemperatureReading? {
        val hasValues = prefs.contains(KEY_LIVE_TEMP_C) && prefs.contains(KEY_LIVE_TEMP_TS_MS)
        val tempC = if (hasValues) prefs.getFloat(KEY_LIVE_TEMP_C, Float.NaN) else Float.NaN
        val ts = if (hasValues) prefs.getLong(KEY_LIVE_TEMP_TS_MS, 0L) else 0L
        return if (hasValues && WidgetTemperatureFormatter.isPlausibleTemperature(tempC) && ts > 0L) {
            val source = prefs.getString(KEY_LIVE_TEMP_SOURCE, "WATCH_SDK_SKIN_TEMP").orEmpty()
            WidgetTemperatureReading(temperatureC = tempC, timestampMillis = ts, sourceLabel = source)
        } else {
            null
        }
    }

    private companion object {
        const val PREFS_NAME = "stress_widget_prefs"
        const val KEY_PERIOD_PREFIX = "widget_period_"
        const val KEY_LIVE_TEMP_C = "live_skin_temp_c"
        const val KEY_LIVE_TEMP_TS_MS = "live_skin_temp_ts_ms"
        const val KEY_LIVE_TEMP_SOURCE = "live_skin_temp_source"
    }
}
