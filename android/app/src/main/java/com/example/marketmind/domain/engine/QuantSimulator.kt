package com.example.marketmind.domain.engine

import com.example.marketmind.domain.model.AlertSeverity
import com.example.marketmind.domain.model.HistoricalCrisisReplay
import com.example.marketmind.domain.model.MarketAlert
import com.example.marketmind.domain.model.MarketAsset
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.domain.model.PortfolioAllocation
import com.example.marketmind.domain.model.RegimeData
import com.example.marketmind.domain.model.RiskData
import com.example.marketmind.domain.model.RiskDriverMetric
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

data class CrisisPoint(
    val dayIndex: Int,
    val staticBenchmarkValue: Float,
    val hedgedPortfolioValue: Float
)

data class CrisisSimulationResult(
    val title: String,
    val subtitle: String,
    val capitalInr: Double,
    val finalStaticInr: Double,
    val finalHedgedInr: Double,
    val rupeesProtected: Double,
    val staticDrawdownPct: Double,
    val hedgedDrawdownPct: Double,
    val targetAllocationLabel: String,
    val points: List<CrisisPoint>
)

data class TradeOrderItem(
    val assetName: String,
    val action: String, // BUY, SELL, HOLD
    val rupeeAmount: Double,
    val differencePct: Float,
    val targetPct: Float
)

data class TradeTicketResult(
    val capitalInr: Double,
    val oneWayTurnoverPct: Double,
    val estimatedFeeInr: Double,
    val orders: List<TradeOrderItem>,
    val shareSummary: String
)

data class MacroRadarProfile(
    val label: String,
    val axes: List<Pair<String, Float>> // axis label to 0..100 stress level
)

/**
 * Pure Kotlin quantitative engine powering interactive crash simulations,
 * rupee trade tickets, cross-asset correlations, and macro stress radars.
 */
object QuantSimulator {

    val heatmapAssets = listOf("NIFTY", "SP500", "VIX", "GOLD", "BRENT", "IN10Y")

    // Stylized historical empirical correlation matrix across key MarketMind inputs
    private val correlationValues: Array<FloatArray> = arrayOf(
        floatArrayOf(1.00f,  0.54f, -0.68f, -0.14f,  0.18f,  0.19f), // NIFTY
        floatArrayOf(0.54f,  1.00f, -0.52f, -0.08f,  0.22f,  0.12f), // SP500
        floatArrayOf(-0.68f, -0.52f, 1.00f,  0.26f, -0.15f, -0.24f), // VIX
        floatArrayOf(-0.14f, -0.08f, 0.26f,  1.00f,  0.29f,  0.17f), // GOLD
        floatArrayOf(0.18f,  0.22f, -0.15f,  0.29f,  1.00f, -0.09f), // BRENT
        floatArrayOf(0.19f,  0.12f, -0.24f,  0.17f, -0.09f,  1.00f)  // IN10Y
    )

    fun correlationMatrix(): Array<FloatArray> = correlationValues

    fun describeCorrelation(assetA: String, assetB: String, corr: Float): String {
        if (assetA == assetB) return "$assetA self-correlation is always +1.00."
        return when {
            corr <= -0.45f ->
                "$assetA & $assetB move strongly inversely (${String.format(Locale.US, "%+.2f", corr)}), providing crisis-regime diversification."
            corr >= 0.45f ->
                "$assetA & $assetB move together strongly (${String.format(Locale.US, "%+.2f", corr)}), amplifying shared macro drawdowns."
            else ->
                "$assetA & $assetB exhibit low co-movement (${String.format(Locale.US, "%+.2f", corr)}), helping dampen portfolio variance."
        }
    }

    fun getMacroRadarProfile(regime: String): MacroRadarProfile {
        return when (regime.lowercase(Locale.ROOT)) {
            "calm" -> MacroRadarProfile(
                label = "Calm Regime",
                axes = listOf(
                    "Equity Risk" to 24f,
                    "India VIX" to 22f,
                    "FX Stress" to 26f,
                    "Oil Shock" to 30f,
                    "Bond Safe" to 38f
                )
            )
            "bearish" -> MacroRadarProfile(
                label = "Bearish Crisis",
                axes = listOf(
                    "Equity Risk" to 92f,
                    "India VIX" to 88f,
                    "FX Stress" to 76f,
                    "Oil Shock" to 64f,
                    "Bond Safe" to 84f
                )
            )
            else -> MacroRadarProfile(
                label = "Volatile Chop",
                axes = listOf(
                    "Equity Risk" to 58f,
                    "India VIX" to 54f,
                    "FX Stress" to 48f,
                    "Oil Shock" to 56f,
                    "Bond Safe" to 62f
                )
            )
        }
    }

