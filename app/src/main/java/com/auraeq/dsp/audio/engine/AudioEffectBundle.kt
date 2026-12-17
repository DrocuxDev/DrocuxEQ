@file:Suppress("DEPRECATION")

package com.auraeq.dsp.audio.engine

import android.media.AudioFormat
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.util.Log
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec
import kotlin.math.max
import kotlin.math.pow

/**
 * Conjunto completo de efectos DSP de alto impacto estilo FxSound ligados a un audioSessionId.
 *
 * Cadena de procesamiento:
 * 1. DynamicsProcessing (prioridad 100 -> fallback 0):
 *    - PreEq 16 bandas L/R independientes: Hyperbass (Low-Shelf + anti-mud), Clarity (Air Exciter),
 *      Ambience (Spatial Bloom) y Surround (descorrelación estéreo complementaria L/R + HRTF pinna cue).
 *    - MBC 4 bandas: compresión musical con makeup gain real para pegada estilo FxSound.
 *    - PostEq 31 bandas (±15.0 dB): ecualizador gráfico de usuario.
 *    - Limiter brickwall final (postGain = 0 dB): máxima sonoridad sin clipping digital.
 * 2. Reverb hardware (EnvironmentalReverb Insert o PresetReverb Insert fallback + DSP Bloom).
 * 3. Virtualizer hardware (modo Binaural forzado para audífonos / Transaural para altavoz + DSP L/R).
 */
