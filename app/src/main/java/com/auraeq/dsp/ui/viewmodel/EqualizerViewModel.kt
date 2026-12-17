package com.auraeq.dsp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auraeq.dsp.audio.device.OutputDeviceMonitor
import com.auraeq.dsp.audio.engine.AudioEngineManager
import com.auraeq.dsp.audio.engine.AudioVisualizerManager
import com.auraeq.dsp.audio.model.AudioEngineState
import com.auraeq.dsp.audio.model.ConnectedOutputDevice
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.audio.model.ProcessingMode
import com.auraeq.dsp.audio.model.VisualizerPalette
import com.auraeq.dsp.audio.model.VisualizerStatus
import com.auraeq.dsp.audio.model.VisualizerStyle
import com.auraeq.dsp.data.model.AudioPreset
import com.auraeq.dsp.data.model.FactoryPresets
import com.auraeq.dsp.data.repository.PresetRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PortraitTab(val label: String) {
    EFFECTS("Efectos DSP"),
    EQUALIZER("EQ 31 Bandas")
}

data class EqualizerUiState(
    val engine: AudioEngineState = AudioEngineState(),
    val selectedTab: PortraitTab = PortraitTab.EFFECTS,
    val isFineScrollMode: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val autoSwitchByDevice: Boolean = true,
    val activePresetId: String = FactoryPresets.FLAT.id,
    val activePresetName: String = FactoryPresets.FLAT.name,
    val availablePresets: List<AudioPreset> = FactoryPresets.ALL,
    val connectedDevice: ConnectedOutputDevice = ConnectedOutputDevice(),
    val visualizerStyle: VisualizerStyle = VisualizerStyle.LED_REFLECTION,
    val visualizerPalette: VisualizerPalette = VisualizerPalette.RAINBOW,
    val visualizerStatus: VisualizerStatus = VisualizerStatus.PAUSED
)

