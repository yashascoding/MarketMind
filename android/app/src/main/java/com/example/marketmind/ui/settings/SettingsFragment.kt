package com.example.marketmind.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.marketmind.BuildConfig
import com.example.marketmind.R
import kotlinx.coroutines.launch
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.domain.model.DataStatusInfo
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.components.DisclaimerFooter
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.RiskStatusPill
import com.example.marketmind.ui.components.SemanticTone
import com.example.marketmind.ui.components.StaggeredEntrance
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

class SettingsFragment : Fragment() {

    private val viewModel: SettingsViewModel by viewModels()
    private val telemetryViewModel: AppTelemetryViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                val currency by viewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by viewModel.reducedMotionOverride.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()

                val baseUrl by viewModel.baseUrl.collectAsStateWithLifecycle()
                val autoRefresh by viewModel.autoRefresh.collectAsStateWithLifecycle()
                val demoMode by viewModel.demoMode.collectAsStateWithLifecycle()
                val capitalInr by viewModel.portfolioCapitalInr.collectAsStateWithLifecycle()
                val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()
                val dataStatusState by viewModel.dataStatusState.collectAsStateWithLifecycle()
                val connectionResult by viewModel.connectionResult.collectAsStateWithLifecycle()
                val connectionSuccess by viewModel.connectionSuccess.collectAsStateWithLifecycle()
                val isTesting by viewModel.isTesting.collectAsStateWithLifecycle()

