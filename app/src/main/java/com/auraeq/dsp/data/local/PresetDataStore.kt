package com.auraeq.dsp.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.audio.model.ProcessingMode
import com.auraeq.dsp.audio.model.VisualizerPalette
import com.auraeq.dsp.audio.model.VisualizerStyle
import com.auraeq.dsp.data.model.AudioPreset
import com.auraeq.dsp.data.model.DeviceCustomSnapshot
import com.auraeq.dsp.data.model.FactoryPresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt

private val Context.auraEqDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aura_eq_dsp_prefs"
)

data class PersistedAudioConfig(
    val customPresets: List<AudioPreset> = emptyList(),
    val devicePresetBindings: Map<String, String> = emptyMap(),
    val deviceCustomSnapshots: Map<String, DeviceCustomSnapshot> = emptyMap(),
    val processingMode: ProcessingMode = ProcessingMode.GLOBAL,
    val autoSwitchByDevice: Boolean = true,
    val masterEnabled: Boolean = true,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.LED_REFLECTION,
    val visualizerPalette: VisualizerPalette = VisualizerPalette.RAINBOW
)

class PresetDataStore(context: Context) {

    private val dataStore = context.applicationContext.auraEqDataStore

    val configFlow: Flow<PersistedAudioConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            PersistedAudioConfig(
                customPresets = decodeCustomPresets(prefs[KEY_CUSTOM_PRESETS_JSON]),
                devicePresetBindings = decodeStringMap(prefs[KEY_DEVICE_BINDINGS_JSON]),
                deviceCustomSnapshots = decodeSnapshotsMap(prefs[KEY_DEVICE_SNAPSHOTS_JSON]),
                processingMode = runCatching {
                    ProcessingMode.valueOf(prefs[KEY_PROCESSING_MODE] ?: ProcessingMode.GLOBAL.name)
                }.getOrDefault(ProcessingMode.GLOBAL),
                autoSwitchByDevice = prefs[KEY_AUTO_SWITCH_DEVICE] ?: true,
                masterEnabled = prefs[KEY_MASTER_ENABLED] ?: true,
                visualizerStyle = runCatching {
                    VisualizerStyle.valueOf(
                        prefs[KEY_VISUALIZER_STYLE] ?: VisualizerStyle.LED_REFLECTION.name
                    )
                }.getOrDefault(VisualizerStyle.LED_REFLECTION),
                visualizerPalette = runCatching {
                    VisualizerPalette.valueOf(
                        prefs[KEY_VISUALIZER_PALETTE] ?: VisualizerPalette.RAINBOW.name
                    )
                }.getOrDefault(VisualizerPalette.RAINBOW)
            )
        }

    suspend fun upsertCustomPresetAtomic(
        name: String,
        bandGainsDb: List<Float>,
        effects: DspEffectsState,
        bindToDeviceKey: String?
    ): AudioPreset {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "El nombre del preset no puede estar vacío" }
        require(FactoryPresets.ALL.none { it.name.equals(trimmedName, ignoreCase = true) }) {
            "El nombre \"$trimmedName\" está reservado para un preset de fábrica"
        }

        lateinit var savedPreset: AudioPreset
        dataStore.edit { prefs ->
            val currentCustom = decodeCustomPresets(prefs[KEY_CUSTOM_PRESETS_JSON]).toMutableList()
            val existingIndex = currentCustom.indexOfFirst {
                it.name.equals(trimmedName, ignoreCase = true)
            }

            savedPreset = if (existingIndex >= 0) {
                currentCustom[existingIndex].copy(
                    name = trimmedName,
                    bandGainsDb = bandGainsDb,
                    effects = effects
                ).also { currentCustom[existingIndex] = it }
            } else {
                AudioPreset(
                    id = "custom_${UUID.randomUUID()}",
                    name = trimmedName,
                    isFactory = false,
                    bandGainsDb = bandGainsDb,
                    effects = effects
                ).also { currentCustom.add(it) }
            }

            prefs[KEY_CUSTOM_PRESETS_JSON] = encodeCustomPresets(currentCustom)

            if (bindToDeviceKey != null) {
                val bindings = decodeStringMap(prefs[KEY_DEVICE_BINDINGS_JSON]).toMutableMap()
                bindings[bindToDeviceKey] = savedPreset.id
                prefs[KEY_DEVICE_BINDINGS_JSON] = encodeStringMap(bindings)
            }
        }
        return savedPreset
    }

    suspend fun deleteCustomPresetAtomic(presetId: String): Boolean {
        var deleted = false
        dataStore.edit { prefs ->
            val currentCustom = decodeCustomPresets(prefs[KEY_CUSTOM_PRESETS_JSON])
            val filtered = currentCustom.filterNot { it.id == presetId && !it.isFactory }
            if (filtered.size == currentCustom.size) return@edit

            deleted = true
            prefs[KEY_CUSTOM_PRESETS_JSON] = encodeCustomPresets(filtered)
            val updatedBindings = decodeStringMap(prefs[KEY_DEVICE_BINDINGS_JSON])
                .filterValues { it != presetId }
            prefs[KEY_DEVICE_BINDINGS_JSON] = encodeStringMap(updatedBindings)
        }
        return deleted
    }

    suspend fun updateDeviceBinding(deviceKey: String, presetId: String) {
        dataStore.edit { prefs ->
            val current = decodeStringMap(prefs[KEY_DEVICE_BINDINGS_JSON]).toMutableMap()
            current[deviceKey] = presetId
            prefs[KEY_DEVICE_BINDINGS_JSON] = encodeStringMap(current)
        }
    }

    suspend fun saveDeviceCustomSnapshotAtomic(deviceKey: String, snapshot: DeviceCustomSnapshot) {
        dataStore.edit { prefs ->
            val snapshots = decodeSnapshotsMap(prefs[KEY_DEVICE_SNAPSHOTS_JSON]).toMutableMap()
            snapshots[deviceKey] = snapshot
            prefs[KEY_DEVICE_SNAPSHOTS_JSON] = encodeSnapshotsMap(snapshots)

            val bindings = decodeStringMap(prefs[KEY_DEVICE_BINDINGS_JSON]).toMutableMap()
            bindings[deviceKey] = FactoryPresets.CUSTOM_SNAPSHOT_ID
            prefs[KEY_DEVICE_BINDINGS_JSON] = encodeStringMap(bindings)
        }
    }

    suspend fun setProcessingMode(mode: ProcessingMode) {
        dataStore.edit { prefs ->
            prefs[KEY_PROCESSING_MODE] = mode.name
        }
    }

    suspend fun setAutoSwitchByDevice(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_SWITCH_DEVICE] = enabled
        }
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_MASTER_ENABLED] = enabled
        }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_VISUALIZER_STYLE] = style.name
        }
    }

    suspend fun setVisualizerPalette(palette: VisualizerPalette) {
        dataStore.edit { prefs ->
            prefs[KEY_VISUALIZER_PALETTE] = palette.name
        }
    }

    private fun encodeCustomPresets(presets: List<AudioPreset>): String {
        val array = JSONArray()
        presets.filter { !it.isFactory }.forEach { preset ->
            val obj = JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("bands", encodeFloatList(preset.bandGainsDb))
                put("effects", encodeEffects(preset.effects))
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeCustomPresets(raw: String?): List<AudioPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val bands = decodeFloatList(obj.optJSONArray("bands"))
                    val effects = decodeEffects(obj.optJSONObject("effects"))
                    add(
                        AudioPreset(
                            id = id,
                            name = name,
                            isFactory = false,
                            bandGainsDb = bands,
                            effects = effects
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optString(key))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeSnapshotsMap(map: Map<String, DeviceCustomSnapshot>): String {
        val obj = JSONObject()
        map.forEach { (deviceKey, snap) ->
            obj.put(
                deviceKey,
                JSONObject().apply {
                    put("bands", encodeFloatList(snap.bandGainsDb))
                    put("effects", encodeEffects(snap.effects))
                }
            )
        }
        return obj.toString()
    }

    private fun decodeSnapshotsMap(raw: String?): Map<String, DeviceCustomSnapshot> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = obj.optJSONObject(key) ?: continue
                    put(
                        key,
                        DeviceCustomSnapshot(
                            bandGainsDb = decodeFloatList(item.optJSONArray("bands")),
                            effects = decodeEffects(item.optJSONObject("effects"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeFloatList(values: List<Float>): JSONArray = JSONArray().apply {
        for (i in 0 until EqBandSpec.BAND_COUNT) {
            val v = values.getOrElse(i) { 0f }
            put((v * 10f).roundToInt() / 10.0)
        }
    }

    private fun decodeFloatList(array: JSONArray?): List<Float> {
        if (array == null) return EqBandSpec.flatGains()
        return List(EqBandSpec.BAND_COUNT) { idx ->
            if (idx < array.length()) {
                array.optDouble(idx, 0.0).toFloat()
                    .coerceIn(EqBandSpec.MIN_GAIN_DB, EqBandSpec.MAX_GAIN_DB)
            } else {
                0f
            }
        }
    }

    private fun encodeEffects(effects: DspEffectsState): JSONObject = JSONObject().apply {
        put("bass", (effects.bassBoost * 10f).roundToInt() / 10.0)
        put("dyn", (effects.dynamicBoost * 10f).roundToInt() / 10.0)
        put("clar", (effects.clarity * 10f).roundToInt() / 10.0)
        put("amb", (effects.ambience * 10f).roundToInt() / 10.0)
        put("sur", (effects.surround * 10f).roundToInt() / 10.0)
    }

    private fun decodeEffects(obj: JSONObject?): DspEffectsState {
        if (obj == null) return DspEffectsState()
        return DspEffectsState(
            bassBoost = obj.optDouble("bass", 0.0).toFloat().coerceIn(0f, 10f),
            dynamicBoost = obj.optDouble("dyn", 0.0).toFloat().coerceIn(0f, 10f),
            clarity = obj.optDouble("clar", 0.0).toFloat().coerceIn(0f, 10f),
            ambience = obj.optDouble("amb", 0.0).toFloat().coerceIn(0f, 10f),
            surround = obj.optDouble("sur", 0.0).toFloat().coerceIn(0f, 10f)
        )
    }

    companion object {
        private val KEY_CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
        private val KEY_DEVICE_BINDINGS_JSON = stringPreferencesKey("device_preset_bindings_json")
        private val KEY_DEVICE_SNAPSHOTS_JSON = stringPreferencesKey("device_custom_snapshots_json")
        private val KEY_PROCESSING_MODE = stringPreferencesKey("processing_mode")
        private val KEY_AUTO_SWITCH_DEVICE = booleanPreferencesKey("auto_switch_by_device")
        private val KEY_MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        private val KEY_VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        private val KEY_VISUALIZER_PALETTE = stringPreferencesKey("visualizer_palette")
    }
}
