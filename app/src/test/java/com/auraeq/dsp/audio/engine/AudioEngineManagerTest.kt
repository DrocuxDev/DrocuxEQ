package com.auraeq.dsp.audio.engine

import com.auraeq.dsp.audio.model.AudioEngineState
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.data.model.FactoryPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEngineManagerTest {

    @Test
    fun `setBandGain and setBandGainsBatch clamp values, sanitize NaN, and switch preset to custom`() {
        val manager = AudioEngineManager()
        manager.applyPreset(
            bandGainsDb = FactoryPresets.BASS_AND_PUNCH.bandGainsDb,
            effects = FactoryPresets.BASS_AND_PUNCH.effects,
            presetId = FactoryPresets.BASS_AND_PUNCH.id,
            presetName = FactoryPresets.BASS_AND_PUNCH.name
        )
        assertEquals(FactoryPresets.BASS_AND_PUNCH.id, manager.state.value.activePresetId)

        manager.setBandGain(0, 25f)
        assertEquals(EqBandSpec.MAX_GAIN_DB, manager.state.value.bandGainsDb[0], 0.001f)
        assertEquals(AudioEngineState.CUSTOM_PRESET_ID, manager.state.value.activePresetId)
        assertEquals(AudioEngineState.CUSTOM_PRESET_NAME, manager.state.value.activePresetName)

        manager.setBandGainsBatch(
            mapOf(
                1 to -25f,
                2 to Float.NaN,
                3 to Float.POSITIVE_INFINITY,
                4 to 6.5f
            )
        )
        val gains = manager.state.value.bandGainsDb
        assertEquals(EqBandSpec.MIN_GAIN_DB, gains[1], 0.001f)
        assertEquals(0f, gains[2], 0.001f)
        assertEquals(0f, gains[3], 0.001f)
        assertEquals(6.5f, gains[4], 0.001f)
    }

    @Test
    fun `effect setters sanitize NaN and clamp to range 0 to 10`() {
        val manager = AudioEngineManager()
        manager.setBassBoost(15f)
        manager.setDynamicBoost(-3f)
        manager.setClarity(Float.NaN)
        manager.setAmbience(4.2f)
        manager.setSurround(Float.NEGATIVE_INFINITY)

        val fx = manager.state.value.effects
        assertEquals(10f, fx.bassBoost, 0.001f)
        assertEquals(0f, fx.dynamicBoost, 0.001f)
        assertEquals(0f, fx.clarity, 0.001f)
        assertEquals(4.2f, fx.ambience, 0.001f)
        assertEquals(0f, fx.surround, 0.001f)
    }

    @Test
    fun `isEffectivelyEnabled reflects service running and master toggle`() {
        val manager = AudioEngineManager()
        assertFalse(manager.state.value.isEffectivelyEnabled)

        manager.setEnabled(true)
        assertFalse("Must stay false while service is stopped", manager.state.value.isEffectivelyEnabled)

        manager.releaseAll()
        assertFalse(manager.state.value.isServiceRunning)
    }

    @Test
    fun `audio sessions ignore invalid or global session ids`() {
        val manager = AudioEngineManager()
        manager.onAudioSessionOpened(0, "com.example.global")
        manager.onAudioSessionOpened(-1, "com.example.invalid")
        assertTrue(manager.state.value.activeSessions.isEmpty())

        manager.onAudioSessionOpened(42, "com.spotify.music")
        assertEquals(1, manager.state.value.activeSessions.size)
        assertEquals(42, manager.state.value.activeSessions.first().sessionId)

        manager.onAudioSessionClosed(42, "com.spotify.music")
        assertTrue(manager.state.value.activeSessions.isEmpty())
    }

    @Test
    fun `setActivePresetMetadata updates preset id and name without altering bands`() {
        val manager = AudioEngineManager()
        val customBands = List(EqBandSpec.BAND_COUNT) { 3.0f }
        manager.applyPreset(customBands, DspEffectsState(bassBoost = 2f))
        manager.setActivePresetMetadata("custom_123", "Mi Preset")

        assertEquals("custom_123", manager.state.value.activePresetId)
        assertEquals("Mi Preset", manager.state.value.activePresetName)
        assertEquals(3.0f, manager.state.value.bandGainsDb[10], 0.001f)
    }

    @Test
    fun `ambience, surround, and output headphone flag update cleanly`() {
        val manager = AudioEngineManager()
        manager.applyPreset(
            bandGainsDb = FactoryPresets.FXSOUND_GENERAL.bandGainsDb,
            effects = FactoryPresets.FXSOUND_GENERAL.effects,
            presetId = FactoryPresets.FXSOUND_GENERAL.id,
            presetName = FactoryPresets.FXSOUND_GENERAL.name
        )
        assertEquals(FactoryPresets.FXSOUND_GENERAL.id, manager.state.value.activePresetId)

        manager.setAmbience(8.5f)
        assertEquals(8.5f, manager.state.value.effects.ambience, 0.001f)
        assertEquals(AudioEngineState.CUSTOM_PRESET_ID, manager.state.value.activePresetId)

        manager.setSurround(9.2f)
        assertEquals(9.2f, manager.state.value.effects.surround, 0.001f)

        manager.setOutputIsHeadphone(false)
        manager.setOutputIsHeadphone(true)
    }
}
