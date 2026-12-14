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
            timestamp = "2026-12-03",
            history = listOf(RiskHistoryItemDto(1700000000L, 40f)),
            modelVersion = "1.2.0",
            dataFreshness = DataFreshnessDto(mode = "live", state = "ready", isStale = false, ageDays = 1)
        )

        val result = MarketMappers.mapRisk(dto)

        assertNotNull(result)
        assertEquals(45.5f, result!!.probability, 0.01f)
        assertEquals("Moderate", result.category)
        assertEquals("Sample risk prediction", result.explanation)
        assertEquals(42f, result.threshold, 0.01f)
        assertEquals(1, result.history.size)
        assertEquals("1.2.0", result.modelVersion)
        assertFalse(result.dataFreshness!!.isStale)
    }

    @Test
    fun testRiskMapping_nullTimestampDoesNotFabricateCurrentClockTime() {
        val result = MarketMappers.mapRisk(
            RiskDto(riskProbability = 22f, dataAsOf = "2026-11-27")
        )
        assertEquals("2026-11-27", result!!.asOfTimestamp)

        val unavailable = MarketMappers.mapRisk(RiskDto(riskProbability = 22f))
        assertEquals("Unavailable", unavailable!!.asOfTimestamp)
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
    fun modelPerformanceMapping_mapsComparisonsCalibrationAndProspectiveStatus() {
        val dto = ModelPerformanceDto(
            modelVersion = "1.2.0",
            lstm = LstmInfoDto(
                sequenceLength = 20,
                decisionThreshold = 0.1902,
                watchThreshold = 0.1902,
                actionThreshold = 0.2268,
                actionPersistenceSessions = 2
            ),
            calibration = CalibrationSummaryDto(
                isCalibrated = false,
                brierScore = 0.083,
                bins = listOf(CalibrationBinDto(0.15f, 0.04f))
            ),
            evaluationProvenance = EvaluationProvenanceDto(
                isIndependentOutOfSample = false,
                reason = "Post-hoc threshold selection."
            ),
            prospectiveEvaluation = ProspectiveEvaluationDto(
                status = "not_yet_collected",
                maturedObservations = 0
            ),
            modelComparison = mapOf(
                "LSTM" to ModelEvaluationDto(ModelMetricsDto(accuracy = 0.637, rocAuc = 0.704))
            ),
            backtest = BacktestDto(
                strategy = BacktestMetricsDto(cumulativeReturn = 0.6281, maxDrawdown = -0.0982, sharpeRatio = 1.187),
                benchmark = BacktestMetricsDto(cumulativeReturn = 0.7484, maxDrawdown = -0.1178, sharpeRatio = 1.169)
            )
        )
        val mapped = MarketMappers.mapModelPerformance(dto)
        assertNotNull(mapped)
        assertEquals("1.2.0", mapped!!.modelVersion)
        assertEquals(20, mapped.sequenceLength)
        assertEquals(19.02, mapped.decisionThresholdPct, 0.01)
        assertEquals(22.68, mapped.actionThresholdPct, 0.01)
        assertEquals(1, mapped.calibrationBins.size)
        assertFalse(mapped.isCalibrated)
        assertFalse(mapped.isIndependentOutOfSample)
        assertEquals("not_yet_collected", mapped.prospectiveStatus)
        assertEquals(1, mapped.modelComparisons.size)
        assertEquals(62.81, mapped.strategyBacktest!!.cumulativeReturnPct, 0.01)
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
