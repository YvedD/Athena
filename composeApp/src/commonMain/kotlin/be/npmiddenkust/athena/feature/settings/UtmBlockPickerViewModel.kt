package be.npmiddenkust.athena.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmCoordinate
import be.npmiddenkust.athena.UtmUtil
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
import be.npmiddenkust.athena.map.UtmGridCalculator
import be.npmiddenkust.athena.map.UtmGridRenderData
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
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
import kotlin.math.floor
import kotlin.math.roundToLong

@Immutable
data class PendingUtmBlockConfirmation(
    val blockCode: String,
    val displayLabel: String,
    val isAlreadySelected: Boolean,
)

@Immutable
data class SelectedUtmBlockChipModel(
    val code: String,
    val label: String,
    val center: GeoCoordinate,
    val corners: List<GeoCoordinate>,
    val shortCode: String,
)

@Immutable
data class UtmBlockPickerUiState(
    val selectedBlocks: List<SelectedUtmBlockChipModel> = emptyList(),
    val pendingConfirmation: PendingUtmBlockConfirmation? = null,
    val pendingCorners: List<GeoCoordinate>? = null,
    val activeBaseLayer: PickerBaseMapLayer = PickerBaseMapLayer.TOPO,
    val isRedLightEnabled: Boolean = false,
    val homePoint: GeoCoordinate? = null,
    val gpsPoint: GeoCoordinate? = null,
    val utmGrid: UtmGridRenderData? = null,
    val tooZoomedOut: Boolean = false,
    val currentZoom: Double = 12.5,
    val isFetchingGps: Boolean = false,
    val camera: MapCameraSpec = MapCameraSpec(
        center = GeoCoordinate(DEFAULT_BELGIUM_LAT, DEFAULT_BELGIUM_LON),
        zoom = 11.5,
        requestId = 1L,
    ),
) {
    val selectedCodes: Set<String>
        get() = selectedBlocks.mapTo(linkedSetOf()) { it.code }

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
        val layer = effectiveMapLayer
        val isRed = layer.isRedLight
        val isLight = layer.isLightBackground

        val polygons = buildList {
            for (item in selectedBlocks) {
                val fill = when {
                    isRed -> 0x48B84A24L
                    isLight -> 0x5C22C55EL
                    else -> 0x6480D97AL
                }
                val stroke = when {
                    isRed -> 0xFFD9C85A17L and 0xFFFFFFFFL
                    isLight -> 0xFF10823EL
                    else -> 0xFF80D97AL
                }
                add(
                    MapPolygonModel(
                        id = "utm_selected_${item.code}",
                        corners = item.corners,
                        kind = MapPolygonKind.COUNTED_UTM_BLOCK,
                        label = item.shortCode,
                        fillColorArgb = fill,
                        strokeColorArgb = if (isRed) 0xD9C85A17L else stroke,
                        strokeWidthDp = 2.6f,
                    ),
                )
            }
            val pending = pendingConfirmation
            val pCorners = pendingCorners
            if (pending != null && !pCorners.isNullOrEmpty()) {
                add(
                    MapPolygonModel(
                        id = "utm_pending_${pending.blockCode}",
                        corners = pCorners,
                        kind = MapPolygonKind.CUSTOM,
                        fillColorArgb = if (isRed) 0x5FD94B2BL else 0x6638BDF8L,
                        strokeColorArgb = if (isRed) 0xFFD94B2BL else 0xFF38BDF8L,
                        strokeWidthDp = 3.2f,
                    ),
                )
            }
        }

        val markers = buildList {
            homePoint?.takeIf { it.isValid }?.let { home ->
                add(
                    MapMarkerModel(
                        id = "utm_picker_home",
                        position = home,
                        kind = MapMarkerKind.HOME,
                        clickable = false,
                    ),
                )
            }
            gpsPoint?.takeIf { it.isValid }?.let { gps ->
                add(
                    MapMarkerModel(
                        id = "utm_picker_gps",
                        position = gps,
                        kind = MapMarkerKind.STANDARD,
                        colorArgb = if (isRed) 0xFFD94B2BL else 0xFF38BDF8L,
                        clickable = false,
                    ),
                )
            }
        }

        return AthenaMapScene(
            layer = layer,
            utmGrid = utmGrid,
            showSubGrid500m = false,
            showQuadrantLabels = false,
            polygons = polygons,
            markers = markers,
            allowRotation = false,
            minZoom = 7.5,
            maxZoom = 18.0,
        )
    }

    companion object {
        const val MIN_GRID_ZOOM = 10.5
        const val DEFAULT_BELGIUM_LAT = 51.215
        const val DEFAULT_BELGIUM_LON = 2.927
    }
}

