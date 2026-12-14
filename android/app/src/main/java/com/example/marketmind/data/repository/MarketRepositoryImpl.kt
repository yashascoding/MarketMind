package com.example.marketmind.data.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import com.example.marketmind.data.api.ApiClient
import com.example.marketmind.data.api.AuthTokenProvider
import com.example.marketmind.data.api.FirebaseAuthTokenProvider
import com.example.marketmind.data.api.MarketMindApiService
import com.example.marketmind.data.cache.CacheStore
import com.example.marketmind.data.cache.LocalCacheManager
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.data.dto.CurrentAllocationRequestDto
import com.example.marketmind.domain.mapper.MarketMappers
import com.example.marketmind.domain.model.*
import com.example.marketmind.ui.common.ErrorType
import com.example.marketmind.ui.common.NetworkMonitor
import com.example.marketmind.ui.common.UiState
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class MarketRepositoryImpl internal constructor(
    private val cacheStore: CacheStore,
    private val readBaseUrl: suspend () -> String,
    private val readDemoMode: suspend () -> Boolean,
    private val isOnline: () -> Boolean,
    private val authTokenProvider: AuthTokenProvider,
    private val apiServiceFactory: (String) -> MarketMindApiService = { ApiClient.createApiService(it) },
    private val gson: Gson = Gson()
) : MarketRepository {

    constructor(
        context: Context,
        cacheManager: LocalCacheManager = LocalCacheManager(context),
        settingsDataStore: SettingsDataStore = SettingsDataStore(context),
        networkMonitor: NetworkMonitor = NetworkMonitor(context),
        authTokenProvider: AuthTokenProvider = FirebaseAuthTokenProvider(context),
        gson: Gson = Gson()
    ) : this(
        cacheStore = cacheManager,
        readBaseUrl = { settingsDataStore.baseUrl.first() },
        readDemoMode = { settingsDataStore.demoMode.first() },
        isOnline = { networkMonitor.isCurrentlyOnline() },
        authTokenProvider = authTokenProvider,
        apiServiceFactory = { ApiClient.createApiService(it) },
        gson = gson
    )

    private suspend fun getApiService(): MarketMindApiService =
        apiServiceFactory(readBaseUrl())

    override fun getRiskData(): Flow<UiState<RiskData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_RISK,
        dtoClass = com.example.marketmind.data.dto.RiskDto::class.java,
        resourceName = "risk",
        mapper = MarketMappers::mapRisk,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockRiskData() },
        networkCall = { service, authHeader -> service.getPredictRisk(authHeader) }
    )

    override fun getRegimeData(): Flow<UiState<RegimeData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_REGIME,
        dtoClass = com.example.marketmind.data.dto.RegimeDto::class.java,
        resourceName = "regime",
        mapper = MarketMappers::mapRegime,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockRegimeData() },
        networkCall = { service, authHeader -> service.getMarketRegime(authHeader) }
    )

    override fun getMarketOverview(): Flow<UiState<List<MarketAsset>>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_OVERVIEW,
        dtoClass = com.example.marketmind.data.dto.MarketOverviewDto::class.java,
        resourceName = "market data",
        mapper = MarketMappers::mapMarketOverview,
        isValid = { it.isNotEmpty() },
        emitEmptyOnInvalid = true,
        timestampOf = { it.firstOrNull()?.asOfDate },
        mockProvider = { MockDataProvider.getMockMarketOverview() },
        networkCall = { service, authHeader -> service.getMarketOverview(authHeader) }
    )

    override fun getPortfolioRecommendation(): Flow<UiState<PortfolioRecommendation>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_PORTFOLIO,
        dtoClass = com.example.marketmind.data.dto.PortfolioRecommendationDto::class.java,
        resourceName = "portfolio",
        mapper = MarketMappers::mapPortfolioRecommendation,
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockPortfolioRecommendation() },
        networkCall = { service, authHeader -> service.getPortfolioRecommend(authHeader) }
    )

    override fun simulatePortfolioRecommendation(
        nifty50: Double,
        gold: Double,
        bonds: Double
    ): Flow<UiState<PortfolioRecommendation>> = flow {
        emit(UiState.Loading)
        if (readDemoMode()) {
            val sim = MockDataProvider.simulateCustomPortfolio(nifty50, gold, bonds)
            emit(UiState.Success(sim, isStale = false, asOfTimestamp = sim.asOfTimestamp))
            return@flow
        }
        if (!isOnline()) {
            emit(
                UiState.Error(
                    ErrorType.NO_INTERNET,
                    "Network offline. Live rebalance simulation requires an active backend connection."
                )
            )
            return@flow
        }
        executeAuthenticatedRequest(
            resourceName = "portfolio simulation",
            mapper = MarketMappers::mapPortfolioRecommendation,
            isValid = { it != null },
            emitEmptyOnInvalid = false,
            timestampOf = { it.asOfTimestamp },
            cachedModel = null,
            onCacheSave = {},
            networkCall = { authHeader ->
                getApiService().simulatePortfolioRecommend(
                    authHeader,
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
        timestampOf = { it.asOfTimestamp },
        mockProvider = { MockDataProvider.getMockAnalytics("1M") },
        networkCall = { service, authHeader -> service.getAnalytics(authHeader) }
    )

    override fun getModelPerformance(): Flow<UiState<ModelPerformanceData>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_MODEL_PERF,
        dtoClass = com.example.marketmind.data.dto.ModelPerformanceDto::class.java,
        resourceName = "model evaluation",
        mapper = MarketMappers::mapModelPerformance,
        timestampOf = { it.testRange },
        mockProvider = { MockDataProvider.getMockModelPerformance() },
        networkCall = { service, authHeader -> service.getModelPerformance(authHeader) }
    )

    override fun getDataStatus(): Flow<UiState<DataStatusInfo>> = fetchWithCache(
        cacheKey = LocalCacheManager.KEY_CACHE_DATA_STATUS,
        dtoClass = com.example.marketmind.data.dto.DataStatusDto::class.java,
        resourceName = "data telemetry",
        mapper = MarketMappers::mapDataStatus,
        timestampOf = { it.modelAsOf },
        mockProvider = { MockDataProvider.getMockDataStatus() },
        networkCall = { service, authHeader -> service.getDataStatus(authHeader) }
    )

    override suspend fun testConnection(baseUrl: String): Pair<Boolean, String> {
        return try {
            val response = apiServiceFactory(baseUrl).getHealth()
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
        networkCall: suspend (MarketMindApiService, String) -> Response<Dto>
    ): Flow<UiState<Domain>> = flow {
        emit(UiState.Loading)

        // Demo mode never reads live cache or contacts backend endpoints.
        if (readDemoMode()) {
            val mock = mockProvider()
            emit(UiState.Success(mock, isStale = false, asOfTimestamp = timestampOf(mock)))
            return@flow
        }

        val cachedModel = readCachedModel(cacheKey, dtoClass, mapper, isValid)
        if (!isOnline()) {
            if (cachedModel != null) {
                emit(UiState.Success(cachedModel, isStale = true, asOfTimestamp = timestampOf(cachedModel)))
            } else {
                emit(UiState.Error(ErrorType.NO_INTERNET, "No network connection and no cached $resourceName data."))
            }
            return@flow
        }

        if (cachedModel != null) {
            emit(UiState.Success(cachedModel, isStale = true, asOfTimestamp = timestampOf(cachedModel)))
        }

        val service = getApiService()
        executeAuthenticatedRequest(
            resourceName = resourceName,
            mapper = mapper,
            isValid = { it != null && isValid(it) },
            emitEmptyOnInvalid = emitEmptyOnInvalid,
            timestampOf = timestampOf,
            cachedModel = cachedModel,
            onCacheSave = { dto -> cacheStore.saveCache(cacheKey, gson.toJson(dto)) },
            networkCall = { authHeader -> networkCall(service, authHeader) }
        )
    }

    private suspend fun <Dto, Domain> readCachedModel(
        cacheKey: Preferences.Key<String>,
        dtoClass: Class<Dto>,
        mapper: (Dto?) -> Domain?,
        isValid: (Domain) -> Boolean
    ): Domain? {
        val cachedJson = cacheStore.getCache(cacheKey)
        if (cachedJson.isNullOrEmpty()) return null
        return try {
            val dto = gson.fromJson(cachedJson, dtoClass)
            mapper(dto)?.takeIf(isValid)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorDetail(response: Response<*>): String? {
        val raw = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        } ?: return null
        return try {
            val obj = gson.fromJson(raw, JsonObject::class.java)
            val detail = obj.get("detail")
            when {
                detail == null -> null
                detail.isJsonPrimitive -> detail.asString
                detail.isJsonObject -> detail.asJsonObject.get("message")?.asString
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <Dto, Domain : Any> FlowCollector<UiState<Domain>>.executeAuthenticatedRequest(
        resourceName: String,
        mapper: (Dto?) -> Domain?,
        isValid: (Domain?) -> Boolean,
        emitEmptyOnInvalid: Boolean,
        timestampOf: (Domain) -> String?,
        cachedModel: Domain?,
        onCacheSave: suspend (Dto) -> Unit,
        networkCall: suspend (String) -> Response<Dto>
    ) {
        val initialToken = authTokenProvider.getIdToken(forceRefresh = false)
        if (initialToken.isNullOrBlank()) {
            emit(
                UiState.Error(
                    ErrorType.UNAUTHORIZED,
                    "Sign in required to access $resourceName telemetry.",
                    cachedData = null
                )
            )
            return
        }

        try {
            var response = networkCall("Bearer $initialToken")
            if (response.code() == 401) {
                val refreshedToken = authTokenProvider.getIdToken(forceRefresh = true)
                if (refreshedToken.isNullOrBlank()) {
                    emit(
                        UiState.Error(
                            ErrorType.UNAUTHORIZED,
                            "Authentication session expired. Please sign in again.",
                            cachedData = null
                        )
                    )
                    return
                }
                response = networkCall("Bearer $refreshedToken")
            }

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
                val detail = extractErrorDetail(response)
                when (response.code()) {
                    401 -> emit(
                        UiState.Error(
                            ErrorType.UNAUTHORIZED,
                            detail ?: "Session expired. Please sign in again.",
                            cachedData = null
                        )
                    )
                    403 -> emit(
                        UiState.Error(
                            ErrorType.FORBIDDEN,
                            detail ?: "Access denied for your account.",
                            cachedData = null
                        )
                    )
                    in 500..599 -> emit(
                        UiState.Error(
                            ErrorType.BACKEND_UNAVAILABLE,
                            detail ?: "Failed loading $resourceName (HTTP ${response.code()}).",
                            cachedModel
                        )
                    )
                    else -> emit(
                        UiState.Error(
                            ErrorType.API_ERROR,
                            detail ?: "Failed loading $resourceName (HTTP ${response.code()}).",
                            cachedModel
                        )
                    )
                }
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
