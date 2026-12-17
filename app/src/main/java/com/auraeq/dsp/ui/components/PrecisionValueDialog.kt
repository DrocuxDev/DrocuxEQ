package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraeq.dsp.ui.theme.AuraColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Diálogo de edición numérica de precisión ("Valor ajustado") inspirado en el estilo solicitado:
 * botones - / + por pasos de 0.1, campo numérico editable directo, atajos rápidos y CANCELAR / GUARDAR.
 */
@Composable
fun PrecisionValueDialog(
    parameterLabel: String,
    initialValue: Float,
    minValue: Float,
    maxValue: Float,
    unit: String,
    signed: Boolean,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
    step: Float = 0.1f
) {
    var textValue by remember(initialValue) {
        mutableStateOf(formatNumericValue(initialValue, signed))
    }

    val parsedValue = parseNumericInput(textValue)
    val isValid = parsedValue != null

    fun applyDelta(delta: Float) {
        val base = parseNumericInput(textValue) ?: initialValue
        val stepped = ((base + delta) * 10f).roundToInt() / 10f
        val clamped = stepped.coerceIn(minValue, maxValue)
        textValue = formatNumericValue(clamped, signed)
    }

    fun setExact(target: Float) {
        val clamped = ((target * 10f).roundToInt() / 10f).coerceIn(minValue, maxValue)
        textValue = formatNumericValue(clamped, signed)
    }

    fun submitIfValid() {
        val parsed = parseNumericInput(textValue) ?: return
        val clamped = ((parsed * 10f).roundToInt() / 10f).coerceIn(minValue, maxValue)
        onConfirm(clamped)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AuraColors.SurfaceCard,
        titleContentColor = AuraColors.TextPrimary,
        textContentColor = AuraColors.TextSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Valor ajustado",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = AuraColors.TextPrimary
                )
                Text(
                    text = "$parameterLabel  •  ${formatNumericValue(minValue, signed)} a ${formatNumericValue(maxValue, signed)} $unit",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraColors.TextMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        onClick = { applyDelta(-step) },
                        shape = RoundedCornerShape(12.dp),
                        color = AuraColors.SurfaceElevated,
                        border = BorderStroke(1.dp, AuraColors.BorderActive),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Disminuir $step",
                            tint = AuraColors.TextPrimary,
                            modifier = Modifier.padding(11.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(140.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            BasicTextField(
                                value = textValue,
                                onValueChange = { incoming ->
                                    if (isAllowedNumericTyping(incoming)) {
                                        textValue = incoming
                                    }
                                },
                                singleLine = true,
                                cursorBrush = SolidColor(AuraColors.AccentCrimson),
                                textStyle = TextStyle(
                                    color = if (isValid) AuraColors.TextPrimary else AuraColors.AccentCrimson,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    textAlign = TextAlign.Center
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitIfValid() }
                                ),
                                modifier = Modifier.width(96.dp)
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Text(
                                text = unit,
                                style = MaterialTheme.typography.titleSmall,
                                color = AuraColors.TextSecondary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(
                                    if (isValid) AuraColors.AccentCrimson else AuraColors.BorderActive
                                )
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Surface(
                        onClick = { applyDelta(step) },
                        shape = RoundedCornerShape(12.dp),
                        color = AuraColors.SurfaceElevated,
                        border = BorderStroke(1.dp, AuraColors.BorderActive),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Aumentar $step",
                            tint = AuraColors.TextPrimary,
                            modifier = Modifier.padding(11.dp)
                        )
                    }
                }

                // Atajos rápidos para ajuste fino
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    QuickStepChip(label = "-1.0", onClick = { applyDelta(-1.0f) })
                    QuickStepChip(label = "0.0", onClick = { setExact(0f) })
                    QuickStepChip(label = "+1.0", onClick = { applyDelta(1.0f) })
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "CANCELAR",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraColors.TextSecondary
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submitIfValid() },
                enabled = isValid
            ) {
                Text(
                    text = "GUARDAR",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isValid) AuraColors.AccentCrimson else AuraColors.TextMuted
                )
            }
        }
    )
}

@Composable
private fun QuickStepChip(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = AuraColors.Background,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = AuraColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun formatNumericValue(value: Float, signed: Boolean): String {
    val rounded = (value * 10f).roundToInt() / 10f
    val prefix = if (signed && rounded > 0f) "+" else ""
    return prefix + String.format(Locale.US, "%.1f", rounded)
}

private fun parseNumericInput(raw: String): Float? {
    val normalized = raw.trim().replace(',', '.')
    if (normalized.isEmpty() || normalized == "-" || normalized == "+" || normalized == ".") {
        return null
    }
    return normalized.toFloatOrNull()?.takeIf { it.isFinite() }
}

private fun isAllowedNumericTyping(raw: String): Boolean {
    if (raw.length > 7) return false
    return raw.matches(Regex("^[+-]?\\d*([.,]\\d?)?$"))
}
