package be.npmiddenkust.athena.data

import be.npmiddenkust.athena.UtmUtil

/**
 * Centraal anker- en hergebruikmechanisme voor vaste afspeelpunten (standplaatsen).
 *
 * - Binnen [ANCHOR_RADIUS_METERS] (75 m) van een eerder gekend afspeelpunt wordt
 *   automatisch het oudste/vaste afspeelpunt hergebruikt zodat GPS-drift geen dubbele
 *   standplaats-vinkjes of verschoven waarnemingspijlen veroorzaakt.
 * - Buiten die straal, maar binnen een `(UTM-hok, kwadrant)` waar al een regulier
 *   afspeelpunt gekend is, signaleert [ProtocolStartResolution.OutsideRegularStation]
 *   dat eerst om bevestiging moet worden gevraagd alvorens een nieuw afspeelpunt te maken.
 */
object StationAnchorResolver {

    const val ANCHOR_RADIUS_METERS: Double = 75.0

    data class StationCandidate(
        val latitude: Double,
        val longitude: Double,
        val utmCode: String = "",
        val quadrant: String = "",
        val timestampMillis: Long = 0L,
        val isFromStationVisit: Boolean = false,
        val isPlannedStation: Boolean = false,
        val isInProgress: Boolean = false,
        val sourceId: String = ""
    )

    data class CanonicalStation(
        val latitude: Double,
        val longitude: Double,
        val utmCode: String,
        val quadrant: String,
        val timestampMillis: Long,
        val isPlannedStation: Boolean = false
    )

    sealed class ProtocolStartResolution {
        /** Gebruiker bevindt zich binnen [ANCHOR_RADIUS_METERS] van een eerder gekend afspeelpunt. */
        data class ReuseExisting(
            val anchor: CanonicalStation,
            val distanceMeters: Double
        ) : ProtocolStartResolution()

        /**
         * Gebruiker bevindt zich buiten [ANCHOR_RADIUS_METERS], maar er bestaat al een regulier
         * afspeelpunt in hetzelfde `(utmCode, quadrant)`. Vraag bevestiging aan de gebruiker.
         */
        data class OutsideRegularStation(
            val regularAnchor: CanonicalStation,
            val distanceMeters: Double
        ) : ProtocolStartResolution()

        /** Nog geen gekend afspeelpunt in de buurt of in dit kwadrant: start direct. */
        data object NewStation : ProtocolStartResolution()
    }

    class StationIndex(val stations: List<CanonicalStation>) {

        fun findNearestWithinRadius(
            latitude: Double,
            longitude: Double,
            radiusMeters: Double = ANCHOR_RADIUS_METERS
        ): Pair<CanonicalStation, Double>? {
            if (!isValidNonZeroCoordinate(latitude, longitude)) return null
            var best: CanonicalStation? = null
            var bestDistance = Double.MAX_VALUE
            stations.forEach { station ->
                val dist = ObservationGeometryHelper.distanceMeters(
                    station.latitude,
                    station.longitude,
                    latitude,
                    longitude
                )
                if (dist <= radiusMeters && dist < bestDistance) {
                    best = station
                    bestDistance = dist
                }
            }
            return best?.let { it to bestDistance }
        }

        fun findNearestInQuadrant(
            latitude: Double,
            longitude: Double,
            utmCode: String,
            quadrant: String
        ): Pair<CanonicalStation, Double>? {
            if (!isValidNonZeroCoordinate(latitude, longitude)) return null
            val normUtm = normalizeUtm(utmCode)
            val normQuad = normalizeQuadrant(quadrant)
            if (normUtm.isEmpty() || normQuad.isEmpty()) return null
            var best: CanonicalStation? = null
            var bestDistance = Double.MAX_VALUE
            stations.forEach { station ->
                if (station.utmCode == normUtm && station.quadrant == normQuad) {
                    val dist = ObservationGeometryHelper.distanceMeters(
                        station.latitude,
                        station.longitude,
                        latitude,
                        longitude
                    )
                    if (dist < bestDistance) {
                        best = station
                        bestDistance = dist
                    }
                }
            }
            return best?.let { it to bestDistance }
        }

        fun snapStation(
            latitude: Double,
            longitude: Double,
            radiusMeters: Double = ANCHOR_RADIUS_METERS
        ): CanonicalStation? = findNearestWithinRadius(latitude, longitude, radiusMeters)?.first
    }

    fun isValidNonZeroCoordinate(latitude: Double, longitude: Double): Boolean =
        ObservationGeometryHelper.isValidCoordinate(latitude, longitude) &&
            !(latitude == 0.0 && longitude == 0.0)

    fun normalizeUtm(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return UtmUtil.parseAssignedBlock(trimmed)?.displayCode
            ?: trimmed.uppercase().filterNot(Char::isWhitespace)
    }

    fun normalizeQuadrant(raw: String): String =
        raw.trim().toIntOrNull()?.takeIf { it in 1..4 }?.toString().orEmpty()

