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
import com.example.marketmind.ui.views.PerformancePoint
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Interactive Performance Chart supporting Cumulative Return & Underwater Drawdown views
 * with smooth curve transitions and magnetic haptic crosshair scrubbing.
 */
@Composable
fun InteractivePerformanceChart(
    points: List<PerformancePoint>,
    benchmarkLabel: String,
    underwaterMode: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember { mutableIntStateOf(-1) }

    val displaySeries = remember(points, underwaterMode) {
        if (!underwaterMode || points.isEmpty()) {
            points
        } else {
            var pPeak = 100f
            var bPeak = 100f
            points.map { pt ->
                val pEq = 100f + pt.portfolioReturn
                val bEq = 100f + pt.benchmarkReturn
                pPeak = max(pPeak, pEq)
                bPeak = max(bPeak, bEq)
                val pDd = ((pEq / pPeak) - 1f) * 100f
                val bDd = ((bEq / bPeak) - 1f) * 100f
                pt.copy(portfolioReturn = pDd, benchmarkReturn = bDd)
            }
        }
    }

    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(displaySeries.size, benchmarkLabel, underwaterMode, reducedMotion) {
        selectedIdx = -1
        if (reducedMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(durationMillis = 720, easing = FastOutSlowInEasing))
        }
    }

    val active = displaySeries.getOrNull(selectedIdx) ?: displaySeries.lastOrNull()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (active != null) {
                val alpha = active.portfolioReturn - active.benchmarkReturn
                Text(
                    text = "${Formatters.formatDate(active.timestamp).substringBefore(",")} • Port ${
                        String.format(Locale.US, "%+.1f%%", active.portfolioReturn)
                    }",
                    style = tabularStyle(MaterialTheme.typography.labelMedium),
                    color = palette.accentSecondary
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.surfaceChip,
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Text(
                        text = String.format(Locale.US, "Alpha %+.1f%%", alpha),
                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                        color = if (alpha >= 0f) palette.marketPositive else palette.marketNegative,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            if (displaySeries.size < 2) {
                Text(
                    text = "No performance observations available for this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(displaySeries) {
                            detectTapGestures { pos ->
                                val padL = 40.dp.toPx()
                                val padR = 10.dp.toPx()
                                val w = (size.width - padL - padR).coerceAtLeast(1f)
                                val frac = ((pos.x - padL) / w).coerceIn(0f, 1f)
                                selectedIdx = (frac * (displaySeries.size - 1)).roundToInt().coerceIn(0, displaySeries.lastIndex)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        .pointerInput(displaySeries) {
                            detectDragGestures(
                                onDragEnd = { selectedIdx = -1 },
                                onDragCancel = { selectedIdx = -1 },
                                onDrag = { change, _ ->
                                    val padL = 40.dp.toPx()
                                    val padR = 10.dp.toPx()
                                    val w = (size.width - padL - padR).coerceAtLeast(1f)
                                    val frac = ((change.position.x - padL) / w).coerceIn(0f, 1f)
                                    val idx = (frac * (displaySeries.size - 1)).roundToInt().coerceIn(0, displaySeries.lastIndex)
                                    if (idx != selectedIdx) {
                                        selectedIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            )
                        }
                ) {
                    val padL = 40.dp.toPx()
                    val padR = 10.dp.toPx()
                    val padT = 12.dp.toPx()
                    val padB = 22.dp.toPx()
                    val w = (size.width - padL - padR).coerceAtLeast(1f)
                    val h = (size.height - padT - padB).coerceAtLeast(1f)

                    val maxV = (displaySeries.maxOf { maxOf(it.portfolioReturn, it.benchmarkReturn) } + 1f)
                        .coerceAtLeast(if (underwaterMode) 0f else 3f)
                    val minV = (displaySeries.minOf { minOf(it.portfolioReturn, it.benchmarkReturn) } - 1f)
                        .coerceAtMost(if (underwaterMode) -3f else -2f)
                    val span = (maxV - minV).coerceAtLeast(1f)

                    fun yFor(v: Float) = padT + h * (1f - (v - minV) / span)

                    // Horizontal dashed grid + 0% axis
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(minV, (minV + maxV) / 2f, maxV).forEach { lvl ->
                        val y = yFor(lvl)
                        drawLine(
                            color = palette.borderSubtle,
                            start = Offset(padL, y),
                            end = Offset(padL + w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                    if (0f in minV..maxV) {
                        val yZero = yFor(0f)
                        drawLine(
                            color = palette.borderSpecular,
                            start = Offset(padL, yZero),
                            end = Offset(padL + w, yZero),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }

                    val portPts = displaySeries.mapIndexed { idx, pt ->
                        Offset(padL + (idx.toFloat() / (displaySeries.size - 1)) * w, yFor(pt.portfolioReturn))
                    }
                    val benchPts = displaySeries.mapIndexed { idx, pt ->
                        Offset(padL + (idx.toFloat() / (displaySeries.size - 1)) * w, yFor(pt.benchmarkReturn))
                    }

                    val portPath = Path().apply {
                        moveTo(portPts[0].x, portPts[0].y)
                        for (i in 1 until portPts.size) {
                            val cx = (portPts[i - 1].x + portPts[i].x) / 2f
                            cubicTo(cx, portPts[i - 1].y, cx, portPts[i].y, portPts[i].x, portPts[i].y)
                        }
                    }
                    val benchPath = Path().apply {
                        moveTo(benchPts[0].x, benchPts[0].y)
                        for (i in 1 until benchPts.size) {
                            val cx = (benchPts[i - 1].x + benchPts[i].x) / 2f
                            cubicTo(cx, benchPts[i - 1].y, cx, benchPts[i].y, benchPts[i].x, benchPts[i].y)
                        }
                    }
                    val baselineY = if (underwaterMode) yFor(0f) else (size.height - padB)
                    val areaPath = Path().apply {
                        addPath(portPath)
                        lineTo(portPts.last().x, baselineY)
                        lineTo(portPts.first().x, baselineY)
                        close()
                    }

                    val mainColor = if (underwaterMode) palette.riskDanger else palette.accentSecondary

                    clipRect(left = padL, top = 0f, right = padL + w * reveal.value, bottom = size.height) {
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(mainColor.copy(alpha = 0.28f), Color.Transparent),
                                startY = if (underwaterMode) baselineY else padT,
                                endY = if (underwaterMode) size.height - padB else baselineY
                            )
                        )
                        drawPath(
                            path = benchPath,
                            color = palette.textMuted.copy(alpha = 0.85f),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                        drawPath(
                            path = portPath,
                            color = mainColor,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    if (selectedIdx in portPts.indices) {
                        val pp = portPts[selectedIdx]
                        val bp = benchPts[selectedIdx]
                        drawLine(
                            color = palette.accent.copy(alpha = 0.7f),
                            start = Offset(pp.x, padT),
                            end = Offset(pp.x, size.height - padB),
                            strokeWidth = 1.3.dp.toPx()
                        )
                        drawCircle(color = palette.textMuted, radius = 4.5.dp.toPx(), center = bp)
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = pp)
                        drawCircle(color = mainColor, radius = 4.dp.toPx(), center = pp)
                    }
                }

                val maxV = (displaySeries.maxOf { maxOf(it.portfolioReturn, it.benchmarkReturn) } + 1f)
                    .coerceAtLeast(if (underwaterMode) 0f else 3f)
                val minV = (displaySeries.minOf { minOf(it.portfolioReturn, it.benchmarkReturn) } - 1f)
                    .coerceAtMost(if (underwaterMode) -3f else -2f)

                Column(
                    modifier = Modifier
                        .padding(top = 6.dp, bottom = 18.dp)
                        .height(186.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(String.format(Locale.US, "%+.0f%%", maxV), style = tabularStyle(MaterialTheme.typography.labelSmall), color = palette.textMuted)
                    Text(String.format(Locale.US, "%+.0f%%", minV), style = tabularStyle(MaterialTheme.typography.labelSmall), color = palette.textMuted)
                }
            }
        }
    }
}
