package com.auraeq.dsp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.ui.theme.AuraColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val KEY_LABEL_INDICES_COMPACT = setOf(0, 3, 6, 9, 12, 15, 18, 21, 24, 27, 30)
private val DB_GRID_LEVELS = floatArrayOf(12f, 6f, 0f, -6f, -12f)

@Composable
fun InteractiveEqCanvas(
    bandGainsDb: List<Float>,
    isEnabled: Boolean,
    isFineScrollMode: Boolean,
    onBandsDrawn: (Map<Int, Float>) -> Unit,
    onSingleBandChange: (Int, Float) -> Unit,
    onToggleFineScrollMode: () -> Unit,
    onResetFlat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeBandIndex by remember { mutableStateOf<Int?>(null) }
    var selectedBandIndex by remember { mutableIntStateOf(17) } // 1k Hz por defecto
    var editingBandIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(isFineScrollMode, isEnabled) {
        activeBandIndex = null
        if (!isEnabled) editingBandIndex = null
    }

    val currentOnBandsDrawn by rememberUpdatedState(onBandsDrawn)
    val currentOnSingleBandChange by rememberUpdatedState(onSingleBandChange)
    val textMeasurer = rememberTextMeasurer()

    val displayedBandIdx = (activeBandIndex ?: selectedBandIndex).coerceIn(0, EqBandSpec.BAND_COUNT - 1)
    val displayedGain = bandGainsDb.getOrElse(displayedBandIdx) { 0f }
    val displayedSign = if (displayedGain > 0f) "+" else ""

    Surface(
        modifier = modifier,
        color = AuraColors.SurfaceCard,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pill interactivo de banda activa / edición numérica precisa
                Surface(
                    onClick = { if (isEnabled) editingBandIndex = displayedBandIdx },
                    enabled = isEnabled,
                    shape = RoundedCornerShape(8.dp),
                    color = AuraColors.SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (activeBandIndex != null) AuraColors.AccentCrimson else AuraColors.BorderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${EqBandSpec.BAND_LABELS[displayedBandIdx]} Hz  $displayedSign${String.format(Locale.US, "%.1f", displayedGain)} dB",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (isEnabled) AuraColors.AccentCrimson else AuraColors.TextMuted
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Ajustar valor exacto",
                            tint = if (isEnabled) AuraColors.TextSecondary else AuraColors.TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleFineScrollMode,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isFineScrollMode) AuraColors.AccentCrimsonMuted else AuraColors.SurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isFineScrollMode) AuraColors.AccentCrimson else AuraColors.BorderSubtle
                        )
                    ) {
                        Text(
                            text = if (isFineScrollMode) "Zoom ON" else "Zoom",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isFineScrollMode) AuraColors.TextPrimary else AuraColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    TextButton(
                        onClick = onResetFlat,
                        enabled = isEnabled
                    ) {
                        Text(
                            text = "Plano",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isEnabled) AuraColors.AccentCrimson else AuraColors.TextMuted
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AuraColors.Background)
            ) {
                if (isFineScrollMode) {
                    val scrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(scrollState)
                    ) {
                        EqCurveCanvasCore(
                            bandGainsDb = bandGainsDb,
                            isEnabled = isEnabled,
                            isFineScrollMode = true,
                            activeBandIndex = activeBandIndex,
                            textMeasurer = textMeasurer,
                            onActiveBandChange = { idx ->
                                activeBandIndex = idx
                                if (idx != null) selectedBandIndex = idx
                            },
                            onBandsDrawn = { currentOnBandsDrawn(it) },
                            onSingleBandChange = { idx, db ->
                                selectedBandIndex = idx
                                currentOnSingleBandChange(idx, db)
                            },
                            onOpenPrecisionEditor = { idx ->
                                selectedBandIndex = idx
                                editingBandIndex = idx
                            },
                            modifier = Modifier
                                .width(1520.dp)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    EqCurveCanvasCore(
                        bandGainsDb = bandGainsDb,
                        isEnabled = isEnabled,
                        isFineScrollMode = false,
                        activeBandIndex = activeBandIndex,
                        textMeasurer = textMeasurer,
                        onActiveBandChange = { idx ->
                            activeBandIndex = idx
                            if (idx != null) selectedBandIndex = idx
                        },
                        onBandsDrawn = { currentOnBandsDrawn(it) },
                        onSingleBandChange = { idx, db ->
                            selectedBandIndex = idx
                            currentOnSingleBandChange(idx, db)
                        },
                        onOpenPrecisionEditor = { idx ->
                            selectedBandIndex = idx
                            editingBandIndex = idx
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    val editIdx = editingBandIndex
    if (editIdx != null && editIdx in 0 until EqBandSpec.BAND_COUNT) {
        PrecisionValueDialog(
            parameterLabel = "Banda ${EqBandSpec.BAND_LABELS[editIdx]} Hz",
            initialValue = bandGainsDb.getOrElse(editIdx) { 0f },
            minValue = EqBandSpec.MIN_GAIN_DB,
            maxValue = EqBandSpec.MAX_GAIN_DB,
            unit = "dB",
            signed = true,
            onConfirm = { newDb ->
                currentOnSingleBandChange(editIdx, newDb)
                editingBandIndex = null
            },
            onDismiss = { editingBandIndex = null }
        )
    }
}

@Composable
private fun EqCurveCanvasCore(
    bandGainsDb: List<Float>,
    isEnabled: Boolean,
    isFineScrollMode: Boolean,
    activeBandIndex: Int?,
    textMeasurer: TextMeasurer,
    onActiveBandChange: (Int?) -> Unit,
    onBandsDrawn: (Map<Int, Float>) -> Unit,
    onSingleBandChange: (Int, Float) -> Unit,
    onOpenPrecisionEditor: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnActiveBandChange by rememberUpdatedState(onActiveBandChange)
    val currentOnBandsDrawn by rememberUpdatedState(onBandsDrawn)
    val currentOnSingleBandChange by rememberUpdatedState(onSingleBandChange)
    val currentOnOpenPrecisionEditor by rememberUpdatedState(onOpenPrecisionEditor)

    val axisStyle = remember {
        TextStyle(
            color = AuraColors.TextMuted,
            fontSize = 9.sp,
            fontFeatureSettings = "tnum"
        )
    }

    val topValueStyle = remember {
        TextStyle(
            color = AuraColors.TextSecondary,
            fontSize = 9.sp,
            fontFeatureSettings = "tnum"
        )
    }

    val dbLabelLayouts = remember(textMeasurer, axisStyle) {
        DB_GRID_LEVELS.associateWith { db ->
            val label = if (db > 0f) "+${db.toInt()}" else "${db.toInt()}"
            textMeasurer.measure(label, axisStyle)
        }
    }

    val freqLabelLayouts = remember(textMeasurer, axisStyle) {
        EqBandSpec.BAND_LABELS.map { label ->
            textMeasurer.measure(label, axisStyle)
        }
    }

    val topPlotMarginDp = if (isFineScrollMode) 26.dp else 14.dp

    val gestureModifier = if (!isEnabled) {
        Modifier
    } else if (!isFineScrollMode) {
        Modifier.pointerInput(isFineScrollMode, isEnabled) {
            awaitEachGesture {
                val leftMargin = 34.dp.toPx()
                val rightMargin = 12.dp.toPx()
                val topMargin = topPlotMarginDp.toPx()
                val bottomMargin = 24.dp.toPx()

                val plotWidth = (size.width - leftMargin - rightMargin).coerceAtLeast(1f)
                val plotHeight = (size.height - topMargin - bottomMargin).coerceAtLeast(1f)

                fun xToBand(x: Float): Int {
                    val f = ((x - leftMargin) / plotWidth).coerceIn(0f, 1f)
                    return (f * (EqBandSpec.BAND_COUNT - 1)).roundToInt()
                        .coerceIn(0, EqBandSpec.BAND_COUNT - 1)
                }

                fun yToGainDb(y: Float): Float {
                    val norm = ((y - topMargin) / plotHeight).coerceIn(0f, 1f)
                    val raw = EqBandSpec.MAX_GAIN_DB -
                        norm * (EqBandSpec.MAX_GAIN_DB - EqBandSpec.MIN_GAIN_DB)
                    return (raw * 10f).roundToInt() / 10f
                }

                val down = awaitFirstDown(requireUnconsumed = false)
                var lastBand = xToBand(down.position.x)
                var lastDb = yToGainDb(down.position.y)

                currentOnActiveBandChange(lastBand)
                currentOnSingleBandChange(lastBand, lastDb)
                down.consume()

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break

                        val currBand = xToBand(change.position.x)
                        val currDb = yToGainDb(change.position.y)

                        val updates = interpolateBands(lastBand, lastDb, currBand, currDb)
                        currentOnBandsDrawn(updates)
                        currentOnActiveBandChange(currBand)

                        lastBand = currBand
                        lastDb = currDb
                        change.consume()
                    }
                } finally {
                    currentOnActiveBandChange(null)
                }
            }
        }
    } else {
        Modifier
            .pointerInput(isFineScrollMode, isEnabled) {
                val leftMargin = 34.dp.toPx()
                val rightMargin = 12.dp.toPx()
                val topMargin = topPlotMarginDp.toPx()
                val bottomMargin = 24.dp.toPx()
                val plotWidth = (size.width - leftMargin - rightMargin).coerceAtLeast(1f)
                val plotHeight = (size.height - topMargin - bottomMargin).coerceAtLeast(1f)

                fun xToBand(x: Float): Int {
                    val f = ((x - leftMargin) / plotWidth).coerceIn(0f, 1f)
                    return (f * (EqBandSpec.BAND_COUNT - 1)).roundToInt()
                        .coerceIn(0, EqBandSpec.BAND_COUNT - 1)
                }

                fun yToGainDb(y: Float): Float {
                    val norm = ((y - topMargin) / plotHeight).coerceIn(0f, 1f)
                    val raw = EqBandSpec.MAX_GAIN_DB -
                        norm * (EqBandSpec.MAX_GAIN_DB - EqBandSpec.MIN_GAIN_DB)
                    return (raw * 10f).roundToInt() / 10f
                }

                detectTapGestures(
                    onDoubleTap = { offset ->
                        currentOnOpenPrecisionEditor(xToBand(offset.x))
                    },
                    onTap = { offset ->
                        val band = xToBand(offset.x)
                        if (offset.y <= topMargin + 6.dp.toPx()) {
                            // Tocar la etiqueta numérica superior abre directamente el diálogo "Valor ajustado"
                            currentOnOpenPrecisionEditor(band)
                        } else {
                            currentOnSingleBandChange(band, yToGainDb(offset.y))
                        }
                    }
                )
            }
            .pointerInput("vertical_fine", isFineScrollMode, isEnabled) {
                val leftMargin = 34.dp.toPx()
                val rightMargin = 12.dp.toPx()
                val topMargin = topPlotMarginDp.toPx()
                val bottomMargin = 24.dp.toPx()
                val plotWidth = (size.width - leftMargin - rightMargin).coerceAtLeast(1f)
                val plotHeight = (size.height - topMargin - bottomMargin).coerceAtLeast(1f)

                var lockedBand = -1

                fun xToBand(x: Float): Int {
                    val f = ((x - leftMargin) / plotWidth).coerceIn(0f, 1f)
                    return (f * (EqBandSpec.BAND_COUNT - 1)).roundToInt()
                        .coerceIn(0, EqBandSpec.BAND_COUNT - 1)
                }

                fun yToGainDb(y: Float): Float {
                    val norm = ((y - topMargin) / plotHeight).coerceIn(0f, 1f)
                    val raw = EqBandSpec.MAX_GAIN_DB -
                        norm * (EqBandSpec.MAX_GAIN_DB - EqBandSpec.MIN_GAIN_DB)
                    return (raw * 10f).roundToInt() / 10f
                }

                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        lockedBand = xToBand(startOffset.x)
                        currentOnActiveBandChange(lockedBand)
                        currentOnSingleBandChange(lockedBand, yToGainDb(startOffset.y))
                    },
                    onDragEnd = {
                        lockedBand = -1
                        currentOnActiveBandChange(null)
                    },
                    onDragCancel = {
                        lockedBand = -1
                        currentOnActiveBandChange(null)
                    },
                    onVerticalDrag = { change, _ ->
                        if (lockedBand in 0 until EqBandSpec.BAND_COUNT) {
                            currentOnSingleBandChange(lockedBand, yToGainDb(change.position.y))
                            change.consume()
                        }
                    }
                )
            }
    }

    Canvas(modifier = modifier.then(gestureModifier)) {
        val leftMargin = 34.dp.toPx()
        val rightMargin = 12.dp.toPx()
        val topMargin = topPlotMarginDp.toPx()
        val bottomMargin = 24.dp.toPx()

        val plotLeft = leftMargin
        val plotRight = size.width - rightMargin
        val plotTop = topMargin
        val plotBottom = size.height - bottomMargin
        val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
        val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

        fun bandX(index: Int): Float =
            plotLeft + (index.toFloat() / (EqBandSpec.BAND_COUNT - 1)) * plotWidth

        fun gainY(db: Float): Float {
            val norm = (EqBandSpec.MAX_GAIN_DB - db) /
                (EqBandSpec.MAX_GAIN_DB - EqBandSpec.MIN_GAIN_DB)
            return plotTop + norm * plotHeight
        }

        val zeroY = gainY(0f)

        DB_GRID_LEVELS.forEach { db ->
            val y = gainY(db)
            val isZero = db == 0f
            drawLine(
                color = if (isZero) AuraColors.ZeroLine else AuraColors.GridLine,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (isZero) 1.5.dp.toPx() else 1.dp.toPx()
            )
            val measured = dbLabelLayouts.getValue(db)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (plotLeft - measured.size.width - 6.dp.toPx()).coerceAtLeast(2f),
                    y = y - measured.size.height / 2f
                )
            )
        }

        for (i in 0 until EqBandSpec.BAND_COUNT) {
            val x = bandX(i)
            val showLabel = isFineScrollMode || i in KEY_LABEL_INDICES_COMPACT
            if (showLabel) {
                drawLine(
                    color = AuraColors.GridLine,
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = 1.dp.toPx()
                )
                val measured = freqLabelLayouts[i]
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (x - measured.size.width / 2f)
                            .coerceIn(plotLeft, size.width - measured.size.width - 2f),
                        y = plotBottom + 6.dp.toPx()
                    )
                )
            }

            // En modo Zoom (ajuste fino), mostramos los valores dB arriba de cada banda (tocables para editar)
            if (isFineScrollMode) {
                val g = bandGainsDb.getOrElse(i) { 0f }
                val sign = if (g > 0f) "+" else ""
                val text = "$sign${String.format(Locale.US, "%.1f", g)}"
                val valStyle = if (abs(g) > 0.05f) {
                    topValueStyle.copy(color = AuraColors.AccentCrimson)
                } else {
                    topValueStyle
                }
                val measuredVal = textMeasurer.measure(text, valStyle)
                drawText(
                    textLayoutResult = measuredVal,
                    topLeft = Offset(
                        x = (x - measuredVal.size.width / 2f)
                            .coerceIn(plotLeft, size.width - measuredVal.size.width - 2f),
                        y = 4.dp.toPx()
                    )
                )
            }
        }

        val points = List(EqBandSpec.BAND_COUNT) { i ->
            Offset(bandX(i), gainY(bandGainsDb.getOrElse(i) { 0f }))
        }

        val curvePath = buildSmoothClampedPath(points, plotTop, plotBottom)
        val fillPath = Path().apply {
            addPath(curvePath)
            lineTo(points.last().x, zeroY)
            lineTo(points.first().x, zeroY)
            close()
        }

        val strokeColor = if (isEnabled) AuraColors.AccentCrimson else AuraColors.BypassStroke
        if (isEnabled) {
            drawPath(path = fillPath, color = AuraColors.AccentCrimsonFill)
        }

        drawPath(
            path = curvePath,
            color = strokeColor,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        drawBandNodes(
            points = points,
            bandGainsDb = bandGainsDb,
            isEnabled = isEnabled,
            isFineScrollMode = isFineScrollMode,
            activeBandIndex = activeBandIndex,
            plotTop = plotTop,
            plotBottom = plotBottom
        )
    }
}

