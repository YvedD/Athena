package be.npmiddenkust.athena.feature.scout

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapCircleModel
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolygonKind
import be.npmiddenkust.athena.map.MapPolygonModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridCalculator
import be.npmiddenkust.athena.map.UtmGridRenderData
import be.npmiddenkust.athena.platform.DeviceLocationSnapshot
import kotlin.math.roundToInt

/**
 * Standaard startpositie van de Verkenningskaart (Bredene, UTM DS9876).
 */
val DEFAULT_SCOUT_MAP_CENTER = GeoCoordinate(51.238, 2.976)

/**
 * Kaartlaag in Verkenningsmodus: 1-tik cyclus Topo ↔ Satelliet ↔ Roodlicht-nachtzicht.
 */
enum class ScoutMapLayer(val shortLabel: String) {
    TOPO("Topo"),
    SATELLITE("Satelliet"),
    RED_LIGHT("Nacht");

    fun next(): ScoutMapLayer = when (this) {
        TOPO -> SATELLITE
        SATELLITE -> RED_LIGHT
        RED_LIGHT -> TOPO
    }

    fun toAthenaMapLayer(): AthenaMapLayer = when (this) {
        TOPO -> AthenaMapLayer.TOPO
        SATELLITE -> AthenaMapLayer.SATELLITE
        RED_LIGHT -> AthenaMapLayer.RED_LIGHT
    }
}

/**
 * Kwadrantcentrum voor een toegewezen UTM-hok (om nog te verkennen kwadranten te tonen).
 */
@Immutable
data class ScoutAssignedQuadrantCenter(
    val blockDisplayCode: String,
    val quadrant: Int,
    val center: GeoCoordinate,
)

/**
 * Overzicht van een toegewezen UTM-hok en de verkenningsstatus van kwadranten 1..4.
 */
@Immutable
data class ScoutBlockCoverage(
    val blockDisplayCode: String,
    val quadrants: List<ScoutQuadrantCoverageItem>,
) {
    val plannedCount: Int
        get() = quadrants.count { it.plannedStation != null }
}

@Immutable
data class ScoutQuadrantCoverageItem(
    val blockDisplayCode: String,
    val quadrant: Int,
    val center: GeoCoordinate,
    val plannedStation: PlannedStationEntity?,
)

/**
 * Actieve, fysiek versleepbare concept-pin vóór de uiteindelijke bevestiging.
 */
@Immutable
data class ScoutDraftPin(
    val coordinate: GeoCoordinate,
    val utmCode: String,
    val quadrant: String,
    val originGpsCoordinate: GeoCoordinate? = null,
    val originGpsAccuracyMeters: Float? = null,
    val isFieldOrigin: Boolean = true,
    val editingStationId: String? = null,
    val snappedHistoricalPoint: GeoCoordinate? = null,
    val isOutsideAssignedBlocks: Boolean = false,
    val existingStationInTargetQuadrant: PlannedStationEntity? = null,
    val nearestOtherPlannedDistanceMeters: Double? = null,
    val nearestOtherPlannedLabel: String = "",
    val displacementFromGpsMeters: Double = 0.0,
    val bearingFromGpsCardinal: String = "",
    val isDragging: Boolean = false,
) {
    val isOverlapWarning: Boolean
        get() = nearestOtherPlannedDistanceMeters != null &&
            nearestOtherPlannedDistanceMeters < OVERLAP_WARNING_METERS

    val isUpdatingExistingSameStation: Boolean
        get() = editingStationId != null &&
            (existingStationInTargetQuadrant == null || existingStationInTargetQuadrant.id == editingStationId)

    val willReplaceDifferentStation: Boolean
        get() = existingStationInTargetQuadrant != null &&
            existingStationInTargetQuadrant.id != editingStationId

    val hasMeaningfulGpsDisplacement: Boolean
        get() = originGpsCoordinate != null && displacementFromGpsMeters >= 3.0

    val gpsDisplacementBadge: String
        get() = if (hasMeaningfulGpsDisplacement) {
            val meters = displacementFromGpsMeters.roundToInt()
            if (bearingFromGpsCardinal.isNotBlank()) "+$meters m $bearingFromGpsCardinal" else "+$meters m"
        } else {
            ""
        }

    companion object {
        const val OVERLAP_WARNING_METERS: Double = 300.0
    }
}

/**
 * Gedeelde Nederlandse UI-teksten voor de Verkenningsmodus (Afspeelpunten uitzetten).
 */
