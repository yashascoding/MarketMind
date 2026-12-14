package com.example.marketmind.data.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDataStoreTest {

    @Test
    fun resolveBaseUrl_usesUsbForwardingForPhysicalDebugDevice() {
        assertEquals(
            SettingsDataStore.USB_REVERSED_BASE_URL,
            SettingsDataStore.resolveBaseUrl(
                savedUrl = SettingsDataStore.DEFAULT_BASE_URL,
                isDebuggable = true,
                isEmulator = false
            )
        )
    }

    @Test
    fun resolveBaseUrl_keepsEmulatorDefaultOnEmulator() {
        assertEquals(
            SettingsDataStore.DEFAULT_BASE_URL,
            SettingsDataStore.resolveBaseUrl(
                savedUrl = SettingsDataStore.DEFAULT_BASE_URL,
                isDebuggable = true,
                isEmulator = true
            )
        )
    }

    @Test
    fun resolveBaseUrl_preservesCustomUrl() {
        val customUrl = "https://api.marketmind.example/"
        assertEquals(
            customUrl,
            SettingsDataStore.resolveBaseUrl(
                savedUrl = customUrl,
                isDebuggable = true,
                isEmulator = false
            )
        )
    }

    @Test
    fun validateBackendUrl_rejectsRemoteCleartextAndNonDebugHttp() {
        val (debugRemoteHttpValid, _) = SettingsDataStore.validateBackendUrl(
            "http://api.example.com:8000/",
            isDebuggable = true
        )
        assertFalse(debugRemoteHttpValid)

        val (releaseLocalHttpValid, _) = SettingsDataStore.validateBackendUrl(
            "http://10.0.2.2:8000/",
            isDebuggable = false
        )
        assertFalse(releaseLocalHttpValid)

        val (debugLocalHttpValid, _) = SettingsDataStore.validateBackendUrl(
            "http://10.0.2.2:8000/",
            isDebuggable = true
        )
        assertTrue(debugLocalHttpValid)

        val (releaseHttpsValid, _) = SettingsDataStore.validateBackendUrl(
            "https://api.marketmind.example/",
            isDebuggable = false
        )
        assertTrue(releaseHttpsValid)
    }
}
