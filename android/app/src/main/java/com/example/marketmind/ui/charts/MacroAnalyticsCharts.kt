package com.example.marketmind.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.marketmind.domain.engine.MacroRadarProfile
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.example.marketmind.ui.views.RegimeSegment
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 5-Axis Macro Stress Radar spider chart powered by QuantSimulator.getMacroRadarProfile(),
 * smoothly morphing polygon vertices between Calm, Volatile, and Bearish regimes.
 */
@Composable
fun MacroRadarChart(
    profile: MacroRadarProfile,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val axes = profile.axes

    val animatedValues = axes.mapIndexed { idx, (_, value) ->
        val anim by animateFloatAsState(
            targetValue = (value / 100f).coerceIn(0.08f, 1f),
            animationSpec = if (reducedMotion) tween(0) else spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "radarAxis_$idx"
        )
        anim
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(236.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (axes.isEmpty()) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.34f
            val count = axes.size

            // Concentric pentagon rings (25%, 50%, 75%, 100%)
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { ring ->
                val ringPath = Path()
                for (i in 0 until count) {
                    val angle = -PI / 2.0 + (2.0 * PI * i / count)
                    val x = (cx + maxR * ring * cos(angle)).toFloat()
                    val y = (cy + maxR * ring * sin(angle)).toFloat()
                    if (i == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
                }
                ringPath.close()
                drawPath(
                    path = ringPath,
                    color = palette.borderSubtle,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Spokes
            for (i in 0 until count) {
                val angle = -PI / 2.0 + (2.0 * PI * i / count)
                val endX = (cx + maxR * cos(angle)).toFloat()
                val endY = (cy + maxR * sin(angle)).toFloat()
                drawLine(
                    color = palette.borderSubtle,
                    start = Offset(cx, cy),
                    end = Offset(endX, endY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Active stress polygon
            val polyPath = Path()
            val pts = mutableListOf<Offset>()
            for (i in 0 until count) {
                val angle = -PI / 2.0 + (2.0 * PI * i / count)
                val r = maxR * animatedValues[i]
                val pt = Offset((cx + r * cos(angle)).toFloat(), (cy + r * sin(angle)).toFloat())
                pts.add(pt)
                if (i == 0) polyPath.moveTo(pt.x, pt.y) else polyPath.lineTo(pt.x, pt.y)
            }
            polyPath.close()

            drawPath(
                path = polyPath,
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.38f), accentColor.copy(alpha = 0.14f)),
                    center = Offset(cx, cy),
                    radius = maxR
                )
            )
            drawPath(
                path = polyPath,
                color = accentColor,
                style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round)
            )
            pts.forEach { p ->
                drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = p)
                drawCircle(color = accentColor, radius = 3.dp.toPx(), center = p)
            }
        }

        // Axis labels positioned cleanly around the pentagon
        val labelPositions = listOf(
            Alignment.TopCenter,
            Alignment.TopEnd,
            Alignment.BottomEnd,
            Alignment.BottomStart,
            Alignment.TopStart
        )
        axes.forEachIndexed { idx, (label, value) ->
            val align = labelPositions.getOrElse(idx) { Alignment.Center }
            val padModifier = when (idx) {
                0 -> Modifier.padding(top = 2.dp)
                1 -> Modifier.padding(top = 48.dp, end = 6.dp)
                2 -> Modifier.padding(bottom = 12.dp, end = 12.dp)
                3 -> Modifier.padding(bottom = 12.dp, start = 12.dp)
                else -> Modifier.padding(top = 48.dp, start = 6.dp)
            }
            Column(
                modifier = Modifier
                    .align(align)
                    .then(padModifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textSecondary
                )
                Text(
                    text = "${value.toInt()}",
                    style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                    color = accentColor
                )
            }
        }
    }
}

/**
 * Interactive 6x6 Cross-Asset Correlation Matrix powered by QuantSimulator.correlationMatrix().
 */
@Composable
fun CorrelationHeatmap(
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current
    val assets = QuantSimulator.heatmapAssets
    val matrix = remember { QuantSimulator.correlationMatrix() }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(2) } // Default: NIFTY vs VIX (-0.68)

    Column(modifier = modifier.fillMaxWidth()) {
        // Column header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.weight(1.1f))
            assets.forEachIndexed { colIdx, name ->
                Text(
                    text = name.take(5),
                    style = tabularStyle(MaterialTheme.typography.labelSmall),
                    color = if (colIdx == selectedCol) palette.accent else palette.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))

        assets.forEachIndexed { r, rowName ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rowName.take(5),
                    style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)),
                    color = if (r == selectedRow) palette.accent else palette.textSecondary,
                    modifier = Modifier.weight(1.1f)
                )
                assets.indices.forEach { c ->
                    val corr = matrix[r][c]
                    val isSelected = (r == selectedRow && c == selectedCol)
                    val isHighlighted = (r == selectedRow || c == selectedCol)
                    val baseColor = when {
                        r == c -> palette.surfaceChip
                        corr < 0f -> palette.riskCalm.copy(alpha = (abs(corr) * 0.68f).coerceIn(0.12f, 0.72f))
                        else -> palette.riskDanger.copy(alpha = (corr * 0.65f).coerceIn(0.12f, 0.72f))
                    }
                    val textColor = when {
                        r == c -> palette.textMuted
                        abs(corr) >= 0.45f -> if (palette.isDark) Color.White else palette.textPrimary
                        else -> palette.textPrimary
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(baseColor)
                            .border(
                                width = if (isSelected) 1.6.dp else 1.dp,
                                color = when {
                                    isSelected -> palette.accent
                                    isHighlighted -> palette.borderSpecular
                                    else -> palette.borderSubtle
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedRow = r
                                selectedCol = c
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format(Locale.US, "%+.2f", corr),
                            style = tabularStyle(MaterialTheme.typography.labelSmall),
                            color = textColor
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        PlainEnglishCallout(
            summary = QuantSimulator.describeCorrelation(
                assets[selectedRow],
                assets[selectedCol],
                matrix[selectedRow][selectedCol]
            )
        )
    }
}

/**
 * Interactive scrubbable/tappable Historical Regime Timeline.
 */
@Composable
fun InteractiveRegimeTimeline(
    segments: List<RegimeSegment>,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember { mutableIntStateOf(0) }

    val widthAnim = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(segments.size, reducedMotion) {
        if (reducedMotion) widthAnim.snapTo(1f) else {
            widthAnim.snapTo(0f)
            widthAnim.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
    }

    if (segments.isEmpty()) {
        Text(
            text = "No historical regime distribution available.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )
        return
    }

    val total = segments.sumOf { it.durationPercent.toDouble() }.toFloat().coerceAtLeast(1f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            segments.forEachIndexed { idx, seg ->
                val weight = ((seg.durationPercent / total) * widthAnim.value).coerceAtLeast(0.03f)
                val segColor = Color(seg.color)
                val isSelected = idx == selectedIdx
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .height(22.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(segColor.copy(alpha = if (isSelected) 1f else 0.72f))
                        .border(
                            width = if (isSelected) 1.5.dp else 0.dp,
                            color = if (isSelected) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            segments.forEachIndexed { idx, seg ->
                val segColor = Color(seg.color)
                val isSelected = idx == selectedIdx
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) segColor.copy(alpha = 0.16f) else palette.surfaceChip,
                    border = BorderStroke(1.dp, if (isSelected) segColor else palette.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(segColor)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "${seg.regimeName} ${String.format(Locale.US, "%.0f%%", seg.durationPercent)}",
                            style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)),
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        val active = segments.getOrNull(selectedIdx)
        if (active != null) {
            val desc = when (active.regimeName.lowercase(Locale.ROOT)) {
                "calm" -> "Calm periods (${String.format(Locale.US, "%.0f%%", active.durationPercent)} of window) let portfolios stay near 60% equity participation with low realized volatility."
                "bearish" -> "Bearish windows (${String.format(Locale.US, "%.0f%%", active.durationPercent)}) represent severe drawdown clusters where Sovereign Bonds & Gold buffer losses."
                else -> "Volatile phases (${String.format(Locale.US, "%.0f%%", active.durationPercent)}) mark uncertain macro chop where Cautious 40/25/35 weights dampen whipsaws."
            }
            PlainEnglishCallout(summary = desc)
        }
    }
}
