package com.example.marketmind.ui.common

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.marketmind.data.api.FirebaseAuthTokenProvider
import com.example.marketmind.data.cache.LocalCacheManager
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.data.repository.MarketRepository
import com.example.marketmind.data.repository.MarketRepositoryImpl
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.domain.model.MarketAlert
import com.example.marketmind.domain.model.MarketAsset
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.domain.model.RegimeData
import com.example.marketmind.domain.model.RiskData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Activity-scoped reactive telemetry store synchronizing the shared ambient mesh mood,
 * live ticker strip, unread AI alerts, theme, currency, auth state, and reduced-motion settings.
 */
class AppTelemetryViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsDataStore = SettingsDataStore(application)
    private val cacheManager = LocalCacheManager(application)
    private val authTokenProvider = FirebaseAuthTokenProvider(application)
    private val repository: MarketRepository = MarketRepositoryImpl(application)
    private val networkMonitor = NetworkMonitor(application)

    val themeMode: StateFlow<String> = settingsDataStore.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "dark")

    val currencyCode: StateFlow<String> = settingsDataStore.currencyCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "INR")

    val reducedMotionOverride: StateFlow<Boolean> = settingsDataStore.reducedMotionOverride
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val portfolioCapitalInr: StateFlow<Double> = settingsDataStore.portfolioCapitalInr
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 500_000.0)

    val demoMode: StateFlow<Boolean> = settingsDataStore.demoMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), networkMonitor.isCurrentlyOnline())

    private val _liveRisk = MutableStateFlow<RiskData?>(null)
    val liveRisk: StateFlow<RiskData?> = _liveRisk.asStateFlow()

    private val _liveRegime = MutableStateFlow<RegimeData?>(null)
    val liveRegime: StateFlow<RegimeData?> = _liveRegime.asStateFlow()

    private val _tickerAssets = MutableStateFlow<List<MarketAsset>>(emptyList())
    val tickerAssets: StateFlow<List<MarketAsset>> = _tickerAssets.asStateFlow()

    private val _authRequiredError = MutableStateFlow<String?>(null)
    val authRequiredError: StateFlow<String?> = _authRequiredError.asStateFlow()

    private val _previewMoodOverride = MutableStateFlow<MarketMood?>(null)
    val previewMoodOverride: StateFlow<MarketMood?> = _previewMoodOverride.asStateFlow()

    private val _readAlertIds = MutableStateFlow<Set<String>>(emptySet())

    val activeMood: StateFlow<MarketMood> = combine(
        _previewMoodOverride,
        _liveRegime,
        _liveRisk
    ) { overrideMood, regime, risk ->
        overrideMood ?: deriveMood(regime, risk)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MarketMood.VOLATILE)

    val alerts: StateFlow<List<MarketAlert>> = combine(
        _liveRisk,
        _liveRegime,
        activeMood,
        _readAlertIds
    ) { risk, regime, mood, readIds ->
        QuantSimulator.buildAlertsFeed(risk, regime, mood).map { alert ->
            alert.copy(isRead = alert.id in readIds)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        QuantSimulator.buildAlertsFeed(null, null, MarketMood.VOLATILE)
    )

    val unreadAlertCount: StateFlow<Int> = alerts.combine(_readAlertIds) { list, readIds ->
        list.count { it.id !in readIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)

    init {
        viewModelScope.launch {
            if (settingsDataStore.demoMode.first() || authTokenProvider.isSignedIn()) {
                refreshTelemetry()
            }
        }
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            val isDemo = settingsDataStore.demoMode.first()
            if (!isDemo && !authTokenProvider.isSignedIn()) {
                return@launch
            }
            _authRequiredError.value = null
            launch {
                repository.getRiskData().collect { state ->
                    when {
                        state is UiState.Success -> {
                            _liveRisk.value = state.data
                            _authRequiredError.value = null
                        }
                        state is UiState.Error && (state.type == ErrorType.UNAUTHORIZED || state.type == ErrorType.FORBIDDEN) -> {
                            _authRequiredError.value = state.message
                        }
                        state is UiState.Error && state.cachedData is RiskData -> {
                            _liveRisk.value = state.cachedData
                        }
                    }
                }
            }
            launch {
                repository.getRegimeData().collect { state ->
                    when {
                        state is UiState.Success -> _liveRegime.value = state.data
                        state is UiState.Error && (state.type == ErrorType.UNAUTHORIZED || state.type == ErrorType.FORBIDDEN) -> {
                            _authRequiredError.value = state.message
                        }
                        state is UiState.Error && state.cachedData is RegimeData -> {
                            _liveRegime.value = state.cachedData
                        }
                    }
                }
            }
            launch {
                repository.getMarketOverview().collect { state ->
                    if (state is UiState.Success && state.data.isNotEmpty()) {
                        _tickerAssets.value = state.data
                    }
                }
            }
        }
    }

    fun updateRiskAndRegime(risk: RiskData?, regime: RegimeData?, assets: List<MarketAsset>? = null) {
        if (risk != null) _liveRisk.value = risk
        if (regime != null) _liveRegime.value = regime
        if (!assets.isNullOrEmpty()) _tickerAssets.value = assets
    }

    fun notifyAuthError(message: String) {
        _authRequiredError.value = message
    }

    fun clearAuthError() {
        _authRequiredError.value = null
    }

    suspend fun clearSessionState() {
        _liveRisk.value = null
        _liveRegime.value = null
        _tickerAssets.value = emptyList()
        _authRequiredError.value = null
        _previewMoodOverride.value = null
        settingsDataStore.saveDemoMode(false)
        cacheManager.clearAll()
    }

    fun setPreviewMood(mood: MarketMood?) {
        _previewMoodOverride.value = mood
    }

    fun toggleThemeMode() {
        viewModelScope.launch {
            val next = if (themeMode.value == "light") "dark" else "light"
            settingsDataStore.saveThemeMode(next)
        }
    }

    fun savePortfolioCapitalInr(capitalInr: Double) {
        viewModelScope.launch {
            settingsDataStore.savePortfolioCapitalInr(capitalInr)
        }
    }

    fun markAlertRead(id: String) {
        _readAlertIds.value = _readAlertIds.value + id
    }

    fun markAllAlertsRead() {
        _readAlertIds.value = alerts.value.map { it.id }.toSet()
    }

    private fun deriveMood(regime: RegimeData?, risk: RiskData?): MarketMood {
        val reg = regime?.regime?.lowercase(Locale.ROOT)
        val prob = risk?.probability ?: 34.2f
        val threshold = risk?.threshold ?: 43.5f
        return when {
            reg == "bearish" || prob >= threshold + 18f -> MarketMood.BEARISH
            reg == "calm" && prob < threshold * 0.72f -> MarketMood.CALM
            else -> MarketMood.VOLATILE
        }
    }
}
