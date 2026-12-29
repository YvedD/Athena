package be.npmiddenkust.athena.map

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.UtmCoordinate
import be.npmiddenkust.athena.UtmUtil
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.floor

/**
 * Platformonafhankelijke geografische begrenzingsrechthoek van het zichtbare kaartgebied.
 */
data class BoundingBoxData(
    val latNorth: Double,
    val lonEast: Double,
    val latSouth: Double,
    val lonWest: Double
) {
    val isValid: Boolean
        get() = GeoMath.isValidCoordinate(latNorth, lonEast) &&
            GeoMath.isValidCoordinate(latSouth, lonWest) &&
            latNorth >= latSouth

    fun contains(point: GeoCoordinate): Boolean =
        point.latitude in latSouth..latNorth && point.longitude in lonWest..lonEast
}

/**
 * Hoekpunten van één 1 × 1 km UTM-hok (tegenwijzerzin: ZW → ZO → NO → NW).
 */
data class UtmCellQuad(
    val code: String,
    val southWest: GeoCoordinate,
    val southEast: GeoCoordinate,
    val northEast: GeoCoordinate,
    val northWest: GeoCoordinate,
    val isCenterCell: Boolean
)

/**
 * Geografisch lijnsegment (gebruikt voor 500 × 500 m kwadrantlijnen).
 */
data class GeoLineSegment(
    val start: GeoCoordinate,
    val end: GeoCoordinate,
    val isCenterCell: Boolean
)

/**
 * Positie en referentierechte voor een 1 × 1 km UTM-hokkencode (bv. `DS9876`).
 */
data class UtmCellLabel(
    val code: String,
    val position: GeoCoordinate,
    val southWest: GeoCoordinate,
    val southEast: GeoCoordinate,
    val isCenterCell: Boolean
)

/**
 * Positie van een 500 m kwadrantlabel (`1`, `2`, `3` of `4`).
 */
data class UtmQuadrantLabel(
    val number: String,
    val position: GeoCoordinate,
    val isCenterCell: Boolean
)

/**
 * Volledige, onveranderlijke snapshot van alle zichtbare UTM-gridonderdelen voor één kaartframe.
 */
data class UtmGridRenderData(
    val centerUtmCode: String,
    val centerQuadrant: String,
    val centerZone: Int,
    val centerBand: Char,
    val center: GeoCoordinate,
    val cells: List<UtmCellQuad>,
    val subGridSegments: List<GeoLineSegment>,
    val assignedBlockQuads: List<UtmCellQuad>,
    val cellLabels: List<UtmCellLabel>,
    val quadrantLabels: List<UtmQuadrantLabel>
) {
    companion object {
        val Empty = UtmGridRenderData(
            centerUtmCode = "",
            centerQuadrant = "",
            centerZone = 31,
            centerBand = 'U',
            center = GeoCoordinate(51.23, 2.98),
            cells = emptyList(),
            subGridSegments = emptyList(),
            assignedBlockQuads = emptyList(),
            cellLabels = emptyList(),
            quadrantLabels = emptyList()
        )
    }
}

/**
 * Centrale, pure-Kotlin berekening voor zichtbare 1 × 1 km UTM-cellen, 500 × 500 m kwadrantlijnen,
 * toegewezen UTM-hokken en labelposities. Vervangt alle gedupliceerde grid-berekeningen uit de
 * afzonderlijke kaartschermen.
 */
object UtmGridCalculator {
    const val SUB_GRID_MIN_ZOOM = 13.0
    const val MAX_VISIBLE_CELLS = 600L

