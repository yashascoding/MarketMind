package com.example.marketmind.data.api

import com.example.marketmind.data.dto.*
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface MarketMindApiService {

    @GET("health")
    suspend fun getHealth(): Response<HealthDto>

    @GET("data-status")
    suspend fun getDataStatus(
        @Header("Authorization") authorization: String
    ): Response<DataStatusDto>

    @GET("predict-risk")
    suspend fun getPredictRisk(
        @Header("Authorization") authorization: String
    ): Response<RiskDto>

    @GET("market-regime")
    suspend fun getMarketRegime(
        @Header("Authorization") authorization: String
    ): Response<RegimeDto>

    @GET("portfolio/recommend")
    suspend fun getPortfolioRecommend(
        @Header("Authorization") authorization: String
    ): Response<PortfolioRecommendationDto>

    @POST("portfolio/recommendation")
    suspend fun simulatePortfolioRecommend(
        @Header("Authorization") authorization: String,
        @Body current: CurrentAllocationRequestDto
    ): Response<PortfolioRecommendationDto>

    @GET("market-overview")
    suspend fun getMarketOverview(
        @Header("Authorization") authorization: String
    ): Response<MarketOverviewDto>

    @GET("analytics")
    suspend fun getAnalytics(
        @Header("Authorization") authorization: String
    ): Response<AnalyticsDto>

    @GET("model-performance")
    suspend fun getModelPerformance(
        @Header("Authorization") authorization: String
    ): Response<ModelPerformanceDto>
}
