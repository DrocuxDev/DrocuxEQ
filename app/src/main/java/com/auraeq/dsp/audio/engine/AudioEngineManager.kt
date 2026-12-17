package com.auraeq.dsp.audio.engine

import android.util.Log
import com.auraeq.dsp.audio.model.ActiveAudioSession
import com.auraeq.dsp.audio.model.AudioEngineState
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EngineHealth
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.audio.model.ProcessingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Orquestador principal del motor DSP.
 */
class AudioEngineManager {

    private val lock = ReentrantLock()

    private val _state = MutableStateFlow(AudioEngineState())
    val state: StateFlow<AudioEngineState> = _state.asStateFlow()

    private val trackedSessions = LinkedHashMap<Int, ActiveAudioSession>()
    private val attachedBundles = HashMap<Int, AudioEffectBundle>()

    private var isEngineStarted = false
    private var hasHydratedFromStorage = false
    private var isHeadphoneOutput = true

    fun isHydrated(): Boolean = lock.withLock { hasHydratedFromStorage }

    fun markHydrated() = lock.withLock {
        hasHydratedFromStorage = true
    }

    fun start() = lock.withLock {
        if (isEngineStarted) return
        isEngineStarted = true
        _state.update { it.copy(isServiceRunning = true) }
        rebuildAttachedBundlesLocked()
    }

    fun releaseAll() = lock.withLock {
        isEngineStarted = false
        detachAllBundlesLocked()
        _state.update {
            it.copy(
                isServiceRunning = false,
                health = EngineHealth.IDLE,
                lastError = null,
                dspRoutingSummary = ""
            )
        }
    }

    fun setEnabled(enabled: Boolean) = lock.withLock {
        val updated = _state.value.copy(isEnabled = enabled)
        _state.value = updated
        attachedBundles.values.forEach { bundle ->
            bundle.setMasterEnabled(enabled, updated.effects)
        }
    }

    fun toggleEnabled(): Boolean = lock.withLock {
        val next = !_state.value.isEnabled
        setEnabled(next)
        next
    }

    fun setProcessingMode(mode: ProcessingMode) = lock.withLock {
        if (_state.value.processingMode == mode) return
        _state.update { it.copy(processingMode = mode) }
        if (isEngineStarted) {
            rebuildAttachedBundlesLocked()
        }
    }

