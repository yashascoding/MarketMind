package com.example.marketmind

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.marketmind.databinding.ActivityMainBinding
import com.example.marketmind.domain.model.MarketAsset
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.components.AssetDetailModalSheet
import com.example.marketmind.ui.components.FloatingGlassDock
import com.example.marketmind.ui.components.RegimeMeshBackground
import com.example.marketmind.ui.components.SharedTopChrome
import com.example.marketmind.ui.theme.MarketMindComposeTheme

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val telemetryViewModel: AppTelemetryViewModel by viewModels()

    private var currentDestinationId by mutableIntStateOf(R.id.navigation_auth)
    private var selectedTickerAsset by mutableStateOf<MarketAsset?>(null)

    private val primaryTabIds = setOf(
        R.id.navigation_dashboard,
        R.id.navigation_portfolio,
        R.id.navigation_analytics,
        R.id.navigation_model_lab
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        navController.addOnDestinationChangedListener { _, destination, _ ->
            currentDestinationId = destination.id
            val showPrimaryChrome = destination.id in primaryTabIds
            binding.composeTopChrome.visibility = if (showPrimaryChrome) View.VISIBLE else View.GONE
            binding.composeBottomDock.visibility = if (showPrimaryChrome) View.VISIBLE else View.GONE
        }

        // Layer 1: Continuous living ambient mesh backdrop
        binding.composeMeshBg.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by telemetryViewModel.themeMode.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()
                val currency by telemetryViewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by telemetryViewModel.reducedMotionOverride.collectAsStateWithLifecycle()

                LaunchedEffect(themeMode) {
                    val darkMode = themeMode != "light"
                    enableEdgeToEdge(
                        statusBarStyle = if (darkMode) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (darkMode) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        }
                    )
                }

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    RegimeMeshBackground()
                }
            }
        }

        // Layer 2: Persistent Top Header + Auto-Scrolling Ticker Strip
        binding.composeTopChrome.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by telemetryViewModel.themeMode.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()
                val currency by telemetryViewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by telemetryViewModel.reducedMotionOverride.collectAsStateWithLifecycle()
                val isOnline by telemetryViewModel.isOnline.collectAsStateWithLifecycle()
                val isDemoMode by telemetryViewModel.demoMode.collectAsStateWithLifecycle()
                val unreadAlerts by telemetryViewModel.unreadAlertCount.collectAsStateWithLifecycle()
                val tickerAssets by telemetryViewModel.tickerAssets.collectAsStateWithLifecycle()

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    SharedTopChrome(
                        mood = mood,
                        isOnline = isOnline,
                        isDemoMode = isDemoMode,
                        unreadAlerts = unreadAlerts,
                        tickerAssets = tickerAssets,
                        onAlertsClick = { navigateOverlay(navController, R.id.navigation_alerts) },
                        onSettingsClick = { navigateOverlay(navController, R.id.navigation_settings) },
                        onThemeToggleClick = { telemetryViewModel.toggleThemeMode() },
                        onTickerAssetClick = { asset -> selectedTickerAsset = asset }
                    )
                }
            }
        }

        // Layer 3: Floating Frosted-Glass Bottom Pill Dock + Ticker Asset Modal Sheet
        binding.composeBottomDock.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by telemetryViewModel.themeMode.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()
                val currency by telemetryViewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by telemetryViewModel.reducedMotionOverride.collectAsStateWithLifecycle()
                val authError by telemetryViewModel.authRequiredError.collectAsStateWithLifecycle()
                val isDemoMode by telemetryViewModel.demoMode.collectAsStateWithLifecycle()

                LaunchedEffect(authError, isDemoMode, currentDestinationId) {
                    if (!authError.isNullOrBlank() && !isDemoMode && currentDestinationId != R.id.navigation_auth) {
                        Toast.makeText(this@MainActivity, authError, Toast.LENGTH_LONG).show()
                        telemetryViewModel.clearAuthError()
                        val options = NavOptions.Builder()
                            .setPopUpTo(R.id.navigation_dashboard, true)
                            .setLaunchSingleTop(true)
                            .build()
                        navController.navigate(R.id.navigation_auth, null, options)
                    }
                }

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    FloatingGlassDock(
                        selectedDestinationId = currentDestinationId,
                        onDestinationSelected = { destId -> navigateTab(navController, destId) }
                    )

                    selectedTickerAsset?.let { asset ->
                        AssetDetailModalSheet(
                            asset = asset,
                            onDismiss = { selectedTickerAsset = null }
                        )
                    }
                }
            }
        }
    }

    private fun navigateTab(navController: NavController, destinationId: Int) {
        if (navController.currentDestination?.id == destinationId) return
        val options = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setEnterAnim(R.anim.nav_enter)
            .setExitAnim(R.anim.nav_exit)
            .setPopEnterAnim(R.anim.nav_pop_enter)
            .setPopExitAnim(R.anim.nav_pop_exit)
            .setPopUpTo(R.id.navigation_dashboard, false, true)
            .build()
        navController.navigate(destinationId, null, options)
    }

    private fun navigateOverlay(navController: NavController, destinationId: Int) {
        if (navController.currentDestination?.id == destinationId) return
        val options = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setEnterAnim(R.anim.nav_enter)
            .setExitAnim(R.anim.nav_exit)
            .setPopEnterAnim(R.anim.nav_pop_enter)
            .setPopExitAnim(R.anim.nav_pop_exit)
            .build()
        navController.navigate(destinationId, null, options)
    }
}
