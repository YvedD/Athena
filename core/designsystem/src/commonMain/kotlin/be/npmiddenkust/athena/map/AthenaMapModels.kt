package be.npmiddenkust.athena.map

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import be.npmiddenkust.athena.GeoCoordinate

/**
 * Kaartlaag en nachtzichtmodus voor [AthenaMapSurface].
 */
enum class AthenaMapLayer {
    TOPO,
    OSM,
    DARK,
    SATELLITE,
    RED_LIGHT;

    val isRedLight: Boolean
        get() = this == RED_LIGHT

    val isLightBackground: Boolean
        get() = this == TOPO || this == OSM
}

/**
 * Lijnstijl voor het 500 × 500 m kwadrant-subgrid.
 */
enum class MapSubGridLineStyle {
    SOLID,
    DASHED,
    LONG_DASHED,
    DOTTED,
    DASH_DOT,
    DASH_DOT_DOT;

    companion object {
        fun fromConfigString(value: String): MapSubGridLineStyle =
            when (value.trim().lowercase()) {
                "solid" -> SOLID
                "dashed" -> DASHED
                "long_dashed" -> LONG_DASHED
                "dotted" -> DOTTED
                "dash_dot_dot" -> DASH_DOT_DOT
                else -> DASH_DOT
            }
    }
}

/**
 * Eenmalige camera-aanvraag om het zichtbare venster op een [BoundingBoxData] te laten aansluiten.
 * Verhoog [requestId] om een nieuwe zoom-to-bounds beweging af te dwingen.
 */
@Immutable
data class MapBoundingBoxRequest(
    val box: BoundingBoxData,
    val paddingPx: Int = 64,
    val maxZoom: Double = 17.5,
    val animate: Boolean = true,
    val requestId: Long = 0L
)

/**
 * Platformonafhankelijke camerastand voor [AthenaMapSurface].
 * Verhoog [requestId] wanneer de kaart programmatisch naar [center]/[zoom] moet bewegen,
 * zodat gebruikersbewegingen (slepen/zoomen) niet worden overschreven.
 */
@Immutable
data class MapCameraSpec(
    val center: GeoCoordinate,
    val zoom: Double = 15.0,
    val orientationDegrees: Float = 0f,
    val boundingBoxRequest: MapBoundingBoxRequest? = null,
    val requestId: Long = 0L,
    val animate: Boolean = false
)

/**
 * Visueel type van een kaartmarker in [AthenaMapScene].
 */
enum class MapMarkerKind {
    /** Standaard puntmarker met optionele kleur en label. */
    STANDARD,

    /** Waarneming met code, aantal, kleur en eventuele simultaan-rand. */
    OBSERVATION,

    /** Bezochte standplaats (groene cirkel met wit vinkje `✓`, of roodlicht-variant). */
    VISITED_STATION,

    /** Vooraf verkend of op kaart gepland afspeelpunt (cyaan baken met doel-symbool). */
    PLANNED_STATION,

    /** Geplande of nog niet bezochte standplaats / kwadrantcentrum. */
    UNVISITED_STATION,

    /** Waarnemer met verrekijker-icoon en richtingpijl volgens kompasrichting. */
    OBSERVER_HEADING,

    /** Thuislocatie-marker met label. */
    HOME,

    /** Doelpunt tijdens navigatie. */
    NAVIGATION_TARGET
}

/**
 * Platformonafhankelijk markermodel.
 */
@Immutable
data class MapMarkerModel(
    val id: String,
    val position: GeoCoordinate,
    val kind: MapMarkerKind = MapMarkerKind.STANDARD,
    val title: String = "",
    val subtitle: String = "",
    val badgeCode: String = "",
    val badgeBorderColorArgb: Long? = null,
    val count: Int = 1,
    val colorArgb: Long? = null,
    val isSimultaneous: Boolean = false,
    val headingDegrees: Float? = null,
    val isSelected: Boolean = false,
    val clickable: Boolean = true
)

/**
 * Visueel type van een polylijn op de kaart.
 */
enum class MapPolylineKind {
    /** Navigatieroute of fietsroute met contrasterende omlijning. */
    ROUTE,

