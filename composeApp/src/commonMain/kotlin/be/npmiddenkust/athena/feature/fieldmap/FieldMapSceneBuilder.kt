package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCircleModel
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolygonKind
import be.npmiddenkust.athena.map.MapPolygonModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel
import be.npmiddenkust.athena.map.UtmGridCalculator
import be.npmiddenkust.athena.map.UtmGridRenderData

/**
 * Pure bouwfunctie die uit [FieldMapUiState] + [UtmGridRenderData] de volledige [AthenaMapScene]
 * samenstelt: afgewerkte kwadranten, toegewezen UTM-hokken, protocol-afstandsringen, verankerde
 * verrekijker+pijl-marker tijdens actief protocol, groene `✓`-standplaatsen (inclusief
 * nulwaarnemingen), peilingspijlen, groene *dashed* simultaanpijlen `◄- - - -►` en preview-markers.
 */
object FieldMapSceneBuilder {

    fun buildScene(
        state: FieldMapUiState,
        utmGrid: UtmGridRenderData? = state.utmGrid,
    ): AthenaMapScene {
        val isRed = state.isRedLightMode
        val stationIndex = StationAnchorResolver.buildIndex(state.stationVisits, state.observations)
        val locatedObservations = state.observations.filter(FieldMapHelpers::hasValidCoordinates)

        return AthenaMapScene(
            layer = state.effectiveMapLayer,
            utmGrid = utmGrid,
            showSubGrid500m = state.showSubGrid500m,
            showQuadrantLabels = state.showSubGrid500m,
            subGridLineStyle = state.subGridLineStyle,
            markers = buildMarkers(state, stationIndex, locatedObservations, isRed),
            polylines = buildPolylines(state, stationIndex, locatedObservations, isRed),
            polygons = buildPolygons(state, utmGrid),
            circles = buildProtocolDistanceRings(state, isRed),
            allowRotation = !state.isOverviewMode,
            minZoom = 6.0,
            maxZoom = 19.0,
        )
    }

    fun resolveAnchoredObserverPosition(state: FieldMapUiState): GeoCoordinate? {
        if (state.protocol.phase.isActive &&
            FieldMapHelpers.hasValidStationCoordinates(
                state.protocol.stationLatitude,
                state.protocol.stationLongitude,
            )
        ) {
            return GeoCoordinate(state.protocol.stationLatitude, state.protocol.stationLongitude)
        }
        return state.currentLocation?.coordinate?.takeIf {
            FieldMapHelpers.hasValidStationCoordinates(it.latitude, it.longitude)
        }
    }

    private fun buildPolygons(
        state: FieldMapUiState,
        utmGrid: UtmGridRenderData?,
    ): List<MapPolygonModel> = buildList {
        // Fallback zolang het UTM-grid nog niet berekend is; daarna tekent OsmUtmGridOverlay ze zelf.
        if (utmGrid == null && state.assignedBlocks.isNotEmpty()) {
            UtmGridCalculator.buildAssignedBlockQuads(state.assignedBlocks).orEmpty().forEach { quad ->
                add(
                    MapPolygonModel(
                        id = "assigned_${quad.code}",
                        corners = listOf(quad.southWest, quad.southEast, quad.northEast, quad.northWest),
                        kind = MapPolygonKind.ASSIGNED_UTM_BLOCK,
                        strokeWidthDp = 2.2f,
                    ),
                )
            }
        }
        state.completedQuadrants.forEach { quad ->
            if (quad.corners.size < 3) return@forEach
            add(
                MapPolygonModel(
                    id = "completed_${quad.utmCode}_q${quad.quadrant}_r${quad.roundNumber}",
                    corners = quad.corners,
                    kind = MapPolygonKind.COMPLETED_QUADRANT,
                    label = "R${quad.roundNumber} ✓",
                    roundNumber = quad.roundNumber,
                    strokeWidthDp = 1.6f,
                ),
            )
        }
    }

