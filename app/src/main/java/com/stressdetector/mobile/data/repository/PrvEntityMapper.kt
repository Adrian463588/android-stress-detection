package com.stressdetector.mobile.data.repository

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.stressdetector.mobile.data.db.PrvAnalysisEntity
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

internal object PrvEntityMapper {
    private val gson = Gson()

    fun toEntity(report: DetailedPrvReport, sessionId: String, createdAtMillis: Long = System.currentTimeMillis()): PrvAnalysisEntity {
        val analysisId = "$sessionId:${report.channel.name}:${report.windowKind.name}:" +
            "${report.rangeStartElapsedMs}-${report.rangeEndElapsedMs}"
        return PrvAnalysisEntity(
            analysisId = analysisId,
            sessionId = sessionId,
            channel = report.channel.name,
            windowKind = report.windowKind.name,
            windowLabel = report.windowLabel,
            rangeStartElapsedMs = report.rangeStartElapsedMs,
            rangeEndElapsedMs = report.rangeEndElapsedMs,
            windowSeconds = report.windowSeconds,
            isPreview = report.isPreview,
            algorithmVersion = report.algorithmVersion,
            meanHrBpm = report.meanHrBpm,
            medianHrBpm = report.medianHrBpm,
            meanPpiMs = report.meanPpiMs,
            medianPpiMs = report.medianPpiMs,
            rmssdMs = report.rmssdMs,
            sdnnMs = report.sdnnMs,
            pnn50Pct = report.pnn50Pct,
            sd1Ms = report.poincare?.sd1Ms,
            sd2Ms = report.poincare?.sd2Ms,
            sd2Sd1Ratio = report.poincare?.sd2Sd1Ratio,
            spectralStatus = report.spectral.status.name,
            spectralReason = report.spectral.reason,
            lfPowerMs2 = report.spectral.lfPowerMs2,
            hfPowerMs2 = report.spectral.hfPowerMs2,
            lfHfRatio = report.spectral.lfHfRatio,
            lfNormalizedNu = report.spectral.lfNormalizedNu,
            hfNormalizedNu = report.spectral.hfNormalizedNu,
            psdBinsJson = encodePsdBins(report.spectral.psdBins),
            poincarePointsJson = encodePoincarePoints(report.poincare?.points.orEmpty()),
            ppiSeriesJson = encodePpiSeries(report.ppiSeries),
            validIntervalCount = report.validIntervalCount,
            rejectedIntervalCount = report.rejectedIntervalCount,
            totalCandidateCount = report.totalCandidateCount,
            validCoveragePct = report.validCoveragePct,
            isQualityPassed = report.isQualityPassed,
            insufficiencyReason = report.insufficiencyReason,
            createdAtMillis = createdAtMillis
        )
    }

    fun toReport(entity: PrvAnalysisEntity): DetailedPrvReport? {
        val channel = PpgType.entries.firstOrNull { it.name == entity.channel || it.assetSuffix == entity.channel }
            ?: return null
        val kind = PrvWindowKind.entries.firstOrNull { it.name == entity.windowKind } ?: PrvWindowKind.FULL_SESSION
        val spectralStatus = SpectralStatus.entries.firstOrNull { it.name == entity.spectralStatus }
            ?: SpectralStatus.INSUFFICIENT_QUALITY
        val poincarePoints = decodePoincarePoints(entity.poincarePointsJson)
        val poincare = if (entity.sd1Ms != null && entity.sd2Ms != null) {
            PoincareMetrics(
                sd1Ms = entity.sd1Ms,
                sd2Ms = entity.sd2Ms,
                sd2Sd1Ratio = entity.sd2Sd1Ratio,
                pairCount = poincarePoints.size,
                points = poincarePoints
            )
        } else {
            null
        }
        return DetailedPrvReport(
            channel = channel,
            windowKind = kind,
            windowLabel = entity.windowLabel,
            rangeStartElapsedMs = entity.rangeStartElapsedMs,
            rangeEndElapsedMs = entity.rangeEndElapsedMs,
            windowSeconds = entity.windowSeconds,
            isPreview = entity.isPreview,
            algorithmVersion = entity.algorithmVersion.ifBlank { PRV_ALGORITHM_VERSION },
            meanHrBpm = entity.meanHrBpm,
            medianHrBpm = entity.medianHrBpm,
            meanPpiMs = entity.meanPpiMs,
            medianPpiMs = entity.medianPpiMs,
            rmssdMs = entity.rmssdMs,
            sdnnMs = entity.sdnnMs,
            pnn50Pct = entity.pnn50Pct,
            validIntervalCount = entity.validIntervalCount,
            rejectedIntervalCount = entity.rejectedIntervalCount,
            totalCandidateCount = entity.totalCandidateCount,
            validCoveragePct = entity.validCoveragePct,
            isQualityPassed = entity.isQualityPassed,
            insufficiencyReason = entity.insufficiencyReason,
            poincare = poincare,
            spectral = SpectralPrvResult(
                status = spectralStatus,
                reason = entity.spectralReason,
                lfPowerMs2 = entity.lfPowerMs2,
                hfPowerMs2 = entity.hfPowerMs2,
                lfHfRatio = entity.lfHfRatio,
                lfNormalizedNu = entity.lfNormalizedNu,
                hfNormalizedNu = entity.hfNormalizedNu,
                psdBins = decodePsdBins(entity.psdBinsJson)
            ),
            ppiSeries = decodePpiSeries(entity.ppiSeriesJson)
        )
    }

