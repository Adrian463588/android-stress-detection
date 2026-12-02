package com.stressdetector.mobile.domain.engine

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PoincareMetrics
import com.stressdetector.mobile.signal.PoincarePoint
import com.stressdetector.mobile.signal.PpiIntervalSample
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.PsdBin
import com.stressdetector.mobile.signal.SpectralPrvResult
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.shared.PpgType
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VerbatimPdfExportInstrumentedTest {
    @Test
    fun exportsValidRenderablePdfWithChartsAndMultiplePages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outFile = File(context.cacheDir, "test_prv_report_${System.currentTimeMillis()}.pdf")
        val green = DetailedPrvReport(
            channel = PpgType.GREEN,
            windowKind = PrvWindowKind.STANDARD_300S,
            windowLabel = "00:00 – 05:00",
            rangeStartElapsedMs = 0L,
            rangeEndElapsedMs = 300_000L,
            windowSeconds = 300,
            isPreview = false,
            meanHrBpm = 74f,
            medianHrBpm = 73f,
            meanPpiMs = 810f,
            medianPpiMs = 815f,
            rmssdMs = 38.0f,
            sdnnMs = 45.9f,
            pnn50Pct = 18.2f,
            validIntervalCount = 350,
            rejectedIntervalCount = 2,
            totalCandidateCount = 352,
            validCoveragePct = 99.4f,
            isQualityPassed = true,
            poincare = PoincareMetrics(
                sd1Ms = 26.9f,
                sd2Ms = 59.1f,
                sd2Sd1Ratio = 2.2f,
                pairCount = 3,
                points = listOf(
                    PoincarePoint(790f, 810f, 0L),
                    PoincarePoint(810f, 825f, 810L),
                    PoincarePoint(825f, 800f, 1635L)
                )
            ),
            spectral = SpectralPrvResult(
                status = SpectralStatus.AVAILABLE,
                lfPowerMs2 = 620f,
                hfPowerMs2 = 250f,
                lfHfRatio = 2.48f,
                lfNormalizedNu = 71.2f,
                hfNormalizedNu = 28.8f,
                psdBins = listOf(
                    PsdBin(0.02f, 200f),
                    PsdBin(0.08f, 1200f),
                    PsdBin(0.15f, 350f),
                    PsdBin(0.24f, 620f),
                    PsdBin(0.40f, 80f)
                )
            ),
            ppiSeries = listOf(
                PpiIntervalSample(0, 0L, 790L, 790f, 75.9f, true, true),
                PpiIntervalSample(1, 790L, 1600L, 810f, 74.1f, true, true),
                PpiIntervalSample(2, 1600L, 2425L, 825f, 72.7f, true, true),
                PpiIntervalSample(3, 2425L, 3225L, 800f, 75.0f, true, false)
            )
        )
        val ir = green.copy(channel = PpgType.IR)
        val detail = VerbatimSessionDetail(
            summary = VerbatimSessionSummary(
                sessionId = "pdf-qa-01",
                sessionName = "Sesi Demo PRV",
                startedAtMillis = 1_760_000_000_000L,
                endedAtMillis = 1_760_000_300_000L,
                durationSeconds = 300L,
                audioFilePath = "",
                artifactFolderPath = "",
                finalizationStatus = "COMPLETED",
                summaryStatus = "NOT_REQUESTED"
            ),
            transcript = emptyList(),
            divergenceEvents = emptyList(),
            prvAnalyses = listOf(green, ir)
        )

        try {
            FileOutputStream(outFile).use { out ->
                VerbatimPdfReportExporter.exportToStream(detail, PpgType.GREEN, PrvWindowKind.STANDARD_300S, out)
            }
            val bytes = outFile.readBytes()
            assertTrue(String(bytes.copyOfRange(0, 8), StandardCharsets.US_ASCII).startsWith("%PDF-1."))
            ParcelFileDescriptor.open(outFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    assertTrue(renderer.pageCount >= 2)
                }
            }
        } finally {
            outFile.delete()
        }
    }
}
