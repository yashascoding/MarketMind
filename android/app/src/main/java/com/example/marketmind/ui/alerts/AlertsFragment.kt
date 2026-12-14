package com.example.marketmind.ui.alerts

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.marketmind.R
import com.example.marketmind.domain.model.AlertSeverity
import com.example.marketmind.domain.model.MarketAlert
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.components.ConfidenceBadge
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.components.WhyExpandableDrawer
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle

class AlertsFragment : Fragment() {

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
                val alerts by telemetryViewModel.alerts.collectAsStateWithLifecycle()

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    AlertsScreen(
                        alerts = alerts,
                        onBack = { findNavController().navigateUp() },
                        onMarkRead = { telemetryViewModel.markAlertRead(it) },
                        onMarkAllRead = { telemetryViewModel.markAllAlertsRead() },
                        onDeepLink = { target ->
                            val destId = when (target) {
                                "portfolio" -> R.id.navigation_portfolio
                                "analytics" -> R.id.navigation_analytics
                                else -> R.id.navigation_model_lab
                            }
                            findNavController().navigate(destId)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertsScreen(
    alerts: List<MarketAlert>,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeepLink: (String) -> Unit
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(alerts, selectedFilter) {
        when (selectedFilter) {
            "CRITICAL" -> alerts.filter { it.severity == AlertSeverity.CRITICAL }
            "ELEVATED" -> alerts.filter { it.severity == AlertSeverity.ELEVATED }
            "ADVISORY" -> alerts.filter { it.severity == AlertSeverity.ADVISORY || it.severity == AlertSeverity.RESOLVED }
            else -> alerts
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "AI Signal & Alerts Feed",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Regime shifts, threshold crossings & hedge triggers",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }
            TextButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onMarkAllRead()
            }) {
                Icon(Icons.Rounded.DoneAll, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Mark read", style = MaterialTheme.typography.labelMedium, color = palette.accent)
            }
        }

        val filters = listOf("ALL" to "All", "CRITICAL" to "Critical", "ELEVATED" to "Elevated", "ADVISORY" to "Advisory")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { (key, label) ->
                val active = selectedFilter == key
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFilter = key
                        },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.borderSubtle)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) palette.accent else palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            GlassCard {
                Text(
                    text = "No alerts match this filter right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        } else {
            filtered.forEachIndexed { idx, alert ->
                StaggeredEntrance(index = idx) {
                    AlertTimelineCard(
                        alert = alert,
                        isLast = idx == filtered.lastIndex,
                        onMarkRead = { onMarkRead(alert.id) },
                        onDeepLink = {
                            onMarkRead(alert.id)
                            onDeepLink(alert.actionTarget)
                        }
                    )
                }
            }
        }

        DisclaimerFooter()
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun AlertTimelineCard(
    alert: MarketAlert,
    isLast: Boolean,
    onMarkRead: () -> Unit,
    onDeepLink: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val (tone, sevLabel, sevIcon) = when (alert.severity) {
        AlertSeverity.CRITICAL -> Triple(SemanticTone.DANGER, "Critical", Icons.Rounded.LocalFireDepartment)
        AlertSeverity.ELEVATED -> Triple(SemanticTone.WATCH, "Elevated", Icons.Rounded.WarningAmber)
        AlertSeverity.ADVISORY -> Triple(SemanticTone.INFO, "Advisory", Icons.Rounded.Info)
        AlertSeverity.RESOLVED -> Triple(SemanticTone.CALM, "Clear", Icons.Rounded.VerifiedUser)
    }
    val nodeColor = when (tone) {
        SemanticTone.DANGER -> palette.riskDanger
        SemanticTone.WATCH -> palette.riskWatch
        SemanticTone.CALM -> palette.riskCalm
        SemanticTone.INFO -> palette.accentSecondary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Vertical timeline rail + glowing status node
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(nodeColor)
                    .border(2.dp, palette.surfaceElevated, CircleShape)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(148.dp)
                        .background(palette.borderSubtle)
                )
            }
        }

        GlassCard(
            accentGlow = if (!alert.isRead) nodeColor else null,
            onClick = onMarkRead,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RiskStatusPill(label = sevLabel, tone = tone, iconOverride = sevIcon)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!alert.isRead) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                    Text(
                        text = alert.timestamp,
                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                        color = palette.textMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = alert.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = alert.summary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConfidenceBadge(confidencePct = alert.confidencePct)
                Text(
                    text = alert.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            WhyExpandableDrawer(
                title = "Why? Telemetry & Trigger Rule",
                body = alert.detailedWhy
            )

            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onDeepLink,
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = alert.actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
}
