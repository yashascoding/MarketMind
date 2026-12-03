package com.example.marketmind.data.dto

import com.google.gson.annotations.SerializedName

data class HealthDto(
    @SerializedName("status") val status: String? = null
)

/**
 * Backend response DTO for GET /predict-risk
 * All fields nullable to handle contract changes gracefully.
 */
data class RiskDto(
    @SerializedName("risk_probability") val riskProbability: Float? = null,
    @SerializedName("risk_threshold") val riskThreshold: Float? = null,
    @SerializedName("risk_action_threshold") val riskActionThreshold: Float? = null,
    @SerializedName("risk_level") val riskLevel: String? = null,
    @SerializedName("risk_tier") val riskTier: String? = null,
    @SerializedName("risk_action_confirmed") val riskActionConfirmed: Boolean? = null,
    @SerializedName("explanation") val explanation: String? = null,
    @SerializedName("ai_explanation") val aiExplanation: String? = null,
    @SerializedName("ai_explanation_status") val aiExplanationStatus: String? = null,
    @SerializedName("ai_explanation_error") val aiExplanationError: String? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    @SerializedName("history") val history: List<RiskHistoryItemDto>? = null
)

data class RiskHistoryItemDto(
    @SerializedName("timestamp") val timestamp: Long? = null,
    @SerializedName("probability") val probability: Float? = null
)

/**
 * Backend response DTO for GET /market-regime
 */
data class RegimeDto(
    @SerializedName("regime") val regime: String? = null,
    @SerializedName("confidence") val confidence: Float? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    @SerializedName("probabilities") val probabilities: Map<String, Float>? = null
)

data class CurrentAllocationRequestDto(
    @SerializedName("nifty50") val nifty50: Double,
    @SerializedName("gold") val gold: Double,
    @SerializedName("bonds") val bonds: Double
)

/**
 * Backend response DTO for GET /portfolio/recommend
 */
data class PortfolioRecommendationDto(
    @SerializedName("strategy") val strategy: String? = null,
    @SerializedName("allocations") val allocations: List<AllocationItemDto>? = null,
    @SerializedName("explanation") val explanation: String? = null,
    @SerializedName("risk_exposure") val riskExposure: String? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    @SerializedName("current_allocation_source") val currentAllocationSource: String? = null
)

data class AllocationItemDto(
    @SerializedName("asset_id") val assetId: String? = null,
    @SerializedName("asset_name") val assetName: String? = null,
    @SerializedName("current_pct") val currentPct: Float? = null,
    @SerializedName("suggested_pct") val suggestedPct: Float? = null,
    @SerializedName("difference_pct") val differencePct: Float? = null,
    @SerializedName("color") val color: String? = null
)

/**
 * Backend response DTO for GET /market-overview
 */
data class MarketOverviewDto(
    @SerializedName("assets") val assets: List<AssetItemDto>? = null,
    @SerializedName("timestamp") val timestamp: String? = null
)

data class AssetItemDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("symbol") val symbol: String? = null,
    @SerializedName("price") val price: Double? = null,
    @SerializedName("change_pct") val changePct: Double? = null,
    @SerializedName("trend") val trend: String? = null,
    @SerializedName("category") val category: String? = null
)

/**
 * Placeholder DTO for future analytics endpoint
 */
data class AnalyticsDto(
    @SerializedName("performance") val performance: List<PerformanceItemDto>? = null,
    @SerializedName("sharpe_ratio") val sharpeRatio: Double? = null,
    @SerializedName("max_drawdown") val maxDrawdown: Double? = null,
    @SerializedName("volatility") val volatility: Double? = null,
    @SerializedName("insights") val insights: String? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    @SerializedName("regime_segments") val regimeSegments: List<RegimeSegmentDto>? = null,
    @SerializedName("model_performance") val modelPerformance: Map<String, ModelEvaluationDto>? = null
)

data class PerformanceItemDto(
    @SerializedName("timestamp") val timestamp: Long? = null,
    @SerializedName("portfolio_return") val portfolioReturn: Float? = null,
    @SerializedName("benchmark_return") val benchmarkReturn: Float? = null
)

data class RegimeSegmentDto(
    @SerializedName("regime") val regime: String? = null,
    @SerializedName("percentage") val percentage: Float? = null
)

