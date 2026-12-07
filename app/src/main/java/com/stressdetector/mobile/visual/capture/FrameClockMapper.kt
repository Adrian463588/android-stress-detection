package com.stressdetector.mobile.visual.capture

internal data class VisualTimestamp(val elapsedNs: Long, val uncertaintyMs: Long)

internal class FrameClockMapper {
    private var lastRaw = Long.MIN_VALUE
    private var minimumOffset: Long? = null

    fun map(rawNs: Long, arrivalNs: Long, realtime: Boolean): VisualTimestamp? {
        if (rawNs <= 0L || rawNs <= lastRaw || arrivalNs <= 0L) return null
        if (realtime && rawNs > arrivalNs) return null
        lastRaw = rawNs
        if (realtime) return VisualTimestamp(rawNs, 1L)

        // Arrival supplies an offset bound. It cannot verify cross-device or cross-modal accuracy.
        val measuredOffset = arrivalNs - rawNs
        val floor = minOf(minimumOffset ?: measuredOffset, measuredOffset)
        minimumOffset = floor
        return VisualTimestamp(rawNs + floor, 101L + (measuredOffset - floor) / 1_000_000L)
    }
}
