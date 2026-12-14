package com.example.marketmind.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.marketmind.R
import com.example.marketmind.domain.model.MarketAsset
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.ui.charts.InteractiveSparklineCanvas
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.theme.LocalCurrencyCode
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import kotlinx.coroutines.delay
import java.util.Locale

data class DockDestination(
    val id: Int,
    val label: String,
    val icon: ImageVector
)

val PrimaryDockDestinations = listOf(
    DockDestination(R.id.navigation_dashboard, "Command", Icons.Rounded.Dashboard),
    DockDestination(R.id.navigation_portfolio, "Adjuster", Icons.Rounded.PieChart),
    DockDestination(R.id.navigation_analytics, "Macro Lab", Icons.Rounded.Analytics),
    DockDestination(R.id.navigation_model_lab, "AI Lab", Icons.Rounded.Biotech)
)

@Composable
fun SharedTopChrome(
    mood: MarketMood,
    isOnline: Boolean,
    isDemoMode: Boolean,
    unreadAlerts: Int,
    tickerAssets: List<MarketAsset>,
    onAlertsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onThemeToggleClick: () -> Unit,
    onTickerAssetClick: (MarketAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            shape = RoundedCornerShape(22.dp),
            color = palette.surfaceGlass,
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(listOf(palette.borderSpecular, palette.borderSubtle))
            ),
            shadowElevation = if (palette.isDark) 0.dp else 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MarketMindBrandOrb(mood = mood)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "MarketMind",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                            MoodBadgePill(mood = mood)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val dotColor = when {
                                isDemoMode -> palette.accentSecondary
                                isOnline -> palette.riskCalm
                                else -> palette.riskDanger
                            }
                            PulsingStatusDot(color = dotColor)
                            Text(
                                text = when {
                                    isDemoMode -> "Sample Feed"
                                    isOnline -> "Live Telemetry"
                                    else -> "Offline Cache"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onThemeToggleClick()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (palette.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle light or dark theme",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAlertsClick()
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = "Open AI alerts feed",
                                tint = if (unreadAlerts > 0) palette.accent else palette.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (unreadAlerts > 0) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp, end = 4.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(palette.riskDanger),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = unreadAlerts.coerceAtMost(9).toString(),
                                    style = tabularStyle(MaterialTheme.typography.labelSmall),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSettingsClick()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open settings",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (tickerAssets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            AutoScrollingTickerStrip(
                assets = tickerAssets,
                onAssetClick = onTickerAssetClick,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
fun MarketMindBrandOrb(
    mood: MarketMood,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val pulse = if (reducedMotion) 1f else {
        val t = rememberInfiniteTransition(label = "brandOrb")
        val v by t.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
            label = "orbPulse"
        )
        v
    }
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.25f), palette.accentSecondary.copy(alpha = 0.16f))
                )
            )
            .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(0f, h * 0.72f)
                lineTo(w * 0.34f, h * 0.44f)
                lineTo(w * 0.56f, h * 0.62f)
                lineTo(w * 0.94f, h * 0.18f)
            }
            drawPath(
                path = path,
                color = palette.accent,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawCircle(
                color = palette.accentSecondary,
                radius = 2.6.dp.toPx() * pulse,
                center = Offset(w * 0.94f, h * 0.18f)
            )
        }
    }
}

@Composable
fun MoodBadgePill(mood: MarketMood, modifier: Modifier = Modifier) {
    val (label, tone, icon) = when (mood) {
        MarketMood.CALM -> Triple("Calm", SemanticTone.CALM, Icons.Rounded.VerifiedUser)
        MarketMood.VOLATILE -> Triple("Watch", SemanticTone.WATCH, Icons.Rounded.WarningAmber)
        MarketMood.BEARISH -> Triple("Defense", SemanticTone.DANGER, Icons.Rounded.LocalFireDepartment)
    }
    RiskStatusPill(label = label, tone = tone, iconOverride = icon, modifier = modifier)
}

