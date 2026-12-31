package be.npmiddenkust.athena.feature.navigation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.AssignedBlockGeometry
import be.npmiddenkust.athena.AssignedQuadrant
import be.npmiddenkust.athena.AssignedRouteGeometry
import be.npmiddenkust.athena.CalculatedRoute
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.HomeLocation
import be.npmiddenkust.athena.OsrmRouteService
import be.npmiddenkust.athena.ProtocolConstants
import be.npmiddenkust.athena.RouteMode
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapBoundingBoxRequest
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolygonKind
import be.npmiddenkust.athena.map.MapPolygonModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

@Immutable
data class NavigationTargetSpec(
    val latitude: Double,
    val longitude: Double,
    val label: String,
)

@Immutable
data class RouteOfflineDownloadProgress(
    val isDownloading: Boolean = false,
    val completedTiles: Int = 0,
    val totalTiles: Int = 0,
)

@Immutable
data class AssignedRouteUiState(
    val isLoadingBlocks: Boolean = true,
    val isCalculatingRoute: Boolean = false,
    val externalProgressMessage: String? = null,
    val routeMode: RouteMode = RouteMode.BICYCLE,
    val roundTrip: Boolean = false,
    val homeLocation: HomeLocation? = null,
    val blockGeometry: List<AssignedBlockGeometry> = emptyList(),
    val selectedBlockCodes: Set<String> = emptySet(),
    val plannedStationsByBlockQuad: Map<Pair<String, Int>, PlannedStationEntity> = emptyMap(),
    val currentRoute: CalculatedRoute? = null,
    val statusMessage: String = AssignedRouteStrings.LOADING_UTM,
    val nightVisionMode: NightVisionMode = NightVisionMode.DAY,
    val offlineDownload: RouteOfflineDownloadProgress = RouteOfflineDownloadProgress(),
    val camera: MapCameraSpec = MapCameraSpec(
        center = GeoCoordinate(51.238, 2.976),
        zoom = 10.0,
        requestId = 1L,
    ),
) {
    val titleText: String
        get() = AssignedRouteStrings.routeTitle(routeMode)

    val selectedBlocks: List<AssignedBlockGeometry>
        get() = blockGeometry.filter { it.block.code in selectedBlockCodes }

    val selectedQuadrantCount: Int
        get() = selectedBlocks.sumOf { it.quadrantCenters.size }

    val selectedPlannedStationCount: Int
        get() = selectedBlocks.sumOf { geometry ->
            (1..QUADRANTS_PER_UTM_BLOCK).count { q ->
                (geometry.block.displayCode to q) in plannedStationsByBlockQuad
            }
        }

    fun targetCoordinateFor(geometry: AssignedBlockGeometry, quadrantIndexZeroBased: Int): GeoCoordinate {
        val q = quadrantIndexZeroBased + 1
        val planned = plannedStationsByBlockQuad[geometry.block.displayCode to q]
        return if (planned != null && StationAnchorResolver.isValidNonZeroCoordinate(planned.latitude, planned.longitude)) {
            GeoCoordinate(planned.latitude, planned.longitude)
        } else {
            geometry.quadrantCenters[quadrantIndexZeroBased]
        }
    }

    fun hasPlannedStationFor(geometry: AssignedBlockGeometry, quadrantIndexZeroBased: Int): Boolean =
        (geometry.block.displayCode to (quadrantIndexZeroBased + 1)) in plannedStationsByBlockQuad

    val stationSourceSummaryText: String
        get() = when {
            selectedQuadrantCount <= 0 -> AssignedRouteStrings.INFORMATIVE_DISCLAIMER
            selectedPlannedStationCount == selectedQuadrantCount ->
                "Alle $selectedQuadrantCount standplaatsen gebruiken jouw vooraf verkende afspeelpunten."
            selectedPlannedStationCount > 0 ->
                "$selectedPlannedStationCount van $selectedQuadrantCount standplaatsen gebruiken jouw vooraf verkende afspeelpunten; de overige zijn kwadrantcentra."
            else -> AssignedRouteStrings.INFORMATIVE_DISCLAIMER
        }

    val hasValidSelection: Boolean
        get() = selectedBlocks.isNotEmpty() &&
            selectedBlocks.all { it.quadrantCenters.size == QUADRANTS_PER_UTM_BLOCK } &&
            selectedQuadrantCount >= QUADRANTS_PER_UTM_BLOCK

    val selectionCountText: String
        get() = if (blockGeometry.isEmpty()) {
            ""
        } else {
            AssignedRouteStrings.selectionCount(
                selectedBlocks = selectedBlocks.size,
                totalBlocks = blockGeometry.size,
                quadrants = selectedQuadrantCount,
            )
        }

    val canCalculateRoute: Boolean
        get() = hasValidSelection && !isCalculatingRoute && !isLoadingBlocks

    val canStartNavigation: Boolean
        get() = currentRoute?.orderedStandplaatsIndexes?.isNotEmpty() == true && !isCalculatingRoute

    val canSavePng: Boolean
        get() = currentRoute != null && !isCalculatingRoute

    val canCacheOfflineMap: Boolean
        get() = hasValidSelection && !offlineDownload.isDownloading && !isLoadingBlocks

    val mapLayer: AthenaMapLayer
        get() = AthenaMapLayer.TOPO

    fun buildMapScene(): AthenaMapScene {
        val isRed = mapLayer.isRedLight

        val polygons = buildList {
            for (geometry in blockGeometry) {
                val isSelected = geometry.block.code in selectedBlockCodes
                val blockFill = when {
                    isRed && isSelected -> 0x36B84A24L
                    isRed -> 0x10B84A24L
                    isSelected -> 0x3C0078FFL
                    else -> 0x0C0078FFL
                }
                val blockStroke = when {
                    isRed && isSelected -> 0xD9C85A17L
                    isRed -> 0x45C85A17L
                    isSelected -> 0xB90064D2L
                    else -> 0x410064D2L
                }
                add(
                    MapPolygonModel(
                        id = "route_block_${geometry.block.code}",
                        corners = geometry.corners,
                        kind = MapPolygonKind.CUSTOM,
                        fillColorArgb = blockFill,
                        strokeColorArgb = blockStroke,
                        strokeWidthDp = 2f,
                    ),
                )

                geometry.quadrantCorners.forEachIndexed { index, corners ->
                    val quadFill = when {
                        !isSelected -> 0x00000000L
                        isRed -> 0x18D95A2BL
                        else -> 0x1200DCFFL
                    }
                    val quadStroke = when {
                        isRed && isSelected -> 0x96D95A2BL
                        isRed -> 0x26D95A2BL
                        isSelected -> 0x9600DCFFL
                        else -> 0x2300DCFFL
                    }
                    add(
                        MapPolygonModel(
                            id = "route_quad_${geometry.block.code}_${index + 1}",
                            corners = corners,
                            kind = MapPolygonKind.CUSTOM,
                            fillColorArgb = quadFill,
                            strokeColorArgb = quadStroke,
                            strokeWidthDp = 1.5f,
                        ),
                    )
                }
            }
        }

        val polylines = buildList {
            currentRoute?.takeIf { it.points.size >= 2 }?.let { route ->
                add(
                    MapPolylineModel(
                        id = "assigned_route_polyline",
                        points = route.points,
                        kind = MapPolylineKind.ROUTE,
                        colorArgb = if (isRed) 0xE6D94B2BL else 0xFF9103A9L,
                        casingColorArgb = if (isRed) 0xCC0A0000L else 0xFFFFFFFFL,
                        strokeWidthDp = 5f,
                        showDirectionArrows = true,
                    ),
                )
            }
        }

        val markers = buildList {
            selectedBlocks.forEach { geometry ->
                geometry.quadrantCenters.forEachIndexed { idx, _ ->
                    val q = idx + 1
                    val isPlanned = hasPlannedStationFor(geometry, idx)
                    val targetPos = targetCoordinateFor(geometry, idx)
                    add(
                        MapMarkerModel(
                            id = "quad_target_${geometry.block.code}_$q",
                            position = targetPos,
                            kind = if (isPlanned) MapMarkerKind.PLANNED_STATION else MapMarkerKind.UNVISITED_STATION,
                            badgeCode = if (isPlanned) "Q$q" else "",
                            colorArgb = if (isPlanned) null else if (isRed) 0xFFD95A2BL else 0xFF0078D2L,
                            clickable = false,
                        ),
                    )
                }
            }

            homeLocation?.let { home ->
                val coord = GeoCoordinate(home.latitude, home.longitude)
                if (coord.isValid) {
                    add(
                        MapMarkerModel(
                            id = "assigned_route_home",
                            position = coord,
                            kind = MapMarkerKind.HOME,
                            title = AssignedRouteStrings.HOME_LABEL,
                            clickable = false,
                        ),
                    )
                }
            }

            currentRoute?.snappedLocations?.forEachIndexed { idx, loc ->
                add(
                    MapMarkerModel(
                        id = "route_snapped_station_$idx",
                        position = loc,
                        kind = MapMarkerKind.STANDARD,
                        colorArgb = if (isRed) 0xE6B81D18L else 0xFFFF0000L,
                        clickable = false,
                    ),
                )
            }
        }

        return AthenaMapScene(
            layer = mapLayer,
            utmGrid = null,
            showSubGrid500m = false,
            showQuadrantLabels = false,
            polygons = polygons,
            polylines = polylines,
            markers = markers,
            allowRotation = false,
            minZoom = 6.0,
            maxZoom = 19.0,
        )
    }

    companion object {
        const val QUADRANTS_PER_UTM_BLOCK = 4
    }
}

