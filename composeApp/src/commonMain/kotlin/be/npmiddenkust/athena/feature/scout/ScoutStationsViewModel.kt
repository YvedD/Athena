package be.npmiddenkust.athena.feature.scout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.AssignedRouteGeometry
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.PlannedStationRepository
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapBoundingBoxRequest
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridCalculator
import be.npmiddenkust.athena.platform.DeviceLocationSnapshot
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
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
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Multiplatform ViewModel voor het vooraf verkennen en uitzetten van afspeelpunten:
 * - Niet-roterende kaart met live GPS-volgmodus en live verkenningsspoor (breadcrumb trail)
 * - Smart Arrival Pulse bij kort stilstaan in een onverkend toegewezen kwadrant
 * - Twee-staps Drop → Grip & Glide → Bevestig met 120 fps verslepen, magnetische snap op
 *   historische telpunten, live kwadrantgrens-detectie en overlap-bewaking (< 300 m)
 * - Volledig los van telrondes (Ronde 1/2/3).
 */
@OptIn(ExperimentalTime::class)
class ScoutStationsViewModel(
    private val plannedStationRepository: PlannedStationRepository,
    private val surveyDao: SurveyDao,
    private val userProfileRepository: UserProfileRepository,
    private val locationAndCompassProvider: LocationAndCompassProvider,
    initialNightVisionMode: NightVisionMode = NightVisionMode.DAY,
    subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    private val onProjectDataChanged: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ScoutStationsUiState(
            mapLayer = if (initialNightVisionMode == NightVisionMode.RED_LIGHT) {
                ScoutMapLayer.RED_LIGHT
            } else {
                ScoutMapLayer.TOPO
            },
            subGridLineStyle = subGridLineStyle,
            hasLocationPermission = locationAndCompassProvider.hasLocationPermission(),
        ),
    )
    val uiState: StateFlow<ScoutStationsUiState> = _uiState.asStateFlow()

    private val _events = Channel<ScoutUiEvent>(Channel.BUFFERED)
    val events: Flow<ScoutUiEvent> = _events.receiveAsFlow()

    private var cameraRequestCounter = 1L
    private var savedPulseCounter = 0L
    private var hasCenteredInitialCamera = false
    private var gridJob: Job? = null
    private var lastGridKey: String? = null

    // Smart Arrival Pulse trackers
    private var stationaryAnchor: GeoCoordinate? = null
    private var stationarySinceMillis: Long = 0L
    private var lastPulseQuadrantKey: String? = null

    init {
        observePlannedStations()
        observeUserProfile()
        observeHistoricalStations()
        observeLocation()
    }

    fun onHostResumed() {
        val granted = locationAndCompassProvider.hasLocationPermission()
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLocationTracking()
        } else {
            _events.trySend(ScoutUiEvent.RequestLocationPermission)
        }
    }

    fun onHostPaused() {
        locationAndCompassProvider.stopUpdates()
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLocationTracking()
        } else {
            _events.trySend(
                ScoutUiEvent.ShowMessage(
                    "Locatietoegang geweigerd. Je kan nog wel lang op de kaart drukken om punten te plaatsen.",
                    isLong = true,
                ),
            )
        }
    }

    fun onBackClick() {
        val state = _uiState.value
        when {
            state.showCoverageDialog -> _uiState.update { it.copy(showCoverageDialog = false) }
            state.pendingDeleteStation != null -> _uiState.update { it.copy(pendingDeleteStation = null) }
            state.draftPin != null -> onCancelDraftClick()
            state.selectedStationId != null -> _uiState.update { it.copy(selectedStationId = null) }
            else -> _events.trySend(ScoutUiEvent.NavigateBack)
        }
    }

    fun onCycleMapLayerClick() {
        _uiState.update { it.copy(mapLayer = it.mapLayer.next()) }
    }

    fun onToggleCoverageDialog() {
        _uiState.update { it.copy(showCoverageDialog = !it.showCoverageDialog) }
    }

    fun onDismissCoverageDialog() {
        _uiState.update { it.copy(showCoverageDialog = false) }
    }

    fun onJumpToQuadrant(center: GeoCoordinate) {
        if (!center.isValid) return
        _uiState.update { state ->
            state.copy(
                showCoverageDialog = false,
                isFollowingGps = false,
                selectedStationId = null,
                camera = MapCameraSpec(
                    center = center,
                    zoom = maxOf(state.currentZoom, JUMP_TO_QUADRANT_ZOOM),
                    orientationDegrees = 0f,
                    requestId = ++cameraRequestCounter,
                    animate = true,
                ),
            )
        }
    }

    fun onUserMapGesture() {
        if (_uiState.value.isFollowingGps) {
            _uiState.update { it.copy(isFollowingGps = false) }
        }
    }

    fun onToggleFollowGpsClick() {
        if (!locationAndCompassProvider.hasLocationPermission()) {
            _events.trySend(ScoutUiEvent.RequestLocationPermission)
            return
        }
        val loc = _uiState.value.currentLocation?.coordinate
            ?: locationAndCompassProvider.getLastKnownLocation()?.coordinate
        if (loc == null || !loc.isValid) {
            _uiState.update { it.copy(isFollowingGps = true) }
            _events.trySend(ScoutUiEvent.ShowMessage("Wachten op GPS-positie…"))
            return
        }
        _uiState.update { state ->
            state.copy(
                isFollowingGps = true,
                camera = MapCameraSpec(
                    center = loc,
                    zoom = maxOf(state.currentZoom, FOLLOW_ZOOM_MIN),
                    orientationDegrees = 0f,
                    requestId = ++cameraRequestCounter,
                    animate = true,
                ),
            )
        }
    }

    fun onCameraChanged(center: GeoCoordinate, zoom: Double, bounds: BoundingBoxData) {
        _uiState.update { it.copy(currentZoom = zoom) }
        scheduleUtmGridUpdate(center, zoom, bounds)
    }

    /**
     * Stap 1 → Stap 2: Tik op de onderste pill plaatst de versleepbare pin op de huidige GPS-locatie
     * (en zoomt slim in naar ~16.8 als de gebruiker nog ver uitgezoomd staat).
     */
    fun onMarkCurrentLocationClick() {
        val state = _uiState.value
        val gps = state.currentLocation
        if (gps == null || !gps.coordinate.isValid) {
            if (!state.hasLocationPermission) {
                _events.trySend(ScoutUiEvent.RequestLocationPermission)
            } else {
                _events.trySend(
                    ScoutUiEvent.ShowMessage(
                        "Nog geen GPS-positie. Wacht heel even of druk lang op de kaart.",
                    ),
                )
            }
            return
        }
        startDraftAt(
            coordinate = gps.coordinate,
            isFieldOrigin = true,
            editingStationId = null,
            smartZoom = true,
        )
    }

    /**
     * Long-press op om het even welke plek op de kaart plaatst direct een versleepbare pin
     * (handig bij afgesloten terrein/waterpartij of voorbereiding thuis op satellietbeeld).
     */
    fun onMapLongPress(coordinate: GeoCoordinate) {
        if (!coordinate.isValid || _uiState.value.isSaving) return
        startDraftAt(
            coordinate = coordinate,
            isFieldOrigin = false,
            editingStationId = null,
            smartZoom = true,
        )
    }

    fun onMapTap(coordinate: GeoCoordinate) {
        if (!coordinate.isValid || _uiState.value.isSaving) return
        val state = _uiState.value
        if (state.draftPin != null) {
            onDraftPinDragged(coordinate = coordinate, isDragging = false)
        } else if (state.selectedStationId != null) {
            _uiState.update { it.copy(selectedStationId = null) }
        }
    }

    fun onMarkerClick(marker: MapMarkerModel) {
        if (_uiState.value.draftPin != null || _uiState.value.isSaving) return
        val station = _uiState.value.plannedStations.firstOrNull { it.id == marker.id } ?: return
        _uiState.update {
            it.copy(
                selectedStationId = station.id,
                isFollowingGps = false,
                smartArrivalPulseActive = false,
            )
        }
    }

    fun onDismissSelectedStation() {
        _uiState.update { it.copy(selectedStationId = null) }
    }

    fun onStartMoveSelectedStationClick() {
        val station = _uiState.value.selectedStation ?: return
        startDraftAt(
            coordinate = GeoCoordinate(station.latitude, station.longitude),
            isFieldOrigin = station.isFieldVerified,
            editingStationId = station.id,
            smartZoom = true,
        )
    }

    fun onRequestDeleteSelectedStationClick() {
        val station = _uiState.value.selectedStation ?: return
        _uiState.update { it.copy(pendingDeleteStation = station) }
    }

    fun onDismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteStation = null) }
    }

    fun onConfirmDeleteStationClick() {
        val target = _uiState.value.pendingDeleteStation ?: return
        _uiState.update { it.copy(pendingDeleteStation = null, selectedStationId = null, isSaving = true) }
        viewModelScope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) {
                    plannedStationRepository.deleteById(target.id)
                }
                if (deleted) {
                    onProjectDataChanged()
                    _events.trySend(
                        ScoutUiEvent.ShowMessage(
                            ScoutStationsStrings.deletedToast(target.utmCode, target.quadrant),
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _events.trySend(
                    ScoutUiEvent.ShowMessage("Afspeelpunt kon niet worden verwijderd.", isLong = true),
                )
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun onDraftPinGrabbed() {
        _uiState.update { state ->
            val draft = state.draftPin ?: return@update state
            state.copy(draftPin = draft.copy(isDragging = true))
        }
        _events.trySend(ScoutUiEvent.HapticGrab)
    }

    /**
     * Live bijwerking tijdens het verslepen (Grip & Glide) of bij 1-tik verplaatsing:
     * - zachte magnetische snap op een historisch telpunt binnen 20 m
     * - live UTM + kwadrantberekening + haptische tik bij kwadrantgrens-overgang
     * - live overlap-bewaking (< 300 m) & elastische GPS-tether
     */
    fun onDraftPinDragged(coordinate: GeoCoordinate, isDragging: Boolean) {
        if (!coordinate.isValid) return
        val state = _uiState.value
        val previous = state.draftPin ?: return

        val (resolvedCoord, snappedHist) = applyHistoricalMagneticSnap(
            rawCoordinate = coordinate,
            historicalStations = state.historicalStations,
            wasAlreadySnapped = previous.snappedHistoricalPoint != null,
        )

        val updated = buildDraftPin(
            coordinate = resolvedCoord,
            state = state,
            isFieldOrigin = previous.isFieldOrigin,
            editingStationId = previous.editingStationId,
            originGpsCoordinate = previous.originGpsCoordinate ?: state.currentLocation?.coordinate,
            originGpsAccuracyMeters = previous.originGpsAccuracyMeters ?: state.currentLocation?.accuracyMeters,
            snappedHistoricalPoint = snappedHist,
            isDragging = isDragging,
        ) ?: return

        val crossedQuadrant =
            (previous.utmCode != updated.utmCode || previous.quadrant != updated.quadrant) &&
                updated.utmCode.isNotBlank()
        val newlySnappedHistorical =
            previous.snappedHistoricalPoint == null && updated.snappedHistoricalPoint != null

        _uiState.update { it.copy(draftPin = updated) }

        if (newlySnappedHistorical) {
            _events.trySend(ScoutUiEvent.HapticHistoricalSnap)
        } else if (crossedQuadrant) {
            _events.trySend(ScoutUiEvent.HapticQuadrantCrossed)
        }
    }

    fun onDraftPinReleased() {
        _uiState.update { state ->
            val draft = state.draftPin ?: return@update state
            state.copy(draftPin = draft.copy(isDragging = false))
        }
    }

    fun onResetDraftToGpsClick() {
        val state = _uiState.value
        val gps = state.currentLocation?.coordinate?.takeIf { it.isValid } ?: return
        val draft = state.draftPin ?: return
        val updated = buildDraftPin(
            coordinate = gps,
            state = state,
            isFieldOrigin = true,
            editingStationId = draft.editingStationId,
            originGpsCoordinate = gps,
            originGpsAccuracyMeters = state.currentLocation.accuracyMeters,
            snappedHistoricalPoint = null,
            isDragging = false,
        ) ?: return
        _uiState.update {
            it.copy(
                draftPin = updated,
                camera = MapCameraSpec(
                    center = gps,
                    zoom = maxOf(it.currentZoom, SMART_DRAFT_ZOOM),
                    orientationDegrees = 0f,
                    requestId = ++cameraRequestCounter,
                    animate = true,
                ),
            )
        }
        _events.trySend(ScoutUiEvent.HapticGrab)
    }

    fun onCancelDraftClick() {
        _uiState.update { it.copy(draftPin = null) }
    }

    fun onConfirmSaveDraftClick() {
        val state = _uiState.value
        val draft = state.draftPin ?: return
        if (state.isSaving) return

        val source = when {
            !draft.isFieldOrigin -> PlannedStationEntity.SOURCE_MAP_PLANNED
            draft.displacementFromGpsMeters >= 5.0 -> PlannedStationEntity.SOURCE_FIELD_ADJUSTED
            else -> PlannedStationEntity.SOURCE_FIELD_GPS
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val saveResult = withContext(Dispatchers.IO) {
                    plannedStationRepository.saveOrReplace(
                        latitude = draft.coordinate.latitude,
                        longitude = draft.coordinate.longitude,
                        source = source,
                        gpsAccuracyMeters = if (draft.isFieldOrigin) draft.originGpsAccuracyMeters else null,
                        displacementFromGpsMeters = if (draft.isFieldOrigin) draft.displacementFromGpsMeters else 0.0,
                        editingStationId = draft.editingStationId,
                    )
                }
                onProjectDataChanged()
                val pulseId = ++savedPulseCounter
                _uiState.update {
                    it.copy(
                        draftPin = null,
                        selectedStationId = null,
                        smartArrivalPulseActive = false,
                        savedPulseCoordinate = GeoCoordinate(
                            saveResult.station.latitude,
                            saveResult.station.longitude,
                        ),
                        savedPulseRequestId = pulseId,
                        isSaving = false,
                    )
                }
                _events.trySend(ScoutUiEvent.HapticSaved)
                _events.trySend(
                    ScoutUiEvent.ShowMessage(
                        ScoutStationsStrings.savedToast(
                            utmCode = saveResult.station.utmCode,
                            quadrant = saveResult.station.quadrant,
                            replaced = saveResult.replacedExisting || draft.editingStationId != null,
                        ),
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _events.trySend(
                    ScoutUiEvent.ShowMessage(
                        error.message ?: "Afspeelpunt kon niet worden opgeslagen.",
                        isLong = true,
                    ),
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationAndCompassProvider.stopUpdates()
    }

    // --- Interne observatie & helpers ---

    private fun startLocationTracking() {
        locationAndCompassProvider.startUpdates()
        locationAndCompassProvider.getLastKnownLocation()?.let(::handleLocationUpdate)
    }

    private fun observePlannedStations() {
        viewModelScope.launch {
            plannedStationRepository.observeAll().collect { stations ->
                _uiState.update { state ->
                    val refreshedSelected = state.selectedStationId?.takeIf { id ->
                        stations.any { it.id == id }
                    }
                    val nextBase = state.copy(
                        plannedStations = stations,
                        selectedStationId = refreshedSelected,
                    )
                    val refreshedDraft = nextBase.draftPin?.let { draft ->
                        buildDraftPin(
                            coordinate = draft.coordinate,
                            state = nextBase,
                            isFieldOrigin = draft.isFieldOrigin,
                            editingStationId = draft.editingStationId,
                            originGpsCoordinate = draft.originGpsCoordinate,
                            originGpsAccuracyMeters = draft.originGpsAccuracyMeters,
                            snappedHistoricalPoint = draft.snappedHistoricalPoint,
                            isDragging = draft.isDragging,
                        )
                    }
                    nextBase.copy(draftPin = refreshedDraft)
                }
            }
        }
    }

    private fun observeUserProfile() {
        viewModelScope.launch {
            userProfileRepository.profileFlow.collect { profile ->
                val blocks = profile.assignedUtmBlocks.mapNotNull(UtmUtil::parseAssignedBlock)
                val centers = if (profile.assignedUtmBlocks.isNotEmpty()) {
                    runCatching {
                        AssignedRouteGeometry.fromCodes(profile.assignedUtmBlocks).flatMap { geom ->
                            geom.quadrantCenters.mapIndexed { idx, pt ->
                                ScoutAssignedQuadrantCenter(
                                    blockDisplayCode = geom.block.displayCode,
                                    quadrant = idx + 1,
                                    center = pt,
                                )
                            }
                        }
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                lastGridKey = null
                _uiState.update { state ->
                    val initialCam = if (!hasCenteredInitialCamera &&
                        state.currentLocation == null &&
                        blocks.isNotEmpty()
                    ) {
                        buildAssignedBlocksCamera(profile.assignedUtmBlocks) ?: state.camera
                    } else {
                        state.camera
                    }
                    state.copy(
                        assignedBlocks = blocks,
                        assignedQuadrantCenters = centers,
                        camera = initialCam,
                    )
                }
            }
        }
    }

    private fun observeHistoricalStations() {
        viewModelScope.launch {
            ObservationDataEvents.dataVersion.collect {
                runCatching {
                    val (visits, observations) = withContext(Dispatchers.IO) {
                        surveyDao.getAllStationVisits() to surveyDao.getAllObservations()
                    }
                    val canonical = StationAnchorResolver.buildIndex(
                        stationVisits = visits,
                        observations = observations,
                    ).stations
                    _uiState.update { it.copy(historicalStations = canonical) }
                }
            }
        }
    }

    private fun observeLocation() {
        viewModelScope.launch {
            locationAndCompassProvider.location.collect { snapshot ->
                if (snapshot != null) {
                    handleLocationUpdate(snapshot)
                }
            }
        }
    }

    private fun handleLocationUpdate(snapshot: DeviceLocationSnapshot) {
        val coord = snapshot.coordinate
        if (!coord.isValid) return
        val cell = UtmUtil.cellFor(coord.latitude, coord.longitude)
        val utmCode = cell?.hok?.let(StationAnchorResolver::normalizeUtm).orEmpty()
        val quadrant = cell?.kwadrant?.let(StationAnchorResolver::normalizeQuadrant).orEmpty()
        val nowMillis = snapshot.timestampMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()

        _uiState.update { state ->
            val nextTrail = appendTrailPoint(state.trailPoints, coord, snapshot.accuracyMeters)
            val pulseActive = evaluateSmartArrivalPulse(
                coord = coord,
                utmCode = utmCode,
                quadrant = quadrant,
                nowMillis = nowMillis,
                state = state,
            )

            val shouldMoveCamera = state.isFollowingGps && state.draftPin == null
            val nextCamera = if (shouldMoveCamera) {
                val targetZoom = if (!hasCenteredInitialCamera) {
                    hasCenteredInitialCamera = true
                    FOLLOW_INITIAL_ZOOM
                } else {
                    state.currentZoom.coerceIn(12.0, 18.5)
                }
                MapCameraSpec(
                    center = coord,
                    zoom = targetZoom,
                    orientationDegrees = 0f,
                    requestId = ++cameraRequestCounter,
                    animate = hasCenteredInitialCamera,
                )
            } else {
                state.camera
            }

            // Werk live tether van eventuele actieve draftPin bij met actuele GPS-positie
            val refreshedDraft = state.draftPin?.let { draft ->
                val (dist, bearing) = GeoMath.distanceAndBearing(
                    coord.latitude,
                    coord.longitude,
                    draft.coordinate.latitude,
                    draft.coordinate.longitude,
                )
                draft.copy(
                    originGpsCoordinate = coord,
                    originGpsAccuracyMeters = snapshot.accuracyMeters,
                    displacementFromGpsMeters = dist,
                    bearingFromGpsCardinal = ScoutStationsStrings.cardinalDirection(bearing),
                )
            }

            state.copy(
                currentLocation = snapshot,
                currentUtmCode = utmCode,
                currentQuadrant = quadrant,
                trailPoints = nextTrail,
                smartArrivalPulseActive = pulseActive,
                camera = nextCamera,
                draftPin = refreshedDraft,
            )
        }
    }

    private fun startDraftAt(
        coordinate: GeoCoordinate,
        isFieldOrigin: Boolean,
        editingStationId: String?,
        smartZoom: Boolean,
    ) {
        val state = _uiState.value
        val gps = state.currentLocation
        val (resolvedCoord, snappedHist) = applyHistoricalMagneticSnap(
            rawCoordinate = coordinate,
            historicalStations = state.historicalStations,
            wasAlreadySnapped = false,
        )
        val draft = buildDraftPin(
            coordinate = resolvedCoord,
            state = state,
            isFieldOrigin = isFieldOrigin,
            editingStationId = editingStationId,
            originGpsCoordinate = gps?.coordinate,
            originGpsAccuracyMeters = gps?.accuracyMeters,
            snappedHistoricalPoint = snappedHist,
            isDragging = false,
        ) ?: run {
            _events.trySend(
                ScoutUiEvent.ShowMessage("Het UTM-hok voor deze positie kon niet worden bepaald."),
            )
            return
        }

        val targetZoom = if (smartZoom && state.currentZoom < SMART_DRAFT_ZOOM_THRESHOLD) {
            SMART_DRAFT_ZOOM
        } else {
            state.currentZoom
        }

        _uiState.update { cur ->
            cur.copy(
                draftPin = draft,
                selectedStationId = null,
                isFollowingGps = false,
                smartArrivalPulseActive = false,
                camera = MapCameraSpec(
                    center = resolvedCoord,
                    zoom = targetZoom,
                    orientationDegrees = 0f,
                    requestId = ++cameraRequestCounter,
                    animate = true,
                ),
            )
        }
        _events.trySend(ScoutUiEvent.HapticGrab)
    }

    private fun buildDraftPin(
        coordinate: GeoCoordinate,
        state: ScoutStationsUiState,
        isFieldOrigin: Boolean,
        editingStationId: String?,
        originGpsCoordinate: GeoCoordinate?,
        originGpsAccuracyMeters: Float?,
        snappedHistoricalPoint: GeoCoordinate?,
        isDragging: Boolean,
    ): ScoutDraftPin? {
        val cell = UtmUtil.cellFor(coordinate.latitude, coordinate.longitude) ?: return null
        val normUtm = StationAnchorResolver.normalizeUtm(cell.hok)
        val normQuad = StationAnchorResolver.normalizeQuadrant(cell.kwadrant)
        if (normUtm.isEmpty() || normQuad.isEmpty()) return null

        val assignedCodes = state.assignedBlockDisplayCodes
        val isOutside = assignedCodes.isNotEmpty() && normUtm !in assignedCodes
        val existingInTarget = state.plannedStations.firstOrNull {
            it.utmCode == normUtm && it.quadrant == normQuad
        }

        // Zoek dichtstbijzijnde *andere* geplande standplaats voor live overlap-bewaking (< 300 m)
        var nearestDist: Double? = null
        var nearestLabel = ""
        state.plannedStations.forEach { other ->
            if (other.id == editingStationId) return@forEach
            if (other.utmCode == normUtm && other.quadrant == normQuad) return@forEach
            val d = GeoMath.distanceMeters(
                coordinate.latitude,
                coordinate.longitude,
                other.latitude,
                other.longitude,
            )
            if (nearestDist == null || d < nearestDist!!) {
                nearestDist = d
                nearestLabel = "${other.utmCode} · Q${other.quadrant}"
            }
        }

        val (displacement, cardinal) = if (originGpsCoordinate != null && originGpsCoordinate.isValid) {
            val (d, b) = GeoMath.distanceAndBearing(
                originGpsCoordinate.latitude,
                originGpsCoordinate.longitude,
                coordinate.latitude,
                coordinate.longitude,
            )
            d to ScoutStationsStrings.cardinalDirection(b)
        } else {
            0.0 to ""
        }

        return ScoutDraftPin(
            coordinate = coordinate,
            utmCode = normUtm,
            quadrant = normQuad,
            originGpsCoordinate = originGpsCoordinate,
            originGpsAccuracyMeters = originGpsAccuracyMeters,
            isFieldOrigin = isFieldOrigin,
            editingStationId = editingStationId,
            snappedHistoricalPoint = snappedHistoricalPoint,
            isOutsideAssignedBlocks = isOutside,
            existingStationInTargetQuadrant = existingInTarget,
            nearestOtherPlannedDistanceMeters = nearestDist,
            nearestOtherPlannedLabel = nearestLabel,
            displacementFromGpsMeters = displacement,
            bearingFromGpsCardinal = cardinal,
            isDragging = isDragging,
        )
    }

    private fun applyHistoricalMagneticSnap(
        rawCoordinate: GeoCoordinate,
        historicalStations: List<StationAnchorResolver.CanonicalStation>,
        wasAlreadySnapped: Boolean,
    ): Pair<GeoCoordinate, GeoCoordinate?> {
        if (historicalStations.isEmpty()) return rawCoordinate to null
        val snapRadius = if (wasAlreadySnapped) HISTORICAL_SNAP_RELEASE_METERS else HISTORICAL_SNAP_CAPTURE_METERS
        var best: StationAnchorResolver.CanonicalStation? = null
        var bestDist = Double.MAX_VALUE
        historicalStations.forEach { station ->
            val d = GeoMath.distanceMeters(
                rawCoordinate.latitude,
                rawCoordinate.longitude,
                station.latitude,
                station.longitude,
            )
            if (d <= snapRadius && d < bestDist) {
                best = station
                bestDist = d
            }
        }
        return if (best != null) {
            val snapped = GeoCoordinate(best!!.latitude, best!!.longitude)
            snapped to snapped
        } else {
            rawCoordinate to null
        }
    }

    private fun appendTrailPoint(
        current: List<GeoCoordinate>,
        next: GeoCoordinate,
        accuracyMeters: Float?,
    ): List<GeoCoordinate> {
        if (accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters > TRAIL_MAX_ACCURACY_METERS) {
            return current
        }
        val last = current.lastOrNull()
        if (last != null) {
            val moved = GeoMath.distanceMeters(last.latitude, last.longitude, next.latitude, next.longitude)
            if (moved < TRAIL_MIN_STEP_METERS) return current
        }
        val appended = current + next
        return if (appended.size > MAX_TRAIL_POINTS) {
            appended.subList(appended.size - MAX_TRAIL_POINTS, appended.size)
        } else {
            appended
        }
    }

    private fun evaluateSmartArrivalPulse(
        coord: GeoCoordinate,
        utmCode: String,
        quadrant: String,
        nowMillis: Long,
        state: ScoutStationsUiState,
    ): Boolean {
        if (state.draftPin != null || utmCode.isBlank() || quadrant.isBlank()) {
            stationaryAnchor = null
            stationarySinceMillis = 0L
            return false
        }
        val assigned = state.assignedBlockDisplayCodes
        val isUnscoutedAssigned = (assigned.isEmpty() || utmCode in assigned) &&
            state.plannedStations.none { it.utmCode == utmCode && it.quadrant == quadrant }
        if (!isUnscoutedAssigned) {
            stationaryAnchor = null
            stationarySinceMillis = 0L
            return false
        }
        val quadKey = "$utmCode:$quadrant"
        val anchor = stationaryAnchor
        if (anchor == null ||
            lastPulseQuadrantKey != quadKey ||
            GeoMath.distanceMeters(anchor.latitude, anchor.longitude, coord.latitude, coord.longitude) > STATIONARY_RADIUS_METERS
        ) {
            stationaryAnchor = coord
            stationarySinceMillis = nowMillis
            lastPulseQuadrantKey = quadKey
            return false
        }
        return (nowMillis - stationarySinceMillis) >= SMART_ARRIVAL_DWELL_MS
    }

    private fun scheduleUtmGridUpdate(
        center: GeoCoordinate,
        zoom: Double,
        bounds: BoundingBoxData,
    ) {
        val blocks = _uiState.value.assignedBlocks
        val key = "${(center.latitude * 500).toInt()}:${(center.longitude * 500).toInt()}:${(zoom * 2).toInt()}:${blocks.size}"
        if (key == lastGridKey) return
        lastGridKey = key
        gridJob?.cancel()
        gridJob = viewModelScope.launch {
            val grid = withContext(Dispatchers.Default) {
                UtmGridCalculator.compute(
                    center = center,
                    boundingBox = bounds,
                    zoomLevel = zoom,
                    includeSubGrid = true,
                    assignedBlocks = blocks,
                )
            }
            _uiState.update { it.copy(utmGrid = grid) }
        }
    }

    private fun buildAssignedBlocksCamera(blockCodes: Set<String>): MapCameraSpec? {
        val corners = runCatching {
            AssignedRouteGeometry.fromCodes(blockCodes).flatMap { it.corners }
        }.getOrDefault(emptyList()).filter { it.isValid }
        if (corners.isEmpty()) return null
        val box = BoundingBoxData(
            latNorth = corners.maxOf { it.latitude },
            lonEast = corners.maxOf { it.longitude },
            latSouth = corners.minOf { it.latitude },
            lonWest = corners.minOf { it.longitude },
        )
        return MapCameraSpec(
            center = GeoCoordinate(
                latitude = (box.latNorth + box.latSouth) / 2.0,
                longitude = (box.lonEast + box.lonWest) / 2.0,
            ),
            zoom = 13.5,
            orientationDegrees = 0f,
            boundingBoxRequest = MapBoundingBoxRequest(
                box = box,
                paddingPx = 96,
                maxZoom = 15.5,
                animate = false,
                requestId = ++cameraRequestCounter,
            ),
            requestId = ++cameraRequestCounter,
        )
    }

    companion object {
        private const val FOLLOW_INITIAL_ZOOM = 16.0
        private const val FOLLOW_ZOOM_MIN = 15.5
        private const val JUMP_TO_QUADRANT_ZOOM = 16.2
        private const val SMART_DRAFT_ZOOM_THRESHOLD = 15.5
        private const val SMART_DRAFT_ZOOM = 16.8

        private const val HISTORICAL_SNAP_CAPTURE_METERS = 18.0
        private const val HISTORICAL_SNAP_RELEASE_METERS = 24.0

        private const val TRAIL_MIN_STEP_METERS = 8.0
        private const val TRAIL_MAX_ACCURACY_METERS = 40f
        private const val MAX_TRAIL_POINTS = 600

        private const val STATIONARY_RADIUS_METERS = 6.0
        private const val SMART_ARRIVAL_DWELL_MS = 4_000L
    }
}
