package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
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
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerScreen
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerUiEvent
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerViewModel
import be.npmiddenkust.athena.feature.observations.manager.ObservationRecordMode
import be.npmiddenkust.athena.feature.observations.manager.RepositionMapMode

class ObservationManagerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OBSERVATION_ID = "be.npmiddenkust.athena.EXTRA_OBSERVATION_ID"
        const val EXTRA_STATION_VISIT_ID = "be.npmiddenkust.athena.EXTRA_STATION_VISIT_ID"

        fun createObservationIntent(context: Context, observationId: String): Intent =
            Intent(context, ObservationManagerActivity::class.java)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createStationVisitIntent(context: Context, stationVisitId: String): Intent =
            Intent(context, ObservationManagerActivity::class.java)
                .putExtra(EXTRA_STATION_VISIT_ID, stationVisitId)
    }

    private lateinit var recordMode: ObservationRecordMode
    private var targetRecordId: String = ""

    private val viewModel: ObservationManagerViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = applicationContext
                val db = SurveyDatabaseProvider.database(appContext)
                val fieldVisitRepo = FieldSurveyVisitRepository(db)
                val roundRepo = SurveyRoundStore.repository(appContext)
                return ObservationManagerViewModel(
                    mode = recordMode,
                    recordId = targetRecordId,
                    surveyDao = db.surveyDao(),
                    fieldVisitRepository = fieldVisitRepo,
                    observationBatchRepository = ObservationBatchRepository(db, fieldVisitRepo, roundRepo),
                    stationVisitRepository = StationVisitRepository(db, fieldVisitRepo, roundRepo),
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                ) as T
            }
        }
    }

    private val repositionMapLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                setResult(RESULT_OK)
                viewModel.reloadAfterReposition()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val obsId = intent.getStringExtra(EXTRA_OBSERVATION_ID)?.trim().orEmpty()
        val stationVisitId = intent.getStringExtra(EXTRA_STATION_VISIT_ID)?.trim().orEmpty()
        when {
            obsId.isNotBlank() -> {
                recordMode = ObservationRecordMode.OBSERVATION
                targetRecordId = obsId
            }
            stationVisitId.isNotBlank() -> {
                recordMode = ObservationRecordMode.STATION_VISIT
                targetRecordId = stationVisitId
            }
            else -> {
                Toast.makeText(this, getString(R.string.obs_manager_record_not_found), Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                viewModel.onBackRequested()
            }
        })

        setContent {
            AthenaGlassTheme {
                val uiState by viewModel.uiState.collectAsState()

                LaunchedEffect(viewModel) {
                    viewModel.events.collect(::handleUiEvent)
                }

                ObservationManagerScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onBackRequested,
                    onObservationCodeChanged = viewModel::onObservationCodeChanged,
                    onStationOutcomeSelected = viewModel::onStationOutcomeSelected,
                    onPlaybackDurationChanged = viewModel::onPlaybackDurationChanged,
                    onOpenDatePicker = viewModel::onOpenDatePicker,
                    onDismissDatePicker = viewModel::onDismissDatePicker,
                    onDatePicked = viewModel::onDatePicked,
                    onOpenTimePicker = viewModel::onOpenTimePicker,
                    onDismissTimePicker = viewModel::onDismissTimePicker,
                    onTimePicked = viewModel::onTimePicked,
                    onRoundSelected = viewModel::onRoundSelected,
                    onSpeciesChipSelected = viewModel::onSpeciesChipSelected,
                    onCustomSpeciesChanged = viewModel::onCustomSpeciesChanged,
                    onBehaviorSelected = viewModel::onBehaviorSelected,
                    onCountDelta = viewModel::onCountDelta,
                    onTriggerPhaseSelected = viewModel::onTriggerPhaseSelected,
                    onResponseLatencyChanged = viewModel::onResponseLatencyChanged,
                    onHasTargetLocationChanged = viewModel::onHasTargetLocationChanged,
                    onToggleManualOwlCoords = viewModel::onToggleManualOwlCoords,
                    onOwlLatChanged = viewModel::onOwlLatChanged,
                    onOwlLonChanged = viewModel::onOwlLonChanged,
                    onRepositionOwlsClick = { viewModel.onRepositionMapClicked(RepositionMapMode.OWLS) },
                    onToggleManualStationCoords = viewModel::onToggleManualStationCoords,
                    onStationLatChanged = viewModel::onStationLatChanged,
                    onStationLonChanged = viewModel::onStationLonChanged,
                    onRepositionStationClick = {
                        val mode = if (recordMode == ObservationRecordMode.OBSERVATION) {
                            RepositionMapMode.STATION_FOR_OBSERVATION
                        } else {
                            RepositionMapMode.STATION_FOR_VISIT
                        }
                        viewModel.onRepositionMapClicked(mode)
                    },
                    onRelatedOwlClick = viewModel::onRelatedOwlClicked,
                    onSimultaneousCheckedChanged = viewModel::onSimultaneousCheckedChanged,
                    onSimultaneousPartnerToggle = viewModel::onSimultaneousPartnerToggled,
                    onTemperatureChanged = viewModel::onTemperatureChanged,
                    onPrecipitationChanged = viewModel::onPrecipitationChanged,
                    onCloudCoverChanged = viewModel::onCloudCoverChanged,
                    onMoonPhaseChanged = viewModel::onMoonPhaseChanged,
                    onWindChanged = viewModel::onWindChanged,
                    onWindBeaufortChanged = viewModel::onWindBeaufortChanged,
                    onWindSpeedChanged = viewModel::onWindSpeedChanged,
                    onNotesChanged = viewModel::onNotesChanged,
                    onDeleteClick = viewModel::onDeleteClicked,
                    onSaveClick = viewModel::onSaveClicked,
                    onConfirmDialogAccepted = viewModel::onConfirmDialogAccepted,
                    onDismissConfirmDialog = viewModel::onDismissConfirmDialog,
                )
            }
        }
    }

    private fun handleUiEvent(event: ObservationManagerUiEvent) {
        when (event) {
            is ObservationManagerUiEvent.ShowMessage -> {
                Toast.makeText(
                    this,
                    event.message,
                    if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
            }
            is ObservationManagerUiEvent.CloseWithResult -> {
                if (event.changed) setResult(RESULT_OK)
                finish()
            }
            is ObservationManagerUiEvent.OpenRepositionMap -> {
                val mapIntent = when (event.mode) {
                    RepositionMapMode.OWLS ->
                        LocationRepositionMapActivity.createRepositionOwlsIntent(this, event.recordId)
                    RepositionMapMode.STATION_FOR_OBSERVATION ->
                        LocationRepositionMapActivity.createRepositionStationForObservationIntent(this, event.recordId)
                    RepositionMapMode.STATION_FOR_VISIT ->
                        LocationRepositionMapActivity.createRepositionStationForVisitIntent(this, event.recordId)
                }
                repositionMapLauncher.launch(mapIntent)
            }
            is ObservationManagerUiEvent.OpenRelatedObservation -> {
                startActivity(createObservationIntent(this, event.observationId))
            }
        }
    }
}
