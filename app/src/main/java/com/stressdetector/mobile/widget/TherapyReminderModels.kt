package com.stressdetector.mobile.widget

import com.stressdetector.mobile.data.reminder.ReminderRecordStatus
import com.stressdetector.mobile.domain.reminder.AiReminderRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TherapyModality(val badgeLabel: String) {
    CBT("CBT"),
    REBT("REBT")
}

enum class TherapyReminderStatus {
    SCHEDULED,
    DUE,
    COMPLETED,
    SKIPPED
}

data class TherapySessionReminder(
    val id: String,
    val modality: TherapyModality,
    val title: String,
    val subtitle: String,
    val promptTemplate: String,
    val scheduledAtMillis: Long,
    val repeatIntervalHours: Long,
    val status: TherapyReminderStatus,
    val completedAtMillis: Long? = null
)

data class TherapyReminderState(
    val activeReminder: TherapySessionReminder? = null,
    val completedCount: Int = 0,
    val lastCompletedAtMillis: Long? = null
)

data class QuickCounselorPrompt(val id: String, val chipLabel: String, val promptText: String)

data class DisplayTherapyReminder(
    val reminderId: String?,
    val modality: TherapyModality,
    val title: String,
    val scheduleText: String,
    val promptText: String,
    val status: TherapyReminderStatus,
    val completedCount: Int,
    val isFromInAppFollowUp: Boolean
)

/**
 * Evidence-based, empathetic, non-diagnostic REBT & CBT quick prompts and daily exercise templates.
 */
object TherapyReminderTemplates {
    const val DEFAULT_REPEAT_HOURS = 24L
    const val INITIAL_DELAY_HOURS = 12L

    val QUICK_PROMPTS: List<QuickCounselorPrompt> = listOf(
        QuickCounselorPrompt(
            id = "feeling_stressed",
            chipLabel = "Lagi stres",
            promptText = "Saya sedang merasa tertekan hari ini. Bisa bantu check-in singkat dan latihan grounding?"
        ),
        QuickCounselorPrompt(
            id = "reframe_thought",
            chipLabel = "Ubah pikiran",
            promptText = "Bantu saya meninjau dan membingkai ulang pikiran yang membebani dengan langkah CBT/REBT yang realistis."
        ),
        QuickCounselorPrompt(
            id = "quick_checkin",
            chipLabel = "Check-in",
            promptText = "Ayo lakukan check-in refleksi singkat tentang perasaan, pemicu hari ini, dan langkah tenang berikutnya."
        )
    )

    data class TemplateSpec(
        val id: String,
        val modality: TherapyModality,
        val title: String,
        val subtitle: String,
        val promptTemplate: String,
        val repeatIntervalHours: Long = DEFAULT_REPEAT_HOURS
    )

    val ROTATING_EXERCISES: List<TemplateSpec> = listOf(
        TemplateSpec(
            id = "rebt_abcde",
            modality = TherapyModality.REBT,
            title = "Reframing ABCDE (REBT)",
            subtitle = "Latih keyakinan fleksibel atas pemicu hari ini",
            promptTemplate = "Pandu saya melalui latihan REBT ABCDE (Activating event, Belief, Consequence, Disputation, " +
                "Effective new belief) untuk situasi yang sedang saya hadapi dengan tenang dan terstruktur."
        ),
        TemplateSpec(
            id = "cbt_thought_record",
            modality = TherapyModality.CBT,
            title = "Catatan Pikiran (CBT)",
            subtitle = "Uji bukti pikiran otomatis secara objektif",
            promptTemplate = "Bantu saya mengisi Catatan Pikiran CBT: identifikasi pikiran otomatis, cek bukti pro dan kontra, " +
                "lalu susun sudut pandang alternatif yang lebih seimbang."
        ),
        TemplateSpec(
            id = "cbt_behavioral_grounding",
            modality = TherapyModality.CBT,
            title = "Grounding & Napas 5 Menit",
            subtitle = "Jeda regulasi diri sebelum aktivitas berikutnya",
            promptTemplate = "Mari mulai sesi check-in singkat 5 menit dengan teknik grounding CBT dan evaluasi langkah kecil " +
                "yang paling membantu saat ini."
        )
    )
}

