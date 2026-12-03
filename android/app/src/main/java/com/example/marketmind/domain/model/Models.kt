package com.example.marketmind.domain.model

import com.example.marketmind.ui.views.PerformancePoint
import com.example.marketmind.ui.views.RegimeSegment
import com.example.marketmind.ui.views.RiskPoint

data class RiskData(
    val probability: Float, // 0 to 100
    val category: String,   // Low, Moderate, High, Critical
    val explanation: String?,
    val asOfTimestamp: String,
    val threshold: Float = 50f,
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
    val probabilities: Map<String, Float> = emptyMap()
)

data class MarketAsset(
    val id: String,
    val name: String,
    val symbol: String,
    val price: Double,
    val changePercent: Double,
    val trend: String,        // "up", "down", "neutral"
    val category: String = "Indices"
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
    val asOfTimestamp: String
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
    val asOfTimestamp: String? = null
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

data class ModelPerformanceData(
    val modelVersion: String,
    val architecture: String,
    val sequenceLength: Int,
    val decisionThresholdPct: Double,
    val featureCount: Int,
    val trainRange: String,
    val validationRange: String,
    val testRange: String,
    val modelComparisons: List<ModelComparisonEntry>,
    val strategyBacktest: BacktestStrategySummary?,
    val benchmarkBacktest: BacktestStrategySummary?,
    val hmmStates: List<HmmStateSummary>,
    val warnings: List<String> = emptyList()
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
    val modelAsOf: String,
    val providerAsOf: String?,
    val persistence: String,
    val refreshIntervalSeconds: Int,
    val sources: List<TelemetrySourceItem>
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