sealed interface UtmBlockPickerEvent {
    data object NavigateBack : UtmBlockPickerEvent
    data object RequestLocationPermission : UtmBlockPickerEvent
    data class FinishWithSelectedBlocks(val selectedCodes: List<String>) : UtmBlockPickerEvent
    data class ShowMessage(val message: String) : UtmBlockPickerEvent
}

object UtmBlockPickerStrings {
    const val ACTION_BACK = "Terug"
    const val ACTION_CANCEL = "Annuleren"
    const val ACTION_OK = "OK"
    const val ACTION_REMOVE = "Verwijderen"
    const val TITLE = "UTM-hokken kiezen"
    const val HINT = "Tik op een 1×1 km UTM-hok op de kaart om het toe te voegen of te verwijderen"
    const val ZOOM_IN_HINT = "Zoom verder in om het 1×1 km UTM-raster te zien"
    const val ZOOM_IN_TOAST = "Zoom iets verder in om een UTM-hok aan te tikken"
    const val NONE_SELECTED = "Tik op de kaart om je eerste UTM-hok te kiezen."
    const val SAVE_BUTTON = "Selectie bewaren"
    const val MY_LOCATION_BUTTON = "Mijn locatie"
    const val NO_GPS_TOAST = "Geen GPS-locatie beschikbaar"
    const val LAYER_TOPO = "Topografisch"
    const val LAYER_OSM = "OSM"
    const val LAYER_SATELLITE = "Satelliet"
    const val LAYER_RED_LIGHT = "Roodlicht"

    fun countBadge(count: Int): String = "$count gekozen"
    fun dialogTitle(displayLabel: String): String = "UTM-hok $displayLabel"
    fun addDialogMessage(displayLabel: String): String =
        "Dit UTM-hok ($displayLabel) toevoegen aan de reeks?"
    fun removeDialogMessage(displayLabel: String): String =
        "Dit UTM-hok ($displayLabel) verwijderen uit de reeks?"
}

