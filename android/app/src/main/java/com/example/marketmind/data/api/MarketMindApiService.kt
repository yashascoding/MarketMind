package com.example.marketmind.data.api

import com.example.marketmind.data.dto.*
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface MarketMindApiService {

    @GET("health")
    suspend fun getHealth(): Response<HealthDto>

    @GET("data-status")
    suspend fun getDataStatus(): Response<DataStatusDto>

    @GET("predict-risk")
    suspend fun getPredictRisk(): Response<RiskDto>

    @GET("market-regime")
    suspend fun getMarketRegime(): Response<RegimeDto>

    @GET("portfolio/recommend")
    suspend fun getPortfolioRecommend(): Response<PortfolioRecommendationDto>

    @POST("portfolio/recommendation")
    suspend fun simulatePortfolioRecommend(
        @Body current: CurrentAllocationRequestDto
    ): Response<PortfolioRecommendationDto>

    @GET("market-overview")
    suspend fun getMarketOverview(): Response<MarketOverviewDto>

    @GET("analytics")
    suspend fun getAnalytics(): Response<AnalyticsDto>

    @GET("model-performance")
    suspend fun getModelPerformance(): Response<ModelPerformanceDto>
}