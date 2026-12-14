package com.example.marketmind.ui.modellab

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.marketmind.ui.common.ErrorType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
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
import androidx.navigation.fragment.findNavController
import com.example.marketmind.R
import com.example.marketmind.domain.model.ModelPerformanceData
import com.example.marketmind.ui.charts.AnimatedPipelineDiagram
import com.example.marketmind.ui.charts.CalibrationPreviewChart
import com.example.marketmind.ui.charts.MiniPolicyDonut
import com.example.marketmind.ui.charts.MorphingModelBars
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.ShimmerDashboardSkeleton
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.example.marketmind.ui.views.ModelBarItem
import java.util.Locale

class ModelLabFragment : Fragment() {

    private val viewModel: ModelLabViewModel by viewModels()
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

                val modelState by viewModel.modelState.collectAsStateWithLifecycle()
                val selectedMetric by viewModel.selectedMetric.collectAsStateWithLifecycle()
                val isDemoMode by telemetryViewModel.demoMode.collectAsStateWithLifecycle()

                LaunchedEffect(modelState, isDemoMode) {
                    val authErr = modelState as? UiState.Error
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
                    ModelLabScreen(
                        modelState = modelState,
                        selectedMetric = selectedMetric,
                        onSelectMetric = { viewModel.selectMetric(it) },
                        onRefresh = { viewModel.refreshData() },
                        onOpenRegimeGuide = {
                            findNavController().navigate(R.id.action_model_lab_to_regime_guide)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelLabScreen(
    modelState: UiState<ModelPerformanceData>,
    selectedMetric: DuelMetric,
    onSelectMetric: (DuelMetric) -> Unit,
    onRefresh: () -> Unit,
    onOpenRegimeGuide: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current

    val data = when (modelState) {
        is UiState.Success -> modelState.data
        is UiState.Error -> modelState.cachedData as? ModelPerformanceData
        else -> null
    }

    var selectedPipelineStage by remember { mutableIntStateOf(0) }
    var duelViewMode by remember { mutableStateOf("DUEL") } // "DUEL" | "CALIBRATION"
    var sandboxRiskPct by remember { mutableFloatStateOf(34f) }
    var sandboxRegime by remember { mutableStateOf("Volatile") }

    PullToRefreshBox(
        isRefreshing = modelState is UiState.Loading && data != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            modelState is UiState.Loading && data == null -> ShimmerDashboardSkeleton()
            modelState is UiState.Error && data == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(accentGlow = palette.riskDanger) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = palette.riskDanger)
                            Text("Model Lab Unavailable", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(modelState.message, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(text = "Retry", onClick = onRefresh, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            data == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard {
                        Text("No Model Evaluation Loaded", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Sign in to fetch evaluation metrics or switch to Demo Mode in Settings.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        HapticPrimaryButton(text = "Refresh", onClick = onRefresh, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            else -> {
                val perf = data

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Animated Pipeline Flow Diagram
                    StaggeredEntrance(index = 0) {
                        GlassCard(accentGlow = palette.accentSecondary, elevated = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "AI Model Lab",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Causal Inference Pipeline • v${perf.modelVersion}",
                                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                                        color = palette.textSecondary
                                    )
                                }
                                RiskStatusPill(
                                    label = "Causal Safe",
                                    tone = SemanticTone.INFO,
                                    iconOverride = Icons.Rounded.Biotech
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            AnimatedPipelineDiagram(
                                selectedStage = selectedPipelineStage,
                                onSelectStage = { selectedPipelineStage = it },
                                sequenceLength = perf.sequenceLength,
                                featureCount = perf.featureCount.coerceAtLeast(128)
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            val stageDetail = when (selectedPipelineStage) {
                                1 -> "Engineered ${perf.featureCount.coerceAtLeast(128)} rolling features (7/30d volatility, 50/200d MA ratios, drawdowns). Foreign closes, USD/INR, and gilt-fund NAV are lagged by 1 NIFTY session."
                                2 -> "${perf.architecture} over ${perf.sequenceLength}-session windows, paired with a causal 3-state forward Gaussian HMM filter. Watch (F1): ${String.format(Locale.US, "%.1f%%", perf.decisionThresholdPct)}; Action (F0.5, ${perf.actionPersistenceSessions}d): ${String.format(Locale.US, "%.1f%%", perf.actionThresholdPct)}."
                                3 -> "Translates LSTM stress + HMM regime into bounded Normal (60/20/20), Cautious (40/25/35), or Defensive (25/25/50) weights with ${perf.actionPersistenceSessions}-session action persistence."
                                else -> "Aligns 15 market datasets on the NIFTY master calendar (${perf.trainRange} train; ${perf.testRange} post-hoc test window)."
                            }
                            PlainEnglishCallout(summary = stageDetail)
                        }
                    }

                    // 2. Out-of-Sample Model Duel + Calibration Curve Toggle
                    StaggeredEntrance(index = 1) {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (perf.isIndependentOutOfSample) "Out-of-Sample Evaluation" else "Historical Evaluation (Post-Hoc Policy)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Test window: ${perf.testRange} • Prospective: ${perf.prospectiveStatus ?: "not_yet_collected"} (${perf.prospectiveMaturedCount} matured)",
                                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                                        color = palette.textSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("DUEL" to "Duel", "CALIBRATION" to "Calibrate").forEach { (key, lbl) ->
                                        val active = duelViewMode == key
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    duelViewMode = key
                                                },
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                                            border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (active) palette.accent else palette.textSecondary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (duelViewMode == "DUEL") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DuelMetric.entries.forEach { metric ->
                                        val selected = metric == selectedMetric
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onSelectMetric(metric)
                                                },
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (selected) palette.accentSecondary.copy(alpha = 0.18f) else palette.surfaceChip,
                                            border = BorderStroke(1.dp, if (selected) palette.accentSecondary else palette.borderSubtle)
                                        ) {
                                            Text(
                                                text = metric.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (selected) palette.accentSecondary else palette.textSecondary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))

                                val barItems = perf.modelComparisons.map { entry ->
                                    val score = when (selectedMetric) {
                                        DuelMetric.ROC_AUC -> entry.rocAuc.toFloat()
                                        DuelMetric.ACCURACY -> entry.accuracy.toFloat()
                                        DuelMetric.RECALL -> entry.recall.toFloat()
                                        DuelMetric.F1 -> entry.f1.toFloat()
                                        DuelMetric.BRIER -> entry.brierScore.toFloat()
                                    }
                                    val col = when {
                                        entry.modelName.contains("LSTM", true) -> palette.accentSecondary
                                        entry.modelName.contains("Logistic", true) -> palette.riskWatch
                                        else -> palette.accent
                                    }
                                    ModelBarItem(
                                        label = entry.modelName,
                                        score = score,
                                        color = col.toArgb(),
                                        formattedValue = String.format(Locale.US, "%.3f", score)
                                    )
                                }
                                MorphingModelBars(items = barItems, scaleMax = selectedMetric.scaleMax)

                                Spacer(modifier = Modifier.height(12.dp))
                                val metricBeginnerNote = when (selectedMetric) {
                                    DuelMetric.ROC_AUC -> "ROC-AUC measures how well the model separates calm days from upcoming crisis windows (higher = better)."
                                    DuelMetric.ACCURACY -> "Accuracy shows overall correct classifications, though imbalanced crash events also require F1 and ROC-AUC."
                                    DuelMetric.RECALL -> "Recall tracks how many true market stress episodes the model successfully caught early."
                                    DuelMetric.F1 -> "F1 balances catching crises early without triggering excessive false alarms."
                                    DuelMetric.BRIER -> "Brier score measures probability error (lower = better). Because LSTM uses class weights, outputs reflect relative stress."
                                }
                                PlainEnglishCallout(summary = metricBeginnerNote)
                            } else {
                                CalibrationPreviewChart(
                                    bins = perf.calibrationBins,
                                    brierScore = perf.calibrationBrierScore
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                PlainEnglishCallout(
                                    summary = "Class-weighted training pushes LSTM risk scores above base rates; scores are uncalibrated rankings, not calibrated crisis probabilities."
                                )
                            }
                            if (!perf.evaluationCaveat.isNullOrBlank() || !perf.prospectiveNote.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                PlainEnglishCallout(
                                    summary = listOfNotNull(perf.evaluationCaveat, perf.prospectiveNote).joinToString(" ")
                                )
                            }
                        }
                    }

                    // 3. Test Backtest vs 60/20/20 Scorecard
                    if (perf.strategyBacktest != null && perf.benchmarkBacktest != null) {
                        StaggeredEntrance(index = 2) {
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Historical Backtest vs. 60/20/20",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    RiskStatusPill(label = "Post-Hoc", tone = SemanticTone.WATCH)
                                }
                                Spacer(modifier = Modifier.height(12.dp))

                                val s = perf.strategyBacktest
                                val b = perf.benchmarkBacktest
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ScorecardCell("SHARPE RATIO", String.format(Locale.US, "%.2f vs %.2f", s.sharpeRatio, b.sharpeRatio), palette.marketPositive, Modifier.weight(1f))
                                    ScorecardCell("MAX DRAWDOWN", String.format(Locale.US, "%.1f%% vs %.1f%%", s.maxDrawdownPct, b.maxDrawdownPct), palette.accentSecondary, Modifier.weight(1f))
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ScorecardCell("TOTAL RETURN", String.format(Locale.US, "%.1f%% vs %.1f%%", s.cumulativeReturnPct, b.cumulativeReturnPct), palette.textPrimary, Modifier.weight(1f))
                                    ScorecardCell("VOLATILITY", String.format(Locale.US, "%.1f%% vs %.1f%%", s.volatilityPct, b.volatilityPct), palette.riskCalm, Modifier.weight(1f))
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                WhyExpandableDrawer(
                                    title = "Why? Backtest Costs & Assumptions",
                                    body = perf.warnings.joinToString("\n• ", prefix = "• ")
                                )
                            }
                        }
                    }

                    // 4. Interactive Policy Stress Sandbox with Live Mini Policy Donut
                    StaggeredEntrance(index = 3) {
                        val watchThresholdPct = perf.decisionThresholdPct.toFloat()
                        val actionThresholdPct = perf.actionThresholdPct.toFloat()
                        val (policyName, weightsTriple, accentCol, reason) = when {
                            sandboxRiskPct >= actionThresholdPct -> QuadPolicy(
                                "Defensive",
                                Triple(25f, 25f, 50f),
                                palette.riskDanger,
                                String.format(Locale.US, "Sustained Action risk (>=%.1f%% for %d sessions) triggers 25/25/50 Defensive bond & gold allocation.", actionThresholdPct, perf.actionPersistenceSessions)
                            )
                            sandboxRegime == "Bearish" -> QuadPolicy(
                                "Defensive",
                                Triple(25f, 25f, 50f),
                                palette.riskDanger,
                                "Bearish HMM state shifts allocation defensively to 25% Equity / 25% Gold / 50% Sovereign Bonds."
                            )
                            sandboxRegime == "Volatile" || sandboxRiskPct >= watchThresholdPct -> QuadPolicy(
                                "Cautious",
                                Triple(40f, 25f, 35f),
                                palette.riskWatch,
                                String.format(Locale.US, "Volatile regime or Watch score (>=%.1f%%) activates balanced Cautious 40/25/35 weights.", watchThresholdPct)
                            )
                            else -> QuadPolicy(
                                "Normal",
                                Triple(60f, 20f, 20f),
                                palette.riskCalm,
                                "Calm regime with risk below Watch threshold permits standard 60/20/20 weights."
                            )
                        }

                        GlassCard(accentGlow = accentCol) {
                            Text(
                                text = "Policy Stress Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Slide hypothetical risk & toggle regime to watch target weights morph live",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                MiniPolicyDonut(
                                    niftyPct = weightsTriple.first,
                                    goldPct = weightsTriple.second,
                                    bondsPct = weightsTriple.third,
                                    policyName = policyName,
                                    accentColor = accentCol
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "LSTM Stress: ${String.format(Locale.US, "%.0f%%", sandboxRiskPct)}",
                                        style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
                                        color = accentCol
                                    )
                                    Slider(
                                        value = sandboxRiskPct,
                                        onValueChange = { sandboxRiskPct = it },
                                        valueRange = 0f..100f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = accentCol,
                                            activeTrackColor = accentCol,
                                            inactiveTrackColor = palette.surfaceChip
                                        )
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Calm", "Volatile", "Bearish").forEach { reg ->
                                            val active = sandboxRegime == reg
                                            Surface(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        sandboxRegime = reg
                                                    },
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (active) accentCol.copy(alpha = 0.2f) else palette.surfaceChip,
                                                border = BorderStroke(1.dp, if (active) accentCol else palette.borderSubtle)
                                            ) {
                                                Text(
                                                    text = reg,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (active) accentCol else palette.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            PlainEnglishCallout(summary = reason)
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = onOpenRegimeGuide,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Open Regime Playbook & Historical Replays", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = palette.accent, modifier = Modifier.size(16.dp))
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
private fun ScorecardCell(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceChip)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
            color = color
        )
    }
}

private data class QuadPolicy<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
