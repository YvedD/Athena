package be.npmiddenkust.athena

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerEvent
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerScreen
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerViewModel
import be.npmiddenkust.athena.platform.AndroidLocationAndCompassProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class HomeLocationPickerMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_LATITUDE = "be.npmiddenkust.athena.HOME_PICK_INIT_LAT"
        const val EXTRA_INITIAL_LONGITUDE = "be.npmiddenkust.athena.HOME_PICK_INIT_LON"
        const val EXTRA_LATITUDE = "be.npmiddenkust.athena.HOME_PICK_LAT"
        const val EXTRA_LONGITUDE = "be.npmiddenkust.athena.HOME_PICK_LON"
        const val EXTRA_ADDRESS_LABEL = "be.npmiddenkust.athena.HOME_PICK_LABEL"
    }

    private val viewModel: HomeLocationPickerViewModel by viewModels {
        val initLat = intent.getDoubleExtra(EXTRA_INITIAL_LATITUDE, Double.NaN)
        val initLon = intent.getDoubleExtra(EXTRA_INITIAL_LONGITUDE, Double.NaN)
        val initialCoord = if (initLat.isFinite() && initLon.isFinite()) {
            GeoCoordinate(initLat, initLon)
        } else {
            null
        }
        val initialRed = NightVisionHelper.resolveActiveMode(this) == NightVisionHelper.MapThemeMode.RED_LIGHT
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeLocationPickerViewModel(
                    locationProvider = AndroidLocationAndCompassProvider(applicationContext),
                    initialPoint = initialCoord,
                    initialRedLightEnabled = initialRed,
                ) as T
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            viewModel.onLocationPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        OfflineMapCacheManager.applyConfigurationDefaults(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(applicationContext) }

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isRedLightEnabled) {
                NightVisionHelper.applyWindowNightDimming(
                    window = window,
                    redLightEnabled = uiState.isRedLightEnabled,
                    includeRedScrim = false,
                )
            }
            LaunchedEffect(Unit) {
                viewModel.events.collect(::handleEvent)
            }
            AthenaGlassTheme(nightVisionMode = uiState.nightVisionMode) {
                HomeLocationPickerScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onBackClick,
                    onMapTap = viewModel::onMapTap,
                    onSelectBaseLayer = viewModel::onSelectBaseLayer,
                    onToggleRedLight = viewModel::onToggleRedLight,
                    onUseCurrentGpsClick = viewModel::onUseCurrentGpsClick,
                    onSaveClick = viewModel::onSaveClick,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NightVisionHelper.applyWindowNightDimming(
            window = window,
            redLightEnabled = viewModel.uiState.value.isRedLightEnabled,
            includeRedScrim = false,
        )
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun handleEvent(event: HomeLocationPickerEvent) {
        when (event) {
            HomeLocationPickerEvent.NavigateBack -> finish()
            HomeLocationPickerEvent.RequestLocationPermission -> locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            is HomeLocationPickerEvent.FinishWithSelection -> {
                setResult(
                    RESULT_OK,
                    Intent().apply {
                        putExtra(EXTRA_LATITUDE, event.latitude)
                        putExtra(EXTRA_LONGITUDE, event.longitude)
                        putExtra(EXTRA_ADDRESS_LABEL, event.addressLabel)
                    },
                )
                finish()
            }
            is HomeLocationPickerEvent.ShowMessage ->
                Toast.makeText(this, event.message, Toast.LENGTH_SHORT).show()
        }
    }
}