    fun runCrisisScenario(
        title: String,
        subtitle: String,
        equityShockPct: Float,
        vixSpike: Float,
        capitalInr: Double
    ): CrisisSimulationResult {
        val shockFrac = (equityShockPct / 100f).coerceIn(-0.65f, 0.25f)
        val vixIntensity = ((vixSpike - 12f) / 68f).coerceIn(0f, 1f)
        val goldReturnTotal = if (shockFrac < 0f) abs(shockFrac) * 0.28f + vixIntensity * 0.04f else 0.03f
        val bondReturnTotal = if (shockFrac < 0f) 0.04f + vixIntensity * 0.03f else 0.02f

        // Decide hedged weights using MarketMind's Defensive/Cautious policy trigger
        val (niftyW, goldW, bondW, label) = when {
            vixSpike >= 30f || equityShockPct <= -15f ->
                Quad(0.25f, 0.25f, 0.50f, "Defensive Hedge (25 / 25 / 50)")
            vixSpike >= 19f || equityShockPct <= -5f ->
                Quad(0.40f, 0.25f, 0.35f, "Cautious Tilt (40 / 25 / 35)")
            else ->
                Quad(0.60f, 0.20f, 0.20f, "Normal Baseline (60 / 20 / 20)")
        }

        val sessions = 30
        val points = mutableListOf<CrisisPoint>()
        var staticPeak = 100f
        var hedgedPeak = 100f
        var staticMaxDd = 0f
        var hedgedMaxDd = 0f

        for (day in 0..sessions) {
            val t = day.toFloat() / sessions
            // Drawdown troughs around 65% through horizon, then partial stabilization
            val shockCurve = if (shockFrac < 0f) {
                val trough = sin(min(t * 1.35, 1.0) * Math.PI * 0.88).toFloat()
                shockFrac * (0.35f + 0.65f * trough)
            } else {
                shockFrac * t
            }
            val wave = sin(day * 0.7).toFloat() * 0.012f * (0.3f + vixIntensity)

            val staticEq = 100f * (1f + 0.60f * (shockCurve + wave) + 0.20f * goldReturnTotal * t + 0.20f * bondReturnTotal * t)
            // Hedged portfolio rotates on day 2 once elevated risk threshold triggers
            val transition = if (day >= 2) 1f else 0f
            val effNifty = 0.60f + (niftyW - 0.60f) * transition
            val effGold = 0.20f + (goldW - 0.20f) * transition
            val effBond = 0.20f + (bondW - 0.20f) * transition
            val hedgedEq = 100f * (1f + effNifty * (shockCurve + wave * 0.75f) + effGold * goldReturnTotal * t + effBond * bondReturnTotal * t)

            val sClamped = max(35f, staticEq)
            val hClamped = max(40f, hedgedEq)
            staticPeak = max(staticPeak, sClamped)
            hedgedPeak = max(hedgedPeak, hClamped)
            staticMaxDd = min(staticMaxDd, (sClamped / staticPeak - 1f) * 100f)
            hedgedMaxDd = min(hedgedMaxDd, (hClamped / hedgedPeak - 1f) * 100f)

            points.add(CrisisPoint(day, sClamped, hClamped))
        }

        val last = points.last()
        val finalStaticInr = capitalInr * (last.staticBenchmarkValue / 100.0)
        val finalHedgedInr = capitalInr * (last.hedgedPortfolioValue / 100.0)

        return CrisisSimulationResult(
            title = title,
            subtitle = subtitle,
            capitalInr = capitalInr,
            finalStaticInr = finalStaticInr,
            finalHedgedInr = finalHedgedInr,
            rupeesProtected = finalHedgedInr - finalStaticInr,
            staticDrawdownPct = staticMaxDd.toDouble(),
            hedgedDrawdownPct = hedgedMaxDd.toDouble(),
            targetAllocationLabel = label,
            points = points
        )
    }

