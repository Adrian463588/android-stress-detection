package com.stressdetector.mobile.visual.data

import com.google.gson.JsonParser
import com.stressdetector.mobile.visual.domain.VisualBehavioralState
import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualDecision
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualEvidence
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRecord
import com.stressdetector.mobile.visual.domain.VisualReview
import com.stressdetector.mobile.visual.domain.VisualReviewRevision
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.domain.VisualTemporalClass
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualCsvExportTest {
    @Test
    fun publishesChecksummedDerivedFilesWithoutClinicianText() {
        val value = VisualEvidence(
            VisualEventKind.CANDIDATE_CLOSED, 30_000, 30_300, VisualRole.CLIENT, 1, 1, VisualQuality.VALID,
            feature = VisualFeature.SHOULDER_TILT, apexMs = 30_100, observed = -7.4, robustZ = 4.2,
            asymmetry = 0.12, durationMs = 300, riseToApexMs = 100,
            temporalClass = VisualTemporalClass.STANDARD_MOVEMENT, confidence = 0.74,
            blockingZone = VisualBlockingZone.UPPER_BODY_TORSO,
            behavioralState = VisualBehavioralState.AUTONOMIC_AROUSAL_SHIFT
        )
        val resumed = VisualEvidence(
            kind = VisualEventKind.RESUMED,
            elapsedMs = 35_000,
            endMs = 35_000,
            role = VisualRole.CLIENT,
            generation = 1,
            targetEpoch = 2,
            quality = VisualQuality.PREPARING
        )
        val record = VisualRecord(
            "=FORMULA",
            value,
            VisualReview(VisualDecision.CONFIRMED, "private clinician note", 0),
            reviewHistory = listOf(
                VisualReviewRevision(1L, VisualDecision.PENDING, "earlier private note", 0L),
                VisualReviewRevision(2L, VisualDecision.CONFIRMED, "private clinician note", 1L)
            )
        )
        val resumedRecord = VisualRecord("r-1", resumed)
        val output = ByteArrayOutputStream()
        VisualCsvExport.write(output, listOf(record, resumedRecord))
        val files = ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes())
                }
            }
        }
        assertEquals(setOf("visual_events.csv", "visual_quality.csv", "visual_manifest.json"), files.keys)
        val events = files.getValue("visual_events.csv").decodeToString()
        val qualityCsv = files.getValue("visual_quality.csv").decodeToString()
        assertTrue(events.contains("\"'=FORMULA\""))
        assertTrue(events.contains(",-7.4,"))
        assertTrue(events.contains("BAP · kemiringan bahu"))
        assertTrue(events.contains(",0.74,"))
        assertTrue(events.contains("STANDARD_MOVEMENT"))
        assertTrue(events.contains("UPPER_BODY_TORSO"))
        assertTrue(events.contains("AUTONOMIC_AROUSAL_SHIFT"))
        assertTrue(qualityCsv.contains("RESUMED"))
        assertFalse(events.contains("private clinician note"))
        assertFalse(events.contains("earlier private note"))
        val manifest = JsonParser.parseString(files.getValue("visual_manifest.json").decodeToString()).asJsonObject
        assertEquals(4, manifest.get("schema_version").asInt)
        val actual = MessageDigest.getInstance("SHA-256").digest(files.getValue("visual_events.csv"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(actual, manifest.getAsJsonObject("sha256").get("visual_events.csv").asString)
    }
}
