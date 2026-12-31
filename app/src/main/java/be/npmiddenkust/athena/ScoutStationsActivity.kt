package be.npmiddenkust.athena

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import be.npmiddenkust.athena.data.PlannedStationRepository
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.scout.ScoutStationsScreen
import be.npmiddenkust.athena.feature.scout.ScoutStationsViewModel
import be.npmiddenkust.athena.feature.scout.ScoutUiEvent
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.platform.AndroidLocationAndCompassProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Dunne Compose-host Activity voor de Verkenningsmodus ([ScoutStationsScreen]):
 * laat gebruikers vooraf (tijdens een plaatsbezoek of vanaf satellietbeeld) afspeelpunten
 * uitzetten op een niet-roterende kaart met live GPS-volgmodus en fysiek versleepbare pin.
 */
class ScoutStationsActivity : AppCompatActivity() {

    private val viewModel: ScoutStationsViewModel by viewModels {
        val appContext = applicationContext
        val initialMode = resolveComposeNightMode()
        val subGridStyle = MapSubGridLineStyle.fromConfigString(
            getString(R.string.map_subgrid_500m_line_style),
        )
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SurveyDatabaseProvider.database(appContext)
                return ScoutStationsViewModel(
                    plannedStationRepository = PlannedStationRepository(db),
                    surveyDao = db.surveyDao(),
                    userProfileRepository = UserProfileStore.repository(appContext),
                    locationAndCompassProvider = AndroidLocationAndCompassProvider(appContext),
                    initialNightVisionMode = initialMode,
                    subGridLineStyle = subGridStyle,
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                ) as T
            }
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            viewModel.onLocationPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        SurveyDatabaseProvider.ensureOpen()
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(appContext) }

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            LaunchedEffect(uiState.isRedLightEnabled) {
                NightVisionHelper.applyWindowNightDimming(
                    window = window,
                    redLightEnabled = uiState.isRedLightEnabled,
                    includeRedScrim = false,
                )
            }

            LaunchedEffect(viewModel) {
                viewModel.events.collect(::handleEvent)
            }

            BackHandler(
                enabled = uiState.draftPin != null ||
                    uiState.selectedStationId != null ||
                    uiState.showCoverageDialog ||
                    uiState.pendingDeleteStation != null,
            ) {
                viewModel.onBackClick()
            }

            val themeMode = if (uiState.isRedLightEnabled) NightVisionMode.RED_LIGHT else NightVisionMode.DAY
            AthenaGlassTheme(nightVisionMode = themeMode) {
                ScoutStationsScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onBackClick,
                    onCycleMapLayerClick = viewModel::onCycleMapLayerClick,
                    onToggleCoverageDialog = viewModel::onToggleCoverageDialog,
                    onDismissCoverageDialog = viewModel::onDismissCoverageDialog,
                    onJumpToQuadrant = viewModel::onJumpToQuadrant,
                    onToggleFollowGpsClick = viewModel::onToggleFollowGpsClick,
                    onUserMapGesture = viewModel::onUserMapGesture,
                    onCameraChanged = viewModel::onCameraChanged,
                    onMapTap = viewModel::onMapTap,
                    onMapLongPress = viewModel::onMapLongPress,
                    onMarkerClick = viewModel::onMarkerClick,
                    onMarkCurrentLocationClick = viewModel::onMarkCurrentLocationClick,
                    onDraftPinGrabbed = viewModel::onDraftPinGrabbed,
                    onDraftPinDragged = viewModel::onDraftPinDragged,
                    onDraftPinReleased = viewModel::onDraftPinReleased,
                    onResetDraftToGpsClick = viewModel::onResetDraftToGpsClick,
                    onCancelDraftClick = viewModel::onCancelDraftClick,
                    onConfirmSaveDraftClick = viewModel::onConfirmSaveDraftClick,
                    onStartMoveSelectedStationClick = viewModel::onStartMoveSelectedStationClick,
                    onRequestDeleteSelectedStationClick = viewModel::onRequestDeleteSelectedStationClick,
                    onDismissSelectedStation = viewModel::onDismissSelectedStation,
                    onConfirmDeleteStationClick = viewModel::onConfirmDeleteStationClick,
                    onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostResumed()
    }

    override fun onPause() {
        viewModel.onHostPaused()
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun handleEvent(event: ScoutUiEvent) {
        if (isFinishing || isDestroyed) return
        when (event) {
            ScoutUiEvent.NavigateBack -> finish()
            ScoutUiEvent.RequestLocationPermission -> {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
            ScoutUiEvent.HapticGrab -> performHaptic(HapticFeedbackConstants.LONG_PRESS)
            ScoutUiEvent.HapticQuadrantCrossed -> performHaptic(HapticFeedbackConstants.CLOCK_TICK)
            ScoutUiEvent.HapticHistoricalSnap -> performHaptic(HapticFeedbackConstants.KEYBOARD_TAP)
            ScoutUiEvent.HapticSaved -> performHaptic(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                },
            )
            is ScoutUiEvent.ShowMessage -> {
                Toast.makeText(
                    this,
                    event.message,
                    if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun performHaptic(constant: Int) {
        window?.decorView?.performHapticFeedback(constant)
    }

    private fun resolveComposeNightMode(): NightVisionMode =
        when (NightVisionHelper.resolveActiveMode(this)) {
            NightVisionHelper.MapThemeMode.DAY -> NightVisionMode.DAY
            NightVisionHelper.MapThemeMode.DARK -> NightVisionMode.DARK
            NightVisionHelper.MapThemeMode.RED_LIGHT -> NightVisionMode.RED_LIGHT
        }
}
