package be.npmiddenkust.athena.map

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Polygon
import org.maplibre.spatialk.geojson.Position
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Volledige verzameling GeoJSON-brondata afgeleid uit één [AthenaMapScene].
 * Alle geometries zijn pure-KMP `spatialk` objecten zonder Android- of iOS-afhankelijkheden.
 */
@Immutable
internal data class AthenaMapGeoJsonData(
    val utmCenterFill: FeatureCollection<Geometry, JsonObject?>,
    val utmCellsOther: FeatureCollection<Geometry, JsonObject?>,
    val utmCellsCenter: FeatureCollection<Geometry, JsonObject?>,
    val utmSubGridOther: FeatureCollection<Geometry, JsonObject?>,
    val utmSubGridCenter: FeatureCollection<Geometry, JsonObject?>,
    val utmAssignedBlocks: FeatureCollection<Geometry, JsonObject?>,
    val utmCellLabels: FeatureCollection<Geometry, JsonObject?>,
    val utmQuadrantLabels: FeatureCollection<Geometry, JsonObject?>,
    val polygonsFill: FeatureCollection<Geometry, JsonObject?>,
    val polygonsStroke: FeatureCollection<Geometry, JsonObject?>,
    val polygonLabels: FeatureCollection<Geometry, JsonObject?>,
    val circlesFill: FeatureCollection<Geometry, JsonObject?>,
    val circlesStrokeSolid: FeatureCollection<Geometry, JsonObject?>,
    val circlesStrokeDashed: FeatureCollection<Geometry, JsonObject?>,
    val circleCenters: FeatureCollection<Geometry, JsonObject?>,
    val circleLabels: FeatureCollection<Geometry, JsonObject?>,
    val routesSolid: FeatureCollection<Geometry, JsonObject?>,
    val routesDashed: FeatureCollection<Geometry, JsonObject?>,
    val routeDirectionArrows: FeatureCollection<Geometry, JsonObject?>,
    val bearingLines: FeatureCollection<Geometry, JsonObject?>,
    val bearingArrowHeads: FeatureCollection<Geometry, JsonObject?>,
    val simultaneousLines: FeatureCollection<Geometry, JsonObject?>,
    val simultaneousArrowHeads: FeatureCollection<Geometry, JsonObject?>,
    val ghostShiftLines: FeatureCollection<Geometry, JsonObject?>,
    val ghostShiftOrigins: FeatureCollection<Geometry, JsonObject?>,
    val ghostShiftLabels: FeatureCollection<Geometry, JsonObject?>,
    val scoutTrailLines: FeatureCollection<Geometry, JsonObject?>,
    val markerGlows: FeatureCollection<Geometry, JsonObject?>,
    val markerObservationHalos: FeatureCollection<Geometry, JsonObject?>,
    val markerCircles: FeatureCollection<Geometry, JsonObject?>,
    val markerVisitedChecks: FeatureCollection<Geometry, JsonObject?>,
    val markerPlannedBeacons: FeatureCollection<Geometry, JsonObject?>,
    val markerHomePins: FeatureCollection<Geometry, JsonObject?>,
    val markerCounts: FeatureCollection<Geometry, JsonObject?>,
    val markerBadges: FeatureCollection<Geometry, JsonObject?>,
    val markerHomeLabels: FeatureCollection<Geometry, JsonObject?>,
    val markerStationLabels: FeatureCollection<Geometry, JsonObject?>,
    val observerBinoculars: FeatureCollection<Geometry, JsonObject?>,
    val observerViewportArrows: FeatureCollection<Geometry, JsonObject?>,
    val observerMapArrows: FeatureCollection<Geometry, JsonObject?>,
    val clickableMarkers: FeatureCollection<Geometry, JsonObject?>,
)

/**
 * Converteert een [AthenaMapScene] deterministisch naar MapLibre GeoJSON-collecties
 * met 1-op-1 behoud van alle Athena-kleuren, badges, pijlen en roodlicht-nachtzichtstyling.
 */
internal object AthenaMapLibreGeoJsonBuilder {
    private const val EARTH_RADIUS_M = 6_371_008.8
    private const val CIRCLE_SEGMENTS = 64
    private const val MAX_ROUTE_ARROWS = 60