data class ModelEvaluationDto(
    @SerializedName("test") val test: ModelMetricsDto? = null
)

data class ModelMetricsDto(
    @SerializedName("accuracy") val accuracy: Double? = null,
    @SerializedName("precision") val precision: Double? = null,
    @SerializedName("recall") val recall: Double? = null,
    @SerializedName("f1") val f1: Double? = null,
    @SerializedName("roc_auc") val rocAuc: Double? = null,
    @SerializedName("pr_auc") val prAuc: Double? = null,
    @SerializedName("brier_score") val brierScore: Double? = null
)

data class ModelPerformanceDto(
    @SerializedName("model_version") val modelVersion: String? = null,
    @SerializedName("training_date_utc") val trainingDateUtc: String? = null,
    @SerializedName("date_ranges") val dateRanges: DateRangesDto? = null,
    @SerializedName("features") val features: List<String>? = null,
    @SerializedName("lstm") val lstm: LstmInfoDto? = null,
    @SerializedName("model_comparison") val modelComparison: Map<String, ModelEvaluationDto>? = null,
    @SerializedName("hmm") val hmm: HmmSummaryDto? = null,
    @SerializedName("backtest") val backtest: BacktestDto? = null,
    @SerializedName("warnings") val warnings: List<String>? = null
)

data class DateRangesDto(
    @SerializedName("train_start") val trainStart: String? = null,
    @SerializedName("train_end") val trainEnd: String? = null,
    @SerializedName("validation_start") val validationStart: String? = null,
    @SerializedName("validation_end") val validationEnd: String? = null,
    @SerializedName("test_start") val testStart: String? = null,
    @SerializedName("test_end") val testEnd: String? = null
)

data class LstmInfoDto(
    @SerializedName("architecture") val architecture: String? = null,
    @SerializedName("sequence_length") val sequenceLength: Int? = null,
    @SerializedName("units") val units: Int? = null,
    @SerializedName("decision_threshold") val decisionThreshold: Double? = null
)

data class HmmSummaryDto(
    @SerializedName("components") val components: Int? = null,
    @SerializedName("state_characteristics") val stateCharacteristics: Map<String, HmmStateDto>? = null
)

data class HmmStateDto(
    @SerializedName("observations") val observations: Int? = null,
    @SerializedName("mean_daily_nifty_log_return") val meanDailyReturn: Double? = null,
    @SerializedName("mean_7d_annualized_nifty_volatility") val meanVolatility7d: Double? = null,
    @SerializedName("mean_nifty_drawdown") val meanDrawdown: Double? = null,
    @SerializedName("mean_india_vix") val meanIndiaVix: Double? = null
)

data class BacktestDto(
    @SerializedName("transaction_cost_bps_one_way") val transactionCostBps: Int? = null,
    @SerializedName("strategy") val strategy: BacktestMetricsDto? = null,
    @SerializedName("fixed_60_20_20_benchmark") val benchmark: BacktestMetricsDto? = null
)

data class BacktestMetricsDto(
    @SerializedName("cumulative_return") val cumulativeReturn: Double? = null,
    @SerializedName("max_drawdown") val maxDrawdown: Double? = null,
    @SerializedName("sharpe_ratio") val sharpeRatio: Double? = null,
    @SerializedName("annualized_volatility") val annualizedVolatility: Double? = null
)

data class DataStatusDto(
    @SerializedName("mode") val mode: String? = null,
    @SerializedName("provider") val provider: String? = null,
    @SerializedName("state") val state: String? = null,
    @SerializedName("updated_at_utc") val updatedAtUtc: String? = null,
    @SerializedName("provider_as_of") val providerAsOf: String? = null,
    @SerializedName("model_as_of") val modelAsOf: String? = null,
    @SerializedName("live_assets") val liveAssets: List<String>? = null,
    @SerializedName("local_only_assets") val localOnlyAssets: List<String>? = null,
    @SerializedName("local_only_as_of") val localOnlyAsOf: Map<String, String?>? = null,
    @SerializedName("refresh_interval_seconds") val refreshIntervalSeconds: Int? = null,
    @SerializedName("persistence") val persistence: String? = null
)