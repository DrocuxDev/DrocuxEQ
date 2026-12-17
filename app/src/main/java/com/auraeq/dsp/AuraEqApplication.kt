package com.auraeq.dsp

import android.app.Application
import com.auraeq.dsp.audio.device.OutputDeviceMonitor
import com.auraeq.dsp.audio.engine.AudioEngineManager
import com.auraeq.dsp.audio.engine.AudioVisualizerManager
import com.auraeq.dsp.data.local.PresetDataStore
import com.auraeq.dsp.data.repository.PresetRepository

class AuraEqApplication : Application() {

    val audioEngineManager: AudioEngineManager by lazy {
        AudioEngineManager()
    }

    val audioVisualizerManager: AudioVisualizerManager by lazy {
        AudioVisualizerManager(this)
    }

    val outputDeviceMonitor: OutputDeviceMonitor by lazy {
        OutputDeviceMonitor(this)
    }

    private val presetDataStore: PresetDataStore by lazy {
        PresetDataStore(this)
    }

    val presetRepository: PresetRepository by lazy {
        PresetRepository(presetDataStore)
    }

    override fun onCreate() {
        super.onCreate()
        outputDeviceMonitor.start()
    }
}