internal class AudioEffectBundle(
    val sessionId: Int,
    private var isHeadphoneOutput: Boolean = true
) {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var envReverb: EnvironmentalReverb? = null
    private var presetReverb: PresetReverb? = null
    private var virtualizer: Virtualizer? = null

    private var envReverbConnectMode: String = "none"
    private var presetReverbConnectMode: String = "none"
    private var usePresetReverbAsPrimary: Boolean = false

    var isDegraded: Boolean = false
        private set

    var initError: String? = null
        private set

    val isInitialized: Boolean
        get() = dynamicsProcessing != null

    init {
        initializeEffects()
    }

    private fun initializeEffects() {
        val config = buildInitialDynamicsConfig()

        dynamicsProcessing = createWithPriorityFallback { prio ->
            DynamicsProcessing(prio, sessionId, config)
        }.onFailure { error ->
            initError = "No se pudo inicializar DynamicsProcessing (session=$sessionId): ${error.message}"
            Log.e(TAG, initError, error)
        }.getOrNull() ?: return

        createWithPriorityFallback { prio ->
            EnvironmentalReverb(prio, sessionId).apply { enabled = false }
        }.onSuccess { created ->
            envReverb = created
            envReverbConnectMode = runCatching { created.descriptor.connectMode }.getOrDefault("unknown")
        }.onFailure { error ->
            Log.w(TAG, "EnvironmentalReverb no disponible en session=$sessionId: ${error.message}")
        }

        // Si EnvironmentalReverb no existe o está en modo Auxiliary (frecuentemente ignorado en sesión 0),
        // intentamos PresetReverb en modo Insert como respaldo hardware real.
        if (envReverb == null || envReverbConnectMode != AudioEffect.EFFECT_INSERT) {
            createWithPriorityFallback { prio ->
                PresetReverb(prio, sessionId).apply { enabled = false }
            }.onSuccess { created ->
                presetReverb = created
                presetReverbConnectMode = runCatching { created.descriptor.connectMode }.getOrDefault("unknown")
            }.onFailure { error ->
                Log.w(TAG, "PresetReverb no disponible en session=$sessionId: ${error.message}")
            }
        }

        usePresetReverbAsPrimary = when {
            envReverb == null && presetReverb != null -> true
            envReverbConnectMode != AudioEffect.EFFECT_INSERT &&
                presetReverb != null &&
                presetReverbConnectMode == AudioEffect.EFFECT_INSERT -> true
            else -> false
        }

        if (envReverb == null && presetReverb == null) {
            isDegraded = true
        }

        createWithPriorityFallback { prio ->
            Virtualizer(prio, sessionId).apply { enabled = false }
        }.onSuccess { virt ->
            virtualizer = virt
        }.onFailure { error ->
            isDegraded = true
            Log.w(TAG, "Virtualizer no disponible en session=$sessionId: ${error.message}")
        }
    }

    private inline fun <T> createWithPriorityFallback(factory: (priority: Int) -> T): Result<T> {
        return runCatching { factory(PREFERRED_PRIORITY) }
            .recoverCatching { factory(FALLBACK_PRIORITY) }
    }

    private fun buildInitialDynamicsConfig(): DynamicsProcessing.Config {
        val preEqCutoffs = EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ
        val mbcCutoffs = EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ
        val postEqCutoffs = EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ

        val preEq = DynamicsProcessing.Eq(true, true, preEqCutoffs.size).apply {
            for (i in preEqCutoffs.indices) {
                setBand(i, DynamicsProcessing.EqBand(true, preEqCutoffs[i], 0f))
            }
        }

        val mbc = DynamicsProcessing.Mbc(true, true, mbcCutoffs.size).apply {
            for (i in mbcCutoffs.indices) {
                setBand(
                    i,
                    DynamicsProcessing.MbcBand(
                        true,
                        mbcCutoffs[i],
                        15f,
                        90f,
                        1f,
                        -14f,
                        8f,
                        -90f,
                        1f,
                        0f,
                        0f
                    )
                )
            }
        }

        val postEq = DynamicsProcessing.Eq(true, true, postEqCutoffs.size).apply {
            for (i in postEqCutoffs.indices) {
                setBand(i, DynamicsProcessing.EqBand(true, postEqCutoffs[i], 0f))
            }
        }

        val limiter = DynamicsProcessing.Limiter(
            true,
            true,
            0,
            0.8f,
            45f,
            20f,
            -0.1f,
            0f
        )

        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            STEREO_CHANNELS,
            true,
            preEqCutoffs.size,
            true,
            mbcCutoffs.size,
            true,
            postEqCutoffs.size,
            true
        )
            .setPreferredFrameDuration(10f)
            .setInputGainAllChannelsTo(0f)
            .setPreEqAllChannelsTo(preEq)
            .setMbcAllChannelsTo(mbc)
            .setPostEqAllChannelsTo(postEq)
            .setLimiterAllChannelsTo(limiter)
            .build()
    }

    fun applyFullState(
        isEnabled: Boolean,
        bandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        val dp = dynamicsProcessing ?: return

        runCatching {
            applyHeadroom(dp, bandGainsDb, effects)
            applyPreEqEffects(dp, effects)
            applyMbcAndLimiter(dp, effects, bandGainsDb)
            applyAllPostEqBands(dp, bandGainsDb)
            dp.enabled = isEnabled
        }.onFailure {
            Log.e(TAG, "Error aplicando estado completo en DynamicsProcessing (session=$sessionId)", it)
        }

        applyAmbience(isEnabled, effects.ambience)
        applySurround(isEnabled, effects.surround)
    }

    fun applySinglePostEqBand(
        bandIndex: Int,
        gainDb: Float,
        allBandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        val dp = dynamicsProcessing ?: return
        if (bandIndex !in 0 until EqBandSpec.BAND_COUNT) return

        runCatching {
            val cutoff = EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ[bandIndex]
            dp.setPostEqBandAllChannelsTo(
                bandIndex,
                DynamicsProcessing.EqBand(true, cutoff, gainDb)
            )
            applyHeadroom(dp, allBandGainsDb, effects)
            applyLimiterOnly(dp, effects, allBandGainsDb)
        }.onFailure {
            Log.w(TAG, "Error actualizando banda PostEq $bandIndex (session=$sessionId)", it)
        }
    }

    fun applyPostEqBandBatch(
        updates: Map<Int, Float>,
        allBandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        val dp = dynamicsProcessing ?: return
        if (updates.isEmpty()) return

        runCatching {
            val cutoffs = EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ
            updates.forEach { (bandIndex, gainDb) ->
                if (bandIndex in cutoffs.indices) {
                    dp.setPostEqBandAllChannelsTo(
                        bandIndex,
                        DynamicsProcessing.EqBand(true, cutoffs[bandIndex], gainDb)
                    )
                }
            }
            applyHeadroom(dp, allBandGainsDb, effects)
            applyLimiterOnly(dp, effects, allBandGainsDb)
        }.onFailure {
            Log.w(TAG, "Error aplicando lote PostEq (session=$sessionId)", it)
        }
    }

    fun applyAllPostEqBands(bandGainsDb: List<Float>, effects: DspEffectsState) {
        val dp = dynamicsProcessing ?: return
        runCatching {
            applyAllPostEqBands(dp, bandGainsDb)
            applyHeadroom(dp, bandGainsDb, effects)
            applyLimiterOnly(dp, effects, bandGainsDb)
        }.onFailure {
            Log.w(TAG, "Error actualizando PostEq completo (session=$sessionId)", it)
        }
    }

    fun applyPreEqAndDynamics(
        bandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        val dp = dynamicsProcessing ?: return
        runCatching {
            applyPreEqEffects(dp, effects)
            applyMbcAndLimiter(dp, effects, bandGainsDb)
            applyHeadroom(dp, bandGainsDb, effects)
        }.onFailure {
            Log.w(TAG, "Error actualizando PreEq/MBC (session=$sessionId)", it)
        }
    }

    fun setMasterEnabled(isEnabled: Boolean, effects: DspEffectsState) {
        runCatching { dynamicsProcessing?.enabled = isEnabled }
        applyAmbience(isEnabled, effects.ambience)
        applySurround(isEnabled, effects.surround)
    }

    fun updateOutputDevice(
        isHeadphone: Boolean,
        masterEnabled: Boolean,
        surroundLevel: Float
    ) {
        if (isHeadphoneOutput == isHeadphone) return
        isHeadphoneOutput = isHeadphone
        applySurround(masterEnabled, surroundLevel)
    }

    fun describeRouting(): String {
        val reverbLabel = when {
            usePresetReverbAsPrimary && presetReverb != null ->
                "Reverb: Preset($presetReverbConnectMode) + DSP"
            envReverb != null ->
                "Reverb: Env($envReverbConnectMode) + DSP"
            presetReverb != null ->
                "Reverb: Preset($presetReverbConnectMode) + DSP"
            else ->
                "Reverb: Solo DSP"
        }

        val surroundLabel = if (virtualizer != null) {
            val modeName = if (isHeadphoneOutput) "Binaural" else "Transaural"
            "Surround: $modeName + L/R"
        } else {
            "Surround: L/R DSP"
        }

        return "$reverbLabel • $surroundLabel"
    }

    private fun applyAllPostEqBands(dp: DynamicsProcessing, bandGainsDb: List<Float>) {
        val cutoffs = EqBandSpec.POST_EQ_CUTOFF_FREQUENCIES_HZ
        for (i in cutoffs.indices) {
            val gain = bandGainsDb.getOrElse(i) { 0f }
                .coerceIn(EqBandSpec.MIN_GAIN_DB, EqBandSpec.MAX_GAIN_DB)
            dp.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, cutoffs[i], gain))
        }
    }

    /**
     * DynamicsProcessing trabaja internamente en coma flotante de 32 bits;
     * evitamos atenuar la entrada innecesariamente para conservar la pegada y sonoridad de FxSound.
     */
    private fun applyHeadroom(
        dp: DynamicsProcessing,
        bandGainsDb: List<Float>,
        effects: DspEffectsState
    ) {
        val maxEqBoost = bandGainsDb.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        val bassContribution = (effects.bassBoost / 10f) * 4.5f
        val clarityContribution = (effects.clarity / 10f) * 2.5f
        val totalPeakEstimate = maxEqBoost + bassContribution + clarityContribution

        val inputGainDb = if (totalPeakEstimate > 18f) {
            -((totalPeakEstimate - 18f) * 0.20f).coerceAtMost(1.5f)
        } else {
            0f
        }
        dp.setInputGainAllChannelsTo(inputGainDb)
    }

    /**
     * PreEq de 16 bandas L/R independientes:
     * - Bass Boost (Hyperbass 30-120 Hz hasta +13.5 dB + limpieza anti-barro)
     * - Clarity (Excitador de presencia y aire 2-20 kHz hasta +11.0 dB + limpieza de turbidez)
     * - Ambience (Cuerpo espacial cálido + aire de sala + sutil descorrelación L/R)
     * - Surround (Descorrelación estéreo complementaria L/R en medios/agudos + HRTF pinna cue, graves 100% centrados)
     */
    private fun applyPreEqEffects(
        dp: DynamicsProcessing,
        effects: DspEffectsState
    ) {
        val bassNorm = (effects.bassBoost / 10f).coerceIn(0f, 1f).pow(0.80f)
        val clarityNorm = (effects.clarity / 10f).coerceIn(0f, 1f).pow(0.82f)
        val ambNorm = (effects.ambience / 10f).coerceIn(0f, 1f).pow(0.80f)
        val surNorm = (effects.surround / 10f).coerceIn(0f, 1f).pow(0.75f)

        val maxBassDb = 13.5f
        val maxClarityDb = 11.0f

        val cutoffs = EqBandSpec.PRE_EQ_CUTOFF_FREQUENCIES_HZ

        // Pesos mono compartidos L=R sobre las 16 bandas (30 Hz .. 20 kHz)
        val bassWeights = floatArrayOf(
            0.75f, 0.98f, 1.00f, 0.68f, -0.10f, -0.14f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f
        )
        val clarityWeights = floatArrayOf(
            0f, 0f, 0f, 0f, 0f, -0.18f, -0.16f, 0f,
            0f, 0.18f, 0.45f, 0.78f, 0.98f, 1.00f, 0.88f, 0.65f
        )
        val ambienceBodyAirDb = floatArrayOf(
            0f, 0f, 0f, 0f, 1.6f, 1.8f, 0.6f, 0f,
            0f, 0.6f, 1.0f, 1.4f, 2.0f, 2.5f, 3.2f, 2.6f
        )
        val surroundPinnaCueDb = floatArrayOf(
            0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
            0f, 0.5f, 1.8f, 2.0f, 0.8f, 1.5f, 1.8f, 0.8f
        )

        // Descorrelación espacial L/R (0 dB en graves <=200 Hz para mantener pegada centrada)
        val spatialSpreadWeights = floatArrayOf(
            0f, 0f, 0f, 0f, 0f,
            0.55f, -0.85f, 1.00f, -1.00f, 1.00f, -1.00f, 1.00f, -0.95f, 0.85f, -0.60f,
            0f
        )

        for (i in cutoffs.indices) {
            val sharedDb = (bassNorm * maxBassDb * bassWeights[i]) +
                (clarityNorm * maxClarityDb * clarityWeights[i]) +
                (ambNorm * ambienceBodyAirDb[i]) +
                (surNorm * surroundPinnaCueDb[i])

            val lrDelta = (surNorm * 4.8f + ambNorm * 1.2f) * spatialSpreadWeights[i]

            val leftDb = (sharedDb + lrDelta).coerceIn(-15f, 18f)
            val rightDb = (sharedDb - lrDelta).coerceIn(-15f, 18f)

            dp.setPreEqBandByChannelIndex(0, i, DynamicsProcessing.EqBand(true, cutoffs[i], leftDb))
            dp.setPreEqBandByChannelIndex(1, i, DynamicsProcessing.EqBand(true, cutoffs[i], rightDb))
        }
    }

    private fun applyMbcAndLimiter(
        dp: DynamicsProcessing,
        effects: DspEffectsState,
        bandGainsDb: List<Float>
    ) {
        val dynNorm = (effects.dynamicBoost / 10f).coerceIn(0f, 1f).pow(0.82f)
        val clarNorm = (effects.clarity / 10f).coerceIn(0f, 1f).pow(0.85f)
        val bassNorm = (effects.bassBoost / 10f).coerceIn(0f, 1f).pow(0.85f)
        val ambNorm = (effects.ambience / 10f).coerceIn(0f, 1f).pow(0.85f)
        val cutoffs = EqBandSpec.MBC_CUTOFF_FREQUENCIES_HZ

        val bassDrive = max(dynNorm, bassNorm * 0.55f)
        dp.setMbcBandAllChannelsTo(
            0,
            DynamicsProcessing.MbcBand(
                true,
                cutoffs[0],
                22f,
                110f,
                1f + bassDrive * 2.5f,
                -14f - bassDrive * 16f,
                8f,
                -90f,
                1f,
                0f,
                dynNorm * 7.5f
            )
        )

        val midDrive = max(dynNorm, ambNorm * 0.40f)
        dp.setMbcBandAllChannelsTo(
            1,
            DynamicsProcessing.MbcBand(
                true,
                cutoffs[1],
                16f,
                90f,
                1f + midDrive * 2.3f,
                -14f - midDrive * 15f,
                8f,
                -90f,
                1f,
                0f,
                (dynNorm * 7.0f) + (ambNorm * 1.4f)
            )
        )

        val upperMidDrive = max(dynNorm, max(clarNorm * 0.65f, ambNorm * 0.45f))
        dp.setMbcBandAllChannelsTo(
            2,
            DynamicsProcessing.MbcBand(
                true,
                cutoffs[2],
                10f,
                75f,
                1f + upperMidDrive * 2.4f,
                -15f - upperMidDrive * 15f,
                8f,
                -90f,
                1f,
                0f,
                (dynNorm * 7.2f) + (clarNorm * 3.0f) + (ambNorm * 1.6f)
            )
        )

        val airDrive = max(dynNorm, max(clarNorm * 0.60f, ambNorm * 0.45f))
        dp.setMbcBandAllChannelsTo(
            3,
            DynamicsProcessing.MbcBand(
                true,
                cutoffs[3],
                7f,
                65f,
                1f + airDrive * 2.2f,
                -15f - airDrive * 14f,
                8f,
                -90f,
                1f,
                0f,
                (dynNorm * 6.8f) + (clarNorm * 3.4f) + (ambNorm * 1.8f)
            )
        )

        applyLimiterOnly(dp, effects, bandGainsDb)
    }

    private fun applyLimiterOnly(
        dp: DynamicsProcessing,
        effects: DspEffectsState,
        bandGainsDb: List<Float>
    ) {
        val hasPositiveDrive = effects.dynamicBoost > 0.05f ||
            effects.clarity > 0.05f ||
            effects.bassBoost > 0.05f ||
            effects.ambience > 0.05f ||
            effects.surround > 0.05f ||
            bandGainsDb.any { it > 0.1f }

        val limiter = DynamicsProcessing.Limiter(
            true,
            true,
            0,
            0.8f,
            45f,
            20f,
            if (hasPositiveDrive) -0.5f else -0.1f,
            0f
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    fun applyAmbience(masterEnabled: Boolean, ambienceLevel: Float) {
        val norm = (ambienceLevel / 10f).coerceIn(0f, 1f).pow(0.75f)
        val isActive = masterEnabled && ambienceLevel > 0.05f

        if (usePresetReverbAsPrimary && presetReverb != null) {
            applyPresetReverb(presetReverb!!, isActive, ambienceLevel)
            runCatching { envReverb?.enabled = false }
            return
        }

        val reverb = envReverb
        if (reverb != null) {
            runCatching {
                if (!isActive) {
                    reverb.enabled = false
                } else {
                    val settings = EnvironmentalReverb.Settings().apply {
                        roomLevel = (-900 + (norm * 900)).toInt().coerceIn(-9000, 0).toShort()
                        roomHFLevel = (-400 + (norm * 400)).toInt().coerceIn(-9000, 0).toShort()
                        decayTime = (700 + (norm * 2500)).toInt().coerceIn(100, 20000)
                        decayHFRatio = (800 + (norm * 200)).toInt().coerceIn(100, 2000).toShort()
                        reflectionsLevel = (-800 + (norm * 1600)).toInt().coerceIn(-9000, 1000).toShort()
                        reflectionsDelay = (16 + (norm * 26)).toInt().coerceIn(0, 300)
                        reverbLevel = (-600 + (norm * 2200)).toInt().coerceIn(-9000, 2000).toShort()
                        reverbDelay = (20 + (norm * 28)).toInt().coerceIn(0, 100)
                        diffusion = 1000.toShort()
                        density = 1000.toShort()
                    }
                    reverb.properties = settings
                    reverb.enabled = true
                }
            }.onFailure {
                Log.w(TAG, "Error aplicando EnvironmentalReverb (session=$sessionId): ${it.message}")
            }
        }

        if (envReverb == null && presetReverb != null) {
            applyPresetReverb(presetReverb!!, isActive, ambienceLevel)
        }
    }

    private fun applyPresetReverb(
        reverb: PresetReverb,
        isActive: Boolean,
        ambienceLevel: Float
    ) {
        runCatching {
            if (!isActive) {
                reverb.preset = PresetReverb.PRESET_NONE
                reverb.enabled = false
                return
            }
            reverb.preset = when {
                ambienceLevel <= 2.0f -> PresetReverb.PRESET_SMALLROOM
                ambienceLevel <= 4.0f -> PresetReverb.PRESET_MEDIUMROOM
                ambienceLevel <= 6.0f -> PresetReverb.PRESET_LARGEROOM
                ambienceLevel <= 8.0f -> PresetReverb.PRESET_MEDIUMHALL
                else -> PresetReverb.PRESET_LARGEHALL
            }
            reverb.enabled = true
        }.onFailure {
            Log.w(TAG, "Error aplicando PresetReverb (session=$sessionId): ${it.message}")
        }
    }

    fun applySurround(masterEnabled: Boolean, surroundLevel: Float) {
        val virt = virtualizer ?: return
        val norm = (surroundLevel / 10f).coerceIn(0f, 1f)

        runCatching {
            if (!masterEnabled || norm <= 0.01f) {
                virt.enabled = false
                return
            }

            val preferredMode = if (isHeadphoneOutput) {
                Virtualizer.VIRTUALIZATION_MODE_BINAURAL
            } else {
                Virtualizer.VIRTUALIZATION_MODE_TRANSAURAL
            }

            val modeToForce = if (virt.canVirtualize(AudioFormat.CHANNEL_OUT_STEREO, preferredMode)) {
                preferredMode
            } else {
                Virtualizer.VIRTUALIZATION_MODE_AUTO
            }
            runCatching { virt.forceVirtualizationMode(modeToForce) }

            if (virt.strengthSupported) {
                val strength = (norm.pow(0.70f) * 1000f).toInt().coerceIn(0, 1000).toShort()
                virt.setStrength(strength)
            }
            virt.enabled = true
        }.onFailure {
            Log.w(TAG, "Error aplicando Virtualizer (session=$sessionId): ${it.message}")
        }
    }

    fun release() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { envReverb?.release() }
        runCatching { presetReverb?.release() }
        runCatching { virtualizer?.release() }
        dynamicsProcessing = null
        envReverb = null
        presetReverb = null
        virtualizer = null
    }

    companion object {
        private const val TAG = "AudioEffectBundle"
        private const val STEREO_CHANNELS = 2
        private const val PREFERRED_PRIORITY = 100
        private const val FALLBACK_PRIORITY = 0
    }
}