    fun buildTradeTickets(
        allocations: List<PortfolioAllocation>,
        capitalInr: Double,
        feeBps: Int = 10
    ): TradeTicketResult {
        val orders = allocations.map { item ->
            val rupeeDelta = capitalInr * (item.differencePercentage / 100.0)
            val action = when {
                item.differencePercentage > 0.25f -> "BUY"
                item.differencePercentage < -0.25f -> "SELL"
                else -> "HOLD"
            }
            TradeOrderItem(
                assetName = item.assetName,
                action = action,
                rupeeAmount = abs(rupeeDelta),
                differencePct = item.differencePercentage,
                targetPct = item.suggestedPercentage
            )
        }
        val oneWayTurnoverPct = allocations.sumOf { abs(it.differencePercentage).toDouble() } / 2.0
        val tradedValueInr = capitalInr * (oneWayTurnoverPct / 100.0)
        val feeInr = tradedValueInr * (feeBps / 10_000.0)

        val summaryLines = buildString {
            appendLine("MarketMind Rebalance Plan (Capital: ₹${capitalInr.roundToLong()})")
            orders.forEach { order ->
                appendLine("• ${order.action} ${order.assetName}: ₹${order.rupeeAmount.roundToLong()} (${String.format(Locale.US, "%+.1f%%", order.differencePct)} -> ${String.format(Locale.US, "%.0f%%", order.targetPct)})")
            }
            append("Est. Turnover: ${String.format(Locale.US, "%.1f%%", oneWayTurnoverPct)} | ${feeBps}bps Cost: ₹${feeInr.roundToLong()} (Research Prototype)")
        }

        return TradeTicketResult(
            capitalInr = capitalInr,
            oneWayTurnoverPct = oneWayTurnoverPct,
            estimatedFeeInr = feeInr,
            orders = orders,
            shareSummary = summaryLines
        )
    }

    data class RiskAppetiteProfile(
        val appetiteFraction: Float, // 0 = Defensive, 0.5 = Balanced, 1 = Aggressive
        val label: String,
        val niftyPct: Float,
        val goldPct: Float,
        val bondsPct: Float,
        val expectedReturnPct: Float,
        val expectedDrawdownPct: Float,
        val protectionScore: Int
    )

    fun riskAppetitePortfolio(appetite: Float, mood: MarketMood): RiskAppetiteProfile {
        val x = appetite.coerceIn(0f, 1f)
        val regimePenalty = when (mood) {
            MarketMood.CALM -> 0f
            MarketMood.VOLATILE -> 8f
            MarketMood.BEARISH -> 18f
        }
        val rawNifty = (20f + x * 60f - regimePenalty).coerceIn(15f, 80f)
        val snappedNifty = ((rawNifty / 5f).roundToInt() * 5f).coerceIn(15f, 80f)
        val remaining = 100f - snappedNifty
        val goldShare = when (mood) {
            MarketMood.BEARISH -> (remaining * 0.36f)
            MarketMood.VOLATILE -> (remaining * 0.42f)
            MarketMood.CALM -> (remaining * 0.48f)
        }
        val snappedGold = ((goldShare / 5f).roundToInt() * 5f).coerceIn(5f, remaining - 5f)
        val snappedBonds = (100f - snappedNifty - snappedGold).coerceIn(5f, 80f)

        val expectedReturn = 6.2f + (snappedNifty / 100f) * 7.8f + (snappedGold / 100f) * 2.1f
        val expectedDrawdown = -(3.8f + (snappedNifty / 100f) * (16f + regimePenalty * 0.45f))
        val protectionScore = (100 - (snappedNifty * 0.85f + regimePenalty * 0.6f)).roundToInt().coerceIn(15, 98)

        val label = when {
            x < 0.25f -> "Capital Shield"
            x < 0.55f -> "Balanced Hedge"
            x < 0.80f -> "Growth Tilt"
            else -> "High Conviction"
        }

        return RiskAppetiteProfile(
            appetiteFraction = x,
            label = label,
            niftyPct = snappedNifty,
            goldPct = snappedGold,
            bondsPct = snappedBonds,
            expectedReturnPct = expectedReturn,
            expectedDrawdownPct = expectedDrawdown,
            protectionScore = protectionScore
        )
    }

