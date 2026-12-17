package com.auraeq.dsp.audio.model

enum class OutputDeviceType {
    SPEAKER,
    WIRED_HEADSET,
    BLUETOOTH,
    USB_DAC
}

data class ConnectedOutputDevice(
    val deviceKey: String = DEFAULT_SPEAKER_KEY,
    val name: String = "Altavoz del teléfono",
    val type: OutputDeviceType = OutputDeviceType.SPEAKER
) {
    companion object {
        const val DEFAULT_SPEAKER_KEY = "speaker:builtin"
    }
}
