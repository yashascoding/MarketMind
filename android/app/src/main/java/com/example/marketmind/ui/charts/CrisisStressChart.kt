package com.example.marketmind.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.marketmind.domain.engine.CrisisPoint
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.theme.LocalCurrencyCode
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import kotlin.math.roundToInt

/**
 * Animated dual-curve drawdown playback comparing Static 60/20/20 vs. MarketMind Hedged
 * over a 30-session crisis stress simulation.
 */
@Composable
fun CrisisStressChart(
    points: List<CrisisPoint>,
    capitalInr: Double,
    replayTrigger: Int,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val currency = LocalCurrencyCode.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember { mutableIntStateOf(-1) }

    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(replayTrigger, points.size, reducedMotion) {
        selectedIdx = -1
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1250, easing = FastOutSlowInEasing))
        }
    }

    val inspected = points.getOrNull(selectedIdx) ?: points.lastOrNull()

    Column(modifier = modifier.fillMaxWidth()) {
        if (inspected != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Day ${inspected.dayIndex} • Hedged ${
                        Formatters.formatCapital(capitalInr * (inspected.hedgedPortfolioValue / 100.0), currency, compact = true)
                    }",
                    style = tabularStyle(MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)),
                    color = palette.riskCalm
                )
                Text(
                    text = "Static ${
                        Formatters.formatCapital(capitalInr * (inspected.staticBenchmarkValue / 100.0), currency, compact = true)
                    }",
                    style = tabularStyle(MaterialTheme.typography.labelMedium),
                    color = palette.riskDanger
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectTapGestures { pos ->
                            if (points.size >= 2) {
                                val padL = 38.dp.toPx()
                                val padR = 10.dp.toPx()
                                val w = (size.width - padL - padR).coerceAtLeast(1f)
                                val frac = ((pos.x - padL) / w).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectDragGestures(
                            onDragEnd = { selectedIdx = -1 },
                            onDragCancel = { selectedIdx = -1 },
                            onDrag = { change, _ ->
                                if (points.size >= 2) {
                                    val padL = 38.dp.toPx()
                                    val padR = 10.dp.toPx()
                                    val w = (size.width - padL - padR).coerceAtLeast(1f)
                                    val frac = ((change.position.x - padL) / w).coerceIn(0f, 1f)
                                    val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                    if (idx != selectedIdx) {
                                        selectedIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        )
                    }
            ) {
                if (points.size < 2) return@Canvas
                val padL = 38.dp.toPx()
                val padR = 10.dp.toPx()
                val padT = 10.dp.toPx()
                val padB = 18.dp.toPx()
                val w = (size.width - padL - padR).coerceAtLeast(1f)
                val h = (size.height - padT - padB).coerceAtLeast(1f)

                val minV = (points.minOf { minOf(it.staticBenchmarkValue, it.hedgedPortfolioValue) } - 3f)
                    .coerceAtMost(95f)
                val maxV = (points.maxOf { maxOf(it.staticBenchmarkValue, it.hedgedPortfolioValue) } + 2f)
                    .coerceAtLeast(102f)
                val span = (maxV - minV).coerceAtLeast(1f)

                fun yFor(v: Float) = padT + h * (1f - (v - minV) / span)

                // 100 baseline dashed
                val y100 = yFor(100f)
                drawLine(
                    color = palette.borderSpecular,
                    start = Offset(padL, y100),
                    end = Offset(padL + w, y100),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )

                val staticPts = points.mapIndexed { i, pt ->
                    Offset(padL + (i.toFloat() / (points.size - 1)) * w, yFor(pt.staticBenchmarkValue))
                }
                val hedgedPts = points.mapIndexed { i, pt ->
                    Offset(padL + (i.toFloat() / (points.size - 1)) * w, yFor(pt.hedgedPortfolioValue))
                }

                val staticPath = Path().apply {
                    moveTo(staticPts[0].x, staticPts[0].y)
                    for (i in 1 until staticPts.size) {
                        val cx = (staticPts[i - 1].x + staticPts[i].x) / 2f
                        cubicTo(cx, staticPts[i - 1].y, cx, staticPts[i].y, staticPts[i].x, staticPts[i].y)
                    }
                }
                val hedgedPath = Path().apply {
                    moveTo(hedgedPts[0].x, hedgedPts[0].y)
                    for (i in 1 until hedgedPts.size) {
                        val cx = (hedgedPts[i - 1].x + hedgedPts[i].x) / 2f
                        cubicTo(cx, hedgedPts[i - 1].y, cx, hedgedPts[i].y, hedgedPts[i].x, hedgedPts[i].y)
                    }
                }

                // Cushion area between Hedged and Static curves
                val cushionPath = Path().apply {
                    addPath(hedgedPath)
                    for (i in staticPts.lastIndex downTo 0) {
                        lineTo(staticPts[i].x, staticPts[i].y)
                    }
                    close()
                }

                clipRect(left = padL, top = 0f, right = padL + w * progress.value, bottom = size.height) {
                    drawPath(
                        path = cushionPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(palette.riskCalm.copy(alpha = 0.25f), Color.Transparent),
                            startY = padT,
                            endY = size.height - padB
                        )
                    )
                    drawPath(
                        path = staticPath,
                        color = palette.riskDanger,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                        )
                    )
                    drawPath(
                        path = hedgedPath,
                        color = palette.riskCalm,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (selectedIdx in hedgedPts.indices) {
                    val hp = hedgedPts[selectedIdx]
                    val sp = staticPts[selectedIdx]
                    drawLine(
                        color = palette.textMuted.copy(alpha = 0.6f),
                        start = Offset(hp.x, padT),
                        end = Offset(hp.x, size.height - padB),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawCircle(color = palette.riskDanger, radius = 4.5.dp.toPx(), center = sp)
                    drawCircle(color = Color.White, radius = 6.dp.toPx(), center = hp)
                    drawCircle(color = palette.riskCalm, radius = 4.dp.toPx(), center = hp)
                }
            }

            Column(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 14.dp)
                    .height(156.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("100", style = tabularStyle(MaterialTheme.typography.labelSmall), color = palette.textMuted)
                Text("Loss", style = tabularStyle(MaterialTheme.typography.labelSmall), color = palette.textMuted)
            }
        }
    }
}
