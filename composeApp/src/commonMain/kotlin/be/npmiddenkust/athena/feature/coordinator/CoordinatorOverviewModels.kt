package be.npmiddenkust.athena.feature.coordinator

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.BoundingBoxData

/**
 * Constanten en hoog-contrast kleurenpalet voor de Coördinator-Totaalkaart.
 * Vermijdt `#43A047` (standplaats-groen) en `#38BDF8` (selectie-cyaan) zodat elke laag
 * op de kaart direct onderscheidbaar blijft.
 */
object CoordinatorOverviewPalette {
    const val OWN_OBSERVER_KEY = "__LOCAL_OWN_SURVEYS__"
    const val HIT_RADIUS_DP = 36.0
    const val DEFAULT_CENTER_LAT = 51.238
    const val DEFAULT_CENTER_LON = 2.976
    const val DEFAULT_ZOOM = 11.0
    const val SINGLE_POINT_ZOOM = 15.5

    val OBSERVER_COLORS: List<Long> = listOf(
        0xFFF59E0BL, // Amber/goud (standaard voor eigen tellingen)
        0xFFF43F5EL, // Koraalrood
        0xFFA855F7L, // Violet
        0xFFFB923CL, // Oranje
        0xFFEC4899L, // Magenta
        0xFF14B8A6L, // Zeegroen/teal
        0xFF6366F1L, // Indigo
        0xFFEAB308L, // Okergeel
        0xFF0EA5E9L, // Hemelblauw
        0xFFE11D48L, // Karmozijn
    )

    // UTM-hok en kwadrant-tinten (1-op-1 met legacy CountedUtmBlocksOverlay)
    const val UTM_OBS_FILL = 0x4722C55EL
    const val UTM_OBS_STROKE = 0xDD80D97AL
    const val UTM_NULL_FILL = 0x3D38BDF8L
    const val UTM_NULL_STROKE = 0xCC38BDF8L
    const val UTM_SELECTED_STROKE = 0xFFFFFFFFL

    const val QUAD_R1_FILL = 0x3322C55EL
    const val QUAD_R1_STROKE = 0xB380D97AL
    const val QUAD_R2_FILL = 0x3338BDF8L
    const val QUAD_R2_STROKE = 0xB338BDF8L
    const val QUAD_R3_FILL = 0x33FFA94DL
    const val QUAD_R3_STROKE = 0xB3FFA94DL

    const val STATION_VISITED_FILL = 0xFF43A047L
    const val BEARING_ARROW_COLOR = 0xFFFFC107L
    const val SIMULTANEOUS_LINK_COLOR = 0xFF22C55EL
    const val SELECTION_CYAN = 0xFF38BDF8L
}

enum class CoordinatorMapLayerStyle(val label: String) {
    TOPO("Topografisch"),
    DARK("Donker"),
    SATELLITE("Satelliet");

    fun toAthenaMapLayer(): AthenaMapLayer = when (this) {
        TOPO -> AthenaMapLayer.TOPO
        DARK -> AthenaMapLayer.DARK
        SATELLITE -> AthenaMapLayer.SATELLITE
    }
}

@Immutable
data class YearOption(
    val year: Int?,
    val label: String,
)

@Immutable
data class ObserverOption(
    val observerKey: String?,
    val label: String,
)

@Immutable
data class OverviewObserverInfo(
    val observerKey: String,
    val displayName: String,
    val email: String,
    val isLocalOwn: Boolean,
    val colorArgb: Long,
    val countedUtmCodes: List<String>,
)

@Immutable
data class OverviewObservation(
    val uniqueId: String,
    val observerKey: String,
    val observerName: String,
    val observerEmail: String,
    val isLocalOwn: Boolean,
    val colorArgb: Long,
    val surveyYear: Int,
    val surveyDate: String,
    val roundNumber: Int,
    val observationCode: String,
    val observationTime: String,
    val observedAtMillis: Long,
    val species: String,
    val individualCount: Int,
    val behaviorType: String,
    val observationType: String,
    val simultaneous: Boolean,
    val simultaneousGroupId: String,
    val triggerPhase: String,
    val responseLatencySeconds: Int,
    val hasCoordinates: Boolean,
    val latitude: Double,
    val longitude: Double,
    val hasObserverCoordinates: Boolean,
    val observerLatitude: Double,
    val observerLongitude: Double,
    val utmCode: String,
    val utmQuadrant: String,
    val stationUtmCode: String,
    val headingDegrees: Double,
    val distanceMeters: Double,
    val hasDistance: Boolean,
    val directionAndDistance: String,
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val windBeaufort: Int,
    val windSpeedMs: Double,
    val moonPhase: String,
    val notes: String,
)