    fun build(scene: AthenaMapScene): AthenaMapGeoJsonData {
        val isRed = scene.layer.isRedLight
        val utm = scene.utmGrid

        // 1. UTM-grid (hergebruikt pure-KMP UtmGridRenderData uit :core:domain)
        val utmCenterFillFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmOtherLineFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmCenterLineFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmSubOtherFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmSubCenterFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmAssignedFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmCellLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val utmQuadLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()

        if (utm != null) {
            for (cell in utm.cells) {
                val ring = listOf(
                    cell.southWest.toPosition(),
                    cell.southEast.toPosition(),
                    cell.northEast.toPosition(),
                    cell.northWest.toPosition(),
                    cell.southWest.toPosition(),
                )
                if (cell.isCenterCell) {
                    utmCenterFillFeatures += Feature(Polygon(listOf(ring)), null)
                    utmCenterLineFeatures += Feature(LineString(ring), null)
                } else {
                    utmOtherLineFeatures += Feature(LineString(ring), null)
                }
            }

            if (scene.showSubGrid500m) {
                for (seg in utm.subGridSegments) {
                    val line = LineString(listOf(seg.start.toPosition(), seg.end.toPosition()))
                    if (seg.isCenterCell) {
                        utmSubCenterFeatures += Feature(line, null)
                    } else {
                        utmSubOtherFeatures += Feature(line, null)
                    }
                }
            }

            for (quad in utm.assignedBlockQuads) {
                val ring = listOf(
                    quad.southWest.toPosition(),
                    quad.southEast.toPosition(),
                    quad.northEast.toPosition(),
                    quad.northWest.toPosition(),
                    quad.southWest.toPosition(),
                )
                utmAssignedFeatures += Feature(LineString(ring), null)
            }

            for (label in utm.cellLabels) {
                utmCellLabelFeatures += Feature(
                    Point(label.position.toPosition()),
                    buildJsonObject {
                        put("code", label.code)
                        put("isCenter", label.isCenterCell)
                    },
                )
            }

            if (scene.showQuadrantLabels) {
                for (q in utm.quadrantLabels) {
                    utmQuadLabelFeatures += Feature(
                        Point(q.position.toPosition()),
                        buildJsonObject {
                            put("number", q.number)
                            put("isCenter", q.isCenterCell)
                        },
                    )
                }
            }
        }

        // 2. Polygonen (ASSIGNED_UTM_BLOCK, COUNTED_UTM_BLOCK, COMPLETED_QUADRANT, CUSTOM)
        val polyFillFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val polyStrokeFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val polyLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()

        for (poly in scene.polygons) {
            if (poly.corners.size < 3) continue
            val closedRing: List<Position> = buildList(poly.corners.size + 1) {
                poly.corners.forEach { add(it.toPosition()) }
                if (first() != last()) add(first())
            }
            val (defaultFill, defaultStroke) = defaultPolygonColors(poly, isRed)
            val fillArgb = poly.fillColorArgb ?: defaultFill
            val strokeArgb = poly.strokeColorArgb ?: defaultStroke

            if (alphaOf(fillArgb) > 0) {
                polyFillFeatures += Feature(
                    Polygon(listOf(closedRing)),
                    buildJsonObject {
                        put("fillColor", argbToCssRgba(fillArgb))
                    },
                )
            }
            if (alphaOf(strokeArgb) > 0) {
                polyStrokeFeatures += Feature(
                    LineString(closedRing),
                    buildJsonObject {
                        put("strokeColor", argbToCssRgba(strokeArgb))
                        put("strokeWidth", poly.strokeWidthDp.toDouble())
                    },
                )
            }

            val badgeLabel = when {
                poly.label.isNotBlank() -> poly.label
                poly.kind == MapPolygonKind.COMPLETED_QUADRANT -> "R${poly.roundNumber} ✓"
                else -> ""
            }
            if (badgeLabel.isNotBlank()) {
                val centroidLat = poly.corners.sumOf { it.latitude } / poly.corners.size
                val centroidLon = poly.corners.sumOf { it.longitude } / poly.corners.size
                val labelPos = if (poly.centerLabel) {
                    Position(longitude = centroidLon, latitude = centroidLat)
                } else {
                    // Links-boven in het kwadrant/blok zoals bij de oude badge-weergave
                    val north = poly.corners.maxOf { it.latitude }
                    val south = poly.corners.minOf { it.latitude }
                    val west = poly.corners.minOf { it.longitude }
                    val east = poly.corners.maxOf { it.longitude }
                    Position(
                        longitude = west + (east - west) * 0.28,
                        latitude = north - (north - south) * 0.20,
                    )
                }
                val textColor = if (poly.centerLabel) {
                    if (isRed) 0xFFF5C6B8L else 0xFFFFFFFFL
                } else {
                    strokeArgb
                }
                polyLabelFeatures += Feature(
                    Point(labelPos),
                    buildJsonObject {
                        put("label", badgeLabel)
                        put("textColor", argbToCssRgba(textColor))
                        put("isCenter", poly.centerLabel)
                    },
                )
            }
        }

        // 3. Cirkels (protocol-afstandsringen op 100 m, 250 m, 500 m)
        val circleFillFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val circleSolidFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val circleDashedFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val circleCenterFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val circleLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()

        val defaultRingStroke = if (isRed) 0xB3D95A2BL else 0xCC38BDF8L
        val defaultRingFill = if (isRed) 0x16B84A24L else 0x1238BDF8L

        for (circle in scene.circles) {
            if (!circle.center.isValid || circle.radiusMeters <= 0.0) continue
            val ring = buildCircleRing(circle.center, circle.radiusMeters)
            val fillArgb = circle.fillColorArgb ?: defaultRingFill
            val strokeArgb = circle.strokeColorArgb ?: defaultRingStroke

            if (alphaOf(fillArgb) > 0) {
                circleFillFeatures += Feature(
                    Polygon(listOf(ring)),
                    buildJsonObject { put("fillColor", argbToCssRgba(fillArgb)) },
                )
            }
            val lineFeature = Feature<Geometry, JsonObject?>(
                LineString(ring),
                buildJsonObject { put("strokeColor", argbToCssRgba(strokeArgb)) },
            )
            if (circle.dashed) {
                circleDashedFeatures += lineFeature
            } else {
                circleSolidFeatures += lineFeature
            }

            if (circle.showCenterDot) {
                circleCenterFeatures += Feature(Point(circle.center.toPosition()), null)
            }

            if (circle.label.isNotBlank()) {
                val northPoint = destinationCoordinate(circle.center, circle.radiusMeters, 0.0)
                circleLabelFeatures += Feature(
                    Point(northPoint.toPosition()),
                    buildJsonObject { put("label", circle.label) },
                )
            }
        }

        // 4. Polylijnen (ROUTE, BEARING_ARROW, SIMULTANEOUS_LINK, GHOST_SHIFT)
        val routeSolidFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val routeDashedFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val routeArrowFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val bearingLineFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val bearingHeadFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val simLineFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val simHeadFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val ghostLineFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val ghostOriginFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val ghostLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val scoutTrailFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()

        for (line in scene.polylines) {
            val validPoints = line.points.filter { it.isValid }
            if (validPoints.size < 2) continue

            when (line.kind) {
                MapPolylineKind.ROUTE -> {
                    val colorArgb = line.colorArgb ?: if (isRed) 0xE6D94B2BL else 0xFF9103A9L
                    val casingArgb = line.casingColorArgb ?: if (isRed) 0xCC0A0000L else 0xCC0D1110L
                    val width = line.strokeWidthDp.coerceAtLeast(1f)
                    val feature = Feature<Geometry, JsonObject?>(
                        LineString(validPoints.map { it.toPosition() }),
                        buildJsonObject {
                            put("color", argbToCssRgba(colorArgb))
                            put("casingColor", argbToCssRgba(casingArgb))
                            put("width", width.toDouble())
                            put("casingWidth", (width + 2.4f).toDouble())
                        },
                    )
                    if (line.dashed) routeDashedFeatures += feature else routeSolidFeatures += feature

                    if (line.showDirectionArrows) {
                        appendRouteDirectionArrows(validPoints, routeArrowFeatures)
                    }
                }

                MapPolylineKind.BEARING_ARROW -> {
                    val start = validPoints.first()
                    val end = validPoints.last()
                    val (distMeters, bearing) = GeoMath.distanceAndBearing(
                        start.latitude, start.longitude, end.latitude, end.longitude
                    )
                    if (distMeters < 0.5) continue
                    val colorArgb = line.colorArgb ?: if (isRed) 0xE6C85A17L else 0xFFFFC107L
                    val casingArgb = line.casingColorArgb ?: if (isRed) 0xB30A0000L else 0xB30D1110L

                    // Licht terugtrekken vóór de eindmarker wanneer de peiling lang genoeg is
                    val retractMeters = (distMeters * 0.12).coerceIn(0.0, 12.0)
                    val tipCoord = if (distMeters > retractMeters * 2.2) {
                        destinationCoordinate(start, distMeters - retractMeters, bearing)
                    } else {
                        end
                    }
                    bearingLineFeatures += Feature(
                        LineString(listOf(start.toPosition(), tipCoord.toPosition())),
                        buildJsonObject {
                            put("color", argbToCssRgba(colorArgb))
                            put("casingColor", argbToCssRgba(casingArgb))
                        },
                    )
                    bearingHeadFeatures += Feature(
                        Point(tipCoord.toPosition()),
                        buildJsonObject {
                            put("color", argbToCssRgba(colorArgb))
                            put("rotation", bearing)
                        },
                    )
                }

                MapPolylineKind.SIMULTANEOUS_LINK -> {
                    val start = validPoints.first()
                    val end = validPoints.last()
                    val (distMeters, bearing) = GeoMath.distanceAndBearing(
                        start.latitude, start.longitude, end.latitude, end.longitude
                    )
                    if (distMeters < 0.5) continue
                    val simColorArgb = line.colorArgb ?: if (isRed) 0xD98C3B1EL else 0xFF22C55EL
                    val casingArgb = line.casingColorArgb ?: if (isRed) 0xCC0A0000L else 0xCC0D1110L

                    val retractMeters = (distMeters * 0.14).coerceIn(0.0, 14.0)
                    val hasRoomForHeads = distMeters > retractMeters * 2.5
                    val tipA = if (hasRoomForHeads) destinationCoordinate(start, retractMeters, bearing) else start
                    val tipB = if (hasRoomForHeads) destinationCoordinate(start, distMeters - retractMeters, bearing) else end

                    simLineFeatures += Feature(
                        LineString(listOf(tipA.toPosition(), tipB.toPosition())),
                        buildJsonObject {
                            put("color", argbToCssRgba(simColorArgb))
                            put("casingColor", argbToCssRgba(casingArgb))
                        },
                    )
                    if (hasRoomForHeads) {
                        val reverseBearing = (bearing + 180.0) % 360.0
                        simHeadFeatures += Feature(
                            Point(tipA.toPosition()),
                            buildJsonObject {
                                put("color", argbToCssRgba(simColorArgb))
                                put("rotation", reverseBearing)
                            },
                        )
                        simHeadFeatures += Feature(
                            Point(tipB.toPosition()),
                            buildJsonObject {
                                put("color", argbToCssRgba(simColorArgb))
                                put("rotation", bearing)
                            },
                        )
                    }
                }

                MapPolylineKind.GHOST_SHIFT -> {
                    val origin = validPoints.first()
                    val current = validPoints.last()
                    val lineColorArgb = if (isRed) 0xCCCF4F2CL else 0xCCF5F8FAL
                    ghostLineFeatures += Feature(
                        LineString(listOf(origin.toPosition(), current.toPosition())),
                        buildJsonObject {
                            put("color", argbToCssRgba(lineColorArgb))
                        },
                    )
                    ghostOriginFeatures += Feature(Point(origin.toPosition()), null)

                    if (line.label.isNotBlank()) {
                        val midPos = Position(
                            longitude = (origin.longitude + current.longitude) / 2.0,
                            latitude = (origin.latitude + current.latitude) / 2.0,
                        )
                        val accentArgb = line.colorArgb ?: if (isRed) 0xFFD94B2BL else 0xFF38BDF8L
                        ghostLabelFeatures += Feature(
                            Point(midPos),
                            buildJsonObject {
                                put("label", line.label)
                                put("accentColor", argbToCssRgba(accentArgb))
                            },
                        )
                    }
                }

                MapPolylineKind.SCOUT_TRAIL -> {
                    val trailColorArgb = line.colorArgb ?: if (isRed) 0xB3D95A2BL else 0xCC38BDF8L
                    val casingArgb = line.casingColorArgb ?: if (isRed) 0x660A0000L else 0x66080E14L
                    scoutTrailFeatures += Feature(
                        LineString(validPoints.map { it.toPosition() }),
                        buildJsonObject {
                            put("color", argbToCssRgba(trailColorArgb))
                            put("casingColor", argbToCssRgba(casingArgb))
                            put("width", line.strokeWidthDp.toDouble())
                        },
                    )
                }
            }
        }

        // 5. Markers (alle MapMarkerKind-varianten)
        val glowFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val obsHaloFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val circleMarkerFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val visitedCheckFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val plannedBeaconFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val homePinFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val countFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val badgeFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val homeLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val stationLabelFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val observerBinoFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val observerViewportArrowFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val observerMapArrowFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()
        val clickableMarkerFeatures = mutableListOf<Feature<Geometry, JsonObject?>>()

        val outlineColor = if (isRed) 0xFFF5C6B8L else 0xFFFFFFFFL

        for (marker in scene.markers) {
            if (!marker.position.isValid) continue
            val pos = marker.position.toPosition()
            val point = Point(pos)

            if (marker.clickable) {
                clickableMarkerFeatures += Feature(
                    point,
                    buildJsonObject { put("id", marker.id) },
                )
            }

            when (marker.kind) {
                MapMarkerKind.UNVISITED_STATION -> {
                    val fill = marker.colorArgb ?: if (isRed) 0xE6B81D18L else 0xFF0078D2L
                    val radius = if (marker.isSelected) 6.0 else 4.5
                    circleMarkerFeatures += markerCircleFeature(
                        point = point,
                        id = marker.id,
                        radius = radius,
                        fillArgb = fill,
                        outlineArgb = outlineColor,
                        strokeWidth = 1.5,
                    )
                }

                MapMarkerKind.VISITED_STATION -> {
                    if (marker.isSelected) {
                        val accent = marker.badgeBorderColorArgb
                            ?: if (isRed) 0xFFD94B2BL else 0xFF38BDF8L
                        glowFeatures += markerGlowFeature(point, radius = 19.0, accentArgb = accent, strokeWidth = 2.5)
                    }
                    val fill = marker.colorArgb ?: if (isRed) 0xFFD94B2BL else 0xFF43A047L
                    val radius = if (marker.isSelected) 10.5 else 8.0
                    circleMarkerFeatures += markerCircleFeature(
                        point = point,
                        id = marker.id,
                        radius = radius,
                        fillArgb = fill,
                        outlineArgb = outlineColor,
                        strokeWidth = 1.8,
                    )
                    visitedCheckFeatures += Feature(point, null)
                    if (marker.title.isNotBlank()) {
                        stationLabelFeatures += Feature(
                            point,
                            buildJsonObject { put("label", marker.title) },
                        )
                    }
                }

                MapMarkerKind.PLANNED_STATION -> {
                    val accent = marker.badgeBorderColorArgb
                        ?: if (isRed) 0xFFD95A2BL else 0xFF38BDF8L
                    val glowRadius = if (marker.isSelected) 20.0 else 14.5
                    glowFeatures += markerGlowFeature(
                        point = point,
                        radius = glowRadius,
                        accentArgb = accent,
                        strokeWidth = if (marker.isSelected) 2.5 else 1.4,
                    )
                    val fill = marker.colorArgb ?: if (isRed) 0xE64A0E0EL else 0xE60E3B54L
                    val radius = if (marker.isSelected) 11.0 else 9.0
                    circleMarkerFeatures += markerCircleFeature(
                        point = point,
                        id = marker.id,
                        radius = radius,
                        fillArgb = fill,
                        outlineArgb = accent,
                        strokeWidth = if (marker.isSelected) 2.6 else 2.2,
                    )
                    plannedBeaconFeatures += Feature(point, null)
                    if (marker.badgeCode.isNotBlank()) {
                        badgeFeatures += Feature(
                            point,
                            buildJsonObject {
                                put("label", marker.badgeCode)
                                put("borderColor", argbToCssRgba(accent))
                            },
                        )
                    }
                    if (marker.title.isNotBlank()) {
                        stationLabelFeatures += Feature(
                            point,
                            buildJsonObject { put("label", marker.title) },
                        )
                    }
                }

                MapMarkerKind.HOME -> {
                    if (marker.isSelected) {
                        val glowFill = if (isRed) 0x41D94B2BL else 0x4B80D97AL
                        glowFeatures += Feature(
                            point,
                            buildJsonObject {
                                put("radius", 24.5)
                                put("fillColor", argbToCssRgba(glowFill))
                                put("strokeColor", argbToCssRgba(0x00000000L))
                                put("strokeWidth", 0.0)
                            },
                        )
                        val pinFill = marker.colorArgb ?: if (isRed) 0xFFD94B2BL else 0xFF10823EL
                        val pinOutline = if (isRed) 0xCC5E1A12L else 0xFFFFFFFFL
                        circleMarkerFeatures += markerCircleFeature(
                            point = point,
                            id = marker.id,
                            radius = 15.0,
                            fillArgb = pinFill,
                            outlineArgb = pinOutline,
                            strokeWidth = 2.5,
                        )
                        homePinFeatures += Feature(point, null)
                    } else {
                        val fill = marker.colorArgb ?: if (isRed) 0xE6C85A17L else 0xFFFFA94DL
                        circleMarkerFeatures += markerCircleFeature(
                            point = point,
                            id = marker.id,
                            radius = 7.0,
                            fillArgb = fill,
                            outlineArgb = outlineColor,
                            strokeWidth = 2.0,
                        )
                        homeLabelFeatures += Feature(
                            point,
                            buildJsonObject { put("label", marker.title.ifBlank { "Thuis" }) },
                        )
                    }
                }

                MapMarkerKind.OBSERVATION -> {
                    val hasMultiCount = marker.count > 1
                    val radius = when {
                        hasMultiCount -> 10.5
                        marker.isSelected -> 10.0
                        else -> 8.0
                    }
                    if (marker.isSelected) {
                        val accent = marker.badgeBorderColorArgb
                            ?: if (isRed) 0xFFD94B2BL else 0xFF38BDF8L
                        val glowR = if (hasMultiCount) 19.0 else 18.0
                        glowFeatures += markerGlowFeature(point, radius = glowR, accentArgb = accent, strokeWidth = 2.6)
                    }
                    obsHaloFeatures += Feature(
                        point,
                        buildJsonObject { put("radius", radius + 2.2) },
                    )
                    val fill = marker.colorArgb ?: if (isRed) 0xFFD94B2BL else 0xFFE53935L
                    val effectiveOutline = when {
                        marker.isSimultaneous && !isRed -> 0xFF22C55EL
                        marker.isSimultaneous && isRed -> 0xFFD95A2BL
                        else -> outlineColor
                    }
                    circleMarkerFeatures += markerCircleFeature(
                        point = point,
                        id = marker.id,
                        radius = radius,
                        fillArgb = fill,
                        outlineArgb = effectiveOutline,
                        strokeWidth = if (marker.isSimultaneous) 2.6 else 2.2,
                    )
                    if (hasMultiCount) {
                        countFeatures += Feature(
                            point,
                            buildJsonObject { put("count", marker.count.toString()) },
                        )
                    }
                    if (marker.badgeCode.isNotBlank()) {
                        val borderColor = marker.badgeBorderColorArgb ?: when {
                            marker.isSimultaneous -> if (isRed) 0xD98C3B1EL else 0xFF22C55EL
                            isRed -> 0xFFD94B2BL
                            else -> 0xFF38BDF8L
                        }
                        badgeFeatures += Feature(
                            point,
                            buildJsonObject {
                                put("label", marker.badgeCode)
                                put("borderColor", argbToCssRgba(borderColor))
                            },
                        )
                    }
                }

                MapMarkerKind.OBSERVER_HEADING -> {
                    val arrowColor = marker.colorArgb ?: if (isRed) 0xFFD94B2BL else 0xFFFF0000L
                    observerBinoFeatures += Feature(point, null)
                    val heading = marker.headingDegrees
                    if (heading == null) {
                        observerViewportArrowFeatures += Feature(
                            point,
                            buildJsonObject { put("color", argbToCssRgba(arrowColor)) },
                        )
                    } else {
                        observerMapArrowFeatures += Feature(
                            point,
                            buildJsonObject {
                                put("color", argbToCssRgba(arrowColor))
                                put("heading", heading.toDouble())
                            },
                        )
                    }
                }

                MapMarkerKind.NAVIGATION_TARGET, MapMarkerKind.STANDARD -> {
                    val defaultFill = if (marker.kind == MapMarkerKind.NAVIGATION_TARGET) {
                        if (isRed) 0xE6B81D18L else 0xFF38BDF8L
                    } else {
                        if (isRed) 0xFFD94B2BL else 0xFF38BDF8L
                    }
                    circleMarkerFeatures += markerCircleFeature(
                        point = point,
                        id = marker.id,
                        radius = if (marker.isSelected) 9.0 else 7.0,
                        fillArgb = marker.colorArgb ?: defaultFill,
                        outlineArgb = outlineColor,
                        strokeWidth = 2.0,
                    )
                    if (marker.badgeCode.isNotBlank()) {
                        val borderColor = marker.badgeBorderColorArgb ?: when {
                            marker.isSimultaneous -> if (isRed) 0xD98C3B1EL else 0xFF22C55EL
                            isRed -> 0xFFD94B2BL
                            else -> 0xFF38BDF8L
                        }
                        badgeFeatures += Feature(
                            point,
                            buildJsonObject {
                                put("label", marker.badgeCode)
                                put("borderColor", argbToCssRgba(borderColor))
                            },
                        )
                    }
                }
            }
        }

        return AthenaMapGeoJsonData(
            utmCenterFill = FeatureCollection(utmCenterFillFeatures),
            utmCellsOther = FeatureCollection(utmOtherLineFeatures),
            utmCellsCenter = FeatureCollection(utmCenterLineFeatures),
            utmSubGridOther = FeatureCollection(utmSubOtherFeatures),
            utmSubGridCenter = FeatureCollection(utmSubCenterFeatures),
            utmAssignedBlocks = FeatureCollection(utmAssignedFeatures),
            utmCellLabels = FeatureCollection(utmCellLabelFeatures),
            utmQuadrantLabels = FeatureCollection(utmQuadLabelFeatures),
            polygonsFill = FeatureCollection(polyFillFeatures),
            polygonsStroke = FeatureCollection(polyStrokeFeatures),
            polygonLabels = FeatureCollection(polyLabelFeatures),
            circlesFill = FeatureCollection(circleFillFeatures),
            circlesStrokeSolid = FeatureCollection(circleSolidFeatures),
            circlesStrokeDashed = FeatureCollection(circleDashedFeatures),
            circleCenters = FeatureCollection(circleCenterFeatures),
            circleLabels = FeatureCollection(circleLabelFeatures),
            routesSolid = FeatureCollection(routeSolidFeatures),
            routesDashed = FeatureCollection(routeDashedFeatures),
            routeDirectionArrows = FeatureCollection(routeArrowFeatures),
            bearingLines = FeatureCollection(bearingLineFeatures),
            bearingArrowHeads = FeatureCollection(bearingHeadFeatures),
            simultaneousLines = FeatureCollection(simLineFeatures),
            simultaneousArrowHeads = FeatureCollection(simHeadFeatures),
            ghostShiftLines = FeatureCollection(ghostLineFeatures),
            ghostShiftOrigins = FeatureCollection(ghostOriginFeatures),
            ghostShiftLabels = FeatureCollection(ghostLabelFeatures),
            scoutTrailLines = FeatureCollection(scoutTrailFeatures),
            markerGlows = FeatureCollection(glowFeatures),
            markerObservationHalos = FeatureCollection(obsHaloFeatures),
            markerCircles = FeatureCollection(circleMarkerFeatures),
            markerVisitedChecks = FeatureCollection(visitedCheckFeatures),
            markerPlannedBeacons = FeatureCollection(plannedBeaconFeatures),
            markerHomePins = FeatureCollection(homePinFeatures),
            markerCounts = FeatureCollection(countFeatures),
            markerBadges = FeatureCollection(badgeFeatures),
            markerHomeLabels = FeatureCollection(homeLabelFeatures),
            markerStationLabels = FeatureCollection(stationLabelFeatures),
            observerBinoculars = FeatureCollection(observerBinoFeatures),
            observerViewportArrows = FeatureCollection(observerViewportArrowFeatures),
            observerMapArrows = FeatureCollection(observerMapArrowFeatures),
            clickableMarkers = FeatureCollection(clickableMarkerFeatures),
        )
    }

