package com.stressdetector.mobile.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialPpgDataTimeoutPolicyTest {

    @Test
    fun doesNotTimeoutBeforeThreshold() {
        assertFalse(
            InitialPpgDataTimeoutPolicy.hasTimedOutWithoutData(
                elapsedMillis = 19_999L,
                totalGreenSamples = 0,
                totalIrSamples = 0,
                totalRedSamples = 0
            )
        )
    }

    @Test
    fun timesOutAtThresholdWhenZeroSamplesReceived() {
        assertTrue(
            InitialPpgDataTimeoutPolicy.hasTimedOutWithoutData(
                elapsedMillis = 20_000L,
                totalGreenSamples = 0,
                totalIrSamples = 0,
                totalRedSamples = 0
            )
        )
    }

    @Test
    fun doesNotTimeoutOnceAnyChannelDeliversSamples() {
        assertFalse(
            InitialPpgDataTimeoutPolicy.hasTimedOutWithoutData(
                elapsedMillis = 25_000L,
                totalGreenSamples = 300,
                totalIrSamples = 0,
                totalRedSamples = 0
            )
        )
        assertFalse(
            InitialPpgDataTimeoutPolicy.hasTimedOutWithoutData(
                elapsedMillis = 25_000L,
                totalGreenSamples = 0,
                totalIrSamples = 300,
                totalRedSamples = 0
            )
        )
    }
}
