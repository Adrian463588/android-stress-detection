package com.stressdetector.mobile.data.repository

import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PRV_ALGORITHM_VERSION
import com.stressdetector.mobile.signal.PoincareMetrics
import com.stressdetector.mobile.signal.PoincarePoint
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.PsdBin
import com.stressdetector.mobile.signal.SpectralPrvResult
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.shared.PpgType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PrvEntityMapperTest {
    @Test
    fun roundTripsDetailedPrvReportThroughEntityLosslessly() {
        val report = DetailedPrvReport(
            channel = PpgType.GREEN,
            windowKind = PrvWindowKind.STANDARD_300S,
            windowLabel = "05:00 – 10:00",
            rangeStartElapsedMs = 300_000L,
            rangeEndElapsedMs = 600_000L,
            windowSeconds = 300,
            isPreview = false,
            algorithmVersion = PRV_ALGORITHM_VERSION,
            meanHrBpm = 72.4f,
            medianHrBpm = 72.0f,
            meanPpiMs = 828.7f,
            medianPpiMs = 833.3f,
            rmssdMs = 38.2f,
            sdnnMs = 46.1f,
            pnn50Pct = 18.5f,
            validIntervalCount = 350,
            rejectedIntervalCount = 3,
            totalCandidateCount = 353,
            validCoveragePct = 99.15f,
            isQualityPassed = true,
            poincare = PoincareMetrics(
                sd1Ms = 27.0f,
                sd2Ms = 59.3f,
                sd2Sd1Ratio = 2.196f,
                pairCount = 2,
                points = listOf(
                    PoincarePoint(820f, 830f, 300_000L),
                    PoincarePoint(830f, 840f, 300_830L)
                )
            ),
            spectral = SpectralPrvResult(
                status = SpectralStatus.AVAILABLE,
                lfPowerMs2 = 610.5f,
                hfPowerMs2 = 240.1f,
                lfHfRatio = 2.54f,
                lfNormalizedNu = 71.77f,
                hfNormalizedNu = 28.23f,
                psdBins = listOf(PsdBin(0.05f, 1200f), PsdBin(0.20f, 450f))
            ),
            ppiSeries = listOf(
                PpiIntervalSample(0, 300_000L, 300_820L, 820f, 73.17f, true, true),
                PpiIntervalSample(1, 300_820L, 303_400L, 2580f, 23.25f, false, false, "raw_signal_gap")
            )
        )

        val entity = PrvEntityMapper.toEntity(report, "sess-1", createdAtMillis = 123456L)
        val restored = PrvEntityMapper.toReport(entity)
        assertNotNull(restored)
        assertEquals(report.channel, restored!!.channel)
        assertEquals(report.windowKind, restored.windowKind)
        assertEquals(report.windowLabel, restored.windowLabel)
        assertEquals(report.rmssdMs!!, restored.rmssdMs!!, 1e-4f)
        assertEquals(report.sdnnMs!!, restored.sdnnMs!!, 1e-4f)
        assertEquals(2, restored.poincare?.pairCount)
        assertEquals(2, restored.spectral.psdBins.size)
        assertEquals(2, restored.ppiSeries.size)
        assertEquals("raw_signal_gap", restored.ppiSeries[1].rejectionReason)
    }
}