@Immutable
data class OverviewStationVisit(
    val uniqueId: String,
    val observerKey: String,
    val observerName: String,
    val isLocalOwn: Boolean,
    val surveyYear: Int,
    val roundNumber: Int,
    val utmCode: String,
    val quadrant: String,
    val surveyDate: String,
    val latitude: Double,
    val longitude: Double,
    val outcome: String,
)

@Immutable
data class OverviewSimultaneousLink(
    val observerKey: String,
    val simultaneousGroupId: String,
    val fromObsUniqueId: String,
    val toObsUniqueId: String,
    val fromLat: Double,
    val fromLon: Double,
    val toLat: Double,
    val toLon: Double,
    val distanceMeters: Double,
)

@Immutable
data class OverviewDataset(
    val observers: Map<String, OverviewObserverInfo>,
    val observations: List<OverviewObservation>,
    val stationVisits: List<OverviewStationVisit>,
    val simultaneousLinks: List<OverviewSimultaneousLink>,
    val availableYears: List<Int>,
    val hasLocalOwnData: Boolean,
)

@Immutable
data class RenderedQuadrantOverlay(
    val quadrant: Int,
    val roundNumber: Int,
    val corners: List<GeoCoordinate>,
)

@Immutable
data class RenderedUtmBlock(
    val utmCode: String,
    val corners: List<GeoCoordinate>,
    val center: GeoCoordinate,
    val hasObservations: Boolean,
    val observationCount: Int,
    val totalIndividuals: Int,
    val stationVisitCount: Int,
    val nullVisitCount: Int,
    val rounds: List<Int>,
    val years: List<Int>,
    val observerNames: List<String>,
    val speciesList: List<String>,
    val completedQuadrants: List<RenderedQuadrantOverlay> = emptyList(),
)

@Immutable
data class BearingArrow(
    val from: GeoCoordinate,
    val to: GeoCoordinate,
)

@Immutable
data class SimultaneousArrow(
    val from: GeoCoordinate,
    val to: GeoCoordinate,
    val distanceMeters: Double,
)

@Immutable
data class SimultaneousPartnerInfo(
    val partnerCode: String,
    val partnerSpecies: String,
    val distanceMeters: Double,
)

@Immutable
data class RenderedMarker(
    val observation: OverviewObservation,
    val position: GeoCoordinate,
)

@Immutable
data class RenderedOverviewState(
    val blocks: List<RenderedUtmBlock> = emptyList(),
    val stations: List<GeoCoordinate> = emptyList(),
    val bearingArrows: List<BearingArrow> = emptyList(),
    val simultaneousArrows: List<SimultaneousArrow> = emptyList(),
    val markers: List<RenderedMarker> = emptyList(),
    val simultaneousPartnersByObsId: Map<String, List<SimultaneousPartnerInfo>> = emptyMap(),
    val boundingBox: BoundingBoxData? = null,
    val countedBlockCount: Int = 0,
    val filteredObservationCount: Int = 0,
    val totalIndividuals: Int = 0,
    val activeObserverCount: Int = 0,
) {
    val isCompletelyEmpty: Boolean
        get() = blocks.isEmpty() && stations.isEmpty() && markers.isEmpty()
}

@Immutable
sealed class PopupSelection {
    data class Observations(
        val candidates: List<OverviewObservation>,
        val index: Int,
    ) : PopupSelection() {
        val current: OverviewObservation
            get() = candidates[index.coerceIn(0, candidates.lastIndex)]
    }

    data class UtmBlock(
        val block: RenderedUtmBlock,
    ) : PopupSelection()
}
