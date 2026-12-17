package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auraeq.dsp.audio.model.ConnectedOutputDevice
import com.auraeq.dsp.audio.model.OutputDeviceType
import com.auraeq.dsp.data.model.AudioPreset
import com.auraeq.dsp.data.model.FactoryPresets
import com.auraeq.dsp.ui.theme.AuraColors

@Composable
fun TopControlBar(
    isEnabled: Boolean,
    activePresetId: String,
    activePresetName: String,
    availablePresets: List<AudioPreset>,
    connectedDevice: ConnectedOutputDevice,
    onSelectPreset: (AudioPreset) -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onDeletePreset: (AudioPreset) -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    var presetMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AuraColors.SurfaceCard,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AuraColors.SurfaceElevated)
                        .clickable { presetMenuExpanded = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (!compact) {
                            Text(
                                text = "PRESET",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuraColors.TextMuted
                            )
                        }
                        Text(
                            text = activePresetName,
                            style = MaterialTheme.typography.titleSmall,
                            color = AuraColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Seleccionar preset",
                        tint = AuraColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false },
                    modifier = Modifier.background(AuraColors.SurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Guardar preset actual...",
                                style = MaterialTheme.typography.titleSmall,
                                color = AuraColors.AccentCrimson
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = AuraColors.AccentCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            presetMenuExpanded = false
                            onOpenSavePresetDialog()
                        }
                    )

                    HorizontalDivider(color = AuraColors.BorderSubtle)

                    availablePresets.forEach { preset ->
                        val isSelected = preset.id == activePresetId
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = preset.name,
                                    color = if (isSelected) {
                                        AuraColors.AccentCrimson
                                    } else {
                                        AuraColors.TextPrimary
                                    }
                                )
                            },
                            trailingIcon = if (!preset.isFactory) {
                                {
                                    IconButton(
                                        onClick = { onDeletePreset(preset) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Eliminar ${preset.name}",
                                            tint = AuraColors.TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            onClick = {
                                presetMenuExpanded = false
                                onSelectPreset(preset)
                            }
                        )
                    }
                }
            }

            DeviceStatusPill(
                device = connectedDevice,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AuraColors.SurfaceElevated)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Ajustes del motor DSP",
                    tint = AuraColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Surface(
                onClick = onTogglePower,
                shape = CircleShape,
                color = if (isEnabled) AuraColors.AccentCrimson else AuraColors.SurfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isEnabled) AuraColors.AccentCrimson else AuraColors.BorderActive
                ),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PowerSettingsNew,
                        contentDescription = if (isEnabled) "Desactivar DSP" else "Activar DSP",
                        tint = if (isEnabled) AuraColors.TextPrimary else AuraColors.TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SavePresetDialog(
    connectedDeviceName: String,
    onConfirmSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var presetName by remember { mutableStateOf("") }
    val isReservedFactoryName = remember(presetName) {
        val trimmed = presetName.trim()
        FactoryPresets.ALL.any { it.name.equals(trimmed, ignoreCase = true) }
    }
    val canSave = presetName.isNotBlank() && !isReservedFactoryName

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AuraColors.SurfaceCard,
        titleContentColor = AuraColors.TextPrimary,
        textContentColor = AuraColors.TextSecondary,
        title = {
            Text(
                text = "Guardar preset personalizado",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Se guardarán las 31 bandas y los 5 efectos DSP, y se vinculará automáticamente a \"$connectedDeviceName\".",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { if (it.length <= 32) presetName = it },
                    singleLine = true,
                    isError = isReservedFactoryName,
                    supportingText = if (isReservedFactoryName) {
                        {
                            Text(
                                text = "Nombre reservado por un preset de fábrica",
                                color = AuraColors.AccentCrimson
                            )
                        }
                    } else {
                        null
                    },
                    placeholder = {
                        Text(
                            text = "Ej. Mis IEM / Rock Noche",
                            color = AuraColors.TextMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AuraColors.AccentCrimson,
                        unfocusedBorderColor = AuraColors.BorderActive,
                        errorBorderColor = AuraColors.AccentCrimson,
                        focusedTextColor = AuraColors.TextPrimary,
                        unfocusedTextColor = AuraColors.TextPrimary,
                        cursorColor = AuraColors.AccentCrimson
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmSave(presetName) },
                enabled = canSave
            ) {
                Text(
                    text = "Guardar",
                    color = if (canSave) AuraColors.AccentCrimson else AuraColors.TextMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar", color = AuraColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun DeviceStatusPill(
    device: ConnectedOutputDevice,
    modifier: Modifier = Modifier
) {
    val icon = when (device.type) {
        OutputDeviceType.SPEAKER -> Icons.Outlined.Speaker
        OutputDeviceType.WIRED_HEADSET -> Icons.Outlined.Headphones
        OutputDeviceType.BLUETOOTH -> Icons.Outlined.BluetoothAudio
        OutputDeviceType.USB_DAC -> Icons.Outlined.Usb
    }

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AuraColors.Background)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AuraColors.AccentCrimson,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = device.name,
            style = MaterialTheme.typography.labelMedium,
            color = AuraColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
