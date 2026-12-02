package com.stressdetector.mobile.signal

import com.stressdetector.shared.PpgType
import kotlin.math.PI
import kotlin.math.roundToLong
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClinicalPrvAnalyzerTest {
    private fun generateScenarioAPeaks(): LongArray {
        var t = 0.0
        val out = mutableListOf(0L)
        repeat(75) {
            val ppi = 800.0 + 45.0 * sin(2.0 * PI * 0.25 * (t / 1000.0)) +
                20.0 * sin(2.0 * PI * 0.10 * (t / 1000.0))
            t += ppi
            out.add(t.roundToLong())
        }
        return out.toLongArray()
    }

    private fun generateScenarioCPeaks(): LongArray {
        var t = 0.0
        val out = mutableListOf(0L)
        while (t < 320_000.0) {
            val ppi = 820.0 + 38.0 * sin(2.0 * PI * 0.10 * (t / 1000.0)) +
                26.0 * sin(2.0 * PI * 0.24 * (t / 1000.0))
            t += ppi
            out.add(t.roundToLong())
        }
        return out.toLongArray()
    }

    @Test
    fun scenarioAShortWindowMatchesPythonNeuroKit2ParityAndRejectsSpectralUnder300s() {
        val peaks = generateScenarioAPeaks()
        val report = ClinicalPrvAnalyzer.analyzePeakTimestamps(
            channel = PpgType.GREEN,
            peakElapsedMillis = peaks,
            windowKind = PrvWindowKind.PREVIEW_60S
        )

        assertTrue(report.isQualityPassed)
        assertTrue(report.isPreview)
        assertEquals(798.72f, report.meanPpiMs!!, 0.2f)
        assertEquals(797.0f, report.medianPpiMs!!, 0.5f)
        assertEquals(37.815f, report.rmssdMs!!, 0.2f)
        assertEquals(35.030f, report.sdnnMs!!, 0.2f)
        assertEquals(17.568f, report.pnn50Pct!!, 0.3f)
        val poincare = report.poincare
        assertNotNull(poincare)
        assertEquals(26.917f, poincare!!.sd1Ms, 0.2f)
        assertEquals(41.547f, poincare.sd2Ms, 0.2f)

        // Strict >=300s frequency gate must mark spectral unavailable under ~60s
        assertEquals(SpectralStatus.DURATION_BELOW_300S, report.spectral.status)
        assertNull(report.spectral.lfPowerMs2)
        assertNull(report.spectral.hfPowerMs2)
    }

    @Test
    fun scenarioBRejectedGapDoesNotBridgeAdjacentPairsForRmssdOrPoincare() {
        val base = generateScenarioAPeaks().toMutableList()
        base.removeAt(30) // Creates > 1500 ms interval across gap (peak 30 skipped)
        val report = ClinicalPrvAnalyzer.analyzePeakTimestamps(
            channel = PpgType.IR,
            peakElapsedMillis = base.toLongArray(),
            windowKind = PrvWindowKind.FULL_SESSION
        )

        assertTrue(report.isQualityPassed)
        assertEquals(73, report.validIntervalCount)
        assertEquals(1, report.rejectedIntervalCount)
        val poincareB = report.poincare
        assertNotNull(poincareB)
        assertEquals(71, poincareB!!.pairCount)

        // Matches non-bridging reference (71 adjacent pairs, not 72 bridged pairs)
        assertEquals(798.822f, report.meanPpiMs!!, 0.2f)
        assertEquals(38.128f, report.rmssdMs!!, 0.2f)
        assertEquals(35.366f, report.sdnnMs!!, 0.2f)
        assertEquals(18.310f, report.pnn50Pct!!, 0.3f)
        assertEquals(27.131f, poincareB.sd1Ms, 0.2f)
        assertEquals(42.022f, poincareB.sd2Ms, 0.2f)
        assertFalse(report.ppiSeries[29].isAdjacentPairStart)
    }

    @Test
    fun scenarioCContiguous320sStationaryWindowMatchesSciPyWelchSpectralParity() {
        val peaks = generateScenarioCPeaks()
        val report = ClinicalPrvAnalyzer.analyzePeakTimestamps(
            channel = PpgType.GREEN,
            peakElapsedMillis = peaks,
            windowKind = PrvWindowKind.STANDARD_300S
        )

        assertTrue(report.isQualityPassed)
        assertEquals(818.826f, report.meanPpiMs!!, 0.2f)
        assertEquals(817.0f, report.medianPpiMs!!, 0.5f)
        assertEquals(25.288f, report.rmssdMs!!, 0.2f)
        assertEquals(32.579f, report.sdnnMs!!, 0.2f)
        val poincareC = report.poincare!!
        assertEquals(17.904f, poincareC.sd1Ms, 0.2f)
        assertEquals(42.479f, poincareC.sd2Ms, 0.2f)

        assertEquals(SpectralStatus.AVAILABLE, report.spectral.status)
        assertEquals(690.29f, report.spectral.lfPowerMs2!!, 2.0f)
        assertEquals(261.42f, report.spectral.hfPowerMs2!!, 2.0f)
        assertEquals(2.641f, report.spectral.lfHfRatio!!, 0.03f)
        assertEquals(72.53f, report.spectral.lfNormalizedNu!!, 0.3f)
        assertEquals(27.47f, report.spectral.hfNormalizedNu!!, 0.3f)
        assertTrue(report.spectral.psdBins.isNotEmpty())
    }

    @Test
    fun scenarioDNonStationaryLinearDriftRejectsSpectralAnalysisExplicitly() {
        var t = 0.0
        val peaks = mutableListOf(0L)
        while (t < 320_000.0) {
            val frac = (t / 320_000.0).coerceIn(0.0, 1.0)
            val ppi = 680.0 + 280.0 * frac + 18.0 * sin(2.0 * PI * 0.22 * (t / 1000.0))
            t += ppi
            peaks.add(t.roundToLong())
        }
        val report = ClinicalPrvAnalyzer.analyzePeakTimestamps(
            channel = PpgType.GREEN,
            peakElapsedMillis = peaks.toLongArray(),
            windowKind = PrvWindowKind.STANDARD_300S
        )

        assertTrue(report.isQualityPassed)
        assertEquals(SpectralStatus.NON_STATIONARY, report.spectral.status)
        assertNull(report.spectral.lfPowerMs2)
    }

    @Test
    fun scenarioEGapExceedingFiveSecondsRejectsSpectralAnalysisExplicitly() {
        val base = generateScenarioCPeaks().toMutableList()
        // Remove 9 consecutive beats mid-session to create a ~7.4s dropout gap
        repeat(8) { base.removeAt(180) }
        val report = ClinicalPrvAnalyzer.analyzePeakTimestamps(
            channel = PpgType.GREEN,
            peakElapsedMillis = base.toLongArray(),
            windowKind = PrvWindowKind.STANDARD_300S
        )

        assertEquals(SpectralStatus.GAP_EXCEEDED, report.spectral.status)
        assertNull(report.spectral.lfPowerMs2)
    }
}