@Composable
fun AutoScrollingTickerStrip(
    assets: List<MarketAsset>,
    onAssetClick: (MarketAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val currency = LocalCurrencyCode.current
    val reducedMotion = LocalReducedMotion.current
    val scrollState = rememberScrollState()
    var isTouched by remember { mutableStateOf(false) }

    LaunchedEffect(reducedMotion, isTouched, assets.size) {
        if (reducedMotion || isTouched || assets.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(28L)
            val max = scrollState.maxValue
            if (max > 0) {
                val next = scrollState.value + 1
                scrollState.scrollTo(if (next >= max) 0 else next)
            }
        }
    }

    val doubled = remember(assets) { assets + assets }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isTouched = true
                        tryAwaitRelease()
                        isTouched = false
                    }
                )
            },
        shape = RoundedCornerShape(14.dp),
        color = palette.surfaceGlass.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            doubled.forEachIndexed { idx, asset ->
                val isPositive = asset.changePercent >= 0.0
                val changeColor = if (isPositive) palette.marketPositive else palette.marketNegative
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onAssetClick(asset) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .semantics {
                            contentDescription = "${asset.name} ${Formatters.formatPrice(asset.price, currency)} ${Formatters.formatPercent(asset.changePercent)}"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = asset.symbol,
                        style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                        color = palette.textPrimary
                    )
                    Text(
                        text = Formatters.formatPrice(asset.price, currency),
                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                        color = palette.textSecondary
                    )
                    Icon(
                        imageVector = if (isPositive) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        tint = changeColor,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = String.format(Locale.US, "%+.2f%%", asset.changePercent),
                        style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)),
                        color = changeColor
                    )
                }
                if (idx < doubled.lastIndex) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(palette.borderSubtle)
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingGlassDock(
    selectedDestinationId: Int,
    onDestinationSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val selectedIndex = PrimaryDockDestinations.indexOfFirst { it.id == selectedDestinationId }
        .coerceAtLeast(0)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        shape = RoundedCornerShape(26.dp),
        color = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.92f else 0.96f),
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                listOf(palette.accent.copy(alpha = 0.42f), palette.borderSubtle)
            )
        ),
        shadowElevation = if (palette.isDark) 12.dp else 8.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(6.dp)
        ) {
            val itemWidth = maxWidth / PrimaryDockDestinations.size
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = if (reducedMotion) tween(0) else spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "dockIndicator"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.16f),
                                palette.accentSecondary.copy(alpha = if (palette.isDark) 0.10f else 0.08f)
                            )
                        )
                    )
                    .border(1.dp, palette.accent.copy(alpha = 0.38f), RoundedCornerShape(20.dp))
            )

            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                PrimaryDockDestinations.forEachIndexed { idx, dest ->
                    val isSelected = idx == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) palette.accent else palette.textSecondary,
                        animationSpec = tween(if (reducedMotion) 0 else 220),
                        label = "dockTint"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDestinationSelected(dest.id)
                            }
                            .semantics {
                                selected = isSelected
                                contentDescription = dest.label
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailModalSheet(
    asset: MarketAsset,
    onDismiss: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val currency = LocalCurrencyCode.current
    var selectedRange by remember { mutableStateOf("1M") }

    val baseSeries = remember(asset.id, asset.changePercent, selectedRange) {
        val count = when (selectedRange) {
            "1W" -> 7
            "3M" -> 32
            else -> 16
        }
        val seed = asset.id.hashCode().toLong() + selectedRange.hashCode()
        val rng = java.util.Random(seed)
        var v = (asset.price * 0.96).toFloat()
        val drift = (asset.changePercent.toFloat() * 0.25f)
        List(count) { idx ->
            if (idx > 0) {
                v += ((drift / count) + (rng.nextFloat() - 0.48f) * (asset.price.toFloat() * 0.014f))
            }
            v.coerceAtLeast(1f)
        }.dropLast(1) + asset.price.toFloat()
    }

    val isPositive = asset.changePercent >= 0.0
    val accent = if (isPositive) palette.marketPositive else palette.marketNegative

    val corrContext = when {
        asset.symbol.contains("GOLD", true) -> "Empirical correlation to NIFTY: -0.14 (crisis hedge buffer)"
        asset.symbol.contains("BOND", true) || asset.symbol.contains("10Y", true) ->
            "Defensive duration anchor; absorbs equity drawdowns during Bearish shifts."
        asset.symbol.contains("BANK", true) || asset.symbol.contains("NIFTY", true) ->
            "Core domestic equity risk benchmark; tracked directly by 60-day LSTM window."
        else -> "Included in MarketMind's cross-asset volatility and momentum pipeline."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = asset.symbol,
                        style = tabularStyle(MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)),
                        color = palette.accent
                    )
                    Text(
                        text = asset.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary
                    )
                }
                RiskStatusPill(
                    label = asset.category,
                    tone = SemanticTone.INFO,
                    iconOverride = Icons.Rounded.AutoGraph
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatPrice(asset.price, currency),
                    style = tabularStyle(MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize)),
                    color = palette.textPrimary
                )
                RiskStatusPill(
                    label = Formatters.formatPercent(asset.changePercent),
                    tone = if (isPositive) SemanticTone.CALM else SemanticTone.DANGER,
                    iconOverride = if (isPositive) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1W", "1M", "3M").forEach { range ->
                    val active = selectedRange == range
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedRange = range },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) palette.accent.copy(alpha = 0.18f) else palette.surfaceChip,
                        border = BorderStroke(
                            1.dp,
                            if (active) palette.accent else palette.borderSubtle
                        )
                    ) {
                        Text(
                            text = range,
                            style = tabularStyle(MaterialTheme.typography.labelMedium),
                            color = if (active) palette.accent else palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            GlassCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                Text(
                    text = "Illustrative trend shape from latest quote (for context only; not multi-day exchange bars)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                InteractiveSparklineCanvas(
                    values = baseSeries,
                    lineColor = accent,
                    currencyCode = currency,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                )
            }

            PlainEnglishCallout(summary = corrContext)
        }
    }
}
