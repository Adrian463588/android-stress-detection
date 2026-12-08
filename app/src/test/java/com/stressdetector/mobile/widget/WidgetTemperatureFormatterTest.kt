package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.WatchConnectionStatus
import com.stressdetector.mobile.data.db.SkinTemperatureSampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetTemperatureFormatterTest {
    private val nowMillis = 1_765_000_000_000L

    private fun dbSample(tempC: Float?, tsMillis: Long, valid: Boolean = true) = SkinTemperatureSampleEntity(
        sampleId = "sample-1",
        sessionId = "session-1",
        generation = 1L,
        sequenceNumber = 1L,
        sensorTimestampMs = tsMillis,
        receivedTimestampMs = tsMillis,
        elapsedMillis = 10_000L,
        clockUncertaintyMs = 0L,
        skinTemperatureC = tempC,
        ambientTemperatureC = 26.0f,
        measurementStatus = 0,
        isValid = valid,
        wearerRole = "CLIENT",
        source = "WATCH_SDK_SKIN_TEMP",
        isPaused = false
    )

    @Test
    fun selectBestReadingRejectsOutOfRangeOrInvalidAndPicksNewest() {
        val invalidDb = dbSample(tempC = 10.0f, tsMillis = nowMillis, valid = true)
        val live = WidgetTemperatureReading(temperatureC = 35.4f, timestampMillis = nowMillis - 120_000L, sourceLabel = "LIVE")

        val chosen = WidgetTemperatureFormatter.selectBestReading(invalidDb, live)
        assertEquals(35.4f, chosen?.temperatureC)

        val newerDb = dbSample(tempC = 36.1f, tsMillis = nowMillis - 30_000L, valid = true)
        val chosenNewest = WidgetTemperatureFormatter.selectBestReading(newerDb, live)
        assertEquals(36.1f, chosenNewest?.temperatureC)

        assertNull(WidgetTemperatureFormatter.selectBestReading(dbSample(Float.NaN, nowMillis, true), null))
    }

    @Test
    fun formatHandlesLiveConnectedRecentSyncedStaleAndDisconnectedFallbacks() {
        val recentReading = WidgetTemperatureReading(35.24f, nowMillis - 120_000L, "WATCH_SDK_SKIN_TEMP")

        val live = WidgetTemperatureFormatter.format(recentReading, WatchConnectionStatus.RECORDING, nowMillis)
        assertEquals(WidgetTemperatureStatus.LIVE_RECENT, live.status)
        assertEquals("35.2 °C", live.formattedTemperature)
        assertEquals("Watch terhubung · 2m lalu", live.statusLabel)

        val synced = WidgetTemperatureFormatter.format(recentReading, WatchConnectionStatus.DISCONNECTED, nowMillis)
        assertEquals(WidgetTemperatureStatus.RECENT_SYNCED, synced.status)
        assertEquals("35.2 °C", synced.formattedTemperature)
        assertEquals("Tersinkron · 2m lalu", synced.statusLabel)

        val staleReading = WidgetTemperatureReading(34.8f, nowMillis - (7L * 3_600_000L), "WATCH_SDK_SKIN_TEMP")
        val stale = WidgetTemperatureFormatter.format(staleReading, WatchConnectionStatus.APP_REACHABLE, nowMillis)
        assertEquals(WidgetTemperatureStatus.STALE, stale.status)
        assertEquals("Data lama · 7j lalu", stale.statusLabel)

        val noDataDisconnected = WidgetTemperatureFormatter.format(null, WatchConnectionStatus.DISCONNECTED, nowMillis)
        assertEquals(WidgetTemperatureStatus.DISCONNECTED_NO_DATA, noDataDisconnected.status)
        assertEquals("--.- °C", noDataDisconnected.formattedTemperature)
        assertEquals("Watch tidak terhubung", noDataDisconnected.statusLabel)
    }
}
