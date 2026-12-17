package com.auraeq.dsp.audio.model

import com.auraeq.dsp.data.model.FactoryPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqBandSpecTest {

    @Test
    fun `31 bands and cutoffs are strictly ascending and below Nyquist`() {
        assertEquals(31, EqBandSpec.BAND_COUNT)
        assertEquals(31, EqBandSpec.CENTER_FREQUENCIES_HZ.size)
        assertEquals(31, EqBandSpec.BAND_LABELS.size)
        assertEquals(31, EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ.size)

        for (i in 0 until EqBandSpec.BAND_COUNT - 1) {
            assertTrue(
                "PostEq cutoff $i must be strictly ascending",
                EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ[i] < EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ[i + 1]
            )
            assertTrue(
                "Center freq $i must fall below upper cutoff",
                EqBandSpec.CENTER_FREQUENCIES_HZ[i] <= EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ[i]
            )
        }
        assertTrue(
            "Highest cutoff must remain below 44.1kHz Nyquist (22050 Hz)",
            EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ.last() < 22_050f
        )
    }

    @Test
    fun `preEq has 16 bands and mbc has 4 bands with strictly ascending cutoffs`() {
        assertEquals(16, EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ.size)
        assertEquals(4, EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ.size)
        for (i in 0 until EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ.lastIndex) {
            assertTrue(
                EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ[i] < EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ[i + 1]
            )
        }
        for (i in 0 until EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ.lastIndex) {
            assertTrue(
                EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ[i] < EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ[i + 1]
            )
        }
    }

    @Test
    fun `all 6 factory presets have 31 valid gains within +-12 dB and valid effect ranges`() {
        assertEquals(-12f, EqBandSpec.MIN_GAIN_DB, 0.001f)
        assertEquals(12f, EqBandSpec.MAX_GAIN_DB, 0.001f)
        assertEquals(6, FactoryPresets.ALL.size)
        FactoryPresets.ALL.forEach { preset ->
            assertEquals("Preset ${preset.name} must have 31 bands", 31, preset.bandGainsDb.size)
            preset.bandGainsDb.forEach { gain ->
                assertTrue(gain in EqBandSpec.MIN_GAIN_DB..EqBandSpec.MAX_GAIN_DB)
            }
            with(preset.effects) {
                assertTrue(bassBoost in 0f..10f)
                assertTrue(dynamicBoost in 0f..10f)
                assertTrue(clarity in 0f..10f)
                assertTrue(ambience in 0f..10f)
                assertTrue(surround in 0f..10f)
            }
        }
    }
}
