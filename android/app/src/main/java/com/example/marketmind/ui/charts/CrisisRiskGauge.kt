package com.example.marketmind.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.components.AnimatedFloatText
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Semicircular 0-100 risk score gauge with spring-physics needle, segmented zones,
 * threshold marker, outward ripple on threshold crossing, and 7-day trend sparkline.
 */
@Composable
fun CrisisRiskGauge(
    probability: Float,
    threshold: Float,
    category: String,
    sevenDayTrend: List<Float>,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val clampedTarget = probability.coerceIn(0f, 100f)
    val clampedThreshold = threshold.coerceIn(5f, 95f)

    val animatedRisk by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "riskNeedle"
    )

    val isAboveThreshold = clampedTarget >= clampedThreshold
    var prevAbove by remember { mutableStateOf(isAboveThreshold) }
    val rippleAnim = remember { Animatable(0f) }

    LaunchedEffect(isAboveThreshold, clampedTarget) {
        if (!reducedMotion && (isAboveThreshold && !prevAbove || clampedTarget >= 65f)) {
            rippleAnim.snapTo(0f)
            rippleAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
            )
        }
        prevAbove = isAboveThreshold
    }

    val pulseAlpha = if (reducedMotion) {
        0.25f
    } else {
        val t = rememberInfiniteTransition(label = "gaugePulse")
        val v by t.animateFloat(
            initialValue = 0.18f,
            targetValue = if (isAboveThreshold) 0.55f else 0.34f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (isAboveThreshold) 1100 else 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glowPulse"
        )
        v
    }

    val tone = when {
        clampedTarget >= clampedThreshold + 18f || category.equals("Action", true) || category.equals("Critical", true) ->
            SemanticTone.DANGER
        clampedTarget >= clampedThreshold * 0.72f || category.equals("Watch", true) || category.equals("Moderate", true) ->
            SemanticTone.WATCH
        else -> SemanticTone.CALM
    }
    val statusColor = when (tone) {
        SemanticTone.DANGER -> palette.riskDanger
        SemanticTone.WATCH -> palette.riskWatch
        SemanticTone.CALM -> palette.riskCalm
        SemanticTone.INFO -> palette.accentSecondary
    }
    val statusLabel = when {
        category.equals("Action", true) -> "Sustained Risk Alert"
        category.equals("Watch", true) -> "Elevated Watch"
        clampedTarget >= clampedThreshold * 0.72f -> "Near Watch line"
        else -> "Below Watch line"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Risk score ${String.format(Locale.US, "%.1f", clampedTarget)} out of 100, $statusLabel"
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = size.width.coerceAtMost(size.height * 1.8f) * 0.085f
                val arcDiameter = (size.width - strokeW * 2.2f).coerceAtMost((size.height - strokeW) * 1.75f)
                val radius = arcDiameter / 2f
                val cx = size.width / 2f
                val cy = size.height - 26.dp.toPx()
                val arcTopLeft = Offset(cx - radius, cy - radius)
                val arcSize = Size(arcDiameter, arcDiameter)

                // Concentric outward ripple wave on threshold crossing
                val ripple = rippleAnim.value
                if (ripple in 0.01f..0.99f) {
                    val rippleR = radius * (1f + ripple * 0.34f)
                    drawArc(
                        color = statusColor.copy(alpha = (1f - ripple) * 0.45f),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(cx - rippleR, cy - rippleR),
                        size = Size(rippleR * 2f, rippleR * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Ambient glow behind arc
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(statusColor.copy(alpha = pulseAlpha * 0.55f), Color.Transparent),
                        center = Offset(cx, cy - radius * 0.25f),
                        radius = radius * 1.05f
                    ),
                    radius = radius * 1.05f,
                    center = Offset(cx, cy - radius * 0.25f)
                )

                // Segmented base track
                val trackColor = if (palette.isDark) Color(0xFF1A2438) else Color(0xFFE2E8F0)
                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Subtle zone ticks (0, 25, 50, 75, 100)
                for (i in 0..4) {
                    val angle = PI + (i / 4.0) * PI
                    val r1 = radius - strokeW * 0.72f
                    val r2 = radius + strokeW * 0.72f
                    drawLine(
                        color = palette.textMuted.copy(alpha = 0.55f),
                        start = Offset((cx + r1 * cos(angle)).toFloat(), (cy + r1 * sin(angle)).toFloat()),
                        end = Offset((cx + r2 * cos(angle)).toFloat(), (cy + r2 * sin(angle)).toFloat()),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Active gradient sweep
                val sweep = (animatedRisk.coerceIn(0f, 100f) / 100f) * 180f
                if (sweep > 0.5f) {
                    drawArc(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.riskCalm, palette.riskWatch, palette.riskDanger),
                            startX = cx - radius,
                            endX = cx + radius
                        ),
                        startAngle = 180f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                // Decision threshold laser tick
                val threshAngle = PI + (clampedThreshold / 100.0) * PI
                val tr1 = radius - strokeW * 0.9f
                val tr2 = radius + strokeW * 0.9f
                drawLine(
                    color = palette.riskDanger,
                    start = Offset((cx + tr1 * cos(threshAngle)).toFloat(), (cy + tr1 * sin(threshAngle)).toFloat()),
                    end = Offset((cx + tr2 * cos(threshAngle)).toFloat(), (cy + tr2 * sin(threshAngle)).toFloat()),
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Spring-animated physical needle + hub
                val needleAngle = PI + (animatedRisk.coerceIn(0f, 100f) / 100.0) * PI
                val tipDist = radius - strokeW * 0.25f
                val tailDist = 14.dp.toPx()
                val tip = Offset((cx + tipDist * cos(needleAngle)).toFloat(), (cy + tipDist * sin(needleAngle)).toFloat())
                val tail = Offset((cx - tailDist * cos(needleAngle)).toFloat(), (cy - tailDist * sin(needleAngle)).toFloat())

                drawLine(
                    color = statusColor.copy(alpha = 0.35f),
                    start = tail,
                    end = tip,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (palette.isDark) Color.White else palette.textPrimary,
                    start = tail,
                    end = tip,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = statusColor.copy(alpha = 0.28f),
                    radius = 13.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = if (palette.isDark) Color(0xFF0E1525) else Color.White,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = statusColor,
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 38.dp)
            ) {
                AnimatedFloatText(
                    targetValue = clampedTarget,
                    formatter = { String.format(Locale.US, "%.1f", it) },
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RiskStatusPill(label = statusLabel, tone = tone)
            Text(
                text = "out of 100",
                style = tabularStyle(MaterialTheme.typography.labelSmall),
                color = palette.textMuted
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Watch line: ${String.format(Locale.US, "%.0f", clampedThreshold)} / 100 • early warning",
            style = tabularStyle(MaterialTheme.typography.labelSmall),
            color = palette.textMuted
        )

        if (sevenDayTrend.size >= 2) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "RISK SCORE CHANGE • 7 DAYS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textMuted
                    )
                    val delta7d = sevenDayTrend.last() - sevenDayTrend.first()
                    Text(
                        text = String.format(Locale.US, "%+.1f points", delta7d),
                        style = tabularStyle(MaterialTheme.typography.labelMedium),
                        color = if (delta7d > 0f) palette.riskDanger else palette.riskCalm
                    )
                }
                MiniSparkline(
                    values = sevenDayTrend,
                    color = statusColor,
                    modifier = Modifier
                        .height(34.dp)
                        .fillMaxWidth(0.46f)
                )
            }
        }
    }
}