    fun buildRiskDrivers(
        risk: RiskData?,
        regime: RegimeData?,
        assets: List<MarketAsset>,
        mood: MarketMood
    ): List<RiskDriverMetric> {
        val prob = risk?.probability ?: 34.2f
        val advancing = assets.count { it.changePercent > 0.0 }
        val declining = assets.count { it.changePercent < 0.0 }
        val totalAssets = assets.size.coerceAtLeast(1)
        val breadthStress = ((declining.toFloat() / totalAssets) * 0.85f + (1f - advancing.toFloat() / totalAssets) * 0.15f).coerceIn(0.15f, 0.95f)

        val (inVix, usVix, us10y, fxBrent) = when (mood) {
            MarketMood.CALM -> Quad(13.8f, 14.9f, 4.02f, 83.4f)
            MarketMood.VOLATILE -> Quad(19.6f, 21.4f, 4.38f, 84.5f)
            MarketMood.BEARISH -> Quad(32.4f, 34.8f, 4.76f, 86.1f)
        }

        val vixStress = ((inVix - 10f) / 30f).coerceIn(0.12f, 0.96f)
        val usVixStress = ((usVix - 11f) / 30f).coerceIn(0.12f, 0.96f)
        val yieldStress = ((us10y - 3.5f) / 1.6f).coerceIn(0.18f, 0.92f)
        val fxStress = ((fxBrent - 82.0f) / 5.0f).coerceIn(0.18f, 0.92f)

        fun statusFor(stress: Float) = when {
            stress >= 0.65f -> "Elevated"
            stress >= 0.38f -> "Watch"
            else -> "Calm"
        }

        val confBase = (regime?.confidence ?: 84f).roundToInt().coerceIn(55, 96)

        return listOf(
            RiskDriverMetric(
                id = "india_vix",
                title = "India VIX",
                formattedValue = String.format(Locale.US, "%.1f", inVix),
                normalizedStress = vixStress,
                statusLabel = statusFor(vixStress),
                oneLineTakeaway = if (vixStress > 0.6f) "Options implied swings pricing sharp near-term hedging demand."
                else if (vixStress > 0.35f) "Volatility above calm baseline; protective call-put spreads active."
                else "Implied NIFTY volatility anchored in calm territory.",
                detailedWhy = "India VIX measures 30-day expected NIFTY 50 volatility from index options. Readings above 20 historically align with MarketMind's Volatile HMM regime, while 30+ signals Bearish crisis clustering.",
                confidencePct = confBase
            ),
            RiskDriverMetric(
                id = "us_vix",
                title = "US VIX (1D Lag)",
                formattedValue = String.format(Locale.US, "%.1f", usVix),
                normalizedStress = usVixStress,
                statusLabel = statusFor(usVixStress),
                oneLineTakeaway = if (usVixStress > 0.6f) "Global equity fear index signaling cross-market risk-off contagion."
                else "Global S&P volatility stays orderly with 1-session causal alignment.",
                detailedWhy = "US VIX captures S&P 500 turbulence and is lagged by one NIFTY session in MarketMind's pipeline so Indian close predictions never use future US closes.",
                confidencePct = (confBase - 2).coerceIn(55, 96)
            ),
            RiskDriverMetric(
                id = "us_10y",
                title = "US 10Y Yield",
                formattedValue = String.format(Locale.US, "%.2f%%", us10y),
                normalizedStress = yieldStress,
                statusLabel = statusFor(yieldStress),
                oneLineTakeaway = if (yieldStress > 0.6f) "Rising global yields pressuring equity valuation multiples."
                else "Sovereign discount rates remain supportive of balanced duration.",
                detailedWhy = "Sharp jumps in the US 10-Year Treasury yield tighten global liquidity and elevate discount rates across emerging-market equities, driving bond-equity rotation.",
                confidencePct = (confBase - 4).coerceIn(55, 96)
            ),
            RiskDriverMetric(
                id = "fx_brent",
                title = "USD/INR & Crude",
                formattedValue = String.format(Locale.US, "₹%.2f", fxBrent),
                normalizedStress = fxStress,
                statusLabel = statusFor(fxStress),
                oneLineTakeaway = if (fxStress > 0.6f) "Currency & energy pressure raising imported inflation tail risk."
                else "FX and Brent crude drift remains contained for domestic margins.",
                detailedWhy = "USD/INR depreciation combined with Brent oil spikes tends to tighten Indian macro balances and amplifies downside correlation during risk-off episodes.",
                confidencePct = (confBase - 5).coerceIn(55, 96)
            ),
            RiskDriverMetric(
                id = "breadth",
                title = "Market Breadth",
                formattedValue = "$advancing↑ / $declining↓",
                normalizedStress = (breadthStress * 0.55f + (prob / 100f) * 0.45f).coerceIn(0.12f, 0.95f),
                statusLabel = statusFor((breadthStress * 0.55f + (prob / 100f) * 0.45f)),
                oneLineTakeaway = if (advancing >= declining) "Broad participation across watched indices and defensive assets."
                else "Narrowing breadth with defensive gold & bond flows leading.",
                detailedWhy = "Cross-asset breadth tracks how many watched indices, equities, commodities, and sovereign bonds advance together vs. rotating into safe havens.",
                confidencePct = (confBase - 1).coerceIn(55, 96)
            )
        )
    }