    /**
     * Berekent synchroon alle zichtbare UTM-griddata binnen [boundingBox] rond [center].
     * Geef bij gedraaide kaarten bij voorkeur randpunten mee via [screenSamples].
     */
    fun compute(
        center: GeoCoordinate,
        boundingBox: BoundingBoxData,
        zoomLevel: Double,
        includeSubGrid: Boolean = true,
        assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList(),
        screenSamples: List<GeoCoordinate> = emptyList(),
        isCancelled: () -> Boolean = { false }
    ): UtmGridRenderData? {
        if (!center.isValid || !boundingBox.isValid) return null
        val centerUtm = UtmUtil.latLonToUtm(center.latitude, center.longitude) ?: return null
        val centerMgrs = UtmUtil.utmToMgrs(centerUtm, center.latitude) ?: return null
        val centerCell = UtmUtil.cellFor(center.latitude, center.longitude) ?: return null

        val effectiveSamples = if (screenSamples.isNotEmpty()) {
            screenSamples
        } else {
            defaultSamplesFor(center, boundingBox)
        }

        val minLat = minOf(boundingBox.latSouth, effectiveSamples.minOf { it.latitude })
        val maxLat = maxOf(boundingBox.latNorth, effectiveSamples.maxOf { it.latitude })
        val minLon = minOf(boundingBox.lonWest, effectiveSamples.minOf { it.longitude })
        val maxLon = maxOf(boundingBox.lonEast, effectiveSamples.maxOf { it.longitude })

        val cells = ArrayList<UtmCellQuad>()
        val subGridSegments = ArrayList<GeoLineSegment>()
        val cellLabels = ArrayList<UtmCellLabel>()
        val quadrantLabels = ArrayList<UtmQuadrantLabel>()

        val zoneSamples = effectiveSamples.mapNotNull { pt ->
            UtmUtil.latLonToUtm(pt.latitude, pt.longitude)
        }.toMutableList().apply { add(centerUtm) }
        val zoneGroups = zoneSamples.groupBy { it.zone to it.hemisphere }

        val centerEastingFloor = floor(centerUtm.easting / 1000.0) * 1000.0
        val centerNorthingFloor = floor(centerUtm.northing / 1000.0) * 1000.0
        val computeSubGrid = includeSubGrid && zoomLevel >= SUB_GRID_MIN_ZOOM

        for (entry in zoneGroups) {
            if (isCancelled()) return null
            val zone = entry.key.first
            val hemisphere = entry.key.second
            val samples = entry.value
            val firstEasting = floor(samples.minOf { it.easting } / 1000.0) * 1000.0 - 1000.0
            val lastEasting = floor(samples.maxOf { it.easting } / 1000.0) * 1000.0 + 1000.0
            val firstNorthing = floor(samples.minOf { it.northing } / 1000.0) * 1000.0 - 1000.0
            val lastNorthing = floor(samples.maxOf { it.northing } / 1000.0) * 1000.0 + 1000.0
            val colCount = ((lastEasting - firstEasting) / 1000.0).toInt() + 1
            val rowCount = ((lastNorthing - firstNorthing) / 1000.0).toInt() + 1
            if (colCount <= 0 || rowCount <= 0 || colCount.toLong() * rowCount > MAX_VISIBLE_CELLS) {
                continue
            }

            var e = firstEasting
            while (e <= lastEasting) {
                if (isCancelled()) return null
                var n = firstNorthing
                while (n <= lastNorthing) {
                    val cellCenterUtm = UtmCoordinate(zone, hemisphere, e + 500.0, n + 500.0)
                    val cellCenter = UtmUtil.utmToLatLon(cellCenterUtm)
                    val cellMgrs = UtmUtil.utmToMgrs(cellCenterUtm, cellCenter.latitude)
                    if (cellMgrs != null) {
                        val southWest = UtmUtil.utmToLatLon(zone, hemisphere, e, n)
                        val southEast = UtmUtil.utmToLatLon(zone, hemisphere, e + 1000.0, n)
                        val northEast = UtmUtil.utmToLatLon(zone, hemisphere, e + 1000.0, n + 1000.0)
                        val northWest = UtmUtil.utmToLatLon(zone, hemisphere, e, n + 1000.0)
                        val cellCode = UtmUtil.hokFor(cellMgrs)
                        val isCenter = centerUtm.zone == zone &&
                            centerUtm.hemisphere == hemisphere &&
                            centerEastingFloor == e &&
                            centerNorthingFloor == n

                        cells.add(
                            UtmCellQuad(
                                code = cellCode,
                                southWest = southWest,
                                southEast = southEast,
                                northEast = northEast,
                                northWest = northWest,
                                isCenterCell = isCenter
                            )
                        )

                        if (cellCenter.latitude in minLat..maxLat &&
                            cellCenter.longitude in minLon..maxLon
                        ) {
                            cellLabels.add(
                                UtmCellLabel(
                                    code = cellCode,
                                    position = cellCenter,
                                    southWest = southWest,
                                    southEast = southEast,
                                    isCenterCell = isCenter
                                )
                            )
                        }

                        if (computeSubGrid) {
                            val midSouth = UtmUtil.utmToLatLon(zone, hemisphere, e + 500.0, n)
                            val midNorth = UtmUtil.utmToLatLon(zone, hemisphere, e + 500.0, n + 1000.0)
                            val midWest = UtmUtil.utmToLatLon(zone, hemisphere, e, n + 500.0)
                            val midEast = UtmUtil.utmToLatLon(zone, hemisphere, e + 1000.0, n + 500.0)
                            subGridSegments.add(GeoLineSegment(midSouth, midNorth, isCenter))
                            subGridSegments.add(GeoLineSegment(midWest, midEast, isCenter))

                            quadrantLabels.add(
                                UtmQuadrantLabel(
                                    "1",
                                    UtmUtil.utmToLatLon(zone, hemisphere, e + 250.0, n + 750.0),
                                    isCenter
                                )
                            )
                            quadrantLabels.add(
                                UtmQuadrantLabel(
                                    "2",
                                    UtmUtil.utmToLatLon(zone, hemisphere, e + 750.0, n + 750.0),
                                    isCenter
                                )
                            )
                            quadrantLabels.add(
                                UtmQuadrantLabel(
                                    "3",
                                    UtmUtil.utmToLatLon(zone, hemisphere, e + 250.0, n + 250.0),
                                    isCenter
                                )
                            )
                            quadrantLabels.add(
                                UtmQuadrantLabel(
                                    "4",
                                    UtmUtil.utmToLatLon(zone, hemisphere, e + 750.0, n + 250.0),
                                    isCenter
                                )
                            )
                        }
                    }
                    n += 1000.0
                }
                e += 1000.0
            }
        }

        val assignedQuads = buildAssignedBlockQuads(assignedBlocks, isCancelled) ?: return null

        return UtmGridRenderData(
            centerUtmCode = centerCell.hok,
            centerQuadrant = centerCell.kwadrant,
            centerZone = centerMgrs.zone,
            centerBand = centerMgrs.band,
            center = center,
            cells = cells,
            subGridSegments = subGridSegments,
            assignedBlockQuads = assignedQuads,
            cellLabels = cellLabels,
            quadrantLabels = quadrantLabels
        )
    }

