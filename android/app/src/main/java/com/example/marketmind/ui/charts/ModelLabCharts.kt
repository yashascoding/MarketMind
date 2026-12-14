package com.example.marketmind.ui.charts

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.marketmind.domain.model.CalibrationBin
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.example.marketmind.ui.views.ModelBarItem
import java.util.Locale

/**
 * Interactive 4-stage AI Pipeline Flow Diagram with animated traveling data-packet pulses.
 */
@Composable
fun AnimatedPipelineDiagram(
    selectedStage: Int,
    onSelectStage: (Int) -> Unit,
    sequenceLength: Int = 20,
    featureCount: Int = 128,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    val pulseProgress = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "pipelinePulse")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "packet"
        )
        anim
    }

    val stages = listOf(
        "15 CSVs" to "Aligned",
        "$featureCount Feat" to "1D Lag",
        "LSTM+HMM" to "${sequenceLength}d Seq",
        "Policy" to "Target Wt"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp),
            contentAlignment = Alignment.Center
        ) {
            // Animated connector track & traveling data pulse behind nodes
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp)
                    .height(20.dp)
            ) {
                val y = size.height / 2f
                drawLine(
                    color = palette.borderSpecular,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val pulseX = size.width * pulseProgress
                drawCircle(
                    color = palette.accent.copy(alpha = 0.35f),
                    radius = 7.dp.toPx(),
                    center = Offset(pulseX, y)
                )
                drawCircle(
                    color = palette.accent,
                    radius = 3.5.dp.toPx(),
                    center = Offset(pulseX, y)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stages.forEachIndexed { idx, (title, sub) ->
                    val isSelected = idx == selectedStage
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStage(idx)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) palette.surfaceElevated else palette.surfaceChip,
                        border = BorderStroke(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) palette.accent else palette.borderSubtle
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = title,
                                style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                                color = if (isSelected) palette.accent else palette.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Smoothly morphing horizontal bars for Model Duel without collapsing to 0 on metric switch.
 */
@Composable
fun MorphingModelBars(
    items: List<ModelBarItem>,
    scaleMax: Float,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items.forEach { item ->
            val fractionTarget = (item.score / scaleMax.coerceAtLeast(0.01f)).coerceIn(0.03f, 1f)
            val animFraction by animateFloatAsState(
                targetValue = fractionTarget,
                animationSpec = if (reducedMotion) tween(0) else spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "bar_${item.label}"
            )
            val barColor = Color(item.color)

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = item.formattedValue,
                        style = tabularStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)),
                        color = barColor
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = palette.surfaceChip,
                        size = size,
                        cornerRadius = corner
                    )
                    val activeW = (size.width * animFraction).coerceAtLeast(size.height)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(barColor.copy(alpha = 0.65f), barColor),
                            startX = 0f,
                            endX = activeW
                        ),
                        size = Size(activeW, size.height),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

/**
 * Calibration Curve comparing empirical predicted risk score bins vs. observed event rates.
 */
@Composable
fun CalibrationPreviewChart(
    bins: List<CalibrationBin>,
    brierScore: Double?,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    if (bins.isEmpty()) {
        Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(
                text = "Calibration bins unavailable from this backend payload.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            brierScore?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = String.format(Locale.US, "Test Brier Score: %.3f (Uncalibrated)", it),
                    style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                    color = palette.accent
                )
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padL = 28.dp.toPx()
                val padR = 12.dp.toPx()
                val padT = 10.dp.toPx()
                val padB = 22.dp.toPx()
                val w = (size.width - padL - padR).coerceAtLeast(1f)
                val h = (size.height - padT - padB).coerceAtLeast(1f)

                fun pt(xFrac: Float, yFrac: Float) =
                    Offset(padL + xFrac.coerceIn(0f, 1f) * w, padT + h * (1f - yFrac.coerceIn(0f, 1f)))

                // Perfect calibration diagonal
                drawLine(
                    color = palette.textMuted.copy(alpha = 0.7f),
                    start = pt(0f, 0f),
                    end = pt(1f, 1f),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )

                val curve = Path()
                bins.forEachIndexed { idx, bin ->
                    val p = pt(bin.meanPredictedScore, bin.observedEventRate)
                    if (idx == 0) curve.moveTo(p.x, p.y) else curve.lineTo(p.x, p.y)
                }
                drawPath(
                    path = curve,
                    color = palette.accentSecondary,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )
                bins.forEach { bin ->
                    val p = pt(bin.meanPredictedScore, bin.observedEventRate)
                    drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = p)
                    drawCircle(color = palette.accentSecondary, radius = 2.8.dp.toPx(), center = p)
                }
            }
            Text(
                text = "Perfect diagonal",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 6.dp)
            )
            Text(
                text = "LSTM Class-Weighted Curve",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentSecondary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 22.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Predicted Stress Score (Low -> High)",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
            Text(
                text = brierScore?.let { String.format(Locale.US, "Brier: %.3f (Uncalibrated)", it) } ?: "Brier: --",
                style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                color = palette.accent
            )
        }
    }
}

/**
 * Compact live morphing Policy Donut used inside the AI Lab Policy Stress Sandbox.
 */
@Composable
fun MiniPolicyDonut(
    niftyPct: Float,
    goldPct: Float,
    bondsPct: Float,
    policyName: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val animNifty by animateFloatAsState(
        targetValue = niftyPct / 100f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "sbNifty"
    )
    val animGold by animateFloatAsState(
        targetValue = goldPct / 100f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "sbGold"
    )
    val animBonds by animateFloatAsState(
        targetValue = bondsPct / 100f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "sbBonds"
    )

    Box(
        modifier = modifier.size(116.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 15.dp.toPx()
            val r = (size.minDimension / 2f) - stroke * 0.7f
            val center = Offset(size.width / 2f, size.height / 2f)
            val gap = 3f
            var start = -90f
            listOf(
                animNifty to palette.assetEquity,
                animGold to palette.assetGold,
                animBonds to palette.assetBonds
            ).forEach { (frac, col) ->
                val raw = frac * 360f
                drawArc(
                    color = col,
                    startAngle = start + gap / 2f,
                    sweepAngle = (raw - gap).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = stroke)
                )
                start += raw
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = policyName,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
            Text(
                text = String.format(Locale.US, "%.0f/%.0f/%.0f", niftyPct, goldPct, bondsPct),
                style = tabularStyle(MaterialTheme.typography.labelSmall),
                color = palette.textSecondary
            )
        }
    }
}
