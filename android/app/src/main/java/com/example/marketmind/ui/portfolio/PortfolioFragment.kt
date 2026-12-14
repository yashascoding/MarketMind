package com.example.marketmind.ui.portfolio

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.domain.engine.TradeOrderItem
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.domain.model.PortfolioAllocation
import com.example.marketmind.domain.model.PortfolioRecommendation
import com.example.marketmind.ui.charts.CrisisStressChart
import com.example.marketmind.ui.charts.MorphingAllocationDonuts
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.common.ErrorType
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.components.AnimatedFloatText
import com.example.marketmind.ui.components.ConfidenceBadge
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.ShimmerPortfolioSkeleton
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.LocalCurrencyCode
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class PortfolioFragment : Fragment() {

    private val viewModel: PortfolioViewModel by viewModels()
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
                val capitalInr by telemetryViewModel.portfolioCapitalInr.collectAsStateWithLifecycle()

                val portfolioState by viewModel.portfolioState.collectAsStateWithLifecycle()
                val isCustomSimulation by viewModel.isCustomSimulation.collectAsStateWithLifecycle()
                val isDemoMode by telemetryViewModel.demoMode.collectAsStateWithLifecycle()

                LaunchedEffect(portfolioState, isDemoMode) {
                    val authErr = portfolioState as? UiState.Error
                    if (authErr != null && !isDemoMode &&
                        (authErr.type == ErrorType.UNAUTHORIZED || authErr.type == ErrorType.FORBIDDEN)
                    ) {
                        telemetryViewModel.notifyAuthError(authErr.message)
                    }
                }

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    PortfolioScreen(
                        portfolioState = portfolioState,
                        isCustomSimulation = isCustomSimulation,
                        isDemoMode = isDemoMode,
                        mood = mood,
                        capitalInr = capitalInr,
                        onUpdateCapital = { telemetryViewModel.savePortfolioCapitalInr(it) },
                        onSimulateHoldings = { n, g, b -> viewModel.simulateHoldings(n, g, b) },
                        onRefresh = { viewModel.refreshData() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortfolioScreen(
    portfolioState: UiState<PortfolioRecommendation>,
    isCustomSimulation: Boolean,
    isDemoMode: Boolean,
    mood: MarketMood,
    capitalInr: Double,
    onUpdateCapital: (Double) -> Unit,
    onSimulateHoldings: (Double, Double, Double) -> Unit,
    onRefresh: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val currency = LocalCurrencyCode.current
    val haptic = LocalHapticFeedback.current

    val baseRecommendation = when (portfolioState) {
        is UiState.Success -> portfolioState.data
        is UiState.Error -> portfolioState.cachedData as? PortfolioRecommendation
        else -> null
    }

    val isLoadingInitial = portfolioState is UiState.Loading && baseRecommendation == null

    var selectedAssetId by remember { mutableStateOf<String?>(null) }
    var appliedAssetNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ticketFilter by remember { mutableStateOf("ALL") }

    // Interactive Risk Appetite + 3-Asset Sliders
    var riskAppetite by remember { mutableFloatStateOf(0.45f) }
    var niftyPct by remember { mutableFloatStateOf(60f) }
    var goldPct by remember { mutableFloatStateOf(20f) }
    var bondsPct by remember { mutableFloatStateOf(20f) }

    // Crash stress simulation state
    var crashPresetIndex by remember { mutableIntStateOf(0) }
    var crashReplayTrigger by remember { mutableIntStateOf(0) }
    var showCrashSection by remember { mutableStateOf(true) }

    // Reset applied trade state whenever a fresh recommendation arrives
    LaunchedEffect(baseRecommendation) {
        appliedAssetNames = emptySet()
    }

    PullToRefreshBox(
        isRefreshing = portfolioState is UiState.Loading && baseRecommendation != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            isLoadingInitial -> ShimmerPortfolioSkeleton()
            portfolioState is UiState.Error && baseRecommendation == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(accentGlow = palette.riskDanger) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = palette.riskDanger)
                            Text(
                                text = when (portfolioState.type) {
                                    ErrorType.UNAUTHORIZED -> "Session Sign-In Required"
                                    ErrorType.FORBIDDEN -> "Access Restricted"
                                    ErrorType.NO_INTERNET -> "Offline — Live Allocation Unavailable"
                                    else -> "Portfolio Telemetry Unavailable"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(portfolioState.message, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(text = "Retry", onClick = onRefresh, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            baseRecommendation == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard {
                        Text("No Portfolio Allocation Available", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Connect to an authenticated MarketMind backend or enable Demo Mode in Settings.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(text = "Refresh", onClick = onRefresh, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            else -> {
                val rec = baseRecommendation
                val isStaleOrLocal = (portfolioState as? UiState.Success)?.isStale == true ||
                    portfolioState is UiState.Error ||
                    rec.dataFreshness?.isStale == true ||
                    rec.dataFreshness?.mode == "local"

                // Apply any locally executed trade tickets so Current Donut morphs live toward Suggested!
                val effectiveAllocations = remember(rec.currentAllocations, appliedAssetNames) {
                    rec.currentAllocations.map { item ->
                        if (item.assetName in appliedAssetNames) {
                            item.copy(
                                currentPercentage = item.suggestedPercentage,
                                differencePercentage = 0f
                            )
                        } else item
                    }
                }

                val tradeTicket = remember(effectiveAllocations, capitalInr) {
                    QuantSimulator.buildTradeTickets(effectiveAllocations, capitalInr)
                }

                val appetiteProfile = remember(riskAppetite, mood) {
                    QuantSimulator.riskAppetitePortfolio(riskAppetite, mood)
                }

                val crashScenarios = remember {
                    listOf(
                        Triple("2008 Liquidity Freeze", -32f, 48f),
                        Triple("2020 Flash Crash", -24f, 44f),
                        Triple("Oil & Rate Shock", -15f, 28f),
                        Triple("-20% Equity Stress", -20f, 34f)
                    )
                }
                val activeScenario = crashScenarios[crashPresetIndex]
                val crisisResult = remember(activeScenario, capitalInr) {
                    QuantSimulator.runCrisisScenario(
                        title = activeScenario.first,
                        subtitle = "30-session stress test vs. static 60/20/20",
                        equityShockPct = activeScenario.second,
                        vixSpike = activeScenario.third,
                        capitalInr = capitalInr
                    )
                }

                val tone = when (mood) {
                    MarketMood.CALM -> SemanticTone.CALM
                    MarketMood.VOLATILE -> SemanticTone.WATCH
                    MarketMood.BEARISH -> SemanticTone.DANGER
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (isDemoMode || isStaleOrLocal) {
                        GlassCard(
                            accentGlow = if (isDemoMode) palette.accentSecondary else palette.riskWatch,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Text(
                                text = when {
                                    isDemoMode -> "Sample mode: this portfolio uses example data, not live market data."
                                    portfolioState is UiState.Error -> "Couldn't refresh the suggested mix. Showing saved results from ${rec.asOfTimestamp}. Check the connection in Settings and pull down to retry."
                                    rec.dataFreshness?.mode == "local" -> "Saved market data from ${rec.asOfTimestamp}; live updates are off."
                                    else -> "This suggestion may be out of date. Last saved: ${rec.asOfTimestamp}. Pull down to refresh."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                    }

                    // 1. Portfolio Risk & Summary Banner
                    StaggeredEntrance(index = 0) {
                        GlassCard(accentGlow = palette.accent, elevated = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Portfolio Adjuster",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Suggested mix based on market signals; not a return guarantee.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                RiskStatusPill(
                                    label = when (mood) {
                                        MarketMood.CALM -> "Normal"
                                        MarketMood.VOLATILE -> "Cautious"
                                        MarketMood.BEARISH -> "Defensive"
                                    },
                                    tone = tone
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Capital Selector Pills
                            Text(
                                text = "Try an example amount",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textMuted
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(100_000.0, 500_000.0, 1_000_000.0, 2_500_000.0).forEach { cap ->
                                    val selected = abs(capitalInr - cap) < 100.0
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onUpdateCapital(cap)
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = Formatters.formatCapital(cap, currency, compact = true),
                                            style = tabularStyle(MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )),
                                            color = if (selected) palette.accent else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Side-by-Side Morphing Donut Charts
                    StaggeredEntrance(index = 1) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Current vs. Suggested",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (isCustomSimulation) "Live custom simulation active" else "Tap any segment to inspect delta",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                RiskStatusPill(label = "Model suggestion", tone = SemanticTone.INFO)
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            MorphingAllocationDonuts(
                                allocations = effectiveAllocations,
                                selectedAssetId = selectedAssetId,
                                onSelectAsset = { selectedAssetId = it }
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Floating synchronized slice readout
                            val inspected = effectiveAllocations.firstOrNull { it.assetId == selectedAssetId }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = palette.surfaceChip,
                                border = BorderStroke(1.dp, palette.borderSubtle)
                            ) {
                                if (inspected != null) {
                                    val currVal = capitalInr * (inspected.currentPercentage / 100.0)
                                    val sugVal = capitalInr * (inspected.suggestedPercentage / 100.0)
                                    val diffVal = sugVal - currVal
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = inspected.assetName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.0f%%", inspected.currentPercentage)} -> ${String.format(Locale.US, "%.0f%%", inspected.suggestedPercentage)} (${Formatters.formatCapital(diffVal, currency, compact = true)})",
                                            style = tabularStyle(MaterialTheme.typography.labelMedium),
                                            color = if (diffVal >= 0) palette.marketPositive else palette.marketNegative
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Tap any donut segment to synchronize Current & Target rupee amounts.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            PlainEnglishCallout(
                                summary = "Compare how portfolio mixes behaved in past market stress periods. These examples are illustrative and cannot predict future losses."
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            WhyExpandableDrawer(
                                title = "Why? Model Adjustment Rationale",
                                body = rec.explanation ?: "Model scales equity exposure down when trailing volatility or HMM stress regime indicates elevated drawdown risk."
                            )
                        }
                    }

                    // 3. Swipeable Trade Tickets (QuantSimulator.buildTradeTickets)
                    StaggeredEntrance(index = 2) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Recommended Trade Tickets",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Estimated amount traded ${String.format(Locale.US, "%.1f%%", tradeTicket.oneWayTurnoverPct)} • example fee ${Formatters.formatCapital(tradeTicket.estimatedFeeInr, currency)}",
                                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                                        color = palette.textSecondary
                                    )
                                }
                                if (appliedAssetNames.isNotEmpty()) {
                                    TextButton(onClick = { appliedAssetNames = emptySet() }) {
                                        Text("Reset", color = palette.accent)
                                    }
                                }
                            }

                            // Filter pills
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("ALL" to "All", "BUY" to "Increases", "SELL" to "Decreases").forEach { (key, label) ->
                                    val active = ticketFilter == key
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { ticketFilter = key },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) palette.accent.copy(alpha = 0.18f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (active) palette.accent else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            val visibleOrders = remember(tradeTicket.orders, ticketFilter) {
                                when (ticketFilter) {
                                    "BUY" -> tradeTicket.orders.filter { it.action == "BUY" }
                                    "SELL" -> tradeTicket.orders.filter { it.action == "SELL" }
                                    else -> tradeTicket.orders
                                }
                            }

                            visibleOrders.forEach { order ->
                                SwipeableTradeTicketCard(
                                    order = order,
                                    currencyCode = currency,
                                    isApplied = order.assetName in appliedAssetNames,
                                    onApply = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        appliedAssetNames = appliedAssetNames + order.assetName
                                    }
                                )
                            }
                        }
                    }

                    // 4. Risk Appetite & Linked 3-Asset Simulator
                    StaggeredEntrance(index = 3) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Risk Appetite & Mix Studio",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = appetiteProfile.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent
                                    )
                                }
                                RiskStatusPill(label = "Local Mix Tool", tone = SemanticTone.INFO)
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiniMetricBox(
                                    label = "Exp. Return",
                                    value = String.format(Locale.US, "+%.1f%%", appetiteProfile.expectedReturnPct),
                                    color = palette.marketPositive,
                                    modifier = Modifier.weight(1f)
                                )
                                MiniMetricBox(
                                    label = "Max Drawdown",
                                    value = String.format(Locale.US, "%.1f%%", appetiteProfile.expectedDrawdownPct),
                                    color = palette.riskDanger,
                                    modifier = Modifier.weight(1f)
                                )
                                MiniMetricBox(
                                    label = "Shield Score",
                                    value = "${appetiteProfile.protectionScore}/100",
                                    color = palette.accentSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Master Risk Appetite (Conservative <-> Aggressive)",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            Slider(
                                value = riskAppetite,
                                onValueChange = { v ->
                                    riskAppetite = v
                                    val profile = QuantSimulator.riskAppetitePortfolio(v, mood)
                                    niftyPct = profile.niftyPct
                                    goldPct = profile.goldPct
                                    bondsPct = profile.bondsPct
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.surfaceChip
                                )
                            )

                            // Presets
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "Balanced 60/20/20" to Triple(60f, 20f, 20f),
                                    "Growth 80/10/10" to Triple(80f, 10f, 10f),
                                    "Shielded 25/25/50" to Triple(25f, 25f, 50f)
                                ).forEach { (lbl, triple) ->
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                niftyPct = triple.first
                                                goldPct = triple.second
                                                bondsPct = triple.third
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = palette.surfaceChip,
                                        border = BorderStroke(1.dp, palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            WeightSliderRow(
                                label = "NIFTY 50 Equity",
                                value = niftyPct,
                                color = palette.assetEquity,
                                onValueChange = { v ->
                                    val snapped = (v / 5f).roundToInt() * 5f
                                    niftyPct = snapped
                                    val rem = 100f - snapped
                                    val (g, b) = rebalancePair(rem, goldPct, bondsPct)
                                    goldPct = g
                                    bondsPct = b
                                }
                            )
                            WeightSliderRow(
                                label = "Gold ETF Hedge",
                                value = goldPct,
                                color = palette.assetGold,
                                onValueChange = { v ->
                                    val snapped = (v / 5f).roundToInt() * 5f
                                    goldPct = snapped
                                    val rem = 100f - snapped
                                    val (n, b) = rebalancePair(rem, niftyPct, bondsPct)
                                    niftyPct = n
                                    bondsPct = b
                                }
                            )
                            WeightSliderRow(
                                label = "Sovereign Bonds",
                                value = bondsPct,
                                color = palette.assetBonds,
                                onValueChange = { v ->
                                    val snapped = (v / 5f).roundToInt() * 5f
                                    bondsPct = snapped
                                    val rem = 100f - snapped
                                    val (n, g) = rebalancePair(rem, niftyPct, goldPct)
                                    niftyPct = n
                                    goldPct = g
                                }
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                HapticPrimaryButton(
                                    text = "Simulate Rebalance",
                                    onClick = {
                                        onSimulateHoldings(niftyPct.toDouble(), goldPct.toDouble(), bondsPct.toDouble())
                                    },
                                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                    modifier = Modifier.weight(1.5f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        niftyPct = 60f; goldPct = 20f; bondsPct = 20f
                                        riskAppetite = 0.45f
                                        onRefresh()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, palette.borderSpecular),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Text("Reset", color = palette.textPrimary)
                                }
                            }
                        }
                    }

                    // 5. Simulate Crash Stress Tester (QuantSimulator.runCrisisScenario)
                    StaggeredEntrance(index = 4) {
                        GlassCard(accentGlow = palette.riskDanger) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Crash Stress Simulator",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "30-session comparison: Unhedged 60/20/20 vs. MarketMind Policy",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                RiskStatusPill(label = "Scenario", tone = SemanticTone.INFO)
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                crashScenarios.forEachIndexed { idx, (title, _, _) ->
                                    val selected = idx == crashPresetIndex
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                crashPresetIndex = idx
                                                crashReplayTrigger++
                                                showCrashSection = true
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.riskDanger.copy(alpha = 0.2f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (selected) palette.riskDanger else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) palette.riskDanger else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            HapticPrimaryButton(
                                text = "Simulate Crash Shock",
                                onClick = {
                                    showCrashSection = true
                                    crashReplayTrigger++
                                },
                                icon = Icons.Rounded.Bolt,
                                containerColor = palette.riskDanger,
                                modifier = Modifier.fillMaxWidth()
                            )

                            AnimatedVisibility(visible = showCrashSection) {
                                Column(modifier = Modifier.padding(top = 14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        GlassCard(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(12.dp)
                                        ) {
                                            Text("CAPITAL PRESERVED", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                            AnimatedFloatText(
                                                targetValue = crisisResult.rupeesProtected.toFloat(),
                                                formatter = { Formatters.formatCapital(it.toDouble(), currency, compact = false) },
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = palette.riskCalm
                                            )
                                        }
                                        GlassCard(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(12.dp)
                                        ) {
                                            Text("MAX DRAWDOWN", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "%.1f%% vs %.1f%%",
                                                    crisisResult.hedgedDrawdownPct,
                                                    crisisResult.staticDrawdownPct
                                                ),
                                                style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
                                                color = palette.accentSecondary
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    CrisisStressChart(
                                        points = crisisResult.points,
                                        capitalInr = capitalInr,
                                        replayTrigger = crashReplayTrigger
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    PlainEnglishCallout(
                                        summary = "Triggered ${crisisResult.targetAllocationLabel} on session 2, cushioning peak-to-trough loss vs. a static 60/20/20 portfolio."
                                    )
                                }
                            }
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
private fun SwipeableTradeTicketCard(
    order: TradeOrderItem,
    currencyCode: String,
    isApplied: Boolean,
    onApply: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "swipeTicket"
    )

    val actionTone = when (order.action) {
        "BUY" -> SemanticTone.CALM
        "SELL" -> SemanticTone.DANGER
        else -> SemanticTone.INFO
    }
    val actionIcon = when (order.action) {
        "BUY" -> Icons.AutoMirrored.Rounded.TrendingUp
        "SELL" -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> Icons.Rounded.Shield
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(if (isApplied || reducedMotion) 0 else animatedOffset.roundToInt(), 0) }
            .pointerInput(order.assetName, isApplied) {
                if (isApplied || order.action == "HOLD") return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffset > 120f) onApply()
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                    onHorizontalDrag = { _, delta ->
                        dragOffset = (dragOffset + delta).coerceIn(0f, 180f)
                    }
                )
            }
    ) {
        GlassCard(
            accentGlow = if (isApplied) palette.riskCalm else null,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RiskStatusPill(
                            label = if (isApplied) "Applied" else order.action,
                            tone = if (isApplied) SemanticTone.CALM else actionTone,
                            iconOverride = if (isApplied) Icons.Rounded.Check else actionIcon
                        )
                        Text(
                            text = order.assetName,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                    }
                    Text(
                        text = if (order.action == "HOLD") {
                            "Target weight aligned at ${String.format(Locale.US, "%.0f%%", order.targetPct)}"
                        } else {
                            "${Formatters.formatCapital(order.rupeeAmount, currencyCode)} (${String.format(Locale.US, "%+.1f%%", order.differencePct)} -> ${String.format(Locale.US, "%.0f%%", order.targetPct)})"
                        },
                        style = tabularStyle(MaterialTheme.typography.bodySmall),
                        color = palette.textSecondary
                    )
                }

                if (isApplied) {
                    AnimatedCheckmarkBadge()
                } else if (order.action != "HOLD") {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onApply),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.SwipeRight, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Apply",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Confetti-free spring-drawn vector checkmark animation played when applying a trade ticket.
 */
@Composable
private fun AnimatedCheckmarkBadge() {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(palette.riskCalm.copy(alpha = 0.18f))
            .border(1.5.dp, palette.riskCalm, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val p = progress.value
            val path = Path().apply {
                val start = androidx.compose.ui.geometry.Offset(size.width * 0.18f, size.height * 0.54f)
                val mid = androidx.compose.ui.geometry.Offset(size.width * 0.42f, size.height * 0.78f)
                val end = androidx.compose.ui.geometry.Offset(size.width * 0.84f, size.height * 0.24f)
                moveTo(start.x, start.y)
                if (p <= 0.45f) {
                    val t = (p / 0.45f).coerceIn(0f, 1f)
                    lineTo(start.x + (mid.x - start.x) * t, start.y + (mid.y - start.y) * t)
                } else {
                    lineTo(mid.x, mid.y)
                    val t = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    lineTo(mid.x + (end.x - mid.x) * t, mid.y + (end.y - mid.y) * t)
                }
            }
            drawPath(
                path = path,
                color = palette.riskCalm,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun MiniMetricBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceChip)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = tabularStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)),
            color = color
        )
    }
}

@Composable
private fun WeightSliderRow(
    label: String,
    value: Float,
    color: Color,
    onValueChange: (Float) -> Unit
) {
    val palette = MarketMindTheme.palette
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = color)
            Text(
                text = String.format(Locale.US, "%.0f%%", value),
                style = tabularStyle(MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)),
                color = palette.textPrimary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..100f,
            steps = 19,
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = palette.surfaceChip
            )
        )
    }
}

private fun rebalancePair(remaining: Float, first: Float, second: Float): Pair<Float, Float> {
    val prevTotal = first + second
    val rawFirst = if (prevTotal > 0f) (remaining * (first / prevTotal)) else remaining / 2f
    val snappedFirst = ((rawFirst / 5f).roundToInt() * 5f).coerceIn(0f, remaining)
    val snappedSecond = (remaining - snappedFirst).coerceIn(0f, 100f)
    return snappedFirst to snappedSecond
}
