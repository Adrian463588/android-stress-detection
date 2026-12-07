package com.stressdetector.mobile.visual

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Debug
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mediapipe.tasks.core.Delegate
import com.stressdetector.mobile.visual.domain.VisualConfig
import com.stressdetector.mobile.visual.domain.VisualFeature
import com.stressdetector.mobile.visual.domain.VisualQuality
import com.stressdetector.mobile.visual.domain.VisualRole
import com.stressdetector.mobile.visual.inference.VisualLandmarkers
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualRuntimeBenchmarkTest {
    @Test
    fun cpuReplaysPublicFixture() = replay(Delegate.CPU)

    @Test
    fun gpuReplaysPublicFixture() = replay(Delegate.GPU)

    private fun replay(delegate: Delegate) {
        val inst = InstrumentationRegistry.getInstrumentation()
        val config = VisualConfig(VisualRole.CLIENT, face = true, body = true)
        val source = runCatching {
            inst.context.assets.open("visual_fixture.jpg").use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
        assumeNotNull(source)
        val bitmap = requireNotNull(source).copy(Bitmap.Config.ARGB_8888, false)
        val thermal = inst.targetContext.getSystemService(PowerManager::class.java)
        val pssBefore = Debug.getPss()
        try {
            VisualLandmarkers(inst.targetContext, config, delegate, poseDecimationMs = 160L).use { runtime ->
                repeat(8) {
                    val warmupFrame = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    try {
                        runtime.analyze(warmupFrame, it * 50L, 0)
                    } finally {
                        if (!warmupFrame.isRecycled) warmupFrame.recycle()
                    }
                }
                val seen = mutableSetOf<VisualFeature>()
                var sawLibreFaceAus = false
                var sawMoveNetBackend = false
                val timesMs = DoubleArray(40) { index ->
                    val frameBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    try {
                        val before = SystemClock.elapsedRealtimeNanos()
                        val frame = runtime.analyze(frameBitmap, (index + 8) * 50L, 0)
                        val elapsed = (SystemClock.elapsedRealtimeNanos() - before) / 1_000_000.0
                        if (frame.quality == VisualQuality.VALID) {
                            seen += frame.values.keys
                            if (frame.liveAuIntensities.size == 12 && frame.auBackendLabel.contains("LibreFace")) {
                                sawLibreFaceAus = true
                            }
                            if (frame.poseRan && frame.poseBackendLabel.contains("MoveNet")) {
                                sawMoveNetBackend = true
                            }
                        }
                        elapsed
                    } finally {
                        if (!frameBitmap.isRecycled) frameBitmap.recycle()
                    }
                }.sortedArray()
                val pssDeltaKb = Debug.getPss() - pssBefore
                val bundle = android.os.Bundle().apply {
                    putString(
                        "visual_benchmark",
                        listOf(
                            "libreface2_movenet_shared", delegate.name, "public_static_replay", timesMs.size,
                            percentile(timesMs, 0.50), percentile(timesMs, 0.95),
                            1_000.0 / timesMs.average(), pssDeltaKb, thermal.currentThermalStatus
                        ).joinToString(",")
                    )
                }
                inst.sendStatus(0, bundle)
                assertTrue("LibreFace 2.0 INT8 ONNX must emit 12 real AU intensities", sawLibreFaceAus)
                assertTrue("MoveNet LiteRT must execute for pose frames", sawMoveNetBackend)
                if (delegate == Delegate.CPU) {
                    assertTrue("CPU PSS delta ${pssDeltaKb}KB must stay <= 150MB", pssDeltaKb <= 150 * 1024L)
                }
                assertTrue("The fixture must exercise facial landmarks", VisualFeature.BROW_MOVEMENT in seen)
                assertTrue("The fixture must exercise horizontal gaze proxy", VisualFeature.GAZE_HORIZONTAL in seen)
                assertTrue("The fixture must exercise 3D head pose", VisualFeature.HEAD_YAW in seen)
                assertTrue("The fixture must exercise pose shoulder tilt", VisualFeature.SHOULDER_TILT in seen)
                assertTrue("The fixture must exercise pose shoulder elevation", VisualFeature.SHOULDER_ELEVATION in seen)
                assertTrue("The fixture must exercise body orientation", VisualFeature.BODY_ORIENTATION in seen)
                val dark = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
                val emptyScene = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply {
                    for (y in 0 until height) {
                        for (x in 0 until width) {
                            val v = if ((x / 2 + y / 4) % 2 == 0) 0xFF708090.toInt() else 0xFFD0E0F0.toInt()
                            setPixel(x, y, v)
                        }
                    }
                }
                try {
                    val darkResult = runtime.analyze(dark, 48 * 50L, 0)
                    assertEquals(VisualQuality.OBSCURED, darkResult.quality)
                    assertTrue(darkResult.liveAuIntensities.isEmpty())
                    assertTrue(darkResult.liveAuPresences.isEmpty())
                    assertTrue(darkResult.values.isEmpty())
                    val emptyResult = runtime.analyze(emptyScene, 49 * 50L, 0)
                    assertEquals(VisualQuality.NO_TARGET, emptyResult.quality)
                    assertTrue(emptyResult.liveAuIntensities.isEmpty())
                    assertTrue(emptyResult.liveAuPresences.isEmpty())
                    assertTrue(emptyResult.values.isEmpty())
                } finally {
                    if (!dark.isRecycled) dark.recycle()
                    if (!emptyScene.isRecycled) emptyScene.recycle()
                }
            }
        } finally {
            if (!source.isRecycled) source.recycle()
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun percentile(sorted: DoubleArray, probability: Double): Double =
        sorted[(ceil(probability * sorted.size).toInt() - 1).coerceIn(sorted.indices)]
}