object ScoutStationsStrings {
    const val ACTION_BACK = "Terug"
    const val ACTION_CANCEL = "Annuleer"
    const val ACTION_SAVE = "Opslaan"
    const val ACTION_UPDATE = "Bijwerken"
    const val ACTION_REPLACE = "Vervangen"
    const val ACTION_MOVE = "Verplaatsen"
    const val ACTION_DELETE = "Verwijderen"
    const val ACTION_CLOSE = "Sluit"
    const val ACTION_FOLLOW_ON = "Volgen"
    const val ACTION_FOLLOW_OFF = "Volg mij"
    const val ACTION_RESET_GPS = "GPS"

    const val WAITING_GPS_TITLE = "Wachten op GPS-locatie…"
    const val WAITING_GPS_HINT = "Of druk lang op de kaart om alvast een punt te plaatsen"
    const val NO_PERMISSION_TITLE = "Locatietoegang nodig voor live positie"
    const val NO_PERMISSION_HINT = "Geef locatietoegang of druk lang op de kaart"
    const val IDLE_DRAG_HINT = "Tik om pin te plaatsen & verslepen · of druk lang op kaart"
    const val DRAG_INSTRUCTION = "Sleep de pin naar de exacte standplaats (of tik op kaart)"
    const val SOURCE_FIELD_VERIFIED = "Ter plaatse verkend"
    const val SOURCE_MAP_PLANNED = "Op kaart voorbereid"
    const val HISTORICAL_SNAP_HINT = "Vastgeklikt op eerder telpunt uit vorig bezoek"

    const val COVERAGE_DIALOG_TITLE = "Verkenningsoverzicht"
    const val COVERAGE_DIALOG_SUBTITLE = "Tik op een kwadrant om er direct naartoe te vliegen"
    const val COVERAGE_EMPTY_BLOCKS =
        "Nog geen toegewezen UTM-hokken ingesteld. Je kan toch overal op de kaart afspeelpunten opslaan."
    const val COVERAGE_OUTSIDE_HEADER = "Buiten toegewezen UTM-hokken"

    const val DELETE_DIALOG_TITLE = "Afspeelpunt verwijderen?"
    const val DELETE_CONFIRM = "Verwijderen"

    fun idleMarkQuestion(utmCode: String, quadrant: String): String =
        "Deze locatie markeren voor UTM $utmCode · Kwadrant $quadrant ?"

    fun idleUpdateQuestion(utmCode: String, quadrant: String): String =
        "Afspeelpunt bijwerken voor UTM $utmCode · Kwadrant $quadrant ?"

    fun idleArrivalPulseQuestion(utmCode: String, quadrant: String): String =
        "Nog geen afspeelpunt in UTM $utmCode · Kwadrant $quadrant — Markeren?"

    fun draftSaveQuestion(utmCode: String, quadrant: String): String =
        "Opslaan als afspeelpunt voor UTM $utmCode · Kwadrant $quadrant ?"

    fun outsideAssignedWarning(utmCode: String): String =
        "UTM $utmCode valt buiten je toegewezen hokken — toch opslaan?"

    fun overlapWarning(distanceMeters: Double, neighborLabel: String): String =
        "Let op: ${distanceMeters.roundToInt()} m van $neighborLabel (< 300 m)"

    fun replaceWarning(utmCode: String, quadrant: String): String =
        "Vervangt je huidige afspeelpunt in $utmCode · Q$quadrant"

    fun existingDistanceHint(distanceMeters: Double): String =
        "Huidig punt in dit kwadrant op ${distanceMeters.roundToInt()} m · tik om te verplaatsen"

    fun selectedStationTitle(utmCode: String, quadrant: String): String =
        "Afspeelpunt · UTM $utmCode · Kwadrant $quadrant"

    fun deleteMessage(utmCode: String, quadrant: String): String =
        "Het vooraf verkende afspeelpunt voor UTM $utmCode · Kwadrant $quadrant wordt verwijderd. Bestaande telrondes en waarnemingen blijven ongemoeid."

    fun savedToast(utmCode: String, quadrant: String, replaced: Boolean): String =
        if (replaced) {
            "Afspeelpunt voor UTM $utmCode · Q$quadrant bijgewerkt"
        } else {
            "Afspeelpunt voor UTM $utmCode · Q$quadrant opgeslagen"
        }

    fun deletedToast(utmCode: String, quadrant: String): String =
        "Afspeelpunt voor UTM $utmCode · Q$quadrant verwijderd"

    fun gpsAccuracyLabel(accuracyMeters: Float?): String =
        if (accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters > 0f) {
            "±${accuracyMeters.roundToInt()} m"
        } else {
            ""
        }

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
}

/**
 * Eenmalige UI- en haptische events vanuit [ScoutStationsViewModel].
 */