    /**
     * Coroutine-vriendelijke variant van [compute] die annulering coöperatief controleert.
     */
    suspend fun computeCancellable(
        center: GeoCoordinate,
        boundingBox: BoundingBoxData,
        zoomLevel: Double,
        includeSubGrid: Boolean = true,
        assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList(),
        screenSamples: List<GeoCoordinate> = emptyList()
    ): UtmGridRenderData? {
        val context = currentCoroutineContext()
        context.ensureActive()
        return compute(
            center = center,
            boundingBox = boundingBox,
            zoomLevel = zoomLevel,
            includeSubGrid = includeSubGrid,
            assignedBlocks = assignedBlocks,
            screenSamples = screenSamples,
            isCancelled = {
                context.ensureActive()
                false
            }
        )
    }

    /**
     * Bouwt de 1 × 1 km hoekpunten voor een lijst toegewezen UTM-hokken.
     */
    fun buildAssignedBlockQuads(
        blocks: List<UtmUtil.AssignedBlock>,
        isCancelled: () -> Boolean = { false }
    ): List<UtmCellQuad>? {
        val result = ArrayList<UtmCellQuad>(blocks.size)
        for (block in blocks) {
            if (isCancelled()) return null
            val e = floor(block.easting / 1000.0) * 1000.0
            val n = floor(block.northing / 1000.0) * 1000.0
            result.add(
                UtmCellQuad(
                    code = block.displayCode,
                    southWest = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e, n),
                    southEast = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e + 1000.0, n),
                    northEast = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e + 1000.0, n + 1000.0),
                    northWest = UtmUtil.utmToLatLon(block.zone, block.hemisphere, e, n + 1000.0),
                    isCenterCell = false
                )
            )
        }
        return result
    }

    /**
     * Berekent de 4 hoekpunten (ZW, ZO, NO, NW) van kwadrant `1..4` binnen een toegewezen UTM-hok.
     */
    fun computeQuadrantCorners(
        block: UtmUtil.AssignedBlock,
        quadrant: Int
    ): List<GeoCoordinate>? {
        val baseE = floor(block.easting / 1000.0) * 1000.0
        val baseN = floor(block.northing / 1000.0) * 1000.0
        val (eOffset, nOffset) = when (quadrant) {
            1 -> 0.0 to 500.0
            2 -> 500.0 to 500.0
            3 -> 0.0 to 0.0
            4 -> 500.0 to 0.0
            else -> return null
        }
        val west = baseE + eOffset
        val south = baseN + nOffset
        return listOf(
            UtmUtil.utmToLatLon(block.zone, block.hemisphere, west, south),
            UtmUtil.utmToLatLon(block.zone, block.hemisphere, west + 500.0, south),
            UtmUtil.utmToLatLon(block.zone, block.hemisphere, west + 500.0, south + 500.0),
            UtmUtil.utmToLatLon(block.zone, block.hemisphere, west, south + 500.0)
        )
    }

    private fun defaultSamplesFor(
        center: GeoCoordinate,
        box: BoundingBoxData
    ): List<GeoCoordinate> {
        val midLat = (box.latNorth + box.latSouth) / 2.0
        val midLon = (box.lonEast + box.lonWest) / 2.0
        return listOf(
            center,
            GeoCoordinate(box.latNorth, box.lonWest),
            GeoCoordinate(box.latNorth, midLon),
            GeoCoordinate(box.latNorth, box.lonEast),
            GeoCoordinate(midLat, box.lonWest),
            GeoCoordinate(midLat, box.lonEast),
            GeoCoordinate(box.latSouth, box.lonWest),
            GeoCoordinate(box.latSouth, midLon),
            GeoCoordinate(box.latSouth, box.lonEast)
        )
    }
}
