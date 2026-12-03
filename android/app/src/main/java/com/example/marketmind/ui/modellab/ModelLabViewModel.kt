package com.example.marketmind.ui.modellab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.marketmind.data.repository.MarketRepository
import com.example.marketmind.data.repository.MarketRepositoryImpl
import com.example.marketmind.domain.model.ModelPerformanceData
import com.example.marketmind.ui.common.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class DuelMetric(val label: String, val scaleMax: Float) {
    ROC_AUC("ROC-AUC", 1f),
    ACCURACY("Accuracy", 1f),
    RECALL("Recall", 1f),
    F1("F1-Score", 0.5f),
    BRIER("Brier (Lower Better)", 1f)
}

class ModelLabViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: MarketRepository = MarketRepositoryImpl(application)

    private val _modelState = MutableStateFlow<UiState<ModelPerformanceData>>(UiState.Loading)
    val modelState: StateFlow<UiState<ModelPerformanceData>> = _modelState.asStateFlow()

    private val _selectedMetric = MutableStateFlow(DuelMetric.ROC_AUC)
    val selectedMetric: StateFlow<DuelMetric> = _selectedMetric.asStateFlow()

    private var refreshJob: Job? = null

    init {
        loadData()
    }

    fun refreshData() {
        if (refreshJob?.isActive == true) return
        loadData()
    }

    fun selectMetric(metric: DuelMetric) {
        _selectedMetric.value = metric
    }

    private fun loadData() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            repository.getModelPerformance().collect { state ->
                _modelState.value = state
            }
        }
    }
}