@Composable
fun MiniSparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 750),
        label = "sparkReveal"
    )
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minVal = values.minOrNull() ?: 0f
        val maxVal = values.maxOrNull() ?: 1f
        val span = (maxVal - minVal).coerceAtLeast(0.01f)
        val pad = 4.dp.toPx()
        val w = size.width - pad * 2f
        val h = size.height - pad * 2f
        val visibleCount = ((values.size - 1) * animProgress).roundToInt().coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        for (i in 0..visibleCount) {
            val x = pad + (i.toFloat() / (values.size - 1)) * w
            val y = pad + h * (1f - (values[i] - minVal) / span)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                val prevX = pad + ((i - 1).toFloat() / (values.size - 1)) * w
                val prevY = pad + h * (1f - (values[i - 1] - minVal) / span)
                val cx = (prevX + x) / 2f
                linePath.cubicTo(cx, prevY, cx, y, x, y)
                fillPath.cubicTo(cx, prevY, cx, y, x, y)
            }
            if (i == visibleCount) {
                fillPath.lineTo(x, size.height)
                fillPath.close()
                drawCircle(color = color, radius = 3.dp.toPx(), center = Offset(x, y))
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent))
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Scrubbable sparkline canvas used inside the upgraded Asset Detail bottom sheet.
 */
@Composable
fun InteractiveSparklineCanvas(
    values: List<Float>,
    lineColor: Color,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember { mutableIntStateOf(-1) }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val idx = if (selectedIdx in values.indices) selectedIdx else values.lastIndex
            val displayVal = values.getOrNull(idx)?.toDouble()
            Text(
                text = if (selectedIdx in values.indices) "Session ${idx + 1} of ${values.size}" else "Touch & drag chart to scrub",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
            Text(
                text = Formatters.formatPrice(displayVal, currencyCode),
                style = tabularStyle(MaterialTheme.typography.labelLarge),
                color = lineColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        if (values.size >= 2) {
                            val idx = ((offset.x / size.width) * (values.size - 1))
                                .roundToInt()
                                .coerceIn(0, values.lastIndex)
                            selectedIdx = idx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                .pointerInput(values) {
                    detectDragGestures(
                        onDragEnd = { selectedIdx = -1 },
                        onDragCancel = { selectedIdx = -1 },
                        onDrag = { change, _ ->
                            if (values.size >= 2) {
                                val idx = ((change.position.x / size.width) * (values.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, values.lastIndex)
                                if (idx != selectedIdx) {
                                    selectedIdx = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    )
                }
        ) {
            if (values.size < 2) return@Canvas
            val minV = values.minOrNull() ?: 0f
            val maxV = values.maxOrNull() ?: 1f
            val span = (maxV - minV).coerceAtLeast(0.01f)
            val pad = 8.dp.toPx()
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f

            val coords = values.mapIndexed { i, v ->
                Offset(pad + (i.toFloat() / (values.size - 1)) * w, pad + h * (1f - (v - minV) / span))
            }

            val linePath = Path().apply {
                moveTo(coords[0].x, coords[0].y)
                for (i in 1 until coords.size) {
                    val cx = (coords[i - 1].x + coords[i].x) / 2f
                    cubicTo(cx, coords[i - 1].y, cx, coords[i].y, coords[i].x, coords[i].y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, size.height)
                lineTo(coords.first().x, size.height)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent))
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (selectedIdx in coords.indices) {
                val p = coords[selectedIdx]
                drawLine(
                    color = palette.textMuted.copy(alpha = 0.6f),
                    start = Offset(p.x, 0f),
                    end = Offset(p.x, size.height),
                    strokeWidth = 1.4.dp.toPx()
                )
                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = p)
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = p)
            }
        }
    }
}
