package com.stressdetector.mobile.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ClinicalSwitchContrastTest {
    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = maxOf(foreground.luminance(), background.luminance()).toDouble()
        val l2 = minOf(foreground.luminance(), background.luminance()).toDouble()
        return (l1 + 0.05) / (l2 + 0.05)
    }

    @Test
    fun darkAndLightSwitchColorsMeetWcagAaMinimumContrast() {
        val darkThumbToTrack = contrastRatio(ClinicalSwitchPalette.DarkUncheckedThumb, ClinicalSwitchPalette.DarkUncheckedTrack)
        val darkBorderToSurface = contrastRatio(ClinicalSwitchPalette.DarkUncheckedBorder, AppPalette.Surface)
        val darkChecked = contrastRatio(ClinicalSwitchPalette.DarkCheckedThumb, ClinicalSwitchPalette.DarkCheckedTrack)

        assertTrue("Dark unchecked thumb contrast=$darkThumbToTrack", darkThumbToTrack >= 4.5)
        assertTrue("Dark unchecked border contrast=$darkBorderToSurface", darkBorderToSurface >= 4.5)
        assertTrue("Dark checked contrast=$darkChecked", darkChecked >= 4.5)

        val lightSurface = Color(0xFFFFFFFF)
        val lightThumbToTrack = contrastRatio(ClinicalSwitchPalette.LightUncheckedThumb, ClinicalSwitchPalette.LightUncheckedTrack)
        val lightBorderToSurface = contrastRatio(ClinicalSwitchPalette.LightUncheckedBorder, lightSurface)
        val lightChecked = contrastRatio(ClinicalSwitchPalette.LightCheckedThumb, ClinicalSwitchPalette.LightCheckedTrack)

        assertTrue("Light unchecked thumb contrast=$lightThumbToTrack", lightThumbToTrack >= 4.5)
        assertTrue("Light unchecked border contrast=$lightBorderToSurface", lightBorderToSurface >= 4.5)
        assertTrue("Light checked contrast=$lightChecked", lightChecked >= 4.5)
    }
}