sealed interface AssignedRouteEvent {
    data object NavigateBack : AssignedRouteEvent
    data class LaunchNavigation(
        val modeName: String,
        val targets: List<NavigationTargetSpec>,
    ) : AssignedRouteEvent
    data class RequestPngExport(
        val fileNamePrefix: String,
        val distanceKm: Double,
    ) : AssignedRouteEvent
    data class RequestOfflineTileDownload(
        val selectedBlocks: List<AssignedBlockGeometry>,
    ) : AssignedRouteEvent
    data object CancelOfflineTileDownload : AssignedRouteEvent
    data class ShowMessage(val message: String, val isLong: Boolean = true) : AssignedRouteEvent
}

object AssignedRouteStrings {
    const val ACTION_BACK = "Terug"
    const val ACTION_CANCEL = "Annuleren"
    const val HOME_LABEL = "Thuis"
    const val TRANSPORT_LABEL = "Vervoer voor deze route"
    const val MODE_BICYCLE = "Fiets"
    const val MODE_CAR = "Auto"
    const val ROUTE_TYPE_OPEN = "Open route"
    const val ROUTE_TYPE_ROUND_TRIP = "Lus naar thuis"
    const val LOADING_UTM = "UTM-hokken laden…"
    const val MAP_ATTRIBUTION = "Kaartdata © OpenStreetMap-bijdragers · OpenTopoMap"
    const val START_NAVIGATION = "Start navigatie"
    const val CALCULATE_ROUTE = "Route berekenen"
    const val SAVE_PNG = "Bewaar als PNG"
    const val CACHE_OFFLINE_MAP = "Kaart offline opslaan"
    const val NEED_HOME_SETTINGS = "Stel eerst je vertrekplaats Thuis in via Instellingen."
    const val SELECT_UTM_SETTINGS = "Voeg eerst minstens één volledig UTM-hok toe in Instellingen."
    const val SELECT_BLOCKS_INSTRUCTION =
        "Kies de UTM-hokken voor deze avond (min. 1 hok = 4 kwadranten) en tik op 'Route berekenen'."
    const val INFORMATIVE_DISCLAIMER =
        "De weergegeven afspeelpunten langs de route zijn louter informatief en worden niet opgeslagen."
    const val LOAD_FAILED = "UTM-hokken konden niet worden geladen."
    const val SELECT_MIN_ONE = "Selecteer minstens 1 UTM-hok (4 kwadranten)."
    const val SELECTION_UPDATED =
        "Selectie bijgewerkt. Tik op 'Route berekenen' om de route te berekenen."
    const val CALCULATING_PROGRESS = "Beste route berekenen"
    const val CALC_FAILED = "De route kon niet worden berekend."
    const val INVALID_ORDER = "De route bevat geen geldige standplaatsvolgorde."
    const val CALC_FIRST = "Bereken eerst een route."
    const val CACHE_SELECT_BLOCKS_FIRST =
        "Selecteer eerst minstens één UTM-hok om de kaart offline op te slaan."
    const val CACHE_DIALOG_TITLE = "Offline kaart voorbereiden"
    const val CACHE_PREPARING = "Kaarttegels berekenen…"

