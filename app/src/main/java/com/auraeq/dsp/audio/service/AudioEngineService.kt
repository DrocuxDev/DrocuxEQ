package com.auraeq.dsp.audio.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.auraeq.dsp.AuraEqApplication
import com.auraeq.dsp.R
import com.auraeq.dsp.audio.device.OutputDeviceMonitor
import com.auraeq.dsp.audio.engine.AudioEngineManager
import com.auraeq.dsp.audio.model.AudioEngineState
import com.auraeq.dsp.audio.model.OutputDeviceType
import com.auraeq.dsp.audio.model.ProcessingMode
import com.auraeq.dsp.audio.receiver.AudioSessionReceiver
import com.auraeq.dsp.data.repository.PresetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * ForegroundService dedicado al motor DSP de DrocuxEQ.
 */
class AudioEngineService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val binder = LocalBinder()

    private lateinit var audioEngineManager: AudioEngineManager
    private lateinit var outputDeviceMonitor: OutputDeviceMonitor
    private lateinit var presetRepository: PresetRepository
    private lateinit var notificationManager: NotificationManager

    private var sessionReceiver: AudioSessionReceiver? = null
    private var isReceiverRegistered = false
    private var forceEnableOnStart = false

    inner class LocalBinder : Binder() {
        fun getEngineManager(): AudioEngineManager = audioEngineManager
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as AuraEqApplication
        audioEngineManager = app.audioEngineManager
        outputDeviceMonitor = app.outputDeviceMonitor
        presetRepository = app.presetRepository
        notificationManager = getSystemService(NotificationManager::class.java)

        outputDeviceMonitor.start()
        createNotificationChannel()
        registerAudioSessionReceiver()

        startAsForeground(audioEngineManager.state.value)
        audioEngineManager.start()

        observeDeviceAutoSwitch()
        observeEngineStateForNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(EXTRA_FORCE_ENABLE, false) == true) {
            forceEnableOnStart = true
            audioEngineManager.setEnabled(true)
            serviceScope.launch { presetRepository.setMasterEnabled(true) }
        }

        when (intent?.action) {
            ACTION_TOGGLE_POWER -> {
                val next = audioEngineManager.toggleEnabled()
                serviceScope.launch { presetRepository.setMasterEnabled(next) }
            }
            ACTION_STOP_SERVICE -> {
                audioEngineManager.releaseAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        serviceScope.cancel()
        unregisterAudioSessionReceiver()
        audioEngineManager.releaseAll()
        super.onDestroy()
    }

    private fun registerAudioSessionReceiver() {
        if (isReceiverRegistered) return
        val receiver = AudioSessionReceiver(audioEngineManager, packageName)
        ContextCompat.registerReceiver(
            this,
            receiver,
            AudioSessionReceiver.createIntentFilter(),
            ContextCompat.RECEIVER_EXPORTED
        )
        sessionReceiver = receiver
        isReceiverRegistered = true
    }

    private fun unregisterAudioSessionReceiver() {
        if (!isReceiverRegistered) return
        runCatching {
            sessionReceiver?.let { unregisterReceiver(it) }
        }
        sessionReceiver = null
        isReceiverRegistered = false
    }

    private fun observeDeviceAutoSwitch() {
        serviceScope.launch {
            val initialDevice = outputDeviceMonitor.currentDevice.value
            audioEngineManager.setOutputIsHeadphone(initialDevice.type != OutputDeviceType.SPEAKER)

            if (!audioEngineManager.isHydrated()) {
                val initialConfig = presetRepository.configFlow.first()
                audioEngineManager.setProcessingMode(initialConfig.processingMode)
                audioEngineManager.setEnabled(
                    if (forceEnableOnStart) true else initialConfig.masterEnabled
                )

                val initialProfile = presetRepository.resolveProfileForDevice(
                    deviceKey = initialDevice.deviceKey,
                    config = initialConfig
                )
                audioEngineManager.applyPreset(
                    bandGainsDb = initialProfile.bandGainsDb,
                    effects = initialProfile.effects,
                    presetId = initialProfile.presetId,
                    presetName = initialProfile.displayName
                )
                audioEngineManager.markHydrated()
            }

            var lastAppliedDeviceKey = initialDevice.deviceKey
            outputDeviceMonitor.currentDevice.collectLatest { device ->
                audioEngineManager.setOutputIsHeadphone(device.type != OutputDeviceType.SPEAKER)

                if (device.deviceKey == lastAppliedDeviceKey) return@collectLatest
                lastAppliedDeviceKey = device.deviceKey

                val latestConfig = presetRepository.configFlow.first()
                if (!latestConfig.autoSwitchByDevice) return@collectLatest

                val profile = presetRepository.resolveProfileForDevice(
                    deviceKey = device.deviceKey,
                    config = latestConfig
                )
                audioEngineManager.applyPreset(
                    bandGainsDb = profile.bandGainsDb,
                    effects = profile.effects,
                    presetId = profile.presetId,
                    presetName = profile.displayName
                )
            }
        }
    }

    private fun observeEngineStateForNotification() {
        serviceScope.launch {
            audioEngineManager.state
                .map { Triple(it.isEnabled, it.processingMode, it.activeSessions.size) }
                .distinctUntilChanged()
                .collectLatest {
                    notificationManager.notify(
                        NOTIFICATION_ID,
                        buildNotification(audioEngineManager.state.value)
                    )
                }
        }
    }

    private fun startAsForeground(state: AudioEngineState) {
        val notification = buildNotification(state)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "DrocuxEQ • Motor DSP",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Mantiene activo el ecualizador de 31 bandas y efectos DSP de DrocuxEQ en segundo plano"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: AudioEngineState): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                REQUEST_CODE_OPEN_APP,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val togglePendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_TOGGLE,
            Intent(this, AudioEngineService::class.java).setAction(ACTION_TOGGLE_POWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_STOP,
            Intent(this, AudioEngineService::class.java).setAction(ACTION_STOP_SERVICE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = when (state.processingMode) {
            ProcessingMode.GLOBAL -> "Modo Global"
            ProcessingMode.PER_SESSION -> "Por Sesión (${state.activeSessions.size} activas)"
        }

        val statusTitle = if (state.isEnabled) {
            "DrocuxEQ Activo • $modeLabel"
        } else {
            "DrocuxEQ en Pausa (Bypass)"
        }
        val toggleActionTitle = if (state.isEnabled) "Desactivar" else "Activar"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_drocux_eq)
            .setContentTitle(statusTitle)
            .setContentText("EQ 31 bandas • Motor DynamicsProcessing")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply { contentPendingIntent?.let { setContentIntent(it) } }
            .addAction(0, toggleActionTitle, togglePendingIntent)
            .addAction(0, "Detener", stopPendingIntent)
            .build()
    }

    companion object {
        private const val TAG = "AudioEngineService"
        private const val CHANNEL_ID = "drocux_eq_dsp_engine_channel"
        private const val NOTIFICATION_ID = 1001

        private const val REQUEST_CODE_OPEN_APP = 10
        private const val REQUEST_CODE_TOGGLE = 11
        private const val REQUEST_CODE_STOP = 12

        const val ACTION_START_SERVICE = "com.drocuxdev.drocuxeq.action.START_SERVICE"
        const val ACTION_TOGGLE_POWER = "com.drocuxdev.drocuxeq.action.TOGGLE_POWER"
        const val ACTION_STOP_SERVICE = "com.drocuxdev.drocuxeq.action.STOP_SERVICE"
        const val EXTRA_FORCE_ENABLE = "com.drocuxdev.drocuxeq.extra.FORCE_ENABLE"

        fun start(context: Context, forceEnable: Boolean = false) {
            val intent = Intent(context, AudioEngineService::class.java)
                .setAction(ACTION_START_SERVICE)
                .putExtra(EXTRA_FORCE_ENABLE, forceEnable)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { error ->
                Log.w(TAG, "No se pudo iniciar ForegroundService", error)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java)
                .setAction(ACTION_STOP_SERVICE)
            runCatching { context.startService(intent) }
        }
    }
}
