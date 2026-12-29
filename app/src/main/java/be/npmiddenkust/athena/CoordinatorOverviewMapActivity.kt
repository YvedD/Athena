package be.npmiddenkust.athena

import android.os.Bundle
import android.widget.Toast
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
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.coordinator.CoordinatorMapLayerStyle
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewScreen
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewUiEvent
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Dunne Android-host voor de Coördinator-Totaalkaart ([CoordinatorOverviewScreen]). */
class CoordinatorOverviewMapActivity : AppCompatActivity() {

    private val viewModel: CoordinatorOverviewViewModel by viewModels {
        val ctx = applicationContext
        val layer = if (NightVisionHelper.resolveActiveMode(this) == NightVisionHelper.MapThemeMode.DAY) {
            CoordinatorMapLayerStyle.TOPO
        } else CoordinatorMapLayerStyle.DARK
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SurveyDatabaseProvider.database(ctx)
                return CoordinatorOverviewViewModel(db.coordinatorDao(), db.surveyDao(), UserProfileStore.repository(ctx), layer) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        OfflineMapCacheManager.applyConfigurationDefaults(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(applicationContext) }
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(Unit) {
                viewModel.events.collect { if (it is CoordinatorOverviewUiEvent.ShowMessage) Toast.makeText(this@CoordinatorOverviewMapActivity, it.message, Toast.LENGTH_SHORT).show() }
            }
            AthenaGlassTheme {
                CoordinatorOverviewScreen(
                    uiState = uiState,
                    onBackClick = ::finish,
                    onToggleFilterPanel = viewModel::onToggleFilterPanel,
                    onFitToBoundsClick = viewModel::onFitToBoundsClick,
                    onSelectLayerStyle = viewModel::onSelectLayerStyle,
                    onSelectYear = viewModel::onSelectYear,
                    onSelectObserver = viewModel::onSelectObserver,
                    onSelectRound = viewModel::onSelectRound,
                    onToggleOwnSurveys = viewModel::onToggleOwnSurveys,
                    onToggleStations = viewModel::onToggleStations,
                    onToggleArrows = viewModel::onToggleArrows,
                    onMapTap = viewModel::onMapTap,
                    onCameraChanged = viewModel::onCameraChanged,
                    onViewportSizeChanged = viewModel::onViewportSizeChanged,
                    onPopupPrevClick = { viewModel.onPopupStep(-1) },
                    onPopupNextClick = { viewModel.onPopupStep(+1) },
                    onDismissPopup = viewModel::onDismissPopup,
                )
            }
        }
    }

    override fun onResume() { super.onResume(); viewModel.refreshIfDataChanged() }
    override fun onPause() { NightVisionHelper.applyWindowNightDimming(window, redLightEnabled = false); super.onPause() }
}
