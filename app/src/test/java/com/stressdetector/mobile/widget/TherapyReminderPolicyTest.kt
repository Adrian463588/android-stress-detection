package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.reminder.ReminderRecordStatus
import com.stressdetector.mobile.domain.reminder.AiReminderRecord
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TherapyReminderPolicyTest {
    private val zoneId = ZoneId.of("Asia/Jakarta")
    private val nowMillis = 1_765_000_000_000L

    @Test
    fun resolveEffectiveStatusTransitionsScheduledToDueWhenTimeArrives() {
        val reminder = TherapyReminderPolicy.createInitialReminder(nowMillis = nowMillis, delayHours = 12L)
        assertEquals(
            TherapyReminderStatus.SCHEDULED,
            TherapyReminderPolicy.resolveEffectiveStatus(reminder, nowMillis + 3_600_000L)
        )
        assertEquals(
            TherapyReminderStatus.DUE,
            TherapyReminderPolicy.resolveEffectiveStatus(reminder, reminder.scheduledAtMillis)
        )
    }

    @Test
    fun completeAndScheduleNextRotatesRebtAndCbtTemplates() {
        val first = TherapyReminderPolicy.createInitialReminder(nowMillis = nowMillis, templateIndex = 0)
        assertEquals(TherapyModality.REBT, first.modality)

        val second = TherapyReminderPolicy.completeAndScheduleNext(first, nowMillis + 1_000L)
        assertEquals(TherapyModality.CBT, second.modality)
        assertNotEquals(first.title, second.title)
        assertEquals(TherapyReminderStatus.SCHEDULED, second.status)
        assertTrue(second.scheduledAtMillis > nowMillis + 1_000L)
    }

    @Test
    fun selectDisplayReminderPrioritizesSoonerInAppFollowUpReminder() {
        val laterTherapy = TherapyReminderPolicy.createInitialReminder(nowMillis = nowMillis, delayHours = 24L)
        val state = TherapyReminderState(activeReminder = laterTherapy, completedCount = 2)
        val soonerInApp = AiReminderRecord(
            reminderId = "inapp-1",
            occurrenceKey = "counselor-1:HOMEWORK_PRACTICE:123",
            sourceSessionId = "counselor-1",
            scheduledAt = Instant.ofEpochMilli(nowMillis + 3_600_000L),
            timezone = zoneId,
            status = ReminderRecordStatus.SCHEDULED,
            createdAt = Instant.ofEpochMilli(nowMillis),
            generatedAt = Instant.ofEpochMilli(nowMillis),
            deliveredAt = null,
            modelVersion = "manual",
            policyVersion = "ai-followup-manual-v1",
            payloadKey = "inapp-1",
            lastErrorCode = null
        )

        val selected = TherapyReminderPolicy.selectDisplayReminder(
            therapyState = state,
            inAppReminder = soonerInApp,
            inAppFollowUpNote = "Latihan ABCDE sore",
            nowMillis = nowMillis,
            zoneId = zoneId
        )

        assertTrue(selected.isFromInAppFollowUp)
        assertTrue(selected.title.contains("Latihan ABCDE sore"))
        assertEquals(2, selected.completedCount)

        val fallback = TherapyReminderPolicy.selectDisplayReminder(
            therapyState = state,
            inAppReminder = null,
            inAppFollowUpNote = null,
            nowMillis = nowMillis,
            zoneId = zoneId
        )
        assertFalse(fallback.isFromInAppFollowUp)
        assertEquals(TherapyModality.REBT, fallback.modality)
    }
}