    private fun buildProtocolDistanceRings(
        state: FieldMapUiState,
        isRed: Boolean,
    ): List<MapCircleModel> {
        val center = resolveDistanceRingCenter(state) ?: return emptyList()
        val ringStroke = if (isRed) 0xB3D95A2BL else 0xCC38BDF8L
        val innerFill = if (isRed) 0x16B84A24L else 0x1238BDF8L
        return listOf(
            MapCircleModel(
                id = "fieldmap_ring_100",
                center = center,
                radiusMeters = 100.0,
                label = "100 m",
                dashed = true,
                fillColorArgb = innerFill,
                strokeColorArgb = ringStroke,
                showCenterDot = true,
            ),
            MapCircleModel(
                id = "fieldmap_ring_250",
                center = center,
                radiusMeters = 250.0,
                label = "250 m",
                dashed = true,
                fillColorArgb = 0x00000000L,
                strokeColorArgb = ringStroke,
            ),
            MapCircleModel(
                id = "fieldmap_ring_500",
                center = center,
                radiusMeters = 500.0,
                label = "500 m",
                dashed = true,
                fillColorArgb = 0x00000000L,
                strokeColorArgb = ringStroke,
            ),
        )
    }

    private fun resolveDistanceRingCenter(state: FieldMapUiState): GeoCoordinate? {
        val simSession = state.simultaneousSession
        if (simSession != null && FieldMapHelpers.hasValidStationCoordinates(
                simSession.stationPoint.latitude,
                simSession.stationPoint.longitude,
            )
        ) {
            return simSession.stationPoint
        }
        val pick = state.activeOwlPickRequest
        if (pick != null && pick.stationUtmCode.isNotBlank() &&
            FieldMapHelpers.hasValidStationCoordinates(pick.stationLatitude, pick.stationLongitude)
        ) {
            return GeoCoordinate(pick.stationLatitude, pick.stationLongitude)
        }
        val protocol = state.protocol
        if (protocol.phase.isActive && protocol.stationUtmCode.isNotBlank() &&
            FieldMapHelpers.hasValidStationCoordinates(protocol.stationLatitude, protocol.stationLongitude)
        ) {
            return GeoCoordinate(protocol.stationLatitude, protocol.stationLongitude)
        }
        return null
    }