    private fun encodePsdBins(bins: List<PsdBin>): String {
        val outer = JsonArray()
        bins.forEach { bin ->
            outer.add(
                JsonArray().apply {
                    add(bin.frequencyHz)
                    add(bin.powerMs2PerHz)
                }
            )
        }
        return gson.toJson(outer)
    }

    private fun decodePsdBins(json: String): List<PsdBin> = runCatching {
        val arr = JsonParser.parseString(json).asJsonArray
        buildList(arr.size()) {
            arr.forEach { elem ->
                val tuple = elem.asJsonArray
                if (tuple.size() >= 2) {
                    add(PsdBin(frequencyHz = tuple[0].asFloat, powerMs2PerHz = tuple[1].asFloat))
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun encodePoincarePoints(points: List<PoincarePoint>): String {
        val outer = JsonArray()
        points.forEach { pt ->
            outer.add(
                JsonArray().apply {
                    add(pt.ppiNMs)
                    add(pt.ppiNextMs)
                    add(pt.startElapsedMs)
                }
            )
        }
        return gson.toJson(outer)
    }

    private fun decodePoincarePoints(json: String): List<PoincarePoint> = runCatching {
        val arr = JsonParser.parseString(json).asJsonArray
        buildList(arr.size()) {
            arr.forEach { elem ->
                val tuple = elem.asJsonArray
                if (tuple.size() >= 3) {
                    add(
                        PoincarePoint(
                            ppiNMs = tuple[0].asFloat,
                            ppiNextMs = tuple[1].asFloat,
                            startElapsedMs = tuple[2].asLong
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun encodePpiSeries(series: List<PpiIntervalSample>): String {
        val outer = JsonArray()
        series.forEach { sample ->
            outer.add(
                JsonArray().apply {
                    add(sample.peakIndex)
                    add(sample.startElapsedMs)
                    add(sample.endElapsedMs)
                    add(sample.ppiMs)
                    add(sample.hrBpm)
                    add(if (sample.isValid) 1 else 0)
                    add(if (sample.isAdjacentPairStart) 1 else 0)
                    add(sample.rejectionReason ?: "")
                }
            )
        }
        return gson.toJson(outer)
    }

    private fun decodePpiSeries(json: String): List<PpiIntervalSample> = runCatching {
        val arr = JsonParser.parseString(json).asJsonArray
        buildList(arr.size()) {
            arr.forEach { elem ->
                val tuple = elem.asJsonArray
                if (tuple.size() >= PPI_TUPLE_MIN_SIZE) {
                    val reason = tuple.getOrNull(7)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                    add(
                        PpiIntervalSample(
                            peakIndex = tuple[0].asInt,
                            startElapsedMs = tuple[1].asLong,
                            endElapsedMs = tuple[2].asLong,
                            ppiMs = tuple[3].asFloat,
                            hrBpm = tuple[4].asFloat,
                            isValid = tuple[5].asInt == 1,
                            isAdjacentPairStart = tuple[6].asInt == 1,
                            rejectionReason = reason
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun JsonArray.getOrNull(index: Int) = if (index in 0 until size()) get(index) else null

    private const val PPI_TUPLE_MIN_SIZE = 7
}
