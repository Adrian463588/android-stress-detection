package com.stressdetector.mobile.visual.capture

import android.hardware.camera2.CameraCharacteristics
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import com.stressdetector.mobile.visual.domain.VisualLens
import com.stressdetector.mobile.visual.domain.VisualPolicy

data class CameraCapabilitySnapshot(
    val lens: VisualLens,
    val maxStandardFps: Int,
    val maxHighSpeedFps: Int,
    val realtimeClock: Boolean,
    val supportsHighSpeedSpotting: Boolean
)

internal object CaptureCapabilityProbe {
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun probe(cameraInfo: CameraInfo, lens: VisualLens): CameraCapabilitySnapshot {
        val c2 = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull()
        val standardFps = runCatching {
            c2?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.maxOfOrNull { it.upper }
        }.getOrNull() ?: 30
        val highSpeedFps = runCatching {
            c2?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.highSpeedVideoFpsRanges
                ?.maxOfOrNull { it.upper }
        }.getOrNull() ?: standardFps
        val source = runCatching {
            c2?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
        }.getOrNull()
        val realtime = source == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
        val supported = VisualPolicy.HIGH_FPS_SPOTTING_ENABLED && highSpeedFps >= 60
        return CameraCapabilitySnapshot(
            lens = lens,
            maxStandardFps = standardFps,
            maxHighSpeedFps = maxOf(standardFps, highSpeedFps),
            realtimeClock = realtime,
            supportsHighSpeedSpotting = supported
        )
    }
}
