package com.stressdetector.mobile.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.MainActivity
import com.stressdetector.mobile.R
import com.stressdetector.mobile.data.db.SkinTemperatureSampleEntity
import com.stressdetector.mobile.data.db.StressSessionEntity
import com.stressdetector.mobile.di.AppLocator
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenWidgetsInstrumentedTest {
    @Test
    fun bothWidgetProvidersRegisteredInAppWidgetManager() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = AppWidgetManager.getInstance(context)
        val registered = manager.installedProviders
            .filter { it.provider.packageName == context.packageName }
            .map { it.provider.className }
            .toSet()

        assertTrue(
            "Expected StressStatusWidgetProvider in $registered",
            registered.contains(StressStatusWidgetProvider::class.java.name)
        )
        assertTrue(
            "Expected CounselorCompanionWidgetProvider in $registered",
            registered.contains(CounselorCompanionWidgetProvider::class.java.name)
        )
    }

    @Test
    fun widgetsRenderRealDatabaseAndWearDataAndTogglePeriods() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val nowMillis = System.currentTimeMillis()
        val sessionId = "widget-test-${UUID.randomUUID()}"
        val db = AppLocator.database(context)
        db.stressSessionDao().insert(
            StressSessionEntity(
                sessionId = sessionId,
                startedAtMillis = nowMillis - 300_000L,
                endedAtMillis = nowMillis - 60_000L,
                durationMillis = 240_000L,
                primarySensor = "green",
                finalLabel = "Stress",
                confidence = 0.91f,
                qualityTier = "good",
                stressProbability = 0.82f,
                greenSampleCount = 7500,
                irSampleCount = 7500,
                errorReason = null,
                transportIncomplete = false,
                transportFailureReason = null
            )
        )
        db.skinTemperatureDao().insertAll(
            listOf(
                SkinTemperatureSampleEntity(
                    sampleId = "temp-${UUID.randomUUID()}",
                    sessionId = sessionId,
                    generation = 1L,
                    sequenceNumber = 1L,
                    sensorTimestampMs = nowMillis - 30_000L,
                    receivedTimestampMs = nowMillis - 30_000L,
                    elapsedMillis = 120_000L,
                    clockUncertaintyMs = 0L,
                    skinTemperatureC = 35.4f,
                    ambientTemperatureC = 25.5f,
                    measurementStatus = 0,
                    isValid = true,
                    wearerRole = "CLIENT",
                    source = "WATCH_SDK_SKIN_TEMP",
                    isPaused = false
                )
            )
        )

        val testWidgetId = 9001
        val prefs = AppLocator.widgetPreferencesStore(context)
        prefs.setPeriod(testWidgetId, WidgetPeriod.WEEKLY)
        val loader = AppLocator.widgetSnapshotLoader(context)

        val weeklyModel = loader.loadStressStatusModel(testWidgetId, nowMillis)
        val weeklyViews = StressStatusWidgetProvider.buildRemoteViews(context, testWidgetId, weeklyModel)
        val parent = FrameLayout(context)
        val inflatedWeekly = weeklyViews.apply(context, parent)

        assertEquals(
            "Mingguan",
            inflatedWeekly.findViewById<TextView>(R.id.widget_period_toggle_text).text.toString()
        )
        assertEquals(
            "35.4 °C",
            inflatedWeekly.findViewById<TextView>(R.id.widget_temp_value).text.toString()
        )
        assertTrue(
            inflatedWeekly.findViewById<TextView>(R.id.widget_period_headline).text.toString().contains("7 Hari")
        )

        prefs.togglePeriod(testWidgetId)
        val monthlyModel = loader.loadStressStatusModel(testWidgetId, nowMillis)
        val monthlyViews = StressStatusWidgetProvider.buildRemoteViews(context, testWidgetId, monthlyModel)
        val inflatedMonthly = monthlyViews.apply(context, parent)
        assertEquals(
            "Bulanan",
            inflatedMonthly.findViewById<TextView>(R.id.widget_period_toggle_text).text.toString()
        )
        assertTrue(
            inflatedMonthly.findViewById<TextView>(R.id.widget_period_headline).text.toString().contains("30 Hari")
        )
        prefs.removeWidgets(intArrayOf(testWidgetId))

        val therapyStore = AppLocator.therapyReminderStore(context)
        therapyStore.clear()
        therapyStore.ensureDefaultScheduled(nowMillis)
        val counselorBefore = loader.loadCounselorCompanionModel(nowMillis)
        val counselorViews = CounselorCompanionWidgetProvider.buildRemoteViews(context, testWidgetId, counselorBefore)
        val inflatedCounselor = counselorViews.apply(context, parent)
        val titleBefore = inflatedCounselor.findViewById<TextView>(R.id.widget_therapy_title).text.toString()
        assertEquals("Reframing ABCDE (REBT)", titleBefore)

        therapyStore.markCompletedAndScheduleNext(nowMillis + 1_000L)
        val counselorAfter = loader.loadCounselorCompanionModel(nowMillis + 1_000L)
        val counselorViewsAfter = CounselorCompanionWidgetProvider.buildRemoteViews(context, testWidgetId, counselorAfter)
        val inflatedAfter = counselorViewsAfter.apply(context, parent)
        assertEquals(
            "Catatan Pikiran (CBT)",
            inflatedAfter.findViewById<TextView>(R.id.widget_therapy_title).text.toString()
        )
        assertEquals(
            "1 selesai",
            inflatedAfter.findViewById<TextView>(R.id.widget_therapy_completed_badge).text.toString()
        )

        val deepLinkIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_AI_COUNSELOR_PROMPT
            putExtra(MainActivity.EXTRA_COUNSELOR_PROMPT, counselorAfter.therapyPromptText)
            setPackage(context.packageName)
        }
        val resolved = context.packageManager.resolveActivity(deepLinkIntent, 0)
        assertNotNull(resolved)
        assertEquals(ComponentName(context, MainActivity::class.java).className, resolved?.activityInfo?.name)
    }
}
