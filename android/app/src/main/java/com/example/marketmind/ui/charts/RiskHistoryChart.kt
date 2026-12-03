package com.example.marketmind.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.example.marketmind.ui.views.RiskPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Smooth historical crisis risk chart with regime-tinted probability bands,
 * animated threshold line, and magnetic haptic scrubbing crosshair.
 */
@Composable
fun RiskHistoryChart(
    points: List<RiskPoint>,
    threshold: Float,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember { mutableIntStateOf(-1) }

    val drawProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(points.size, reducedMotion) {
        if (reducedMotion) {
            drawProgress.snapTo(1f)
        } else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM dd", Locale.getDefault()) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Floating readout header bar
        val activePoint = points.getOrNull(selectedIdx) ?: points.lastOrNull()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedIdx in points.indices && activePoint != null) {
                    "Inspected: ${dateFormatter.format(Date(activePoint.timestamp))}"
                } else {
                    "Drag across curve to inspect historical sessions"
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            if (activePoint != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.surfaceChip,
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    val c = when {
                        activePoint.probability >= threshold + 15f -> palette.riskDanger
                        activePoint.probability >= threshold * 0.75f -> palette.riskWatch
                        else -> palette.riskCalm
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f%%", activePoint.probability),
                        style = tabularStyle(MaterialTheme.typography.labelMedium),
                        color = c,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            if (points.isEmpty()) {
                Text(
                    text = "No historical risk observations yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(points) {
                            detectTapGestures { pos ->
                                val padLeft = 36.dp.toPx()
                                val padRight = 10.dp.toPx()
                                val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                                val frac = ((pos.x - padLeft) / chartW).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        .pointerInput(points) {
                            detectDragGestures(
                                onDragEnd = { selectedIdx = -1 },
                                onDragCancel = { selectedIdx = -1 },
                                onDrag = { change, _ ->
                                    val padLeft = 36.dp.toPx()
                                    val padRight = 10.dp.toPx()
                                    val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                                    val frac = ((change.position.x - padLeft) / chartW).coerceIn(0f, 1f)
                                    val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                    if (idx != selectedIdx) {
                                        selectedIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            )
                        }
                ) {
                    val padLeft = 36.dp.toPx()
                    val padRight = 10.dp.toPx()
                    val padTop = 12.dp.toPx()
                    val padBottom = 26.dp.toPx()
                    val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                    fun yForPct(pct: Float): Float = padTop + chartH * (1f - pct.coerceIn(0f, 100f) / 100f)

                    // Tinted regime background bands behind the curve
                    val y100 = yForPct(100f)
                    val yThresh = yForPct(threshold)
                    val yCalmMax = yForPct((threshold * 0.72f).coerceAtLeast(25f))
                    val y0 = yForPct(0f)

                    drawRect(
                        color = palette.riskDanger.copy(alpha = if (palette.isDark) 0.08f else 0.06f),
                        topLeft = Offset(padLeft, y100),
                        size = Size(chartW, (yThresh - y100).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = palette.riskWatch.copy(alpha = if (palette.isDark) 0.07f else 0.05f),
                        topLeft = Offset(padLeft, yThresh),
                        size = Size(chartW, (yCalmMax - yThresh).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = palette.riskCalm.copy(alpha = if (palette.isDark) 0.06f else 0.04f),
                        topLeft = Offset(padLeft, yCalmMax),
                        size = Size(chartW, (y0 - yCalmMax).coerceAtLeast(0f))
                    )

                    // Horizontal gridlines
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(0f, 25f, 50f, 75f, 100f).forEach { lvl ->
                        val y = yForPct(lvl)
                        drawLine(
                            color = palette.borderSubtle,
                            start = Offset(padLeft, y),
                            end = Offset(padLeft + chartW, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    // Watch threshold dashed line
                    drawLine(
                        color = palette.riskDanger.copy(alpha = 0.85f),
                        start = Offset(padLeft, yThresh),
                        end = Offset(padLeft + chartW, yThresh),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )

                    val coords = points.mapIndexed { idx, pt ->
                        val x = padLeft + (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * chartW
                        Offset(x, yForPct(pt.probability))
                    }

                    val linePath = Path().apply {
                        moveTo(coords[0].x, coords[0].y)
                        for (i in 1 until coords.size) {
                            val cx = (coords[i - 1].x + coords[i].x) / 2f
                            cubicTo(cx, coords[i - 1].y, cx, coords[i].y, coords[i].x, coords[i].y)
                        }
                    }
                    val areaPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, y0)
                        lineTo(coords.first().x, y0)
                        close()
                    }

                    clipRect(left = padLeft, top = 0f, right = padLeft + chartW * drawProgress.value, bottom = size.height) {
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(palette.accentSecondary.copy(alpha = 0.34f), Color.Transparent),
                                startY = padTop,
                                endY = y0
                            )
                        )
                        drawPath(
                            path = linePath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(palette.accentSecondary, palette.accent),
                                startX = padLeft,
                                endX = padLeft + chartW
                            ),
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Active crosshair
                    if (selectedIdx in coords.indices) {
                        val p = coords[selectedIdx]
                        drawLine(
                            color = palette.accent.copy(alpha = 0.75f),
                            start = Offset(p.x, padTop),
                            end = Offset(p.x, y0),
                            strokeWidth = 1.4.dp.toPx()
                        )
                        drawCircle(color = palette.accent.copy(alpha = 0.25f), radius = 11.dp.toPx(), center = p)
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = p)
                        drawCircle(color = palette.accent, radius = 3.5.dp.toPx(), center = p)
                    }
                }

                // Y-axis labels
                Column(
                    modifier = Modifier
                        .padding(top = 6.dp, bottom = 20.dp)
                        .height(184.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("100%", "50%", "0%").forEach { lbl ->
                        Text(
                            text = lbl,
                            style = tabularStyle(MaterialTheme.typography.labelSmall),
                            color = palette.textMuted
                        )
                    }
                }

                // X-axis first/mid/last labels
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 36.dp, end = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val first = points.first()
                    val mid = points[points.size / 2]
                    val last = points.last()
                    listOf(first, mid, last).forEach { pt ->
                        Text(
                            text = Formatters.formatDate(pt.timestamp).substringBefore(","),
                            style = tabularStyle(MaterialTheme.typography.labelSmall),
                            color = palette.textMuted
                        )
                    }
                }
            }
        }
    }
}