class EqualizerViewModel(
    private val audioEngineManager: AudioEngineManager,
    private val audioVisualizerManager: AudioVisualizerManager,
    private val outputDeviceMonitor: OutputDeviceMonitor,
    private val presetRepository: PresetRepository,
    private val onEnsureServiceRunning: (forceEnable: Boolean) -> Unit
) : ViewModel() {

    private val localUiState = MutableStateFlow(LocalUiControls())
    private val isAppInForeground = MutableStateFlow(false)
    private val permissionRefreshTick = MutableStateFlow(0)
    private var snapshotSaveJob: Job? = null

    private data class VisualizerTrigger(
        val enabledByUser: Boolean,
        val inForeground: Boolean,
        val sessionId: Int?,
        val permissionTick: Int
    )

    init {
        viewModelScope.launch {
            combine(
                audioEngineManager.state,
                presetRepository.configFlow,
                isAppInForeground,
                permissionRefreshTick
            ) { engineState, config, inForeground, permTick ->
                val targetSessionId = when (engineState.processingMode) {
                    ProcessingMode.GLOBAL -> AudioEngineManager.GLOBAL_AUDIO_SESSION_ID
                    ProcessingMode.PER_SESSION -> engineState.activeSessions.lastOrNull()?.sessionId
                }
                VisualizerTrigger(
                    enabledByUser = config.visualizerStyle != VisualizerStyle.OFF,
                    inForeground = inForeground,
                    sessionId = targetSessionId,
                    permissionTick = permTick
                )
            }
                .distinctUntilChanged()
                .collect { trigger ->
                    audioVisualizerManager.updateConfiguration(
                        isEnabledByUser = trigger.enabledByUser,
                        isAppInForeground = trigger.inForeground,
                        sessionId = trigger.sessionId
                    )
                }
        }
    }

    val uiState: StateFlow<EqualizerUiState> = combine(
        audioEngineManager.state,
        outputDeviceMonitor.currentDevice,
        presetRepository.configFlow,
        audioVisualizerManager.status,
        localUiState
    ) { engineState, device, config, vizStatus, local ->
        val allPresets = FactoryPresets.ALL + config.customPresets

        EqualizerUiState(
            engine = engineState,
            selectedTab = local.selectedTab,
            isFineScrollMode = local.isFineScrollMode,
            isSettingsOpen = local.isSettingsOpen,
            isSavePresetDialogOpen = local.isSavePresetDialogOpen,
            autoSwitchByDevice = config.autoSwitchByDevice,
            activePresetId = engineState.activePresetId,
            activePresetName = engineState.activePresetName,
            availablePresets = allPresets,
            connectedDevice = device,
            visualizerStyle = config.visualizerStyle,
            visualizerPalette = config.visualizerPalette,
            visualizerStatus = vizStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EqualizerUiState(
            engine = audioEngineManager.state.value,
            connectedDevice = outputDeviceMonitor.currentDevice.value,
            visualizerStatus = audioVisualizerManager.status.value
        )
    )

    fun copyVisualizerTargets(dest: FloatArray) {
        audioVisualizerManager.copyTargetLevels(dest)
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground.value = inForeground
    }

    fun onRecordAudioPermissionResult() {
        permissionRefreshTick.update { it + 1 }
    }

    fun onSelectVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch {
            presetRepository.setVisualizerStyle(style)
        }
    }

    fun onSelectVisualizerPalette(palette: VisualizerPalette) {
        viewModelScope.launch {
            presetRepository.setVisualizerPalette(palette)
        }
    }

    fun onTogglePower() {
        val current = audioEngineManager.state.value
        val nextEnabled = if (!current.isServiceRunning) {
            audioEngineManager.setEnabled(true)
            onEnsureServiceRunning(true)
            true
        } else {
            audioEngineManager.toggleEnabled()
        }
        viewModelScope.launch {
            presetRepository.setMasterEnabled(nextEnabled)
        }
    }

    fun onSelectTab(tab: PortraitTab) {
        localUiState.update { it.copy(selectedTab = tab) }
    }

    fun onToggleFineScrollMode() {
        localUiState.update { it.copy(isFineScrollMode = !it.isFineScrollMode) }
    }

    fun onSetSettingsOpen(open: Boolean) {
        localUiState.update { it.copy(isSettingsOpen = open) }
    }

    fun onSetSavePresetDialogOpen(open: Boolean) {
        localUiState.update { it.copy(isSavePresetDialogOpen = open) }
    }

    fun onSelectProcessingMode(mode: ProcessingMode) {
        audioEngineManager.setProcessingMode(mode)
        viewModelScope.launch {
            presetRepository.setProcessingMode(mode)
        }
    }

    fun onToggleAutoSwitchByDevice(enabled: Boolean) {
        viewModelScope.launch {
            presetRepository.setAutoSwitchByDevice(enabled)
        }
    }

    fun onBassBoostChange(value: Float) {
        audioEngineManager.setBassBoost(value)
        scheduleCustomSnapshotPersistence()
    }

    fun onDynamicBoostChange(value: Float) {
        audioEngineManager.setDynamicBoost(value)
        scheduleCustomSnapshotPersistence()
    }

    fun onClarityChange(value: Float) {
        audioEngineManager.setClarity(value)
        scheduleCustomSnapshotPersistence()
    }

    fun onAmbienceChange(value: Float) {
        audioEngineManager.setAmbience(value)
        scheduleCustomSnapshotPersistence()
    }

    fun onSurroundChange(value: Float) {
        audioEngineManager.setSurround(value)
        scheduleCustomSnapshotPersistence()
    }

    fun onBandGainChange(bandIndex: Int, gainDb: Float) {
        audioEngineManager.setBandGain(bandIndex, gainDb)
        scheduleCustomSnapshotPersistence()
    }

    fun onEqBandsDrawn(updates: Map<Int, Float>) {
        if (updates.isEmpty()) return
        audioEngineManager.setBandGainsBatch(updates)
        scheduleCustomSnapshotPersistence()
    }

    fun onResetEqFlat() {
        audioEngineManager.setAllBandGains(EqBandSpec.flatGains())
        scheduleCustomSnapshotPersistence()
    }

    fun onResetEffects() {
        audioEngineManager.applyPreset(
            bandGainsDb = audioEngineManager.state.value.bandGainsDb,
            effects = DspEffectsState()
        )
        scheduleCustomSnapshotPersistence()
    }

    fun onSelectPreset(preset: AudioPreset) {
        snapshotSaveJob?.cancel()
        audioEngineManager.applyPreset(
            bandGainsDb = preset.bandGainsDb,
            effects = preset.effects,
            presetId = preset.id,
            presetName = preset.name
        )
        val deviceKey = outputDeviceMonitor.currentDevice.value.deviceKey
        viewModelScope.launch {
            presetRepository.bindPresetToDevice(deviceKey, preset.id)
        }
    }

    fun onSaveCustomPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || presetRepository.isFactoryPresetName(trimmed)) return

        snapshotSaveJob?.cancel()
        val engineSnapshot = audioEngineManager.state.value
        val deviceKey = outputDeviceMonitor.currentDevice.value.deviceKey

        viewModelScope.launch {
            val saved = presetRepository.saveCustomPreset(
                name = trimmed,
                bandGainsDb = engineSnapshot.bandGainsDb,
                effects = engineSnapshot.effects,
                bindToDeviceKey = deviceKey
            )
            audioEngineManager.setActivePresetMetadata(saved.id, saved.name)
            localUiState.update { it.copy(isSavePresetDialogOpen = false) }
        }
    }

    fun onDeleteCustomPreset(preset: AudioPreset) {
        if (preset.isFactory) return
        val deletingActive = preset.id == audioEngineManager.state.value.activePresetId
        viewModelScope.launch {
            presetRepository.deleteCustomPreset(preset.id)
            if (deletingActive) {
                audioEngineManager.applyPreset(
                    bandGainsDb = FactoryPresets.FLAT.bandGainsDb,
                    effects = FactoryPresets.FLAT.effects,
                    presetId = FactoryPresets.FLAT.id,
                    presetName = FactoryPresets.FLAT.name
                )
            }
        }
    }

    fun onBluetoothPermissionResult() {
        outputDeviceMonitor.refreshActiveDevice()
    }

    private fun scheduleCustomSnapshotPersistence() {
        snapshotSaveJob?.cancel()
        snapshotSaveJob = viewModelScope.launch {
            delay(400L)
            val currentEngine = audioEngineManager.state.value
            val deviceKey = outputDeviceMonitor.currentDevice.value.deviceKey
            presetRepository.saveDeviceCustomSnapshot(
                deviceKey = deviceKey,
                bandGainsDb = currentEngine.bandGainsDb,
                effects = currentEngine.effects
            )
        }
    }

    override fun onCleared() {
        audioVisualizerManager.release()
        super.onCleared()
    }

    private data class LocalUiControls(
        val selectedTab: PortraitTab = PortraitTab.EFFECTS,
        val isFineScrollMode: Boolean = false,
        val isSettingsOpen: Boolean = false,
        val isSavePresetDialogOpen: Boolean = false
    )

    class Factory(
        private val audioEngineManager: AudioEngineManager,
        private val audioVisualizerManager: AudioVisualizerManager,
        private val outputDeviceMonitor: OutputDeviceMonitor,
        private val presetRepository: PresetRepository,
        private val onEnsureServiceRunning: (forceEnable: Boolean) -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(EqualizerViewModel::class.java))
            return EqualizerViewModel(
                audioEngineManager = audioEngineManager,
                audioVisualizerManager = audioVisualizerManager,
                outputDeviceMonitor = outputDeviceMonitor,
                presetRepository = presetRepository,
                onEnsureServiceRunning = onEnsureServiceRunning
            ) as T
        }
    }
}
