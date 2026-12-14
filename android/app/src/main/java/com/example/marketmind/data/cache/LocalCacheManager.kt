package com.example.marketmind.data.cache

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

val Context.cacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "marketmind_cache")

interface CacheStore {
    suspend fun saveCache(key: Preferences.Key<String>, jsonString: String)
    suspend fun getCache(key: Preferences.Key<String>): String?
    suspend fun clearAll()
}

class LocalCacheManager(private val context: Context) : CacheStore {

    companion object {
        val KEY_CACHE_RISK = stringPreferencesKey("cache_risk_json")
        val KEY_CACHE_REGIME = stringPreferencesKey("cache_regime_json")
        val KEY_CACHE_PORTFOLIO = stringPreferencesKey("cache_portfolio_json")
        val KEY_CACHE_OVERVIEW = stringPreferencesKey("cache_overview_json")
        val KEY_CACHE_ANALYTICS = stringPreferencesKey("cache_analytics_json")
        val KEY_CACHE_MODEL_PERF = stringPreferencesKey("cache_model_perf_json")
        val KEY_CACHE_DATA_STATUS = stringPreferencesKey("cache_data_status_json")
    }

    override suspend fun saveCache(key: Preferences.Key<String>, jsonString: String) {
        context.cacheDataStore.edit { preferences ->
            preferences[key] = jsonString
        }
    }

    override suspend fun getCache(key: Preferences.Key<String>): String? {
        return context.cacheDataStore.data.map { preferences ->
            preferences[key]
        }.firstOrNull()
    }

    override suspend fun clearAll() {
        context.cacheDataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
