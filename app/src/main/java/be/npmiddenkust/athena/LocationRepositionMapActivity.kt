package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.reposition.RepositionBaseMapLayer
import be.npmiddenkust.athena.feature.reposition.RepositionMapScreen
import be.npmiddenkust.athena.feature.reposition.RepositionMode
import be.npmiddenkust.athena.feature.reposition.RepositionUiEvent
import be.npmiddenkust.athena.feature.reposition.RepositionViewModel
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Dunne Android-host voor de interactieve kaart-editor ([RepositionMapScreen]).
 */
class LocationRepositionMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MODE = "be.npmiddenkust.athena.EXTRA_REPOSITION_MODE"
        const val EXTRA_OBSERVATION_ID = "be.npmiddenkust.athena.EXTRA_OBSERVATION_ID"
        const val EXTRA_STATION_VISIT_ID = "be.npmiddenkust.athena.EXTRA_STATION_VISIT_ID"

        const val MODE_REPOSITION_OWLS = "MODE_REPOSITION_OWLS"
        const val MODE_REPOSITION_STATION = "MODE_REPOSITION_STATION"

        fun createRepositionOwlsIntent(context: Context, observationId: String): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_OWLS)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createRepositionStationForObservationIntent(context: Context, observationId: String): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_STATION)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createRepositionStationForVisitIntent(context: Context, stationVisitId: String): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_STATION)
                .putExtra(EXTRA_STATION_VISIT_ID, stationVisitId)
    }

    private val viewModel: RepositionViewModel by viewModels {
        val mode = if (intent.getStringExtra(EXTRA_MODE) == MODE_REPOSITION_STATION) {
            RepositionMode.STATION
        } else {
            RepositionMode.OWLS
        }
        val obsId = intent.getStringExtra(EXTRA_OBSERVATION_ID)?.trim().orEmpty()
        val svId = intent.getStringExtra(EXTRA_STATION_VISIT_ID)?.trim().orEmpty()
        val (initialLayer, initialRed) = when (NightVisionHelper.resolveActiveMode(this)) {
            NightVisionHelper.MapThemeMode.RED_LIGHT -> RepositionBaseMapLayer.DARK to true
            NightVisionHelper.MapThemeMode.DARK -> RepositionBaseMapLayer.DARK to false
            NightVisionHelper.MapThemeMode.DAY -> RepositionBaseMapLayer.SATELLITE to false
        }
        val subGridStyle = MapSubGridLineStyle.fromConfigString(getString(R.string.map_subgrid_500m_line_style))
        val appContext = applicationContext
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SurveyDatabaseProvider.database(appContext)
                val fieldVisitRepo = FieldSurveyVisitRepository(db)
                val roundRepo = SurveyRoundStore.repository(appContext)
                return RepositionViewModel(
                    mode = mode,
                    observationId = obsId,
                    stationVisitId = svId,
                    surveyDao = db.surveyDao(),
                    observationBatchRepository = ObservationBatchRepository(db, fieldVisitRepo, roundRepo),
                    initialBaseLayer = initialLayer,
                    initialRedLightEnabled = initialRed,
                    subGridLineStyle = subGridStyle,
                    onPersistNightVisionChoice = { layer, isRed ->
                        val target = when {
                            isRed -> NightVisionHelper.MapThemeMode.RED_LIGHT
                            layer == RepositionBaseMapLayer.DARK -> NightVisionHelper.MapThemeMode.DARK
                            else -> NightVisionHelper.MapThemeMode.DAY
                        }
                        NightVisionHelper.setUserSelectedMode(appContext, target)
                    },
                    onResolveFallbackAfterDisablingRedLight = {
                        if (NightVisionHelper.resolveModeAfterDisablingRedLight(appContext) ==
                            NightVisionHelper.MapThemeMode.DARK
                        ) {
                            RepositionBaseMapLayer.DARK
                        } else {
                            RepositionBaseMapLayer.TOPO
                        }
                    },
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        OfflineMapCacheManager.applyConfigurationDefaults(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(applicationContext) }

        val obsId = intent.getStringExtra(EXTRA_OBSERVATION_ID)?.trim().orEmpty()
        val svId = intent.getStringExtra(EXTRA_STATION_VISIT_ID)?.trim().orEmpty()
        if (obsId.isEmpty() && svId.isEmpty()) {
            Toast.makeText(this, getString(R.string.reposition_record_not_found), Toast.LENGTH_LONG).show()
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = viewModel.onExitRequested()
        })

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isRedLightEnabled) {
                NightVisionHelper.applyWindowNightDimming(window, uiState.isRedLightEnabled, includeRedScrim = false)
            }
            LaunchedEffect(Unit) { viewModel.events.collect(::handleEvent) }
            AthenaGlassTheme(nightVisionMode = uiState.nightVisionMode) {
                RepositionMapScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onExitRequested,
                    onSelectBaseLayer = viewModel::onSelectBaseLayer,
                    onToggleRedLight = viewModel::onToggleRedLight,
                    onRecenterClick = viewModel::onRecenterClick,
                    onMapTap = viewModel::onMapTap,
                    onMarkerClick = viewModel::onMarkerClick,
                    onCameraChanged = viewModel::onCameraChanged,
                    onSelectOwl = { id -> viewModel.onSelectOwl(id, panToOwl = true) },
                    onResetSelectedClick = viewModel::onResetSelectedClick,
                    onResetAllClick = viewModel::onResetAllClick,
                    onProvisionalConfirmClick = viewModel::onProvisionalConfirmClick,
                    onStationScopeChanged = viewModel::onStationScopeChanged,
                    onFinalConfirmApplyClick = viewModel::onFinalConfirmApplyClick,
                    onDismissDialog = viewModel::onDismissDialog,
                    onConfirmDiscard = viewModel::onConfirmDiscard,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NightVisionHelper.applyWindowNightDimming(window, viewModel.uiState.value.isRedLightEnabled, includeRedScrim = false)
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun handleEvent(event: RepositionUiEvent) {
        when (event) {
            RepositionUiEvent.CloseCancelled -> finish()
            is RepositionUiEvent.SavedAndClose -> {
                Toast.makeText(this, event.message, Toast.LENGTH_SHORT).show()
                setResult(RESULT_OK)
                finish()
            }
            is RepositionUiEvent.ShowErrorAndClose -> {
                Toast.makeText(this, event.message, Toast.LENGTH_LONG).show()
                finish()
            }
            is RepositionUiEvent.ShowMessage ->
                Toast.makeText(this, event.message, Toast.LENGTH_LONG).show()
        }
    }
}