private fun DrawScope.drawBandNodes(
    points: List<Offset>,
    bandGainsDb: List<Float>,
    isEnabled: Boolean,
    isFineScrollMode: Boolean,
    activeBandIndex: Int?,
    plotTop: Float,
    plotBottom: Float
) {
    val activeColor = if (isEnabled) AuraColors.AccentCrimson else AuraColors.BypassStroke

    if (activeBandIndex != null && activeBandIndex in points.indices) {
        val activePoint = points[activeBandIndex]
        drawLine(
            color = AuraColors.AccentCrimson.copy(alpha = 0.45f),
            start = Offset(activePoint.x, plotTop),
            end = Offset(activePoint.x, plotBottom),
            strokeWidth = 1.dp.toPx()
        )
    }

    points.forEachIndexed { index, point ->
        val isActive = index == activeBandIndex
        val hasGain = abs(bandGainsDb.getOrElse(index) { 0f }) > 0.05f
        val shouldDrawDot = isActive || isFineScrollMode || hasGain

        if (shouldDrawDot) {
            val radius = when {
                isActive -> 5.5.dp.toPx()
                isFineScrollMode -> 3.5.dp.toPx()
                else -> 2.4.dp.toPx()
            }
            drawCircle(
                color = if (isActive) AuraColors.TextPrimary else activeColor,
                radius = radius,
                center = point
            )
            if (isActive) {
                drawCircle(
                    color = AuraColors.AccentCrimson,
                    radius = radius,
                    center = point,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

private fun buildSmoothClampedPath(
    points: List<Offset>,
    minY: Float,
    maxY: Float
): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path

    val lastIdx = points.lastIndex
    for (i in 0 until lastIdx) {
        val p0 = points[max(0, i - 1)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[min(lastIdx, i + 2)]

        val dx = (p2.x - p1.x) / 3f
        val m1 = ((p2.y - p0.y) * 0.5f) / 3f
        val m2 = ((p3.y - p1.y) * 0.5f) / 3f

        val segMinY = min(p1.y, p2.y)
        val segMaxY = max(p1.y, p2.y)

        val cp1Y = (p1.y + m1).coerceIn(segMinY.coerceAtLeast(minY), segMaxY.coerceAtMost(maxY))
        val cp2Y = (p2.y - m2).coerceIn(segMinY.coerceAtLeast(minY), segMaxY.coerceAtMost(maxY))

        path.cubicTo(
            p1.x + dx, cp1Y,
            p2.x - dx, cp2Y,
            p2.x, p2.y
        )
    }
    return path
}

private fun interpolateBands(
    startBand: Int,
    startDb: Float,
    endBand: Int,
    endDb: Float
): Map<Int, Float> {
    if (startBand == endBand) return mapOf(endBand to endDb)

    val result = LinkedHashMap<Int, Float>()
    val step = if (endBand > startBand) 1 else -1
    val totalSteps = abs(endBand - startBand)

    var band = startBand
    var stepIndex = 0
    while (true) {
        val t = stepIndex.toFloat() / totalSteps.toFloat()
        val interpolated = startDb + (endDb - startDb) * t
        result[band] = (interpolated * 10f).roundToInt() / 10f
        if (band == endBand) break
        band += step
        stepIndex++
    }
    return result
}
