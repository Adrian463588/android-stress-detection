package com.stressdetector.mobile.visual.inference

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.stressdetector.mobile.visual.domain.VisualPoint
import kotlin.math.hypot
import kotlin.math.max

internal object FaceImageAligner {
    const val OUTPUT_SIZE = 224
    private const val ALIGN_SIZE = 256f
    private const val CROP_SCALE = OUTPUT_SIZE / ALIGN_SIZE

    private val IMAGENET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val IMAGENET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    // LibreFace FaceImageAligner MediaPipe eye & outer-mouth landmark indices.
    private val RIGHT_EYE_INDICES = listOf(33, 7, 163, 144, 145, 153, 154, 155, 133, 246, 161, 160, 159, 158, 157, 173)
    private val LEFT_EYE_INDICES = listOf(263, 249, 390, 373, 374, 380, 381, 382, 362, 466, 388, 387, 386, 385, 384, 398)
    private val MOUTH_OUTER_INDICES = listOf(
        61, 146, 91, 181, 84, 17, 314, 405, 321, 375, 291,
        185, 40, 39, 37, 0, 267, 269, 270, 409
    )

    data class AlignmentQuad(
        val topLeft: VisualPoint,
        val bottomLeft: VisualPoint,
        val bottomRight: VisualPoint
    )

    fun computeAlignmentQuad(landmarks: List<NormalizedLandmark>, imageWidth: Int, imageHeight: Int): AlignmentQuad? {
        if (landmarks.size < 410 || imageWidth <= 0 || imageHeight <= 0) return null
        val leftPts = RIGHT_EYE_INDICES.mapNotNull { landmarks.getOrNull(it)?.toPx(imageWidth, imageHeight) }
        val rightPts = LEFT_EYE_INDICES.mapNotNull { landmarks.getOrNull(it)?.toPx(imageWidth, imageHeight) }
        val mouthPts = MOUTH_OUTER_INDICES.mapNotNull { landmarks.getOrNull(it)?.toPx(imageWidth, imageHeight) }
        if (leftPts.isEmpty() || rightPts.isEmpty() || mouthPts.isEmpty()) return null

        val eyeL = meanPoint(leftPts)
        val eyeR = meanPoint(rightPts)
        val eyeAvg = VisualPoint((eyeL.x + eyeR.x) * 0.5f, (eyeL.y + eyeR.y) * 0.5f)
        val eyeToEyeX = eyeR.x - eyeL.x
        val eyeToEyeY = eyeR.y - eyeL.y

        val minMouth = mouthPts.minBy { it.x }
        val maxMouth = mouthPts.maxBy { it.x }
        val mouthAvg = VisualPoint((minMouth.x + maxMouth.x) * 0.5f, (minMouth.y + maxMouth.y) * 0.5f)
        val eyeToMouthX = mouthAvg.x - eyeAvg.x
        val eyeToMouthY = mouthAvg.y - eyeAvg.y

        val x1x = eyeToEyeX - (-eyeToMouthY)
        val x1y = eyeToEyeY - eyeToMouthX
        val norm = hypot(x1x, x1y)
        if (!norm.isFinite() || norm < 4f) return null
        val x2x = x1x / norm
        val x2y = x1y / norm

        val scale = max(hypot(eyeToEyeX, eyeToEyeY) * 2.0f, hypot(eyeToMouthX, eyeToMouthY) * 1.8f)
        val x4x = x2x * scale * CROP_SCALE
        val x4y = x2y * scale * CROP_SCALE
        val yx = -x4y
        val yy = x4x
        val cx = eyeAvg.x + eyeToMouthX * 0.1f
        val cy = eyeAvg.y + eyeToMouthY * 0.1f

        return AlignmentQuad(
            topLeft = VisualPoint(cx - x4x - yx, cy - x4y - yy),
            bottomLeft = VisualPoint(cx - x4x + yx, cy - x4y + yy),
            bottomRight = VisualPoint(cx + x4x + yx, cy + x4y + yy)
        )
    }

    fun alignAndNormalize(
        source: Bitmap,
        landmarks: List<NormalizedLandmark>,
        rotationDegrees: Int,
        outPixels: IntArray,
        outNchw: FloatArray,
        scratchBitmap: Bitmap
    ): Boolean {
        val upright = if (rotationDegrees % 360 != 0) {
            val rot = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, rot, true)
        } else {
            source
        }
        try {
            val quad = computeAlignmentQuad(landmarks, upright.width, upright.height) ?: return false
            val srcPts = floatArrayOf(
                quad.topLeft.x, quad.topLeft.y,
                quad.bottomLeft.x, quad.bottomLeft.y,
                quad.bottomRight.x, quad.bottomRight.y
            )
            val dstSize = OUTPUT_SIZE.toFloat()
            val dstPts = floatArrayOf(
                0f, 0f,
                0f, dstSize,
                dstSize, dstSize
            )
            val matrix = Matrix()
            if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 3)) return false
            val canvas = Canvas(scratchBitmap)
            canvas.drawColor(0xFF000000.toInt())
            canvas.drawBitmap(upright, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            bitmapToNormalizedNchw(scratchBitmap, outPixels, outNchw)
            return true
        } finally {
            if (upright !== source && !upright.isRecycled) upright.recycle()
        }
    }

    fun bitmapToNormalizedNchw(bitmap: Bitmap, pixelBuffer: IntArray, nchwOutput: FloatArray) {
        require(bitmap.width == OUTPUT_SIZE && bitmap.height == OUTPUT_SIZE)
        val planeSize = OUTPUT_SIZE * OUTPUT_SIZE
        bitmap.getPixels(pixelBuffer, 0, OUTPUT_SIZE, 0, 0, OUTPUT_SIZE, OUTPUT_SIZE)
        for (i in 0 until planeSize) {
            val argb = pixelBuffer[i]
            val r = ((argb shr 16) and 0xFF) / 255.0f
            val g = ((argb shr 8) and 0xFF) / 255.0f
            val b = (argb and 0xFF) / 255.0f
            nchwOutput[i] = (r - IMAGENET_MEAN[0]) / IMAGENET_STD[0]
            nchwOutput[planeSize + i] = (g - IMAGENET_MEAN[1]) / IMAGENET_STD[1]
            nchwOutput[2 * planeSize + i] = (b - IMAGENET_MEAN[2]) / IMAGENET_STD[2]
        }
    }

    private fun NormalizedLandmark.toPx(w: Int, h: Int): VisualPoint = VisualPoint(x() * w, y() * h)

    private fun meanPoint(points: List<VisualPoint>): VisualPoint {
        var sx = 0f
        var sy = 0f
        points.forEach {
            sx += it.x
            sy += it.y
        }
        val n = points.size.toFloat()
        return VisualPoint(sx / n, sy / n)
    }
}
