package be.npmiddenkust.athena

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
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
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.observations.list.ObservationsListScreen
import be.npmiddenkust.athena.feature.observations.list.ObservationsListStrings
import be.npmiddenkust.athena.feature.observations.list.ObservationsListUiEvent
import be.npmiddenkust.athena.feature.observations.list.ObservationsListViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Dunne Compose-host voor de Waarnemingenlijst ([ObservationsListScreen]).
 */
class ObservationsActivity : AppCompatActivity() {

    private val viewModel: ObservationsListViewModel by viewModels {
        val appContext = applicationContext
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SurveyDatabaseProvider.database(appContext)
                val profileRepo = UserProfileStore.repository(appContext)
                return ObservationsListViewModel(
                    surveyDao = db.surveyDao(),
                    observationBatchRepository = ObservationBatchRepository(
                        database = db,
                        fieldVisitRepository = FieldSurveyVisitRepository(db),
                        surveyRoundRepository = SurveyRoundStore.repository(appContext),
                    ),
                    exportCoordinator = SurveyExportCoordinator(
                        database = db,
                        userProfileRepository = profileRepo,
                        fileStorage = AthenaStorage.fileStorage(appContext),
                    ),
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                ) as T
            }
        }
    }

    private var pendingManualExport: SurveyExportPayload? = null

    private val createCsvDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.CSV.mimeType)) { uri ->
            savePendingManualExport(uri)
        }

    private val createGeoJsonDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.GEOJSON.mimeType)) { uri ->
            savePendingManualExport(uri)
        }

    private val observationManagerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.reload()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AthenaGlassTheme {
                val uiState by viewModel.uiState.collectAsState()

                LaunchedEffect(viewModel) {
                    viewModel.events.collect(::handleUiEvent)
                }

                ObservationsListScreen(
                    uiState = uiState,
                    showTopBarAndBackdrop = true,
                    onBackClick = ::finish,
                    onExportCsvClick = { viewModel.onExportClicked(SurveyExportFormat.CSV) },
                    onExportGeoJsonClick = { viewModel.onExportClicked(SurveyExportFormat.GEOJSON) },
                    onOpenAdministrationClick = viewModel::onOpenAdministrationClicked,
                    onFilterModeSelected = viewModel::onFilterModeSelected,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onYearFilterSelected = viewModel::onYearFilterSelected,
                    onRoundFilterSelected = viewModel::onRoundFilterSelected,
                    onUtmBlockFilterSelected = viewModel::onUtmBlockFilterSelected,
                    onClearAllFiltersClick = viewModel::onClearAllFilters,
                    onManageItemClick = viewModel::onManageItemClicked,
                    onRequestDeleteItemClick = viewModel::onRequestDeleteItem,
                    onConfirmDeleteClick = viewModel::onConfirmDelete,
                    onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ProjectDataJsonStore.syncAsync(this)
        viewModel.refreshIfChanged()
    }

    private fun handleUiEvent(event: ObservationsListUiEvent) {
        when (event) {
            is ObservationsListUiEvent.OpenObservationManager -> {
                observationManagerLauncher.launch(
                    ObservationManagerActivity.createObservationIntent(this, event.observationId),
                )
            }
            is ObservationsListUiEvent.OpenStationVisitManager -> {
                observationManagerLauncher.launch(
                    ObservationManagerActivity.createStationVisitIntent(this, event.stationVisitId),
                )
            }
            ObservationsListUiEvent.OpenAdministration -> {
                startActivity(Intent(this, AdministrationActivity::class.java))
            }
            is ObservationsListUiEvent.RequestManualExportSave -> {
                launchManualExportDestination(event.payload)
            }
            is ObservationsListUiEvent.ShowMessage -> {
                Toast.makeText(
                    this,
                    event.message,
                    if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun launchManualExportDestination(payload: SurveyExportPayload) {
        pendingManualExport = payload
        try {
            when (payload.format) {
                SurveyExportFormat.CSV -> createCsvDocumentLauncher.launch(payload.fileName)
                SurveyExportFormat.GEOJSON -> createGeoJsonDocumentLauncher.launch(payload.fileName)
            }
        } catch (_: ActivityNotFoundException) {
            pendingManualExport = null
            shareExportAsText(payload)
        }
    }

    private fun savePendingManualExport(uri: Uri?) {
        val payload = pendingManualExport
        pendingManualExport = null
        if (payload == null || uri == null) return
        val appContext = applicationContext
        val progressText = viewModel.uiState.value.progressForFormat(payload.format)
        viewModel.setExternalProgress(progressText)
        lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(appContext, uri, payload.content)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationsActivity,
                        ObservationsListStrings.manualSavedToast(payload.fileName),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatige export naar gekozen locatie mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationsActivity,
                        e.message ?: ObservationsListStrings.EXPORT_FAILED,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                viewModel.setExternalProgress(null)
            }
        }
    }

    private fun shareExportAsText(payload: SurveyExportPayload) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = payload.format.mimeType
            putExtra(Intent.EXTRA_SUBJECT, payload.fileName)
            putExtra(Intent.EXTRA_TEXT, payload.content)
        }
        try {
            startActivity(Intent.createChooser(shareIntent, ObservationsListStrings.EXPORT_SHARE_TITLE))
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Geen app beschikbaar om export te delen", e)
            Toast.makeText(this, ObservationsListStrings.EXPORT_FAILED, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val TAG = "ObservationsActivity"
    }
}
