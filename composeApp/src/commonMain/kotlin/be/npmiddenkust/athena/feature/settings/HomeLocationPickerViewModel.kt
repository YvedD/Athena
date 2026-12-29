package be.npmiddenkust.athena.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

enum class PickerBaseMapLayer {
    TOPO,
    OSM,
    SATELLITE,
}

@Immutable
data class HomeLocationPickerUiState(
    val selectedPoint: GeoCoordinate? = null,
    val selectedFromGps: Boolean = false,
    val gpsPoint: GeoCoordinate? = null,
    val activeBaseLayer: PickerBaseMapLayer = PickerBaseMapLayer.OSM,
    val isRedLightEnabled: Boolean = false,
    val coordinatesLabel: String = HomeLocationPickerStrings.TAP_TO_SELECT,
    val isFetchingGps: Boolean = false,
    val camera: MapCameraSpec = MapCameraSpec(
        center = GeoCoordinate(DEFAULT_BELGIUM_LAT, DEFAULT_BELGIUM_LON),
        zoom = 11.5,
        requestId = 1L,
    ),
) {
    val canSave: Boolean
        get() = selectedPoint != null && selectedPoint.isValid

    val nightVisionMode: NightVisionMode
        get() = if (isRedLightEnabled) NightVisionMode.RED_LIGHT else NightVisionMode.DARK

    val effectiveMapLayer: AthenaMapLayer
        get() = if (isRedLightEnabled) {
            AthenaMapLayer.RED_LIGHT
        } else {
            when (activeBaseLayer) {
                PickerBaseMapLayer.TOPO -> AthenaMapLayer.TOPO
                PickerBaseMapLayer.OSM -> AthenaMapLayer.OSM
                PickerBaseMapLayer.SATELLITE -> AthenaMapLayer.SATELLITE
            }
        }

    fun buildMapScene(): AthenaMapScene {
        val markers = buildList {
            gpsPoint?.takeIf { it.isValid }?.let { gps ->
                add(
                    MapMarkerModel(
                        id = "home_picker_gps",
                        position = gps,
                        kind = MapMarkerKind.STANDARD,
                        colorArgb = if (isRedLightEnabled) 0xFFE6C85A17 else 0xFF38BDF8,
                        clickable = false,
                    ),
                )
            }
            selectedPoint?.takeIf { it.isValid }?.let { selected ->
                add(
                    MapMarkerModel(
                        id = "home_picker_selected",
                        position = selected,
                        kind = MapMarkerKind.HOME,
                        isSelected = true,
                        clickable = false,
                    ),
                )
            }
        }
        return AthenaMapScene(
            layer = effectiveMapLayer,
            utmGrid = null,
            showSubGrid500m = false,
            showQuadrantLabels = false,
            markers = markers,
            allowRotation = false,
            minZoom = 7.5,
            maxZoom = 19.0,
        )
    }

    companion object {
        const val DEFAULT_BELGIUM_LAT = 51.215
        const val DEFAULT_BELGIUM_LON = 2.927
    }
}

sealed interface HomeLocationPickerEvent {
    data object NavigateBack : HomeLocationPickerEvent
    data object RequestLocationPermission : HomeLocationPickerEvent
    data class FinishWithSelection(
        val latitude: Double,
        val longitude: Double,
        val addressLabel: String,
    ) : HomeLocationPickerEvent
    data class ShowMessage(val message: String) : HomeLocationPickerEvent
}

object HomeLocationPickerStrings {
    const val ACTION_BACK = "Terug"
    const val TITLE = "Thuislocatie aanwijzen"
    const val HINT = "Tik op de kaart om je vertrekplaats Thuis aan te duiden"
    const val LAYER_TOPO = "Topografisch"
    const val LAYER_OSM = "OSM"
    const val LAYER_SATELLITE = "Satelliet"
    const val LAYER_RED_LIGHT = "Roodlicht"
    const val TAP_TO_SELECT = "Tik op de kaart om je vertrekplaats Thuis te plaatsen."
    const val USE_GPS_BUTTON = "Huidige locatie"
    const val SAVE_BUTTON = "Thuislocatie bewaren"
    const val GPS_CENTERED_TOAST = "Gecentreerd op je huidige locatie"
    const val NO_GPS_TOAST = "Geen GPS-locatie beschikbaar"
    const val SELECT_POINT_FIRST_TOAST = "Tik eerst op de kaart om een thuislocatie te kiezen."

