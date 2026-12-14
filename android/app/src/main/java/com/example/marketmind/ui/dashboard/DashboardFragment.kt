package com.example.marketmind.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import com.example.marketmind.R
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.domain.model.MarketAsset
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.domain.model.RegimeData
import com.example.marketmind.domain.model.RiskData
import com.example.marketmind.domain.model.RiskDriverMetric
import com.example.marketmind.ui.charts.CrisisRiskGauge
import com.example.marketmind.ui.charts.MiniSparkline
import com.example.marketmind.ui.charts.RiskHistoryChart
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.common.ErrorType
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.components.AssetDetailModalSheet
import com.example.marketmind.ui.components.ConfidenceBadge
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.ShimmerDashboardSkeleton
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.LocalCurrencyCode
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale
import kotlin.math.roundToInt

class DashboardFragment : Fragment() {

    private val viewModel: DashboardViewModel by viewModels()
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
                val previewOverride by telemetryViewModel.previewMoodOverride.collectAsStateWithLifecycle()

                val riskState by viewModel.riskState.collectAsStateWithLifecycle()
                val regimeState by viewModel.regimeState.collectAsStateWithLifecycle()
                val overviewState by viewModel.overviewState.collectAsStateWithLifecycle()
                val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
                val isDemoMode by telemetryViewModel.demoMode.collectAsStateWithLifecycle()

