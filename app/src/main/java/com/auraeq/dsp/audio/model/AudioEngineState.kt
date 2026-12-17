package com.auraeq.dsp.audio.model

enum class ProcessingMode {
    /** Adjunta todos los efectos a audioSessionId = 0 (salida global del sistema). */
    GLOBAL,

    /** Adjunta efectos únicamente a sesiones abiertas por reproductores detectados. */
    PER_SESSION
}

/**
 * Los 5 efectos DSP dedicados, cada uno en escala continua de 0f a 10f.
 */
data class DspEffectsState(
    val bassBoost: Float = 0f,
    val dynamicBoost: Float = 0f,
    val clarity: Float = 0f,
    val ambience: Float = 0f,
    val surround: Float = 0f
)

data class ActiveAudioSession(
    val sessionId: Int,
    val packageName: String
)

enum class EngineHealth {
    IDLE,
    ACTIVE,
    DEGRADED,
    ERROR
}

data class AudioEngineState(
    val isServiceRunning: Boolean = false,
    val isEnabled: Boolean = true,
    val processingMode: ProcessingMode = ProcessingMode.GLOBAL,
    val bandGainsDb: List<Float> = EqBandSpec.flatGains(),
    val effects: DspEffectsState = DspEffectsState(),
    val activePresetId: String = DEFAULT_PRESET_ID,
    val activePresetName: String = DEFAULT_PRESET_NAME,
    val activeSessions: List<ActiveAudioSession> = emptyList(),
    val health: EngineHealth = EngineHealth.IDLE,
    val lastError: String? = null,
    val dspRoutingSummary: String = ""
) {
    val isEffectivelyEnabled: Boolean
        get() = isServiceRunning && isEnabled

    companion object {
        const val DEFAULT_PRESET_ID = "factory_flat"
        const val DEFAULT_PRESET_NAME = "Plano"
        const val CUSTOM_PRESET_ID = "__custom_device_snapshot__"
        const val CUSTOM_PRESET_NAME = "Personalizado"
    }
}