    fun buildIndex(
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        plannedStations: List<PlannedStationEntity> = emptyList(),
        excludeStationVisitId: String? = null,
        excludeObservationId: String? = null,
        radiusMeters: Double = ANCHOR_RADIUS_METERS
    ): StationIndex {
        val candidates = ArrayList<StationCandidate>(
            stationVisits.size + observations.size + plannedStations.size
        )
        stationVisits.forEach { visit ->
            if (visit.id == excludeStationVisitId) return@forEach
            if (!isValidNonZeroCoordinate(visit.latitude, visit.longitude)) return@forEach
            val ts = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
            candidates += StationCandidate(
                latitude = visit.latitude,
                longitude = visit.longitude,
                utmCode = visit.utmCode,
                quadrant = visit.quadrant,
                timestampMillis = ts,
                isFromStationVisit = true,
                isPlannedStation = false,
                isInProgress = visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS,
                sourceId = visit.id
            )
        }
        plannedStations.forEach { planned ->
            if (!isValidNonZeroCoordinate(planned.latitude, planned.longitude)) return@forEach
            val ts = planned.updatedAtMillis.takeIf { it > 0L } ?: planned.createdAtMillis
            candidates += StationCandidate(
                latitude = planned.latitude,
                longitude = planned.longitude,
                utmCode = planned.utmCode,
                quadrant = planned.quadrant,
                timestampMillis = ts,
                isFromStationVisit = false,
                isPlannedStation = true,
                isInProgress = false,
                sourceId = planned.id
            )
        }
        observations.forEach { obs ->
            if (obs.id == excludeObservationId) return@forEach
            if (!obs.hasObserverCoordinates) return@forEach
            if (!isValidNonZeroCoordinate(obs.observerLatitude, obs.observerLongitude)) return@forEach
            val ts = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            candidates += StationCandidate(
                latitude = obs.observerLatitude,
                longitude = obs.observerLongitude,
                utmCode = obs.stationUtmCode.ifBlank { obs.utmCode },
                quadrant = "",
                timestampMillis = ts,
                isFromStationVisit = false,
                isPlannedStation = false,
                isInProgress = false,
                sourceId = obs.id
            )
        }
        return buildIndexFromCandidates(candidates, radiusMeters)
    }

    fun buildIndexFromCandidates(
        candidates: List<StationCandidate>,
        radiusMeters: Double = ANCHOR_RADIUS_METERS
    ): StationIndex {
        if (candidates.isEmpty()) return StationIndex(emptyList())

        val sorted = candidates
            .filter { isValidNonZeroCoordinate(it.latitude, it.longitude) }
            .sortedWith(
                compareBy<StationCandidate>(
                    { candidate ->
                        when {
                            candidate.isFromStationVisit && !candidate.isInProgress -> 0
                            candidate.isPlannedStation -> 1
                            candidate.isFromStationVisit -> 2
                            else -> 3
                        }
                    },
                    { if (it.timestampMillis > 0L) it.timestampMillis else Long.MAX_VALUE },
                    { it.sourceId }
                )
            )

        val canonical = ArrayList<CanonicalStation>()
        sorted.forEach { candidate ->
            val alreadyCovered = canonical.any { existing ->
                ObservationGeometryHelper.distanceMeters(
                    existing.latitude,
                    existing.longitude,
                    candidate.latitude,
                    candidate.longitude
                ) <= radiusMeters
            }
            if (!alreadyCovered) {
                var normUtm = normalizeUtm(candidate.utmCode)
                var normQuad = normalizeQuadrant(candidate.quadrant)
                if (normUtm.isEmpty() || normQuad.isEmpty()) {
                    val cell = UtmUtil.cellFor(candidate.latitude, candidate.longitude)
                    if (normUtm.isEmpty()) normUtm = normalizeUtm(cell?.hok.orEmpty())
                    if (normQuad.isEmpty()) normQuad = normalizeQuadrant(cell?.kwadrant.orEmpty())
                }
                canonical += CanonicalStation(
                    latitude = candidate.latitude,
                    longitude = candidate.longitude,
                    utmCode = normUtm,
                    quadrant = normQuad,
                    timestampMillis = candidate.timestampMillis,
                    isPlannedStation = candidate.isPlannedStation
                )
            }
        }
        return StationIndex(canonical)
    }

    fun resolveForProtocolStart(
        currentLatitude: Double,
        currentLongitude: Double,
        utmCode: String,
        quadrant: String,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        plannedStations: List<PlannedStationEntity> = emptyList(),
        radiusMeters: Double = ANCHOR_RADIUS_METERS
    ): ProtocolStartResolution {
        if (!isValidNonZeroCoordinate(currentLatitude, currentLongitude)) {
            return ProtocolStartResolution.NewStation
        }
        val index = buildIndex(
            stationVisits = stationVisits,
            observations = observations,
            plannedStations = plannedStations,
            radiusMeters = radiusMeters
        )
        val withinRadius = index.findNearestWithinRadius(
            latitude = currentLatitude,
            longitude = currentLongitude,
            radiusMeters = radiusMeters
        )
        if (withinRadius != null) {
            return ProtocolStartResolution.ReuseExisting(
                anchor = withinRadius.first,
                distanceMeters = withinRadius.second
            )
        }
        val inSameQuadrant = index.findNearestInQuadrant(
            latitude = currentLatitude,
            longitude = currentLongitude,
            utmCode = utmCode,
            quadrant = quadrant
        )
        if (inSameQuadrant != null) {
            return ProtocolStartResolution.OutsideRegularStation(
                regularAnchor = inSameQuadrant.first,
                distanceMeters = inSameQuadrant.second
            )
        }
        return ProtocolStartResolution.NewStation
    }
}
