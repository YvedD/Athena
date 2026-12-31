package be.npmiddenkust.athena.feature.fieldmap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.AssignedRouteGeometry
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.NightVisionPreferencesRepository
import be.npmiddenkust.athena.ProjectDataSyncManager
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.VoiceObservationParser
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridCalculator
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
import be.npmiddenkust.athena.platform.ProtocolAudioController
import be.npmiddenkust.athena.platform.ProtocolSnapshot
import be.npmiddenkust.athena.platform.VoiceCaptureController
import be.npmiddenkust.athena.platform.VoiceCaptureError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Multiplatform ViewModel voor de roterende Veldkaart en de Overzichtskaart.
 *
 * Orkestreert [ProtocolSessionCoordinator], [SimultaneousPlacementCoordinator],
 * [FieldMapObservationCoordinator], [FieldMapSceneBuilder], [FieldMapSpatialHelper],
 * Room-data + [ObservationDataEvents], spraakherkenning en kompas/GPS.
 */
@OptIn(ExperimentalTime::class)
class FieldMapViewModel(
    surveyDao: SurveyDao,
    fieldVisitRepository: FieldSurveyVisitRepository,
    stationVisitRepository: StationVisitRepository,
    observationBatchRepository: ObservationBatchRepository,
    private val userProfileRepository: UserProfileRepository,
    private val nightVisionPreferencesRepository: NightVisionPreferencesRepository,
    private val locationAndCompassProvider: LocationAndCompassProvider,
    private val voiceCaptureController: VoiceCaptureController,
    private val protocolAudioController: ProtocolAudioController,
    projectDataSyncManager: ProjectDataSyncManager? = null,
    initialThemeMode: NightVisionMode = NightVisionMode.DAY,
    subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    onProjectDataChanged: () -> Unit = {},
    private val onPersistThemeMode: ((NightVisionMode) -> Unit)? = null,
) : ViewModel() {

    val simultaneousCoordinator = SimultaneousPlacementCoordinator(
        surveyDao = surveyDao,
        observationBatchRepository = observationBatchRepository,
        projectDataSyncManager = projectDataSyncManager,
        onProjectDataChanged = onProjectDataChanged,
    )

    val protocolCoordinator = ProtocolSessionCoordinator(
        fieldVisitRepository = fieldVisitRepository,
        stationVisitRepository = stationVisitRepository,
        protocolAudioController = protocolAudioController,
        projectDataSyncManager = projectDataSyncManager,
        onProjectDataChanged = onProjectDataChanged,
    )

    private val observationCoordinator = FieldMapObservationCoordinator(
        surveyDao = surveyDao,
        fieldVisitRepository = fieldVisitRepository,
        observationBatchRepository = observationBatchRepository,
        protocolCoordinator = protocolCoordinator,
        projectDataSyncManager = projectDataSyncManager,
        onProjectDataChanged = onProjectDataChanged,
    )

    private val _uiState = MutableStateFlow(
        FieldMapUiState(
            themeMode = initialThemeMode,
            subGridLineStyle = subGridLineStyle,
            protocol = protocolAudioController.snapshot.value,
        ),
    )
    val uiState: StateFlow<FieldMapUiState> = _uiState.asStateFlow()

    private val _events = Channel<FieldMapEvent>(Channel.BUFFERED)
    val events: Flow<FieldMapEvent> = _events.receiveAsFlow()

    private var cameraRequestCounter = 1L
    private var gridJob: Job? = null
    private var lastGridKey: String? = null
    private var lastKeepScreenOn: Boolean = false

    private var frozenVoiceHeading: Float? = null
    private var voiceBeginningHeadingUpdated: Boolean = false
    private var voiceProtocolSnapshot: ProtocolSnapshot? = null
    private var voiceCaptureTimestampMillis: Long = 0L

    init {
        viewModelScope.launch { ObservationDataEvents.dataVersion.collect { reloadRoomData() } }
        observeUserProfile()
        observeProtocolSnapshot()
        observeLocationAndCompass()
        viewModelScope.launch {
            voiceCaptureController.state.collect { voiceState ->
                _uiState.update { it.copy(voiceCaptureState = voiceState) }
            }
        }
    }

    fun buildMapScene(state: FieldMapUiState = _uiState.value): AthenaMapScene =
        FieldMapSceneBuilder.buildScene(state)

    fun startHardwareTracking() {
        if (_uiState.value.isOverviewMode || !locationAndCompassProvider.hasLocationPermission()) return
        locationAndCompassProvider.startUpdates()
        locationAndCompassProvider.getLastKnownLocation()?.let { snap ->
            _uiState.update { it.copy(currentLocation = snap) }
        }
    }

    fun stopHardwareTracking() = locationAndCompassProvider.stopUpdates()

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            startHardwareTracking()
            if (protocolCoordinator.pendingAutoStartOnFirstGpsFix) {
                locationAndCompassProvider.getLastKnownLocation()?.coordinate?.let(::onFirstGpsFixAvailable)
            }
        } else {
            protocolCoordinator.cancelWaitingForGpsFix()
            _uiState.update {
                it.copy(
                    pendingAutoStartProtocolOnFirstGpsFix = false,
                    gpsStatusText = "Locatietoestemming geweigerd",
                )
            }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        if (granted) startVoiceCapture() else emitMessage("Microfoontoestemming geweigerd")
    }

    fun applyLaunchMode(mode: FieldMapLaunchMode) {
        when (mode) {
            FieldMapLaunchMode.START_PROTOCOL -> requestStartProtocol()
            FieldMapLaunchMode.OVERVIEW -> setOverviewMode(true)
            FieldMapLaunchMode.DEFAULT -> {
                if (!locationAndCompassProvider.hasLocationPermission()) {
                    _events.trySend(FieldMapEvent.RequestLocationPermission)
                } else {
                    startHardwareTracking()
                }
            }
        }
    }

    fun setDayMode(enabled: Boolean) =
        applyThemeMode(if (enabled) NightVisionMode.DAY else NightVisionMode.DARK, satellite = false)

    fun setRedLightMode(enabled: Boolean) {
        viewModelScope.launch {
            val target = if (enabled) NightVisionMode.RED_LIGHT else resolveNonRedFallbackMode()
            applyThemeMode(target, satellite = if (enabled) false else _uiState.value.isSatelliteMode)
        }
    }

    fun setSatelliteMode(enabled: Boolean) {
        viewModelScope.launch {
            val cur = _uiState.value
            if (cur.isSatelliteMode == enabled) return@launch
            val theme = if (enabled && cur.themeMode == NightVisionMode.RED_LIGHT) {
                resolveNonRedFallbackMode()
            } else {
                cur.themeMode
            }
            applyThemeMode(theme, satellite = enabled)
        }
    }

    /** Directe Dag/Nacht-toggle in de protocol-overlay (`master`-commit `e5e0645`). */
    fun toggleProtocolDayNightMode() {
        val cur = _uiState.value
        val next = if (cur.themeMode == NightVisionMode.DAY && !cur.isSatelliteMode) {
            NightVisionMode.DARK
        } else {
            NightVisionMode.DAY
        }
        applyThemeMode(next, satellite = false)
    }

    fun setShowSubGrid500m(enabled: Boolean) = _uiState.update { it.copy(showSubGrid500m = enabled) }

    fun setOverviewMode(enabled: Boolean) {
        val cur = _uiState.value
        val today = SurveyNightClock.surveyNightDate(Clock.System.now().toEpochMilliseconds())
        if (enabled) {
            protocolCoordinator.cancelWaitingForGpsFix()
            stopHardwareTracking()
            val cam = FieldMapSpatialHelper.buildOverviewCamera(
                observations = cur.observations,
                stationVisits = cur.stationVisits,
                requestId = ++cameraRequestCounter,
                animate = true,
            )
            val completed = FieldMapSpatialHelper.computeCompletedQuadrants(
                cur.stationVisits,
                cur.observations,
                onlyTonight = false,
                todayNightDate = today,
            )
            _uiState.update { s ->
                s.copy(
                    mode = FieldMapMode.OVERVIEW,
                    simultaneousSession = null,
                    pendingAutoStartProtocolOnFirstGpsFix = false,
                    completedQuadrants = completed,
                    camera = cam ?: s.camera.copy(orientationDegrees = 0f, requestId = ++cameraRequestCounter),
                )
            }
        } else {
            val completed = FieldMapSpatialHelper.computeCompletedQuadrants(
                cur.stationVisits,
                cur.observations,
                onlyTonight = true,
                todayNightDate = today,
            )
            _uiState.update { s ->
                s.copy(
                    mode = FieldMapMode.FIELDWORK,
                    completedQuadrants = completed,
                    camera = MapCameraSpec(
                        center = s.fieldMapCenter,
                        zoom = 14.0,
                        orientationDegrees = if (s.isMapRotationFrozen) {
                            s.camera.orientationDegrees
                        } else {
                            ((360f - s.currentHeadingDegrees) % 360f + 360f) % 360f
                        },
                        requestId = ++cameraRequestCounter,
                        animate = false,
                    ),
                )
            }
            startHardwareTracking()
        }
    }

    fun toggleMapRotationFrozen() {
        val nextFrozen = !_uiState.value.isMapRotationFrozen
        _uiState.update { s ->
            val nextOrientation = when {
                s.isOverviewMode -> 0f
                nextFrozen -> s.camera.orientationDegrees
                else -> ((360f - s.currentHeadingDegrees) % 360f + 360f) % 360f
            }
            s.copy(
                isMapRotationFrozen = nextFrozen,
                camera = s.camera.copy(orientationDegrees = nextOrientation),
            )
        }
        emitMessage(
            if (nextFrozen) {
                "Kaartrotatie bevroren (draait niet meer mee met kompas)"
            } else {
                "Kaartrotatie vrijgegeven (draait weer mee met kompas)"
            },
        )
    }

    fun centerOnLocationOrStation() {
        val state = _uiState.value
        if (state.isOverviewMode) {
            val cam = FieldMapSpatialHelper.buildOverviewCamera(
                observations = state.observations,
                stationVisits = state.stationVisits,
                requestId = ++cameraRequestCounter,
                animate = true,
            )
            if (cam != null) {
                _uiState.update { it.copy(camera = cam) }
            } else {
                emitMessage("Geen standplaatsen of waarnemingen met kaartlocatie")
            }
            return
        }
        val target = FieldMapSceneBuilder.resolveAnchoredObserverPosition(state)
        if (target != null) {
            moveCamera(target, zoom = maxOf(state.camera.zoom, 15.0), animate = true)
        } else {
            _events.trySend(FieldMapEvent.RequestLocationPermission)
        }
    }

    fun openManualObservation() {
        val state = _uiState.value
        if (state.isOverviewMode) return
        val point = FieldMapSceneBuilder.resolveAnchoredObserverPosition(state) ?: state.lastCenter
        openManualObservationAtTap(point = point, hasExplicitTargetPin = false)
    }

    fun syncThemeModeFromHost(mode: NightVisionMode) {
        val cur = _uiState.value
        if (cur.themeMode == mode) return
        _uiState.update {
            it.copy(
                themeMode = mode,
                isSatelliteMode = if (mode == NightVisionMode.RED_LIGHT) false else it.isSatelliteMode,
            )
        }
    }

    fun onMapViewportChanged(
        center: GeoCoordinate,
        zoom: Double,
        boundingBox: BoundingBoxData,
        screenSamples: List<GeoCoordinate> = emptyList(),
    ) {
        if (!center.isValid || !boundingBox.isValid) return
        val state = _uiState.value
        _uiState.update {
            it.copy(
                lastCenter = center,
                fieldMapCenter = if (it.isOverviewMode) it.fieldMapCenter else center,
            )
        }
        val key = "${(center.latitude * 1e5).roundToLong()}:${(center.longitude * 1e5).roundToLong()}:" +
            "${(boundingBox.latSouth * 1e4).roundToLong()}:${(boundingBox.latNorth * 1e4).roundToLong()}:" +
            "${(boundingBox.lonWest * 1e4).roundToLong()}:${(boundingBox.lonEast * 1e4).roundToLong()}:" +
            "${(zoom * 10.0).roundToLong()}:${state.showSubGrid500m}:${state.assignedBlocks.size}"
        if (key == lastGridKey) return
        lastGridKey = key

        gridJob?.cancel()
        val assigned = state.assignedBlocks
        val includeSub = state.showSubGrid500m
        gridJob = viewModelScope.launch {
            val grid = withContext(Dispatchers.Default) {
                UtmGridCalculator.computeCancellable(
                    center = center,
                    boundingBox = boundingBox,
                    zoomLevel = zoom,
                    includeSubGrid = includeSub,
                    assignedBlocks = assigned,
                    screenSamples = screenSamples,
                )
            } ?: return@launch
            val today = SurveyNightClock.surveyNightDate(Clock.System.now().toEpochMilliseconds())
            _uiState.update { cur ->
                cur.copy(
                    utmGrid = grid,
                    currentDisplayedUtmCode = grid.centerUtmCode,
                    currentDisplayedQuadrant = grid.centerQuadrant,
                    currentUtmQuadrantProgress = FieldMapSpatialHelper.computeTonightQuadrantProgress(
                        grid.centerUtmCode,
                        cur.stationVisits,
                        cur.observations,
                        today,
                    ),
                )
            }
        }
    }

    fun onMarkerClick(marker: MapMarkerModel) {
        val state = _uiState.value
        if (state.isOverviewMode) return
        val obs = state.observations.firstOrNull { it.id == marker.id } ?: return
        _uiState.update { it.copy(dialogState = FieldMapDialogState.ObservationActions(obs)) }
    }

    fun onMapTap(
        point: GeoCoordinate,
        visibleBounds: BoundingBoxData? = null,
        viewportWidthDp: Float = 0f,
        viewportHeightDp: Float = 0f,
        zoom: Double = _uiState.value.camera.zoom,
    ) {
        if (!point.isValid) return
        val state = _uiState.value
        state.simultaneousSession?.let { session ->
            when (val res = simultaneousCoordinator.handleMapTap(session, point, state.protocol)) {
                is SimultaneousTapResult.Error -> emitMessage(res.message, isLong = true)
                is SimultaneousTapResult.PendingConfirmation ->
                    _uiState.update { it.copy(dialogState = FieldMapDialogState.SimultaneousPointConfirm(res.point)) }
            }
            return
        }
        state.activeOwlPickRequest?.let { pick ->
            _uiState.update { it.copy(activeOwlPickRequest = null) }
            openPickedProtocolObservation(pick, point)
            return
        }
        state.pendingLocationPick?.let { pending ->
            val updated = FieldMapHelpers.cloneObservationEntity(pending.observation)
            ObservationGeometryHelper.applyTargetLocation(updated, point.latitude, point.longitude, "MAP")
            _uiState.update {
                it.copy(
                    pendingLocationPick = null,
                    activeObservationEditor = pending.copy(
                        observation = updated,
                        hasExplicitTargetPin = true,
                    ),
                )
            }
            return
        }
        if (state.isOverviewMode) return

        val hit = FieldMapSpatialHelper.hitTestObservation(
            point,
            state.observations,
            visibleBounds,
            viewportWidthDp,
            viewportHeightDp,
            zoom,
        )
        if (hit != null) {
            _uiState.update { it.copy(dialogState = FieldMapDialogState.ObservationActions(hit)) }
            return
        }
        openManualObservationAtTap(point)
    }

    fun requestStartProtocol() {
        if (_uiState.value.isOverviewMode) setOverviewMode(false)
        viewModelScope.launch {
            val state = _uiState.value
            val fix = state.currentLocation?.coordinate ?: locationAndCompassProvider.getLastKnownLocation()?.coordinate
            when (
                val res = protocolCoordinator.evaluateProtocolStart(
                    currentLocation = fix,
                    hasLocationPermission = locationAndCompassProvider.hasLocationPermission(),
                    currentProtocol = state.protocol,
                )
            ) {
                is ProtocolStartCheckResult.AlreadyActive -> {
                    _uiState.update {
                        it.copy(pendingAutoStartProtocolOnFirstGpsFix = false, isProtocolOverlayCollapsed = false)
                    }
                    res.stationPoint?.let { moveCamera(it, maxOf(state.camera.zoom, 15.0), animate = true) }
                }
                ProtocolStartCheckResult.AlreadyStarting -> emitMessage("Er loopt al een veldprotocol. Rond dat eerst af.")
                ProtocolStartCheckResult.NeedLocationPermission -> {
                    _uiState.update { it.copy(pendingAutoStartProtocolOnFirstGpsFix = true) }
                    _events.trySend(FieldMapEvent.RequestLocationPermission)
                }
                ProtocolStartCheckResult.WaitingForGpsFix -> {
                    startHardwareTracking()
                    _uiState.update { it.copy(pendingAutoStartProtocolOnFirstGpsFix = true) }
                }
                is ProtocolStartCheckResult.InvalidUtm -> emitMessage(res.message, isLong = true)
                is ProtocolStartCheckResult.ConfirmNewStation -> _uiState.update {
                    it.copy(
                        dialogState = FieldMapDialogState.NewStationConfirm(
                            res.regularAnchor,
                            res.distanceMeters,
                            res.candidateStart,
                        ),
                    )
                }
                is ProtocolStartCheckResult.ReadyToLaunch -> {
                    res.reusedStationMessage?.let { emitMessage(it) }
                    _events.trySend(FieldMapEvent.RequestNotificationPermission(res.request))
                }
            }
        }
    }

    fun confirmNewStationStart() {
        val dialog = _uiState.value.dialogState as? FieldMapDialogState.NewStationConfirm ?: return
        _uiState.update { it.copy(dialogState = FieldMapDialogState.None) }
        _events.trySend(FieldMapEvent.RequestNotificationPermission(dialog.candidateStart))
    }

    fun proceedWithProtocolLaunch(request: PendingProtocolStart) {
        viewModelScope.launch {
            _uiState.update { it.copy(isStartingProtocol = true) }
            try {
                val savedVisit = protocolCoordinator.launchProtocol(request) ?: return@launch
                // Master-commit e5e0645: bij protocolstart standaard naar Dagweergave schakelen.
                applyThemeMode(NightVisionMode.DAY, satellite = false)
                _uiState.update { cur ->
                    cur.copy(
                        stationVisits = cur.stationVisits.filterNot { it.id == savedVisit.id } + savedVisit,
                        pendingAutoStartProtocolOnFirstGpsFix = false,
                    )
                }
                moveCamera(
                    GeoCoordinate(request.latitude, request.longitude),
                    maxOf(_uiState.value.camera.zoom, 15.0),
                    animate = true,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emitMessage("Standplaats kon niet worden vastgelegd: ${error.message ?: "onbekende fout"}", true)
            } finally {
                _uiState.update { it.copy(isStartingProtocol = false) }
            }
        }
    }

    fun cancelGpsWaitForProtocol() {
        protocolCoordinator.cancelWaitingForGpsFix()
        _uiState.update { it.copy(pendingAutoStartProtocolOnFirstGpsFix = false) }
    }

    fun toggleProtocolOverlayCollapsed() =
        _uiState.update { it.copy(isProtocolOverlayCollapsed = !it.isProtocolOverlayCollapsed) }

    fun playOrResumeProtocol() = protocolCoordinator.playOrResume()

    fun pauseProtocol() {
        protocolCoordinator.pausePlayback()?.let { type ->
            _uiState.update { it.copy(dialogState = ProtocolSessionCoordinator.buildProtocolInfoDialog(type)) }
        }
    }

    fun stopPlaybackAndPostListen() {
        protocolCoordinator.stopPlaybackAndPostListen()?.let { type ->
            _uiState.update { it.copy(dialogState = ProtocolSessionCoordinator.buildProtocolInfoDialog(type)) }
        }
    }

    fun cancelReadyProtocol() {
        val protocol = _uiState.value.protocol
        if (!protocol.phase.isActive) return
        if (protocol.stationVisitId.isNotBlank() && protocolCoordinator.protocolSessionObservationCount == 0) {
            viewModelScope.launch { runCatching { protocolCoordinator.deleteStationVisitIfEmpty(protocol.stationVisitId) } }
        }
        _uiState.update { it.copy(activeOwlPickRequest = null, dialogState = FieldMapDialogState.None) }
        protocolCoordinator.cancelProtocol()
    }

    fun abortForTawnyOwl() = protocolCoordinator.abortForTawnyOwl()

    fun finishProtocolEarly() = protocolCoordinator.finishEarly()

    /** Snelkeuze-actie (`quickPickLittleOwl`, `master`-commit `e5e0645`). */
    fun quickPickLittleOwl() {
        val pick = protocolCoordinator.quickPickLittleOwl(_uiState.value.protocol) ?: return
        _uiState.update {
            it.copy(
                activeOwlPickRequest = pick,
                isProtocolOverlayCollapsed = true,
                dialogState = FieldMapDialogState.None,
            )
        }
    }

    fun startExtraProtocolObservation() {
        val p = _uiState.value.protocol
        if (p.phase != ProtocolPhase.POST_LISTEN) return
        val pick = protocolCoordinator.createOwlPickRequest(p, true, FieldMapHelpers.SPECIES_LITTLE_OWL, true)
        _uiState.update { it.copy(activeOwlPickRequest = pick, isProtocolOverlayCollapsed = true) }
    }

    fun startRegisterTawnyOwl() {
        val pick = protocolCoordinator.createOwlPickRequest(
            _uiState.value.protocol,
            isExtra = true,
            species = FieldMapHelpers.SPECIES_TAWNY_OWL,
            isProtocolObservation = false,
        )
        _uiState.update { it.copy(activeOwlPickRequest = pick, isProtocolOverlayCollapsed = true) }
    }

    fun saveNullStationVisit() {
        val state = _uiState.value
        val protocol = state.protocol
        if (protocol.stationUtmCode.isBlank() ||
            (protocol.protocolStartedAtMillis > 0L &&
                protocolCoordinator.stationVisitRecordedForSessionMillis == protocol.protocolStartedAtMillis)
        ) {
            protocolCoordinator.resetToIdle()
            return
        }
        val existingRound = protocolCoordinator.resolveSessionRound(protocol, state.stationVisits)
        if (existingRound in 1..3) {
            persistStationVisitOutcome(
                snapshot = protocol,
                outcome = StationVisitEntity.OUTCOME_NO_RESPONSE,
                notes = "",
                roundNumber = existingRound,
                closeAfterSave = true,
                successMessage = { v ->
                    "Nulwaarneming opgeslagen voor UTM ${v.utmCode} · kw. ${v.quadrant} (ronde ${v.roundNumber})"
                },
            )
        } else {
            viewModelScope.launch {
                val req = protocolCoordinator.buildSelectRoundRequest(
                    snapshot = protocol,
                    context = SelectRoundDialogContext.NULL_STATION_VISIT,
                    subtitle = "Kies tot welke telronde deze nulwaarneming behoort " +
                        "(UTM ${protocol.stationUtmCode} · kw. ${protocol.stationQuadrant.ifBlank { "-" }})",
                )
                _uiState.update { it.copy(dialogState = FieldMapDialogState.SelectRound(req)) }
            }
        }
    }

    fun requestCloseProtocol() {
        val p = _uiState.value.protocol
        val hasUnsaved = p.stationVisitId.isNotBlank() &&
            protocolCoordinator.protocolSessionObservationCount == 0 &&
            (p.protocolStartedAtMillis == 0L ||
                protocolCoordinator.stationVisitRecordedForSessionMillis != p.protocolStartedAtMillis)
        if (hasUnsaved && p.phase == ProtocolPhase.COMPLETED) {
            _uiState.update { it.copy(dialogState = FieldMapDialogState.ConfirmDiscardProtocol(p.stationVisitId)) }
            return
        }
        if (hasUnsaved && p.phase == ProtocolPhase.ERROR) {
            viewModelScope.launch { runCatching { protocolCoordinator.deleteStationVisitIfEmpty(p.stationVisitId) } }
        }
        _uiState.update { it.copy(activeOwlPickRequest = null, dialogState = FieldMapDialogState.None) }
        protocolCoordinator.resetToIdle()
    }

    fun confirmDiscardProtocol() {
        val dialog = _uiState.value.dialogState as? FieldMapDialogState.ConfirmDiscardProtocol ?: return
        viewModelScope.launch { runCatching { protocolCoordinator.deleteStationVisitIfEmpty(dialog.stationVisitId) } }
        _uiState.update { it.copy(activeOwlPickRequest = null, dialogState = FieldMapDialogState.None) }
        protocolCoordinator.resetToIdle()
    }

    fun onHardwareButtonPressed(): Boolean = protocolCoordinator.handleHardwareTrigger()

    fun startVoiceCapture() {
        if (!voiceCaptureController.hasRecordPermission()) {
            _events.trySend(FieldMapEvent.RequestAudioPermission)
            return
        }
        if (!voiceCaptureController.isAvailable()) {
            emitMessage("Spraakherkenning niet beschikbaar op dit toestel", isLong = true)
            return
        }
        resetVoiceCaptureMetadata()
        voiceProtocolSnapshot = _uiState.value.protocol.takeIf { it.phase.isActive }
        voiceCaptureTimestampMillis = Clock.System.now().toEpochMilliseconds()

        voiceCaptureController.startListening(
            languageTag = "nl-BE",
            preferOffline = true,
            onReadyForSpeech = {
                frozenVoiceHeading = _uiState.value.currentHeadingDegrees
                voiceBeginningHeadingUpdated = false
                voiceCaptureTimestampMillis = Clock.System.now().toEpochMilliseconds()
                _uiState.value.protocol.takeIf { it.phase.isActive }?.let { voiceProtocolSnapshot = it }
            },
            onSpeechStarted = {
                if (!voiceBeginningHeadingUpdated) {
                    frozenVoiceHeading = _uiState.value.currentHeadingDegrees
                    voiceBeginningHeadingUpdated = true
                }
            },
            onResults = { candidates ->
                val frozen = frozenVoiceHeading
                val capturedProtocol = voiceProtocolSnapshot
                val capturedAt = voiceCaptureTimestampMillis.takeIf { it > 0L }
                    ?: Clock.System.now().toEpochMilliseconds()
                resetVoiceCaptureMetadata()
                handleVoiceCandidates(candidates, frozen, capturedProtocol, capturedAt)
            },
            onError = { error ->
                resetVoiceCaptureMetadata()
                when (error) {
                    VoiceCaptureError.PERMISSION_DENIED -> _events.trySend(FieldMapEvent.RequestAudioPermission)
                    VoiceCaptureError.UNAVAILABLE -> emitMessage("Spraakherkenning niet beschikbaar op dit toestel", true)
                    VoiceCaptureError.NOTHING_HEARD, VoiceCaptureError.RECOGNITION_FAILED ->
                        emitMessage("Niets verstaan, probeer opnieuw")
                }
            },
        )
    }

    fun saveObservationFromEditor(
        edited: ObservationEntity,
        linkedSimultaneousIds: List<String>,
        onComplete: (Result<Unit>) -> Unit = {},
    ) {
        val draft = _uiState.value.activeObservationEditor ?: return
        viewModelScope.launch {
            try {
                observationCoordinator.saveDraft(draft, edited, linkedSimultaneousIds)
                if (!draft.isEditExisting && draft.isProtocolObservation) {
                    val count = protocolCoordinator.incrementSessionObservationCount()
                    _uiState.update { s ->
                        s.copy(
                            protocolSessionObservationCount = count,
                            isProtocolOverlayCollapsed = if (s.protocol.phase != ProtocolPhase.IDLE) false else s.isProtocolOverlayCollapsed,
                            activeObservationEditor = null,
                        )
                    }
                } else {
                    _uiState.update { s ->
                        s.copy(
                            isProtocolOverlayCollapsed = if (s.protocol.phase != ProtocolPhase.IDLE) false else s.isProtocolOverlayCollapsed,
                            activeObservationEditor = null,
                        )
                    }
                }
                onComplete(Result.success(Unit))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onComplete(Result.failure(error))
                emitMessage(error.message?.takeIf(String::isNotBlank) ?: "Waarneming opslaan mislukt", true)
            }
        }
    }

    fun closeObservationEditor() {
        _uiState.update { s ->
            s.copy(
                activeObservationEditor = null,
                isProtocolOverlayCollapsed = if (s.protocol.phase != ProtocolPhase.IDLE) false else s.isProtocolOverlayCollapsed,
            )
        }
    }

    fun requestPickLocationForDraft(editedObservation: ObservationEntity) {
        val draft = _uiState.value.activeObservationEditor ?: return
        _uiState.update {
            it.copy(
                pendingLocationPick = draft.copy(observation = editedObservation),
                activeObservationEditor = null,
                isProtocolOverlayCollapsed = if (it.protocol.phase != ProtocolPhase.IDLE) true else it.isProtocolOverlayCollapsed,
            )
        }
        emitMessage("Tik op de Veldkaart waar de uil roept")
    }

    fun startMultiSimultaneousPlacement(
        firstObservation: ObservationEntity,
        totalCount: Int,
        includeFirstAsPlaced: Boolean = true,
    ) {
        val draft = _uiState.value.activeObservationEditor ?: return
        val session = simultaneousCoordinator.startSession(
            firstObservation = firstObservation,
            totalExpectedCount = totalCount,
            stationPoint = GeoCoordinate(draft.stationLatitude, draft.stationLongitude),
            fallbackCenter = _uiState.value.lastCenter,
            stationUtmCode = draft.stationUtmCode,
            stationQuadrant = draft.stationQuadrant,
            stationVisitId = if (draft.isProtocolObservation) draft.stationVisitId else "",
            surveyYear = draft.surveyYear,
            surveyDate = draft.surveyDate,
            protocolStartedAtMillis = draft.protocolStartedAtMillis,
            isProtocolObservation = draft.isProtocolObservation,
            includeFirstObservationAsPlaced = includeFirstAsPlaced,
        ) ?: return
        _uiState.update {
            it.copy(
                simultaneousSession = session,
                activeOwlPickRequest = null,
                pendingLocationPick = null,
                activeObservationEditor = null,
                isProtocolOverlayCollapsed = if (it.protocol.phase != ProtocolPhase.IDLE) true else it.isProtocolOverlayCollapsed,
                dialogState = FieldMapDialogState.None,
            )
        }
    }

    fun confirmSimultaneousPoint(enteredTimeHm: String, pointNotes: String) {
        val state = _uiState.value
        val session = state.simultaneousSession ?: return
        val dialog = state.dialogState as? FieldMapDialogState.SimultaneousPointConfirm ?: return
        if (dialog.isSaving) return
        when (val res = simultaneousCoordinator.confirmPoint(session, dialog.pendingPoint, enteredTimeHm, pointNotes)) {
            is SimultaneousConfirmResult.InvalidTime ->
                _uiState.update { it.copy(dialogState = dialog.copy(timeError = res.message)) }
            is SimultaneousConfirmResult.ContinuePlacing ->
                _uiState.update { it.copy(simultaneousSession = res.updatedSession, dialogState = FieldMapDialogState.None) }
            is SimultaneousConfirmResult.ReadyToSaveBatch -> saveSimultaneousBatch(res.completedSession, dialog)
        }
    }

    fun repickSimultaneousPoint() = _uiState.update { it.copy(dialogState = FieldMapDialogState.None) }

    fun undoLastSimultaneousPoint() {
        val undone = _uiState.value.simultaneousSession?.let(simultaneousCoordinator::undoLastPoint) ?: return
        _uiState.update { it.copy(simultaneousSession = undone.first) }
        emitMessage("Exemplaar ${undone.second} ongedaan gemaakt — tik opnieuw op de Veldkaart")
    }

    fun cancelActivePickOrSimultaneous() {
        val state = _uiState.value
        if (state.simultaneousSession != null) {
            _uiState.update {
                it.copy(
                    simultaneousSession = null,
                    isProtocolOverlayCollapsed = if (it.protocol.phase != ProtocolPhase.IDLE) false else it.isProtocolOverlayCollapsed,
                    dialogState = FieldMapDialogState.None,
                )
            }
            emitMessage("Plaatsen van simultane exemplaren geannuleerd")
        } else if (state.pendingLocationPick != null) {
            _uiState.update {
                it.copy(
                    pendingLocationPick = null,
                    activeObservationEditor = state.pendingLocationPick,
                )
            }
        } else if (state.activeOwlPickRequest != null) {
            _uiState.update { it.copy(activeOwlPickRequest = null, isProtocolOverlayCollapsed = false) }
        }
    }

    fun openObservationManager(observationId: String) {
        _uiState.update { it.copy(dialogState = FieldMapDialogState.None) }
        _events.trySend(FieldMapEvent.OpenObservationManager(observationId))
    }

    fun openEditObservation(observation: ObservationEntity) {
        viewModelScope.launch {
            val draft = observationCoordinator.buildEditDraft(observation)
            _uiState.update {
                it.copy(
                    dialogState = FieldMapDialogState.None,
                    activeObservationEditor = draft,
                )
            }
        }
    }

    fun requestDeleteObservation(observation: ObservationEntity) =
        _uiState.update { it.copy(dialogState = FieldMapDialogState.ConfirmDeleteObservation(observation)) }

    fun confirmDeleteObservation() {
        val obs = (_uiState.value.dialogState as? FieldMapDialogState.ConfirmDeleteObservation)?.observation ?: return
        _uiState.update { it.copy(dialogState = FieldMapDialogState.None, isBusy = true, busyMessage = "Verwijderen…") }
        viewModelScope.launch {
            try {
                observationCoordinator.deleteObservation(obs.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emitMessage("Waarneming kon niet worden verwijderd", isLong = true)
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = null) }
            }
        }
    }

    fun selectRoundForPendingDialog(roundNumber: Int) {
        val req = (_uiState.value.dialogState as? FieldMapDialogState.SelectRound)?.request ?: return
        _uiState.update { it.copy(dialogState = FieldMapDialogState.None) }
        when (req.context) {
            SelectRoundDialogContext.NULL_STATION_VISIT -> persistStationVisitOutcome(
                req.protocolSnapshot, StationVisitEntity.OUTCOME_NO_RESPONSE, "", roundNumber, true,
            ) { v -> "Nulwaarneming opgeslagen voor UTM ${v.utmCode} · kw. ${v.quadrant} (ronde ${v.roundNumber})" }
            SelectRoundDialogContext.TAWNY_OWL_ABORT -> persistStationVisitOutcome(
                req.protocolSnapshot,
                StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL,
                "Afgebroken wegens Bosuil (predatierisico)",
                roundNumber,
                false,
            ) { v -> "Bosuil-stop opgeslagen voor UTM ${v.utmCode} · kw. ${v.quadrant}" }
            SelectRoundDialogContext.COMPLETED_STATION_VISIT -> persistStationVisitOutcome(
                req.protocolSnapshot, StationVisitEntity.OUTCOME_OBSERVATION, "", roundNumber, false,
            )
        }
    }

    fun showCompassCalibrationHelp() =
        _uiState.update { it.copy(dialogState = FieldMapDialogState.CompassCalibrationHelp) }

    fun showVoiceInputHelp() =
        _uiState.update { it.copy(dialogState = FieldMapDialogState.VoiceInputHelp) }

    fun dismissDialog() = _uiState.update { it.copy(dialogState = FieldMapDialogState.None) }

    override fun onCleared() {
        super.onCleared()
        locationAndCompassProvider.stopUpdates()
        voiceCaptureController.release()
    }

    private suspend fun reloadRoomData() {
        try {
            val snap = observationCoordinator.loadRoomSnapshot()
            val today = SurveyNightClock.surveyNightDate(Clock.System.now().toEpochMilliseconds())
            _uiState.update { s ->
                val completed = FieldMapSpatialHelper.computeCompletedQuadrants(
                    snap.stationVisits, snap.observations, !s.isOverviewMode, today,
                )
                val curProg = s.currentDisplayedUtmCode.takeIf(String::isNotBlank)?.let {
                    FieldMapSpatialHelper.computeTonightQuadrantProgress(it, snap.stationVisits, snap.observations, today)
                }
                val protProg = s.protocol.stationUtmCode.takeIf(String::isNotBlank)?.let {
                    FieldMapSpatialHelper.computeTonightQuadrantProgress(it, snap.stationVisits, snap.observations, today)
                }
                val cam = if (s.isOverviewMode) {
                    FieldMapSpatialHelper.buildOverviewCamera(snap.observations, snap.stationVisits, ++cameraRequestCounter)
                        ?: s.camera
                } else {
                    s.camera
                }
                s.copy(
                    observations = snap.observations,
                    stationVisits = snap.stationVisits,
                    simultaneousLinks = snap.simultaneousLinks,
                    plannedStations = snap.plannedStations,
                    completedQuadrants = completed,
                    currentUtmQuadrantProgress = curProg,
                    protocolQuadrantProgress = protProg,
                    camera = cam,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emitMessage("Waarnemingen konden niet uit de database worden geladen", isLong = true)
        }
    }

    private fun observeUserProfile() {
        viewModelScope.launch {
            userProfileRepository.profileFlow.collect { profile ->
                val blocks = profile.assignedUtmBlocks.mapNotNull(UtmUtil::parseAssignedBlock)
                val centers = if (profile.assignedUtmBlocks.isNotEmpty()) {
                    runCatching {
                        AssignedRouteGeometry.fromCodes(profile.assignedUtmBlocks).flatMap { it.quadrantCenters }
                    }.getOrDefault(emptyList())
                } else emptyList()
                val home = profile.homeLocation?.let { GeoCoordinate(it.latitude, it.longitude) }?.takeIf { it.isValid }
                lastGridKey = null
                _uiState.update { it.copy(assignedBlocks = blocks, assignedQuadrantCenters = centers, homeLocation = home) }
            }
        }
    }

    private fun observeProtocolSnapshot() {
        viewModelScope.launch {
            protocolAudioController.snapshot.collect { snapshot ->
                val state = _uiState.value
                val effects = protocolCoordinator.onProtocolSnapshotChanged(
                    snapshot, state.activeOwlPickRequest, state.stationVisits,
                )
                val today = SurveyNightClock.surveyNightDate(Clock.System.now().toEpochMilliseconds())
                val protProg = snapshot.stationUtmCode.takeIf(String::isNotBlank)?.let {
                    FieldMapSpatialHelper.computeTonightQuadrantProgress(it, state.stationVisits, state.observations, today)
                }
                _uiState.update { cur ->
                    cur.copy(
                        protocol = snapshot,
                        protocolQuadrantProgress = protProg,
                        protocolSessionObservationCount = protocolCoordinator.protocolSessionObservationCount,
                        stationVisitRecordedForSessionMillis = protocolCoordinator.stationVisitRecordedForSessionMillis,
                        isProtocolOverlayCollapsed = effects.collapseOverlay ?: cur.isProtocolOverlayCollapsed,
                        activeOwlPickRequest = when {
                            effects.autoOpenPickRequest != null -> effects.autoOpenPickRequest
                            effects.clearPickRequest -> null
                            else -> cur.activeOwlPickRequest
                        },
                        simultaneousSession = if (effects.clearProtocolSimultaneousSession &&
                            cur.simultaneousSession?.isProtocolObservation == true
                        ) null else cur.simultaneousSession,
                        pendingAutoStartProtocolOnFirstGpsFix = if (effects.clearGpsWaitBanner) false else cur.pendingAutoStartProtocolOnFirstGpsFix,
                        dialogState = effects.requestRoundSelection?.let { FieldMapDialogState.SelectRound(it) } ?: cur.dialogState,
                    )
                }
                if (snapshot.phase.isActive != lastKeepScreenOn) {
                    lastKeepScreenOn = snapshot.phase.isActive
                    _events.trySend(FieldMapEvent.KeepScreenOnChanged(lastKeepScreenOn))
                }
                effects.autoFinalizeStation?.let { req ->
                    persistStationVisitOutcome(req.snapshot, req.outcome, req.notes, req.roundNumber, false, req.toastFormat)
                }
            }
        }
    }

    private fun observeLocationAndCompass() {
        viewModelScope.launch {
            locationAndCompassProvider.location.collect { snapshot ->
                if (snapshot == null) return@collect
                _uiState.update { s ->
                    val status = if (!s.isOverviewMode) {
                        "GPS actief${snapshot.accuracyMeters?.let { " (±${it.toInt()} m)" }.orEmpty()}"
                    } else s.gpsStatusText
                    s.copy(currentLocation = snapshot, gpsStatusText = status)
                }
                if (protocolCoordinator.pendingAutoStartOnFirstGpsFix && !_uiState.value.isOverviewMode) {
                    onFirstGpsFixAvailable(snapshot.coordinate)
                }
            }
        }
        viewModelScope.launch {
            locationAndCompassProvider.headingDegrees.collect { heading ->
                _uiState.update { s ->
                    val orientation = when {
                        s.isOverviewMode -> 0f
                        s.isMapRotationFrozen -> s.camera.orientationDegrees
                        else -> ((360f - heading) % 360f + 360f) % 360f
                    }
                    s.copy(currentHeadingDegrees = heading, camera = s.camera.copy(orientationDegrees = orientation))
                }
            }
        }
    }

    private fun onFirstGpsFixAvailable(fix: GeoCoordinate) {
        if (!protocolCoordinator.pendingAutoStartOnFirstGpsFix ||
            !FieldMapHelpers.hasValidStationCoordinates(fix.latitude, fix.longitude)
        ) return
        protocolCoordinator.cancelWaitingForGpsFix()
        _uiState.update { it.copy(pendingAutoStartProtocolOnFirstGpsFix = false) }
        if (!_uiState.value.protocol.phase.isActive &&
            !protocolCoordinator.isStartingProtocol &&
            !protocolCoordinator.isResolvingProtocolStation
        ) {
            requestStartProtocol()
        }
    }

    private fun handleVoiceCandidates(
        candidates: List<String>,
        frozenHeading: Float?,
        capturedProtocol: ProtocolSnapshot?,
        capturedAtMillis: Long,
    ) {
        val defaultSpecies = _uiState.value.activeOwlPickRequest?.species?.takeIf(String::isNotBlank)
            ?: FieldMapHelpers.SPECIES_LITTLE_OWL
        val parsed = VoiceObservationParser.parse(candidates, defaultSpecies = defaultSpecies)
        if (parsed == null) {
            emitMessage(
                "Niet begrepen: \"${candidates.firstOrNull().orEmpty()}\". Zeg bv. \"Steenuil 80 meter\" of \"Bosuil noordoost 150 meter\".",
                isLong = true,
            )
            return
        }
        viewModelScope.launch {
            when (
                val res = observationCoordinator.resolveVoiceObservation(
                    parsed, _uiState.value, frozenHeading, capturedProtocol, capturedAtMillis,
                )
            ) {
                is VoiceDraftResolution.Error -> emitMessage(res.message, res.isLong)
                is VoiceDraftResolution.Ready -> {
                    if (res.shouldStopProtocolToPostListen) {
                        protocolCoordinator.markInitialTriggerUsed()
                        protocolAudioController.stopPlaybackAndPostListen()
                    }
                    _uiState.update { cur ->
                        cur.copy(
                            activeOwlPickRequest = if (res.consumedPickRequest) null else cur.activeOwlPickRequest,
                            activeObservationEditor = res.draft,
                        )
                    }
                }
            }
        }
    }

    private fun openPickedProtocolObservation(pick: ProtocolOwlPickRequest, target: GeoCoordinate) {
        val station = GeoCoordinate(pick.stationLatitude, pick.stationLongitude)
        val distAndBearing = GeoMath.distanceAndBearing(
            station.latitude, station.longitude, target.latitude, target.longitude,
        )
        viewModelScope.launch {
            val draft = observationCoordinator.buildDraft(
                target = target,
                observer = station,
                observedAtMillis = pick.observedAtMillis,
                protocolStartedAtMillis = pick.protocolStartedAtMillis,
                stationUtmCode = pick.stationUtmCode,
                transcript = pick.note,
                coordinateSource = "MAP",
                species = pick.species,
                headingDegrees = distAndBearing.second,
                distanceMeters = distAndBearing.first,
                triggerPhase = pick.triggerPhase,
                responseLatencySeconds = pick.responseLatencySeconds,
                isProtocolObservation = pick.isProtocolObservation,
                stationVisitId = pick.stationVisitId,
                hasExplicitTargetPin = true,
            )
            if (draft != null) {
                _uiState.update { it.copy(activeObservationEditor = draft) }
            } else {
                emitMessage("De locatie of het UTM-hok kon niet worden bepaald", isLong = true)
            }
        }
    }

    private fun openManualObservationAtTap(
        point: GeoCoordinate,
        hasExplicitTargetPin: Boolean = true,
    ) {
        val state = _uiState.value
        val now = Clock.System.now().toEpochMilliseconds()
        val station = protocolCoordinator.resolveAnchoredObservationStation(
            state.currentLocation?.coordinate, state.protocol, state.stationVisits, state.observations,
        )
        val observer = station?.point ?: point
        val distAndBearing = if (station != null) {
            GeoMath.distanceAndBearing(observer.latitude, observer.longitude, point.latitude, point.longitude)
        } else null
        viewModelScope.launch {
            val draft = observationCoordinator.buildDraft(
                target = point,
                observer = observer,
                observedAtMillis = now,
                protocolStartedAtMillis = state.protocol.protocolStartedAtMillis.takeIf { it > 0L } ?: now,
                stationUtmCode = station?.utmCode.orEmpty(),
                transcript = "",
                coordinateSource = "MAP",
                species = FieldMapHelpers.SPECIES_LITTLE_OWL,
                headingDegrees = distAndBearing?.second,
                distanceMeters = distAndBearing?.first,
                isProtocolObservation = station?.isFromActiveProtocol == true,
                stationVisitId = station?.stationVisitId.orEmpty(),
                hasExplicitTargetPin = hasExplicitTargetPin,
            )
            if (draft != null) {
                _uiState.update { it.copy(activeObservationEditor = draft) }
            } else {
                emitMessage("De locatie of het UTM-hok kon niet worden bepaald", isLong = true)
            }
        }
    }

    private fun saveSimultaneousBatch(
        completedSession: SimultaneousPlacementSession,
        dialog: FieldMapDialogState.SimultaneousPointConfirm,
    ) {
        _uiState.update {
            it.copy(
                simultaneousSession = completedSession,
                dialogState = dialog.copy(isSaving = true, timeError = null),
            )
        }
        viewModelScope.launch {
            try {
                val batch = simultaneousCoordinator.saveSessionBatch(completedSession)
                val newCount = if (completedSession.isProtocolObservation) {
                    repeat(batch.observations.size) { protocolCoordinator.incrementSessionObservationCount() }
                    protocolCoordinator.protocolSessionObservationCount
                } else _uiState.value.protocolSessionObservationCount
                _uiState.update { cur ->
                    cur.copy(
                        simultaneousSession = null,
                        protocolSessionObservationCount = newCount,
                        isProtocolOverlayCollapsed = if (cur.protocol.phase != ProtocolPhase.IDLE) {
                            false
                        } else {
                            cur.isProtocolOverlayCollapsed
                        },
                        dialogState = FieldMapDialogState.None,
                    )
                }
                emitMessage("${batch.observations.size} simultane exemplaren + onderlinge pijlen opgeslagen", true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { cur ->
                    cur.copy(
                        simultaneousSession = cur.simultaneousSession?.let(simultaneousCoordinator::rollbackLastPoint),
                        dialogState = dialog.copy(isSaving = false),
                    )
                }
                emitMessage(
                    error.message?.takeIf(String::isNotBlank) ?: "Simultane exemplaren konden niet worden opgeslagen",
                    isLong = true,
                )
            }
        }
    }

    private fun persistStationVisitOutcome(
        snapshot: ProtocolSnapshot,
        outcome: String,
        notes: String,
        roundNumber: Int,
        closeAfterSave: Boolean,
        successMessage: ((StationVisitEntity) -> String)? = null,
    ) {
        val startedAt = snapshot.protocolStartedAtMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()
        protocolCoordinator.markStationVisitRecorded(startedAt)
        _uiState.update { it.copy(stationVisitRecordedForSessionMillis = startedAt, isBusy = true) }
        viewModelScope.launch {
            try {
                val saved = protocolCoordinator.finalizeStationVisit(snapshot, outcome, notes, roundNumber)
                saved?.let { successMessage?.invoke(it)?.let { msg -> emitMessage(msg, isLong = true) } }
                if (closeAfterSave) protocolCoordinator.resetToIdle()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                protocolCoordinator.clearStationVisitRecordedIfMatches(startedAt)
                _uiState.update {
                    it.copy(stationVisitRecordedForSessionMillis = protocolCoordinator.stationVisitRecordedForSessionMillis)
                }
                emitMessage("Standplaatsbezoek kon niet worden opgeslagen: ${error.message ?: "onbekende fout"}", true)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun applyThemeMode(mode: NightVisionMode, satellite: Boolean) {
        _uiState.update { it.copy(themeMode = mode, isSatelliteMode = satellite) }
        onPersistThemeMode?.invoke(mode)
        viewModelScope.launch {
            runCatching {
                nightVisionPreferencesRepository.saveSelectedModeName(mode.name, mode == NightVisionMode.RED_LIGHT)
            }
        }
    }

    private suspend fun resolveNonRedFallbackMode(): NightVisionMode =
        when (runCatching { nightVisionPreferencesRepository.getLastNonRedModeName() }.getOrNull()) {
            NightVisionMode.DARK.name -> NightVisionMode.DARK
            else -> NightVisionMode.DAY
        }

    private fun moveCamera(target: GeoCoordinate, zoom: Double, animate: Boolean) {
        _uiState.update { s ->
            s.copy(
                camera = s.camera.copy(
                    center = target,
                    zoom = zoom,
                    boundingBoxRequest = null,
                    requestId = ++cameraRequestCounter,
                    animate = animate,
                ),
            )
        }
    }

    private fun resetVoiceCaptureMetadata() {
        frozenVoiceHeading = null
        voiceBeginningHeadingUpdated = false
        voiceProtocolSnapshot = null
        voiceCaptureTimestampMillis = 0L
    }

    private fun emitMessage(message: String, isLong: Boolean = false) {
        _events.trySend(FieldMapEvent.ShowMessage(message, isLong))
    }
}
