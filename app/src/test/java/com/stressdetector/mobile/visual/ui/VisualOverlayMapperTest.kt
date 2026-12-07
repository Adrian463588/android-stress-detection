package com.stressdetector.mobile.visual.ui

import com.stressdetector.mobile.visual.domain.VisualPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VisualOverlayMapperTest {
    @Test
    fun fitCenterComputesExactPillarboxAndLetterboxViewports() {
        // Portrait 480x640 camera inside landscape 1550x1000 container -> pillarboxed horizontally.
        val pillar = VisualOverlayMapper.fitCenterViewport(1550f, 1000f, 480, 640)
        assertEquals(750f, pillar.drawWidth, 1e-3f)
        assertEquals(1000f, pillar.drawHeight, 1e-3f)
        assertEquals(400f, pillar.offsetX, 1e-3f)
        assertEquals(0f, pillar.offsetY, 1e-3f)

        // Landscape 1280x720 frame inside tall 720x1000 container -> letterboxed vertically.
        val letter = VisualOverlayMapper.fitCenterViewport(720f, 1000f, 1280, 720)
        assertEquals(720f, letter.drawWidth, 1e-3f)
        assertEquals(405f, letter.drawHeight, 1e-3f)
        assertEquals(0f, letter.offsetX, 1e-3f)
        assertEquals(297.5f, letter.offsetY, 1e-3f)
    }

    @Test
    fun mapsPointsAndTapRoiWithMirroringAndRejectsPillarboxTaps() {
        val vp = VisualOverlayMapper.fitCenterViewport(1550f, 1000f, 480, 640)
        val norm = VisualPoint(0.25f, 0.50f)

        // Back camera (unmirrored): x=0.25 -> 400 + 0.25 * 750 = 587.5
        val backCanvas = VisualOverlayMapper.mapPointToCanvas(norm, vp, mirrorHorizontal = false)
        assertEquals(587.5f, backCanvas.x, 1e-3f)
        assertEquals(500f, backCanvas.y, 1e-3f)
        val backRoundTrip = VisualOverlayMapper.mapCanvasToNormalized(backCanvas.x, backCanvas.y, vp, mirrorHorizontal = false)
        assertNotNull(backRoundTrip)
        assertEquals(0.25f, requireNotNull(backRoundTrip).x, 1e-4f)
        assertEquals(0.50f, backRoundTrip.y, 1e-4f)

        // Front camera (mirrored): x=0.25 -> 1 - 0.25 = 0.75 -> 400 + 0.75 * 750 = 962.5
        val frontCanvas = VisualOverlayMapper.mapPointToCanvas(norm, vp, mirrorHorizontal = true)
        assertEquals(962.5f, frontCanvas.x, 1e-3f)
        val frontRoundTrip = VisualOverlayMapper.mapCanvasToNormalized(frontCanvas.x, frontCanvas.y, vp, mirrorHorizontal = true)
        assertNotNull(frontRoundTrip)
        assertEquals(0.25f, requireNotNull(frontRoundTrip).x, 1e-4f)

        // Tap in left or right black pillarbox bar must return null.
        assertNull(VisualOverlayMapper.mapCanvasToNormalized(150f, 500f, vp, mirrorHorizontal = false))
        assertNull(VisualOverlayMapper.mapCanvasToNormalized(1400f, 500f, vp, mirrorHorizontal = true))
    }

    @Test
    fun fillCenterCropsSymmetricallyAndMapsNormalizedPointsAcross16x9And4x3() {
        // 16:9 image (1280x720) inside 4:3 container (800x600) -> FILL_CENTER scales by height (600/720 = 0.8333)
        // drawWidth = 1066.67, offsetX = -133.33, offsetY = 0
        val vp = VisualOverlayMapper.computeViewport(800f, 600f, 1280, 720, OverlayScaleMode.FILL_CENTER)
        assertEquals(600f, vp.drawHeight, 1e-2f)
        assertTrue(vp.drawWidth > 800f)
        assertTrue(vp.offsetX < 0f)

        val center = VisualOverlayMapper.mapPointToCanvas(VisualPoint(0.5f, 0.5f), vp, mirrorHorizontal = false)
        assertEquals(400f, center.x, 1e-2f)
        assertEquals(300f, center.y, 1e-2f)

        val tapBack = VisualOverlayMapper.mapCanvasToNormalized(400f, 300f, vp, mirrorHorizontal = true)
        assertNotNull(tapBack)
        assertEquals(0.5f, requireNotNull(tapBack).x, 1e-4f)
        assertEquals(0.5f, tapBack.y, 1e-4f)
    }

    private fun assertTrue(condition: Boolean) = org.junit.Assert.assertTrue(condition)
}
