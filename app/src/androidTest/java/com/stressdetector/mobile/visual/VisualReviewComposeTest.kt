package com.stressdetector.mobile.visual

import android.content.Context
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.data.db.DivergenceEventEntity
import com.stressdetector.mobile.data.db.VerbatimSessionEntity
import com.stressdetector.mobile.di.AppLocator
import com.stressdetector.mobile.domain.engine.SpeechSegment
import com.stressdetector.mobile.domain.engine.VerbatimSessionDetail
import com.stressdetector.mobile.domain.engine.VerbatimSessionSummary
import com.stressdetector.mobile.security.PrivacyIdentity
import com.stressdetector.mobile.ui.StressDetectorTheme
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualDecision
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualEvidence
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import com.stressdetector.mobile.visual.ui.VisualReviewPanel
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualReviewComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun reviewPersistsConfirmDismissRestoreAndSeekUsesAudioRelativeTime() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sessionId = "visual-qa-${UUID.randomUUID()}"
        val visual = AppLocator.visualObservationRepository(context)
        val sessions = AppLocator.unifiedSessionRepository(context)
        val storage = AppLocator.encryptedStorage(context)
        val user = PrivacyIdentity.LOCAL_PROFILE_ID
        val evidence = VisualEvidence(
            VisualEventKind.CANDIDATE_CLOSED, 31_000, 31_350, VisualRole.CLIENT, 1, 1, VisualQuality.VALID,
            feature = VisualFeature.BROW_MOVEMENT, clockUncertaintyMs = 1, apexMs = 31_200,
            baseline = 0.10, observed = 0.45, robustZ = 4.2, audioOffsetMs = 30_500,
            durationMs = 350L, riseToApexMs = 200L, temporalClass = VisualTemporalClass.BRIEF_FACIAL_SHIFT,
            confidence = 0.82
        )
        val nearbyMarker = DivergenceEventEntity(
            eventId = "m-near-1",
            sessionId = sessionId,
            timestampMs = 30_000L,
            delta = 12f,
            currentProbability = null,
            baselineProbability = null,
            copyText = "Perubahan suara teramati",
            channel = "audio",
            markerElapsedMillis = 30_000L,
            episodeStartElapsedMillis = 29_000L,
            episodeEndElapsedMillis = 32_000L,
            markerType = "ACOUSTIC_DIVERGENCE"
        )
        val summary = VerbatimSessionSummary(sessionId, "QA", 0, 40_000, 40, "", "", "COMPLETED", "NONE", audioDurationMs = 40_000)
        val seek = AtomicLong(-1L)
        try {
            AppLocator.database(context).verbatimDao().insertSession(
                VerbatimSessionEntity(sessionId, 0, 40_000, "", true, 40, "COMPLETED", finalizationStatus = "COMPLETED")
            )
            visual.save(sessionId, "visual-qa-evidence", evidence)
            compose.setContent {
                StressDetectorTheme {
                    VisualReviewPanel(
                        VerbatimSessionDetail(summary, emptyList(), listOf(nearbyMarker)),
                        canPlay = true,
                        onPlay = seek::set
                    )
                }
            }
            compose.waitUntil(8_000L) { compose.onAllNodesWithText("Observasi visual").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("Tubuh") and hasClickAction()).performClick()
            compose.onNodeWithText("Belum ada kandidat gerakan untuk ditinjau.").assertExists()
            compose.onNode(hasText("Wajah") and hasClickAction()).performClick()

            // 1. Confirm with encrypted note and verify co-occurring context + technical details.
            compose.onNodeWithText("0:31 · Gerakan alis teramati").performClick()
            compose.onAllNodesWithText("Berdekatan dengan penanda suara pada 0:30 — tinjau konteks percakapan")[1].assertExists()
            compose.onNodeWithText("Detail pengukuran").performClick()
            compose.onNodeWithText("Referensi: Proxy AU1 · browInnerUp").assertExists()
            compose.onNodeWithText("Acuan 0.100 · Puncak 0.450 indeks · Deviasi z 4.2 · Kepercayaan 82%").assertExists()
            compose.onNodeWithText("Dikonfirmasi").performClick()
            compose.onNodeWithText("Catatan psikolog").performTextInput("Fixture tinjauan")
            compose.onNodeWithText("Simpan tinjauan").performClick()
            compose.waitUntil(8_000L) { compose.onAllNodesWithText("Tinjauan tersimpan.").fetchSemanticsNodes().isNotEmpty() }
            val confirmed = visual.observe(sessionId).first().single()
            assertEquals(evidence, confirmed.evidence)
            assertEquals(VisualDecision.CONFIRMED, confirmed.review?.decision)
            assertEquals("Fixture tinjauan", confirmed.review?.note)

            // 2. Dismiss the same candidate and verify new revision persists.
            compose.onNodeWithText("0:31 · Gerakan alis teramati").performClick()
            compose.onNodeWithText("Dikesampingkan").performClick()
            compose.onNodeWithText("Simpan tinjauan").performClick()
            compose.waitUntil(8_000L) {
                runBlocking { visual.observe(sessionId).first().single().review?.decision == VisualDecision.DISMISSED }
            }

            // 3. Restore back to Pending and verify exact reviewHistory + undo of last change.
            compose.onNodeWithText("0:31 · Gerakan alis teramati").performClick()
            compose.onNodeWithText("Perlu ditinjau").performClick()
            compose.onNodeWithText("Simpan tinjauan").performClick()
            compose.waitUntil(8_000L) {
                runBlocking { visual.observe(sessionId).first().single().reviewHistory.size == 3 }
            }

            // Inline "Urungkan" restores revision 2 (DISMISSED) as append-only revision 4.
            compose.onNodeWithText("Urungkan").performClick()
            compose.waitUntil(8_000L) {
                runBlocking {
                    val rec = visual.observe(sessionId).first().single()
                    rec.reviewHistory.size == 4 && rec.review?.decision == VisualDecision.DISMISSED
                }
            }

            // Dialog history shows 4 revisions and "Urungkan perubahan terakhir" reverts back to PENDING as revision 5.
            compose.onNodeWithText("0:31 · Gerakan alis teramati").performClick()
            compose.onNodeWithText("Tinjauan klinisi (terpisah dari bukti pengukuran)").assertExists()
            compose.onNodeWithText("Riwayat tinjauan (4)").performScrollTo().performClick()
            compose.waitUntil(4_000L) {
                compose.onAllNodesWithText("Urungkan perubahan terakhir").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Urungkan perubahan terakhir").performScrollTo().performClick()
            compose.waitUntil(8_000L) {
                runBlocking {
                    val rec = visual.observe(sessionId).first().single()
                    rec.evidence == evidence &&
                        rec.reviewHistory.size == 5 &&
                        rec.review?.decision == VisualDecision.PENDING
                }
            }

            compose.onNodeWithText("0:31 · Gerakan alis teramati").performClick()
            compose.onNodeWithText("Putar dari waktu ini").performClick()
            assertEquals(30_500L, seek.get())
        } finally {
            sessions.deleteSession(sessionId)
            storage.listEncryptedFiles(user)
                .filter { it.relativePath.startsWith("verbatim/$sessionId/visual/") }
                .forEach { storage.deleteEncryptedFile(user, it.relativePath) }
        }
        Unit
    }

    @Test
    fun blockingCandidateDisplaysForensicZoneCooccurringCbcaCueAndSeeksAudio() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sessionId = "visual-forensic-${UUID.randomUUID()}"
        val visual = AppLocator.visualObservationRepository(context)
        val sessions = AppLocator.unifiedSessionRepository(context)
        val storage = AppLocator.encryptedStorage(context)
        val user = PrivacyIdentity.LOCAL_PROFILE_ID
        val blockingEvidence = VisualEvidence(
            kind = VisualEventKind.CANDIDATE_CLOSED,
            elapsedMs = 31_000,
            endMs = 31_900,
            role = VisualRole.CLIENT,
            generation = 1,
            targetEpoch = 1,
            quality = VisualQuality.VALID,
            feature = VisualFeature.BLOCKING_BEHAVIOR,
            clockUncertaintyMs = 1,
            apexMs = 31_400,
            baseline = 0.0,
            observed = 0.88,
            robustZ = 4.6,
            audioOffsetMs = 30_200,
            durationMs = 900L,
            riseToApexMs = 400L,
            temporalClass = VisualTemporalClass.STANDARD_MOVEMENT,
            confidence = 0.86,
            blockingZone = VisualBlockingZone.UPPER_BODY_TORSO
        )
        val utterance = SpeechSegment(
            id = "u-cbca-1",
            speakerId = "Patient",
            startOffsetMs = 30_000L,
            endOffsetMs = 32_500L,
            startTimestampUtc = 30_000L,
            endTimestampUtc = 32_500L,
            rawText = "Jujur saja saya tidak berada di ruangan itu.",
            confidence = 0.9f,
            language = "id",
            sessionId = sessionId,
            isFinal = true
        )
        val summary = VerbatimSessionSummary(sessionId, "QA-Forensic", 0, 40_000, 40, "", "", "COMPLETED", "NONE", audioDurationMs = 40_000)
        val seek = AtomicLong(-1L)
        try {
            AppLocator.database(context).verbatimDao().insertSession(
                VerbatimSessionEntity(sessionId, 0, 40_000, "", true, 40, "COMPLETED", finalizationStatus = "COMPLETED")
            )
            visual.save(sessionId, "visual-forensic-1", blockingEvidence)
            compose.setContent {
                StressDetectorTheme {
                    VisualReviewPanel(
                        VerbatimSessionDetail(summary, listOf(utterance), emptyList()),
                        canPlay = true,
                        onPlay = seek::set
                    )
                }
            }
            compose.waitUntil(8_000L) { compose.onAllNodesWithText("Observasi visual").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("0:31 · Postur penghalang (blocking)").performClick()
            compose.onNodeWithText("Jujur saja saya tidak berada di ruangan itu.").assertExists()
            compose.onNodeWithText("Detail pengukuran").performClick()
            compose.onNodeWithText("Zona blocking: Torso / lengan menyilang").assertExists()
            compose.onNodeWithText("Putar dari waktu ini").performClick()
            assertEquals(30_200L, seek.get())
        } finally {
            sessions.deleteSession(sessionId)
            storage.listEncryptedFiles(user)
                .filter { it.relativePath.startsWith("verbatim/$sessionId/visual/") }
                .forEach { storage.deleteEncryptedFile(user, it.relativePath) }
        }
        Unit
    }
}