    private fun markerCircleFeature(
        point: Point,
        id: String,
        radius: Double,
        fillArgb: Long,
        outlineArgb: Long,
        strokeWidth: Double,
    ): Feature<Geometry, JsonObject?> = Feature(
        point,
        buildJsonObject {
            put("id", id)
            put("radius", radius)
            put("fillColor", argbToCssRgba(fillArgb))
            put("strokeColor", argbToCssRgba(outlineArgb))
            put("strokeWidth", strokeWidth)
        },
    )

    private fun markerGlowFeature(
        point: Point,
        radius: Double,
        accentArgb: Long,
        strokeWidth: Double,
    ): Feature<Geometry, JsonObject?> {
        val fillWithLowAlpha = (accentArgb and 0x00FFFFFFL) or 0x44000000L
        return Feature(
            point,
            buildJsonObject {
                put("radius", radius)
                put("fillColor", argbToCssRgba(fillWithLowAlpha))
                put("strokeColor", argbToCssRgba(accentArgb))
                put("strokeWidth", strokeWidth)
            },
        )
    }

    private fun defaultPolygonColors(poly: MapPolygonModel, isRed: Boolean): Pair<Long, Long> =
        when (poly.kind) {
            MapPolygonKind.ASSIGNED_UTM_BLOCK ->
                0x00000000L to if (isRed) 0xD9C85A17L else 0xFFFFA94DL

            MapPolygonKind.COUNTED_UTM_BLOCK ->
                if (isRed) 0x36B84A24L to 0xB3D95A2BL else 0x3322C55EL to 0xB380D97AL

            MapPolygonKind.COMPLETED_QUADRANT ->
                if (isRed) {
                    0x36B84A24L to 0xB3D95A2BL
                } else {
                    when (poly.roundNumber) {
                        2 -> 0x3338BDF8L to 0xB338BDF8L
                        3 -> 0x33FFA94DL to 0xB3FFA94DL
                        else -> 0x3322C55EL to 0xB380D97AL
                    }
                }

            MapPolygonKind.CUSTOM -> 0x2238BDF8L to 0xCC38BDF8L
        }

