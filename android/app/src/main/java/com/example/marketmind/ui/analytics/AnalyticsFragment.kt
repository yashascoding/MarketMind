package com.example.marketmind.ui.analytics

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.domain.model.AnalyticsData
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.domain.model.RiskMetric
import com.example.marketmind.ui.charts.CorrelationHeatmap
import com.example.marketmind.ui.charts.InteractivePerformanceChart
import com.example.marketmind.ui.charts.InteractiveRegimeTimeline
import com.example.marketmind.ui.charts.MacroRadarChart
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.components.AnimatedFloatText
import com.example.marketmind.ui.components.ConfidenceBadge
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.components.ShimmerDashboardSkeleton
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale

class AnalyticsFragment : Fragment() {

    private val viewModel: AnalyticsViewModel by viewModels()
    private val telemetryViewModel: AppTelemetryViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by telemetryViewModel.themeMode.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()
                val currency by telemetryViewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by telemetryViewModel.reducedMotionOverride.collectAsStateWithLifecycle()

                val analyticsState by viewModel.analyticsState.collectAsStateWithLifecycle()
                val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
                val selectedBenchmark by viewModel.selectedBenchmark.collectAsStateWithLifecycle()

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    AnalyticsScreen(
                        analyticsState = analyticsState,
                        selectedPeriod = selectedPeriod,
                        selectedBenchmark = selectedBenchmark,
                        activeMood = mood,
                        onSelectPeriod = { viewModel.selectPeriod(it) },
                        onSelectBenchmark = { viewModel.selectBenchmark(it) },
                        onRefresh = { viewModel.refreshData() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnalyticsScreen(
    analyticsState: UiState<AnalyticsData>,
    selectedPeriod: String,
    selectedBenchmark: String,
    activeMood: MarketMood,
    onSelectPeriod: (String) -> Unit,
    onSelectBenchmark: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current
    var underwaterMode by remember { mutableStateOf(false) }
    var radarRegime by remember(activeMood) {
        mutableStateOf(
            when (activeMood) {
                MarketMood.CALM -> "Calm"
                MarketMood.BEARISH -> "Bearish"
                MarketMood.VOLATILE -> "Volatile"
            }
        )
    }

    val cachedOrData = when (analyticsState) {
        is UiState.Success -> analyticsState.data
        is UiState.Error -> analyticsState.cachedData as? AnalyticsData
        else -> null
    }

    PullToRefreshBox(
        isRefreshing = analyticsState is UiState.Loading && cachedOrData != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            analyticsState is UiState.Loading && cachedOrData == null -> ShimmerDashboardSkeleton()
            (analyticsState is UiState.Empty || (analyticsState is UiState.Error && cachedOrData == null)) -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(accentGlow = palette.riskWatch) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = palette.riskWatch)
                            Text("Analytics Data Empty", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = (analyticsState as? UiState.Error)?.message ?: "Connect to backend or switch to Demo mode to inspect macro analytics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(text = "Retry", onClick = onRefresh, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            cachedOrData != null -> {
                val latest = cachedOrData.performancePoints.maxByOrNull { it.timestamp }
                val portReturn = latest?.portfolioReturn ?: 0f
                val benchReturn = latest?.benchmarkReturn ?: 0f
                val alphaReturn = portReturn - benchReturn
                val radarProfile = remember(radarRegime) { QuantSimulator.getMacroRadarProfile(radarRegime) }
                val radarAccent = when (radarRegime.lowercase(Locale.ROOT)) {
                    "calm" -> palette.riskCalm
                    "bearish" -> palette.riskDanger
                    else -> palette.riskWatch
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Period Chips + Count-Up KPI Strip
                    StaggeredEntrance(index = 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("1M", "3M", "6M", "1Y", "ALL").forEach { period ->
                                    val selected = selectedPeriod == period
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectPeriod(period)
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = period,
                                            style = tabularStyle(MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )),
                                            color = if (selected) palette.accent else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            GlassCard(elevated = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    KpiCountColumn("PORTFOLIO", portReturn, Modifier.weight(1f))
                                    KpiCountColumn(selectedBenchmark.uppercase(Locale.ROOT), benchReturn, Modifier.weight(1f))
                                    KpiCountColumn("ALPHA", alphaReturn, Modifier.weight(1f))
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                PlainEnglishCallout(
                                    summary = cachedOrData.insights?.takeIf { it.isNotBlank() }
                                        ?: "Dynamic regime hedging kept portfolio drawdowns shallower than the benchmark over the selected horizon."
                                )
                            }
                        }
                    }

                    // 2. Cumulative Return vs. Underwater Drawdown Chart
                    StaggeredEntrance(index = 1) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (underwaterMode) "Underwater Drawdown" else "Cumulative Performance",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Touch & drag curve to compare vs. $selectedBenchmark",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            underwaterMode = !underwaterMode
                                        },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (underwaterMode) palette.riskDanger.copy(alpha = 0.18f) else palette.surfaceChip,
                                    border = BorderStroke(1.dp, if (underwaterMode) palette.riskDanger else palette.borderSubtle)
                                ) {
                                    Text(
                                        text = if (underwaterMode) "Drawdown" else "Returns",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (underwaterMode) palette.riskDanger else palette.accent,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("NIFTY 50", "Gold ETF", "Sovereign Bond").forEach { bench ->
                                    val selected = selectedBenchmark == bench
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectBenchmark(bench)
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.accentSecondary.copy(alpha = 0.18f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (selected) palette.accentSecondary else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = bench,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) palette.accentSecondary else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            InteractivePerformanceChart(
                                points = cachedOrData.performancePoints,
                                benchmarkLabel = selectedBenchmark,
                                underwaterMode = underwaterMode
                            )
                        }
                    }

                    // 3. 5-Axis Macro Stress Radar (QuantSimulator.getMacroRadarProfile)
                    StaggeredEntrance(index = 2) {
                        GlassCard(accentGlow = radarAccent) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "5-Axis Macro Stress Radar",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = radarProfile.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = radarAccent
                                    )
                                }
                                ConfidenceBadge(confidencePct = 86)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Calm", "Volatile", "Bearish").forEach { reg ->
                                    val active = radarRegime == reg
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                radarRegime = reg
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) radarAccent.copy(alpha = 0.18f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (active) radarAccent else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = reg,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (active) radarAccent else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            MacroRadarChart(profile = radarProfile, accentColor = radarAccent)
                            Spacer(modifier = Modifier.height(8.dp))
                            WhyExpandableDrawer(
                                title = "Why? How to read the 5-Axis Radar",
                                body = "Wider shapes indicate simultaneous stress across Equity volatility, India VIX, INR depreciation, and Brent oil shocks—showing when Sovereign Bond safety becomes most valuable."
                            )
                        }
                    }

