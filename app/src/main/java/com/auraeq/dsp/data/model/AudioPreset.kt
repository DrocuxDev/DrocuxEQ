package com.auraeq.dsp.data.model

import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec

data class AudioPreset(
    val id: String,
    val name: String,
    val isFactory: Boolean,
    val bandGainsDb: List<Float>,
    val effects: DspEffectsState
)

data class DeviceCustomSnapshot(
    val bandGainsDb: List<Float>,
    val effects: DspEffectsState
)

object FactoryPresets {

    const val CUSTOM_SNAPSHOT_ID = "__custom_device_snapshot__"

    val FLAT = AudioPreset(
        id = "factory_flat",
        name = "Plano",
        isFactory = true,
        bandGainsDb = EqBandSpec.flatGains(),
        effects = DspEffectsState()
    )

    val FXSOUND_GENERAL = AudioPreset(
        id = "factory_fxsound_general",
        name = "FxSound General",
        isFactory = true,
        bandGainsDb = listOf(
            1.5f, 2.4f, 3.2f, 3.8f, 4.0f, 3.5f, 2.6f, 1.5f, 0.4f, -0.4f,
            -0.8f, -1.0f, -0.8f, -0.4f, 0.0f, 0.3f, 0.6f, 1.0f, 1.4f, 1.8f,
            2.2f, 2.6f, 3.0f, 3.2f, 3.0f, 2.6f, 2.4f, 2.6f, 2.4f, 2.0f, 1.2f
        ),
        effects = DspEffectsState(
            bassBoost = 4.5f,
            dynamicBoost = 4.5f,
            clarity = 5.0f,
            ambience = 2.5f,
            surround = 3.5f
        )
    )

    val BASS_AND_PUNCH = AudioPreset(
        id = "factory_bass_punch",
        name = "Bass & Punch",
        isFactory = true,
        bandGainsDb = listOf(
            2.5f, 3.6f, 4.8f, 5.8f, 6.4f, 6.0f, 5.0f, 3.6f, 1.8f, 0.2f,
            -0.8f, -1.2f, -1.0f, -0.6f, -0.2f, 0.0f, 0.2f, 0.5f, 0.8f, 1.1f,
            1.4f, 1.8f, 2.2f, 2.5f, 2.6f, 2.3f, 1.9f, 1.6f, 1.2f, 0.8f, 0.4f
        ),
        effects = DspEffectsState(
            bassBoost = 6.0f,
            dynamicBoost = 4.5f,
            clarity = 3.2f,
            ambience = 1.5f,
            surround = 2.0f
        )
    )

    val VOCAL_CLARITY = AudioPreset(
        id = "factory_vocal_clarity",
        name = "Vocal / Claridad",
        isFactory = true,
        bandGainsDb = listOf(
            -2.5f, -2.2f, -2.0f, -1.5f, -1.2f, -0.8f, -0.5f, -0.5f, -0.8f, -1.2f,
            -1.5f, -1.5f, -1.2f, -0.6f, 0.0f, 0.8f, 1.4f, 2.0f, 2.6f, 3.2f,
            3.8f, 4.2f, 4.6f, 4.4f, 3.8f, 3.0f, 2.4f, 1.8f, 1.2f, 0.8f, 0.4f
        ),
        effects = DspEffectsState(
            bassBoost = 1.5f,
            dynamicBoost = 3.0f,
            clarity = 6.0f,
            ambience = 1.5f,
            surround = 1.5f
        )
    )

    val CINEMA_SURROUND = AudioPreset(
        id = "factory_cinema_surround",
        name = "Cine / Envolvente",
        isFactory = true,
        bandGainsDb = listOf(
            3.5f, 4.6f, 5.2f, 5.0f, 4.4f, 3.5f, 2.4f, 1.4f, 0.4f, -0.3f,
            -0.8f, -1.0f, -0.8f, -0.3f, 0.2f, 0.7f, 1.2f, 1.6f, 2.0f, 2.4f,
            2.8f, 3.0f, 3.0f, 2.7f, 2.4f, 2.2f, 2.5f, 2.8f, 2.5f, 2.0f, 1.4f
        ),
        effects = DspEffectsState(
            bassBoost = 5.0f,
            dynamicBoost = 5.0f,
            clarity = 4.0f,
            ambience = 5.0f,
            surround = 7.0f
        )
    )

    val GAMING_FOOTSTEPS = AudioPreset(
        id = "factory_gaming_footsteps",
        name = "Gaming / Pasos",
        isFactory = true,
        bandGainsDb = listOf(
            -4.5f, -4.5f, -4.0f, -3.5f, -3.0f, -2.5f, -2.0f, -1.8f, -1.5f, -1.0f,
            -0.5f, 0.0f, 0.4f, 0.8f, 1.2f, 1.6f, 2.0f, 2.6f, 3.2f, 3.8f,
            4.4f, 5.0f, 5.4f, 5.6f, 5.2f, 4.6f, 3.6f, 2.6f, 1.6f, 1.0f, 0.5f
        ),
        effects = DspEffectsState(
            bassBoost = 0.5f,
            dynamicBoost = 5.5f,
            clarity = 7.0f,
            ambience = 1.0f,
            surround = 6.0f
        )
    )

    val ALL: List<AudioPreset> = listOf(
        FLAT,
        FXSOUND_GENERAL,
        BASS_AND_PUNCH,
        VOCAL_CLARITY,
        CINEMA_SURROUND,
        GAMING_FOOTSTEPS
    )
}
