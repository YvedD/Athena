package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.AssignedRouteGeometry
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapBoundingBoxRequest
import be.npmiddenkust.athena.map.MapCameraSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Ruimtelijke hulpfuncties voor de Veldkaart en Overzichtskaart:
 * afgewerkte kwadranten, voortgang per UTM-hok, overzichtscamera en 36dp marker hit-testing.
 */
object FieldMapSpatialHelper {

    private const val HIT_RADIUS_DP = 36.0
    private val quadrantCornersCache = HashMap<String, List<List<GeoCoordinate>>>()

    /**
     * Bouwt de overzichtscamera die alle gelokaliseerde waarnemingen én alle bezochte standplaatsen
     * (inclusief nulwaarnemingen) omkadert.
     */
    fun buildOverviewCamera(
        observations: List<ObservationEntity>,
        stationVisits: List<StationVisitEntity>,
        requestId: Long,
        animate: Boolean = false,
    ): MapCameraSpec? {
        val located = observations.filter(FieldMapHelpers::hasValidCoordinates)
        val stations = StationAnchorResolver.buildIndex(stationVisits, observations).stations
        val allPoints = buildList(located.size + stations.size) {
            located.forEach { add(GeoCoordinate(it.latitude, it.longitude)) }
            stations.forEach { add(GeoCoordinate(it.latitude, it.longitude)) }
        }
        if (allPoints.isEmpty()) return null

        val minLat = allPoints.minOf { it.latitude }
        val maxLat = allPoints.maxOf { it.latitude }
        val minLon = allPoints.minOf { it.longitude }
        val maxLon = allPoints.maxOf { it.longitude }
        val center = GeoCoordinate((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)
        val latSpan = maxLat - minLat
        val lonSpan = maxLon - minLon
        if (latSpan < 0.0005 && lonSpan < 0.0005) {
            return MapCameraSpec(
                center = center,
                zoom = 14.0,
                orientationDegrees = 0f,
                requestId = requestId,
                animate = animate,
            )
        }
        val paddedLat = maxOf(latSpan * 0.25, 0.005)
        val paddedLon = maxOf(lonSpan * 0.25, 0.005)
        val box = BoundingBoxData(
            latNorth = (maxLat + paddedLat).coerceAtMost(85.0),
            lonEast = (maxLon + paddedLon).coerceAtMost(180.0),
            latSouth = (minLat - paddedLat).coerceAtLeast(-85.0),
            lonWest = (minLon - paddedLon).coerceAtLeast(-180.0),
        )
        return MapCameraSpec(
            center = center,
            zoom = 13.5,
            orientationDegrees = 0f,
            boundingBoxRequest = MapBoundingBoxRequest(
                box = box,
                paddingPx = 72,
                maxZoom = 16.5,
                animate = animate,
                requestId = requestId,
            ),
            requestId = requestId,
            animate = animate,
        )
    }

    /**
     * Berekent alle afgewerkte 500 × 500 m kwadranten (voor vanavond in veldwerkmodus, of
     * hoogste ronde over alle data in overzichtsmodus).
     */
    fun computeCompletedQuadrants(
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        onlyTonight: Boolean,
        todayNightDate: String,
    ): List<CompletedQuadrantPolygon> {
        val entries = LinkedHashMap<Pair<String, Int>, CompletedQuadrantPolygon>()

        fun register(utmCode: String, quadrant: Int, roundNumber: Int, surveyDate: String) {
            if (roundNumber !in 1..3 || quadrant !in 1..4) return
            if (onlyTonight && surveyDate != todayNightDate) return
            val corners = resolveQuadrantCorners(utmCode)?.getOrNull(quadrant - 1) ?: return
            val key = utmCode to quadrant
            val existing = entries[key]
            if (existing == null ||
                surveyDate > existing.surveyDate ||
                (surveyDate == existing.surveyDate && roundNumber > existing.roundNumber)
            ) {
                entries[key] = CompletedQuadrantPolygon(
                    utmCode = utmCode,
                    quadrant = quadrant,
                    roundNumber = roundNumber,
                    surveyDate = surveyDate,
                    corners = corners,
                )
            }
        }

        stationVisits.forEach { visit ->
            if (visit.roundNumber !in 1..3 || visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) {
                return@forEach
            }
            val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
            val date = visit.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val resolved = resolveStationVisitUtmAndQuadrant(visit) ?: return@forEach
            register(resolved.first, resolved.second, visit.roundNumber, date)
        }

        observations.forEach { obs ->
            if (obs.roundNumber !in 1..3) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            val date = if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            val resolved = resolveObservationStationUtmAndQuadrant(obs) ?: return@forEach
            register(resolved.first, resolved.second, obs.roundNumber, date)
        }

        return entries.values.toList()
    }

    /**
     * Berekent hoeveel kwadranten (`1..4`) van [utmCode] vanavond al afgewerkt zijn.
     */
    fun computeTonightQuadrantProgress(
        utmCode: String,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        todayNightDate: String,
    ): QuadrantProgressSummary {
        val normTarget = FieldMapHelpers.normalizeUtmDisplayCode(utmCode)
        if (normTarget.isEmpty()) return QuadrantProgressSummary("", emptyMap())
        val completed = LinkedHashMap<Int, Int>()

        stationVisits.forEach { visit ->
            if (visit.roundNumber !in 1..3 || visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) {
                return@forEach
            }
            val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
            val date = visit.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            if (date != todayNightDate) return@forEach
            val resolved = resolveStationVisitUtmAndQuadrant(visit) ?: return@forEach
            if (resolved.first == normTarget) {
                val existing = completed[resolved.second]
                if (existing == null || visit.roundNumber > existing) {
                    completed[resolved.second] = visit.roundNumber
                }
            }
        }

        observations.forEach { obs ->
            if (obs.roundNumber !in 1..3) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            if (refMillis <= 0L || SurveyNightClock.surveyNightDate(refMillis) != todayNightDate) {
                return@forEach
            }
            val resolved = resolveObservationStationUtmAndQuadrant(obs) ?: return@forEach
            if (resolved.first == normTarget) {
                val existing = completed[resolved.second]
                if (existing == null || obs.roundNumber > existing) {
                    completed[resolved.second] = obs.roundNumber
                }
            }
        }

        return QuadrantProgressSummary(normTarget, completed)
    }

    /**
     * 36dp hit-test voor waarnemingsmarkers op de kaart, conform `MapFragment.observationAtTap`.
     */
    fun hitTestObservation(
        tap: GeoCoordinate,
        observations: List<ObservationEntity>,
        visibleBounds: BoundingBoxData?,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        zoom: Double,
        hitRadiusDp: Double = HIT_RADIUS_DP,
    ): ObservationEntity? {
        if (!tap.isValid || observations.isEmpty()) return null
        val maxDistSq = hitRadiusDp * hitRadiusDp
        val bounds = visibleBounds?.takeIf {
            it.isValid &&
                viewportWidthDp > 32f &&
                viewportHeightDp > 32f &&
                (it.lonEast - it.lonWest) > 1e-7 &&
                (it.latNorth - it.latSouth) > 1e-7
        }
        val dpPerLon = if (bounds != null) viewportWidthDp.toDouble() / (bounds.lonEast - bounds.lonWest) else 0.0
        val mercSpan = if (bounds != null) mercatorY(bounds.latNorth) - mercatorY(bounds.latSouth) else 0.0
        val dpPerMercY = if (bounds != null && mercSpan > 1e-9) viewportHeightDp.toDouble() / mercSpan else 0.0
        val tapMercY = mercatorY(tap.latitude)
        val metersPerDpFallback = (156_543.033928 * cos(tap.latitude * PI / 180.0)) /
            2.0.pow(zoom.coerceIn(2.0, 20.0))

        var bestObs: ObservationEntity? = null
        var bestDistSq = maxDistSq
        observations.forEach { obs ->
            if (!FieldMapHelpers.hasValidCoordinates(obs)) return@forEach
            val distSq = if (bounds != null && dpPerMercY > 0.0) {
                val dx = (obs.longitude - tap.longitude) * dpPerLon
                val dy = (mercatorY(obs.latitude) - tapMercY) * dpPerMercY
                dx * dx + dy * dy
            } else {
                val meters = ObservationGeometryHelper.distanceMeters(
                    tap.latitude,
                    tap.longitude,
                    obs.latitude,
                    obs.longitude,
                )
                val dp = if (metersPerDpFallback > 1e-6) meters / metersPerDpFallback else Double.MAX_VALUE
                dp * dp
            }
            if (distSq <= bestDistSq) {
                bestDistSq = distSq
                bestObs = obs
            }
        }
        return bestObs
    }

    private fun resolveObservationStationUtmAndQuadrant(obs: ObservationEntity): Pair<String, Int>? {
        val stationCell = if (obs.hasObserverCoordinates &&
            FieldMapHelpers.hasValidStationCoordinates(obs.observerLatitude, obs.observerLongitude)
        ) {
            UtmUtil.cellFor(obs.observerLatitude, obs.observerLongitude)
        } else {
            null
        }
        val normUtm = FieldMapHelpers.normalizeUtmDisplayCode(
            stationCell?.hok ?: obs.stationUtmCode.ifBlank { obs.utmCode },
        )
        if (normUtm.isEmpty()) return null
        val quadRaw = stationCell?.kwadrant?.takeIf(String::isNotBlank)
            ?: obs.utmQuadrant.takeIf(String::isNotBlank)
            ?: if (FieldMapHelpers.hasValidCoordinates(obs)) {
                UtmUtil.cellFor(obs.latitude, obs.longitude)?.kwadrant
            } else {
                null
            }
        val quadrant = quadRaw?.trim()?.toIntOrNull()?.takeIf { it in 1..4 } ?: return null
        return normUtm to quadrant
    }

    private fun resolveStationVisitUtmAndQuadrant(visit: StationVisitEntity): Pair<String, Int>? {
        val fallbackCell = if (FieldMapHelpers.hasValidStationCoordinates(visit.latitude, visit.longitude)) {
            UtmUtil.cellFor(visit.latitude, visit.longitude)
        } else {
            null
        }
        val normUtm = FieldMapHelpers.normalizeUtmDisplayCode(
            visit.utmCode.ifBlank { fallbackCell?.hok.orEmpty() },
        )
        if (normUtm.isEmpty()) return null
        val quadrant = visit.quadrant.trim().toIntOrNull()?.takeIf { it in 1..4 }
            ?: fallbackCell?.kwadrant?.trim()?.toIntOrNull()?.takeIf { it in 1..4 }
            ?: return null
        return normUtm to quadrant
    }

    private fun resolveQuadrantCorners(utmCode: String): List<List<GeoCoordinate>>? {
        val key = FieldMapHelpers.normalizeUtmDisplayCode(utmCode)
        if (key.isEmpty()) return null
        quadrantCornersCache[key]?.let { return it }
        val block = UtmUtil.parseAssignedBlock(key) ?: return null
        return runCatching {
            AssignedRouteGeometry.fromCodes(setOf(block.code))
                .firstOrNull()
                ?.quadrantCorners
        }.getOrNull()?.also { corners ->
            quadrantCornersCache[key] = corners
        }
    }

    private fun mercatorY(latDeg: Double): Double {
        val clamped = latDeg.coerceIn(-85.05112878, 85.05112878)
        val rad = clamped * PI / 180.0
        return ln(tan(PI / 4.0 + rad / 2.0))
    }
}