    fun routeTitle(mode: RouteMode): String = "Beste ${mode.label.lowercase()}route"

    fun selectionCount(selectedBlocks: Int, totalBlocks: Int, quadrants: Int): String =
        "$selectedBlocks van $totalBlocks UTM-hokken geselecteerd ($quadrants kwadranten)"

    fun calculatingStatus(mode: RouteMode): String = "${mode.label}route berekenen…"

    fun stationLabel(blockCode: String, quadrant: Int): String =
        "UTM $blockCode · kwadrant $quadrant"

    fun routeSummary(
        modeLabel: String,
        blockCount: Int,
        stationCount: Int,
        distanceMeters: Double,
        estimatedDuration: String,
    ): String {
        val km = formatOneDecimal(distanceMeters / 1000.0)
        return "$modeLabel vanaf Thuis · $blockCount UTM-hokken · $stationCount standplaatsen · $km km · geschat ca. $estimatedDuration"
    }

    fun formatDuration(hours: Long, minutes: Long): String {
        val minPadded = minutes.toString().padStart(2, '0')
        return "$hours u $minPadded min"
    }

    fun cacheProgress(completed: Int, total: Int): String =
        if (total <= 0) CACHE_PREPARING else "Kaarttegels opslaan: $completed / $total"

    fun formatOneDecimal(value: Double): String {
        val scaled = (value * 10.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absVal = abs(scaled)
        return "$sign${absVal / 10L}.${absVal % 10L}"
    }
}

class AssignedRouteViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val surveyDao: SurveyDao? = null,
    private val routeService: OsrmRouteService = OsrmRouteService(),
    initialNightVisionMode: NightVisionMode = NightVisionMode.DAY,
    private val onPersistCachedRoute: suspend (List<GeoCoordinate>, RouteMode) -> Unit = { _, _ -> },
) : ViewModel() {

    private var boundingBoxRequestCounter = 1L

    private val _uiState = MutableStateFlow(
        AssignedRouteUiState(nightVisionMode = initialNightVisionMode),
    )
    val uiState: StateFlow<AssignedRouteUiState> = _uiState.asStateFlow()

    private val _events = Channel<AssignedRouteEvent>(Channel.BUFFERED)
    val events: Flow<AssignedRouteEvent> = _events.receiveAsFlow()

    init {
        loadAssignedBlocks()
        observePlannedStations()
    }

    private fun observePlannedStations() {
        val dao = surveyDao ?: return
        viewModelScope.launch {
            ObservationDataEvents.dataVersion.collect {
                reloadPlannedStations(dao)
            }
        }
    }

    private suspend fun reloadPlannedStations(dao: SurveyDao) {
        val map = runCatching {
            withContext(Dispatchers.IO) {
                dao.getAllPlannedStations().mapNotNull { station ->
                    val normUtm = StationAnchorResolver.normalizeUtm(station.utmCode)
                    val q = station.quadrant.trim().toIntOrNull()
                    if (normUtm.isNotEmpty() && q != null && q in 1..4) {
                        (normUtm to q) to station
                    } else {
                        null
                    }
                }.toMap()
            }
        }.getOrDefault(emptyMap())
        _uiState.update { it.copy(plannedStationsByBlockQuad = map) }
    }

    fun onBackClick() {
        _events.trySend(AssignedRouteEvent.NavigateBack)
    }

    fun syncNightVisionMode(mode: NightVisionMode) {
        _uiState.update { state ->
            if (state.nightVisionMode == mode) state else state.copy(nightVisionMode = mode)
        }
    }

    fun setExternalProgress(message: String?) {
        _uiState.update { it.copy(externalProgressMessage = message) }
    }

    fun onSelectRouteMode(newMode: RouteMode) {
        val current = _uiState.value
        if (newMode == current.routeMode) return
        _uiState.update { it.copy(routeMode = newMode) }
        if (current.currentRoute != null && current.hasValidSelection && !current.isCalculatingRoute) {
            calculateRoute()
        }
    }

    fun onSelectRoundTrip(roundTrip: Boolean) {
        val current = _uiState.value
        if (roundTrip == current.roundTrip) return
        _uiState.update { it.copy(roundTrip = roundTrip) }
        if (current.currentRoute != null && current.hasValidSelection && !current.isCalculatingRoute) {
            calculateRoute()
        }
    }

    fun onToggleBlockSelection(blockCode: String) {
        _uiState.update { state ->
            val updated = state.selectedBlockCodes.toMutableSet()
            if (blockCode in updated) {
                updated.remove(blockCode)
            } else {
                updated.add(blockCode)
            }
            val tempState = state.copy(
                selectedBlockCodes = updated,
                currentRoute = null,
            )
            tempState.copy(
                statusMessage = if (tempState.hasValidSelection) {
                    AssignedRouteStrings.SELECTION_UPDATED
                } else {
                    AssignedRouteStrings.SELECT_MIN_ONE
                },
            )
        }
    }

    fun onCalculateRouteClick() {
        calculateRoute()
    }

    fun onSavePngClick() {
        val route = _uiState.value.currentRoute
        if (route == null) {
            _events.trySend(
                AssignedRouteEvent.ShowMessage(AssignedRouteStrings.CALC_FIRST, isLong = false),
            )
            return
        }
        _events.trySend(
            AssignedRouteEvent.RequestPngExport(
                fileNamePrefix = route.mode.fileNamePrefix,
                distanceKm = route.distanceMeters / 1000.0,
            ),
        )
    }

    fun onStartNavigationClick() {
        val state = _uiState.value
        val route = state.currentRoute ?: return
        val targets = buildInMemoryNavigationTargets(state, route)
        if (targets == null) {
            _events.trySend(AssignedRouteEvent.ShowMessage(AssignedRouteStrings.INVALID_ORDER))
            return
        }
        _events.trySend(
            AssignedRouteEvent.LaunchNavigation(
                modeName = route.mode.name,
                targets = targets,
            ),
        )
    }

    fun onCacheOfflineMapClick() {
        val state = _uiState.value
        if (state.offlineDownload.isDownloading) return
        val selected = state.selectedBlocks
        if (selected.isEmpty()) {
            _events.trySend(
                AssignedRouteEvent.ShowMessage(AssignedRouteStrings.CACHE_SELECT_BLOCKS_FIRST),
            )
            return
        }
        _events.trySend(AssignedRouteEvent.RequestOfflineTileDownload(selected))
    }

    fun onCancelOfflineDownloadClick() {
        _events.trySend(AssignedRouteEvent.CancelOfflineTileDownload)
    }

    fun updateOfflineDownloadProgress(
        isDownloading: Boolean,
        completed: Int = 0,
        total: Int = 0,
    ) {
        _uiState.update { state ->
            state.copy(
                offlineDownload = RouteOfflineDownloadProgress(
                    isDownloading = isDownloading,
                    completedTiles = completed,
                    totalTiles = total,
                ),
            )
        }
    }

    private fun loadAssignedBlocks() {
        _uiState.update {
            it.copy(isLoadingBlocks = true, statusMessage = AssignedRouteStrings.LOADING_UTM)
        }
        viewModelScope.launch {
            try {
                val (home, blocks, selectedCodes) = withContext(Dispatchers.IO) {
                    val profile = userProfileRepository.read()
                    val resolvedHome = profile.homeLocation
                        ?: throw IllegalStateException(AssignedRouteStrings.NEED_HOME_SETTINGS)
                    if (profile.assignedUtmBlocks.isEmpty()) {
                        throw IllegalArgumentException(AssignedRouteStrings.SELECT_UTM_SETTINGS)
                    }
                    val loadedBlocks = AssignedRouteGeometry.fromCodes(profile.assignedUtmBlocks)
                    require(
                        loadedBlocks.isNotEmpty() &&
                            loadedBlocks.all {
                                it.quadrantCenters.size == AssignedRouteUiState.QUADRANTS_PER_UTM_BLOCK
                            },
                    ) {
                        AssignedRouteStrings.SELECT_UTM_SETTINGS
                    }
                    val quadrants = loadedBlocks.flatMap { geometry ->
                        geometry.quadrantCenters.mapIndexed { index, point ->
                            AssignedQuadrant(
                                blockCode = geometry.block.code,
                                quadrant = index + 1,
                                latitude = point.latitude,
                                longitude = point.longitude,
                            )
                        }
                    }
                    userProfileRepository.saveAssignedQuadrants(quadrants)
                    Triple(
                        resolvedHome,
                        loadedBlocks,
                        loadedBlocks.mapTo(linkedSetOf()) { it.block.code },
                    )
                }

                val boundsPoints = blocks.flatMap { it.corners } +
                    listOf(GeoCoordinate(home.latitude, home.longitude))
                val nextCamera = buildBoundsCamera(boundsPoints, animate = true)

                _uiState.update { state ->
                    val next = state.copy(
                        isLoadingBlocks = false,
                        homeLocation = home,
                        blockGeometry = blocks,
                        selectedBlockCodes = selectedCodes,
                        currentRoute = null,
                        camera = nextCamera ?: state.camera,
                    )
                    next.copy(
                        statusMessage = if (next.hasValidSelection) {
                            AssignedRouteStrings.SELECT_BLOCKS_INSTRUCTION
                        } else {
                            AssignedRouteStrings.SELECT_MIN_ONE
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                val msg = error.message ?: AssignedRouteStrings.LOAD_FAILED
                _uiState.update {
                    it.copy(isLoadingBlocks = false, statusMessage = msg)
                }
                _events.trySend(AssignedRouteEvent.ShowMessage(msg))
            }
        }
    }

    private fun calculateRoute() {
        val snapshot = _uiState.value
        if (snapshot.blockGeometry.isEmpty()) return
        val routeBlocks = snapshot.selectedBlocks
        if (!snapshot.hasValidSelection) {
            _uiState.update {
                it.copy(statusMessage = AssignedRouteStrings.SELECT_MIN_ONE, currentRoute = null)
            }
            return
        }
        val home = snapshot.homeLocation
        if (home == null) {
            _uiState.update { it.copy(statusMessage = AssignedRouteStrings.NEED_HOME_SETTINGS) }
            return
        }

        val requestedMode = snapshot.routeMode
        val requestedRoundTrip = snapshot.roundTrip
        val expectedStationCount = routeBlocks.sumOf { it.quadrantCenters.size }
        val stationTargets = routeBlocks.flatMap { geometry ->
            geometry.quadrantCenters.indices.map { idx ->
                snapshot.targetCoordinateFor(geometry, idx)
            }
        }
        val routePoints = listOf(GeoCoordinate(home.latitude, home.longitude)) + stationTargets

        _uiState.update {
            it.copy(
                isCalculatingRoute = true,
                currentRoute = null,
                statusMessage = AssignedRouteStrings.calculatingStatus(requestedMode),
            )
        }

        viewModelScope.launch {
            var shouldRecalculateForModeSwitch = false
            try {
                val route = withContext(Dispatchers.IO) {
                    val calculated = routeService.calculate(
                        points = routePoints,
                        mode = requestedMode,
                        roundTrip = requestedRoundTrip,
                    )
                    check(calculated.snappedLocations.size == expectedStationCount) {
                        "De routeplanner heeft niet voor elke standplaats een locatie teruggegeven."
                    }
                    runCatching { onPersistCachedRoute(calculated.points, calculated.mode) }
                    calculated
                }

                if (_uiState.value.routeMode != requestedMode ||
                    _uiState.value.roundTrip != requestedRoundTrip
                ) {
                    shouldRecalculateForModeSwitch = true
                    return@launch
                }

                val selectedCorners = routeBlocks.flatMap { it.quadrantCorners.flatten() }
                val boundsPoints = route.points + route.snappedLocations + selectedCorners +
                    listOf(GeoCoordinate(home.latitude, home.longitude))
                val nextCamera = buildBoundsCamera(boundsPoints, animate = true)
                val summary = AssignedRouteStrings.routeSummary(
                    modeLabel = route.mode.label,
                    blockCount = routeBlocks.size,
                    stationCount = route.snappedLocations.size,
                    distanceMeters = route.distanceMeters,
                    estimatedDuration = formatEstimatedRoundDuration(route),
                )

                _uiState.update { state ->
                    state.copy(
                        currentRoute = route,
                        statusMessage = summary,
                        camera = nextCamera ?: state.camera,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                val msg = error.message ?: AssignedRouteStrings.CALC_FAILED
                _uiState.update { it.copy(statusMessage = msg) }
                _events.trySend(AssignedRouteEvent.ShowMessage(msg))
            } finally {
                _uiState.update { it.copy(isCalculatingRoute = false) }
                if (shouldRecalculateForModeSwitch && _uiState.value.hasValidSelection) {
                    calculateRoute()
                }
            }
        }
    }

    private fun formatEstimatedRoundDuration(route: CalculatedRoute): String {
        val travelMinutes = ceil(
            route.distanceMeters / 1000.0 / route.mode.averageSpeedKmh * 60.0,
        ).toLong()
        val protocolSeconds = route.snappedLocations.size.toLong() *
            ProtocolConstants.ESTIMATED_STATION_DURATION_SECONDS
        val protocolMinutes = (protocolSeconds + 59L) / 60L
        val totalMinutes = travelMinutes + protocolMinutes
        return AssignedRouteStrings.formatDuration(
            hours = totalMinutes / 60L,
            minutes = totalMinutes % 60L,
        )
    }

    private fun buildInMemoryNavigationTargets(
        state: AssignedRouteUiState,
        route: CalculatedRoute,
    ): List<NavigationTargetSpec>? {
        val stationDescriptors = state.selectedBlocks.flatMap { geometry ->
            geometry.quadrantCenters.indices.map { index ->
                val isPlanned = state.hasPlannedStationFor(geometry, index)
                Triple(
                    geometry.block.displayCode,
                    index + 1,
                    if (isPlanned) state.targetCoordinateFor(geometry, index) else null,
                )
            }
        }
        if (route.orderedStandplaatsIndexes.isEmpty() ||
            route.orderedStandplaatsIndexes.any { it !in 1..route.snappedLocations.size } ||
            stationDescriptors.size != route.snappedLocations.size
        ) {
            return null
        }

        val targets = ArrayList<NavigationTargetSpec>(route.orderedStandplaatsIndexes.size + 1)
        for (inputIndex in route.orderedStandplaatsIndexes) {
            val snappedPt = route.snappedLocations[inputIndex - 1]
            val (blockDisplayCode, quadrant, plannedCoord) = stationDescriptors[inputIndex - 1]
            val resolvedPt = plannedCoord ?: snappedPt
            val baseLabel = AssignedRouteStrings.stationLabel(blockDisplayCode, quadrant)
            val label = if (plannedCoord != null) "$baseLabel (eigen punt)" else baseLabel
            targets.add(
                NavigationTargetSpec(
                    latitude = resolvedPt.latitude,
                    longitude = resolvedPt.longitude,
                    label = label,
                ),
            )
        }
        if (state.roundTrip) {
            state.homeLocation?.let { home ->
                targets.add(
                    NavigationTargetSpec(
                        latitude = home.latitude,
                        longitude = home.longitude,
                        label = AssignedRouteStrings.HOME_LABEL,
                    ),
                )
            }
        }
        return targets.takeIf { it.isNotEmpty() }
    }

    private fun buildBoundsCamera(
        points: List<GeoCoordinate>,
        animate: Boolean,
    ): MapCameraSpec? {
        val valid = points.filter { it.isValid }
        if (valid.isEmpty()) return null
        val box = BoundingBoxData(
            latNorth = valid.maxOf { it.latitude },
            lonEast = valid.maxOf { it.longitude },
            latSouth = valid.minOf { it.latitude },
            lonWest = valid.minOf { it.longitude },
        )
        val center = GeoCoordinate(
            latitude = (box.latNorth + box.latSouth) / 2.0,
            longitude = (box.lonEast + box.lonWest) / 2.0,
        )
        return MapCameraSpec(
            center = center,
            zoom = 12.0,
            boundingBoxRequest = MapBoundingBoxRequest(
                box = box,
                paddingPx = 96,
                maxZoom = 16.0,
                animate = animate,
                requestId = ++boundingBoxRequestCounter,
            ),
            requestId = boundingBoxRequestCounter,
        )
    }
}