class UtmBlockPickerViewModel(
    private val locationProvider: LocationAndCompassProvider,
    initialSelectedBlocks: Collection<String> = emptyList(),
    initialHomePoint: GeoCoordinate? = null,
    initialRedLightEnabled: Boolean = false,
) : ViewModel() {

    private var cameraRequestCounter = 1L
    private var boundingBoxRequestCounter = 1L
    private var gridJob: Job? = null
    private var lastGridKey: String? = null

    private val _uiState = MutableStateFlow(
        createInitialState(
            locationProvider = locationProvider,
            initialSelectedBlocks = initialSelectedBlocks,
            initialHomePoint = initialHomePoint,
            initialRedLightEnabled = initialRedLightEnabled,
        ),
    )
    val uiState: StateFlow<UtmBlockPickerUiState> = _uiState.asStateFlow()

    private val _events = Channel<UtmBlockPickerEvent>(Channel.BUFFERED)
    val events: Flow<UtmBlockPickerEvent> = _events.receiveAsFlow()

    init {
        val current = _uiState.value
        if (current.selectedBlocks.isEmpty() &&
            current.homePoint == null &&
            current.gpsPoint == null &&
            locationProvider.hasLocationPermission()
        ) {
            centerOnCurrentGps(showToastIfMissing = false)
        }
    }

    fun onBackClick() {
        _events.trySend(UtmBlockPickerEvent.NavigateBack)
    }

    fun onSaveClick() {
        val sortedCodes = _uiState.value.selectedBlocks.map { it.code }.sorted()
        _events.trySend(UtmBlockPickerEvent.FinishWithSelectedBlocks(sortedCodes))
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
                PickerBaseMapLayer.TOPO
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
                PickerBaseMapLayer.TOPO
            } else {
                state.activeBaseLayer
            }
            state.copy(isRedLightEnabled = isRedLight, activeBaseLayer = nextBase)
        }
    }

    fun onMyLocationClick() {
        if (locationProvider.hasLocationPermission()) {
            centerOnCurrentGps(showToastIfMissing = true)
        } else {
            _events.trySend(UtmBlockPickerEvent.RequestLocationPermission)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            centerOnCurrentGps(showToastIfMissing = true)
        } else {
            _events.trySend(UtmBlockPickerEvent.ShowMessage(UtmBlockPickerStrings.NO_GPS_TOAST))
        }
    }

    fun onCameraChanged(center: GeoCoordinate, zoom: Double, boundingBox: BoundingBoxData) {
        _uiState.update { it.copy(currentZoom = zoom) }
        val key = buildGridKey(boundingBox, zoom)
        if (key == lastGridKey) return
        lastGridKey = key

        if (zoom < UtmBlockPickerUiState.MIN_GRID_ZOOM) {
            gridJob?.cancel()
            _uiState.update { it.copy(utmGrid = null, tooZoomedOut = true) }
            return
        }

        gridJob?.cancel()
        gridJob = viewModelScope.launch {
            val grid = withContext(Dispatchers.Default) {
                UtmGridCalculator.computeCancellable(
                    center = center,
                    boundingBox = boundingBox,
                    zoomLevel = zoom,
                    includeSubGrid = false,
                    assignedBlocks = emptyList(),
                )
            }
            _uiState.update { state ->
                state.copy(
                    utmGrid = grid,
                    tooZoomedOut = grid == null,
                )
            }
        }
    }

    fun onMapTap(point: GeoCoordinate) {
        if (!point.isValid) return
        val state = _uiState.value
        if (state.currentZoom < UtmBlockPickerUiState.MIN_GRID_ZOOM || state.tooZoomedOut) {
            _events.trySend(UtmBlockPickerEvent.ShowMessage(UtmBlockPickerStrings.ZOOM_IN_TOAST))
            return
        }
        val block = resolveBlockAt(point) ?: return
        val zoneBand = block.code.take(3)
        val displayLabel = "$zoneBand ${block.displayCode}"
        val alreadySelected = state.selectedBlocks.any { it.code == block.code }
        val corners = buildBlockChipModel(block.code)?.corners
        _uiState.update {
            it.copy(
                pendingConfirmation = PendingUtmBlockConfirmation(
                    blockCode = block.code,
                    displayLabel = displayLabel,
                    isAlreadySelected = alreadySelected,
                ),
                pendingCorners = corners,
            )
        }
    }

    fun onConfirmPendingBlock() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { state ->
            val currentCodes = state.selectedBlocks.mapTo(linkedSetOf()) { it.code }
            if (pending.isAlreadySelected) {
                currentCodes.remove(pending.blockCode)
            } else {
                currentCodes.add(pending.blockCode)
            }
            state.copy(
                selectedBlocks = buildSortedChipModels(currentCodes),
                pendingConfirmation = null,
                pendingCorners = null,
            )
        }
    }

    fun onDismissPendingBlock() {
        _uiState.update {
            it.copy(pendingConfirmation = null, pendingCorners = null)
        }
    }

    fun onFocusSelectedBlock(code: String) {
        val target = _uiState.value.selectedBlocks.firstOrNull { it.code == code } ?: return
        val nextReq = ++cameraRequestCounter
        val targetZoom = maxOf(_uiState.value.currentZoom, 12.8)
        _uiState.update { state ->
            state.copy(
                camera = MapCameraSpec(
                    center = target.center,
                    zoom = targetZoom,
                    requestId = nextReq,
                    animate = true,
                ),
            )
        }
    }

    fun onRemoveSelectedBlock(code: String) {
        _uiState.update { state ->
            state.copy(
                selectedBlocks = state.selectedBlocks.filterNot { it.code == code },
            )
        }
    }

    private fun centerOnCurrentGps(showToastIfMissing: Boolean) {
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
                val nextReq = ++cameraRequestCounter
                val targetZoom = maxOf(_uiState.value.currentZoom, 13.0)
                _uiState.update { state ->
                    state.copy(
                        gpsPoint = pt,
                        camera = MapCameraSpec(
                            center = pt,
                            zoom = targetZoom,
                            requestId = nextReq,
                            animate = true,
                        ),
                    )
                }
            } else if (showToastIfMissing) {
                _events.trySend(UtmBlockPickerEvent.ShowMessage(UtmBlockPickerStrings.NO_GPS_TOAST))
            }
        }
    }

    private fun resolveBlockAt(point: GeoCoordinate): UtmUtil.AssignedBlock? {
        val utm = UtmUtil.latLonToUtm(point.latitude, point.longitude) ?: return null
        val mgrs = UtmUtil.utmToMgrs(utm, point.latitude) ?: return null
        val hok = UtmUtil.hokFor(mgrs)
        return UtmUtil.parseAssignedBlock("${mgrs.zone}${mgrs.band}$hok")
    }

    private fun buildGridKey(box: BoundingBoxData, zoom: Double): String {
        fun r3(v: Double): Long = (v * 1000.0).roundToLong()
        val z10 = (zoom * 10.0).roundToLong()
        return "${r3(box.latSouth)}:${r3(box.latNorth)}:${r3(box.lonWest)}:${r3(box.lonEast)}:$z10"
    }

    private fun createInitialState(
        locationProvider: LocationAndCompassProvider,
        initialSelectedBlocks: Collection<String>,
        initialHomePoint: GeoCoordinate?,
        initialRedLightEnabled: Boolean,
    ): UtmBlockPickerUiState {
        val normalizedCodes = initialSelectedBlocks
            .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
            .toSet()
        val chipModels = buildSortedChipModels(normalizedCodes)
        val validHome = initialHomePoint?.takeIf { it.isValid }
        val lastKnown = locationProvider.getLastKnownLocation()?.coordinate?.takeIf { it.isValid }

        val camera = when {
            chipModels.size > 1 -> {
                val allCorners = chipModels.flatMap { it.corners }
                val box = BoundingBoxData(
                    latNorth = allCorners.maxOf { it.latitude },
                    lonEast = allCorners.maxOf { it.longitude },
                    latSouth = allCorners.minOf { it.latitude },
                    lonWest = allCorners.minOf { it.longitude },
                )
                MapCameraSpec(
                    center = chipModels.first().center,
                    zoom = 12.8,
                    boundingBoxRequest = MapBoundingBoxRequest(
                        box = box,
                        paddingPx = 128,
                        maxZoom = 13.5,
                        animate = false,
                        requestId = ++boundingBoxRequestCounter,
                    ),
                    requestId = 1L,
                )
            }
            chipModels.size == 1 -> MapCameraSpec(
                center = chipModels.first().center,
                zoom = 12.8,
                requestId = 1L,
            )
            validHome != null -> MapCameraSpec(
                center = validHome,
                zoom = 12.5,
                requestId = 1L,
            )
            lastKnown != null -> MapCameraSpec(
                center = lastKnown,
                zoom = 12.5,
                requestId = 1L,
            )
            else -> MapCameraSpec(
                center = GeoCoordinate(
                    UtmBlockPickerUiState.DEFAULT_BELGIUM_LAT,
                    UtmBlockPickerUiState.DEFAULT_BELGIUM_LON,
                ),
                zoom = 11.5,
                requestId = 1L,
            )
        }

        return UtmBlockPickerUiState(
            selectedBlocks = chipModels,
            activeBaseLayer = PickerBaseMapLayer.TOPO,
            isRedLightEnabled = initialRedLightEnabled,
            homePoint = validHome,
            gpsPoint = lastKnown,
            currentZoom = camera.zoom,
            camera = camera,
        )
    }

    private fun buildSortedChipModels(codes: Set<String>): List<SelectedUtmBlockChipModel> =
        codes.sorted().mapNotNull(::buildBlockChipModel)

    private fun buildBlockChipModel(code: String): SelectedUtmBlockChipModel? {
        val block = UtmUtil.parseAssignedBlock(code) ?: return null
        val e = floor(block.easting / 1000.0) * 1000.0
        val n = floor(block.northing / 1000.0) * 1000.0
        val sw = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e, n)
        val se = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e + 1000.0, n)
        val ne = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e + 1000.0, n + 1000.0)
        val nw = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e, n + 1000.0)
        val center = UtmUtil.utmToLatLon(
            UtmCoordinate(block.zone, block.hemisphere, e + 500.0, n + 500.0),
        )
        val label = "${block.code.take(3)} ${block.displayCode}"
        return SelectedUtmBlockChipModel(
            code = block.code,
            label = label,
            center = center,
            corners = listOf(sw, se, ne, nw),
            shortCode = block.displayCode,
        )
    }
}
