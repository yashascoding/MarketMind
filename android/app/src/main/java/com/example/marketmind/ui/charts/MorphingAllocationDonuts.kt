package com.example.marketmind.ui.charts

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.marketmind.domain.model.PortfolioAllocation
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Side-by-side Current vs. Suggested animated donut charts whose arc angles
 * smoothly morph between states without snapping or resetting to 0.
 */
@Composable
fun MorphingAllocationDonuts(
    allocations: List<PortfolioAllocation>,
    selectedAssetId: String?,
    onSelectAsset: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "CURRENT",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            SingleMorphingDonut(
                allocations = allocations,
                useSuggested = false,
                selectedAssetId = selectedAssetId,
                centerTitle = "Current",
                onSelectAsset = onSelectAsset
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "AEGIS TARGET",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.accent
            )
            Spacer(modifier = Modifier.height(8.dp))
            SingleMorphingDonut(
                allocations = allocations,
                useSuggested = true,
                selectedAssetId = selectedAssetId,
                centerTitle = "Target",
                onSelectAsset = onSelectAsset
            )
        }
    }
}

@Composable
private fun SingleMorphingDonut(
    allocations: List<PortfolioAllocation>,
    useSuggested: Boolean,
    selectedAssetId: String?,
    centerTitle: String,
    onSelectAsset: (String?) -> Unit
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    val rawValues = allocations.map {
        (if (useSuggested) it.suggestedPercentage else it.currentPercentage).coerceAtLeast(0f)
    }
    val total = rawValues.sum().coerceAtLeast(1f)

    // Animate each segment fraction smoothly so updates glide/morph continuously
    val animatedFractions = allocations.mapIndexed { index, item ->
        val target = rawValues[index] / total
        val anim by animateFloatAsState(
            targetValue = target,
            animationSpec = if (reducedMotion) tween(0) else spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "slice_${useSuggested}_${item.assetId}"
        )
        anim
    }

    val selectedItem = allocations.firstOrNull { it.assetId == selectedAssetId }
    val selectedPct = selectedItem?.let { if (useSuggested) it.suggestedPercentage else it.currentPercentage }

    val summaryDesc = allocations.joinToString(", ") {
        val v = if (useSuggested) it.suggestedPercentage else it.currentPercentage
        "${it.assetName} ${String.format(Locale.US, "%.0f", v)} percent"
    }

    Box(
        modifier = Modifier
            .size(152.dp)
            .semantics { contentDescription = "$centerTitle allocation donut: $summaryDesc" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(allocations, useSuggested) {
                    detectTapGestures { offset ->
                        if (allocations.isEmpty()) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = sqrt(dx * dx + dy * dy)
                        val r = (size.width.coerceAtMost(size.height) / 2f) * 0.88f
                        if (dist in (r * 0.42f)..(r * 1.15f)) {
                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (deg < 0f) deg += 360f
                            // Map starting from -90 deg (270 deg)
                            val fromTop = (deg + 90f) % 360f
                            var acc = 0f
                            for (i in allocations.indices) {
                                val sweep = animatedFractions[i] * 360f
                                if (fromTop in acc..(acc + sweep)) {
                                    val clickedId = allocations[i].assetId
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectAsset(if (selectedAssetId == clickedId) null else clickedId)
                                    return@detectTapGestures
                                }
                                acc += sweep
                            }
                        } else {
                            onSelectAsset(null)
                        }
                    }
                }
        ) {
            val baseStroke = 21.dp.toPx()
            val radius = (size.minDimension / 2f) - baseStroke * 0.85f
            val center = Offset(size.width / 2f, size.height / 2f)

            if (allocations.isEmpty()) {
                drawCircle(
                    color = palette.surfaceChip,
                    radius = radius,
                    center = center,
                    style = Stroke(width = baseStroke)
                )
                return@Canvas
            }

            var startAngle = -90f
            val gapDeg = 3.2f
            allocations.forEachIndexed { index, item ->
                val rawSweep = (animatedFractions[index] * 360f)
                val sweep = (rawSweep - gapDeg).coerceAtLeast(0.5f)
                val isSelected = item.assetId == selectedAssetId
                val strokeWidth = if (isSelected) baseStroke * 1.24f else baseStroke
                val sliceColor = parseDonutColor(item.colorHex, palette.accentSecondary)
                val alpha = if (selectedAssetId != null && !isSelected) 0.42f else 1f
                val rOffset = if (isSelected) 3.dp.toPx() else 0f
                val effectiveR = radius + rOffset

                drawArc(
                    color = sliceColor.copy(alpha = alpha),
                    startAngle = startAngle + gapDeg / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - effectiveR, center.y - effectiveR),
                    size = Size(effectiveR * 2f, effectiveR * 2f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                startAngle += rawSweep
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            if (selectedItem != null && selectedPct != null) {
                Text(
                    text = selectedItem.assetName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = String.format(Locale.US, "%.0f%%", selectedPct),
                    style = tabularStyle(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)),
                    color = palette.textPrimary
                )
            } else {
                Text(
                    text = centerTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary
                )
                Text(
                    text = "Tap slice",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }
    }
}

fun parseDonutColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