    /** Peilingspijl van standplaats naar ingetekend exemplaar. */
    BEARING_ARROW,

    /** Groene gestippelde dubbelpijl (`◄- - - -►`) tussen simultane exemplaren. */
    SIMULTANEOUS_LINK,

    /** Gestippelde verschuivingslijn van oude (ghost) naar nieuwe positie met meter-badge. */
    GHOST_SHIFT,

    /** Subtiel live verkenningsspoor (breadcrumb trail) tijdens een plaatsbezoek. */
    SCOUT_TRAIL
}

/**
 * Platformonafhankelijk polylijnmodel (routes, peilingspijlen, simultaanpijlen en verschuivingen).
 */
@Immutable
data class MapPolylineModel(
    val id: String,
    val points: List<GeoCoordinate>,
    val kind: MapPolylineKind,
    val colorArgb: Long? = null,
    val strokeWidthDp: Float = 3f,
    val dashed: Boolean = false,
    val showDirectionArrows: Boolean = false,
    val casingColorArgb: Long? = null,
    val label: String = ""
)

/**
 * Visueel type van een polygoon op de kaart.
 */
enum class MapPolygonKind {
    /** Toegewezen 1 × 1 km UTM-hok (oranje omlijning). */
    ASSIGNED_UTM_BLOCK,

    /** Geteld 1 × 1 km UTM-hok (statusvulling + rand). */
    COUNTED_UTM_BLOCK,

    /** Afgewerkt 500 × 500 m kwadrant per telronde (met `R1 ✓` / `R2 ✓` / `R3 ✓` badge). */
    COMPLETED_QUADRANT,

    /** Vrije polygoon met expliciete vul- en randkleur. */
    CUSTOM
}

/**
 * Platformonafhankelijk polygoonmodel.
 */
@Immutable
data class MapPolygonModel(
    val id: String,
    val corners: List<GeoCoordinate>,
    val kind: MapPolygonKind,
    val label: String = "",
    val roundNumber: Int = 1,
    val fillColorArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthDp: Float = 1.6f,
    val centerLabel: Boolean = false
)

/**
 * Platformonafhankelijk cirkelmodel (o.a. protocol-afstandsringen op 100 m, 250 m en 500 m).
 */
@Immutable
data class MapCircleModel(
    val id: String,
    val center: GeoCoordinate,
    val radiusMeters: Double,
    val label: String = "",
    val dashed: Boolean = true,
    val fillColorArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val showCenterDot: Boolean = false
)

/**
 * Onveranderlijke snapshot van alle zichtbare kaartlagen, overlays en het UTM-grid.
 */
@Immutable
data class AthenaMapScene(
    val layer: AthenaMapLayer = AthenaMapLayer.TOPO,
    val utmGrid: UtmGridRenderData? = null,
    val showSubGrid500m: Boolean = true,
    val showQuadrantLabels: Boolean = true,
    val subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    val markers: List<MapMarkerModel> = emptyList(),
    val polylines: List<MapPolylineModel> = emptyList(),
    val polygons: List<MapPolygonModel> = emptyList(),
    val circles: List<MapCircleModel> = emptyList(),
    val allowRotation: Boolean = true,
    val minZoom: Double = 6.0,
    val maxZoom: Double = 19.0
)

/**
 * Lichte, platformonafhankelijke projectie- en camera-bridge voor interactieve Compose-overlays
 * bovenop [AthenaMapSurface] (zoals een 120 fps fysiek versleepbare pin met akoestische
 * dekkingsringen en auto-edge-panning).
 */
@Stable
interface AthenaMapProjectionBridge {
    val isReady: Boolean
    val viewportWidthDp: Dp
    val viewportHeightDp: Dp
    val zoom: Double

    fun screenOffsetFromCoordinate(coordinate: GeoCoordinate): DpOffset?
    fun coordinateFromScreenOffset(offset: DpOffset): GeoCoordinate?
    fun metersPerDpAtLatitude(latitude: Double): Double?
    fun panCameraByScreenDelta(deltaX: Dp, deltaY: Dp)
}
