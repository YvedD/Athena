package be.npmiddenkust.athena.feature.coordinator

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolygonKind
import be.npmiddenkust.athena.map.MapPolygonModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Bouwt de volledige [AthenaMapScene] (UTM-hokken, kwadranten, peilingspijlen, groene dashed
 * simultaanpijlen, groene `✓`-standplaatsen en gekleurde waarnemingsmarkers) en verzorgt
 * exacte 36dp hit-testing voor overlappende markers én ray-casting UTM-hokselectie.
 */
internal object CoordinatorOverviewSceneBuilder {

    fun buildMapScene(
        state: RenderedOverviewState,
        layerStyle: CoordinatorMapLayerStyle,
        showStations: Boolean,
        showArrows: Boolean,
        popupSelection: PopupSelection?,
    ): AthenaMapScene {
        val selectedObsId = (popupSelection as? PopupSelection.Observations)?.current?.uniqueId
        val selectedUtmCode = (popupSelection as? PopupSelection.UtmBlock)?.block?.utmCode

        val polygons = buildList {
            state.blocks.forEach { block ->
                val isSelected = selectedUtmCode != null && selectedUtmCode == block.utmCode
                if (block.completedQuadrants.isNotEmpty()) {
                    block.completedQuadrants.forEach { quad ->
                        val qFill = when (quad.roundNumber) {
                            2 -> CoordinatorOverviewPalette.QUAD_R2_FILL
                            3 -> CoordinatorOverviewPalette.QUAD_R3_FILL
                            else -> CoordinatorOverviewPalette.QUAD_R1_FILL
                        }
                        val qStroke = when (quad.roundNumber) {
                            2 -> CoordinatorOverviewPalette.QUAD_R2_STROKE
                            3 -> CoordinatorOverviewPalette.QUAD_R3_STROKE
                            else -> CoordinatorOverviewPalette.QUAD_R1_STROKE
                        }
                        add(
                            MapPolygonModel(
                                id = "quad_${block.utmCode}_q${quad.quadrant}",
                                corners = quad.corners,
                                kind = MapPolygonKind.CUSTOM,
                                fillColorArgb = qFill,
                                strokeColorArgb = qStroke,
                                strokeWidthDp = 1.4f,
                            ),
                        )
                    }
                }
                add(
                    MapPolygonModel(
                        id = "utm_${block.utmCode}",
                        corners = block.corners,
                        kind = MapPolygonKind.COUNTED_UTM_BLOCK,
                        label = block.utmCode,
                        centerLabel = true,
                        fillColorArgb = when {
                            block.completedQuadrants.isNotEmpty() -> 0x00000000L
                            block.hasObservations -> CoordinatorOverviewPalette.UTM_OBS_FILL
                            else -> CoordinatorOverviewPalette.UTM_NULL_FILL
                        },
                        strokeColorArgb = when {
                            isSelected -> CoordinatorOverviewPalette.UTM_SELECTED_STROKE
                            block.hasObservations -> CoordinatorOverviewPalette.UTM_OBS_STROKE
                            else -> CoordinatorOverviewPalette.UTM_NULL_STROKE
                        },
                        strokeWidthDp = when {
                            isSelected -> 3.2f
                            block.hasObservations -> 2.2f
                            else -> 2.0f
                        },
                    ),
                )
            }
        }

        val polylines = if (showArrows) {
            buildList(state.bearingArrows.size + state.simultaneousArrows.size) {
                state.bearingArrows.forEachIndexed { idx, arrow ->
                    add(
                        MapPolylineModel(
                            id = "bearing_$idx",
                            points = listOf(arrow.from, arrow.to),
                            kind = MapPolylineKind.BEARING_ARROW,
                            colorArgb = CoordinatorOverviewPalette.BEARING_ARROW_COLOR,
                        ),
                    )
                }
                state.simultaneousArrows.forEachIndexed { idx, arrow ->
                    add(
                        MapPolylineModel(
                            id = "sim_$idx",
                            points = listOf(arrow.from, arrow.to),
                            kind = MapPolylineKind.SIMULTANEOUS_LINK,
                            colorArgb = CoordinatorOverviewPalette.SIMULTANEOUS_LINK_COLOR,
                        ),
                    )
                }
            }
        } else {
            emptyList()
        }

        val markers = buildList(state.stations.size + state.markers.size) {
            if (showStations) {
                state.stations.forEachIndexed { idx, pos ->
                    add(
                        MapMarkerModel(
                            id = "station_$idx",
                            position = pos,
                            kind = MapMarkerKind.VISITED_STATION,
                            colorArgb = CoordinatorOverviewPalette.STATION_VISITED_FILL,
                            clickable = false,
                        ),
                    )
                }
            }
            var selectedMarker: MapMarkerModel? = null
            state.markers.forEach { item ->
                val obs = item.observation
                val isSelected = selectedObsId != null && obs.uniqueId == selectedObsId
                val model = MapMarkerModel(
                    id = obs.uniqueId,
                    position = item.position,
                    kind = MapMarkerKind.OBSERVATION,
                    badgeCode = obs.observationCode,
                    badgeBorderColorArgb = if (obs.simultaneous) {
                        CoordinatorOverviewPalette.SIMULTANEOUS_LINK_COLOR
                    } else {
                        CoordinatorOverviewPalette.SELECTION_CYAN
                    },
                    count = obs.individualCount,
                    colorArgb = obs.colorArgb,
                    isSimultaneous = obs.simultaneous,
                    isSelected = isSelected,
                    clickable = false,
                )
                if (isSelected) selectedMarker = model else add(model)
            }
            selectedMarker?.let { add(it) }
        }

        return AthenaMapScene(
            layer = layerStyle.toAthenaMapLayer(),
            utmGrid = null,
            markers = markers,
            polylines = polylines,
            polygons = polygons,
            allowRotation = false,
            minZoom = 6.0,
            maxZoom = 19.0,
        )
    }

