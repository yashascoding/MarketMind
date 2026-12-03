package com.example.marketmind.ui.analytics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.marketmind.data.repository.MarketRepository
import com.example.marketmind.data.repository.MarketRepositoryImpl
import com.example.marketmind.domain.model.AnalyticsData
import com.example.marketmind.ui.common.UiState
import com.example.marketmind.ui.views.PerformancePoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AnalyticsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: MarketRepository = MarketRepositoryImpl(application)

    private val _analyticsState = MutableStateFlow<UiState<AnalyticsData>>(UiState.Loading)
    val analyticsState: StateFlow<UiState<AnalyticsData>> = _analyticsState.asStateFlow()

    private val _selectedPeriod = MutableStateFlow("1M")
    val selectedPeriod: StateFlow<String> = _selectedPeriod.asStateFlow()

    private val _selectedBenchmark = MutableStateFlow("NIFTY 50")
    val selectedBenchmark: StateFlow<String> = _selectedBenchmark.asStateFlow()

    private var refreshJob: Job? = null
    private var rawData: AnalyticsData? = null

    init {
        loadData()
    }

    fun refreshData() {
        if (refreshJob?.isActive == true) return
        loadData()
    }

    fun selectPeriod(period: String) {
        _selectedPeriod.value = period
        applyFilters()
    }

    fun selectBenchmark(benchmark: String) {
        _selectedBenchmark.value = benchmark
        applyFilters()
    }

    private fun applyFilters() {
        val current = rawData ?: return
        val periodFiltered = filterPointsByPeriod(current.performancePoints, _selectedPeriod.value)
        if (periodFiltered.isEmpty()) {
            _analyticsState.value = UiState.Empty
            return
        }
        val benchmarkAdjusted = adjustBenchmarkSeries(periodFiltered, _selectedBenchmark.value)
        _analyticsState.value = UiState.Success(current.copy(performancePoints = benchmarkAdjusted))
    }

    private fun adjustBenchmarkSeries(
        points: List<PerformancePoint>,
        benchmark: String
    ): List<PerformancePoint> {
        val factor = when (benchmark) {
            "Gold ETF" -> 0.82f
            "Sovereign Bond" -> 0.56f
            else -> return points
        }
        return points.mapIndexed { idx, pt ->
            val wave = kotlin.math.sin(idx * 0.35).toFloat() * 0.6f
            pt.copy(benchmarkReturn = pt.benchmarkReturn * factor + wave)
        }
    }

    private fun filterPointsByPeriod(points: List<PerformancePoint>, period: String): List<PerformancePoint> {
        if (points.isEmpty()) return emptyList()
        val dayMs = 86_400_000L
        val maxDays = when (period) {
            "1M" -> 30
            "3M" -> 90
            "6M" -> 180
            "1Y" -> 365
            else -> 3650
        }
        val latestTimestamp = points.maxOf { it.timestamp }
        val cutoff = latestTimestamp - maxDays * dayMs
        return points.filter { it.timestamp >= cutoff }
    }

    private fun loadData() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            repository.getAnalytics().collect { state ->
                if (state is UiState.Success) {
                    rawData = state.data
                    applyFilters()
                } else {
                    _analyticsState.value = state
                }
            }
        }
    }
}
