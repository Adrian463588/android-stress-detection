package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.WatchConnectionStatus
import com.stressdetector.mobile.data.db.SkinTemperatureSampleEntity
import java.util.Locale

enum class WidgetTemperatureStatus {
    LIVE_RECENT,
    RECENT_SYNCED,
    STALE,
    DISCONNECTED_NO_DATA
}

data class WidgetTemperatureReading(val temperatureC: Float, val timestampMillis: Long, val sourceLabel: String)

data class WidgetTemperatureSummary(
    val status: WidgetTemperatureStatus,
    val formattedTemperature: String,
    val statusLabel: String,
    val ageLabel: String?
)

/**
 * Parses, validates, and formats Galaxy Watch skin temperature readings with
 * graceful stale and disconnected fallbacks.
 */
object WidgetTemperatureFormatter {
    const val MIN_PLAUSIBLE_TEMP_C = 20.0f
    const val MAX_PLAUSIBLE_TEMP_C = 45.0f
    const val STALE_THRESHOLD_MS = 6L * 3_600_000L
    private const val ONE_MINUTE_MS = 60_000L
    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L

    fun selectBestReading(dbSample: SkinTemperatureSampleEntity?, liveCached: WidgetTemperatureReading?): WidgetTemperatureReading? {
        val dbReading = dbSample
            ?.takeIf { it.isValid }
            ?.skinTemperatureC
            ?.takeIf(::isPlausibleTemperature)
            ?.let { tempC ->
                WidgetTemperatureReading(
                    temperatureC = tempC,
                    timestampMillis = dbSample.receivedTimestampMs.takeIf { it > 0L } ?: dbSample.sensorTimestampMs,
                    sourceLabel = dbSample.source
                )
            }
        val validLive = liveCached?.takeIf {
            isPlausibleTemperature(it.temperatureC) && it.timestampMillis > 0L
        }
        return when {
            dbReading == null -> validLive
            validLive == null -> dbReading
            validLive.timestampMillis >= dbReading.timestampMillis -> validLive
            else -> dbReading
        }
    }

    fun format(reading: WidgetTemperatureReading?, watchStatus: WatchConnectionStatus, nowMillis: Long): WidgetTemperatureSummary {
        val watchConnected = watchStatus == WatchConnectionStatus.APP_REACHABLE ||
            watchStatus == WatchConnectionStatus.RECORDING
        if (reading == null || !isPlausibleTemperature(reading.temperatureC) || reading.timestampMillis <= 0L) {
            return WidgetTemperatureSummary(
                status = WidgetTemperatureStatus.DISCONNECTED_NO_DATA,
                formattedTemperature = "--.- °C",
                statusLabel = if (watchConnected) "Menunggu pembacaan suhu" else "Watch tidak terhubung",
                ageLabel = null
            )
        }

        val formattedTemp = String.format(Locale.US, "%.1f °C", reading.temperatureC)
        val ageMillis = (nowMillis - reading.timestampMillis).coerceAtLeast(0L)
        val ageLabel = formatRelativeAge(reading.timestampMillis, nowMillis)
        return when {
            ageMillis >= STALE_THRESHOLD_MS -> WidgetTemperatureSummary(
                status = WidgetTemperatureStatus.STALE,
                formattedTemperature = formattedTemp,
                statusLabel = "Data lama · $ageLabel",
                ageLabel = ageLabel
            )
            watchConnected -> WidgetTemperatureSummary(
                status = WidgetTemperatureStatus.LIVE_RECENT,
                formattedTemperature = formattedTemp,
                statusLabel = "Watch terhubung · $ageLabel",
                ageLabel = ageLabel
            )
            else -> WidgetTemperatureSummary(
                status = WidgetTemperatureStatus.RECENT_SYNCED,
                formattedTemperature = formattedTemp,
                statusLabel = "Tersinkron · $ageLabel",
                ageLabel = ageLabel
            )
        }
    }

    fun formatRelativeAge(timestampMillis: Long, nowMillis: Long): String {
        val ageMillis = (nowMillis - timestampMillis).coerceAtLeast(0L)
        return when {
            ageMillis < ONE_MINUTE_MS -> "Baru saja"
            ageMillis < ONE_HOUR_MS -> "${ageMillis / ONE_MINUTE_MS}m lalu"
            ageMillis < ONE_DAY_MS -> "${ageMillis / ONE_HOUR_MS}j lalu"
            else -> "${ageMillis / ONE_DAY_MS}h lalu"
        }
    }

    fun isPlausibleTemperature(tempC: Float?): Boolean =
        tempC != null && tempC.isFinite() && tempC in MIN_PLAUSIBLE_TEMP_C..MAX_PLAUSIBLE_TEMP_C
}
