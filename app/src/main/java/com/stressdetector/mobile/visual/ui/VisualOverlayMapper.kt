package com.stressdetector.mobile.visual.ui

import com.stressdetector.mobile.visual.domain.VisualPoint

internal enum class OverlayScaleMode { FIT_CENTER, FILL_CENTER }

internal data class OverlayViewport(val offsetX: Float, val offsetY: Float, val drawWidth: Float, val drawHeight: Float)

/** Maps normalized frame coordinates <-> Canvas pixels matching PreviewView FIT_CENTER / FILL_CENTER. */
internal object VisualOverlayMapper {
    fun computeViewport(
        canvasWidth: Float,
        canvasHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
        scaleMode: OverlayScaleMode = OverlayScaleMode.FIT_CENTER
    ): OverlayViewport {
        if (canvasWidth <= 0f || canvasHeight <= 0f) return OverlayViewport(0f, 0f, 0f, 0f)
        if (imageWidth <= 0 || imageHeight <= 0) return OverlayViewport(0f, 0f, canvasWidth, canvasHeight)
        val scaleX = canvasWidth / imageWidth.toFloat()
        val scaleY = canvasHeight / imageHeight.toFloat()
        val scale = when (scaleMode) {
            OverlayScaleMode.FIT_CENTER -> minOf(scaleX, scaleY)
            OverlayScaleMode.FILL_CENTER -> maxOf(scaleX, scaleY)
        }
        val drawWidth = imageWidth * scale
        val drawHeight = imageHeight * scale
        val offsetX = (canvasWidth - drawWidth) * 0.5f
        val offsetY = (canvasHeight - drawHeight) * 0.5f
        return OverlayViewport(offsetX, offsetY, drawWidth, drawHeight)
    }

    fun fitCenterViewport(canvasWidth: Float, canvasHeight: Float, imageWidth: Int, imageHeight: Int): OverlayViewport =
        computeViewport(canvasWidth, canvasHeight, imageWidth, imageHeight, OverlayScaleMode.FIT_CENTER)

    fun mapPointToCanvas(point: VisualPoint, viewport: OverlayViewport, mirrorHorizontal: Boolean): VisualPoint {
        val nx = (if (mirrorHorizontal) 1f - point.x else point.x).coerceIn(0f, 1f)
        val ny = point.y.coerceIn(0f, 1f)
        return VisualPoint(
            x = viewport.offsetX + nx * viewport.drawWidth,
            y = viewport.offsetY + ny * viewport.drawHeight
        )
    }

    fun mapCanvasToNormalized(canvasX: Float, canvasY: Float, viewport: OverlayViewport, mirrorHorizontal: Boolean): VisualPoint? {
        if (viewport.drawWidth <= 0f || viewport.drawHeight <= 0f) return null
        if (canvasX < viewport.offsetX || canvasX > viewport.offsetX + viewport.drawWidth) return null
        if (canvasY < viewport.offsetY || canvasY > viewport.offsetY + viewport.drawHeight) return null
        val u = ((canvasX - viewport.offsetX) / viewport.drawWidth).coerceIn(0f, 1f)
        val v = ((canvasY - viewport.offsetY) / viewport.drawHeight).coerceIn(0f, 1f)
        val x = if (mirrorHorizontal) 1f - u else u
        return VisualPoint(x, v)
    }
}
