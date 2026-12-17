package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.unit.dp
import com.auraeq.dsp.audio.model.DspEffectsState
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.ui.theme.AuraColors
import java.util.Locale
import kotlin.math.round

private enum class EditingEffect(val title: String) {
    BASS_BOOST("Refuerzo de graves"),
    DYNAMIC_BOOST("Refuerzo dinámico"),
    CLARITY("Claridad"),
    AMBIENCE("Ambiente"),
    SURROUND("Sonido envolvente")
}

@Composable
fun EffectsPanel(
    effects: DspEffectsState,
    isEnabled: Boolean,
    onBassBoostChange: (Float) -> Unit,
    onDynamicBoostChange: (Float) -> Unit,
    onClarityChange: (Float) -> Unit,
    onAmbienceChange: (Float) -> Unit,
    onSurroundChange: (Float) -> Unit,
    onResetEffects: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    var editingEffect by remember { mutableStateOf<EditingEffect?>(null) }

    Surface(
        modifier = modifier,
        color = AuraColors.SurfaceCard,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EFECTOS DSP",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraColors.TextSecondary
                )
                TextButton(
                    onClick = onResetEffects,
                    enabled = isEnabled
                ) {
                    Text(
                        text = "Restablecer",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEnabled) AuraColors.AccentCrimson else AuraColors.TextMuted
                    )
                }
            }

            DspEffectSliderRow(
                title = "Refuerzo de graves",
                subtitle = if (compact) null else "Hyperbass PreEq 20–120 Hz + anti-barro",
                value = effects.bassBoost,
                enabled = isEnabled,
                onValueChange = onBassBoostChange,
                onOpenPrecisionEditor = { editingEffect = EditingEffect.BASS_BOOST }
            )

            DspEffectSliderRow(
                title = "Refuerzo dinámico",
                subtitle = if (compact) null else "MBC 4 bandas + Limitador brickwall",
                value = effects.dynamicBoost,
                enabled = isEnabled,
                onValueChange = onDynamicBoostChange,
                onOpenPrecisionEditor = { editingEffect = EditingEffect.DYNAMIC_BOOST }
            )

            DspEffectSliderRow(
                title = "Claridad",
                subtitle = if (compact) null else "Excitador 2–20 kHz + control dinámico",
                value = effects.clarity,
                enabled = isEnabled,
                onValueChange = onClarityChange,
                onOpenPrecisionEditor = { editingEffect = EditingEffect.CLARITY }
            )

            DspEffectSliderRow(
                title = "Ambiente",
                subtitle = if (compact) null else "Reverb acústico + Spatial Bloom",
                value = effects.ambience,
                enabled = isEnabled,
                onValueChange = onAmbienceChange,
                onOpenPrecisionEditor = { editingEffect = EditingEffect.AMBIENCE }
            )

            DspEffectSliderRow(
                title = "Sonido envolvente",
                subtitle = if (compact) null else "Virtualizer Binaural + escena L/R",
                value = effects.surround,
                enabled = isEnabled,
                onValueChange = onSurroundChange,
                onOpenPrecisionEditor = { editingEffect = EditingEffect.SURROUND }
            )
        }
    }

    val activeEdit = editingEffect
    if (activeEdit != null) {
        val currentVal = when (activeEdit) {
            EditingEffect.BASS_BOOST -> effects.bassBoost
            EditingEffect.DYNAMIC_BOOST -> effects.dynamicBoost
            EditingEffect.CLARITY -> effects.clarity
            EditingEffect.AMBIENCE -> effects.ambience
            EditingEffect.SURROUND -> effects.surround
        }
        PrecisionValueDialog(
            parameterLabel = activeEdit.title,
            initialValue = currentVal,
            minValue = EqBandSpec.MIN_EFFECT_LEVEL,
            maxValue = EqBandSpec.MAX_EFFECT_LEVEL,
            unit = "/ 10",
            signed = false,
            onConfirm = { newVal ->
                when (activeEdit) {
                    EditingEffect.BASS_BOOST -> onBassBoostChange(newVal)
                    EditingEffect.DYNAMIC_BOOST -> onDynamicBoostChange(newVal)
                    EditingEffect.CLARITY -> onClarityChange(newVal)
                    EditingEffect.AMBIENCE -> onAmbienceChange(newVal)
                    EditingEffect.SURROUND -> onSurroundChange(newVal)
                }
                editingEffect = null
            },
            onDismiss = { editingEffect = null }
        )
    }
}

@Composable
private fun DspEffectSliderRow(
    title: String,
    subtitle: String?,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onOpenPrecisionEditor: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) AuraColors.TextPrimary else AuraColors.TextMuted
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraColors.TextMuted
                    )
                }
            }

            Surface(
                onClick = onOpenPrecisionEditor,
                enabled = enabled,
                shape = RoundedCornerShape(7.dp),
                color = AuraColors.SurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (enabled && value > 0.05f) AuraColors.AccentCrimsonMuted else AuraColors.BorderSubtle
                )
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f", value),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = when {
                        !enabled -> AuraColors.TextMuted
                        value > 0.05f -> AuraColors.AccentCrimson
                        else -> AuraColors.TextSecondary
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Slider(
            value = value,
            onValueChange = { raw ->
                val stepped = round(raw * 10f) / 10f
                onValueChange(stepped)
            },
            valueRange = 0f..10f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = AuraColors.AccentCrimson,
                activeTrackColor = AuraColors.AccentCrimson,
                inactiveTrackColor = AuraColors.BorderSubtle,
                disabledThumbColor = AuraColors.BypassStroke,
                disabledActiveTrackColor = AuraColors.BypassStroke,
                disabledInactiveTrackColor = AuraColors.GridLine
            )
        )
    }
}
