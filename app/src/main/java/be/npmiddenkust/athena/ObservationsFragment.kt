package be.npmiddenkust.athena

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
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

class ObservationsFragment : Fragment() {

    companion object {
        private const val TAG = "ObservationsFragment"
        private const val ARG_STANDALONE_SCREEN = "arg_standalone_screen"

        fun newInstance(standaloneScreen: Boolean = false): ObservationsFragment =
            ObservationsFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_STANDALONE_SCREEN, standaloneScreen)
                }
            }
    }

    private val viewModel: ObservationsListViewModel by lazy(LazyThreadSafetyMode.NONE) {
        val appContext = requireContext().applicationContext
        val factory = object : ViewModelProvider.Factory {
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
        ViewModelProvider(this, factory)[ObservationsListViewModel::class.java]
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
            if (result.resultCode == Activity.RESULT_OK && isAdded) {
                viewModel.reload()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val isStandalone = arguments?.getBoolean(ARG_STANDALONE_SCREEN, false) ?: false
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                AthenaGlassTheme {
                    val uiState by viewModel.uiState.collectAsState()

                    LaunchedEffect(viewModel) {
                        viewModel.events.collect(::handleUiEvent)
                    }

                    ObservationsListScreen(
                        uiState = uiState,
                        showTopBarAndBackdrop = isStandalone,
                        onBackClick = if (isStandalone) {
                            { activity?.finish() }
                        } else {
                            null
                        },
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
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfChanged()
    }

    private fun handleUiEvent(event: ObservationsListUiEvent) {
        val ctx = context ?: return
        when (event) {
            is ObservationsListUiEvent.OpenObservationManager -> {
                observationManagerLauncher.launch(
                    ObservationManagerActivity.createObservationIntent(ctx, event.observationId),
                )
            }

            is ObservationsListUiEvent.OpenStationVisitManager -> {
                observationManagerLauncher.launch(
                    ObservationManagerActivity.createStationVisitIntent(ctx, event.stationVisitId),
                )
            }

            ObservationsListUiEvent.OpenAdministration -> {
                startActivity(Intent(ctx, AdministrationActivity::class.java))
            }

            is ObservationsListUiEvent.RequestManualExportSave -> {
                launchManualExportDestination(event.payload)
            }

            is ObservationsListUiEvent.ShowMessage -> {
                Toast.makeText(
                    ctx,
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
        if (payload == null || uri == null || !isAdded) return
        val appContext = requireContext().applicationContext
        val progressText = viewModel.uiState.value.progressForFormat(payload.format)
        viewModel.setExternalProgress(progressText)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(appContext, uri, payload.content)
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        ObservationsListStrings.manualSavedToast(payload.fileName),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatige export naar gekozen locatie mislukt", e)
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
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
        val ctx = context ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = payload.format.mimeType
            putExtra(Intent.EXTRA_SUBJECT, payload.fileName)
            putExtra(Intent.EXTRA_TEXT, payload.content)
        }
        try {
            startActivity(
                Intent.createChooser(shareIntent, ObservationsListStrings.EXPORT_SHARE_TITLE),
            )
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Geen app beschikbaar om export te delen", e)
            Toast.makeText(ctx, ObservationsListStrings.EXPORT_FAILED, Toast.LENGTH_LONG).show()
        }
    }
}
