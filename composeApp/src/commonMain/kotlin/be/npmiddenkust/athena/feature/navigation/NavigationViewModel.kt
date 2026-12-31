package be.npmiddenkust.athena.feature.navigation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.NavigationLeg
import be.npmiddenkust.athena.OsrmRouteService
import be.npmiddenkust.athena.RouteMode
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel
import be.npmiddenkust.athena.platform.DeviceLocationSnapshot
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
import be.npmiddenkust.athena.platform.TtsReadiness
import be.npmiddenkust.athena.platform.TtsSpeakerController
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Immutable
data class NavigationUiState(
    val modeHeaderText: String = NavigationStrings.TITLE,
    val instructionText: String = NavigationStrings.WAITING_GPS,
    val nextStationText: String = "",
    val statusText: String = NavigationStrings.PREPARING_ROUTE,
    val showSkipToNextButton: Boolean = false,
    val nightVisionMode: NightVisionMode = NightVisionMode.DAY,
    val currentLocation: GeoCoordinate? = null,
    val activeTargetPoint: GeoCoordinate? = null,
    val routePoints: List<GeoCoordinate> = emptyList(),
    val isRouteDashed: Boolean = false,
    val camera: MapCameraSpec = MapCameraSpec(
        center = GeoCoordinate(51.238, 2.976),
        zoom = 12.0,
        requestId = 1L,
    ),
) {
    val isRedLightEnabled: Boolean
        get() = nightVisionMode == NightVisionMode.RED_LIGHT

    val mapLayer: AthenaMapLayer
        get() = when (nightVisionMode) {
            NightVisionMode.RED_LIGHT -> AthenaMapLayer.RED_LIGHT
            NightVisionMode.DARK -> AthenaMapLayer.DARK
            NightVisionMode.DAY -> AthenaMapLayer.TOPO
        }

    fun buildMapScene(): AthenaMapScene {
        val isRed = isRedLightEnabled

        val polylines = buildList {
            if (routePoints.size >= 2) {
                add(
                    MapPolylineModel(
                        id = "active_navigation_route",
                        points = routePoints,
                        kind = MapPolylineKind.ROUTE,
                        colorArgb = if (isRed) 0xE6D94B2BL else 0xFF9103A9L,
                        strokeWidthDp = 3f,
                        dashed = isRouteDashed,
                    ),
                )
            }
        }

        val markers = buildList {
            currentLocation?.takeIf { it.isValid }?.let { loc ->
                add(
                    MapMarkerModel(
                        id = "nav_current_location",
                        position = loc,
                        kind = MapMarkerKind.STANDARD,
                        colorArgb = if (isRed) 0xE6C85A17L else 0xFF0082FFL,
                        clickable = false,
                    ),
                )
            }
            activeTargetPoint?.takeIf { it.isValid }?.let { target ->
                add(
                    MapMarkerModel(
                        id = "nav_target_location",
                        position = target,
                        kind = MapMarkerKind.NAVIGATION_TARGET,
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
            polylines = polylines,
            markers = markers,
            allowRotation = true,
            minZoom = 6.0,
            maxZoom = 19.0,
        )
    }
}

sealed interface NavigationEvent {
    data object RequestLocationPermission : NavigationEvent
    data class SetRedLightPreference(val enabled: Boolean) : NavigationEvent
    data object CloseToStartScreen : NavigationEvent
    data class ShowMessage(val message: String, val isLong: Boolean = true) : NavigationEvent
}

object NavigationStrings {
    const val TITLE = "Navigatie"
    const val HOME_LABEL = "Thuis"
    const val RED_LIGHT_CHIP = "Roodlicht"
    const val WAITING_GPS = "Wachten op GPS-locatie…"
    const val CLOSE_NAVIGATION = "Navigatie afsluiten"
    const val SKIP_TO_NEXT_STATION = "Volgend richtpunt"
    const val PERMISSION_NEEDED = "Locatietoestemming is nodig voor navigatie."
    const val PERMISSION_RETRY = "Sta locatie toe en start de navigatie opnieuw."
    const val INVALID_POINTS = "De navigatiepunten zijn ongeldig."
    const val TTS_DUTCH_MISSING =
        "Nederlandse spraak ontbreekt op dit toestel; tekstnavigatie blijft actief."
    const val TTS_UNAVAILABLE = "Spraak niet beschikbaar; tekstnavigatie blijft actief."
    const val PREPARING_ROUTE = "Route naar de volgende standplaats wordt voorbereid."
    const val OFF_ROUTE = "Van de route afgeweken · route wordt bijgewerkt…"
    const val FOLLOW_ROUTE = "Volg de route naar de standplaats"
    const val BACK_TO = "Terug naar"
    const val NEXT_STATION_PREFIX = "Volgende standplaats:"
    const val SPEECH_ARRIVED_HOME = "Terug bij Thuis. De route is voltooid."
    const val SPEECH_ARRIVED_STATION = "Informatief richtpunt bereikt."
    const val COMPLETED_TITLE = "Navigatie voltooid"
    const val COMPLETED_HOME = "Je bent terug bij Thuis."
    const val COMPLETED_STATUS = "Alle richtpunten van de route zijn bereikt."
    const val COMPLETED_OPEN_ROUTE_STATUS =
        "Alle afspeelpunten zijn bereikt. Je kan nu op eigen gelegenheid naar huis."
    const val STATION_REACHED_TITLE = "Informatief richtpunt bereikt"
    const val INFORMATIVE_WAYPOINT_REACHED_STATUS =
        "Informatief richtpunt bereikt. Kies een geschikte plek en tik op 'Navigatie afsluiten' om op het startscherm 'Start protocol' te kiezen."
    const val STATION_SKIPPED_TITLE = "Op weg naar volgend richtpunt"
    const val CALCULATING_NEXT = "Route naar het volgende punt wordt berekend…"
    const val OFFLINE_MODE_STATUS = "Offline modus — directe begeleiding naar standplaats"
    const val NO_LOCATION_SOURCE = "Geen locatiebron beschikbaar."
    const val ENABLE_GPS = "Schakel GPS of locatiediensten in."

    fun modeHeader(modeLabel: String): String = "$modeLabel · navigatie naar standplaatsen"
    fun nextDestination(label: String): String = "Volgende bestemming: $label"
    fun nextDestinationDistance(label: String, dist: String): String =
        "Volgende bestemming: $label · $dist"
    fun nextTargetDistance(prefix: String, label: String, dist: String): String =
        "$prefix $label · $dist"
    fun statusHeading(modeLower: String, dist: String): String =
        "Rijrichting $modeLower · GPS op $dist van deze etappe"

    fun inDistanceFor(toManeuver: String, textLower: String, segDist: String): String =
        "Binnen $toManeuver $textLower gedurende $segDist"
    fun continueFor(text: String, remaining: String): String = "$text gedurende $remaining"
    fun nowInstruction(textLower: String): String = "Nu $textLower"
    fun inDistance(toManeuver: String, textLower: String): String = "Binnen $toManeuver $textLower"

    fun speechInFor(toManeuver: String, text: String, segDist: String): String =
        "Binnen $toManeuver, $text gedurende $segDist"
    fun speechFor(text: String, remaining: String): String = "$text gedurende $remaining"
    fun speechNow(text: String): String = "$text nu"
    fun speechIn(toManeuver: String, text: String): String = "Binnen $toManeuver, $text"

    fun offlineDirectInstruction(cardinal: String, bearingDeg: Int, dist: String): String =
        "Richting $cardinal ($bearingDeg°) · $dist"
    fun offlineCachedRouteInstruction(cardinal: String, bearingDeg: Int, dist: String): String =
        "Volg gecachete route ($cardinal, $bearingDeg°) · $dist"

    fun cardinalDirection(bearingDegrees: Double): String {
        val normalized = ((bearingDegrees % 360.0) + 360.0) % 360.0
        return when (((normalized + 22.5) / 45.0).toInt() % 8) {
            0 -> "N"
            1 -> "NO"
            2 -> "O"
            3 -> "ZO"
            4 -> "Z"
            5 -> "ZW"
            6 -> "W"
            else -> "NW"
        }
    }

    fun formatDistance(meters: Double): String =
        if (meters >= 1_000.0) {
            "${formatOneDecimal(meters / 1_000.0)} km"
        } else {
            "${meters.coerceAtLeast(0.0).toInt()} m"
        }

    fun formatDistanceForSpeech(meters: Double): String =
        if (meters >= 1_000.0) {
            "${formatOneDecimal(meters / 1_000.0).replace('.', ',')} kilometer"
        } else {
            "${meters.coerceAtLeast(0.0).toInt()} meter"
        }

    private fun formatOneDecimal(value: Double): String {
        val scaled = (value * 10.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absVal = abs(scaled)
        return "$sign${absVal / 10L}.${absVal % 10L}"
    }
}

@OptIn(ExperimentalTime::class)
class NavigationViewModel(
    private val routeMode: RouteMode,
    private val targets: List<NavigationTargetSpec>,
    private val locationProvider: LocationAndCompassProvider,
    private val ttsSpeaker: TtsSpeakerController,
    private val routeService: OsrmRouteService = OsrmRouteService(),
    initialNightVisionMode: NightVisionMode = NightVisionMode.DAY,
    private val loadCachedRoutePolyline: suspend () -> List<GeoCoordinate> = { emptyList() },
) : ViewModel() {

    private data class RouteProgress(
        val distanceAlongMeters: Double,
        val distanceToRouteMeters: Double,
    )

    companion object {
        private const val ARRIVAL_RADIUS_METERS = 30.0
        private const val OFF_ROUTE_RADIUS_METERS = 75.0
        private const val REROUTE_COOLDOWN_MILLIS = 10_000L
        private const val OFFLINE_RETRY_COOLDOWN_MILLIS = 30_000L

        fun parseConfiguration(
            modeName: String,
            latitudes: List<Double>,
            longitudes: List<Double>,
            labels: List<String>,
        ): Pair<RouteMode, List<NavigationTargetSpec>>? {
            val mode = RouteMode.entries.firstOrNull { it.name == modeName } ?: return null
            if (latitudes.size < 2 ||
                latitudes.size != longitudes.size ||
                latitudes.size != labels.size ||
                latitudes.any { !it.isFinite() || it !in -90.0..90.0 } ||
                longitudes.any { !it.isFinite() || it !in -180.0..180.0 } ||
                labels.any { it.isBlank() }
            ) {
                return null
            }
            val specs = latitudes.indices.map { idx ->
                NavigationTargetSpec(
                    latitude = latitudes[idx],
                    longitude = longitudes[idx],
                    label = labels[idx],
                )
            }
            return mode to specs
        }
    }

    private var cameraRequestCounter = 1L
    private var currentZoom = 12.0
    private var hasZoomedToLocation = false
    private var currentMapOrientationDegrees = 0f
    private var lastMovementLocation: GeoCoordinate? = null
    private var hasMovementHeading = false

    private var currentTargetIndex = 0
    private var activeLeg: NavigationLeg? = null
    private var nextInstructionIndex = -1
    private var lastSpokenInstructionIndex = -1
    private var isLoadingLeg = false
    private var awaitingProtocolAtTarget = false
    private var isOfflineFallbackActive = false
    private var offlineFallbackToastShown = false
    private var nextRetryAtMillis = 0L
    private var lastRerouteAtMillis = 0L
    private var cachedFullRoutePoints: List<GeoCoordinate> = emptyList()

    private val firstTargetCoord = GeoCoordinate(
        targets.first().latitude,
        targets.first().longitude,
    )

    private val _uiState = MutableStateFlow(
        NavigationUiState(
            modeHeaderText = NavigationStrings.modeHeader(routeMode.label),
            instructionText = NavigationStrings.WAITING_GPS,
            statusText = NavigationStrings.PREPARING_ROUTE,
            nightVisionMode = initialNightVisionMode,
            activeTargetPoint = firstTargetCoord,
            camera = MapCameraSpec(
                center = firstTargetCoord,
                zoom = 12.0,
                requestId = 1L,
            ),
        ),
    )
    val uiState: StateFlow<NavigationUiState> = _uiState.asStateFlow()

    private val _events = Channel<NavigationEvent>(Channel.BUFFERED)
    val events: Flow<NavigationEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { loadCachedRoutePolyline() }.getOrDefault(emptyList())
            }
            cachedFullRoutePoints = loaded
            if (isOfflineFallbackActive && !awaitingProtocolAtTarget) {
                val loc = _uiState.value.currentLocation
                val target = targets.getOrNull(currentTargetIndex)
                if (loc != null && target != null) {
                    updateOfflineFallbackGuidance(loc, target)
                }
            }
        }

        viewModelScope.launch {
            ttsSpeaker.readiness.collect { readiness ->
                when (readiness) {
                    TtsReadiness.LANGUAGE_MISSING -> {
                        if (_uiState.value.currentLocation == null) {
                            _uiState.update { it.copy(statusText = NavigationStrings.TTS_DUTCH_MISSING) }
                        }
                    }
                    TtsReadiness.UNAVAILABLE -> {
                        if (_uiState.value.currentLocation == null) {
                            _uiState.update { it.copy(statusText = NavigationStrings.TTS_UNAVAILABLE) }
                        }
                    }
                    TtsReadiness.INITIALIZING, TtsReadiness.READY -> Unit
                }
            }
        }

        viewModelScope.launch {
            locationProvider.location.collect { snapshot ->
                if (snapshot != null) {
                    onLocationSnapshot(snapshot)
                }
            }
        }

        viewModelScope.launch {
            locationProvider.headingDegrees.collect { heading ->
                if (!hasMovementHeading && heading.isFinite()) {
                    val orientation = headingToMapOrientation(heading)
                    currentMapOrientationDegrees = orientation
                    _uiState.update { state ->
                        state.copy(
                            camera = state.camera.copy(orientationDegrees = orientation),
                        )
                    }
                }
            }
        }
    }

    fun onHostResumed(resolvedNightVisionMode: NightVisionMode) {
        syncNightVisionMode(resolvedNightVisionMode)
        startLocationTracking()
    }

    fun onHostPaused() {
        locationProvider.stopUpdates()
    }

    fun syncNightVisionMode(mode: NightVisionMode) {
        _uiState.update { state ->
            if (state.nightVisionMode == mode) state else state.copy(nightVisionMode = mode)
        }
    }

    fun onToggleRedLightClick() {
        val nextEnabled = !_uiState.value.isRedLightEnabled
        _events.trySend(NavigationEvent.SetRedLightPreference(nextEnabled))
    }

    fun onCameraZoomChanged(zoom: Double) {
        if (zoom.isFinite() && zoom > 0.0) {
            currentZoom = zoom
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            startLocationTracking()
        } else {
            _uiState.update {
                it.copy(
                    instructionText = NavigationStrings.PERMISSION_NEEDED,
                    statusText = NavigationStrings.PERMISSION_RETRY,
                )
            }
        }
    }

    fun onLocationServicesUnavailable() {
        if (_uiState.value.currentLocation == null) {
            _uiState.update {
                it.copy(
                    instructionText = NavigationStrings.NO_LOCATION_SOURCE,
                    statusText = NavigationStrings.ENABLE_GPS,
                )
            }
        }
    }

    fun onSkipToNextStationClick() {
        if (currentTargetIndex !in targets.indices) return
        val prevSpec = targets[currentTargetIndex]
        val prevPoint = GeoCoordinate(prevSpec.latitude, prevSpec.longitude)

        awaitingProtocolAtTarget = false
        currentTargetIndex++
        activeLeg = null
        isOfflineFallbackActive = false
        offlineFallbackToastShown = false
        nextInstructionIndex = -1
        lastSpokenInstructionIndex = -1

        if (currentTargetIndex >= targets.size) {
            _uiState.update {
                it.copy(
                    instructionText = NavigationStrings.COMPLETED_TITLE,
                    nextStationText = NavigationStrings.COMPLETED_HOME,
                    statusText = NavigationStrings.COMPLETED_STATUS,
                    showSkipToNextButton = false,
                    activeTargetPoint = null,
                    routePoints = emptyList(),
                    isRouteDashed = false,
                )
            }
            return
        }

        val nextTarget = targets[currentTargetIndex]
        val nextPoint = GeoCoordinate(nextTarget.latitude, nextTarget.longitude)
        _uiState.update {
            it.copy(
                instructionText = NavigationStrings.STATION_SKIPPED_TITLE,
                nextStationText = NavigationStrings.nextDestination(nextTarget.label),
                statusText = NavigationStrings.CALCULATING_NEXT,
                showSkipToNextButton = false,
                activeTargetPoint = nextPoint,
                routePoints = emptyList(),
                isRouteDashed = false,
            )
        }
        requestLeg(_uiState.value.currentLocation ?: prevPoint, currentTargetIndex)
    }

    fun onCloseNavigationClick() {
        ttsSpeaker.stop()
        locationProvider.stopUpdates()
        _events.trySend(NavigationEvent.CloseToStartScreen)
    }

    private fun startLocationTracking() {
        if (!locationProvider.hasLocationPermission()) {
            _events.trySend(NavigationEvent.RequestLocationPermission)
            return
        }
        if (!awaitingProtocolAtTarget && currentTargetIndex < targets.size && _uiState.value.currentLocation == null) {
            _uiState.update {
                it.copy(
                    instructionText = NavigationStrings.WAITING_GPS,
                    statusText = NavigationStrings.PREPARING_ROUTE,
                )
            }
        }
        locationProvider.startUpdates()
    }

    private fun headingToMapOrientation(headingDegrees: Float): Float {
        val raw = (360f - headingDegrees) % 360f
        return if (raw < 0f) raw + 360f else raw
    }

    private fun onLocationSnapshot(snapshot: DeviceLocationSnapshot) {
        val point = snapshot.coordinate
        if (!point.isValid) return

        val prevMovement = lastMovementLocation
        if (prevMovement == null) {
            lastMovementLocation = point
        } else if (GeoMath.distanceMeters(
                prevMovement.latitude,
                prevMovement.longitude,
                point.latitude,
                point.longitude,
            ) >= 5.0
        ) {
            val movementHeading = GeoMath.bearingDegrees(
                prevMovement.latitude,
                prevMovement.longitude,
                point.latitude,
                point.longitude,
            ).toFloat()
            hasMovementHeading = true
            currentMapOrientationDegrees = headingToMapOrientation(movementHeading)
            lastMovementLocation = point
        }

        val targetZoom = if (!hasZoomedToLocation) {
            hasZoomedToLocation = true
            currentZoom = 16.0
            16.0
        } else {
            currentZoom
        }
        val nextReq = ++cameraRequestCounter
        _uiState.update { state ->
            state.copy(
                currentLocation = point,
                camera = MapCameraSpec(
                    center = point,
                    zoom = targetZoom,
                    orientationDegrees = currentMapOrientationDegrees,
                    requestId = nextReq,
                    animate = true,
                ),
            )
        }

        if (awaitingProtocolAtTarget) return
        val target = targets.getOrNull(currentTargetIndex) ?: return
        val targetCoord = GeoCoordinate(target.latitude, target.longitude)
        _uiState.update { state ->
            if (state.activeTargetPoint == targetCoord) state else state.copy(activeTargetPoint = targetCoord)
        }

        val distanceToTarget = GeoMath.distanceMeters(
            point.latitude,
            point.longitude,
            targetCoord.latitude,
            targetCoord.longitude,
        )
        val accuracy = snapshot.accuracyMeters ?: 20f
        if (distanceToTarget <= ARRIVAL_RADIUS_METERS &&
            (accuracy <= 40f || distanceToTarget <= 15.0)
        ) {
            arriveAtTarget(point)
            return
        }

        val now = nowMillis()
        val leg = activeLeg
        if (leg == null) {
            if (isOfflineFallbackActive) {
                updateOfflineFallbackGuidance(point, target)
                if (!isLoadingLeg && now >= nextRetryAtMillis) {
                    requestLeg(point, currentTargetIndex)
                }
                return
            }
            if (!isLoadingLeg && now >= nextRetryAtMillis) {
                requestLeg(point, currentTargetIndex)
            }
            _uiState.update {
                it.copy(
                    nextStationText = NavigationStrings.nextDestinationDistance(
                        target.label,
                        NavigationStrings.formatDistance(distanceToTarget),
                    ),
                )
            }
            return
        }

        val progress = routeProgress(point, leg.points)
        if (progress.distanceToRouteMeters > OFF_ROUTE_RADIUS_METERS &&
            now - lastRerouteAtMillis >= REROUTE_COOLDOWN_MILLIS &&
            !isLoadingLeg
        ) {
            lastRerouteAtMillis = now
            activeLeg = null
            _uiState.update { it.copy(statusText = NavigationStrings.OFF_ROUTE) }
            requestLeg(point, currentTargetIndex)
            return
        }

        updateGuidance(leg, progress.distanceAlongMeters, target)
    }

    private fun arriveAtTarget(location: GeoCoordinate) {
        val arrived = targets.getOrNull(currentTargetIndex) ?: return
        val isHome = arrived.label == NavigationStrings.HOME_LABEL
        activeLeg = null
        isOfflineFallbackActive = false
        offlineFallbackToastShown = false
        nextInstructionIndex = -1
        lastSpokenInstructionIndex = -1

        if (isHome) {
            awaitingProtocolAtTarget = false
            ttsSpeaker.speak(NavigationStrings.SPEECH_ARRIVED_HOME)
            currentTargetIndex++

            if (currentTargetIndex >= targets.size) {
                _uiState.update {
                    it.copy(
                        instructionText = NavigationStrings.COMPLETED_TITLE,
                        nextStationText = NavigationStrings.COMPLETED_HOME,
                        statusText = NavigationStrings.COMPLETED_STATUS,
                        showSkipToNextButton = false,
                        activeTargetPoint = null,
                        routePoints = emptyList(),
                        isRouteDashed = false,
                    )
                }
                return
            }

            val nextTarget = targets[currentTargetIndex]
            _uiState.update {
                it.copy(
                    instructionText = NavigationStrings.STATION_REACHED_TITLE,
                    nextStationText = NavigationStrings.nextDestination(nextTarget.label),
                    statusText = NavigationStrings.CALCULATING_NEXT,
                    showSkipToNextButton = false,
                    activeTargetPoint = GeoCoordinate(nextTarget.latitude, nextTarget.longitude),
                    routePoints = emptyList(),
                    isRouteDashed = false,
                )
            }
            requestLeg(location, currentTargetIndex)
            return
        }

        awaitingProtocolAtTarget = true
        ttsSpeaker.speak(NavigationStrings.SPEECH_ARRIVED_STATION)
        val hasNext = currentTargetIndex + 1 < targets.size
        _uiState.update {
            it.copy(
                instructionText = if (hasNext) {
                    NavigationStrings.STATION_REACHED_TITLE
                } else {
                    NavigationStrings.COMPLETED_TITLE
                },
                nextStationText = arrived.label,
                statusText = if (hasNext) {
                    NavigationStrings.INFORMATIVE_WAYPOINT_REACHED_STATUS
                } else {
                    NavigationStrings.COMPLETED_OPEN_ROUTE_STATUS
                },
                showSkipToNextButton = hasNext,
                activeTargetPoint = GeoCoordinate(arrived.latitude, arrived.longitude),
                routePoints = emptyList(),
                isRouteDashed = false,
            )
        }
    }

    private fun requestLeg(origin: GeoCoordinate, targetIndex: Int) {
        if (isLoadingLeg || targetIndex !in targets.indices) return
        isLoadingLeg = true
        val target = targets[targetIndex]
        val destination = GeoCoordinate(target.latitude, target.longitude)

        viewModelScope.launch {
            try {
                val leg = withContext(Dispatchers.IO) {
                    routeService.calculateNavigationLeg(origin, destination, routeMode)
                }
                if (targetIndex != currentTargetIndex || awaitingProtocolAtTarget) return@launch

                nextRetryAtMillis = 0L
                isOfflineFallbackActive = false
                offlineFallbackToastShown = false
                activeLeg = leg
                nextInstructionIndex = -1
                lastSpokenInstructionIndex = -1

                _uiState.update {
                    it.copy(
                        routePoints = leg.points,
                        isRouteDashed = false,
                        activeTargetPoint = destination,
                    )
                }
                _uiState.value.currentLocation?.let { loc ->
                    updateGuidance(
                        leg = leg,
                        progressMeters = routeProgress(loc, leg.points).distanceAlongMeters,
                        target = target,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (targetIndex == currentTargetIndex && !awaitingProtocolAtTarget) {
                    nextRetryAtMillis = nowMillis() + OFFLINE_RETRY_COOLDOWN_MILLIS
                    isOfflineFallbackActive = true
                    val liveLoc = _uiState.value.currentLocation ?: origin
                    updateOfflineFallbackGuidance(liveLoc, target)
                    if (!offlineFallbackToastShown) {
                        offlineFallbackToastShown = true
                        _events.trySend(
                            NavigationEvent.ShowMessage(NavigationStrings.OFFLINE_MODE_STATUS),
                        )
                    }
                }
            } finally {
                isLoadingLeg = false
            }
        }
    }

    private fun updateGuidance(
        leg: NavigationLeg,
        progressMeters: Double,
        target: NavigationTargetSpec,
    ) {
        val instructions = leg.instructions
        if (instructions.isEmpty()) return
        if (nextInstructionIndex !in instructions.indices) {
            nextInstructionIndex = instructions.indexOfFirst { it.text != "Aangekomen" }
                .takeIf { it >= 0 } ?: instructions.lastIndex
        }
        while (nextInstructionIndex < instructions.lastIndex) {
            val current = instructions[nextInstructionIndex]
            val completionPoint = current.distanceAlongRouteMeters +
                if (current.isContinuous) current.segmentDistanceMeters else 0.0
            val passed = if (current.isContinuous) {
                completionPoint <= progressMeters
            } else {
                completionPoint < progressMeters - 25.0
            }
            if (!passed) break
            nextInstructionIndex = (nextInstructionIndex + 1 until instructions.size)
                .firstOrNull { instructions[it].text != "Aangekomen" }
                ?: instructions.lastIndex
            lastSpokenInstructionIndex = -1
        }

        val instruction = instructions[nextInstructionIndex]
        val metersToManeuver = instruction.distanceAlongRouteMeters - progressMeters
        val metersRemainingInSegment = (
            instruction.distanceAlongRouteMeters +
                instruction.segmentDistanceMeters -
                progressMeters
            ).coerceAtLeast(0.0)

        val loweredFirst = instruction.text.replaceFirstChar { it.lowercase() }
        val instructionText = when {
            instruction.text == "Aangekomen" -> NavigationStrings.FOLLOW_ROUTE
            instruction.isContinuous && metersToManeuver > 25.0 -> NavigationStrings.inDistanceFor(
                NavigationStrings.formatDistance(metersToManeuver),
                loweredFirst,
                NavigationStrings.formatDistance(instruction.segmentDistanceMeters),
            )
            instruction.isContinuous -> NavigationStrings.continueFor(
                instruction.text,
                NavigationStrings.formatDistance(metersRemainingInSegment),
            )
            metersToManeuver <= 0.0 -> NavigationStrings.nowInstruction(instruction.text.lowercase())
            else -> NavigationStrings.inDistance(
                NavigationStrings.formatDistance(metersToManeuver),
                loweredFirst,
            )
        }

        val targetPrefix = if (target.label == NavigationStrings.HOME_LABEL) {
            NavigationStrings.BACK_TO
        } else {
            NavigationStrings.NEXT_STATION_PREFIX
        }
        val nextStationText = NavigationStrings.nextTargetDistance(
            targetPrefix,
            target.label,
            NavigationStrings.formatDistance((leg.distanceMeters - progressMeters).coerceAtLeast(0.0)),
        )
        val statusText = NavigationStrings.statusHeading(
            routeMode.label.lowercase(),
            NavigationStrings.formatDistance(progressMeters),
        )

        _uiState.update {
            it.copy(
                instructionText = instructionText,
                nextStationText = nextStationText,
                statusText = statusText,
            )
        }

        if (nextInstructionIndex != lastSpokenInstructionIndex) {
            when {
                instruction.isContinuous && metersToManeuver > 180.0 -> Unit
                instruction.isContinuous -> {
                    val speech = if (metersToManeuver > 25.0) {
                        NavigationStrings.speechInFor(
                            NavigationStrings.formatDistanceForSpeech(metersToManeuver),
                            instruction.text,
                            NavigationStrings.formatDistanceForSpeech(instruction.segmentDistanceMeters),
                        )
                    } else {
                        NavigationStrings.speechFor(
                            instruction.text,
                            NavigationStrings.formatDistanceForSpeech(metersRemainingInSegment),
                        )
                    }
                    ttsSpeaker.speak(speech)
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
                metersToManeuver in 0.0..180.0 -> {
                    val speech = if (metersToManeuver <= 10.0) {
                        NavigationStrings.speechNow(instruction.text)
                    } else {
                        NavigationStrings.speechIn(
                            NavigationStrings.formatDistanceForSpeech(metersToManeuver),
                            instruction.text,
                        )
                    }
                    ttsSpeaker.speak(speech)
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
                metersToManeuver < 0.0 -> {
                    ttsSpeaker.speak(instruction.text)
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
            }
        }
    }

    private fun updateOfflineFallbackGuidance(
        location: GeoCoordinate,
        target: NavigationTargetSpec,
    ) {
        val targetCoord = GeoCoordinate(target.latitude, target.longitude)
        val fallbackPoints = extractCachedLegPoints(cachedFullRoutePoints, location, targetCoord)
        val isDirectLine = fallbackPoints.size <= 2

        val (distanceToTarget, bearingDegrees) = GeoMath.distanceAndBearing(
            location.latitude,
            location.longitude,
            targetCoord.latitude,
            targetCoord.longitude,
        )
        val roundedBearing = bearingDegrees.roundToInt() % 360
        val cardinal = NavigationStrings.cardinalDirection(bearingDegrees)
        val formattedDist = NavigationStrings.formatDistance(distanceToTarget)
        val targetPrefix = if (target.label == NavigationStrings.HOME_LABEL) {
            NavigationStrings.BACK_TO
        } else {
            NavigationStrings.NEXT_STATION_PREFIX
        }

        val instruction = if (isDirectLine) {
            NavigationStrings.offlineDirectInstruction(cardinal, roundedBearing, formattedDist)
        } else {
            NavigationStrings.offlineCachedRouteInstruction(cardinal, roundedBearing, formattedDist)
        }

        _uiState.update {
            it.copy(
                routePoints = fallbackPoints,
                isRouteDashed = isDirectLine,
                activeTargetPoint = targetCoord,
                instructionText = instruction,
                nextStationText = NavigationStrings.nextTargetDistance(
                    targetPrefix,
                    target.label,
                    formattedDist,
                ),
                statusText = NavigationStrings.OFFLINE_MODE_STATUS,
            )
        }
    }

    private fun extractCachedLegPoints(
        fullRoute: List<GeoCoordinate>,
        origin: GeoCoordinate,
        destination: GeoCoordinate,
        maxOriginSnapMeters: Double = 800.0,
        maxDestinationSnapMeters: Double = 350.0,
    ): List<GeoCoordinate> {
        if (fullRoute.size < 2) return listOf(origin, destination)

        var bestStartIdx = -1
        var bestStartDist = Double.POSITIVE_INFINITY
        for (i in 0 until fullRoute.lastIndex) {
            val pt = fullRoute[i]
            val d = GeoMath.distanceMeters(origin.latitude, origin.longitude, pt.latitude, pt.longitude)
            if (d < bestStartDist) {
                bestStartDist = d
                bestStartIdx = i
            }
        }
        if (bestStartIdx < 0 || bestStartDist > maxOriginSnapMeters) {
            return listOf(origin, destination)
        }

        var bestEndIdx = -1
        var bestEndDist = Double.POSITIVE_INFINITY
        for (i in (bestStartIdx + 1)..fullRoute.lastIndex) {
            val pt = fullRoute[i]
            val d = GeoMath.distanceMeters(destination.latitude, destination.longitude, pt.latitude, pt.longitude)
            if (d < bestEndDist) {
                bestEndDist = d
                bestEndIdx = i
            }
        }

        if (bestEndIdx > bestStartIdx && bestEndDist <= maxDestinationSnapMeters) {
            val slice = ArrayList<GeoCoordinate>(bestEndIdx - bestStartIdx + 3)
            slice.add(origin)
            for (i in bestStartIdx..bestEndIdx) {
                slice.add(fullRoute[i])
            }
            slice.add(destination)
            return slice
        }
        return listOf(origin, destination)
    }

    private fun routeProgress(location: GeoCoordinate, points: List<GeoCoordinate>): RouteProgress {
        if (points.size < 2) return RouteProgress(0.0, Double.POSITIVE_INFINITY)
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = 111_320.0 * cos(location.latitude * (PI / 180.0))
        val originLat = location.latitude
        val originLon = location.longitude

        var accumulated = 0.0
        var nearestDistance = Double.POSITIVE_INFINITY
        var nearestProgress = 0.0

        var ax = (points[0].longitude - originLon) * metersPerDegLon
        var ay = (points[0].latitude - originLat) * metersPerDegLat

        for (index in 0 until points.lastIndex) {
            val next = points[index + 1]
            val bx = (next.longitude - originLon) * metersPerDegLon
            val by = (next.latitude - originLat) * metersPerDegLat

            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            val segmentLength = sqrt(abLenSq)

            val t = if (abLenSq > 0.0) {
                ((-ax * abx - ay * aby) / abLenSq).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val projX = ax + t * abx
            val projY = ay + t * aby
            val distanceToSegment = sqrt(projX * projX + projY * projY)

            if (distanceToSegment < nearestDistance) {
                nearestDistance = distanceToSegment
                nearestProgress = accumulated + t * segmentLength
            }

            accumulated += segmentLength
            ax = bx
            ay = by
        }
        return RouteProgress(nearestProgress, nearestDistance)
    }

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    override fun onCleared() {
        locationProvider.stopUpdates()
        ttsSpeaker.release()
        super.onCleared()
    }
}
