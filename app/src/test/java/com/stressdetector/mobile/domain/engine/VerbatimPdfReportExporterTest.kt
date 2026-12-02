package com.stressdetector.mobile.domain.engine

import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PoincareMetrics
import com.stressdetector.mobile.signal.PoincarePoint
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.SpectralPrvResult
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.shared.PpgType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerbatimPdfReportExporterTest {
    @Test
    fun buildsDeIdentifiedReportModelKeepingChannelsIndependentAndGatingSpectral() {
        val greenReport = DetailedPrvReport(
            channel = PpgType.GREEN,
            windowKind = PrvWindowKind.PREVIEW_60S,
            windowLabel = "Pratinjau 60 dtk",
            rangeStartElapsedMs = 0L,
            rangeEndElapsedMs = 60_000L,
            windowSeconds = 60,
            isPreview = true,
            meanHrBpm = 74.2f,
            meanPpiMs = 808.6f,
            rmssdMs = 38.0f,
            sdnnMs = 45.9f,
            pnn50Pct = 18.2f,
            validIntervalCount = 72,
            totalCandidateCount = 73,
            validCoveragePct = 98.6f,
            isQualityPassed = true,
            poincare = PoincareMetrics(
                sd1Ms = 26.9f,
                sd2Ms = 59.1f,
                sd2Sd1Ratio = 2.20f,
                pairCount = 1,
                points = listOf(PoincarePoint(805f, 812f, 0L))
            ),
            spectral = SpectralPrvResult(SpectralStatus.DURATION_BELOW_300S, "duration_below_300s"),
            ppiSeries = listOf(PpiIntervalSample(0, 0L, 805L, 805f, 74.5f, true, true))
        )
        val irReport = greenReport.copy(
            channel = PpgType.IR,
            windowKind = PrvWindowKind.STANDARD_300S,
            windowLabel = "00:00 – 05:00",
            windowSeconds = 300,
            isPreview = false,
            spectral = SpectralPrvResult(
                status = SpectralStatus.AVAILABLE,
                lfPowerMs2 = 640f,
                hfPowerMs2 = 270f,
                lfHfRatio = 2.37f,
                lfNormalizedNu = 70.3f,
                hfNormalizedNu = 29.7f
            )
        )

        val detail = VerbatimSessionDetail(
            summary = VerbatimSessionSummary(
                sessionId = "sess-anon-01",
                sessionName = "Sesi 01",
                startedAtMillis = 1_760_000_000_000L,
                endedAtMillis = 1_760_000_300_000L,
                durationSeconds = 300L,
                audioFilePath = "",
                artifactFolderPath = "",
                finalizationStatus = "COMPLETED",
                summaryStatus = "NOT_REQUESTED",
                sessionProtocol = "COUNSELING"
            ),
            transcript = emptyList(),
            divergenceEvents = emptyList(),
            prvAnalyses = listOf(greenReport, irReport)
        )

        val model = VerbatimPdfReportExporter.buildReportModel(detail)
        assertEquals(2, model.channelSections.size)
        assertTrue(model.channelSections[0].channelLabel.contains("PPG Green"))
        assertTrue(model.channelSections[1].channelLabel.contains("PPG IR"))
        assertTrue(model.channelSections[0].spectralNote.contains("< 300 detik"))
        assertTrue(model.channelSections[1].spectralNote.contains("Welch 4 Hz tersedia"))
        assertTrue(model.deferredMetricsNote.contains("PNS/SNS"))
        assertTrue(model.disclaimerLines.any { it.contains("ECG") })
    }
}
