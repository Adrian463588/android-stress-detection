package com.stressdetector.mobile.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeContrastTest {
    @Test
    fun lightAndDarkTokensMeetWcagContrastGuidelines() {
        val darkBg = Color(0xFF0B121A)
        val darkSurface = Color(0xFF151F29)
        val darkPrimaryContainer = Color(0xFF173F3A)
        val darkOnPrimaryContainer = Color(0xFFA9EFE0)

        assertTrue(contrastRatio(AppPalette.TextPrimary, darkBg) >= 4.5)
        assertTrue(contrastRatio(AppPalette.TextPrimary, darkSurface) >= 4.5)
        assertTrue(contrastRatio(AppPalette.TextSecondary, darkSurface) >= 4.5)
        assertTrue(contrastRatio(AppPalette.Primary, darkSurface) >= 4.5)
        assertTrue(contrastRatio(AppPalette.Secondary, darkSurface) >= 4.5)
        assertTrue(contrastRatio(AppPalette.Error, darkSurface) >= 4.5)
        assertTrue(contrastRatio(Color(0xFF062620), AppPalette.Primary) >= 4.5)
        assertTrue(contrastRatio(darkOnPrimaryContainer, darkPrimaryContainer) >= 4.5)
        assertTrue(contrastRatio(DarkClinicalColors.prv, darkSurface) >= 4.5)
        assertTrue(contrastRatio(DarkClinicalColors.thermal, darkSurface) >= 4.5)

        val lightBg = Color(0xFFF7F9FA)
        val lightSurface = Color(0xFFFFFFFF)
        val lightPrimary = Color(0xFF087F70)
        val lightPrimaryContainer = Color(0xFFCFECE7)
        val lightOnPrimaryContainer = Color(0xFF064E45)
        val lightTextPrimary = Color(0xFF14242D)
        val lightTextMuted = Color(0xFF4B5D68)

        assertTrue(contrastRatio(lightTextPrimary, lightBg) >= 4.5)
        assertTrue(contrastRatio(lightTextPrimary, lightSurface) >= 4.5)
        assertTrue(contrastRatio(lightTextMuted, lightBg) >= 4.5)
        assertTrue(contrastRatio(lightTextMuted, lightSurface) >= 4.5)
        assertTrue(contrastRatio(lightPrimary, lightBg) >= 4.5)
        assertTrue(contrastRatio(lightPrimary, lightSurface) >= 4.5)
        assertTrue(contrastRatio(Color(0xFFFFFFFF), lightPrimary) >= 4.5)
        assertTrue(contrastRatio(lightOnPrimaryContainer, lightPrimaryContainer) >= 4.5)

        assertTrue(contrastRatio(LightClinicalColors.physiological, lightSurface) >= 4.5)
        assertTrue(contrastRatio(LightClinicalColors.acoustic, lightSurface) >= 4.5)
        assertTrue(contrastRatio(LightClinicalColors.prv, lightSurface) >= 4.5)
        assertTrue(contrastRatio(LightClinicalColors.marker, lightSurface) >= 4.5)
        assertTrue(contrastRatio(LightClinicalColors.thermal, lightSurface) >= 4.5)
        assertTrue(contrastRatio(LightClinicalColors.recording, lightSurface) >= 4.5)

        assertTrue(contrastRatio(LightClinicalColors.physiologicalChart, lightSurface) >= 3.0)
        assertTrue(contrastRatio(LightClinicalColors.acousticChart, lightSurface) >= 3.0)
        assertTrue(contrastRatio(LightClinicalColors.prvChart, lightSurface) >= 3.0)
        assertTrue(contrastRatio(LightClinicalColors.thermalChart, lightSurface) >= 3.0)

        // Layered container surfaces & disabled CTA states (>= 4.5 text, >= 3.0 disabled)
        val darkContainerLow = Color(0xFF101924)
        val darkContainerHigh = Color(0xFF1E2C3A)
        val lightContainerLow = Color(0xFFF3F6F8)
        val lightContainerHigh = Color(0xFFE3EAEF)
        assertTrue(contrastRatio(AppPalette.TextPrimary, darkContainerLow) >= 4.5)
        assertTrue(contrastRatio(AppPalette.TextSecondary, darkContainerLow) >= 4.5)
        assertTrue(contrastRatio(AppPalette.TextSecondary, darkContainerHigh) >= 3.0)
        assertTrue(contrastRatio(lightTextPrimary, lightContainerLow) >= 4.5)
        assertTrue(contrastRatio(lightTextMuted, lightContainerLow) >= 4.5)
        assertTrue(contrastRatio(lightTextMuted, lightContainerHigh) >= 3.0)
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val foregroundLuminance = relativeLuminance(foreground)
        val backgroundLuminance = relativeLuminance(background)
        val lighter = maxOf(foregroundLuminance, backgroundLuminance)
        val darker = minOf(foregroundLuminance, backgroundLuminance)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }

        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }
}
