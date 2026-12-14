package com.example.marketmind.ui.settings

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.data.repository.MarketRepository
import com.example.marketmind.data.repository.MarketRepositoryImpl
import com.example.marketmind.domain.model.DataStatusInfo
import com.example.marketmind.ui.common.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsDataStore = SettingsDataStore(application)
    private val repository: MarketRepository = MarketRepositoryImpl(application)

    val baseUrl: StateFlow<String> = settingsDataStore.baseUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val autoRefresh: StateFlow<Boolean> = settingsDataStore.autoRefresh
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val demoMode: StateFlow<Boolean> = settingsDataStore.demoMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val themeMode: StateFlow<String> = settingsDataStore.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "dark")

    val currencyCode: StateFlow<String> = settingsDataStore.currencyCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "INR")

    val portfolioCapitalInr: StateFlow<Double> = settingsDataStore.portfolioCapitalInr
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 500_000.0)

    val reducedMotionOverride: StateFlow<Boolean> = settingsDataStore.reducedMotionOverride
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val biometricEnabled: StateFlow<Boolean> = settingsDataStore.biometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _dataStatusState = MutableStateFlow<UiState<DataStatusInfo>>(UiState.Loading)
    val dataStatusState: StateFlow<UiState<DataStatusInfo>> = _dataStatusState.asStateFlow()

    private val _connectionResult = MutableStateFlow<String?>(null)
    val connectionResult: StateFlow<String?> = _connectionResult.asStateFlow()

    private val _connectionSuccess = MutableStateFlow<Boolean?>(null)
    val connectionSuccess: StateFlow<Boolean?> = _connectionSuccess.asStateFlow()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    init {
        refreshDataStatus()
    }

    fun refreshDataStatus() {
        viewModelScope.launch {
            repository.getDataStatus().collect { state ->
                _dataStatusState.value = state
            }
        }
    }

    fun saveBaseUrl(url: String): String? {
        val isDebuggable =
            getApplication<Application>().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val (valid, error) = SettingsDataStore.validateBackendUrl(url, isDebuggable)
        if (!valid) {
            _connectionSuccess.value = false
            _connectionResult.value = error ?: "Invalid backend URL."
            return error
        }
        viewModelScope.launch {
            settingsDataStore.saveBaseUrl(url.trim())
            refreshDataStatus()
        }
        return null
    }

    fun saveAutoRefresh(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.saveAutoRefresh(enabled) }
    }

    fun saveDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.saveDemoMode(enabled)
            refreshDataStatus()
        }
    }

    fun saveThemeMode(mode: String) {
        viewModelScope.launch { settingsDataStore.saveThemeMode(mode) }
    }

    fun saveCurrencyCode(code: String) {
        viewModelScope.launch { settingsDataStore.saveCurrencyCode(code) }
    }

    fun savePortfolioCapitalInr(capitalInr: Double) {
        viewModelScope.launch { settingsDataStore.savePortfolioCapitalInr(capitalInr) }
    }

    fun saveReducedMotionOverride(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.saveReducedMotionOverride(enabled) }
    }

    fun saveBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.saveBiometricEnabled(enabled) }
    }

    fun testConnection(url: String) {
        val isDebuggable =
            getApplication<Application>().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val (valid, error) = SettingsDataStore.validateBackendUrl(url, isDebuggable)
        if (!valid) {
            _connectionSuccess.value = false
            _connectionResult.value = error ?: "Invalid backend URL."
            return
        }
        viewModelScope.launch {
            _isTesting.value = true
            _connectionSuccess.value = null
            _connectionResult.value = "Testing connection to $url..."
            val (success, message) = repository.testConnection(url.trim())
            _isTesting.value = false
            _connectionSuccess.value = success
            _connectionResult.value = message
            if (success) refreshDataStatus()
        }
    }
}