    fun buildAlertsFeed(
        risk: RiskData?,
        regime: RegimeData?,
        mood: MarketMood
    ): List<MarketAlert> {
        val prob = risk?.probability ?: 34.2f
        val threshold = risk?.threshold ?: 43.5f
        val regimeConf = (regime?.confidence ?: 88.5f).roundToInt()
        val timeNow = risk?.asOfTimestamp ?: "Just now"

        val primaryAlert = when (mood) {
            MarketMood.BEARISH -> MarketAlert(
                id = "alert_crisis_trigger",
                title = "Sustained Action Alert: Bearish Regime Shift",
                summary = "Crisis probability (${String.format(Locale.US, "%.1f%%", prob.coerceAtLeast(66f))}) crossed threshold with Bearish HMM confirmation.",
                detailedWhy = "When LSTM tail-risk probability exceeds ${String.format(Locale.US, "%.1f%%", threshold)} across 2 consecutive sessions or HMM classifies Bearish, policy shifts weights defensively to 25% NIFTY / 25% Gold / 50% Sovereign Bonds.",
                severity = AlertSeverity.CRITICAL,
                category = "Regime & Risk",
                timestamp = timeNow,
                confidencePct = regimeConf,
                actionTarget = "portfolio",
                actionLabel = "Apply Defensive Hedge"
            )
            MarketMood.VOLATILE -> MarketAlert(
                id = "alert_volatile_watch",
                title = "HMM Regime Watch: Volatile Clustering Active",
                summary = "Market classified as Volatile ($regimeConf% confidence). Cautious 40/25/35 tilt recommended.",
                detailedWhy = "Trailing 7-day NIFTY volatility and cross-asset correlations indicate elevated two-way swings. Trimming excess equity weight into Gold and G-Sec Bonds reduces expected drawdown.",
                severity = AlertSeverity.ELEVATED,
                category = "Volatility",
                timestamp = timeNow,
                confidencePct = regimeConf,
                actionTarget = "portfolio",
                actionLabel = "Review Rebalance"
            )
            MarketMood.CALM -> MarketAlert(
                id = "alert_calm_clear",
                title = "Regime Clear: Calm Equilibrium Sustained",
                summary = "Risk probability remains comfortably below watch threshold; standard 60/20/20 participation holds.",
                detailedWhy = "Low realized volatility, positive momentum, and calm India VIX readings keep HMM posterior probability anchored in the Calm state.",
                severity = AlertSeverity.RESOLVED,
                category = "Regime",
                timestamp = timeNow,
                confidencePct = regimeConf,
                actionTarget = "analytics",
                actionLabel = "View Macro Radar"
            )
        }

        return listOf(
            primaryAlert,
            MarketAlert(
                id = "alert_cross_asset_corr",
                title = "Cross-Asset Hedge Signal: VIX–NIFTY Inverse Link",
                summary = "Empirical NIFTY/VIX correlation at -0.68 strengthens crisis diversification via Gold & Bonds.",
                detailedWhy = "In historical stress episodes, Gold (+0.26 correlation to VIX) and Sovereign Bonds cushion equity drawdowns when stock-index volatility spikes.",
                severity = AlertSeverity.ADVISORY,
                category = "Cross-Asset",
                timestamp = "Today, 09:45",
                confidencePct = 86,
                actionTarget = "analytics",
                actionLabel = "Inspect Correlation Matrix"
            ),
            MarketAlert(
                id = "alert_causal_lag_check",
                title = "Pipeline Audit: 1-Session Foreign Lag Verified",
                summary = "US S&P 500, VIX, 10Y Yield, and USD/INR features aligned with zero look-ahead leakage.",
                detailedWhy = "All foreign closes are lagged by 1 NIFTY trading session before LSTM sequence scoring and causal forward HMM filtering.",
                severity = AlertSeverity.RESOLVED,
                category = "Model Telemetry",
                timestamp = "Yesterday, 16:00",
                confidencePct = 95,
                actionTarget = "modellab",
                actionLabel = "Inspect AI Lab"
            ),
            MarketAlert(
                id = "alert_turnover_guard",
                title = "Execution Guard: 10 bps Turnover Buffer Active",
                summary = "2-session persistence filter prevents unnecessary whipsaw rebalancing on single-day noise.",
                detailedWhy = "Action alerts require sustained risk elevation across two consecutive sessions before triggering the full 25/25/50 defensive rotation.",
                severity = AlertSeverity.ADVISORY,
                category = "Portfolio Policy",
                timestamp = "2d ago",
                confidencePct = 89,
                actionTarget = "modellab",
                actionLabel = "Test Policy Sandbox"
            )
        )
    }