                val user = remember { getFirebaseAuth()?.currentUser }
                val displayName = user?.displayName?.takeIf { it.isNotBlank() }
                    ?: if (user != null) "MarketMind User" else getString(R.string.settings_demo_account)
                val emailOrSub = user?.email ?: getString(R.string.settings_demo_account_sub)
                val initials = displayName.split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifEmpty { "MM" }

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    SettingsScreen(
                        initials = initials,
                        displayName = displayName,
                        emailOrSub = emailOrSub,
                        isSignedIn = user != null,
                        baseUrl = baseUrl,
                        autoRefresh = autoRefresh,
                        demoMode = demoMode,
                        themeMode = themeMode,
                        currencyCode = currency,
                        capitalInr = capitalInr,
                        reducedMotion = reducedMotion,
                        biometricEnabled = biometricEnabled,
                        dataStatusState = dataStatusState,
                        connectionResult = connectionResult,
                        connectionSuccess = connectionSuccess,
                        isTesting = isTesting,
                        onBack = { findNavController().navigateUp() },
                        onSaveUrl = { url ->
                            val err = viewModel.saveBaseUrl(url)
                            val msg = err ?: "Backend URL saved."
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                        },
                        onTestConnection = { viewModel.testConnection(it) },
                        onRefreshDataStatus = { viewModel.refreshDataStatus() },
                        onToggleAutoRefresh = { viewModel.saveAutoRefresh(it) },
                        onToggleDemoMode = {
                            viewModel.saveDemoMode(it)
                            telemetryViewModel.refreshTelemetry()
                        },
                        onSelectThemeMode = { viewModel.saveThemeMode(it) },
                        onSelectCurrency = { viewModel.saveCurrencyCode(it) },
                        onSelectCapital = { viewModel.savePortfolioCapitalInr(it) },
                        onToggleReducedMotion = { viewModel.saveReducedMotionOverride(it) },
                        onToggleBiometric = { viewModel.saveBiometricEnabled(it) },
                        onOpenPlaybook = {
                            findNavController().navigate(R.id.action_settings_to_regime_guide)
                        },
                        onSignOut = {
                            viewLifecycleOwner.lifecycleScope.launch {
                                telemetryViewModel.clearSessionState()
                                getFirebaseAuth()?.signOut()
                                val options = NavOptions.Builder()
                                    .setPopUpTo(R.id.navigation_dashboard, true)
                                    .setLaunchSingleTop(true)
                                    .build()
                                findNavController().navigate(R.id.navigation_auth, null, options)
                            }
                        }
                    )
                }
            }
        }
    }

    private fun getFirebaseAuth(): FirebaseAuth? {
        val app = FirebaseApp.getApps(requireContext())
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: return null
        return FirebaseAuth.getInstance(app)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreen(
    initials: String,
    displayName: String,
    emailOrSub: String,
    isSignedIn: Boolean,
    baseUrl: String,
    autoRefresh: Boolean,
    demoMode: Boolean,
    themeMode: String,
    currencyCode: String,
    capitalInr: Double,
    reducedMotion: Boolean,
    biometricEnabled: Boolean,
    dataStatusState: UiState<DataStatusInfo>,
    connectionResult: String?,
    connectionSuccess: Boolean?,
    isTesting: Boolean,
    onBack: () -> Unit,
    onSaveUrl: (String) -> Unit,
    onTestConnection: (String) -> Unit,
    onRefreshDataStatus: () -> Unit,
    onToggleAutoRefresh: (Boolean) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onSelectThemeMode: (String) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onSelectCapital: (Double) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onOpenPlaybook: () -> Unit,
    onSignOut: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val haptic = LocalHapticFeedback.current
    var urlInput by remember { mutableStateOf(baseUrl) }
    LaunchedEffect(baseUrl) {
        if (baseUrl.isNotBlank() && urlInput.isBlank()) urlInput = baseUrl
    }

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
                    text = "Telemetry & Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary
                )
                Text(
                    text = "FastAPI Feeds, Appearance & Simulation Controls",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }

        // 1. Account Profile Card
        StaggeredEntrance(index = 0) {
            GlassCard(accentGlow = palette.accent, elevated = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.accent.copy(alpha = 0.18f))
                            .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSignedIn) "SIGNED-IN PROFILE" else "DEMO SESSION",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = emailOrSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }

        // 2. Appearance, Currency, Capital & Accessibility Preferences
        StaggeredEntrance(index = 1) {
            GlassCard {
                Text(
                    text = "Experience & Simulation",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("THEME", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("dark" to "Dark Obsidian", "light" to "Light Alabaster", "system" to "System").forEach { (key, label) ->
                        ChoiceChip(
                            label = label,
                            selected = themeMode == key,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectThemeMode(key)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("DISPLAY CURRENCY", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("INR" to "₹ INR (Indian Rupee)", "USD" to "$ USD (US Dollar)").forEach { (code, label) ->
                        ChoiceChip(
                            label = label,
                            selected = currencyCode == code,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCurrency(code)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("PORTFOLIO CAPITAL BASELINE", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(100_000.0, 500_000.0, 1_000_000.0, 2_500_000.0).forEach { cap ->
                        ChoiceChip(
                            label = Formatters.formatCapital(cap, currencyCode, compact = true),
                            selected = kotlin.math.abs(capitalInr - cap) < 100.0,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCapital(cap)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                PreferenceToggleRow(
                    title = "Demo / Offline Sample Mode",
                    subtitle = "Explore realistic mock signals without live FastAPI",
                    checked = demoMode,
                    onCheckedChange = onToggleDemoMode
                )
                PreferenceToggleRow(
                    title = "Background Auto-Refresh",
                    subtitle = "Periodically poll FastAPI risk & regime telemetry",
                    checked = autoRefresh,
                    onCheckedChange = onToggleAutoRefresh
                )
                PreferenceToggleRow(
                    title = "Biometric Vault Lock",
                    subtitle = "Require device fingerprint/face on entry",
                    checked = biometricEnabled,
                    onCheckedChange = onToggleBiometric
                )
                PreferenceToggleRow(
                    title = "Reduced Motion Override",
                    subtitle = "Replace ambient mesh drift & springs with calm fades",
                    checked = reducedMotion,
                    onCheckedChange = onToggleReducedMotion
                )
            }
        }

        // 3. 15-Source Telemetry Health Grid (GET /data-status)
        StaggeredEntrance(index = 2) {
            val statusInfo = when (dataStatusState) {
                is UiState.Success -> dataStatusState.data
                is UiState.Error -> dataStatusState.cachedData as? DataStatusInfo
                else -> null
            }

            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "15-Source Telemetry Health",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = when {
                                dataStatusState is UiState.Error -> dataStatusState.message
                                statusInfo != null -> {
                                    val ageLabel = statusInfo.ageDays?.let { " • ${it}d old" } ?: ""
                                    "${statusInfo.provider} • ${statusInfo.freshnessStatus} • as of ${statusInfo.modelAsOf}$ageLabel"
                                }
                                else -> "Inspecting market data feed freshness..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dataStatusState is UiState.Error || statusInfo?.isStale == true) {
                                palette.riskWatch
                            } else {
                                palette.textSecondary
                            }
                        )
                    }
                    IconButton(onClick = onRefreshDataStatus) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = palette.accent)
                    }
                }

                if (statusInfo != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 2
                    ) {
                        statusInfo.sources.forEach { src ->
                            val tone = when {
                                src.sourceType.contains("Local", true) -> SemanticTone.INFO
                                src.isHealthy -> SemanticTone.CALM
                                else -> SemanticTone.WATCH
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = true)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceChip)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = src.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (src.sourceType.contains("Local", true)) Icons.Rounded.Storage else Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = if (tone == SemanticTone.CALM) palette.riskCalm else palette.accentSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${src.sourceType} • ${src.asOfDate}",
                                        style = tabularStyle(MaterialTheme.typography.labelSmall),
                                        color = palette.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Server Connection Card
        StaggeredEntrance(index = 3) {
            GlassCard {
                Text(
                    text = "Server Connection",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceChip(
                        label = "Emulator (10.0.2.2)",
                        selected = urlInput.trimEnd('/') == SettingsDataStore.DEFAULT_BASE_URL.trimEnd('/'),
                        onClick = { urlInput = SettingsDataStore.DEFAULT_BASE_URL }
                    )
                    ChoiceChip(
                        label = "USB (127.0.0.1)",
                        selected = urlInput.trimEnd('/') == SettingsDataStore.USB_REVERSED_BASE_URL.trimEnd('/'),
                        onClick = { urlInput = SettingsDataStore.USB_REVERSED_BASE_URL }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Backend Base URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    textStyle = tabularStyle(MaterialTheme.typography.bodyMedium),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.borderSpecular,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.isNotEmpty()) onTestConnection(trimmed)
                        },
                        enabled = !isTesting,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, palette.accentSecondary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Test", color = palette.accentSecondary)
                    }
                    HapticPrimaryButton(
                        text = "Save URL",
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.isNotEmpty()) onSaveUrl(trimmed)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                AnimatedVisibility(visible = isTesting) {
                    LinearProgressIndicator(
                        color = palette.accent,
                        trackColor = palette.surfaceChip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    )
                }

                if (!connectionResult.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val tone = when (connectionSuccess) {
                        true -> SemanticTone.CALM
                        false -> SemanticTone.DANGER
                        null -> SemanticTone.INFO
                    }
                    RiskStatusPill(
                        label = connectionResult,
                        tone = tone,
                        iconOverride = when (connectionSuccess) {
                            true -> Icons.Rounded.CheckCircle
                            false -> Icons.Rounded.WarningAmber
                            null -> Icons.Rounded.Info
                        }
                    )
                }
            }
        }

        // 5. App Info, Playbook, Sign Out & Disclaimer
        StaggeredEntrance(index = 4) {
            GlassCard {
                Text(
                    text = "Application & Methodology",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "MarketMind Android v${BuildConfig.VERSION_NAME} • Model v${(dataStatusState as? UiState.Success)?.data?.modelVersion ?: "1.2.0"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                HapticPrimaryButton(
                    text = "Explore Regimes & Rules",
                    onClick = onOpenPlaybook,
                    icon = Icons.Rounded.Shield,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isSignedIn) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, palette.riskDanger),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = palette.riskDanger, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign out", color = palette.riskDanger)
                    }
                }
            }
        }

        StaggeredEntrance(index = 5) {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Info, null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Research Prototype Disclaimer",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "This application is an academic research prototype. Market risk predictions and portfolio allocation suggestions are model-generated estimates, not guaranteed outcomes or personal financial advice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }

        DisclaimerFooter()
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = MarketMindTheme.palette
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceChip,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.borderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) palette.accent else palette.textSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = MarketMindTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.accent,
                checkedTrackColor = palette.accent.copy(alpha = 0.35f)
            )
        )
    }
}
