package com.auraeq.dsp.audio.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.auraeq.dsp.audio.model.ConnectedOutputDevice
import com.auraeq.dsp.audio.model.OutputDeviceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Monitor reactivo del dispositivo de salida de audio activo mediante AudioDeviceCallback.
 */
class OutputDeviceMonitor(
    private val context: Context
) {
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _currentDevice = MutableStateFlow(ConnectedOutputDevice())
    val currentDevice: StateFlow<ConnectedOutputDevice> = _currentDevice.asStateFlow()

    private var isRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveDevice()
        }
    }

    fun start() {
        if (isRegistered) return
        val manager = audioManager ?: return
        isRegistered = true
        refreshActiveDevice()
        runCatching { manager.registerAudioDeviceCallback(deviceCallback, mainHandler) }
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
    }

    fun refreshActiveDevice() {
        val selectedInfo = resolveActiveMediaOutputInfo()
        val mapped = selectedInfo?.let(::mapToConnectedDevice) ?: ConnectedOutputDevice()
        if (_currentDevice.value != mapped) {
            _currentDevice.value = mapped
        }
    }

    private fun resolveActiveMediaOutputInfo(): AudioDeviceInfo? {
        val manager = audioManager ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val mediaAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val routed = runCatching {
                manager.getAudioDevicesForAttributes(mediaAttributes)
            }.getOrNull()

            val firstSink = routed?.firstOrNull { it.isSink }
            if (firstSink != null) {
                return firstSink
            }
        }

        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs
            .filter { it.isSink && priorityOf(it.type) > 0 }
            .maxByOrNull { priorityOf(it.type) }
    }

    private fun priorityOf(deviceType: Int): Int = when {
        isBluetoothMediaType(deviceType) -> 400
        deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 350
        isUsbAudioType(deviceType) -> 300
        isWiredHeadsetType(deviceType) -> 200
        deviceType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 100
        else -> 0
    }

    private fun mapToConnectedDevice(info: AudioDeviceInfo): ConnectedOutputDevice {
        val type = classifyType(info.type)
        val rawProductName = info.productName?.toString()?.trim().orEmpty()
        val isGenericPhoneName = rawProductName.isBlank() ||
            rawProductName.equals(Build.MODEL, ignoreCase = true)

        return when (type) {
            OutputDeviceType.BLUETOOTH -> {
                val canReadBtDetails = hasBluetoothConnectPermission()
                val displayName = if (canReadBtDetails && !isGenericPhoneName) {
                    rawProductName
                } else {
                    "Audio Bluetooth"
                }

                val stableKey = if (canReadBtDetails) {
                    val mac = runCatching { info.address }.getOrNull()?.trim().orEmpty()
                    when {
                        mac.isNotBlank() && mac != ZERO_MAC -> "bt:${mac.uppercase(Locale.US)}"
                        !isGenericPhoneName -> "bt_name:${normalizeKey(rawProductName)}"
                        else -> "bt:default"
                    }
                } else {
                    "bt:default"
                }

                ConnectedOutputDevice(
                    deviceKey = stableKey,
                    name = displayName,
                    type = OutputDeviceType.BLUETOOTH
                )
            }

            OutputDeviceType.USB_DAC -> {
                val displayName = if (!isGenericPhoneName) rawProductName else "DAC / Audio USB"
                val keySuffix = if (!isGenericPhoneName) normalizeKey(rawProductName) else "default"
                ConnectedOutputDevice(
                    deviceKey = "usb:$keySuffix",
                    name = displayName,
                    type = OutputDeviceType.USB_DAC
                )
            }

            OutputDeviceType.WIRED_HEADSET -> {
                ConnectedOutputDevice(
                    deviceKey = "wired:headset",
                    name = "Audífonos cableados",
                    type = OutputDeviceType.WIRED_HEADSET
                )
            }

            OutputDeviceType.SPEAKER -> {
                ConnectedOutputDevice(
                    deviceKey = ConnectedOutputDevice.DEFAULT_SPEAKER_KEY,
                    name = "Altavoz del teléfono",
                    type = OutputDeviceType.SPEAKER
                )
            }
        }
    }

    private fun classifyType(deviceType: Int): OutputDeviceType = when {
        isBluetoothMediaType(deviceType) || deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ->
            OutputDeviceType.BLUETOOTH
        isUsbAudioType(deviceType) ->
            OutputDeviceType.USB_DAC
        isWiredHeadsetType(deviceType) ->
            OutputDeviceType.WIRED_HEADSET
        else ->
            OutputDeviceType.SPEAKER
    }

    private fun isBluetoothMediaType(deviceType: Int): Boolean {
        if (deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            deviceType == AudioDeviceInfo.TYPE_HEARING_AID
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER
            ) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (deviceType == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                return true
            }
        }
        return false
    }

    private fun isUsbAudioType(deviceType: Int): Boolean =
        deviceType == AudioDeviceInfo.TYPE_USB_HEADSET ||
            deviceType == AudioDeviceInfo.TYPE_USB_DEVICE ||
            deviceType == AudioDeviceInfo.TYPE_USB_ACCESSORY

    private fun isWiredHeadsetType(deviceType: Int): Boolean =
        deviceType == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            deviceType == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            deviceType == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            deviceType == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
            deviceType == AudioDeviceInfo.TYPE_AUX_LINE

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun normalizeKey(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "default" }

    companion object {
        private const val ZERO_MAC = "00:00:00:00:00:00"
    }
}