    private fun appendRouteDirectionArrows(
        points: List<GeoCoordinate>,
        out: MutableList<Feature<Geometry, JsonObject?>>,
    ) {
        var totalMeters = 0.0
        val segLengths = DoubleArray(points.lastIndex)
        for (i in 0 until points.lastIndex) {
            val d = GeoMath.distanceMeters(
                points[i].latitude, points[i].longitude,
                points[i + 1].latitude, points[i + 1].longitude,
            )
            segLengths[i] = d
            totalMeters += d
        }
        if (totalMeters < 80.0) return

        val spacingMeters = maxOf(140.0, totalMeters / MAX_ROUTE_ARROWS)
        var distanceToNext = spacingMeters * 0.6
        var emitted = 0

        for (i in 0 until points.lastIndex) {
            if (emitted >= MAX_ROUTE_ARROWS) break
            val segLen = segLengths[i]
            if (segLen <= 1.0) continue
            val a = points[i]
            val b = points[i + 1]
            val bearing = GeoMath.bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
            var distOnSeg = 0.0
            while (distOnSeg + distanceToNext <= segLen && emitted < MAX_ROUTE_ARROWS) {
                distOnSeg += distanceToNext
                val fraction = (distOnSeg / segLen).coerceIn(0.0, 1.0)
                val lat = a.latitude + (b.latitude - a.latitude) * fraction
                val lon = a.longitude + (b.longitude - a.longitude) * fraction
                out += Feature(
                    Point(Position(longitude = lon, latitude = lat)),
                    buildJsonObject { put("rotation", bearing) },
                )
                emitted++
                distanceToNext = spacingMeters
            }
            distanceToNext -= (segLen - distOnSeg)
        }
    }

