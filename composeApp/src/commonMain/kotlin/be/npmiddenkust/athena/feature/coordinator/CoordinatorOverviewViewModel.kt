package be.npmiddenkust.athena.feature.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.AssignedBlockGeometry
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.data.CoordinatorDao
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapBoundingBoxRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Multiplatform ViewModel voor de Coördinator-Totaalkaart: IO-loading, filterberekeningen op
 * [Dispatchers.Default], 36dp marker hit-testing, UTM-hokselectie, paginering en fit-to-bounds.
 */
class CoordinatorOverviewViewModel(
    coordinatorDao: CoordinatorDao,
    surveyDao: SurveyDao,
    userProfileRepository: UserProfileRepository,
    initialLayerStyle: CoordinatorMapLayerStyle = CoordinatorMapLayerStyle.TOPO,
) : ViewModel() {

    private val dataLoader = CoordinatorOverviewDataLoader(coordinatorDao, surveyDao, userProfileRepository)
    private val utmGeometryCache = HashMap<String, AssignedBlockGeometry>()

    private var dataset: OverviewDataset? = null
    private var renderedState: RenderedOverviewState = RenderedOverviewState()
    private var lastLoadedDataVersion: Long = -1L
    private var hasAutoFittedOnce: Boolean = false
    private var cameraRequestCounter: Long = 1L

    private var visibleBounds: BoundingBoxData? = null
    private var currentZoom: Double = CoordinatorOverviewPalette.DEFAULT_ZOOM
    private var viewportWidthDp: Float = 0f
    private var viewportHeightDp: Float = 0f
    private var loadDataJob: Job? = null
    private var renderComputeJob: Job? = null

    private val _uiState = MutableStateFlow(CoordinatorOverviewUiState(activeLayerStyle = initialLayerStyle))
    val uiState: StateFlow<CoordinatorOverviewUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<CoordinatorOverviewUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CoordinatorOverviewUiEvent> = _events.asSharedFlow()

    init {
        loadOverviewDataset(autoFitWhenDone = true)
    }

    fun refreshIfDataChanged() {
        val currentVersion = ObservationDataEvents.dataVersion.value
        if (lastLoadedDataVersion != -1L && currentVersion != lastLoadedDataVersion) {
            loadOverviewDataset(autoFitWhenDone = false)
        }
    }

    fun onToggleFilterPanel() {
        _uiState.update { it.copy(isFilterPanelExpanded = !it.isFilterPanelExpanded) }
    }

    fun onSelectLayerStyle(style: CoordinatorMapLayerStyle) {
        if (_uiState.value.activeLayerStyle == style) return
        _uiState.update { s -> s.copy(activeLayerStyle = style).let { it.copy(mapScene = rebuildScene(it)) } }
    }

    fun onSelectYear(option: YearOption) {
        if (_uiState.value.selectedYear == option.year) return
        _uiState.update { it.copy(selectedYear = option.year) }
        recomputeVisibleMapState(autoFitAfter = false)
    }

    fun onSelectObserver(option: ObserverOption) {
        if (_uiState.value.selectedObserverKey == option.observerKey) return
        val forceOwn = option.observerKey == CoordinatorOverviewPalette.OWN_OBSERVER_KEY
        _uiState.update {
            it.copy(
                selectedObserverKey = option.observerKey,
                includeOwnSurveys = if (forceOwn) true else it.includeOwnSurveys,
            )
        }
        recomputeVisibleMapState(autoFitAfter = false)
    }

    fun onSelectRound(round: Int?) {
        if (_uiState.value.selectedRound == round) return
        _uiState.update { it.copy(selectedRound = round) }
        recomputeVisibleMapState(autoFitAfter = false)
    }

    fun onToggleOwnSurveys() {
        val data = dataset ?: return
        val nextInclude = !_uiState.value.includeOwnSurveys
        val nextObsKey = if (!nextInclude && _uiState.value.selectedObserverKey == CoordinatorOverviewPalette.OWN_OBSERVER_KEY) {
            null
        } else _uiState.value.selectedObserverKey
        val obsOptions = buildObserverOptions(data, nextInclude)
        _uiState.update {
            it.copy(
                includeOwnSurveys = nextInclude,
                selectedObserverKey = nextObsKey?.takeIf { key -> obsOptions.any { o -> o.observerKey == key } },
                observerOptions = obsOptions,
            )
        }
        recomputeVisibleMapState(autoFitAfter = false)
    }

    fun onToggleStations() {
        _uiState.update { s ->
            val u = s.copy(showStations = !s.showStations)
            u.copy(activeFilterCount = countActiveFilters(u), mapScene = rebuildScene(u))
        }
    }

    fun onToggleArrows() {
        _uiState.update { s ->
            val u = s.copy(showArrows = !s.showArrows)
            u.copy(activeFilterCount = countActiveFilters(u), mapScene = rebuildScene(u))
        }
    }

    fun onFitToBoundsClick() = fitToVisibleBounds(animate = true, showEmptyMessage = true)

    fun onCameraChanged(@Suppress("UNUSED_PARAMETER") center: GeoCoordinate, zoom: Double, bounds: BoundingBoxData) {
        visibleBounds = bounds
        currentZoom = zoom
    }

    fun onViewportSizeChanged(widthDp: Float, heightDp: Float) {
        viewportWidthDp = widthDp
        viewportHeightDp = heightDp
    }

    fun onMapTap(tap: GeoCoordinate) {
        val hits = CoordinatorOverviewSceneBuilder.hitTestMarkersWithinRadiusDp(
            tap, renderedState.markers, visibleBounds, viewportWidthDp, viewportHeightDp, currentZoom,
        )
        if (hits.isNotEmpty()) {
            applyPopupSelection(PopupSelection.Observations(candidates = hits, index = 0))
            return
        }
        val hitBlock = CoordinatorOverviewSceneBuilder.findUtmBlockAt(tap, renderedState.blocks)
        if (hitBlock != null) applyPopupSelection(PopupSelection.UtmBlock(block = hitBlock))
        else onDismissPopup()
    }

    fun onPopupStep(delta: Int) {
        val current = _uiState.value.popupSelection as? PopupSelection.Observations ?: return
        if (current.candidates.size <= 1) return
        val nextIndex = (current.index + delta + current.candidates.size) % current.candidates.size
        applyPopupSelection(current.copy(index = nextIndex))
    }

    fun onDismissPopup() {
        if (_uiState.value.popupSelection == null) return
        _uiState.update { s -> s.copy(popupSelection = null).let { it.copy(mapScene = rebuildScene(it)) } }
    }

    private fun applyPopupSelection(selection: PopupSelection) {
        _uiState.update { s ->
            s.copy(popupSelection = selection, isFilterPanelExpanded = false)
                .let { it.copy(mapScene = rebuildScene(it)) }
        }
    }

    private fun loadOverviewDataset(autoFitWhenDone: Boolean) {
        loadDataJob?.cancel()
        _uiState.update { it.copy(isLoading = true) }
        loadDataJob = viewModelScope.launch {
            try {
                val dataVersion = ObservationDataEvents.dataVersion.value
                val loaded = dataLoader.loadDataset()
                lastLoadedDataVersion = dataVersion
                dataset = loaded

                val includeOwn = if (!hasAutoFittedOnce) loaded.hasLocalOwnData else _uiState.value.includeOwnSurveys
                val yearOpts = buildYearOptions(loaded)
                val obsOpts = buildObserverOptions(loaded, includeOwn)
                _uiState.update {
                    it.copy(
                        hasLocalOwnData = loaded.hasLocalOwnData,
                        includeOwnSurveys = includeOwn,
                        yearOptions = yearOpts,
                        selectedYear = it.selectedYear?.takeIf { y -> yearOpts.any { o -> o.year == y } },
                        observerOptions = obsOpts,
                        selectedObserverKey = it.selectedObserverKey?.takeIf { k -> obsOpts.any { o -> o.observerKey == k } },
                    )
                }
                recomputeVisibleMapState(autoFitAfter = autoFitWhenDone || !hasAutoFittedOnce)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _events.tryEmit(CoordinatorOverviewUiEvent.ShowMessage("Laden van de totaalkaart is mislukt."))
            }
        }
    }

    private fun recomputeVisibleMapState(autoFitAfter: Boolean) {
        val currentData = dataset ?: return
        val snap = _uiState.value
        renderComputeJob?.cancel()
        renderComputeJob = viewModelScope.launch {
            val computed = withContext(Dispatchers.Default) {
                CoordinatorOverviewStateBuilder.computeRenderedState(
                    currentData, snap.selectedYear, snap.selectedObserverKey, snap.selectedRound,
                    snap.includeOwnSurveys, utmGeometryCache,
                )
            }
            renderedState = computed
            _uiState.update { state ->
                val updated = state.copy(
                    isLoading = false,
                    isCompletelyEmpty = computed.isCompletelyEmpty,
                    summaryText = CoordinatorOverviewFormatters.formatSummary(computed),
                    activeFilterCount = countActiveFilters(state),
                    popupSelection = reconcilePopup(state.popupSelection, computed),
                    simultaneousPartnersByObsId = computed.simultaneousPartnersByObsId,
                )
                updated.copy(mapScene = rebuildScene(updated))
            }
            if (autoFitAfter) {
                hasAutoFittedOnce = true
                if (!computed.isCompletelyEmpty) fitToVisibleBounds(animate = false, showEmptyMessage = false)
            }
        }
    }

    private fun fitToVisibleBounds(animate: Boolean, showEmptyMessage: Boolean) {
        val bounds = renderedState.boundingBox
        if (bounds == null) {
            if (showEmptyMessage) {
                _events.tryEmit(
                    CoordinatorOverviewUiEvent.ShowMessage(
                        "Geen zichtbare hokken, standplaatsen of waarnemingen om op in te zoomen.",
                    ),
                )
            }
            return
        }
        val latSpan = bounds.latNorth - bounds.latSouth
        val lonSpan = bounds.lonEast - bounds.lonWest
        val nextReqId = ++cameraRequestCounter
        if (latSpan < 0.0005 && lonSpan < 0.0005) {
            val center = GeoCoordinate((bounds.latNorth + bounds.latSouth) / 2.0, (bounds.lonEast + bounds.lonWest) / 2.0)
            _uiState.update {
                it.copy(
                    camera = it.camera.copy(
                        center = center,
                        zoom = CoordinatorOverviewPalette.SINGLE_POINT_ZOOM,
                        boundingBoxRequest = null,
                        requestId = nextReqId,
                        animate = animate,
                    ),
                )
            }
            return
        }
        val paddedBox = BoundingBoxData(
            latNorth = min(85.0, bounds.latNorth + latSpan * 0.28),
            lonEast = min(180.0, bounds.lonEast + lonSpan * 0.08),
            latSouth = max(-85.0, bounds.latSouth - latSpan * 0.12),
            lonWest = max(-180.0, bounds.lonWest - lonSpan * 0.08),
        )
        _uiState.update {
            it.copy(
                camera = it.camera.copy(
                    boundingBoxRequest = MapBoundingBoxRequest(paddedBox, paddingPx = 96, maxZoom = 17.5, animate = animate, requestId = nextReqId),
                ),
            )
        }
    }

    private fun reconcilePopup(selection: PopupSelection?, state: RenderedOverviewState): PopupSelection? =
        when (selection) {
            null -> null
            is PopupSelection.Observations -> {
                val visibleById = state.markers.associate { it.observation.uniqueId to it.observation }
                val remaining = selection.candidates.mapNotNull { visibleById[it.uniqueId] }
                if (remaining.isEmpty()) null
                else PopupSelection.Observations(remaining, selection.index.coerceIn(0, remaining.lastIndex))
            }
            is PopupSelection.UtmBlock -> state.blocks.firstOrNull { it.utmCode == selection.block.utmCode }
                ?.let { PopupSelection.UtmBlock(it) }
        }

    private fun rebuildScene(state: CoordinatorOverviewUiState) =
        CoordinatorOverviewSceneBuilder.buildMapScene(
            renderedState, state.activeLayerStyle, state.showStations, state.showArrows, state.popupSelection,
        )

    private fun buildYearOptions(data: OverviewDataset): List<YearOption> =
        listOf(YearOption(null, "Alle jaren")) + data.availableYears.map { YearOption(it, it.toString()) }

    private fun buildObserverOptions(data: OverviewDataset, includeOwn: Boolean): List<ObserverOption> = buildList {
        add(ObserverOption(null, "Alle waarnemers"))
        if (data.hasLocalOwnData && includeOwn) {
            val own = data.observers[CoordinatorOverviewPalette.OWN_OBSERVER_KEY]
            val label = if (own != null && own.displayName != "Eigen telling") {
                "Eigen tellingen (${own.displayName})"
            } else "Eigen tellingen"
            add(ObserverOption(CoordinatorOverviewPalette.OWN_OBSERVER_KEY, label))
        }
        data.observers.values.filter { !it.isLocalOwn }.forEach { add(ObserverOption(it.observerKey, it.displayName)) }
    }

    private fun countActiveFilters(state: CoordinatorOverviewUiState): Int =
        listOf(
            state.selectedYear != null,
            state.selectedObserverKey != null,
            state.selectedRound != null,
            !state.showStations,
            !state.showArrows,
            state.hasLocalOwnData && !state.includeOwnSurveys,
        ).count { it }
}