    private fun buildPolylines(
        state: FieldMapUiState,
        stationIndex: StationAnchorResolver.StationIndex,
        locatedObservations: List<ObservationEntity>,
        isRed: Boolean,
    ): List<MapPolylineModel> = buildList {
        val bearingColor = if (isRed) 0xD9D95A2BL else 0xE638BDF8L
        val simColor = if (isRed) 0xD9D94B2BL else 0xFF22C55EL

        // 1. Peilingspijlen (gesnapte standplaats -> ingetekend exemplaar)
        locatedObservations.forEach { obs ->
            if (!obs.hasObserverCoordinates ||
                !FieldMapHelpers.hasValidStationCoordinates(obs.observerLatitude, obs.observerLongitude)
            ) {
                return@forEach
            }
            val snapped = stationIndex.snapStation(obs.observerLatitude, obs.observerLongitude)
            val from = if (snapped != null) {
                GeoCoordinate(snapped.latitude, snapped.longitude)
            } else {
                GeoCoordinate(obs.observerLatitude, obs.observerLongitude)
            }
            add(
                MapPolylineModel(
                    id = "bearing_${obs.id}",
                    points = listOf(from, GeoCoordinate(obs.latitude, obs.longitude)),
                    kind = MapPolylineKind.BEARING_ARROW,
                    colorArgb = bearingColor,
                ),
            )
        }

        // Preview-peilingspijlen tijdens actieve simultane plaatsingssessie
        val activeSession = state.simultaneousSession
        if (activeSession != null && FieldMapHelpers.hasValidStationCoordinates(
                activeSession.stationPoint.latitude,
                activeSession.stationPoint.longitude,
            )
        ) {
            val snappedStation = stationIndex.snapStation(
                activeSession.stationPoint.latitude,
                activeSession.stationPoint.longitude,
            )?.let { GeoCoordinate(it.latitude, it.longitude) } ?: activeSession.stationPoint
            activeSession.placedObservations.forEachIndexed { index, obs ->
                if (!FieldMapHelpers.hasValidCoordinates(obs)) return@forEachIndexed
                add(
                    MapPolylineModel(
                        id = "sim_preview_bearing_${obs.id.ifBlank { index.toString() }}",
                        points = listOf(snappedStation, GeoCoordinate(obs.latitude, obs.longitude)),
                        kind = MapPolylineKind.BEARING_ARROW,
                        colorArgb = bearingColor,
                    ),
                )
            }
        }

        // 2. Groene dashed pijlen (◄- - - -►) uit simultaneous_links + legacy fallback + live preview
        val locatedById = locatedObservations.associateBy { it.id }
        val coveredGroupIds = HashSet<String>()
        state.simultaneousLinks.forEachIndexed { idx, link ->
            val fromObs = locatedById[link.fromObservationId]
            val toObs = locatedById[link.toObservationId]
            val fromPoint = when {
                fromObs != null -> GeoCoordinate(fromObs.latitude, fromObs.longitude)
                FieldMapHelpers.hasValidStationCoordinates(link.fromLatitude, link.fromLongitude) ->
                    GeoCoordinate(link.fromLatitude, link.fromLongitude)
                else -> null
            }
            val toPoint = when {
                toObs != null -> GeoCoordinate(toObs.latitude, toObs.longitude)
                FieldMapHelpers.hasValidStationCoordinates(link.toLatitude, link.toLongitude) ->
                    GeoCoordinate(link.toLatitude, link.toLongitude)
                else -> null
            }
            if (fromPoint != null && toPoint != null) {
                add(
                    MapPolylineModel(
                        id = "sim_link_${link.id.ifBlank { idx.toString() }}",
                        points = listOf(fromPoint, toPoint),
                        kind = MapPolylineKind.SIMULTANEOUS_LINK,
                        colorArgb = simColor,
                    ),
                )
                if (link.simultaneousGroupId.isNotBlank()) coveredGroupIds += link.simultaneousGroupId
            }
        }

        locatedObservations
            .filter { it.simultaneousGroupId.isNotBlank() && it.simultaneousGroupId !in coveredGroupIds }
            .groupBy { it.simultaneousGroupId }
            .forEach { (groupId, group) ->
                if (group.size < 2) return@forEach
                val nodes = group.map { SimultaneousNode(it.id, it.latitude, it.longitude) }
                SimultaneousLinkBuilder.computeNearestEdges(nodes).forEachIndexed { idx, edge ->
                    add(
                        MapPolylineModel(
                            id = "sim_legacy_${groupId}_$idx",
                            points = listOf(
                                GeoCoordinate(edge.fromLatitude, edge.fromLongitude),
                                GeoCoordinate(edge.toLatitude, edge.toLongitude),
                            ),
                            kind = MapPolylineKind.SIMULTANEOUS_LINK,
                            colorArgb = simColor,
                        ),
                    )
                }
            }

        if (activeSession != null && activeSession.placedObservations.size >= 2) {
            val previewNodes = activeSession.placedObservations.mapIndexedNotNull { index, obs ->
                if (!FieldMapHelpers.hasValidCoordinates(obs)) null
                else SimultaneousNode(obs.id.ifBlank { "preview_$index" }, obs.latitude, obs.longitude)
            }
            SimultaneousLinkBuilder.computeNearestEdges(previewNodes).forEachIndexed { idx, edge ->
                add(
                    MapPolylineModel(
                        id = "sim_preview_link_$idx",
                        points = listOf(
                            GeoCoordinate(edge.fromLatitude, edge.fromLongitude),
                            GeoCoordinate(edge.toLatitude, edge.toLongitude),
                        ),
                        kind = MapPolylineKind.SIMULTANEOUS_LINK,
                        colorArgb = simColor,
                    ),
                )
            }
        }
    }

