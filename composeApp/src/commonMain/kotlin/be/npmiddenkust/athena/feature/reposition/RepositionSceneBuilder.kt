package be.npmiddenkust.athena.feature.reposition

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.ComputedSimultaneousEdge
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapBoundingBoxRequest
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapCircleModel
import be.npmiddenkust.athena.map.MapMarkerKind
import be.npmiddenkust.athena.map.MapMarkerModel
import be.npmiddenkust.athena.map.MapPolylineKind
import be.npmiddenkust.athena.map.MapPolylineModel

/**
 * Pure bouwfuncties voor de [AthenaMapScene], camera-omkadering, live simultane edges en
 * dubbele-bevestigingssamenvatting van de kaart-editor.
 */
internal object RepositionSceneBuilder {

    fun buildScene(state: RepositionUiState): AthenaMapScene {
        val isRed = state.isRedLightEnabled
        val station = state.activeStationPoint

        val circles = buildDistanceRings(station, isRed)
        val polylines = buildPolylines(state, station, isRed)
        val markers = buildMarkers(state, station, isRed)

        return AthenaMapScene(
            layer = state.effectiveMapLayer,
            utmGrid = state.utmGrid,
            showSubGrid500m = true,
            showQuadrantLabels = true,
            subGridLineStyle = state.subGridLineStyle,
            markers = markers,
            polylines = polylines,
            circles = circles,
            allowRotation = false,
            minZoom = 10.0,
            maxZoom = 19.5,
        )
    }

    private fun buildDistanceRings(station: GeoCoordinate?, isRed: Boolean): List<MapCircleModel> {
        if (station == null || !station.isValid) return emptyList()
        val ringStroke = if (isRed) 0xB3D94B2BL else 0xB338BDF8L
        val innerFill = if (isRed) 0x18B84A24L else 0x1438BDF8L
        return listOf(
            MapCircleModel(
                id = "reposition_ring_100",
                center = station,
                radiusMeters = 100.0,
                label = "100 m",
                dashed = true,
                fillColorArgb = innerFill,
                strokeColorArgb = ringStroke,
            ),
            MapCircleModel(
                id = "reposition_ring_250",
                center = station,
                radiusMeters = 250.0,
                label = "250 m",
                dashed = true,
                fillColorArgb = 0x00000000L,
                strokeColorArgb = ringStroke,
            ),
            MapCircleModel(
                id = "reposition_ring_500",
                center = station,
                radiusMeters = 500.0,
                label = "500 m",
                dashed = true,
                fillColorArgb = 0x00000000L,
                strokeColorArgb = ringStroke,
            ),
        )
    }

    private fun buildPolylines(
        state: RepositionUiState,
        station: GeoCoordinate?,
        isRed: Boolean,
    ): List<MapPolylineModel> = buildList {
        // 1. Peilingspijlen (standplaats -> elk roepend exemplaar)
        val bearingColor = if (isRed) 0xD9D94B2BL else 0xE6FFA94DL
        state.owls.forEach { owl ->
            val target = owl.currentPos ?: return@forEach
            val origin = if (state.mode == RepositionMode.STATION) {
                station
            } else {
                owl.observerPos ?: station
            } ?: return@forEach
            add(
                MapPolylineModel(
                    id = "bearing_${owl.id}",
                    points = listOf(origin, target),
                    kind = MapPolylineKind.BEARING_ARROW,
                    colorArgb = bearingColor,
                ),
            )
        }

        // 2. Groene dashed pijlen (◄- - - -►) tussen dichtstbijzijnde simultane exemplaren
        val simColor = if (isRed) 0xD9D94B2BL else 0xFF22C55EL
        state.liveSimultaneousEdges.forEachIndexed { idx, edge ->
            add(
                MapPolylineModel(
                    id = "sim_${idx}_${edge.fromId}_${edge.toId}",
                    points = listOf(
                        GeoCoordinate(edge.fromLatitude, edge.fromLongitude),
                        GeoCoordinate(edge.toLatitude, edge.toLongitude),
                    ),
                    kind = MapPolylineKind.SIMULTANEOUS_LINK,
                    colorArgb = simColor,
                ),
            )
        }

        // 3. Stippellijnen + ghost-cirkels + meter-badges voor verschuivingen
        val shiftAccent = if (isRed) 0xFFD94B2BL else 0xFF38BDF8L
        if (state.mode == RepositionMode.STATION && state.isStationModified) {
            val orig = state.originalStationPos
            val curr = state.currentStationPos
            if (orig != null && curr != null) {
                add(
                    MapPolylineModel(
                        id = "ghost_station",
                        points = listOf(orig, curr),
                        kind = MapPolylineKind.GHOST_SHIFT,
                        colorArgb = shiftAccent,
                        label = "${state.stationShiftMeters} m",
                    ),
                )
            }
        } else if (state.mode == RepositionMode.OWLS) {
            state.owls.forEach { owl ->
                if (!owl.isModified) return@forEach
                val orig = owl.originalPos ?: return@forEach
                val curr = owl.currentPos ?: return@forEach
                add(
                    MapPolylineModel(
                        id = "ghost_owl_${owl.id}",
                        points = listOf(orig, curr),
                        kind = MapPolylineKind.GHOST_SHIFT,
                        colorArgb = shiftAccent,
                        label = "${owl.shiftMeters} m",
                    ),
                )
            }
        }
    }

