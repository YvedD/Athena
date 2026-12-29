package be.npmiddenkust.athena.feature.coordinator

import be.npmiddenkust.athena.AssignedBlockGeometry
import be.npmiddenkust.athena.AssignedRouteGeometry
import be.npmiddenkust.athena.ExchangeFilterEngine
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.map.BoundingBoxData

/**
 * Pure filter- en aggregatieberekeningen voor de Coördinator-Totaalkaart (uitgevoerd op `Dispatchers.Default`):
 * station-deduplicatie binnen 75 m, peilingspijlen, simultane koppelingen en UTM-hokstatistieken.
 */
internal object CoordinatorOverviewStateBuilder {

    fun computeRenderedState(
        data: OverviewDataset,
        yearFilter: Int?,
        observerFilter: String?,
        roundFilter: Int?,
        includeOwn: Boolean,
        utmGeometryCache: MutableMap<String, AssignedBlockGeometry>,
    ): RenderedOverviewState {
        fun observerAllowed(observerKey: String, isLocalOwn: Boolean): Boolean {
            if (isLocalOwn && !includeOwn) return false
            if (observerFilter != null && observerKey != observerFilter) return false
            return true
        }

        val filteredObservations = data.observations.filter { obs ->
            observerAllowed(obs.observerKey, obs.isLocalOwn) &&
                (yearFilter == null || obs.surveyYear == yearFilter) &&
                (roundFilter == null || obs.roundNumber == roundFilter)
        }
        val filteredStations = data.stationVisits.filter { visit ->
            observerAllowed(visit.observerKey, visit.isLocalOwn) &&
                (yearFilter == null || visit.surveyYear == yearFilter) &&
                (roundFilter == null || visit.roundNumber == roundFilter)
        }
        val visibleObsById = filteredObservations.associateBy { it.uniqueId }
        val markers = filteredObservations
            .filter { it.hasCoordinates }
            .map { RenderedMarker(it, GeoCoordinate(it.latitude, it.longitude)) }

        // Gecanoniseerde standplaatsen binnen 75 m zodat alle pijlen exact in één vinkje samenkomen
        val stationCandidates = ArrayList<StationAnchorResolver.StationCandidate>(
            filteredStations.size + filteredObservations.size,
        )
        filteredStations.forEach { visit ->
            if (!StationAnchorResolver.isValidNonZeroCoordinate(visit.latitude, visit.longitude)) return@forEach
            stationCandidates += StationAnchorResolver.StationCandidate(
                latitude = visit.latitude,
                longitude = visit.longitude,
                utmCode = visit.utmCode,
                quadrant = visit.quadrant,
                timestampMillis = 0L,
                isFromStationVisit = true,
                isInProgress = visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS,
                sourceId = visit.uniqueId,
            )
        }
        val visitOnlyIndex = StationAnchorResolver.buildIndexFromCandidates(
            candidates = stationCandidates,
            radiusMeters = StationAnchorResolver.ANCHOR_RADIUS_METERS,
        )
        filteredObservations.forEach { obs ->
            if (!obs.hasObserverCoordinates) return@forEach
            if (!StationAnchorResolver.isValidNonZeroCoordinate(obs.observerLatitude, obs.observerLongitude)) {
                return@forEach
            }
            stationCandidates += StationAnchorResolver.StationCandidate(
                latitude = obs.observerLatitude,
                longitude = obs.observerLongitude,
                utmCode = obs.stationUtmCode.ifBlank { obs.utmCode },
                quadrant = "",
                timestampMillis = obs.observedAtMillis,
                isFromStationVisit = false,
                isInProgress = false,
                sourceId = obs.uniqueId,
            )
        }
        val stationIndex = StationAnchorResolver.buildIndexFromCandidates(
            candidates = stationCandidates,
            radiusMeters = StationAnchorResolver.ANCHOR_RADIUS_METERS,
        )
        val stationPoints = stationIndex.stations.map { GeoCoordinate(it.latitude, it.longitude) }

        val stationUtmCounts = HashMap<String, Int>()
        val stationNullCounts = HashMap<String, Int>()
        val utmRounds = HashMap<String, MutableSet<Int>>()
        val utmYears = HashMap<String, MutableSet<Int>>()
        val utmObservers = HashMap<String, MutableSet<String>>()
        val utmObsCounts = HashMap<String, Int>()
        val utmIndividuals = HashMap<String, Int>()
        val utmSpecies = HashMap<String, MutableSet<String>>()
        val utmQuadrantRounds = HashMap<String, MutableMap<Int, Int>>()
        val countedUtmCodes = LinkedHashSet<String>()

        fun recordCompletedQuadrant(utmCode: String, quadrantRaw: String, roundNumber: Int) {
            val q = quadrantRaw.trim().toIntOrNull()?.takeIf { it in 1..4 } ?: return
            val map = utmQuadrantRounds.getOrPut(utmCode) { linkedMapOf() }
            val resolvedRound = roundNumber.takeIf { it in 1..3 } ?: 1
            val existing = map[q]
            if (existing == null || resolvedRound > existing) map[q] = resolvedRound
        }

        filteredStations.forEach { visit ->
            val fallbackCell = if (ObservationGeometryHelper.isValidCoordinate(visit.latitude, visit.longitude)) {
                UtmUtil.cellFor(visit.latitude, visit.longitude)
            } else null
            val code = visit.utmCode.ifBlank { fallbackCell?.hok.orEmpty() }
            if (code.isNotEmpty()) {
                countedUtmCodes += code
                stationUtmCounts[code] = (stationUtmCounts[code] ?: 0) + 1
                if (visit.outcome == StationVisitEntity.OUTCOME_NO_RESPONSE) {
                    stationNullCounts[code] = (stationNullCounts[code] ?: 0) + 1
                }
                if (visit.roundNumber > 0) utmRounds.getOrPut(code) { linkedSetOf() } += visit.roundNumber
                if (visit.outcome != StationVisitEntity.OUTCOME_IN_PROGRESS) {
                    val quad = visit.quadrant.ifBlank { fallbackCell?.kwadrant.orEmpty() }
                    recordCompletedQuadrant(code, quad, visit.roundNumber)
                }
                if (visit.surveyYear > 0) utmYears.getOrPut(code) { linkedSetOf() } += visit.surveyYear
                if (visit.observerName.isNotBlank()) utmObservers.getOrPut(code) { linkedSetOf() } += visit.observerName
            }
        }

        val countedFallbackAnchors = HashSet<StationAnchorResolver.CanonicalStation>()
        val bearingArrows = ArrayList<BearingArrow>()
        filteredObservations.forEach { obs ->
            val obsStationCell = if (obs.hasObserverCoordinates) {
                UtmUtil.cellFor(obs.observerLatitude, obs.observerLongitude)
            } else null
            val snappedAnchor = if (obs.hasObserverCoordinates) {
                stationIndex.snapStation(obs.observerLatitude, obs.observerLongitude)
            } else null

            if (obs.hasObserverCoordinates && snappedAnchor != null) {
                val coveredByVisit = visitOnlyIndex.snapStation(obs.observerLatitude, obs.observerLongitude) != null
                if (!coveredByVisit && countedFallbackAnchors.add(snappedAnchor)) {
                    val fallbackUtm = obs.stationUtmCode.ifBlank { obsStationCell?.hok.orEmpty() }
                    if (fallbackUtm.isNotEmpty()) {
                        stationUtmCounts[fallbackUtm] = (stationUtmCounts[fallbackUtm] ?: 0) + 1
                    }
                }
            }
            if (obs.hasObserverCoordinates && obs.hasCoordinates) {
                val origin = snappedAnchor?.let { GeoCoordinate(it.latitude, it.longitude) }
                    ?: GeoCoordinate(obs.observerLatitude, obs.observerLongitude)
                if (ObservationGeometryHelper.distanceMeters(
                        origin.latitude, origin.longitude, obs.latitude, obs.longitude,
                    ) >= 1.0
                ) {
                    bearingArrows += BearingArrow(from = origin, to = GeoCoordinate(obs.latitude, obs.longitude))
                }
            }

            val primaryUtm = obs.stationUtmCode.ifBlank {
                obs.utmCode.ifBlank {
                    if (obs.hasCoordinates) UtmUtil.cellFor(obs.latitude, obs.longitude)?.hok.orEmpty() else ""
                }
            }
            if (primaryUtm.isNotEmpty()) {
                countedUtmCodes += primaryUtm
                utmObsCounts[primaryUtm] = (utmObsCounts[primaryUtm] ?: 0) + 1
                utmIndividuals[primaryUtm] = (utmIndividuals[primaryUtm] ?: 0) + obs.individualCount
                if (obs.roundNumber > 0) utmRounds.getOrPut(primaryUtm) { linkedSetOf() } += obs.roundNumber
                val obsQuad = obsStationCell?.kwadrant?.takeIf(String::isNotBlank)
                    ?: obs.utmQuadrant.takeIf(String::isNotBlank)
                    ?: if (obs.hasCoordinates) UtmUtil.cellFor(obs.latitude, obs.longitude)?.kwadrant.orEmpty() else ""
                recordCompletedQuadrant(primaryUtm, obsQuad, obs.roundNumber)
                if (obs.surveyYear > 0) utmYears.getOrPut(primaryUtm) { linkedSetOf() } += obs.surveyYear
                if (obs.observerName.isNotBlank()) utmObservers.getOrPut(primaryUtm) { linkedSetOf() } += obs.observerName
                if (obs.species.isNotBlank()) utmSpecies.getOrPut(primaryUtm) { linkedSetOf() } += obs.species
            }
        }

        if (yearFilter == null && roundFilter == null) {
            data.observers.values.forEach { observer ->
                if (!observerAllowed(observer.observerKey, observer.isLocalOwn)) return@forEach
                observer.countedUtmCodes.forEach { code ->
                    if (code.isNotEmpty()) {
                        countedUtmCodes += code
                        utmObservers.getOrPut(code) { linkedSetOf() } += observer.displayName
                    }
                }
            }
        }

        val simultaneousArrows = ArrayList<SimultaneousArrow>()
        val partnersByObsId = HashMap<String, MutableList<SimultaneousPartnerInfo>>()
        val seenLinkPairs = HashSet<String>()
        data.simultaneousLinks.forEach { link ->
            val fromObs = visibleObsById[link.fromObsUniqueId] ?: return@forEach
            val toObs = visibleObsById[link.toObsUniqueId] ?: return@forEach
            val key = if (fromObs.uniqueId <= toObs.uniqueId) "${fromObs.uniqueId}|${toObs.uniqueId}"
            else "${toObs.uniqueId}|${fromObs.uniqueId}"
            if (!seenLinkPairs.add(key)) return@forEach
            val fLat = if (fromObs.hasCoordinates) fromObs.latitude else link.fromLat
            val fLon = if (fromObs.hasCoordinates) fromObs.longitude else link.fromLon
            val tLat = if (toObs.hasCoordinates) toObs.latitude else link.toLat
            val tLon = if (toObs.hasCoordinates) toObs.longitude else link.toLon
            if (!ObservationGeometryHelper.isValidCoordinate(fLat, fLon) ||
                !ObservationGeometryHelper.isValidCoordinate(tLat, tLon)
            ) return@forEach
            val dist = if (link.distanceMeters.isFinite() && link.distanceMeters > 0.0) link.distanceMeters
            else ObservationGeometryHelper.distanceMeters(fLat, fLon, tLat, tLon)
            simultaneousArrows += SimultaneousArrow(GeoCoordinate(fLat, fLon), GeoCoordinate(tLat, tLon), dist)
            partnersByObsId.getOrPut(fromObs.uniqueId) { mutableListOf() } +=
                SimultaneousPartnerInfo(toObs.observationCode.ifBlank { "?" }, toObs.species, dist)
            partnersByObsId.getOrPut(toObs.uniqueId) { mutableListOf() } +=
                SimultaneousPartnerInfo(fromObs.observationCode.ifBlank { "?" }, fromObs.species, dist)
        }
        val sortedPartners = partnersByObsId.mapValues { (_, list) ->
            list.sortedWith(compareBy({ it.distanceMeters }, { it.partnerCode }))
        }

        val renderedBlocks = countedUtmCodes.sorted().mapNotNull { utmCode ->
            val geometry = resolveUtmBlockGeometry(utmCode, utmGeometryCache) ?: return@mapNotNull null
            if (geometry.corners.size < 4) return@mapNotNull null
            val completedQuads = utmQuadrantRounds[utmCode]?.entries?.sortedBy { it.key }?.mapNotNull { (q, r) ->
                geometry.quadrantCorners.getOrNull(q - 1)?.let { RenderedQuadrantOverlay(q, r, it) }
            }.orEmpty()
            val obsCount = utmObsCounts[utmCode] ?: 0
            RenderedUtmBlock(
                utmCode = geometry.block.displayCode,
                corners = geometry.corners,
                center = GeoCoordinate(
                    geometry.corners.sumOf { it.latitude } / geometry.corners.size,
                    geometry.corners.sumOf { it.longitude } / geometry.corners.size,
                ),
                hasObservations = obsCount > 0,
                observationCount = obsCount,
                totalIndividuals = utmIndividuals[utmCode] ?: 0,
                stationVisitCount = stationUtmCounts[utmCode] ?: 0,
                nullVisitCount = stationNullCounts[utmCode] ?: 0,
                rounds = utmRounds[utmCode]?.sorted().orEmpty(),
                years = utmYears[utmCode]?.sortedDescending().orEmpty(),
                observerNames = utmObservers[utmCode]?.sorted().orEmpty(),
                speciesList = utmSpecies[utmCode]?.sorted().orEmpty(),
                completedQuadrants = completedQuads,
            )
        }

        val allPoints = buildList(renderedBlocks.size * 4 + stationPoints.size + markers.size) {
            renderedBlocks.forEach { addAll(it.corners) }
            addAll(stationPoints)
            markers.forEach { add(it.position) }
        }
        val activeObserverKeys = LinkedHashSet<String>()
        filteredObservations.forEach { activeObserverKeys += it.observerKey }
        filteredStations.forEach { activeObserverKeys += it.observerKey }
        if (yearFilter == null && roundFilter == null) {
            data.observers.values.forEach { obs ->
                if (observerAllowed(obs.observerKey, obs.isLocalOwn) && obs.countedUtmCodes.isNotEmpty()) {
                    activeObserverKeys += obs.observerKey
                }
            }
        }

        return RenderedOverviewState(
            blocks = renderedBlocks,
            stations = stationPoints,
            bearingArrows = bearingArrows,
            simultaneousArrows = simultaneousArrows,
            markers = markers,
            simultaneousPartnersByObsId = sortedPartners,
            boundingBox = computeBoundingBox(allPoints),
            countedBlockCount = renderedBlocks.size,
            filteredObservationCount = filteredObservations.size,
            totalIndividuals = filteredObservations.sumOf { it.individualCount.coerceAtLeast(1) },
            activeObserverCount = activeObserverKeys.size,
        )
    }

    private fun resolveUtmBlockGeometry(
        utmCode: String,
        cache: MutableMap<String, AssignedBlockGeometry>,
    ): AssignedBlockGeometry? {
        val normalized = ExchangeFilterEngine.normalizeUtmDisplayCode(utmCode)
        if (normalized.isEmpty()) return null
        cache[normalized]?.let { return it }
        return runCatching { AssignedRouteGeometry.fromCodes(setOf(normalized)).firstOrNull() }
            .getOrNull()
            ?.also { cache[normalized] = it }
    }

    private fun computeBoundingBox(points: List<GeoCoordinate>): BoundingBoxData? {
        if (points.isEmpty()) return null
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (p in points) {
            if (!p.isValid) continue
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLon) minLon = p.longitude
            if (p.longitude > maxLon) maxLon = p.longitude
        }
        if (!minLat.isFinite() || !maxLat.isFinite() || !minLon.isFinite() || !maxLon.isFinite()) return null
        return BoundingBoxData(latNorth = maxLat, lonEast = maxLon, latSouth = minLat, lonWest = minLon)
    }
}
