package com.example.marketmind.domain.model

import com.example.marketmind.ui.views.PerformancePoint
import com.example.marketmind.ui.views.RegimeSegment
import com.example.marketmind.ui.views.RiskPoint

data class DataFreshnessInfo(
    val mode: String = "unknown",
    val state: String = "unknown",
    val freshnessStatus: String = "unknown",
    val isStale: Boolean = false,
    val ageDays: Int? = null,
    val failureReason: String? = null
)

data class RiskData(
    val probability: Float, // 0 to 100 (uncalibrated score)
    val category: String,   // Normal, Watch, Action
    val explanation: String?,
    val asOfTimestamp: String,
    val threshold: Float = 50f,
    val actionThreshold: Float? = null,
    val actionConfirmed: Boolean = false,
    val sequenceLength: Int = 20,
    val actionPersistenceSessions: Int = 2,
    val modelVersion: String? = null,
    val dataFreshness: DataFreshnessInfo? = null,
    val calibrationStatus: String? = null,
    val evaluationStatus: String? = null,
    val history: List<RiskPoint> = emptyList(),
    val aiExplanation: String? = null,
    val aiExplanationStatus: String? = null,
    val aiExplanationError: String? = null
)

data class RegimeData(
    val regime: String,      // Calm, Volatile, Bearish
    val confidence: Float?,  // 0 to 100 or null
    val description: String?,
    val asOfTimestamp: String,
    val probabilities: Map<String, Float> = emptyMap(),
    val transitionProbabilities: Map<String, Map<String, Double>> = emptyMap(),
    val modelVersion: String? = null,
    val dataFreshness: DataFreshnessInfo? = null
)

data class MarketAsset(
    val id: String,
    val name: String,
    val symbol: String,
    val price: Double,
    val changePercent: Double,
    val trend: String,        // "up", "down", "neutral"
    val category: String = "Indices",
    val asOfDate: String? = null,
    val isStale: Boolean = false
)

data class PortfolioAllocation(
    val assetId: String,
    val assetName: String,
    val currentPercentage: Float,
    val suggestedPercentage: Float,
    val differencePercentage: Float,
    val colorHex: String
)

data class PortfolioRecommendation(
    val currentAllocations: List<PortfolioAllocation>,
    val explanation: String?,
    val riskExposure: String?,
    val asOfTimestamp: String,
    val modelVersion: String? = null,
    val dataFreshness: DataFreshnessInfo? = null,
    val currentAllocationSource: String? = null
)

data class RiskMetric(
    val name: String,
    val value: String,
    val unit: String,
    val description: String?
)

data class AnalyticsData(
    val performancePoints: List<PerformancePoint> = emptyList(),
    val riskMetrics: List<RiskMetric> = emptyList(),
    val regimeSegments: List<RegimeSegment> = emptyList(),
    val insights: String? = null,
    val asOfTimestamp: String? = null,
    val benchmarkName: String = "Fixed 60/20/20",
    val evaluationStatus: String? = null,
    val modelVersion: String? = null
)

data class ModelComparisonEntry(
    val modelName: String,
    val accuracy: Double,
    val precision: Double,
    val recall: Double,
    val f1: Double,
    val rocAuc: Double,
    val brierScore: Double
)

data class BacktestStrategySummary(
    val strategyName: String,
    val cumulativeReturnPct: Double,
    val maxDrawdownPct: Double,
    val sharpeRatio: Double,
    val volatilityPct: Double
)

data class HmmStateSummary(
    val regime: String,
    val observations: Int,
    val annualizedVolPct: Double,
    val meanIndiaVix: Double,
    val meanDrawdownPct: Double
)

data class CalibrationBin(
    val meanPredictedScore: Float,
    val observedEventRate: Float
)

data class ModelPerformanceData(
    val modelVersion: String,
    val architecture: String,
    val sequenceLength: Int,
    val decisionThresholdPct: Double,
    val actionThresholdPct: Double = decisionThresholdPct,
    val actionPersistenceSessions: Int = 2,
    val featureCount: Int,
    val trainRange: String,
    val validationRange: String,
    val testRange: String,
    val modelComparisons: List<ModelComparisonEntry>,
    val strategyBacktest: BacktestStrategySummary?,
    val benchmarkBacktest: BacktestStrategySummary?,
    val hmmStates: List<HmmStateSummary>,
    val warnings: List<String> = emptyList(),
    val calibrationBins: List<CalibrationBin> = emptyList(),
    val calibrationBrierScore: Double? = null,
    val isCalibrated: Boolean = false,
    val isIndependentOutOfSample: Boolean = false,
    val evaluationCaveat: String? = null,
    val prospectiveStatus: String? = null,
    val prospectiveMaturedCount: Int = 0,
    val prospectiveNote: String? = null
)

enum class MarketMood {
    CALM,
    VOLATILE,
    BEARISH
}

enum class AlertSeverity {
    CRITICAL,
    ELEVATED,
    ADVISORY,
    RESOLVED
}

data class TelemetrySourceItem(
    val id: String,
    val label: String,
    val sourceType: String, // "Live Yahoo", "1D Lag", "Local CSV"
    val asOfDate: String,
    val isHealthy: Boolean
)

data class DataStatusInfo(
    val mode: String,
    val provider: String,
    val state: String,
    val freshnessStatus: String = "unknown",
    val isStale: Boolean = false,
    val ageDays: Int? = null,
    val failureReason: String? = null,
    val modelAsOf: String,
    val providerAsOf: String?,
    val persistence: String,
    val refreshIntervalSeconds: Int,
    val sources: List<TelemetrySourceItem>,
    val modelVersion: String? = null
)

data class RiskDriverMetric(
    val id: String,
    val title: String,
    val formattedValue: String,
    val normalizedStress: Float, // 0..1
    val statusLabel: String,     // "Calm", "Watch", "Elevated"
    val oneLineTakeaway: String,
    val detailedWhy: String,
    val confidencePct: Int
)

data class MarketAlert(
    val id: String,
    val title: String,
    val summary: String,
    val detailedWhy: String,
    val severity: AlertSeverity,
    val category: String,
    val timestamp: String,
    val confidencePct: Int,
    val actionTarget: String, // "portfolio", "analytics", "modellab"
    val actionLabel: String,
    val isRead: Boolean = false
)

data class HistoricalCrisisReplay(
    val id: String,
    val label: String,
    val year: String,
    val narrative: String,
    val staticDrawdownPct: Float,
    val hedgedDrawdownPct: Float,
    val policyTriggerDay: Int,
    val staticCurve: List<Float>,
    val hedgedCurve: List<Float>
)
