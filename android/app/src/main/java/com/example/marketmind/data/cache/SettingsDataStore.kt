package com.example.marketmind.data.cache

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "marketmind_settings")

class SettingsDataStore(private val context: Context) {

    companion object {
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8000/"
        const val USB_REVERSED_BASE_URL = "http://127.0.0.1:8000/"
        val KEY_BASE_URL = stringPreferencesKey("base_url")
        val KEY_AUTO_REFRESH = booleanPreferencesKey("auto_refresh")
        val KEY_DEMO_MODE = booleanPreferencesKey("demo_mode")
        val KEY_ALERT_THRESHOLD = floatPreferencesKey("risk_alert_threshold")
        val KEY_CAPITAL_INR = doublePreferencesKey("portfolio_capital_inr")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_CURRENCY_CODE = stringPreferencesKey("currency_code")
        val KEY_REDUCED_MOTION = booleanPreferencesKey("reduced_motion_override")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")

        internal fun validateBackendUrl(
            rawUrl: String,
            isDebuggable: Boolean
        ): Pair<Boolean, String?> {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) {
                return false to "Backend URL cannot be empty."
            }
            val parsed = try {
                java.net.URI(trimmed)
            } catch (_: Exception) {
                return false to "Enter a valid http(s):// URL."
            }
            val scheme = parsed.scheme?.lowercase() ?: ""
            val host = parsed.host?.lowercase() ?: ""
            if (host.isEmpty() || (scheme != "https" && scheme != "http")) {
                return false to "Backend URL must include http:// or https:// and a host."
            }
            val isLocalHost = host in setOf("10.0.2.2", "127.0.0.1", "localhost")
            if (scheme == "http" && (!isDebuggable || !isLocalHost)) {
                return false to if (!isDebuggable) {
                    "Production builds require https:// backend URLs."
                } else {
                    "Cleartext http:// is allowed only for local emulator/USB hosts (10.0.2.2, 127.0.0.1, localhost); use https:// for remote servers."
                }
            }
            return true to null
        }

        internal fun resolveBaseUrl(
            savedUrl: String?,
            isDebuggable: Boolean,
            isEmulator: Boolean
        ): String {
            val configuredUrl = savedUrl ?: DEFAULT_BASE_URL
            return if (
                isDebuggable &&
                !isEmulator &&
                configuredUrl.trimEnd('/') == DEFAULT_BASE_URL.trimEnd('/')
            ) {
                USB_REVERSED_BASE_URL
            } else {
                configuredUrl
            }
        }
    }

    val baseUrl: Flow<String> = context.settingsDataStore.data.map { preferences ->
        resolveBaseUrl(
            savedUrl = preferences[KEY_BASE_URL],
            isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            isEmulator = Build.FINGERPRINT.startsWith("generic") ||
                Build.MODEL.contains("Emulator", ignoreCase = true) ||
                Build.HARDWARE == "goldfish" ||
                Build.HARDWARE == "ranchu"
        )
    }

    val autoRefresh: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_AUTO_REFRESH] ?: false
    }

    val demoMode: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_DEMO_MODE] ?: false
    }

    val riskAlertThreshold: Flow<Float> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_ALERT_THRESHOLD] ?: 43.5f
    }

    val portfolioCapitalInr: Flow<Double> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_CAPITAL_INR] ?: 500_000.0
    }

    val themeMode: Flow<String> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_THEME_MODE] ?: "dark"
    }

    val currencyCode: Flow<String> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_CURRENCY_CODE] ?: "INR"
    }

    val reducedMotionOverride: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_REDUCED_MOTION] ?: false
    }

    val biometricEnabled: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        preferences[KEY_BIOMETRIC_ENABLED] ?: false
    }

    suspend fun saveBaseUrl(url: String) {
        context.settingsDataStore.edit { preferences ->
            val formatted = if (url.endsWith("/")) url else "$url/"
            preferences[KEY_BASE_URL] = formatted
        }
    }

    suspend fun saveAutoRefresh(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_AUTO_REFRESH] = enabled
        }
    }

    suspend fun saveDemoMode(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_DEMO_MODE] = enabled
        }
    }

    suspend fun saveRiskAlertThreshold(thresholdPct: Float) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_ALERT_THRESHOLD] = thresholdPct.coerceIn(10f, 95f)
        }
    }

    suspend fun savePortfolioCapitalInr(capitalInr: Double) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_CAPITAL_INR] = capitalInr.coerceAtLeast(10_000.0)
        }
    }

    suspend fun saveThemeMode(mode: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = if (mode in listOf("dark", "light", "system")) mode else "dark"
        }
    }

    suspend fun saveCurrencyCode(code: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_CURRENCY_CODE] = if (code == "USD") "USD" else "INR"
        }
    }

    suspend fun saveReducedMotionOverride(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_REDUCED_MOTION] = enabled
        }
    }

    suspend fun saveBiometricEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }
}