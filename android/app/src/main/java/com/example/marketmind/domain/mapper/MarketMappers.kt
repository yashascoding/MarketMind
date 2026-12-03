package com.example.marketmind.domain.mapper

import com.example.marketmind.data.dto.*
import com.example.marketmind.domain.model.*
import com.example.marketmind.ui.views.PerformancePoint
import com.example.marketmind.ui.views.RegimeSegment
import com.example.marketmind.ui.views.RiskPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MarketMappers {

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun mapRisk(dto: RiskDto?): RiskData? {
        if (dto == null || dto.riskProbability == null) return null
        val prob = dto.riskProbability.coerceIn(0f, 100f)
        val level = dto.riskTier ?: dto.riskLevel ?: when {
            prob < 25f -> "Low"
            prob < 50f -> "Moderate"
            prob < 75f -> "High"
            else -> "Critical"
        }
        val history = dto.history?.mapNotNull { item ->
            if (item.timestamp != null && item.probability != null) {
                RiskPoint(item.timestamp, item.probability)
            } else null
        } ?: emptyList()

        return RiskData(
            probability = prob,
            category = level,
            explanation = dto.explanation,
            asOfTimestamp = dto.timestamp ?: timeFormat.format(Date()),
            threshold = dto.riskThreshold?.coerceIn(0f, 100f) ?: 50f,
            history = history,
            aiExplanation = dto.aiExplanation,
            aiExplanationStatus = dto.aiExplanationStatus,
            aiExplanationError = dto.aiExplanationError
        )
    }

    fun mapRegime(dto: RegimeDto?): RegimeData? {
        if (dto == null || dto.regime == null) return null
        val rawProbs = dto.probabilities.orEmpty()
        val scale = if (rawProbs.values.maxOrNull()?.let { it <= 1.01f } == true) 100f else 1f
        val normalizedProbs = rawProbs.mapValues { (_, value) ->
            (value * scale).coerceIn(0f, 100f)
        }
        return RegimeData(
            regime = dto.regime,
            confidence = dto.confidence,
            description = dto.description,
            asOfTimestamp = dto.timestamp ?: timeFormat.format(Date()),
            probabilities = normalizedProbs
        )
    }

    fun mapMarketOverview(dto: MarketOverviewDto?): List<MarketAsset> {
        if (dto?.assets == null) return emptyList()
        return dto.assets.mapNotNull { item ->
            if (item.id != null && item.name != null && item.price != null) {
                MarketAsset(
                    id = item.id,
                    name = item.name,
                    symbol = item.symbol ?: item.id.uppercase(),
                    price = item.price,
                    changePercent = item.changePct ?: 0.0,
                    trend = item.trend ?: if ((item.changePct ?: 0.0) >= 0) "up" else "down",
                    category = item.category ?: "Indices"
                )
            } else null
        }
    }

    fun mapPortfolioRecommendation(dto: PortfolioRecommendationDto?): PortfolioRecommendation? {
        if (dto?.allocations == null) return null
        val list = dto.allocations.mapNotNull { item ->
            if (item.assetName != null && item.currentPct != null && item.suggestedPct != null) {
                val diff = item.differencePct ?: (item.suggestedPct - item.currentPct)
                PortfolioAllocation(
                    assetId = item.assetId ?: item.assetName,
                    assetName = item.assetName,
                    currentPercentage = item.currentPct,
                    suggestedPercentage = item.suggestedPct,
                    differencePercentage = diff,
                    colorHex = item.color ?: "#3B82F6"
                )
            } else null
        }
        return PortfolioRecommendation(
            currentAllocations = list,
            explanation = listOfNotNull(
                dto.explanation,
                dto.currentAllocationSource
                    ?.takeIf { it.contains("benchmark assumption", ignoreCase = true) }
                    ?.let { "Current weights use a 60/20/20 benchmark assumption, not your actual holdings." }
            ).joinToString(" ").takeIf { it.isNotBlank() },
            riskExposure = dto.riskExposure,
            asOfTimestamp = dto.timestamp ?: timeFormat.format(Date())
        )
    }

    fun mapAnalytics(dto: AnalyticsDto?): AnalyticsData {
        if (dto == null) return AnalyticsData()

        val perfPoints = dto.performance?.mapNotNull { item ->
            if (item.timestamp != null && item.portfolioReturn != null && item.benchmarkReturn != null) {
                PerformancePoint(item.timestamp, item.portfolioReturn, item.benchmarkReturn)
            } else null
        } ?: emptyList()

        val metrics = mutableListOf<RiskMetric>()
        dto.sharpeRatio?.let {
            metrics.add(RiskMetric("Sharpe Ratio", String.format(Locale.US, "%.2f", it), "", "Risk-adjusted return measure"))
        }
        dto.maxDrawdown?.let {
            metrics.add(RiskMetric("Max Drawdown", String.format(Locale.US, "%.1f%%", it), "%", "Maximum peak-to-trough decline"))
        }
        dto.volatility?.let {
            metrics.add(RiskMetric("Annualized Volatility", String.format(Locale.US, "%.1f%%", it), "%", "Annualized standard deviation of returns"))
        }
        dto.modelPerformance?.forEach { (modelName, evaluation) ->
            evaluation.test?.let { test ->
                listOf(
                    "Accuracy" to test.accuracy,
                    "Precision" to test.precision,
                    "Recall" to test.recall,
                    "F1-score" to test.f1,
                    "ROC-AUC" to test.rocAuc,
                    "PR-AUC" to test.prAuc,
                    "Brier score" to test.brierScore
                ).forEach { (metricName, value) ->
                    value?.let {
                        metrics.add(
                            RiskMetric(
                                "$modelName test $metricName",
                                String.format(Locale.US, "%.3f", it),
                                "",
                                "Chronological unseen test-period model comparison"
                            )
                        )
                    }
                }
            }
        }

        val regimeColors = mapOf(
            "calm" to 0xFF10B981.toInt(),
            "volatile" to 0xFFF59E0B.toInt(),
            "bearish" to 0xFFEF4444.toInt()
        )
        val regimeSegments = dto.regimeSegments.orEmpty().mapNotNull { item ->
            val name = item.regime ?: return@mapNotNull null
            val percentage = item.percentage ?: return@mapNotNull null
            val color = regimeColors[name.lowercase(Locale.ROOT)] ?: return@mapNotNull null
            RegimeSegment(name, percentage, color)
        }

        return AnalyticsData(
            performancePoints = perfPoints,
            riskMetrics = metrics,
            regimeSegments = regimeSegments,
            insights = dto.insights,
            asOfTimestamp = dto.timestamp ?: timeFormat.format(Date())
        )
    }

    fun mapModelPerformance(dto: ModelPerformanceDto?): ModelPerformanceData? {
        if (dto == null) return null
        val comparisons = dto.modelComparison.orEmpty().mapNotNull { (name, eval) ->
            val test = eval.test ?: return@mapNotNull null
            ModelComparisonEntry(
                modelName = name,
                accuracy = test.accuracy ?: 0.0,
                precision = test.precision ?: 0.0,
                recall = test.recall ?: 0.0,
                f1 = test.f1 ?: 0.0,
                rocAuc = test.rocAuc ?: 0.0,
                brierScore = test.brierScore ?: 0.0
            )
        }
        val hmmStates = dto.hmm?.stateCharacteristics.orEmpty().mapNotNull { (stateName, stats) ->
            if (stats.observations == null) return@mapNotNull null
            HmmStateSummary(
                regime = stateName,
                observations = stats.observations,
                annualizedVolPct = (stats.meanVolatility7d ?: 0.0) * 100.0,
                meanIndiaVix = stats.meanIndiaVix ?: 0.0,
                meanDrawdownPct = (stats.meanDrawdown ?: 0.0) * 100.0
            )
        }
        fun BacktestMetricsDto.toSummary(label: String) = BacktestStrategySummary(
            strategyName = label,
            cumulativeReturnPct = (cumulativeReturn ?: 0.0) * 100.0,
            maxDrawdownPct = (maxDrawdown ?: 0.0) * 100.0,
            sharpeRatio = sharpeRatio ?: 0.0,
            volatilityPct = (annualizedVolatility ?: 0.0) * 100.0
        )
        val ranges = dto.dateRanges
        return ModelPerformanceData(
            modelVersion = dto.modelVersion ?: "1.1.0",
            architecture = dto.lstm?.architecture ?: "LSTM -> Dropout -> Dense(16) -> Sigmoid",
            sequenceLength = dto.lstm?.sequenceLength ?: 60,
            decisionThresholdPct = (dto.lstm?.decisionThreshold ?: 0.4348) * 100.0,
            featureCount = dto.features?.size ?: 0,
            trainRange = "${ranges?.trainStart ?: "2007-12-11"} to ${ranges?.trainEnd ?: "2021-02-10"}",
            validationRange = "${ranges?.validationStart ?: "2021-02-25"} to ${ranges?.validationEnd ?: "2023-12-18"}",
            testRange = "${ranges?.testStart ?: "2024-01-03"} to ${ranges?.testEnd ?: "2026-11-12"}",
            modelComparisons = comparisons,
            strategyBacktest = dto.backtest?.strategy?.toSummary("MarketMind Policy"),
            benchmarkBacktest = dto.backtest?.benchmark?.toSummary("Fixed 60/20/20"),
            hmmStates = hmmStates,
            warnings = dto.warnings.orEmpty()
        )
    }

    fun mapDataStatus(dto: DataStatusDto?): DataStatusInfo? {
        if (dto == null) return null
        val liveSet = dto.liveAssets.orEmpty().ifEmpty {
            listOf(
                "brent", "dxy", "gilt_etf", "gold", "goldbees", "india_vix",
                "nifty", "niftybees", "sp500", "tlt", "us_10y", "us_vix", "usdinr"
            )
        }
        val localOnlyMap = dto.localOnlyAsOf.orEmpty()
        val localSet = dto.localOnlyAssets.orEmpty().ifEmpty {
            listOf("gilt_fund", "nse_gsec_10y")
        }
        val laggedForeign = setOf("brent", "dxy", "gold", "sp500", "tlt", "us_10y", "us_vix", "usdinr")
        val labelMap = mapOf(
            "brent" to "Brent Crude",
            "dxy" to "US Dollar Index",
            "gilt_etf" to "LTGILTBEES ETF",
            "gold" to "Gold Futures",
            "goldbees" to "GoldBeES ETF",
            "india_vix" to "India VIX",
            "nifty" to "NIFTY 50",
            "niftybees" to "NIFTY BeES",
            "sp500" to "S&P 500",
            "tlt" to "US 20Y Treasury (TLT)",
            "us_10y" to "US 10Y Yield",
            "us_vix" to "US VIX",
            "usdinr" to "USD / INR",
            "gilt_fund" to "Gilt Fund NAV",
            "nse_gsec_10y" to "NSE 10Y G-Sec"
        )
        val modelAsOf = dto.modelAsOf ?: dto.providerAsOf ?: "Recent"
        val items = buildList {
            liveSet.forEach { asset ->
                add(
                    TelemetrySourceItem(
                        id = asset,
                        label = labelMap[asset] ?: asset.uppercase(Locale.US),
                        sourceType = if (asset in laggedForeign) "Live (1D Lag)" else "Live Yahoo",
                        asOfDate = dto.providerAsOf ?: modelAsOf,
                        isHealthy = dto.state.equals("ready", ignoreCase = true) || dto.mode == "local"
                    )
                )
            }
            localSet.forEach { asset ->
                add(
                    TelemetrySourceItem(
                        id = asset,
                        label = labelMap[asset] ?: asset.uppercase(Locale.US),
                        sourceType = "Local CSV",
                        asOfDate = localOnlyMap[asset] ?: modelAsOf,
                        isHealthy = true
                    )
                )
            }
        }
        return DataStatusInfo(
            mode = dto.mode ?: "live",
            provider = dto.provider ?: "Yahoo Finance daily bars",
            state = dto.state ?: "ready",
            modelAsOf = modelAsOf,
            providerAsOf = dto.providerAsOf,
            persistence = dto.persistence ?: "in-memory only",
            refreshIntervalSeconds = dto.refreshIntervalSeconds ?: 900,
            sources = items
        )
    }
}