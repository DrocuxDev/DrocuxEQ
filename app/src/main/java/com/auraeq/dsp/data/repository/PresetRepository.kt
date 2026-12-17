package com.auraeq.dsp.data.repository

import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.ProcessingMode
import com.auraeq.dsp.audio.model.VisualizerPalette
import com.auraeq.dsp.audio.model.VisualizerStyle
import com.auraeq.dsp.data.local.PersistedAudioConfig
import com.auraeq.dsp.data.local.PresetDataStore
import com.auraeq.dsp.data.model.AudioPreset
import com.auraeq.dsp.data.model.DeviceCustomSnapshot
import com.auraeq.dsp.data.model.FactoryPresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ResolvedDeviceProfile(
    val presetId: String,
    val displayName: String,
    val bandGainsDb: List<Float>,
    val effects: DspEffectsState
)

class PresetRepository(
    private val dataStore: PresetDataStore
) {
    val configFlow: Flow<PersistedAudioConfig> = dataStore.configFlow

    val allPresetsFlow: Flow<List<AudioPreset>> = configFlow.map { config ->
        FactoryPresets.ALL + config.customPresets
    }

    fun isFactoryPresetName(name: String): Boolean {
        val trimmed = name.trim()
        return FactoryPresets.ALL.any { it.name.equals(trimmed, ignoreCase = true) }
    }

    fun resolveProfileForDevice(
        deviceKey: String,
        config: PersistedAudioConfig
    ): ResolvedDeviceProfile {
        val boundId = config.devicePresetBindings[deviceKey]
        val allPresets = FactoryPresets.ALL + config.customPresets

        if (boundId == FactoryPresets.CUSTOM_SNAPSHOT_ID) {
            val snap = config.deviceCustomSnapshots[deviceKey]
            if (snap != null) {
                return ResolvedDeviceProfile(
                    presetId = FactoryPresets.CUSTOM_SNAPSHOT_ID,
                    displayName = "Personalizado",
                    bandGainsDb = snap.bandGainsDb,
                    effects = snap.effects
                )
            }
        }

        val matchedPreset = allPresets.firstOrNull { it.id == boundId } ?: FactoryPresets.FLAT
        return ResolvedDeviceProfile(
            presetId = matchedPreset.id,
            displayName = matchedPreset.name,
            bandGainsDb = matchedPreset.bandGainsDb,
            effects = matchedPreset.effects
        )
    }

    suspend fun saveCustomPreset(
        name: String,
        bandGainsDb: List<Float>,
        effects: DspEffectsState,
        bindToDeviceKey: String? = null
    ): AudioPreset = dataStore.upsertCustomPresetAtomic(
        name = name,
        bandGainsDb = bandGainsDb,
        effects = effects,
        bindToDeviceKey = bindToDeviceKey
    )

    suspend fun deleteCustomPreset(presetId: String): Boolean =
        dataStore.deleteCustomPresetAtomic(presetId)

    suspend fun bindPresetToDevice(deviceKey: String, presetId: String) {
        dataStore.updateDeviceBinding(deviceKey, presetId)
    }

    suspend fun saveDeviceCustomSnapshot(
        deviceKey: String,
        bandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        dataStore.saveDeviceCustomSnapshotAtomic(
            deviceKey = deviceKey,
            snapshot = DeviceCustomSnapshot(bandGainsDb, effects)
        )
    }

    suspend fun setProcessingMode(mode: ProcessingMode) = dataStore.setProcessingMode(mode)

    suspend fun setAutoSwitchByDevice(enabled: Boolean) = dataStore.setAutoSwitchByDevice(enabled)

    suspend fun setMasterEnabled(enabled: Boolean) = dataStore.setMasterEnabled(enabled)

    suspend fun setVisualizerStyle(style: VisualizerStyle) = dataStore.setVisualizerStyle(style)

    suspend fun setVisualizerPalette(palette: VisualizerPalette) = dataStore.setVisualizerPalette(palette)
}
