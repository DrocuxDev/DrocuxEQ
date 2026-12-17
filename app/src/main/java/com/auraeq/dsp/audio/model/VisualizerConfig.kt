package com.auraeq.dsp.audio.model

enum class VisualizerStyle(val displayName: String) {
    LED_REFLECTION("LED con reflejo"),
    SOLID_BARS("Barras sólidas"),
    WAVE_LINE("Onda espectro"),
    OFF("Desactivado")
}

enum class VisualizerPalette(val displayName: String) {
    RAINBOW("Arcoíris"),
    CRIMSON("Carmesí"),
    MONOCHROME("Monocromo"),
    OCEAN("Océano")
}

enum class VisualizerStatus {
    OFF,
    PAUSED,
    NEEDS_PERMISSION,
    WAITING_SESSION,
    ACTIVE,
    UNAVAILABLE
}