                // Keep shared telemetry header & ambient background in sync with loaded screen data
                LaunchedEffect(riskState, regimeState, overviewState, isDemoMode) {
                    val authErr = listOf(riskState, regimeState, overviewState)
                        .filterIsInstance<UiState.Error>()
                        .firstOrNull { it.type == ErrorType.UNAUTHORIZED || it.type == ErrorType.FORBIDDEN }
                    if (authErr != null && !isDemoMode) {
                        telemetryViewModel.notifyAuthError(authErr.message)
                    }
                    val r = (riskState as? UiState.Success)?.data ?: (riskState as? UiState.Error)?.cachedData as? RiskData
                    val reg = (regimeState as? UiState.Success)?.data ?: (regimeState as? UiState.Error)?.cachedData as? RegimeData
                    val assets = (overviewState as? UiState.Success)?.data
                        ?: ((overviewState as? UiState.Error)?.cachedData as? List<*>)?.filterIsInstance<MarketAsset>()
                    telemetryViewModel.updateRiskAndRegime(r, reg, assets)
                }

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    DashboardScreen(
                        riskState = riskState,
                        regimeState = regimeState,
                        overviewState = overviewState,
                        selectedCategory = selectedCategory,
                        activeMood = mood,
                        isDemoMode = isDemoMode,
                        previewOverride = previewOverride,
                        onSelectPreviewMood = { telemetryViewModel.setPreviewMood(it) },
                        onSelectCategory = { viewModel.selectCategory(it) },
                        onRefresh = {
                            viewModel.refreshData()
                            telemetryViewModel.refreshTelemetry()
                        },
                        onOpenRegimeGuide = {
                            findNavController().navigate(R.id.action_dashboard_to_regime_guide)
                        },
                        onOpenSettings = {
                            findNavController().navigate(R.id.action_dashboard_to_settings)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardScreen(
    riskState: UiState<RiskData>,
    regimeState: UiState<RegimeData>,
    overviewState: UiState<List<MarketAsset>>,
    selectedCategory: String,
    activeMood: MarketMood,
    isDemoMode: Boolean,
    previewOverride: MarketMood?,
    onSelectPreviewMood: (MarketMood?) -> Unit,
    onSelectCategory: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenRegimeGuide: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val currency = LocalCurrencyCode.current
    val haptic = LocalHapticFeedback.current
    var selectedAsset by remember { mutableStateOf<MarketAsset?>(null) }

    val baseRisk = when (riskState) {
        is UiState.Success -> riskState.data
        is UiState.Error -> riskState.cachedData as? RiskData
        else -> null
    }
    val baseRegime = when (regimeState) {
        is UiState.Success -> regimeState.data
        is UiState.Error -> regimeState.cachedData as? RegimeData
        else -> null
    }
    val assets = when (overviewState) {
        is UiState.Success -> overviewState.data
        is UiState.Error -> (overviewState.cachedData as? List<*>)?.filterIsInstance<MarketAsset>().orEmpty()
        else -> emptyList()
    }

    // Apply optional mood preview overlay so users can test threshold crossings & ripples live
    val effectiveRisk = remember(baseRisk, previewOverride) {
        if (baseRisk == null || previewOverride == null) baseRisk else {
            when (previewOverride) {
                MarketMood.CALM -> baseRisk.copy(
                    probability = 18.4f,
                    category = "Normal",
                    explanation = "Previewing Calm regime: low realized volatility and steady equity trend keep crisis risk subdued."
                )
                MarketMood.VOLATILE -> baseRisk.copy(
                    probability = 46.8f,
                    category = "Watch",
                    explanation = "Previewing Watch threshold crossing: elevated two-way volatility warrants Cautious 40/25/35 hedging."
                )
                MarketMood.BEARISH -> baseRisk.copy(
                    probability = 74.6f,
                    category = "Action",
                    explanation = "Previewing Bearish Crisis trigger: sustained tail risk activates Defensive 25/25/50 bond & gold shield."
                )
            }
        }
    }

    val effectiveRegime = remember(baseRegime, previewOverride) {
        if (baseRegime == null || previewOverride == null) baseRegime else {
            when (previewOverride) {
                MarketMood.CALM -> baseRegime.copy(
                    regime = "Calm",
                    confidence = 91.2f,
                    probabilities = mapOf("Calm" to 91.2f, "Volatile" to 7.4f, "Bearish" to 1.4f)
                )
                MarketMood.VOLATILE -> baseRegime.copy(
                    regime = "Volatile",
                    confidence = 84.5f,
                    probabilities = mapOf("Calm" to 11.2f, "Volatile" to 84.5f, "Bearish" to 4.3f)
                )
                MarketMood.BEARISH -> baseRegime.copy(
                    regime = "Bearish",
                    confidence = 89.0f,
                    probabilities = mapOf("Calm" to 2.0f, "Volatile" to 9.0f, "Bearish" to 89.0f)
                )
            }
        }
    }

    val isLoadingInitial = riskState is UiState.Loading && baseRisk == null

    PullToRefreshBox(
        isRefreshing = riskState is UiState.Loading && baseRisk != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            isLoadingInitial -> ShimmerDashboardSkeleton()
            riskState is UiState.Error && baseRisk == null -> {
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
                                text = when (riskState.type) {
                                    ErrorType.UNAUTHORIZED -> "Session Sign-In Required"
                                    ErrorType.FORBIDDEN -> "Access Restricted"
                                    ErrorType.NO_INTERNET -> "Offline — No Cached Data"
                                    else -> "Telemetry Unavailable"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = riskState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HapticPrimaryButton(
                                text = "Retry",
                                onClick = onRefresh,
                                icon = Icons.Rounded.Refresh,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenSettings) {
                                Text("Backend Settings", color = palette.accent)
                            }
                        }
                    }
                }
            }
            effectiveRisk == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard {
                        Text(
                            text = "No Risk Telemetry Available",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Connect to an authenticated MarketMind backend or enable Demo Mode in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(
                            text = "Refresh",
                            onClick = onRefresh,
                            icon = Icons.Rounded.Refresh,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            else -> {
                val risk = effectiveRisk
                val regime = effectiveRegime
                val drivers = remember(risk, regime, assets, activeMood) {
                    QuantSimulator.buildRiskDrivers(risk, regime, assets, activeMood)
                }
                val isCachedStale = (riskState as? UiState.Success)?.isStale == true ||
                    riskState is UiState.Error ||
                    risk.dataFreshness?.isStale == true ||
                    risk.dataFreshness?.mode == "local"

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (isDemoMode || isCachedStale) {
                        GlassCard(
                            accentGlow = if (isDemoMode) palette.accentSecondary else palette.riskWatch,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (isDemoMode) palette.accentSecondary else palette.riskWatch,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = when {
                                            isDemoMode -> "Demo mode: these are sample results, not live market data."
                                            riskState is UiState.Error -> "Couldn't refresh market data. Showing saved data from ${risk.asOfTimestamp}. Pull down to try again."
                                            risk.dataFreshness?.mode == "local" -> "Saved market data from ${risk.asOfTimestamp}; live updates are off."
                                            else -> "Market data may be out of date. Last saved: ${risk.asOfTimestamp}. Pull down to refresh."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textPrimary
                                    )
                                }
                                if (!isDemoMode && riskState is UiState.Error) {
                                    TextButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Check connection settings", color = palette.accent)
                                    }
                                }
                            }
                        }
                    }

                    // 1. Live Regime Preview Switcher Strip
                    StaggeredEntrance(index = 0) {
                        RegimePreviewStrip(
                            previewOverride = previewOverride,
                            onSelect = { mood ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPreviewMood(mood)
                            }
                        )
                    }

                    // 2. Hero Crisis Risk Gauge Card
                    StaggeredEntrance(index = 1) {
                        GlassCard(accentGlow = palette.accent, elevated = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Market Risk Score",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Score for next 10 trading days • not a probability",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = "Data through ${risk.asOfTimestamp} • Model v${risk.modelVersion ?: "1.2.0"}",
                                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                                        color = palette.textMuted
                                    )
                                }
                                RiskStatusPill(
                                    label = if (previewOverride != null) "Scenario Preview" else risk.category,
                                    tone = when (risk.category.lowercase(Locale.ROOT)) {
                                        "action" -> SemanticTone.DANGER
                                        "watch" -> SemanticTone.WATCH
                                        else -> SemanticTone.CALM
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            CrisisRiskGauge(
                                probability = risk.probability,
                                threshold = risk.threshold,
                                category = risk.category,
                                sevenDayTrend = risk.history.takeLast(7).map { it.probability }
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            val beginnerSummary = if (previewOverride != null) {
                                "Scenario preview: this shows how a ${activeMood.name.lowercase(Locale.ROOT)} market pattern affects the portfolio policy. The risk score above is still the latest model reading; it is not recalculated for this preview."
                            } else {
                                val marketPattern = when (activeMood) {
                                    MarketMood.CALM -> "The detected market pattern is Calm, with relatively steady price movement."
                                    MarketMood.VOLATILE -> "The detected market pattern is Volatile, with larger price swings."
                                    MarketMood.BEARISH -> "The detected market pattern is Bearish, with downward market movement."
                                }
                                val scoreMeaning = when (risk.category.lowercase(Locale.ROOT)) {
                                    "action" -> "The risk score has remained above the higher alert line."
                                    "watch" -> "The risk score has reached the Watch line, an early warning to review conditions."
                                    else -> "The risk score is below the Watch line."
                                }
                                "$marketPattern $scoreMeaning These are separate signals and can differ. The score is not a calibrated probability, and it does not predict a guaranteed loss."
                            }
                            PlainEnglishCallout(summary = beginnerSummary)

                            Spacer(modifier = Modifier.height(10.dp))

                            val whyDetail = buildString {
                                risk.explanation?.takeIf { it.isNotBlank() }?.let { append(it) }
                                val ai = when (risk.aiExplanationStatus) {
                                    "ready" -> risk.aiExplanation?.let { "\n\nGemini Flash: $it" }
                                    "not_configured" -> "\n\nGemini Flash narrative is optional (set GEMINI_API_KEY in backend to enable)."
                                    "unavailable" -> "\n\nGemini Flash temporarily unavailable: ${risk.aiExplanationError ?: "unknown"}."
                                    else -> null
                                }
                                if (ai != null) append(ai)
                            }.ifBlank { "LSTM sequence model evaluates ${risk.sequenceLength}-session cross-asset volatility and drawdown scores (uncalibrated)." }

                            WhyExpandableDrawer(
                                title = "Why? AI & Quantitative Reasoning",
                                body = whyDetail
                            )
                        }
                    }

                    // 3. HMM Market Regime Card
                    if (regime != null) {
                        StaggeredEntrance(index = 2) {
                            RegimeBreakdownCard(
                                regime = regime,
                                onOpenGuide = onOpenRegimeGuide
                            )
                        }
                    }

                    // 4. Risk Drivers Bento Grid
                    StaggeredEntrance(index = 3) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Risk Drivers",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "Tap any driver for Why?",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                            drivers.forEach { driver ->
                                RiskDriverCard(driver = driver)
                            }
                        }
                    }

                    // 5. Asset Watchlist with Mini Sparklines
                    StaggeredEntrance(index = 4) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Asset Watchlist",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary
                                )
                                val upCount = assets.count { it.changePercent > 0 }
                                val downCount = assets.count { it.changePercent < 0 }
                                Text(
                                    text = "$upCount up • $downCount down",
                                    style = tabularStyle(MaterialTheme.typography.labelSmall),
                                    color = palette.textSecondary
                                )
                            }

                            val categories = listOf("ALL", "Indices", "Equities", "Commodities", "Bonds")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    val selected = selectedCategory.equals(cat, ignoreCase = true)
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectCategory(cat)
                                            },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.accent.copy(alpha = 0.18f) else palette.surfaceChip,
                                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.borderSubtle)
                                    ) {
                                        Text(
                                            text = if (cat == "ALL") "All" else cat,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) palette.accent else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(assets, key = { it.id }) { asset ->
                                    val isPositive = asset.changePercent >= 0.0
                                    val toneColor = if (isPositive) palette.marketPositive else palette.marketNegative
                                    val spark = remember(asset.id, asset.changePercent, isDemoMode) {
                                        if (isDemoMode) {
                                            com.example.marketmind.data.repository.MockDataProvider.getMockSparkline(asset.id, asset.changePercent)
                                        } else {
                                            emptyList()
                                        }
                                    }
                                    GlassCard(
                                        modifier = Modifier.width(176.dp),
                                        onClick = { selectedAsset = asset },
                                        contentPadding = PaddingValues(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = asset.symbol,
                                                style = tabularStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)),
                                                color = palette.accentSecondary
                                            )
                                            Icon(
                                                imageVector = if (isPositive) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                                contentDescription = null,
                                                tint = toneColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = asset.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        if (spark.isNotEmpty()) {
                                            MiniSparkline(
                                                values = spark,
                                                color = toneColor,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(34.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "As of ${asset.asOfDate ?: "--"}",
                                                style = tabularStyle(MaterialTheme.typography.labelSmall),
                                                color = palette.textMuted
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = Formatters.formatPrice(asset.price, currency),
                                            style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = Formatters.formatPercent(asset.changePercent),
                                            style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)),
                                            color = toneColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. Historical Risk Probability Chart
                    StaggeredEntrance(index = 5) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Historical Risk Probability",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Risk Score History",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                RiskStatusPill(label = "Uncalibrated", tone = SemanticTone.INFO)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            RiskHistoryChart(
                                points = risk.history,
                                threshold = risk.threshold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            PlainEnglishCallout(
                                summary = "See how the model's risk score has changed. The Watch and Action lines mark the model's early and sustained alerts. Past scores do not predict future returns."
                            )
                        }
                    }

                    DisclaimerFooter()
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }

    selectedAsset?.let { asset ->
        AssetDetailModalSheet(
            asset = asset,
            onDismiss = { selectedAsset = null }
        )
    }
}

