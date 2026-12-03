package com.example.marketmind

import com.example.marketmind.data.dto.*
import com.example.marketmind.data.repository.MockDataProvider
import com.example.marketmind.domain.mapper.MarketMappers
import org.junit.Assert.*
import org.junit.Test

class MarketMappersTest {

    @Test
    fun testRiskMapping_validDto_returnsMappedRiskData() {
        val dto = RiskDto(
            riskProbability = 45.5f,
            riskThreshold = 42f,
            riskLevel = "Moderate",
            explanation = "Sample risk prediction",
            timestamp = "14:30:00",
            history = listOf(RiskHistoryItemDto(1700000000L, 40f))
        )

        val result = MarketMappers.mapRisk(dto)

        assertNotNull(result)
        assertEquals(45.5f, result!!.probability, 0.01f)
        assertEquals("Moderate", result.category)
        assertEquals("Sample risk prediction", result.explanation)
        assertEquals(42f, result.threshold, 0.01f)
        assertEquals(1, result.history.size)
    }

    @Test
    fun testRiskMapping_nullDto_returnsNull() {
        val result = MarketMappers.mapRisk(null)
        assertNull(result)
    }

    @Test
    fun riskMapping_preservesGeminiExplanationStatus() {
        val result = MarketMappers.mapRisk(
            RiskDto(
                riskProbability = 42f,
                aiExplanation = "Risk remains within the watch range.",
                aiExplanationStatus = "ready"
            )
        )

        assertNotNull(result)
        assertEquals("Risk remains within the watch range.", result!!.aiExplanation)
        assertEquals("ready", result.aiExplanationStatus)
    }

    @Test
    fun testRiskMapping_prefersTwoLevelTierWhenAvailable() {
        val result = MarketMappers.mapRisk(
            RiskDto(
                riskProbability = 65f,
                riskLevel = "Elevated",
                riskTier = "Action"
            )
        )

        assertNotNull(result)
        assertEquals("Action", result!!.category)
    }

    @Test
    fun analyticsMapping_withoutInsight_doesNotInventOne() {
        val result = MarketMappers.mapAnalytics(AnalyticsDto())

        assertNull(result.insights)
        assertTrue(result.regimeSegments.isEmpty())
        assertTrue(result.riskMetrics.isEmpty())
    }

    @Test
    fun analyticsMapping_usesBackendRegimesAndTestMetrics() {
        val result = MarketMappers.mapAnalytics(
            AnalyticsDto(
                regimeSegments = listOf(RegimeSegmentDto("Bearish", 20f)),
                modelPerformance = mapOf(
                    "LSTM" to ModelEvaluationDto(
                        test = ModelMetricsDto(accuracy = 0.71, brierScore = 0.14)
                    )
                )
            )
        )

        assertEquals(1, result.regimeSegments.size)
        assertEquals("Bearish", result.regimeSegments.single().regimeName)
        assertEquals(2, result.riskMetrics.size)
        assertEquals("LSTM test Accuracy", result.riskMetrics.first().name)
        assertEquals("0.140", result.riskMetrics.last().value)
    }

    @Test
    fun testMockDataProvider_returnsValidData() {
        val risk = MockDataProvider.getMockRiskData()
        assertNotNull(risk)
        assertTrue(risk.probability > 0f)
        assertTrue(risk.history.isNotEmpty())

        val regime = MockDataProvider.getMockRegimeData()
        assertNotNull(regime)
        assertEquals("Volatile", regime.regime)

        val assets = MockDataProvider.getMockMarketOverview()
        assertTrue(assets.isNotEmpty())

        val portfolio = MockDataProvider.getMockPortfolioRecommendation()
        assertNotNull(portfolio)
        assertTrue(portfolio.currentAllocations.isNotEmpty())

        val analytics = MockDataProvider.getMockAnalytics("1M")
        assertNotNull(analytics)
        assertTrue(analytics.performancePoints.isNotEmpty())
        assertTrue(analytics.regimeSegments.isNotEmpty())
    }

    @Test
    fun regimeMapping_normalizesUnitFractionProbabilities() {
        val dto = RegimeDto(
            regime = "Volatile",
            confidence = 82.0f,
            probabilities = mapOf("Calm" to 0.12f, "Volatile" to 0.82f, "Bearish" to 0.06f)
        )
        val mapped = MarketMappers.mapRegime(dto)
        assertNotNull(mapped)
        assertEquals(82.0f, mapped!!.probabilities["Volatile"]!!, 0.01f)
        assertEquals(12.0f, mapped.probabilities["Calm"]!!, 0.01f)
    }

    @Test
    fun modelPerformanceMapping_mapsComparisonsAndBacktest() {
        val dto = ModelPerformanceDto(
            modelVersion = "1.2.0",
            lstm = LstmInfoDto(sequenceLength = 60, decisionThreshold = 0.4348),
            modelComparison = mapOf(
                "LSTM" to ModelEvaluationDto(ModelMetricsDto(accuracy = 0.762, rocAuc = 0.658))
            ),
            backtest = BacktestDto(
                strategy = BacktestMetricsDto(cumulativeReturn = 0.3232, maxDrawdown = -0.0884, sharpeRatio = 1.224),
                benchmark = BacktestMetricsDto(cumulativeReturn = 0.3389, maxDrawdown = -0.1178, sharpeRatio = 1.076)
            )
        )
        val mapped = MarketMappers.mapModelPerformance(dto)
        assertNotNull(mapped)
        assertEquals("1.2.0", mapped!!.modelVersion)
        assertEquals(60, mapped.sequenceLength)
        assertEquals(43.48, mapped.decisionThresholdPct, 0.01)
        assertEquals(1, mapped.modelComparisons.size)
        assertEquals(32.32, mapped.strategyBacktest!!.cumulativeReturnPct, 0.01)
    }

    @Test
    fun simulateCustomPortfolio_sumsToHundredAndReflectsRegime() {
        val sim = MockDataProvider.simulateCustomPortfolio(70.0, 20.0, 10.0, regime = "Bearish")
        val targetSum = sim.currentAllocations.sumOf { it.suggestedPercentage.toDouble() }
        assertEquals(100.0, targetSum, 0.01)
        assertEquals(25.0f, sim.currentAllocations.first { it.assetId == "nifty50" }.suggestedPercentage, 0.01f)
        assertEquals(-45.0f, sim.currentAllocations.first { it.assetId == "nifty50" }.differencePercentage, 0.01f)
    }
}