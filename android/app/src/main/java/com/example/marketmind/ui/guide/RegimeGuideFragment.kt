package com.example.marketmind.ui.guide

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.components.ConfidenceBadge
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.PlainEnglishCallout
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import java.util.Locale

class RegimeGuideFragment : Fragment() {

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

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    RegimeGuideScreen(
                        onBack = { findNavController().navigateUp() }
                    )
                }
            }
        }
    }
}

@Composable
private fun RegimeGuideScreen(onBack: () -> Unit) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    var selectedRegimeIdx by remember { mutableIntStateOf(0) }
    var selectedReplayIdx by remember { mutableIntStateOf(0) }

    val states = listOf(
        RegimeInspectorSpec(
            name = "Calm",
            tone = SemanticTone.CALM,
            headline = "Calm Regime • 1,880 Training Days",
            desc = "Low annualized volatility, positive mean NIFTY drift, and contained drawdowns supporting balanced equity participation.",
            vol = "15.5%",
            vix = "17.8",
            dd = "-3.9%",
            persistencePct = 98.2f,
            policy = "Normal (60% NIFTY / 20% Gold / 20% Bonds)"
        ),
        RegimeInspectorSpec(
            name = "Volatile",
            tone = SemanticTone.WATCH,
            headline = "Volatile Regime • 2,628 Training Days",
            desc = "Elevated uncertainty and wider daily swings. HMM transitions remain sticky day-to-day and trigger Cautious hedging.",
            vol = "17.7%",
            vix = "22.8",
            dd = "-26.3%",
            persistencePct = 96.9f,
            policy = "Cautious (40% NIFTY / 25% Gold / 35% Bonds)"
        ),
        RegimeInspectorSpec(
            name = "Bearish",
            tone = SemanticTone.DANGER,
            headline = "Bearish Crisis • 1,635 Training Days",
            desc = "High-stress crisis clustering marked by sharp drawdowns and elevated VIX. Rotates heavily into Sovereign Bonds & Gold.",
            vol = "38.1%",
            vix = "37.7",
            dd = "-25.0%",
            persistencePct = 94.1f,
            policy = "Defensive (25% NIFTY / 25% Gold / 50% Bonds)"
        )
    )
    val activeState = states[selectedRegimeIdx]
    val stateColor = when (activeState.tone) {
        SemanticTone.CALM -> palette.riskCalm
        SemanticTone.WATCH -> palette.riskWatch
        SemanticTone.DANGER -> palette.riskDanger
        SemanticTone.INFO -> palette.accentSecondary
    }

    val replays = remember { QuantSimulator.historicalCrisisReplays() }
    val activeReplay = replays[selectedReplayIdx]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
            }
            Column {
                Text(
                    text = "Regime Playbook",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary
                )
                Text(
                    text = "How MarketMind classifies volatility & sizes hedges",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }

        // 1. HMM State Inspector + Animated Persistence Ring
        StaggeredEntrance(index = 0) {
            GlassCard(accentGlow = stateColor, elevated = true) {
                Text(
                    text = "HMM State Inspector (1990–2016 Fit Reference)",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    states.forEachIndexed { idx, spec ->
                        val active = idx == selectedRegimeIdx
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedRegimeIdx = idx
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) stateColor.copy(alpha = 0.2f) else palette.surfaceChip,
                            border = BorderStroke(1.dp, if (active) stateColor else palette.borderSubtle)
                        ) {
                            Text(
                                text = spec.name,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) stateColor else palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PersistenceRing(
                        pct = activeState.persistencePct,
                        color = stateColor,
                        reducedMotion = reducedMotion
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RiskStatusPill(label = activeState.headline, tone = activeState.tone)
                        Text(
                            text = activeState.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChipBox("7D VOL", activeState.vol, palette.textPrimary, Modifier.weight(1f))
                    StatChipBox("INDIA VIX", activeState.vix, palette.accentSecondary, Modifier.weight(1f))
                    StatChipBox("AVG DD", activeState.dd, palette.riskDanger, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                PlainEnglishCallout(summary = "Allocation Rule: ${activeState.policy}")
            }
        }

        // 2. Interactive Historical Crisis Replay (2008 / 2020 / 2022)
        StaggeredEntrance(index = 1) {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Illustrative Crisis Replay",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Stylized educational scenario: Static 60/20/20 vs. Policy Hedge",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                    RiskStatusPill(label = "Illustrative", tone = SemanticTone.INFO)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    replays.forEachIndexed { idx, replay ->
                        val active = idx == selectedReplayIdx
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedReplayIdx = idx
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                            border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                        ) {
                            Text(
                                text = replay.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) palette.accent else palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChipBox(
                        "STATIC DD",
                        String.format(Locale.US, "%.1f%%", activeReplay.staticDrawdownPct),
                        palette.riskDanger,
                        Modifier.weight(1f)
                    )
                    StatChipBox(
                        "HEDGED DD",
                        String.format(Locale.US, "%.1f%%", activeReplay.hedgedDrawdownPct),
                        palette.riskCalm,
                        Modifier.weight(1f)
                    )
                    StatChipBox(
                        "TRIGGER",
                        "Session ${activeReplay.policyTriggerDay}",
                        palette.accentSecondary,
                        Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                ReplayDualCurveCanvas(
                    staticCurve = activeReplay.staticCurve,
                    hedgedCurve = activeReplay.hedgedCurve,
                    replayKey = activeReplay.id
                )

                Spacer(modifier = Modifier.height(10.dp))
                PlainEnglishCallout(summary = activeReplay.narrative)
            }
        }

        // 3. Crisis Definition & Causal Safeguards
        StaggeredEntrance(index = 2) {
            GlassCard {
                Text(
                    text = "How Elevated Crisis Risk Is Labeled",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "At any close t, the next 10 trading sessions are labeled Elevated Risk if NIFTY 50 suffers a drawdown of at least 5% OR realizes annualized volatility of 30%+.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                WhyExpandableDrawer(
                    title = "Why? Policy Safety Rules & Causal Safeguards",
                    body = "• Risk Watch -> Cautious (40 / 25 / 35)\n" +
                        "• Sustained Action alert (2 sessions) or Bearish regime -> Defensive (25 / 25 / 50)\n" +
                        "• Foreign markets & USD/INR are lagged by 1 session to eliminate look-ahead leakage.\n" +
                        "• HMM runs a causal forward filter rather than full-sequence smoothing.",
                    initiallyExpanded = true
                )
            }
        }

        DisclaimerFooter()
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun PersistenceRing(
    pct: Float,
    color: Color,
    reducedMotion: Boolean
) {
    val palette = MarketMindTheme.palette
    val animFrac by animateFloatAsState(
        targetValue = pct / 100f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "persistRing"
    )
    Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            drawCircle(
                color = palette.surfaceChip,
                style = Stroke(width = stroke)
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = animFrac * 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(Locale.US, "%.1f%%", pct),
                style = tabularStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)),
                color = palette.textPrimary
            )
            Text(
                text = "Sticky",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }
    }
}

@Composable
private fun ReplayDualCurveCanvas(
    staticCurve: List<Float>,
    hedgedCurve: List<Float>,
    replayKey: String
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(replayKey, reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f) else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(145.dp)
    ) {
        if (staticCurve.size < 2 || hedgedCurve.size < 2) return@Canvas
        val minV = minOf(staticCurve.min(), hedgedCurve.min()) - 2f
        val maxV = maxOf(staticCurve.max(), hedgedCurve.max()) + 2f
        val span = (maxV - minV).coerceAtLeast(1f)
        val pad = 8.dp.toPx()
        val w = size.width - pad * 2f
        val h = size.height - pad * 2f

        fun pt(i: Int, count: Int, v: Float) =
            Offset(pad + (i.toFloat() / (count - 1)) * w, pad + h * (1f - (v - minV) / span))

        val sPts = staticCurve.mapIndexed { i, v -> pt(i, staticCurve.size, v) }
        val hPts = hedgedCurve.mapIndexed { i, v -> pt(i, hedgedCurve.size, v) }

        val sPath = Path().apply {
            moveTo(sPts[0].x, sPts[0].y)
            for (i in 1 until sPts.size) {
                val cx = (sPts[i - 1].x + sPts[i].x) / 2f
                cubicTo(cx, sPts[i - 1].y, cx, sPts[i].y, sPts[i].x, sPts[i].y)
            }
        }
        val hPath = Path().apply {
            moveTo(hPts[0].x, hPts[0].y)
            for (i in 1 until hPts.size) {
                val cx = (hPts[i - 1].x + hPts[i].x) / 2f
                cubicTo(cx, hPts[i - 1].y, cx, hPts[i].y, hPts[i].x, hPts[i].y)
            }
        }
        val cushion = Path().apply {
            addPath(hPath)
            for (i in sPts.lastIndex downTo 0) lineTo(sPts[i].x, sPts[i].y)
            close()
        }

        clipRect(left = pad, top = 0f, right = pad + w * reveal.value, bottom = size.height) {
            drawPath(
                path = cushion,
                brush = Brush.verticalGradient(listOf(palette.riskCalm.copy(alpha = 0.25f), Color.Transparent))
            )
            drawPath(
                path = sPath,
                color = palette.riskDanger,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
            )
            drawPath(
                path = hPath,
                color = palette.riskCalm,
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun StatChipBox(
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
            .padding(10.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = tabularStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)),
            color = color
        )
    }
}

private data class RegimeInspectorSpec(
    val name: String,
    val tone: SemanticTone,
    val headline: String,
    val desc: String,
    val vol: String,
    val vix: String,
    val dd: String,
    val persistencePct: Float,
    val policy: String
)
