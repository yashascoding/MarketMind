package com.example.marketmind.data.repository

import androidx.datastore.preferences.core.Preferences
import com.example.marketmind.data.api.AuthTokenProvider
import com.example.marketmind.data.api.MarketMindApiService
import com.example.marketmind.data.cache.CacheStore
import com.example.marketmind.data.cache.LocalCacheManager
import com.example.marketmind.data.dto.*
import com.example.marketmind.ui.common.ErrorType
import com.example.marketmind.ui.common.UiState
import com.google.gson.Gson
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MarketRepositoryAuthTest {

    private class FakeCacheStore(
        private val map: MutableMap<Preferences.Key<String>, String> = mutableMapOf()
    ) : CacheStore {
        override suspend fun saveCache(key: Preferences.Key<String>, jsonString: String) {
            map[key] = jsonString
        }

        override suspend fun getCache(key: Preferences.Key<String>): String? = map[key]

        override suspend fun clearAll() {
            map.clear()
        }
    }

    private class FakeTokenProvider(
        private var initial: String?,
        private var refreshed: String? = null
    ) : AuthTokenProvider {
        var forceRefreshCalls = 0

        override fun isSignedIn(): Boolean = initial != null

        override suspend fun getIdToken(forceRefresh: Boolean): String? {
            return if (forceRefresh) {
                forceRefreshCalls += 1
                refreshed
            } else {
                initial
            }
        }
    }

    private open class StubApiService : MarketMindApiService {
        override suspend fun getHealth(): Response<HealthDto> =
            Response.success(HealthDto("ok"))

        override suspend fun getDataStatus(authorization: String): Response<DataStatusDto> =
            Response.success(DataStatusDto(mode = "live", state = "ready", modelAsOf = "2026-12-11"))

        override suspend fun getPredictRisk(authorization: String): Response<RiskDto> =
            Response.success(RiskDto(riskProbability = 28.0f, riskTier = "Watch", timestamp = "2026-12-11"))

        override suspend fun getMarketRegime(authorization: String): Response<RegimeDto> =
            Response.success(RegimeDto(regime = "Volatile", confidence = 81.0f, timestamp = "2026-12-11"))

        override suspend fun getPortfolioRecommend(authorization: String): Response<PortfolioRecommendationDto> =
            Response.success(PortfolioRecommendationDto(strategy = "Cautious", allocations = emptyList()))

        override suspend fun simulatePortfolioRecommend(
            authorization: String,
            current: CurrentAllocationRequestDto
        ): Response<PortfolioRecommendationDto> =
            Response.success(PortfolioRecommendationDto(strategy = "Cautious", allocations = emptyList()))

        override suspend fun getMarketOverview(authorization: String): Response<MarketOverviewDto> =
            Response.success(MarketOverviewDto(assets = emptyList()))

        override suspend fun getAnalytics(authorization: String): Response<AnalyticsDto> =
            Response.success(AnalyticsDto())

        override suspend fun getModelPerformance(authorization: String): Response<ModelPerformanceDto> =
            Response.success(ModelPerformanceDto(modelVersion = "1.2.0"))
    }

    @Test
    fun missingFirebaseToken_emitsUnauthorizedWithoutCallingNetwork() = runBlocking {
        var networkCalled = false
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                networkCalled = true
                return super.getPredictRisk(authorization)
            }
        }
        val repo = MarketRepositoryImpl(
            cacheStore = FakeCacheStore(),
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { true },
            authTokenProvider = FakeTokenProvider(initial = null),
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        val last = states.last() as UiState.Error
        assertEquals(ErrorType.UNAUTHORIZED, last.type)
        assertNull(last.cachedData)
        assertEquals(false, networkCalled)
    }

    @Test
    fun expiredToken401_refreshesOnceAndRetriesWithNewBearerToken() = runBlocking {
        val seenHeaders = mutableListOf<String>()
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                seenHeaders.add(authorization)
                return if (authorization == "Bearer expired-tok") {
                    Response.error(
                        401,
                        """{"detail":{"message":"expired","code":"token_expired"}}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                } else {
                    super.getPredictRisk(authorization)
                }
            }
        }
        val tokenProvider = FakeTokenProvider(initial = "expired-tok", refreshed = "fresh-tok")
        val repo = MarketRepositoryImpl(
            cacheStore = FakeCacheStore(),
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { true },
            authTokenProvider = tokenProvider,
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        assertTrue(states.last() is UiState.Success)
        assertEquals(1, tokenProvider.forceRefreshCalls)
        assertEquals(listOf("Bearer expired-tok", "Bearer fresh-tok"), seenHeaders)
    }

    @Test
    fun persistent401_clearsCachedExposureAndEmitsUnauthorized() = runBlocking {
        val cache = FakeCacheStore()
        cache.saveCache(
            LocalCacheManager.KEY_CACHE_RISK,
            Gson().toJson(RiskDto(riskProbability = 19.0f, timestamp = "2026-12-10"))
        )
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                return Response.error(
                    401,
                    """{"detail":"Session expired"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
        }
        val repo = MarketRepositoryImpl(
            cacheStore = cache,
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { true },
            authTokenProvider = FakeTokenProvider(initial = "tok1", refreshed = "tok2"),
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        val last = states.last() as UiState.Error
        assertEquals(ErrorType.UNAUTHORIZED, last.type)
        assertNull(last.cachedData)
    }

    @Test
    fun forbidden403_emitsForbiddenError() = runBlocking {
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                return Response.error(
                    403,
                    """{"detail":{"message":"Account disabled","code":"account_disabled"}}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
        }
        val repo = MarketRepositoryImpl(
            cacheStore = FakeCacheStore(),
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { true },
            authTokenProvider = FakeTokenProvider(initial = "valid-tok"),
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        val last = states.last() as UiState.Error
        assertEquals(ErrorType.FORBIDDEN, last.type)
        assertEquals("Account disabled", last.message)
    }

    @Test
    fun liveModeOffline_doesNotFabricatePortfolioSimulation() = runBlocking {
        val repo = MarketRepositoryImpl(
            cacheStore = FakeCacheStore(),
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { false },
            authTokenProvider = FakeTokenProvider(initial = "valid-tok"),
            apiServiceFactory = { StubApiService() }
        )

        val states = repo.simulatePortfolioRecommendation(60.0, 20.0, 20.0).toList()
        val last = states.last() as UiState.Error
        assertEquals(ErrorType.NO_INTERNET, last.type)
    }

    @Test
    fun demoMode_ignoresLiveCacheAndDoesNotHitNetwork() = runBlocking {
        val cache = FakeCacheStore()
        cache.saveCache(
            LocalCacheManager.KEY_CACHE_RISK,
            Gson().toJson(RiskDto(riskProbability = 99.0f, timestamp = "live-cache"))
        )
        var networkCalled = false
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                networkCalled = true
                return super.getPredictRisk(authorization)
            }
        }
        val repo = MarketRepositoryImpl(
            cacheStore = cache,
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { true },
            isOnline = { true },
            authTokenProvider = FakeTokenProvider(initial = null),
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        val last = states.last() as UiState.Success
        assertEquals(34.2f, last.data.probability, 0.01f)
        assertEquals(false, networkCalled)
    }

    @Test
    fun backend503_surfacesDetailedFreshnessFailureReason() = runBlocking {
        val api = object : StubApiService() {
            override suspend fun getPredictRisk(authorization: String): Response<RiskDto> {
                return Response.error(
                    503,
                    """{"detail":"Live Yahoo Finance bars are stale beyond 7 days.","code":"market_data_unavailable"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
        }
        val repo = MarketRepositoryImpl(
            cacheStore = FakeCacheStore(),
            readBaseUrl = { "https://api.marketmind.example/" },
            readDemoMode = { false },
            isOnline = { true },
            authTokenProvider = FakeTokenProvider(initial = "valid-tok"),
            apiServiceFactory = { api }
        )

        val states = repo.getRiskData().toList()
        val last = states.last() as UiState.Error
        assertEquals(ErrorType.BACKEND_UNAVAILABLE, last.type)
        assertTrue(last.message.contains("stale beyond 7 days"))
    }
}
