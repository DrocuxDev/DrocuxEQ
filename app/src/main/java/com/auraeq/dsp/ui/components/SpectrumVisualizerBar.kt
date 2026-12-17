package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.auraeq.dsp.audio.engine.AudioVisualizerManager
import com.auraeq.dsp.audio.model.VisualizerPalette
import com.auraeq.dsp.audio.model.VisualizerStatus
import com.auraeq.dsp.audio.model.VisualizerStyle
import com.auraeq.dsp.ui.theme.AuraColors
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

@Composable
fun SpectrumVisualizerBar(
    style: VisualizerStyle,
    palette: VisualizerPalette,
    status: VisualizerStatus,
    compact: Boolean,
    copyTargets: (FloatArray) -> Unit,
    onRequestRecordPermission: () -> Unit,
    onSelectStyle: (VisualizerStyle) -> Unit,
    onSelectPalette: (VisualizerPalette) -> Unit,
    modifier: Modifier = Modifier
) {
    if (style == VisualizerStyle.OFF) return

    if (status == VisualizerStatus.NEEDS_PERMISSION) {
        VisualizerPermissionStrip(
            onRequestPermission = onRequestRecordPermission,
            onDisableVisualizer = { onSelectStyle(VisualizerStyle.OFF) },
            modifier = modifier
        )
        return
    }

    var menuExpanded by remember { mutableStateOf(false) }

    val barCount = AudioVisualizerManager.BAR_COUNT
    val targets = remember { FloatArray(barCount) }
    val displayed = remember { FloatArray(barCount) }
    val peaks = remember { FloatArray(barCount) }
    val peakHoldTimer = remember { FloatArray(barCount) }
    val peakFallVelocity = remember { FloatArray(barCount) }

    // Objetos pre-alojados para evitar asignaciones por frame en el Canvas
    val mainPoints = remember { Array(barCount) { Offset.Zero } }
    val peakPoints = remember { Array(barCount) { Offset.Zero } }
    val mainPath = remember { Path() }
    val fillPath = remember { Path() }
    val peakPath = remember { Path() }

    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(status, style) {
        if (status != VisualizerStatus.ACTIVE) {
            targets.fill(0f)
            displayed.fill(0f)
            peaks.fill(0f)
            peakHoldTimer.fill(0f)
            peakFallVelocity.fill(0f)
            frameTick++
            return@LaunchedEffect
        }

        var lastNanos = 0L
        var wasSilent = false

        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = nowNanos

                copyTargets(targets)

                val attackAlpha = 1f - exp(-28f * dt)
                val barGravity = 1.65f * dt
                var hasAnySignal = false

                for (i in 0 until barCount) {
                    val target = targets[i]
                    val current = displayed[i]

                    val nextBar = if (target > current) {
                        current + (target - current) * attackAlpha
                    } else {
                        max(target, current - barGravity)
                    }.coerceIn(0f, 1f)
                    displayed[i] = nextBar

                    if (nextBar >= peaks[i]) {
                        peaks[i] = nextBar
                        peakHoldTimer[i] = PEAK_HOLD_SECONDS
                        peakFallVelocity[i] = 0f
                    } else if (peakHoldTimer[i] > 0f) {
                        peakHoldTimer[i] = (peakHoldTimer[i] - dt).coerceAtLeast(0f)
                    } else {
                        peakFallVelocity[i] += PEAK_GRAVITY_ACCEL * dt
                        peaks[i] = (peaks[i] - peakFallVelocity[i] * dt)
                            .coerceAtLeast(nextBar)
                    }

                    if (target > SILENCE_EPSILON || nextBar > SILENCE_EPSILON || peaks[i] > SILENCE_EPSILON) {
                        hasAnySignal = true
                    }
                }

                if (hasAnySignal) {
                    wasSilent = false
                    frameTick = nowNanos
                } else if (!wasSilent) {
                    displayed.fill(0f)
                    peaks.fill(0f)
                    wasSilent = true
                    frameTick = nowNanos
                }
            }

            if (wasSilent) {
                // Evita girar a 120 FPS en silencio; reinicia reloj al volver el audio
                delay(80L)
                lastNanos = 0L
            }
        }
    }

    val barColors = remember(palette) {
        List(barCount) { idx -> resolveBarColor(idx, barCount, palette) }
    }
    val horizonBrush = remember(barColors) {
        Brush.horizontalGradient(barColors)
    }
    val waveBrush = remember(barColors, palette) {
        if (palette == VisualizerPalette.RAINBOW || palette == VisualizerPalette.OCEAN) {
            Brush.horizontalGradient(barColors)
        } else {
            Brush.horizontalGradient(listOf(barColors.first(), barColors.last()))
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            color = AuraColors.SurfaceCard,
            border = BorderStroke(1.dp, AuraColors.BorderSubtle),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 54.dp else 76.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { menuExpanded = true }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AuraColors.Background.copy(alpha = 0.7f))
            ) {
                if (status == VisualizerStatus.UNAVAILABLE) {
                    Text(
                        text = "Visualizador no soportado por el HAL de audio en este modo",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraColors.TextMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        @Suppress("UNUSED_VARIABLE")
                        val tick = frameTick

                        if (size.width <= 1f || size.height <= 1f) return@Canvas

                        when (style) {
                            VisualizerStyle.LED_REFLECTION -> {
                                drawLedReflectionStyle(displayed, peaks, barColors, horizonBrush)
                            }
                            VisualizerStyle.SOLID_BARS -> {
                                drawSolidBarsStyle(displayed, peaks, barColors)
                            }
                            VisualizerStyle.WAVE_LINE -> {
                                drawWaveLineStyle(
                                    bars = displayed,
                                    peaks = peaks,
                                    waveBrush = waveBrush,
                                    mainPoints = mainPoints,
                                    peakPoints = peakPoints,
                                    mainPath = mainPath,
                                    fillPath = fillPath,
                                    peakPath = peakPath
                                )
                            }
                            VisualizerStyle.OFF -> Unit
                        }
                    }

                    if (status == VisualizerStatus.WAITING_SESSION) {
                        Text(
                            text = "Esperando reproductor activo...",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuraColors.TextMuted,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(AuraColors.SurfaceElevated)
        ) {
            Text(
                text = "ESTILO DEL VISUALIZADOR",
                style = MaterialTheme.typography.labelSmall,
                color = AuraColors.TextMuted,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            VisualizerStyle.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.displayName,
                            color = if (option == style) AuraColors.AccentCrimson else AuraColors.TextPrimary
                        )
                    },
                    onClick = {
                        onSelectStyle(option)
                        menuExpanded = false
                    }
                )
            }

            HorizontalDivider(color = AuraColors.BorderSubtle)

            Text(
                text = "PALETA DE COLOR",
                style = MaterialTheme.typography.labelSmall,
                color = AuraColors.TextMuted,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            VisualizerPalette.entries.forEach { pal ->
                DropdownMenuItem(
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(previewDotColor(pal))
                        )
                    },
                    text = {
                        Text(
                            text = pal.displayName,
                            color = if (pal == palette) AuraColors.AccentCrimson else AuraColors.TextPrimary
                        )
                    },
                    onClick = {
                        onSelectPalette(pal)
                        menuExpanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun VisualizerPermissionStrip(
    onRequestPermission: () -> Unit,
    onDisableVisualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AuraColors.SurfaceCard,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = AuraColors.AccentCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Visualizador de espectro",
                        style = MaterialTheme.typography.titleSmall,
                        color = AuraColors.TextPrimary
                    )
                    Text(
                        text = "Opcional • Requiere permiso de audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraColors.TextMuted
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(onClick = onDisableVisualizer) {
                    Text(
                        text = "Ocultar",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.TextMuted
                    )
                }
                Surface(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(8.dp),
                    color = AuraColors.AccentCrimson
                ) {
                    Text(
                        text = "Activar visualizador",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLedReflectionStyle(
    bars: FloatArray,
    peaks: FloatArray,
    colors: List<Color>,
    horizonBrush: Brush
) {
    val count = bars.size
    val gapX = 2.dp.toPx()
    val totalGapX = gapX * (count - 1)
    val barWidth = ((size.width - totalGapX) / count).coerceAtLeast(2f)

    val horizonY = size.height * 0.66f
    val topAreaHeight = horizonY - 2.dp.toPx()
    val reflectionHeight = (size.height - horizonY - 2.dp.toPx()).coerceAtLeast(4f)

    val segHeight = 3.dp.toPx()
    val segGap = 1.6.dp.toPx()
    val segStep = segHeight + segGap
    val maxTopSegments = (topAreaHeight / segStep).toInt().coerceAtLeast(1)
    val maxRefSegments = (reflectionHeight / segStep).toInt().coerceAtLeast(1)
    val corner = CornerRadius(1.dp.toPx(), 1.dp.toPx())

    val unlitColor = Color(0xFF1A1A22)

    for (i in 0 until count) {
        val x = i * (barWidth + gapX)
        val color = colors[i]
        val litSegments = (bars[i] * maxTopSegments).toInt().coerceIn(0, maxTopSegments)
        val peakSeg = (peaks[i] * maxTopSegments).toInt().coerceIn(0, maxTopSegments - 1)

        for (s in 0 until maxTopSegments) {
            val y = horizonY - 2.dp.toPx() - (s + 1) * segStep + segGap
            val isLit = s < litSegments
            val isPeak = peaks[i] > 0.04f && s == peakSeg

            val segColor = when {
                isPeak -> color.copy(alpha = 1f)
                isLit -> color.copy(alpha = 0.88f)
                else -> unlitColor
            }
            drawRoundRect(
                color = segColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, segHeight),
                cornerRadius = corner
            )
        }

        val refSegments = (bars[i] * maxRefSegments).toInt().coerceIn(0, maxRefSegments)
        for (s in 0 until refSegments) {
            val y = horizonY + 2.dp.toPx() + s * segStep
            val fade = (1f - (s.toFloat() / maxRefSegments.toFloat())) * 0.34f
            drawRoundRect(
                color = color.copy(alpha = fade.coerceIn(0.03f, 0.36f)),
                topLeft = Offset(x, y),
                size = Size(barWidth, segHeight),
                cornerRadius = corner
            )
        }
    }

    drawLine(
        brush = horizonBrush,
        start = Offset(0f, horizonY),
        end = Offset(size.width, horizonY),
        strokeWidth = 1.2.dp.toPx(),
        alpha = 0.65f
    )
}

private fun DrawScope.drawSolidBarsStyle(
    bars: FloatArray,
    peaks: FloatArray,
    colors: List<Color>
) {
    val count = bars.size
    val gapX = 2.5.dp.toPx()
    val barWidth = ((size.width - gapX * (count - 1)) / count).coerceAtLeast(2f)
    val bottomY = size.height - 2.dp.toPx()
    val usableHeight = (size.height - 6.dp.toPx()).coerceAtLeast(4f)
    val capHeight = 2.5.dp.toPx()
    val corner = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx())

    drawLine(
        color = AuraColors.GridLine,
        start = Offset(0f, bottomY),
        end = Offset(size.width, bottomY),
        strokeWidth = 1.dp.toPx()
    )

    for (i in 0 until count) {
        val x = i * (barWidth + gapX)
        val color = colors[i]
        val barH = (bars[i] * usableHeight).coerceAtLeast(0f)

        if (barH > 1f) {
            drawRoundRect(
                color = color.copy(alpha = 0.86f),
                topLeft = Offset(x, bottomY - barH),
                size = Size(barWidth, barH),
                cornerRadius = corner
            )
        }

        if (peaks[i] > 0.03f) {
            val peakY = (bottomY - peaks[i] * usableHeight - capHeight).coerceAtLeast(0f)
            drawRoundRect(
                color = AuraColors.TextPrimary.copy(alpha = 0.9f),
                topLeft = Offset(x, peakY),
                size = Size(barWidth, capHeight),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawWaveLineStyle(
    bars: FloatArray,
    peaks: FloatArray,
    waveBrush: Brush,
    mainPoints: Array<Offset>,
    peakPoints: Array<Offset>,
    mainPath: Path,
    fillPath: Path,
    peakPath: Path
) {
    val count = bars.size
    if (count < 2) return

    val bottomY = size.height - 2.dp.toPx()
    val topPadding = 4.dp.toPx()
    val usableHeight = (bottomY - topPadding).coerceAtLeast(4f)

    for (i in 0 until count) {
        val x = (i.toFloat() / (count - 1)) * size.width
        mainPoints[i] = Offset(x, bottomY - bars[i] * usableHeight)
        peakPoints[i] = Offset(x, bottomY - peaks[i] * usableHeight)
    }

    buildSmoothSpectrumPathInto(mainPoints, topPadding, bottomY, mainPath)

    fillPath.reset()
    fillPath.addPath(mainPath)
    fillPath.lineTo(size.width, bottomY)
    fillPath.lineTo(0f, bottomY)
    fillPath.close()

    buildSmoothSpectrumPathInto(peakPoints, topPadding, bottomY, peakPath)

    drawPath(
        path = fillPath,
        brush = waveBrush,
        alpha = 0.16f
    )

    drawPath(
        path = peakPath,
        brush = waveBrush,
        alpha = 0.28f,
        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    drawPath(
        path = mainPath,
        brush = waveBrush,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun buildSmoothSpectrumPathInto(
    points: Array<Offset>,
    minY: Float,
    maxY: Float,
    outPath: Path
) {
    outPath.reset()
    if (points.isEmpty()) return
    outPath.moveTo(points[0].x, points[0].y)
    val lastIdx = points.lastIndex
    for (i in 0 until lastIdx) {
        val p0 = points[max(0, i - 1)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[min(lastIdx, i + 2)]

        val dx = (p2.x - p1.x) / 3f
        val m1 = ((p2.y - p0.y) * 0.5f) / 3f
        val m2 = ((p3.y - p1.y) * 0.5f) / 3f

        val segMin = min(p1.y, p2.y)
        val segMax = max(p1.y, p2.y)
        val cp1Y = (p1.y + m1).coerceIn(segMin.coerceAtLeast(minY), segMax.coerceAtMost(maxY))
        val cp2Y = (p2.y - m2).coerceIn(segMin.coerceAtLeast(minY), segMax.coerceAtMost(maxY))

        outPath.cubicTo(p1.x + dx, cp1Y, p2.x - dx, cp2Y, p2.x, p2.y)
    }
}

private fun resolveBarColor(
    index: Int,
    total: Int,
    palette: VisualizerPalette
): Color {
    val t = index.toFloat() / (total - 1).coerceAtLeast(1)
    return when (palette) {
        VisualizerPalette.RAINBOW -> {
            val hue = t * 285f
            Color.hsv(hue = hue, saturation = 0.85f, value = 0.96f)
        }
        VisualizerPalette.CRIMSON -> {
            val hue = 345f + t * 5f
            val sat = 0.84f - t * 0.14f
            val brightness = 0.78f + t * 0.20f
            Color.hsv(hue = hue, saturation = sat, value = brightness)
        }
        VisualizerPalette.MONOCHROME -> {
            val v = 0.62f + t * 0.34f
            Color(v, v, (v + 0.02f).coerceAtMost(1f), 1f)
        }
        VisualizerPalette.OCEAN -> {
            val hue = 225f - t * 43f
            Color.hsv(hue = hue, saturation = 0.82f, value = 0.92f + t * 0.08f)
        }
    }
}

private fun previewDotColor(palette: VisualizerPalette): Color = when (palette) {
    VisualizerPalette.RAINBOW -> Color(0xFF22D3EE)
    VisualizerPalette.CRIMSON -> AuraColors.AccentCrimson
    VisualizerPalette.MONOCHROME -> AuraColors.TextPrimary
    VisualizerPalette.OCEAN -> Color(0xFF0EA5E9)
}

private const val PEAK_HOLD_SECONDS = 0.22f
private const val PEAK_GRAVITY_ACCEL = 2.6f
private const val SILENCE_EPSILON = 0.0005f
