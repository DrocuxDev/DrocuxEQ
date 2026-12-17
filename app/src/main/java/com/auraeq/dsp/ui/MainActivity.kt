package com.auraeq.dsp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.auraeq.dsp.AuraEqApplication
import com.auraeq.dsp.audio.service.AudioEngineService
import com.auraeq.dsp.ui.theme.AuraEqTheme
import com.auraeq.dsp.ui.viewmodel.EqualizerViewModel

class MainActivity : ComponentActivity() {

    private var initialLaunchHandled = false

    private val viewModel: EqualizerViewModel by viewModels {
        val app = application as AuraEqApplication
        EqualizerViewModel.Factory(
            audioEngineManager = app.audioEngineManager,
            audioVisualizerManager = app.audioVisualizerManager,
            outputDeviceMonitor = app.outputDeviceMonitor,
            presetRepository = app.presetRepository,
            onEnsureServiceRunning = { forceEnable ->
                AudioEngineService.start(applicationContext, forceEnable = forceEnable)
            }
        )
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        initialLaunchHandled = true
        viewModel.onBluetoothPermissionResult()
        AudioEngineService.start(this)
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.onRecordAudioPermissionResult()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        if (savedInstanceState == null) {
            requestRuntimePermissionsAndStartService()
        } else {
            initialLaunchHandled = savedInstanceState.getBoolean(KEY_INITIAL_LAUNCH_HANDLED, true)
        }

        setContent {
            AuraEqTheme {
                EqualizerScreen(
                    viewModel = viewModel,
                    onRequestRecordAudioPermission = {
                        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_INITIAL_LAUNCH_HANDLED, initialLaunchHandled)
    }

    override fun onResume() {
        super.onResume()
        val app = application as AuraEqApplication
        app.outputDeviceMonitor.refreshActiveDevice()
        if (initialLaunchHandled && !app.audioEngineManager.state.value.isServiceRunning) {
            AudioEngineService.start(this)
        }
    }

    private fun requestRuntimePermissionsAndStartService() {
        val missingPermissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !isGranted(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !isGranted(Manifest.permission.BLUETOOTH_CONNECT)
            ) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        if (missingPermissions.isEmpty()) {
            initialLaunchHandled = true
            AudioEngineService.start(this)
        } else {
            runtimePermissionsLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val KEY_INITIAL_LAUNCH_HANDLED = "initial_launch_handled"
    }
}