    private fun buildCircleRing(center: GeoCoordinate, radiusMeters: Double): List<Position> {
        val positions = ArrayList<Position>(CIRCLE_SEGMENTS + 1)
        for (i in 0 until CIRCLE_SEGMENTS) {
            val bearingDeg = (360.0 * i) / CIRCLE_SEGMENTS
            positions += destinationCoordinate(center, radiusMeters, bearingDeg).toPosition()
        }
        positions += positions.first()
        return positions
    }

    internal fun destinationCoordinate(
        origin: GeoCoordinate,
        distanceMeters: Double,
        bearingDegrees: Double,
    ): GeoCoordinate {
        val angularDist = distanceMeters / EARTH_RADIUS_M
        val bearingRad = bearingDegrees * (PI / 180.0)
        val lat1 = origin.latitude * (PI / 180.0)
        val lon1 = origin.longitude * (PI / 180.0)

        val sinLat1 = sin(lat1)
        val cosLat1 = cos(lat1)
        val sinAd = sin(angularDist)
        val cosAd = cos(angularDist)

        val lat2 = asin((sinLat1 * cosAd + cosLat1 * sinAd * cos(bearingRad)).coerceIn(-1.0, 1.0))
        val lon2 = lon1 + atan2(
            sin(bearingRad) * sinAd * cosLat1,
            cosAd - sinLat1 * sin(lat2),
        )
        return GeoCoordinate(
            latitude = (lat2 * (180.0 / PI)).coerceIn(-89.999, 89.999),
            longitude = ((lon2 * (180.0 / PI) + 540.0) % 360.0) - 180.0,
        )
    }

    private fun GeoCoordinate.toPosition(): Position =
        Position(longitude = longitude, latitude = latitude)

    private fun alphaOf(argb: Long): Int = ((argb ushr 24) and 0xFFL).toInt()

    internal fun argbToCssRgba(argb: Long): String {
        val a = ((argb ushr 24) and 0xFFL) / 255.0
        val r = (argb ushr 16) and 0xFFL
        val g = (argb ushr 8) and 0xFFL
        val b = argb and 0xFFL
        val aRounded = ((a * 1000.0).toInt() / 1000.0)
        return "rgba($r, $g, $b, $aRounded)"
    }
}