    fun historicalCrisisReplays(): List<HistoricalCrisisReplay> = listOf(
        HistoricalCrisisReplay(
            id = "gfc_2008",
            label = "2008 Liquidity Crisis",
            year = "2008",
            narrative = "HMM transitioned to Bearish early as volatility clustered above 35%, cutting equity exposure to 25% and preserving capital in sovereign bonds & gold.",
            staticDrawdownPct = -34.6f,
            hedgedDrawdownPct = -14.2f,
            policyTriggerDay = 3,
            staticCurve = listOf(100f, 97f, 93f, 89f, 84f, 80f, 75f, 71f, 67f, 65.4f, 68f, 71f),
            hedgedCurve = listOf(100f, 98f, 95.5f, 93.8f, 91.5f, 89.2f, 87.6f, 86.1f, 85.8f, 86.9f, 89.4f, 91.8f)
        ),
        HistoricalCrisisReplay(
            id = "covid_2020",
            label = "2020 Flash Crash",
            year = "2020",
            narrative = "Rapid VIX surge triggered Action persistence in 2 sessions, shielding portfolios from the steepest leg of the March 2020 liquidity shock.",
            staticDrawdownPct = -24.8f,
            hedgedDrawdownPct = -10.9f,
            policyTriggerDay = 2,
            staticCurve = listOf(100f, 96f, 91f, 85f, 79f, 75.2f, 78f, 82f, 84f, 86f, 88f, 91f),
            hedgedCurve = listOf(100f, 97.5f, 94.8f, 92.4f, 90.3f, 89.1f, 91.0f, 93.2f, 94.5f, 95.8f, 97.0f, 98.4f)
        ),
        HistoricalCrisisReplay(
            id = "tightening_2022",
            label = "2022 Rate Shock",
            year = "2022",
            narrative = "Volatile regime persistence kept portfolios in Cautious 40/25/35 stance throughout rate-hike chop, lowering portfolio volatility and drawdown.",
            staticDrawdownPct = -12.4f,
            hedgedDrawdownPct = -6.8f,
            policyTriggerDay = 4,
            staticCurve = listOf(100f, 98f, 96f, 93f, 91f, 89f, 87.6f, 89.5f, 92f, 94f, 95f, 96.5f),
            hedgedCurve = listOf(100f, 98.8f, 97.4f, 95.9f, 94.8f, 93.7f, 93.2f, 94.6f, 96.2f, 97.4f, 98.5f, 99.6f)
        )
    )

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
