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
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerEvent
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerScreen
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerViewModel
import be.npmiddenkust.athena.platform.AndroidLocationAndCompassProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UtmBlockPickerMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SELECTED_UTM_BLOCKS = "be.npmiddenkust.athena.SELECTED_UTM_BLOCKS"
        const val EXTRA_HOME_LATITUDE = "be.npmiddenkust.athena.HOME_LATITUDE"
        const val EXTRA_HOME_LONGITUDE = "be.npmiddenkust.athena.HOME_LONGITUDE"
    }

    private val viewModel: UtmBlockPickerViewModel by viewModels {
        val initialSelected = intent.getStringArrayListExtra(EXTRA_SELECTED_UTM_BLOCKS).orEmpty()
        val homeLat = intent.getDoubleExtra(EXTRA_HOME_LATITUDE, Double.NaN)
        val homeLon = intent.getDoubleExtra(EXTRA_HOME_LONGITUDE, Double.NaN)
        val homePoint = if (homeLat.isFinite() && homeLon.isFinite()) {
            GeoCoordinate(homeLat, homeLon)
        } else {
            null
        }
        val initialRed = NightVisionHelper.resolveActiveMode(this) == NightVisionHelper.MapThemeMode.RED_LIGHT
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                UtmBlockPickerViewModel(
                    locationProvider = AndroidLocationAndCompassProvider(applicationContext),
                    initialSelectedBlocks = initialSelected,
                    initialHomePoint = homePoint,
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
                UtmBlockPickerScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onBackClick,
                    onMapTap = viewModel::onMapTap,
                    onCameraChanged = viewModel::onCameraChanged,
                    onSelectBaseLayer = viewModel::onSelectBaseLayer,
                    onToggleRedLight = viewModel::onToggleRedLight,
                    onMyLocationClick = viewModel::onMyLocationClick,
                    onFocusSelectedBlock = viewModel::onFocusSelectedBlock,
                    onRemoveSelectedBlock = viewModel::onRemoveSelectedBlock,
                    onConfirmPendingBlock = viewModel::onConfirmPendingBlock,
                    onDismissPendingBlock = viewModel::onDismissPendingBlock,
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

    private fun handleEvent(event: UtmBlockPickerEvent) {
        when (event) {
            UtmBlockPickerEvent.NavigateBack -> finish()
            UtmBlockPickerEvent.RequestLocationPermission -> locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            is UtmBlockPickerEvent.FinishWithSelectedBlocks -> {
                setResult(
                    RESULT_OK,
                    Intent().putStringArrayListExtra(
                        EXTRA_SELECTED_UTM_BLOCKS,
                        ArrayList(event.selectedCodes),
                    ),
                )
                finish()
            }
            is UtmBlockPickerEvent.ShowMessage ->
                Toast.makeText(this, event.message, Toast.LENGTH_SHORT).show()
        }
    }
}
