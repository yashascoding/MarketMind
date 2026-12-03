package com.example.marketmind.data.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import com.example.marketmind.data.api.ApiClient
import com.example.marketmind.data.api.MarketMindApiService
import com.example.marketmind.data.cache.LocalCacheManager
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.data.dto.CurrentAllocationRequestDto
import com.example.marketmind.domain.mapper.MarketMappers
import com.example.marketmind.domain.model.*
import com.example.marketmind.ui.common.ErrorType
import com.example.marketmind.ui.common.Formatters
import com.example.marketmind.ui.common.NetworkMonitor
import com.example.marketmind.ui.common.UiState
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class MarketRepositoryImpl(
    context: Context,
    private val cacheManager: LocalCacheManager = LocalCacheManager(context),
    private val settingsDataStore: SettingsDataStore = SettingsDataStore(context),
    private val networkMonitor: NetworkMonitor = NetworkMonitor(context),
    private val gson: Gson = Gson()
) : MarketRepository {

    private suspend fun getApiService(): MarketMindApiService =
        ApiClient.createApiService(settingsDataStore.baseUrl.first())

    override fun getRiskData(): Flow<UiState<RiskData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_RISK,
        dtoClass = com.example.marketmind.data.dto.RiskDto::class.java,
        resourceName = "risk",
        mapper = MarketMappers::mapRisk,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockRiskData() },
        networkCall = { it.getPredictRisk() }
    )

    override fun getRegimeData(): Flow<UiState<RegimeData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_REGIME,
        dtoClass = com.example.marketmind.data.dto.RegimeDto::class.java,
        resourceName = "regime",
        mapper = MarketMappers::mapRegime,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockRegimeData() },
        networkCall = { it.getMarketRegime() }
    )

    override fun getMarketOverview(): Flow<UiState<List<MarketAsset>>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_OVERVIEW,
        dtoClass = com.example.marketmind.data.dto.MarketOverviewDto::class.java,
        resourceName = "market data",
        mapper = MarketMappers::mapMarketOverview,
        isValid = { it.isNotEmpty() },
        emitEmptyOnInvalid = true,
        timestampOf = { Formatters.formatTimestamp(null) },
        mockProvider = { MockDataProvider.getMockMarketOverview() },
        networkCall = { it.getMarketOverview() }
    )

    override fun getPortfolioRecommendation(): Flow<UiState<PortfolioRecommendation>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_PORTFOLIO,
        dtoClass = com.example.marketmind.data.dto.PortfolioRecommendationDto::class.java,
        resourceName = "portfolio",
        mapper = MarketMappers::mapPortfolioRecommendation,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockPortfolioRecommendation() },
        networkCall = { it.getPortfolioRecommend() }
    )

    override fun simulatePortfolioRecommendation(
        nifty50: Double,
        gold: Double,
        bonds: Double
    ): Flow<UiState<PortfolioRecommendation>> = flow {
        emit(UiState.Loading)
        if (settingsDataStore.demoMode.first() || !networkMonitor.isCurrentlyOnline()) {
            val sim = MockDataProvider.simulateCustomPortfolio(nifty50, gold, bonds)
            emit(UiState.Success(sim, isStale = false, asOfTimestamp = sim.asOfTimestamp))
            return@flow
        }
        executeNetworkRequest(
            resourceName = "portfolio simulation",
            mapper = MarketMappers::mapPortfolioRecommendation,
            isValid = { it != null },
            emitEmptyOnInvalid = false,
            timestampOf = { it.asOfTimestamp },
            cachedModel = null,
            onCacheSave = {},
            networkCall = {
                getApiService().simulatePortfolioRecommend(
                    CurrentAllocationRequestDto(nifty50, gold, bonds)
                )
            }
        )
    }

    override fun getAnalytics(): Flow<UiState<AnalyticsData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_ANALYTICS,
        dtoClass = com.example.marketmind.data.dto.AnalyticsDto::class.java,
        resourceName = "analytics",
        mapper = MarketMappers::mapAnalytics,
        isValid = { it.performancePoints.isNotEmpty() || it.riskMetrics.isNotEmpty() },
        emitEmptyOnInvalid = true,
        timestampOf = { it.asOfTimestamp ?: Formatters.formatTimestamp(null) },
        mockProvider = { MockDataProvider.getMockAnalytics("1M") },
        networkCall = { it.getAnalytics() }
    )

    override fun getModelPerformance(): Flow<UiState<ModelPerformanceData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_MODEL_PERF,
        dtoClass = com.example.marketmind.data.dto.ModelPerformanceDto::class.java,
        resourceName = "model evaluation",
        mapper = MarketMappers::mapModelPerformance,
        timestampOf = { null },
        mockProvider = { MockDataProvider.getMockModelPerformance() },
        networkCall = { it.getModelPerformance() }
    )

    override fun getDataStatus(): Flow<UiState<DataStatusInfo>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_DATA_STATUS,
        dtoClass = com.example.marketmind.data.dto.DataStatusDto::class.java,
        resourceName = "data telemetry",
        mapper = MarketMappers::mapDataStatus,
        timestampOf = { it.modelAsOf },
        mockProvider = { MockDataProvider.getMockDataStatus() },
        networkCall = { it.getDataStatus() }
    )

    override suspend fun testConnection(baseUrl: String): Pair<Boolean, String> {
        return try {
            val response = ApiClient.createApiService(baseUrl).getHealth()
            when {
                response.isSuccessful && response.body()?.status == "ok" ->
                    true to "Connected successfully (HTTP ${response.code()})"
                response.isSuccessful ->
                    false to "Backend health check returned an invalid response."
                else ->
                    false to "Server error (HTTP ${response.code()})"
            }
        } catch (e: Exception) {
            false to "Connection failed: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    private fun <Dto, Domain : Any> fetchWithCache(
        cacheKey: Preferences.Key<String>,
        dtoClass: Class<Dto>,
        resourceName: String,
        mapper: (Dto?) -> Domain?,
        isValid: (Domain) -> Boolean = { true },
        emitEmptyOnInvalid: Boolean = false,
        timestampOf: (Domain) -> String?,
        mockProvider: () -> Domain,
        networkCall: suspend (MarketMindApiService) -> Response<Dto>
    ): Flow<UiState<Domain>> = flow {
        emit(UiState.Loading)

        val cachedModel = readCachedModel(cacheKey, dtoClass, mapper, isValid)
        if (cachedModel != null) {
            emit(UiState.Success(cachedModel, isStale = true, asOfTimestamp = timestampOf(cachedModel)))
        }

        val isDemo = settingsDataStore.demoMode.first()
        if (isDemo && cachedModel == null) {
            val mock = mockProvider()
            emit(UiState.Success(mock, isStale = false, asOfTimestamp = timestampOf(mock)))
            return@flow
        }

        if (!networkMonitor.isCurrentlyOnline()) {
            if (cachedModel == null) {
                emit(UiState.Error(ErrorType.NO_INTERNET, "No network connection and no cached $resourceName data."))
            }
            return@flow
        }

        executeNetworkRequest(
            resourceName = resourceName,
            mapper = mapper,
            isValid = { it != null && isValid(it) },
            emitEmptyOnInvalid = emitEmptyOnInvalid,
            timestampOf = timestampOf,
            cachedModel = cachedModel,
            onCacheSave = { dto -> cacheManager.saveCache(cacheKey, gson.toJson(dto)) },
            networkCall = { networkCall(getApiService()) }
        )
    }

    private suspend fun <Dto, Domain> readCachedModel(
        cacheKey: Preferences.Key<String>,
        dtoClass: Class<Dto>,
        mapper: (Dto?) -> Domain?,
        isValid: (Domain) -> Boolean
    ): Domain? {
        val cachedJson = cacheManager.getCache(cacheKey)
        if (cachedJson.isNullOrEmpty()) return null
        return try {
            val dto = gson.fromJson(cachedJson, dtoClass)
            mapper(dto)?.takeIf(isValid)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <Dto, Domain : Any> FlowCollector<UiState<Domain>>.executeNetworkRequest(
        resourceName: String,
        mapper: (Dto?) -> Domain?,
        isValid: (Domain?) -> Boolean,
        emitEmptyOnInvalid: Boolean,
        timestampOf: (Domain) -> String?,
        cachedModel: Domain?,
        onCacheSave: suspend (Dto) -> Unit,
        networkCall: suspend () -> Response<Dto>
    ) {
        try {
            val response = networkCall()
            if (response.isSuccessful) {
                val dto = response.body()
                val model = mapper(dto)
                if (model != null && isValid(model)) {
                    dto?.let { onCacheSave(it) }
                    emit(UiState.Success(model, isStale = false, asOfTimestamp = timestampOf(model)))
                } else if (emitEmptyOnInvalid) {
                    emit(UiState.Empty)
                } else {
                    emit(UiState.Error(ErrorType.PARSE_ERROR, "Backend returned an invalid $resourceName response.", cachedModel))
                }
            } else {
                val errorType = if (response.code() >= 500) ErrorType.BACKEND_UNAVAILABLE else ErrorType.API_ERROR
                emit(UiState.Error(errorType, "Failed loading $resourceName (HTTP ${response.code()}).", cachedModel))
            }
        } catch (e: SocketTimeoutException) {
            emit(UiState.Error(ErrorType.TIMEOUT, e.localizedMessage ?: "Timed out fetching $resourceName.", cachedModel))
        } catch (e: IOException) {
            emit(UiState.Error(ErrorType.BACKEND_UNAVAILABLE, e.localizedMessage ?: "Service unreachable for $resourceName.", cachedModel))
        } catch (e: JsonParseException) {
            emit(UiState.Error(ErrorType.PARSE_ERROR, e.localizedMessage ?: "Invalid $resourceName payload.", cachedModel))
        } catch (e: IllegalArgumentException) {
            emit(UiState.Error(ErrorType.API_ERROR, e.localizedMessage ?: "Invalid $resourceName configuration.", cachedModel))
        }
    }
}