    private fun buildMarkers(
        state: FieldMapUiState,
        stationIndex: StationAnchorResolver.StationIndex,
        locatedObservations: List<ObservationEntity>,
        isRed: Boolean,
    ): List<MapMarkerModel> = buildList {
        val plannedKeySet = state.plannedStations.mapTo(HashSet()) { it.utmCode to it.quadrant }

        state.assignedQuadrantCenters.forEachIndexed { index, center ->
            if (!center.isValid) return@forEachIndexed
            val cell = UtmUtil.cellFor(center.latitude, center.longitude)
            val normUtm = cell?.hok?.let(StationAnchorResolver::normalizeUtm).orEmpty()
            val normQuad = cell?.kwadrant?.let(StationAnchorResolver::normalizeQuadrant).orEmpty()
            if ((normUtm to normQuad) in plannedKeySet) return@forEachIndexed
            add(
                MapMarkerModel(
                    id = "assigned_quad_center_$index",
                    position = center,
                    kind = MapMarkerKind.UNVISITED_STATION,
                    clickable = false,
                ),
            )
        }

        // Vooraf verkende afspeelpunten als cyaan baken (zolang er nog geen echt telbezoek binnen 75 m is)
        state.plannedStations.forEach { planned ->
            if (!StationAnchorResolver.isValidNonZeroCoordinate(planned.latitude, planned.longitude)) {
                return@forEach
            }
            val alreadyVisitedNearby = stationIndex.findNearestWithinRadius(
                latitude = planned.latitude,
                longitude = planned.longitude,
            ) != null
            if (alreadyVisitedNearby) return@forEach
            add(
                MapMarkerModel(
                    id = "planned_station_${planned.id}",
                    position = GeoCoordinate(planned.latitude, planned.longitude),
                    kind = MapMarkerKind.PLANNED_STATION,
                    badgeCode = "Q${planned.quadrant}",
                    clickable = false,
                ),
            )
        }

        // Alle gekende standplaatsen met groen vinkje (✓) — inclusief nulwaarnemingen
        stationIndex.stations.forEachIndexed { index, station ->
            add(
                MapMarkerModel(
                    id = "station_${station.utmCode}_${station.quadrant}_$index",
                    position = GeoCoordinate(station.latitude, station.longitude),
                    kind = MapMarkerKind.VISITED_STATION,
                    colorArgb = if (isRed) 0xFFD94B2BL else 0xFF43A047L,
                    clickable = false,
                ),
            )
        }

        state.homeLocation?.takeIf { it.isValid }?.let { home ->
            add(
                MapMarkerModel(
                    id = "home_location",
                    position = home,
                    kind = MapMarkerKind.HOME,
                    title = "Thuis",
                    clickable = false,
                ),
            )
        }

        val allowMarkerTap = !state.isOverviewMode &&
            state.simultaneousSession == null &&
            state.activeOwlPickRequest == null &&
            state.pendingLocationPick == null

        locatedObservations.forEach { obs ->
            add(
                MapMarkerModel(
                    id = obs.id,
                    position = GeoCoordinate(obs.latitude, obs.longitude),
                    kind = MapMarkerKind.OBSERVATION,
                    title = "${obs.species} · ${obs.observationCode}".trimEnd(' ', '·'),
                    badgeCode = obs.observationCode,
                    count = obs.individualCount.coerceAtLeast(1),
                    colorArgb = if (isRed) 0xFFD94B2BL else 0xFFE53935L,
                    isSimultaneous = obs.simultaneous || obs.simultaneousGroupId.isNotBlank(),
                    clickable = allowMarkerTap,
                ),
            )
        }

        state.simultaneousSession?.placedObservations?.forEachIndexed { index, obs ->
            if (!FieldMapHelpers.hasValidCoordinates(obs)) return@forEachIndexed
            add(
                MapMarkerModel(
                    id = "sim_preview_marker_$index",
                    position = GeoCoordinate(obs.latitude, obs.longitude),
                    kind = MapMarkerKind.OBSERVATION,
                    badgeCode = "Ex. ${index + 1}",
                    count = 1,
                    colorArgb = if (isRed) 0xFFD94B2BL else 0xFF22C55EL,
                    badgeBorderColorArgb = if (isRed) 0xD98C3B1EL else 0xFF22C55EL,
                    isSimultaneous = true,
                    clickable = false,
                ),
            )
        }

        // Verrekijker + richtingpijl (tijdens actief protocol verankerd op opgeslagen standplaats)
        if (!state.isOverviewMode) {
            resolveAnchoredObserverPosition(state)?.let { observerPosition ->
                add(
                    MapMarkerModel(
                        id = "observer_heading",
                        position = observerPosition,
                        kind = MapMarkerKind.OBSERVER_HEADING,
                        colorArgb = if (isRed) 0xFFD94B2BL else 0xFFFF0000L,
                        headingDegrees = null,
                        clickable = false,
                    ),
                )
            }
        }
    }
}
