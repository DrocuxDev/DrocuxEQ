package com.auraeq.dsp.audio.model

import kotlin.math.sqrt

/**
 * Definición de las 31 bandas estándar ISO de 1/3 de octava (20 Hz – 20 kHz)
 * y cálculo de frecuencias de corte superiores para DynamicsProcessing.EqBand.
 */
object EqBandSpec {

    const val BAND_COUNT = 31
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val MIN_EFFECT_LEVEL = 0f
    const val MAX_EFFECT_LEVEL = 10f

    val CENTER_FREQUENCIES_HZ: FloatArray = floatArrayOf(
        20f, 25f, 32f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
        200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
        2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f,
        20000f
    )

    val BAND_LABELS: List<String> = listOf(
        "20", "25", "32", "40", "50", "63", "80", "100", "125", "160",
        "200", "250", "315", "400", "500", "630", "800", "1k", "1.25k", "1.6k",
        "2k", "2.5k", "3.15k", "4k", "5k", "6.3k", "8k", "10k", "12.5k", "16k",
        "20k"
    )

    val POST_EQ_CUTOFF_FREQUENCIES_HZ: FloatArray = FloatArray(BAND_COUNT) { index ->
        if (index < BAND_COUNT - 1) {
            sqrt(CENTER_FREQUENCIES_HZ[index] * CENTER_FREQUENCIES_HZ[index + 1])
        } else {
            20000f
        }
    }

    /**
     * 16 bandas dedicadas en PreEq para modelado FxSound (Low-Shelf Hyperbass, limpieza de
     * medios-graves, excitador de claridad/aire y descorrelación estéreo L/R para Surround/Ambience).
     */
    val PRE_EQ_CUTOFF_FREQUENCIES_HZ: FloatArray = floatArrayOf(
        30f,
        50f,
        80f,
        120f,
        200f,
        315f,
        500f,
        800f,
        1250f,
        2000f,
        3150f,
        5000f,
        8000f,
        10000f,
        14000f,
        20000f
    )

    val MBC_CUTOFF_FREQUENCIES_HZ: FloatArray = floatArrayOf(
        150f,
        1800f,
        9000f,
        20000f
    )

    fun flatGains(): List<Float> = List(BAND_COUNT) { 0f }
}
