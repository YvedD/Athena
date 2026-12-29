package be.npmiddenkust.athena.feature.reposition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/**
 * Multiplatform ViewModel voor [RepositionMapScreen]:
 * laadt gerelateerde uilen/standplaats uit Room, beheert uilen-selectie, tap-to-move,
 * live herberekening van simultane pijlen en peiling/afstand, UTM-grid via [UtmGridCalculator],
 * en dubbele bevestiging met atomaire opslag.
 */
class RepositionViewModel(
    private val mode: RepositionMode,
    private val observationId: String,
    private val stationVisitId: String,
    surveyDao: SurveyDao,
    observationBatchRepository: ObservationBatchRepository,
    initialBaseLayer: RepositionBaseMapLayer,
    initialRedLightEnabled: Boolean,
    subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    private val onPersistNightVisionChoice: (RepositionBaseMapLayer, Boolean) -> Unit = { _, _ -> },
    private val onResolveFallbackAfterDisablingRedLight: () -> RepositionBaseMapLayer = {
        RepositionBaseMapLayer.TOPO
    },
    private val onProjectDataChanged: () -> Unit = {},
) : ViewModel() {

    private val repository = RepositionRepository(surveyDao, observationBatchRepository)

    private var primaryObservation: ObservationEntity? = null
    private var primaryStationVisit: StationVisitEntity? = null
    private var linkedFieldVisit: FieldSurveyVisitEntity? = null
    private var matchedStationVisits: List<StationVisitEntity> = emptyList()

    private var cameraRequestCounter = 1L
    private var gridJob: Job? = null
    private var lastGridKey: String? = null

    private val _uiState = MutableStateFlow(
        RepositionUiState(
            mode = mode,
            isLoading = true,
            baseMapLayer = initialBaseLayer,
            isRedLightEnabled = initialRedLightEnabled,
            subGridLineStyle = subGridLineStyle,
        ),
    )
    val uiState: StateFlow<RepositionUiState> = _uiState.asStateFlow()

    private val _events = Channel<RepositionUiEvent>(Channel.BUFFERED)
    val events: Flow<RepositionUiEvent> = _events.receiveAsFlow()

    init {
        loadEditorData()
    }

    private fun loadEditorData() {
        viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    repository.load(mode, observationId, stationVisitId)
                }
                if (loaded == null) {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(RepositionUiEvent.ShowErrorAndClose(RepositionStrings.RECORD_NOT_FOUND))
                    return@launch
                }

                primaryObservation = loaded.primaryObservation
                primaryStationVisit = loaded.primaryStationVisit
                linkedFieldVisit = loaded.linkedFieldVisit
                matchedStationVisits = loaded.matchedStationVisits

                val initialSelectedId = loaded.primaryObservation?.id ?: loaded.owls.firstOrNull()?.id
                val liveEdges = RepositionSceneBuilder.computeLiveSimultaneousEdges(loaded.owls)

                _uiState.update { state ->
                    val nextState = state.copy(
                        isLoading = false,
                        isDataLoaded = true,
                        owls = loaded.owls,
                        selectedOwlId = initialSelectedId,
                        originalStationPos = loaded.initialStationPos,
                        currentStationPos = loaded.initialStationPos,
                        liveSimultaneousEdges = liveEdges,
                    )
                    nextState.copy(
                        camera = RepositionSceneBuilder.buildWorkingAreaCamera(
                            state = nextState,
                            requestId = ++cameraRequestCounter,
                            animate = false,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _events.send(RepositionUiEvent.ShowErrorAndClose(RepositionStrings.RECORD_NOT_FOUND))
            }
        }
    }

    fun onSelectBaseLayer(layer: RepositionBaseMapLayer) {
        val nextRedLight = if (layer == RepositionBaseMapLayer.SATELLITE) {
            _uiState.value.isRedLightEnabled
        } else {
            false
        }
        _uiState.update { it.copy(baseMapLayer = layer, isRedLightEnabled = nextRedLight) }
        if (layer != RepositionBaseMapLayer.SATELLITE) {
            onPersistNightVisionChoice(layer, false)
        }
    }

    fun onToggleRedLight() {
        val current = _uiState.value
        val nextRed = !current.isRedLightEnabled
        val nextLayer = if (nextRed) {
            current.baseMapLayer
        } else {
            val fallback = onResolveFallbackAfterDisablingRedLight()
            if (current.baseMapLayer == RepositionBaseMapLayer.SATELLITE) {
                RepositionBaseMapLayer.SATELLITE
            } else {
                fallback
            }
        }
        _uiState.update { it.copy(baseMapLayer = nextLayer, isRedLightEnabled = nextRed) }
        onPersistNightVisionChoice(nextLayer, nextRed)
    }

    fun onRecenterClick() {
        _uiState.update { state ->
            state.copy(
                camera = RepositionSceneBuilder.buildWorkingAreaCamera(
                    state = state,
                    requestId = ++cameraRequestCounter,
                    animate = true,
                ),
            )
        }
    }

    fun onCameraChanged(center: GeoCoordinate, zoom: Double, box: BoundingBoxData) {
        val key = "${(box.latSouth * 1000.0).roundToLong()}:${(box.latNorth * 1000.0).roundToLong()}:" +
            "${(box.lonWest * 1000.0).roundToLong()}:${(box.lonEast * 1000.0).roundToLong()}:" +
            "${(zoom * 10.0).roundToLong()}"
        if (key == lastGridKey) return
        lastGridKey = key

        gridJob?.cancel()
        gridJob = viewModelScope.launch {
            val gridData = withContext(Dispatchers.Default) {
                UtmGridCalculator.compute(
                    center = center,
                    boundingBox = box,
                    zoomLevel = zoom,
                    includeSubGrid = true,
                )
            }
            if (gridData != null) {
                _uiState.update { it.copy(utmGrid = gridData) }
            }
        }
    }

    fun onSelectOwl(owlId: String, panToOwl: Boolean) {
        val state = _uiState.value
        if (state.selectedOwlId == owlId && !panToOwl) return
        val owl = state.owls.firstOrNull { it.id == owlId } ?: return
        val target = if (panToOwl) {
            owl.currentPos ?: owl.observerPos ?: state.currentStationPos
        } else {
            null
        }
        _uiState.update { current ->
            current.copy(
                selectedOwlId = owlId,
                camera = if (target != null && target.isValid) {
                    current.camera.copy(
                        center = target,
                        boundingBoxRequest = null,
                        requestId = ++cameraRequestCounter,
                        animate = true,
                    )
                } else {
                    current.camera
                },
            )
        }
    }

    fun onMarkerClick(marker: MapMarkerModel) {
        val state = _uiState.value
        if (!state.isDataLoaded || state.isSaving || state.mode != RepositionMode.OWLS) return
        if (state.owls.any { it.id == marker.id }) {
            onSelectOwl(marker.id, panToOwl = false)
        }
    }

    fun onMapTap(coord: GeoCoordinate) {
        val state = _uiState.value
        if (!state.isDataLoaded || state.isSaving || !coord.isValid) return

        if (state.mode == RepositionMode.OWLS) {
            val activeId = state.selectedOwlId ?: state.owls.firstOrNull()?.id ?: return
            val updatedOwls = state.owls.map { owl ->
                if (owl.id == activeId) owl.copy(currentPos = coord) else owl
            }
            _uiState.update { current ->
                current.copy(
                    selectedOwlId = activeId,
                    owls = updatedOwls,
                    liveSimultaneousEdges = RepositionSceneBuilder.computeLiveSimultaneousEdges(updatedOwls),
                )
            }
        } else {
            _uiState.update { current -> current.copy(currentStationPos = coord) }
        }
    }

    fun onResetSelectedClick() {
        val state = _uiState.value
        if (state.mode == RepositionMode.OWLS) {
            val activeId = state.selectedOwlId ?: return
            val updatedOwls = state.owls.map { owl ->
                if (owl.id == activeId) owl.copy(currentPos = owl.originalPos) else owl
            }
            _uiState.update { current ->
                current.copy(
                    owls = updatedOwls,
                    liveSimultaneousEdges = RepositionSceneBuilder.computeLiveSimultaneousEdges(updatedOwls),
                )
            }
        } else {
            _uiState.update { it.copy(currentStationPos = it.originalStationPos) }
        }
    }

    fun onResetAllClick() {
        val state = _uiState.value
        if (state.mode == RepositionMode.OWLS) {
            val updatedOwls = state.owls.map { it.copy(currentPos = it.originalPos) }
            _uiState.update { current ->
                current.copy(
                    owls = updatedOwls,
                    liveSimultaneousEdges = RepositionSceneBuilder.computeLiveSimultaneousEdges(updatedOwls),
                )
            }
        } else {
            _uiState.update { it.copy(currentStationPos = it.originalStationPos) }
        }
    }

    fun onProvisionalConfirmClick() {
        val state = _uiState.value
        if (!state.hasPendingChanges || state.isSaving) return
        val summary = buildRepositionSummary(
            state = state,
            primaryObservation = primaryObservation,
            matchedStationVisits = matchedStationVisits,
            linkedFieldVisit = linkedFieldVisit,
        ) ?: return
        _uiState.update {
            it.copy(
                dialogState = RepositionDialogState.CONFIRM_SAVE,
                confirmSummary = summary,
                applyToAllStationRecords = true,
            )
        }
    }

    fun onStationScopeChanged(applyToAll: Boolean) = _uiState.update { it.copy(applyToAllStationRecords = applyToAll) }
    fun onDismissDialog() = _uiState.update { it.copy(dialogState = RepositionDialogState.NONE) }

    fun onExitRequested() {
        val state = _uiState.value
        if (state.isSaving) return
        if (!state.hasPendingChanges) {
            viewModelScope.launch { _events.send(RepositionUiEvent.CloseCancelled) }
            return
        }
        _uiState.update { it.copy(dialogState = RepositionDialogState.CONFIRM_DISCARD) }
    }

    fun onConfirmDiscard() {
        _uiState.update { it.copy(dialogState = RepositionDialogState.NONE) }
        viewModelScope.launch { _events.send(RepositionUiEvent.CloseCancelled) }
    }

    fun onFinalConfirmApplyClick() {
        val state = _uiState.value
        if (state.isSaving) return
        val applyToAll = if (state.confirmSummary?.showStationScope == true) {
            state.applyToAllStationRecords
        } else {
            true
        }
        _uiState.update { it.copy(dialogState = RepositionDialogState.NONE, isSaving = true) }

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (state.mode == RepositionMode.OWLS) {
                        repository.commitOwlMoves(state.modifiedOwls)
                    } else {
                        val newStation = state.currentStationPos
                            ?: error("Nieuwe afspeelplaats ontbreekt")
                        repository.commitStationMove(
                            newStation = newStation,
                            applyToAllStationRecords = applyToAll,
                            owls = state.owls,
                            matchedStationVisits = matchedStationVisits,
                            linkedFieldVisit = linkedFieldVisit,
                            primaryObservationId = primaryObservation?.id,
                            primaryStationVisitId = primaryStationVisit?.id,
                        )
                    }
                }
                onProjectDataChanged()
                _events.send(RepositionUiEvent.SavedAndClose(RepositionStrings.SAVED_TOAST))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                val message = e.message?.takeIf(String::isNotBlank) ?: RepositionStrings.SAVE_FAILED
                _events.send(RepositionUiEvent.ShowMessage(message))
            }
        }
    }

    override fun onCleared() {
        gridJob?.cancel()
        super.onCleared()
    }
}