sealed interface ScoutUiEvent {
    data object NavigateBack : ScoutUiEvent
    data object RequestLocationPermission : ScoutUiEvent
    data object HapticGrab : ScoutUiEvent
    data object HapticQuadrantCrossed : ScoutUiEvent
    data object HapticHistoricalSnap : ScoutUiEvent
    data object HapticSaved : ScoutUiEvent
    data class ShowMessage(val message: String, val isLong: Boolean = false) : ScoutUiEvent
}

/**
 * Volledige, onveranderlijke UI-toestand voor het Verkenningsscherm.
 */
@Immutable
data class ScoutStationsUiState(
    val mapLayer: ScoutMapLayer = ScoutMapLayer.TOPO,
    val subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    val camera: MapCameraSpec = MapCameraSpec(
        center = DEFAULT_SCOUT_MAP_CENTER,
        zoom = 14.5,
        orientationDegrees = 0f,
        requestId = 1L,
    ),
    val currentZoom: Double = 14.5,
    val isFollowingGps: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val currentLocation: DeviceLocationSnapshot? = null,
    val currentUtmCode: String = "",
    val currentQuadrant: String = "",
    val trailPoints: List<GeoCoordinate> = emptyList(),
    val smartArrivalPulseActive: Boolean = false,
    val utmGrid: UtmGridRenderData? = null,
    val assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList(),
    val assignedQuadrantCenters: List<ScoutAssignedQuadrantCenter> = emptyList(),
    val plannedStations: List<PlannedStationEntity> = emptyList(),
    val historicalStations: List<StationAnchorResolver.CanonicalStation> = emptyList(),
    val draftPin: ScoutDraftPin? = null,
    val selectedStationId: String? = null,
    val showCoverageDialog: Boolean = false,
    val pendingDeleteStation: PlannedStationEntity? = null,
    val savedPulseCoordinate: GeoCoordinate? = null,
    val savedPulseRequestId: Long = 0L,
    val isSaving: Boolean = false,
) {
    val isRedLightEnabled: Boolean
        get() = mapLayer == ScoutMapLayer.RED_LIGHT

    val selectedStation: PlannedStationEntity?
        get() = selectedStationId?.let { id -> plannedStations.firstOrNull { it.id == id } }

    val currentQuadrantExistingStation: PlannedStationEntity?
        get() = if (currentUtmCode.isNotBlank() && currentQuadrant.isNotBlank()) {
            plannedStations.firstOrNull {
                it.utmCode == currentUtmCode && it.quadrant == currentQuadrant
            }
        } else {
            null
        }

    val assignedBlockDisplayCodes: Set<String>
        get() = assignedBlocks.mapTo(HashSet()) { it.displayCode }

    val assignedQuadrantCount: Int
        get() = assignedBlocks.size * 4

    val plannedInAssignedCount: Int
        get() {
            val assigned = assignedBlockDisplayCodes
            return plannedStations.count { it.utmCode in assigned }
        }

    val outsideAssignedPlannedStations: List<PlannedStationEntity>
        get() {
            val assigned = assignedBlockDisplayCodes
            return plannedStations.filter { it.utmCode !in assigned }
        }

    val coverageLabel: String
        get() = if (assignedQuadrantCount > 0) {
            "$plannedInAssignedCount/$assignedQuadrantCount"
        } else {
            "${plannedStations.size}"
        }

    val blockCoverages: List<ScoutBlockCoverage>
        get() {
            val plannedByKey = plannedStations.associateBy { it.utmCode to it.quadrant }
            val centersByBlock = assignedQuadrantCenters.groupBy { it.blockDisplayCode }
            return assignedBlocks.map { block ->
                val blockCenters = centersByBlock[block.displayCode].orEmpty().associateBy { it.quadrant }
                val items = (1..4).map { q ->
                    ScoutQuadrantCoverageItem(
                        blockDisplayCode = block.displayCode,
                        quadrant = q,
                        center = blockCenters[q]?.center ?: DEFAULT_SCOUT_MAP_CENTER,
                        plannedStation = plannedByKey[block.displayCode to q.toString()],
                    )
                }
                ScoutBlockCoverage(
                    blockDisplayCode = block.displayCode,
                    quadrants = items,
                )
            }
        }

    fun buildMapScene(): AthenaMapScene {
        val isRed = isRedLightEnabled
        val activeEditingId = draftPin?.editingStationId
        val plannedKeySet = plannedStations.mapTo(HashSet()) { it.utmCode to it.quadrant }

        val polygons = buildList {
            if (utmGrid == null && assignedBlocks.isNotEmpty()) {
                UtmGridCalculator.buildAssignedBlockQuads(assignedBlocks).orEmpty().forEach { quad ->
                    add(
                        MapPolygonModel(
                            id = "scout_assigned_${quad.code}",
                            corners = listOf(quad.southWest, quad.southEast, quad.northEast, quad.northWest),
                            kind = MapPolygonKind.ASSIGNED_UTM_BLOCK,
                            strokeWidthDp = 2.2f,
                        ),
                    )
                }
            }
        }

        val circles = buildList {
            val loc = currentLocation
            val accuracy = loc?.accuracyMeters
            if (loc != null && loc.coordinate.isValid && accuracy != null && accuracy.isFinite() && accuracy in 4f..180f) {
                add(
                    MapCircleModel(
                        id = "scout_gps_accuracy",
                        center = loc.coordinate,
                        radiusMeters = accuracy.toDouble(),
                        dashed = false,
                        fillColorArgb = if (isRed) 0x22D94B2BL else 0x2438BDF8L,
                        strokeColorArgb = if (isRed) 0x88D95A2BL else 0x8838BDF8L,
                    ),
                )
            }
        }

        val polylines = buildList {
            if (trailPoints.size >= 2) {
                add(
                    MapPolylineModel(
                        id = "scout_session_trail",
                        points = trailPoints,
                        kind = MapPolylineKind.SCOUT_TRAIL,
                        colorArgb = if (isRed) 0xB3D95A2BL else 0xCC38BDF8L,
                        casingColorArgb = if (isRed) 0x660A0000L else 0x66080E14L,
                        strokeWidthDp = 3.0f,
                    ),
                )
            }
        }

        val markers = buildList {
            // 1. Subtiele kwadrantcentra enkel voor nog niet verkende toegewezen kwadranten
            assignedQuadrantCenters.forEach { qc ->
                if (!qc.center.isValid) return@forEach
                if ((qc.blockDisplayCode to qc.quadrant.toString()) in plannedKeySet) return@forEach
                add(
                    MapMarkerModel(
                        id = "scout_unvisited_${qc.blockDisplayCode}_q${qc.quadrant}",
                        position = qc.center,
                        kind = MapMarkerKind.UNVISITED_STATION,
                        colorArgb = if (isRed) 0x88B83227L else 0x8894A3B8L,
                        clickable = false,
                    ),
                )
            }

            // 2. Eerdere echte telpunten (groen ✓) als veldreferentie
            historicalStations.forEachIndexed { idx, hist ->
                add(
                    MapMarkerModel(
                        id = "scout_hist_${hist.utmCode}_${hist.quadrant}_$idx",
                        position = GeoCoordinate(hist.latitude, hist.longitude),
                        kind = MapMarkerKind.VISITED_STATION,
                        colorArgb = if (isRed) 0xB3B84A24L else 0xCC43A047L,
                        clickable = false,
                    ),
                )
            }

            // 3. Opgeslagen vooraf verkende afspeelpunten (cyaan bakens)
            plannedStations.forEach { station ->
                if (station.id == activeEditingId) return@forEach
                val isSelected = station.id == selectedStationId
                val isOutside = assignedBlocks.isNotEmpty() && station.utmCode !in assignedBlockDisplayCodes
                add(
                    MapMarkerModel(
                        id = station.id,
                        position = GeoCoordinate(station.latitude, station.longitude),
                        kind = MapMarkerKind.PLANNED_STATION,
                        badgeCode = "Q${station.quadrant}",
                        badgeBorderColorArgb = when {
                            isRed -> 0xFFD95A2BL
                            isOutside -> 0xFFFFA94DL
                            else -> 0xFF38BDF8L
                        },
                        colorArgb = when {
                            isRed -> 0xE64A0E0EL
                            isOutside -> 0xE63B240EL
                            else -> 0xE60E3B54L
                        },
                        isSelected = isSelected,
                        clickable = draftPin == null,
                    ),
                )
            }

            // 4. Live GPS-positie (blauwe stip)
            currentLocation?.coordinate?.takeIf { it.isValid }?.let { loc ->
                add(
                    MapMarkerModel(
                        id = "scout_live_gps",
                        position = loc,
                        kind = MapMarkerKind.STANDARD,
                        colorArgb = if (isRed) 0xFFD95A2BL else 0xFF0082FFL,
                        isSelected = true,
                        clickable = false,
                    ),
                )
            }
        }

        return AthenaMapScene(
            layer = mapLayer.toAthenaMapLayer(),
            utmGrid = utmGrid,
            showSubGrid500m = true,
            showQuadrantLabels = true,
            subGridLineStyle = subGridLineStyle,
            markers = markers,
            polylines = polylines,
            polygons = polygons,
            circles = circles,
            allowRotation = false,
            minZoom = 8.0,
            maxZoom = 19.0,
        )
    }
}