    fun formatSelectedCoords(point: GeoCoordinate?, hok: String?): String {
        if (point == null || !point.isValid) return TAP_TO_SELECT
        val latStr = formatFiveDecimals(point.latitude)
        val lonStr = formatFiveDecimals(point.longitude)
        return if (!hok.isNullOrBlank()) {
            "Gekozen punt: $latStr, $lonStr ($hok)"
        } else {
            "Gekozen punt: $latStr, $lonStr"
        }
    }

    fun formatSavedAddressLabel(fromGps: Boolean, hok: String?): String =
        when {
            fromGps && !hok.isNullOrBlank() -> "Huidige locatie ($hok)"
            fromGps -> "Huidige locatie"
            !hok.isNullOrBlank() -> "Gekozen op kaart ($hok)"
            else -> "Gekozen op kaart"
        }

    private fun formatFiveDecimals(value: Double): String {
        val factor = 100_000L
        val scaled = (value * factor).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absVal = abs(scaled)
        val intPart = absVal / factor
        val fracPart = (absVal % factor).toString().padStart(5, '0')
        return "$sign$intPart.$fracPart"
    }
}

class HomeLocationPickerViewModel(
    private val locationProvider: LocationAndCompassProvider,
    initialPoint: GeoCoordinate? = null,
    initialRedLightEnabled: Boolean = false,
) : ViewModel() {

    private var cameraRequestCounter = 1L

    private val _uiState = MutableStateFlow(
        createInitialState(
            locationProvider = locationProvider,
            initialPoint = initialPoint,
            initialRedLightEnabled = initialRedLightEnabled,
        ),
    )
    val uiState: StateFlow<HomeLocationPickerUiState> = _uiState.asStateFlow()

    private val _events = Channel<HomeLocationPickerEvent>(Channel.BUFFERED)
    val events: Flow<HomeLocationPickerEvent> = _events.receiveAsFlow()

    init {
        val current = _uiState.value
        if (current.selectedPoint == null && current.gpsPoint == null && locationProvider.hasLocationPermission()) {
            fetchCurrentGpsLocation(showFeedback = false)
        }
    }

    fun onBackClick() {
        _events.trySend(HomeLocationPickerEvent.NavigateBack)
    }

    fun onMapTap(point: GeoCoordinate) {
        if (!point.isValid) return
        val hok = resolveUtmHok(point)
        _uiState.update { state ->
            state.copy(
                selectedPoint = point,
                selectedFromGps = false,
                coordinatesLabel = HomeLocationPickerStrings.formatSelectedCoords(point, hok),
            )
        }
    }

    fun onSelectBaseLayer(layer: PickerBaseMapLayer) {
        _uiState.update { state ->
            val disableRed = layer == PickerBaseMapLayer.SATELLITE && state.isRedLightEnabled
            state.copy(
                activeBaseLayer = layer,
                isRedLightEnabled = if (disableRed) false else state.isRedLightEnabled,
            )
        }
    }

    fun onToggleRedLight() {
        _uiState.update { state ->
            val nextRed = !state.isRedLightEnabled
            val nextBase = if (nextRed && state.activeBaseLayer == PickerBaseMapLayer.SATELLITE) {
                PickerBaseMapLayer.OSM
            } else {
                state.activeBaseLayer
            }
            state.copy(
                isRedLightEnabled = nextRed,
                activeBaseLayer = nextBase,
            )
        }
    }

    fun syncRedLightFromHost(isRedLight: Boolean) {
        _uiState.update { state ->
            if (state.isRedLightEnabled == isRedLight) return@update state
            val nextBase = if (isRedLight && state.activeBaseLayer == PickerBaseMapLayer.SATELLITE) {
                PickerBaseMapLayer.OSM
            } else {
                state.activeBaseLayer
            }
            state.copy(isRedLightEnabled = isRedLight, activeBaseLayer = nextBase)
        }
    }

    fun onUseCurrentGpsClick() {
        if (locationProvider.hasLocationPermission()) {
            fetchCurrentGpsLocation(showFeedback = true)
        } else {
            _events.trySend(HomeLocationPickerEvent.RequestLocationPermission)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            fetchCurrentGpsLocation(showFeedback = true)
        } else {
            _events.trySend(HomeLocationPickerEvent.ShowMessage(HomeLocationPickerStrings.NO_GPS_TOAST))
        }
    }

    fun onSaveClick() {
        val state = _uiState.value
        val point = state.selectedPoint
        if (point == null || !point.isValid) {
            _events.trySend(HomeLocationPickerEvent.ShowMessage(HomeLocationPickerStrings.SELECT_POINT_FIRST_TOAST))
            return
        }
        val hok = resolveUtmHok(point)
        val label = HomeLocationPickerStrings.formatSavedAddressLabel(state.selectedFromGps, hok)
        _events.trySend(
            HomeLocationPickerEvent.FinishWithSelection(
                latitude = point.latitude,
                longitude = point.longitude,
                addressLabel = label,
            ),
        )
    }

    private fun fetchCurrentGpsLocation(showFeedback: Boolean) {
        if (_uiState.value.isFetchingGps) return
        _uiState.update { it.copy(isFetchingGps = true) }
        viewModelScope.launch {
            val snapshot = try {
                locationProvider.fetchCurrentLocation()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                _uiState.update { it.copy(isFetchingGps = false) }
            }

            val pt = snapshot?.coordinate?.takeIf { it.isValid }
            if (pt != null) {
                val hok = resolveUtmHok(pt)
                val nextReq = ++cameraRequestCounter
                _uiState.update { state ->
                    state.copy(
                        gpsPoint = pt,
                        selectedPoint = pt,
                        selectedFromGps = true,
                        coordinatesLabel = HomeLocationPickerStrings.formatSelectedCoords(pt, hok),
                        camera = MapCameraSpec(
                            center = pt,
                            zoom = 16.0,
                            requestId = nextReq,
                            animate = true,
                        ),
                    )
                }
                if (showFeedback) {
                    _events.trySend(HomeLocationPickerEvent.ShowMessage(HomeLocationPickerStrings.GPS_CENTERED_TOAST))
                }
            } else if (showFeedback) {
                _events.trySend(HomeLocationPickerEvent.ShowMessage(HomeLocationPickerStrings.NO_GPS_TOAST))
            }
        }
    }

    private fun resolveUtmHok(point: GeoCoordinate): String? =
        UtmUtil.cellFor(point.latitude, point.longitude)?.hok?.takeIf { it.isNotBlank() }

    private fun createInitialState(
        locationProvider: LocationAndCompassProvider,
        initialPoint: GeoCoordinate?,
        initialRedLightEnabled: Boolean,
    ): HomeLocationPickerUiState {
        val validInitial = initialPoint?.takeIf { it.isValid }
        val lastKnown = locationProvider.getLastKnownLocation()?.coordinate?.takeIf { it.isValid }
        val selected = validInitial ?: lastKnown
        val fromGps = validInitial == null && lastKnown != null
        val focus = selected ?: lastKnown
        val camera = if (focus != null) {
            MapCameraSpec(center = focus, zoom = 15.5, requestId = 1L, animate = false)
        } else {
            MapCameraSpec(
                center = GeoCoordinate(
                    HomeLocationPickerUiState.DEFAULT_BELGIUM_LAT,
                    HomeLocationPickerUiState.DEFAULT_BELGIUM_LON,
                ),
                zoom = 11.5,
                requestId = 1L,
                animate = false,
            )
        }
        val hok = selected?.let(::resolveUtmHok)
        return HomeLocationPickerUiState(
            selectedPoint = selected,
            selectedFromGps = fromGps,
            gpsPoint = lastKnown,
            activeBaseLayer = PickerBaseMapLayer.OSM,
            isRedLightEnabled = initialRedLightEnabled,
            coordinatesLabel = HomeLocationPickerStrings.formatSelectedCoords(selected, hok),
            camera = camera,
        )
    }
}