object TherapyReminderPolicy {
    private const val MILLIS_PER_HOUR = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L

    fun resolveEffectiveStatus(reminder: TherapySessionReminder, nowMillis: Long): TherapyReminderStatus = when {
        reminder.status == TherapyReminderStatus.COMPLETED -> TherapyReminderStatus.COMPLETED
        reminder.status == TherapyReminderStatus.SKIPPED -> TherapyReminderStatus.SKIPPED
        nowMillis >= reminder.scheduledAtMillis -> TherapyReminderStatus.DUE
        else -> TherapyReminderStatus.SCHEDULED
    }

    fun createInitialReminder(
        nowMillis: Long,
        templateIndex: Int = 0,
        delayHours: Long = TherapyReminderTemplates.INITIAL_DELAY_HOURS
    ): TherapySessionReminder {
        val spec = TherapyReminderTemplates.ROTATING_EXERCISES[
            templateIndex.mod(TherapyReminderTemplates.ROTATING_EXERCISES.size)
        ]
        val safeDelay = delayHours.coerceAtLeast(1L)
        return TherapySessionReminder(
            id = "${spec.id}_$nowMillis",
            modality = spec.modality,
            title = spec.title,
            subtitle = spec.subtitle,
            promptTemplate = spec.promptTemplate,
            scheduledAtMillis = nowMillis + safeDelay * MILLIS_PER_HOUR,
            repeatIntervalHours = spec.repeatIntervalHours,
            status = TherapyReminderStatus.SCHEDULED,
            completedAtMillis = null
        )
    }

    fun completeAndScheduleNext(current: TherapySessionReminder, nowMillis: Long): TherapySessionReminder {
        val currentIdx = TherapyReminderTemplates.ROTATING_EXERCISES.indexOfFirst {
            current.id.startsWith(it.id) || current.title == it.title
        }
        val nextIdx = if (currentIdx < 0) 0 else (currentIdx + 1) % TherapyReminderTemplates.ROTATING_EXERCISES.size
        val nextSpec = TherapyReminderTemplates.ROTATING_EXERCISES[nextIdx]
        val nextDelayHours = current.repeatIntervalHours.coerceAtLeast(1L)
        return TherapySessionReminder(
            id = "${nextSpec.id}_$nowMillis",
            modality = nextSpec.modality,
            title = nextSpec.title,
            subtitle = nextSpec.subtitle,
            promptTemplate = nextSpec.promptTemplate,
            scheduledAtMillis = nowMillis + nextDelayHours * MILLIS_PER_HOUR,
            repeatIntervalHours = nextSpec.repeatIntervalHours,
            status = TherapyReminderStatus.SCHEDULED,
            completedAtMillis = null
        )
    }

