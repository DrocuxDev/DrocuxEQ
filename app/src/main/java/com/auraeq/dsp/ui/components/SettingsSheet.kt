package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auraeq.dsp.audio.model.ActiveAudioSession
import com.auraeq.dsp.audio.model.EngineHealth
import com.auraeq.dsp.audio.model.ProcessingMode
import com.auraeq.dsp.audio.model.VisualizerPalette
import com.auraeq.dsp.audio.model.VisualizerStyle
import com.auraeq.dsp.ui.theme.AuraColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    processingMode: ProcessingMode,
    autoSwitchByDevice: Boolean,
    visualizerStyle: VisualizerStyle,
    visualizerPalette: VisualizerPalette,
    activeSessions: List<ActiveAudioSession>,
    engineHealth: EngineHealth,
    lastError: String?,
    dspRoutingSummary: String,
    onSelectMode: (ProcessingMode) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onSelectVisualizerPalette: (VisualizerPalette) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AuraColors.SurfaceCard,
        contentColor = AuraColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Ajustes de DrocuxEQ",
                style = MaterialTheme.typography.titleMedium,
                color = AuraColors.TextPrimary
            )

            Surface(
                color = AuraColors.SurfaceElevated,
                border = BorderStroke(1.dp, AuraColors.BorderSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Modo Global (Sesión 0)",
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (processingMode == ProcessingMode.GLOBAL) {
                                "Procesa todo el audio del sistema (Spotify, YouTube, juegos, navegador)."
                            } else {
                                "Modo por Sesión: adjunta el DSP solo a reproductores que anuncien su sesión."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraColors.TextSecondary
                        )
                    }

                    Switch(
                        checked = processingMode == ProcessingMode.GLOBAL,
                        onCheckedChange = { isGlobal ->
                            onSelectMode(
                                if (isGlobal) ProcessingMode.GLOBAL else ProcessingMode.PER_SESSION
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AuraColors.TextPrimary,
                            checkedTrackColor = AuraColors.AccentCrimson,
                            uncheckedThumbColor = AuraColors.TextSecondary,
                            uncheckedTrackColor = AuraColors.Background,
                            uncheckedBorderColor = AuraColors.BorderActive
                        )
                    )
                }
            }

            Surface(
                color = AuraColors.SurfaceElevated,
                border = BorderStroke(1.dp, AuraColors.BorderSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Preset automático por dispositivo",
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Carga automáticamente el perfil guardado al cambiar entre altavoz, Bluetooth, audífonos o DAC USB.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = autoSwitchByDevice,
                        onCheckedChange = onToggleAutoSwitch,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AuraColors.TextPrimary,
                            checkedTrackColor = AuraColors.AccentCrimson,
                            uncheckedThumbColor = AuraColors.TextSecondary,
                            uncheckedTrackColor = AuraColors.Background,
                            uncheckedBorderColor = AuraColors.BorderActive
                        )
                    )
                }
            }

            HorizontalDivider(color = AuraColors.BorderSubtle)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "VISUALIZADOR DE ESPECTRO",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraColors.TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VisualizerStyle.entries.forEach { styleOption ->
                        val selected = styleOption == visualizerStyle
                        Surface(
                            onClick = { onSelectVisualizerStyle(styleOption) },
                            color = if (selected) AuraColors.AccentCrimsonMuted else AuraColors.SurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) AuraColors.AccentCrimson else AuraColors.BorderSubtle
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when (styleOption) {
                                    VisualizerStyle.LED_REFLECTION -> "LED"
                                    VisualizerStyle.SOLID_BARS -> "Barras"
                                    VisualizerStyle.WAVE_LINE -> "Onda"
                                    VisualizerStyle.OFF -> "Off"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) AuraColors.TextPrimary else AuraColors.TextSecondary,
                                modifier = Modifier
                                    .padding(vertical = 8.dp)
                                    .wrapContentWidth(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }

                if (visualizerStyle != VisualizerStyle.OFF) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VisualizerPalette.entries.forEach { palOption ->
                            val selected = palOption == visualizerPalette
                            Surface(
                                onClick = { onSelectVisualizerPalette(palOption) },
                                color = if (selected) AuraColors.AccentCrimsonMuted else AuraColors.SurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) AuraColors.AccentCrimson else AuraColors.BorderSubtle
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = palOption.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) AuraColors.TextPrimary else AuraColors.TextSecondary,
                                    modifier = Modifier
                                        .padding(vertical = 7.dp)
                                        .wrapContentWidth(Alignment.CenterHorizontally)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = AuraColors.BorderSubtle)

            val (healthLabel, healthColor) = when (engineHealth) {
                EngineHealth.ACTIVE -> "Motor activo (DynamicsProcessing + FX)" to AuraColors.StatusOk
                EngineHealth.DEGRADED -> "Activo (Reverb o Virtualizer limitado por HAL)" to AuraColors.StatusWarning
                EngineHealth.IDLE -> "En espera de sesión de audio" to AuraColors.TextSecondary
                EngineHealth.ERROR -> (lastError ?: "Error al inicializar DSP") to AuraColors.AccentCrimson
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "DIAGNÓSTICO",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraColors.TextMuted
                )
                Text(
                    text = healthLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = healthColor
                )
                if (dspRoutingSummary.isNotBlank()) {
                    Text(
                        text = dspRoutingSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraColors.TextSecondary
                    )
                }
                Text(
                    text = if (activeSessions.isEmpty()) {
                        "Sesiones de reproductores detectadas: ninguna activa"
                    } else {
                        "Sesiones detectadas: " + activeSessions.joinToString {
                            "${it.packageName.substringAfterLast('.')} (#${it.sessionId})"
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraColors.TextSecondary
                )
            }
        }
    }
}
