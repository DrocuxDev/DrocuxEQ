package com.auraeq.dsp.audio.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import com.auraeq.dsp.audio.engine.AudioEngineManager

/**
 * Escucha la apertura y cierre de sesiones de audio de reproductores externos
 * para el Modo por Sesión.
 */
class AudioSessionReceiver(
    private val audioEngineManager: AudioEngineManager,
    private val ownPackageName: String
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
        val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "unknown"

        if (sessionId == AudioEffect.ERROR || sessionId <= 0 || packageName == ownPackageName) {
            return
        }

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                audioEngineManager.onAudioSessionOpened(sessionId, packageName)
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                audioEngineManager.onAudioSessionClosed(sessionId, packageName)
            }
        }
    }

    companion object {
        fun createIntentFilter(): IntentFilter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
    }
}