    fun setOutputIsHeadphone(isHeadphone: Boolean) = lock.withLock {
        if (isHeadphoneOutput == isHeadphone) return
        isHeadphoneOutput = isHeadphone
        val current = _state.value
        attachedBundles.values.forEach { bundle ->
            bundle.updateOutputDevice(
                isHeadphone = isHeadphone,
                masterEnabled = current.isEnabled,
                surroundLevel = current.effects.surround
            )
        }
        refreshHealthStateLocked()
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) = lock.withLock {
        if (bandIndex !in 0 until EqBandSpec.BAND_COUNT) return
        val clamped = sanitizeGain(gainDb)
        val currentGains = _state.value.bandGainsDb.toMutableList()
        if (currentGains[bandIndex] == clamped) return
        currentGains[bandIndex] = clamped

        val updated = _state.value.copy(
            bandGainsDb = currentGains,
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated

        attachedBundles.values.forEach { bundle ->
            bundle.applySinglePostEqBand(bandIndex, clamped, currentGains, updated.effects)
        }
    }

    fun setBandGainsBatch(updates: Map<Int, Float>) = lock.withLock {
        if (updates.isEmpty()) return
        val currentGains = _state.value.bandGainsDb.toMutableList()
        val sanitizedUpdates = LinkedHashMap<Int, Float>(updates.size)

        updates.forEach { (bandIndex, rawGain) ->
            if (bandIndex in 0 until EqBandSpec.BAND_COUNT) {
                val clamped = sanitizeGain(rawGain)
                if (currentGains[bandIndex] != clamped) {
                    currentGains[bandIndex] = clamped
                    sanitizedUpdates[bandIndex] = clamped
                }
            }
        }

        if (sanitizedUpdates.isEmpty()) return

        val updated = _state.value.copy(
            bandGainsDb = currentGains,
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated

        attachedBundles.values.forEach { bundle ->
            bundle.applyPostEqBandBatch(sanitizedUpdates, currentGains, updated.effects)
        }
    }

    fun setAllBandGains(gainsDb: List<Float>) = lock.withLock {
        require(gainsDb.size == EqBandSpec.BAND_COUNT) {
            "Se requieren exactamente ${EqBandSpec.BAND_COUNT} bandas, recibidas: ${gainsDb.size}"
        }
        val clamped = gainsDb.map(::sanitizeGain)
        val updated = _state.value.copy(
            bandGainsDb = clamped,
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated

        attachedBundles.values.forEach { bundle ->
            bundle.applyAllPostEqBands(clamped, updated.effects)
        }
    }

    fun setBassBoost(level: Float) = updateEffects {
        it.copy(bassBoost = sanitizeEffect(level))
    }

    fun setDynamicBoost(level: Float) = updateEffects {
        it.copy(dynamicBoost = sanitizeEffect(level))
    }

    fun setClarity(level: Float) = updateEffects {
        it.copy(clarity = sanitizeEffect(level))
    }

    fun setAmbience(level: Float) = lock.withLock {
        val clamped = sanitizeEffect(level)
        val current = _state.value
        if (clamped == current.effects.ambience) return
        val updated = current.copy(
            effects = current.effects.copy(ambience = clamped),
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated
        attachedBundles.values.forEach { bundle ->
            bundle.applyPreEqAndDynamics(updated.bandGainsDb, updated.effects)
            bundle.applyAmbience(updated.isEnabled, clamped)
        }
    }

    fun setSurround(level: Float) = lock.withLock {
        val clamped = sanitizeEffect(level)
        val current = _state.value
        if (clamped == current.effects.surround) return
        val updated = current.copy(
            effects = current.effects.copy(surround = clamped),
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated
        attachedBundles.values.forEach { bundle ->
            bundle.applyPreEqAndDynamics(updated.bandGainsDb, updated.effects)
            bundle.applySurround(updated.isEnabled, clamped)
        }
    }

    fun applyPreset(
        bandGainsDb: List<Float>,
        effects: DspEffectsState,
        presetId: String = AudioEngineState.CUSTOM_PRESET_ID,
        presetName: String = AudioEngineState.CUSTOM_PRESET_NAME
    ) = lock.withLock {
        require(bandGainsDb.size == EqBandSpec.BAND_COUNT)
        val clampedGains = bandGainsDb.map(::sanitizeGain)
        val clampedEffects = DspEffectsState(
            bassBoost = sanitizeEffect(effects.bassBoost),
            dynamicBoost = sanitizeEffect(effects.dynamicBoost),
            clarity = sanitizeEffect(effects.clarity),
            ambience = sanitizeEffect(effects.ambience),
            surround = sanitizeEffect(effects.surround)
        )
        val updated = _state.value.copy(
            bandGainsDb = clampedGains,
            effects = clampedEffects,
            activePresetId = presetId,
            activePresetName = presetName
        )
        _state.value = updated

        attachedBundles.values.forEach { bundle ->
            bundle.applyFullState(updated.isEnabled, updated.bandGainsDb, updated.effects)
        }
    }

    fun setActivePresetMetadata(presetId: String, presetName: String) = lock.withLock {
        _state.update {
            it.copy(
                activePresetId = presetId,
                activePresetName = presetName
            )
        }
    }

    fun onAudioSessionOpened(sessionId: Int, packageName: String) = lock.withLock {
        if (sessionId <= GLOBAL_AUDIO_SESSION_ID) return
        Log.d(TAG, "Sesión abierta: id=$sessionId, pkg=$packageName")

        trackedSessions[sessionId] = ActiveAudioSession(sessionId, packageName)
        syncTrackedSessionsStateLocked()

        if (isEngineStarted && _state.value.processingMode == ProcessingMode.PER_SESSION) {
            attachBundleLocked(sessionId)
            refreshHealthStateLocked()
        }
    }

    fun onAudioSessionClosed(sessionId: Int, packageName: String) = lock.withLock {
        if (sessionId <= GLOBAL_AUDIO_SESSION_ID) return
        Log.d(TAG, "Sesión cerrada: id=$sessionId, pkg=$packageName")

        trackedSessions.remove(sessionId)
        syncTrackedSessionsStateLocked()

        if (_state.value.processingMode == ProcessingMode.PER_SESSION) {
            attachedBundles.remove(sessionId)?.release()
            refreshHealthStateLocked()
        }
    }

    private fun updateEffects(transform: (DspEffectsState) -> DspEffectsState) = lock.withLock {
        val current = _state.value
        val nextEffects = transform(current.effects)
        if (nextEffects == current.effects) return
        val updated = current.copy(
            effects = nextEffects,
            activePresetId = AudioEngineState.CUSTOM_PRESET_ID,
            activePresetName = AudioEngineState.CUSTOM_PRESET_NAME
        )
        _state.value = updated

        attachedBundles.values.forEach { bundle ->
            bundle.applyPreEqAndDynamics(updated.bandGainsDb, updated.effects)
        }
    }

    private fun rebuildAttachedBundlesLocked() {
        detachAllBundlesLocked()
        when (_state.value.processingMode) {
            ProcessingMode.GLOBAL -> {
                attachBundleLocked(GLOBAL_AUDIO_SESSION_ID)
            }
            ProcessingMode.PER_SESSION -> {
                trackedSessions.keys.forEach { sessionId ->
                    attachBundleLocked(sessionId)
                }
            }
        }
        refreshHealthStateLocked()
    }

    private fun attachBundleLocked(sessionId: Int) {
        if (attachedBundles.containsKey(sessionId)) return

        val bundle = AudioEffectBundle(
            sessionId = sessionId,
            isHeadphoneOutput = isHeadphoneOutput
        )
        if (bundle.isInitialized) {
            val current = _state.value
            bundle.applyFullState(current.isEnabled, current.bandGainsDb, current.effects)
            attachedBundles[sessionId] = bundle
            Log.i(TAG, "Efectos DSP adjuntados a sessionId=$sessionId (${bundle.describeRouting()})")
        } else {
            bundle.release()
            _state.update {
                it.copy(
                    health = EngineHealth.ERROR,
                    lastError = bundle.initError,
                    dspRoutingSummary = ""
                )
            }
        }
    }

    private fun detachAllBundlesLocked() {
        attachedBundles.values.forEach { it.release() }
        attachedBundles.clear()
    }

    private fun syncTrackedSessionsStateLocked() {
        _state.update { it.copy(activeSessions = trackedSessions.values.toList()) }
    }

    private fun refreshHealthStateLocked() {
        if (!isEngineStarted) {
            _state.update { it.copy(health = EngineHealth.IDLE, dspRoutingSummary = "") }
            return
        }

        val bundles = attachedBundles.values
        val health = when {
            bundles.isEmpty() && _state.value.processingMode == ProcessingMode.PER_SESSION ->
                EngineHealth.IDLE
            bundles.isEmpty() ->
                EngineHealth.ERROR
            bundles.any { it.isDegraded } ->
                EngineHealth.DEGRADED
            else ->
                EngineHealth.ACTIVE
        }
        val routingSummary = bundles.firstOrNull()?.describeRouting().orEmpty()
        _state.update {
            it.copy(
                health = health,
                lastError = if (health != EngineHealth.ERROR) null else it.lastError,
                dspRoutingSummary = routingSummary
            )
        }
    }

    private fun sanitizeGain(value: Float): Float =
        if (value.isFinite()) value.coerceIn(EqBandSpec.MIN_GAIN_DB, EqBandSpec.MAX_GAIN_DB) else 0f

    private fun sanitizeEffect(value: Float): Float =
        if (value.isFinite()) value.coerceIn(EqBandSpec.MIN_EFFECT_LEVEL, EqBandSpec.MAX_EFFECT_LEVEL) else 0f

    companion object {
        private const val TAG = "AudioEngineManager"
        const val GLOBAL_AUDIO_SESSION_ID = 0
    }
}