@Composable
private fun RegimePreviewStrip(
    previewOverride: MarketMood?,
    onSelect: (MarketMood?) -> Unit
) {
    val palette = MarketMindTheme.palette
    val options = listOf(
        null to "Live Feed",
        MarketMood.CALM to "Calm",
        MarketMood.VOLATILE to "Watch",
        MarketMood.BEARISH to "Crisis"
    )
    GlassCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Regime Mode",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (moodOpt, label) ->
                    val active = previewOverride == moodOpt
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelect(moodOpt) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) palette.accent else palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegimeBreakdownCard(
    regime: RegimeData,
    onOpenGuide: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val probs = regime.probabilities
    val calmPct = probs["Calm"] ?: if (regime.regime.equals("Calm", true)) regime.confidence ?: 75f else 10f
    val volPct = probs["Volatile"] ?: if (regime.regime.equals("Volatile", true)) regime.confidence ?: 75f else 15f
    val bearPct = probs["Bearish"] ?: if (regime.regime.equals("Bearish", true)) regime.confidence ?: 75f else 5f

    val tone = when (regime.regime.lowercase(Locale.ROOT)) {
        "calm" -> SemanticTone.CALM
        "bearish" -> SemanticTone.DANGER
        else -> SemanticTone.WATCH
    }
    val patternSummary = when (regime.regime.lowercase(Locale.ROOT)) {
        "calm" -> "Recent prices have moved relatively steadily."
        "volatile" -> "Recent prices have had larger swings than usual."
        "bearish" -> "Recent market movements have mostly been downward."
        else -> "This describes the market pattern in recent data."
    }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Market Pattern",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            ConfidenceBadge(confidencePct = (regime.confidence ?: 88f).roundToInt())
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RiskStatusPill(label = "${regime.regime} Market", tone = tone)
            Text(
                text = "Current market pattern",
                style = tabularStyle(MaterialTheme.typography.labelSmall),
                color = palette.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = patternSummary,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        listOf(
            Triple("Calm", calmPct, palette.riskCalm),
            Triple("Volatile", volPct, palette.riskWatch),
            Triple("Bearish", bearPct, palette.riskDanger)
        ).forEach { (label, pct, barColor) ->
            val animFrac by animateFloatAsState(
                targetValue = (pct / 100f).coerceIn(0.02f, 1f),
                animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                label = "prob_$label"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = barColor,
                    modifier = Modifier.width(62.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.surfaceChip)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animFrac)
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.7f), barColor)))
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.0f%%", pct),
                    style = tabularStyle(MaterialTheme.typography.labelSmall),
                    color = palette.textSecondary,
                    modifier = Modifier.width(40.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        TextButton(
            onClick = onOpenGuide,
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                text = "Explore Regimes & Rules",
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RiskDriverCard(driver: RiskDriverMetric) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    val tone = when (driver.statusLabel.lowercase(Locale.ROOT)) {
        "calm" -> SemanticTone.CALM
        "elevated" -> SemanticTone.DANGER
        else -> SemanticTone.WATCH
    }
    val barColor = when (tone) {
        SemanticTone.CALM -> palette.riskCalm
        SemanticTone.DANGER -> palette.riskDanger
        else -> palette.riskWatch
    }
    val barFrac by animateFloatAsState(
        targetValue = driver.normalizedStress.coerceIn(0.05f, 1f),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "driver_${driver.id}"
    )
    val rot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "driverChevron"
    )

    GlassCard(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            expanded = !expanded
        },
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = driver.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary
                )
                Text(
                    text = driver.oneLineTakeaway,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = driver.formattedValue,
                    style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
                    color = palette.textPrimary
                )
                RiskStatusPill(label = driver.statusLabel, tone = tone)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceChip)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFrac)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
            Text(
                text = "Why?",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accentSecondary
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Expand driver explanation",
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(rot)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                ConfidenceBadge(confidencePct = driver.confidencePct)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = driver.detailedWhy,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}