    fun hitTestMarkersWithinRadiusDp(
        tap: GeoCoordinate,
        markers: List<RenderedMarker>,
        visibleBounds: BoundingBoxData?,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        zoom: Double,
        hitRadiusDp: Double = CoordinatorOverviewPalette.HIT_RADIUS_DP,
    ): List<OverviewObservation> {
        if (markers.isEmpty() || !tap.isValid) return emptyList()
        val maxDistSq = hitRadiusDp * hitRadiusDp

        val bounds = visibleBounds?.takeIf {
            it.isValid &&
                viewportWidthDp > 32f &&
                viewportHeightDp > 32f &&
                (it.lonEast - it.lonWest) > 1e-7 &&
                (it.latNorth - it.latSouth) > 1e-7
        }
        val dpPerLon = if (bounds != null) {
            viewportWidthDp.toDouble() / (bounds.lonEast - bounds.lonWest)
        } else 0.0
        val mercSpan = if (bounds != null) mercatorY(bounds.latNorth) - mercatorY(bounds.latSouth) else 0.0
        val dpPerMercY = if (bounds != null && mercSpan > 1e-9) {
            viewportHeightDp.toDouble() / mercSpan
        } else 0.0
        val tapMercY = mercatorY(tap.latitude)
        val metersPerDpFallback = (156_543.033928 * cos(tap.latitude * PI / 180.0)) /
            2.0.pow(zoom.coerceIn(2.0, 20.0))

        val hits = ArrayList<Pair<Double, OverviewObservation>>()
        for (item in markers) {
            val distSq = if (bounds != null && dpPerMercY > 0.0) {
                val dx = (item.position.longitude - tap.longitude) * dpPerLon
                val dy = (mercatorY(item.position.latitude) - tapMercY) * dpPerMercY
                dx * dx + dy * dy
            } else {
                val meters = ObservationGeometryHelper.distanceMeters(
                    tap.latitude, tap.longitude, item.position.latitude, item.position.longitude,
                )
                val dp = if (metersPerDpFallback > 1e-6) meters / metersPerDpFallback else Double.MAX_VALUE
                dp * dp
            }
            if (distSq <= maxDistSq) hits += distSq to item.observation
        }
        if (hits.isEmpty()) return emptyList()
        hits.sortWith(
            compareBy<Pair<Double, OverviewObservation>>(
                { it.first },
                { -it.second.observedAtMillis },
                { it.second.observationCode },
            ),
        )
        return hits.map { it.second }
    }

    fun findUtmBlockAt(tap: GeoCoordinate, blocks: List<RenderedUtmBlock>): RenderedUtmBlock? {
        if (!tap.isValid) return null
        return blocks.firstOrNull { isPointInPolygon(tap.latitude, tap.longitude, it.corners) }
    }

    private fun isPointInPolygon(lat: Double, lon: Double, corners: List<GeoCoordinate>): Boolean {
        if (corners.size < 3) return false
        var inside = false
        var j = corners.lastIndex
        for (i in corners.indices) {
            val xi = corners[i].longitude
            val yi = corners[i].latitude
            val xj = corners[j].longitude
            val yj = corners[j].latitude
            val denom = (yj - yi).takeIf { it != 0.0 } ?: 1e-12
            if (((yi > lat) != (yj > lat)) && (lon < (xj - xi) * (lat - yi) / denom + xi)) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    private fun mercatorY(latDeg: Double): Double {
        val clamped = latDeg.coerceIn(-85.05112878, 85.05112878)
        val rad = clamped * PI / 180.0
        return ln(tan(PI / 4.0 + rad / 2.0))
    }
}