    private fun buildMarkers(
        state: RepositionUiState,
        station: GeoCoordinate?,
        isRed: Boolean,
    ): List<MapMarkerModel> = buildList {
        if (station != null && station.isValid) {
            add(
                MapMarkerModel(
                    id = "reposition_station",
                    position = station,
                    kind = MapMarkerKind.VISITED_STATION,
                    title = if (state.mode == RepositionMode.STATION && state.isStationModified) {
                        "Afspeelplaats •"
                    } else {
                        "Afspeelplaats"
                    },
                    colorArgb = if (isRed) 0xFFD94B2BL else 0xFF43A047L,
                    badgeBorderColorArgb = if (isRed) 0xFFD94B2BL else 0xFF80D97AL,
                    isSelected = state.mode == RepositionMode.STATION,
                    clickable = false,
                ),
            )
        }

        state.owls.forEach { owl ->
            val pos = owl.currentPos ?: return@forEach
            val isSelected = state.mode == RepositionMode.OWLS && owl.id == state.selectedOwlId
            val isMoved = owl.isModified
            val fillArgb = when {
                isRed -> 0xFFD94B2BL
                isMoved -> 0xFF80D97AL
                isSelected -> 0xFF38BDF8L
                else -> 0xFFE53935L
            }
            val borderArgb = when {
                isRed -> 0xFFD94B2BL
                isMoved -> 0xFF80D97AL
                isSelected -> 0xFF38BDF8L
                owl.isSimultaneous -> 0xFF80D97AL
                else -> 0xFFFFA94DL
            }
            add(
                MapMarkerModel(
                    id = owl.id,
                    position = pos,
                    kind = MapMarkerKind.OBSERVATION,
                    badgeCode = if (isMoved) "${owl.displayCode} •" else owl.displayCode,
                    colorArgb = fillArgb,
                    badgeBorderColorArgb = borderArgb,
                    isSimultaneous = owl.isSimultaneous,
                    isSelected = isSelected,
                    clickable = state.mode == RepositionMode.OWLS && !isSelected,
                ),
            )
        }
    }

    fun computeLiveSimultaneousEdges(owls: List<EditableOwl>): List<ComputedSimultaneousEdge> {
        val grouped = LinkedHashMap<String, MutableList<SimultaneousNode>>()
        owls.forEach { owl ->
            val pos = owl.currentPos ?: return@forEach
            val groupKey = when {
                owl.entity.simultaneousGroupId.isNotBlank() -> owl.entity.simultaneousGroupId.trim()
                owl.entity.simultaneous -> "__legacy_simultaneous__"
                else -> ""
            }
            if (groupKey.isNotBlank()) {
                grouped.getOrPut(groupKey) { mutableListOf() }
                    .add(SimultaneousNode(owl.id, pos.latitude, pos.longitude))
            }
        }
        val edges = ArrayList<ComputedSimultaneousEdge>()
        grouped.values.forEach { nodes ->
            if (nodes.size >= 2) {
                edges.addAll(SimultaneousLinkBuilder.computeNearestEdges(nodes))
            }
        }
        return edges
    }

    fun buildWorkingAreaCamera(
        state: RepositionUiState,
        requestId: Long,
        animate: Boolean,
    ): MapCameraSpec {
        val points = buildList {
            state.currentStationPos?.let(::add)
            state.originalStationPos?.let(::add)
            state.owls.forEach { owl ->
                owl.currentPos?.let(::add)
                owl.originalPos?.let(::add)
                owl.observerPos?.let(::add)
            }
        }
        if (points.isEmpty()) {
            return MapCameraSpec(
                center = DEFAULT_REPOSITION_CENTER,
                zoom = 14.5,
                requestId = requestId,
                animate = animate,
            )
        }
        if (points.size == 1) {
            return MapCameraSpec(
                center = points.first(),
                zoom = 16.5,
                requestId = requestId,
                animate = animate,
            )
        }
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLon = Double.MAX_VALUE
        var maxLon = -Double.MAX_VALUE
        points.forEach { pt ->
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
        }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.0025)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.0035)
        val box = BoundingBoxData(
            latNorth = (maxLat + latSpan * 0.65).coerceAtMost(85.0),
            lonEast = (maxLon + lonSpan * 0.35).coerceAtMost(180.0),
            latSouth = (minLat - latSpan * 0.85).coerceAtLeast(-85.0),
            lonWest = (minLon - lonSpan * 0.35).coerceAtLeast(-180.0),
        )
        return MapCameraSpec(
            center = GeoCoordinate((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0),
            zoom = 15.5,
            boundingBoxRequest = MapBoundingBoxRequest(
                box = box,
                paddingPx = 96,
                maxZoom = 17.5,
                animate = animate,
                requestId = requestId,
            ),
            requestId = requestId,
            animate = animate,
        )
    }
}
