package be.npmiddenkust.athena

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.navigation.NavigationEvent
import be.npmiddenkust.athena.feature.navigation.NavigationScreen
import be.npmiddenkust.athena.feature.navigation.NavigationTargetSpec
import be.npmiddenkust.athena.feature.navigation.NavigationViewModel
import be.npmiddenkust.athena.platform.AndroidLocationAndCompassProvider
import be.npmiddenkust.athena.platform.AndroidTtsSpeakerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NavigationActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MODE = "navigation_mode"
        const val EXTRA_TARGET_LATITUDES = "navigation_target_latitudes"
        const val EXTRA_TARGET_LONGITUDES = "navigation_target_longitudes"
        const val EXTRA_TARGET_LABELS = "navigation_target_labels"
    }

    private var navViewModel: NavigationViewModel? = null

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            navViewModel?.onLocationPermissionResult(granted)
            if (granted && !hasEnabledLocationProvider()) {
                navViewModel?.onLocationServicesUnavailable()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(appContext) }

        val parsed = parseNavConfiguration()
        if (parsed == null) {
            Toast.makeText(this, getString(R.string.nav_invalid_points), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val (routeMode, targets) = parsed
        val vm = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    NavigationViewModel(
                        routeMode = routeMode,
                        targets = targets,
                        locationProvider = AndroidLocationAndCompassProvider(appContext),
                        ttsSpeaker = AndroidTtsSpeakerController(appContext),
                        initialNightVisionMode = resolveComposeNightMode(),
                        loadCachedRoutePolyline = {
                            OfflineMapCacheManager.loadCachedRoutePolyline(appContext).map {
                                GeoCoordinate(it.latitude, it.longitude)
                            }
                        },
                    ) as T
            },
        )[NavigationViewModel::class.java]
        navViewModel = vm
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val uiState by vm.uiState.collectAsState()
            LaunchedEffect(uiState.isRedLightEnabled) {
                NightVisionHelper.applyWindowNightDimming(
                    window = window,
                    redLightEnabled = uiState.isRedLightEnabled,
                    includeRedScrim = false,
                )
            }
            LaunchedEffect(Unit) {
                vm.events.collect(::handleEvent)
            }
            AthenaGlassTheme(nightVisionMode = uiState.nightVisionMode) {
                NavigationScreen(
                    uiState = uiState,
                    onToggleRedLightClick = vm::onToggleRedLightClick,
                    onCameraZoomChanged = vm::onCameraZoomChanged,
                    onSkipToNextStationClick = vm::onSkipToNextStationClick,
                    onCloseNavigationClick = vm::onCloseNavigationClick,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val mode = resolveComposeNightMode()
        navViewModel?.onHostResumed(mode)
        if (DeviceLocationHelper.hasLocationPermission(this) && !hasEnabledLocationProvider()) {
            navViewModel?.onLocationServicesUnavailable()
        }
        NightVisionHelper.applyWindowNightDimming(
            window = window,
            redLightEnabled = mode == NightVisionMode.RED_LIGHT,
            includeRedScrim = false,
        )
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        navViewModel?.onHostPaused()
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    private fun handleEvent(event: NavigationEvent) {
        when (event) {
            NavigationEvent.RequestLocationPermission -> locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            is NavigationEvent.SetRedLightPreference -> {
                val nextMode = if (event.enabled) {
                    NightVisionHelper.MapThemeMode.RED_LIGHT
                } else {
                    NightVisionHelper.resolveModeAfterDisablingRedLight(this)
                }
                NightVisionHelper.setUserSelectedMode(this, nextMode)
                navViewModel?.syncNightVisionMode(resolveComposeNightMode())
            }
            NavigationEvent.CloseToStartScreen -> {
                startActivity(
                    Intent(this, StartActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    },
                )
                finish()
            }
            is NavigationEvent.ShowMessage ->
                Toast.makeText(this, event.message, if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        }
    }

    private fun parseNavConfiguration(): Pair<RouteMode, List<NavigationTargetSpec>>? {
        val lats = intent.getDoubleArrayExtra(EXTRA_TARGET_LATITUDES) ?: return null
        val lons = intent.getDoubleArrayExtra(EXTRA_TARGET_LONGITUDES) ?: return null
        val labels = intent.getStringArrayListExtra(EXTRA_TARGET_LABELS) ?: return null
        return NavigationViewModel.parseConfiguration(
            modeName = intent.getStringExtra(EXTRA_MODE).orEmpty(),
            latitudes = lats.toList(),
            longitudes = lons.toList(),
            labels = labels,
        )
    }

    private fun hasEnabledLocationProvider(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    private fun resolveComposeNightMode(): NightVisionMode =
        when (NightVisionHelper.resolveActiveMode(this)) {
            NightVisionHelper.MapThemeMode.DAY -> NightVisionMode.DAY
            NightVisionHelper.MapThemeMode.DARK -> NightVisionMode.DARK
            NightVisionHelper.MapThemeMode.RED_LIGHT -> NightVisionMode.RED_LIGHT
        }
}