    fun selectDisplayReminder(
        therapyState: TherapyReminderState,
        inAppReminder: AiReminderRecord?,
        inAppFollowUpNote: String?,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DisplayTherapyReminder {
        val activeTherapy = therapyState.activeReminder
        val pendingInApp = inAppReminder?.takeIf {
            it.status == ReminderRecordStatus.SCHEDULED ||
                it.status == ReminderRecordStatus.GENERATING ||
                it.status == ReminderRecordStatus.GENERATED
        }

        val therapyTime = activeTherapy?.scheduledAtMillis ?: Long.MAX_VALUE
        val inAppTime = pendingInApp?.scheduledAt?.toEpochMilli() ?: Long.MAX_VALUE

        return when {
            pendingInApp != null && inAppTime <= therapyTime ->
                mapInAppReminder(pendingInApp, inAppFollowUpNote, therapyState.completedCount, nowMillis, zoneId)
            activeTherapy != null ->
                mapLocalReminder(activeTherapy, therapyState.completedCount, nowMillis, zoneId)
            else ->
                mapUnscheduledFallback(therapyState.completedCount)
        }
    }

    private fun mapInAppReminder(
        pendingInApp: AiReminderRecord,
        inAppFollowUpNote: String?,
        completedCount: Int,
        nowMillis: Long,
        zoneId: ZoneId
    ): DisplayTherapyReminder {
        val inAppTime = pendingInApp.scheduledAt.toEpochMilli()
        val isDue = nowMillis >= inAppTime
        val noteSuffix = inAppFollowUpNote?.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
        return DisplayTherapyReminder(
            reminderId = pendingInApp.reminderId,
            modality = if (pendingInApp.occurrenceKey.contains("REBT", ignoreCase = true)) {
                TherapyModality.REBT
            } else {
                TherapyModality.CBT
            },
            title = "Tindak Lanjut Terjadwal$noteSuffix",
            scheduleText = formatScheduleLabel(inAppTime, nowMillis, isDue, zoneId),
            promptText = "Mari lanjutkan sesi tindak lanjut CBT/REBT yang sudah dijadwalkan" +
                (inAppFollowUpNote?.takeIf(String::isNotBlank)?.let { " terkait: $it." } ?: "."),
            status = if (isDue) TherapyReminderStatus.DUE else TherapyReminderStatus.SCHEDULED,
            completedCount = completedCount,
            isFromInAppFollowUp = true
        )
    }

    private fun mapLocalReminder(
        activeTherapy: TherapySessionReminder,
        completedCount: Int,
        nowMillis: Long,
        zoneId: ZoneId
    ): DisplayTherapyReminder {
        val effectiveStatus = resolveEffectiveStatus(activeTherapy, nowMillis)
        val isDue = effectiveStatus == TherapyReminderStatus.DUE
        return DisplayTherapyReminder(
            reminderId = activeTherapy.id,
            modality = activeTherapy.modality,
            title = activeTherapy.title,
            scheduleText = when (effectiveStatus) {
                TherapyReminderStatus.COMPLETED -> "Selesai · latihan berikutnya siap"
                TherapyReminderStatus.SKIPPED -> "Dilewati · ketuk untuk atur ulang"
                TherapyReminderStatus.DUE,
                TherapyReminderStatus.SCHEDULED -> formatScheduleLabel(
                    activeTherapy.scheduledAtMillis,
                    nowMillis,
                    isDue,
                    zoneId
                )
            },
            promptText = activeTherapy.promptTemplate,
            status = effectiveStatus,
            completedCount = completedCount,
            isFromInAppFollowUp = false
        )
    }

    private fun mapUnscheduledFallback(completedCount: Int): DisplayTherapyReminder {
        val defaultTemplate = TherapyReminderTemplates.ROTATING_EXERCISES.first()
        return DisplayTherapyReminder(
            reminderId = null,
            modality = defaultTemplate.modality,
            title = defaultTemplate.title,
            scheduleText = "Belum terjadwal · ketuk Atur",
            promptText = defaultTemplate.promptTemplate,
            status = TherapyReminderStatus.SCHEDULED,
            completedCount = completedCount,
            isFromInAppFollowUp = false
        )
    }

    private fun formatScheduleLabel(scheduledAtMillis: Long, nowMillis: Long, isDue: Boolean, zoneId: ZoneId): String {
        if (isDue) return "Waktunya latihan"
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale("id", "ID"))
        val scheduledLocal = Instant.ofEpochMilli(scheduledAtMillis).atZone(zoneId)
        val nowLocal = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val timeStr = scheduledLocal.format(timeFmt)
        return when {
            scheduledLocal.toLocalDate() == nowLocal.toLocalDate() -> "Hari ini $timeStr"
            scheduledLocal.toLocalDate() == nowLocal.toLocalDate().plusDays(1L) -> "Besok $timeStr"
            scheduledAtMillis - nowMillis < ONE_DAY_MS * 2 -> "Besok $timeStr"
            else -> scheduledLocal.format(DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale("id", "ID")))
        }
    }
}
