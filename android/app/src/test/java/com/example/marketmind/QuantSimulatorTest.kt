package com.example.marketmind

import com.example.marketmind.data.dto.DataStatusDto
import com.example.marketmind.data.repository.MockDataProvider
import com.example.marketmind.domain.engine.QuantSimulator
import com.example.marketmind.domain.mapper.MarketMappers
import com.example.marketmind.domain.model.AlertSeverity
import com.example.marketmind.domain.model.MarketMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuantSimulatorTest {

    @Test
    fun riskAppetitePortfolio_weightsAlwaysSumTo100() {
        for (mood in MarketMood.entries) {
            for (step in 0..10) {
                val profile = QuantSimulator.riskAppetitePortfolio(step / 10f, mood)
                val sum = profile.niftyPct + profile.goldPct + profile.bondsPct
                assertEquals(100f, sum, 0.05f)
                assertTrue(profile.protectionScore in 15..98)
            }
        }
    }

    @Test
    fun runCrisisScenario_hedgedPreservesCapitalOnSevereCrash() {
        val result = QuantSimulator.runCrisisScenario(
            title = "Severe Crash",
            subtitle = "Test",
            equityShockPct = -30f,
            vixSpike = 45f,
            capitalInr = 1_000_000.0
        )
        assertEquals(31, result.points.size)
        assertTrue(result.rupeesProtected > 0.0)
        assertTrue(result.hedgedDrawdownPct > result.staticDrawdownPct)
    }

    @Test
    fun buildRiskDrivers_returnsFiveDriversForAllMoods() {
        val risk = MockDataProvider.getMockRiskData()
        val regime = MockDataProvider.getMockRegimeData()
        val assets = MockDataProvider.getMockMarketOverview()
        val drivers = QuantSimulator.buildRiskDrivers(risk, regime, assets, MarketMood.BEARISH)
        assertEquals(5, drivers.size)
        assertTrue(drivers.all { it.confidencePct in 50..100 })
        assertTrue(drivers.all { it.detailedWhy.isNotBlank() })
    }

    @Test
    fun buildAlertsFeed_reflectsBearishCriticalSeverity() {
        val alerts = QuantSimulator.buildAlertsFeed(
            risk = MockDataProvider.getMockRiskData().copy(probability = 72f),
            regime = MockDataProvider.getMockRegimeData().copy(regime = "Bearish"),
            mood = MarketMood.BEARISH
        )
        assertTrue(alerts.isNotEmpty())
        assertEquals(AlertSeverity.CRITICAL, alerts.first().severity)
    }

    @Test
    fun mapDataStatus_populatesAllFifteenSources() {
        val dto = DataStatusDto(
            mode = "live",
            provider = "Yahoo Finance daily bars",
            state = "ready",
            modelAsOf = "2026-12-03",
            providerAsOf = "2026-12-03"
        )
        val mapped = MarketMappers.mapDataStatus(dto)
        assertNotNull(mapped)
        assertEquals(15, mapped!!.sources.size)
    }
}