                    // 4. Interactive 6x6 Cross-Asset Correlation Matrix
                    StaggeredEntrance(index = 3) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Cross-Asset Correlation Matrix",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Tap any cell to inspect diversification behavior",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                ConfidenceBadge(confidencePct = 90)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            CorrelationHeatmap()
                        }
                    }

                    // 5. Risk & Return Metrics + Scrubbable Regime Timeline
                    StaggeredEntrance(index = 4) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Risk & Return Metrics",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            cachedOrData.riskMetrics.forEach { metric ->
                                ExpandableRiskMetricCard(metric = metric)
                            }
                        }
                    }

                    StaggeredEntrance(index = 5) {
                        GlassCard {
                            Text(
                                text = "Historical Regime Timeline",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Tap a regime slice to inspect share & positioning",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            InteractiveRegimeTimeline(segments = cachedOrData.regimeSegments)
                        }
                    }

                    DisclaimerFooter()
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }
}

@Composable
private fun KpiCountColumn(
    label: String,
    value: Float,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val color = when {
        value > 0f -> palette.marketPositive
        value < 0f -> palette.marketNegative
        else -> palette.textSecondary
    }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        AnimatedFloatText(
            targetValue = value,
            formatter = { String.format(Locale.US, "%+.1f%%", it) },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun ExpandableRiskMetricCard(metric: RiskMetric) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    var expanded by remember { mutableStateOf(false) }
    val rot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "metricChev"
    )
    GlassCard(
        onClick = { expanded = !expanded },
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = metric.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary
                )
                metric.description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = if (expanded) 4 else 1
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = metric.value,
                    style = tabularStyle(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)),
                    color = palette.accentSecondary
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Expand metric note",
                    tint = palette.textMuted,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(rot)
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = beginnerHintForMetric(metric.name),
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

private fun beginnerHintForMetric(name: String): String = when {
    name.contains("Sharpe", true) -> "Higher Sharpe (>1.0) means better return earned for every unit of risk taken."
    name.contains("Drawdown", true) -> "Shows the worst peak-to-bottom loss experienced—smaller negative numbers mean smoother protection."
    name.contains("Volatility", true) -> "Measures how wildly daily returns swing; lower volatility gives a calmer compounding ride."
    name.contains("Beta", true) -> "Beta < 1.0 means the portfolio moves less dramatically than the NIFTY 50 index."
    name.contains("Sortino", true) -> "Similar to Sharpe, but only penalizes harmful downside drops rather than upside gains."
    else -> "Computed chronologically on unseen out-of-sample evaluation periods without look-ahead leakage."
}
