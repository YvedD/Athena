package be.npmiddenkust.athena.feature.coordinator

import be.npmiddenkust.athena.CoordinatorImportParser
import be.npmiddenkust.athena.ExchangeFilterEngine
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.data.CoordinatorDao
import be.npmiddenkust.athena.data.CoordinatorObservationEntity
import be.npmiddenkust.athena.data.CoordinatorSimultaneousLinkEntity
import be.npmiddenkust.athena.data.CoordinatorStationVisitEntity
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Multiplatform datalaag voor de Coördinator-Totaalkaart (`CoordinatorDao` + `SurveyDao` op [Dispatchers.IO]).
 */
internal class CoordinatorOverviewDataLoader(
    private val coordinatorDao: CoordinatorDao,
    private val surveyDao: SurveyDao,
    private val userProfileRepository: UserProfileRepository,
) {
    suspend fun loadDataset(): OverviewDataset = withContext(Dispatchers.IO) {
        val profile = userProfileRepository.read()
        val ownDisplayName = profile.fullName.trim().ifBlank { "Eigen telling" }
        val ownEmail = profile.email.trim()

        val submissions = coordinatorDao.getAllSubmissions()
        val coordObs = coordinatorDao.getAllCoordinatorObservations()
        val coordStations = coordinatorDao.getAllCoordinatorStationVisits()
        val coordLinks = coordinatorDao.getAllCoordinatorSimultaneousLinks()

        val localObs = surveyDao.getAllObservations()
        val localStations = surveyDao.getAllStationVisits()
        val localFieldVisits = surveyDao.getAllFieldSurveyVisits()
        val localRounds = surveyDao.getAllSurveyRounds()
        val localLinks = surveyDao.getAllSimultaneousLinks()

        val hasLocalData = localObs.isNotEmpty() || localStations.isNotEmpty()
        val observers = buildObserverMap(submissions, localObs, localStations, hasLocalData, ownDisplayName, ownEmail)

        val allObs = ArrayList<OverviewObservation>(coordObs.size + localObs.size)
        val allStations = ArrayList<OverviewStationVisit>(coordStations.size + localStations.size)
        val allLinks = ArrayList<OverviewSimultaneousLink>(coordLinks.size + localLinks.size)
        val years = linkedSetOf<Int>()
        val explicitGroups = HashSet<Pair<String, String>>()

        mapCoordinatorData(coordObs, coordStations, coordLinks, observers, allObs, allStations, allLinks, years, explicitGroups)
        if (hasLocalData) {
            mapLocalOwnData(
                observers.getValue(CoordinatorOverviewPalette.OWN_OBSERVER_KEY),
                localObs, localStations, localFieldVisits, localRounds, localLinks,
                allObs, allStations, allLinks, years, explicitGroups,
            )
        }
        appendFallbackSimultaneousLinks(allObs, explicitGroups, allLinks)

        OverviewDataset(observers, allObs, allStations, allLinks, years.sortedDescending(), hasLocalData)
    }

    private fun buildObserverMap(
        submissions: List<CoordinatorSubmissionEntity>,
        localObs: List<ObservationEntity>,
        localStations: List<StationVisitEntity>,
        hasLocalData: Boolean,
        ownDisplayName: String,
        ownEmail: String,
    ): LinkedHashMap<String, OverviewObserverInfo> {
        val palette = CoordinatorOverviewPalette.OBSERVER_COLORS
        val observers = LinkedHashMap<String, OverviewObserverInfo>()
        var nextIdx = 0
        if (hasLocalData) {
            val ownCodes = linkedSetOf<String>()
            localObs.forEach { o ->
                ExchangeFilterEngine.normalizeUtmDisplayCode(o.stationUtmCode.ifBlank { o.utmCode })
                    .takeIf(String::isNotEmpty)?.let(ownCodes::add)
            }
            localStations.forEach { v ->
                ExchangeFilterEngine.normalizeUtmDisplayCode(v.utmCode)
                    .takeIf(String::isNotEmpty)?.let(ownCodes::add)
            }
            observers[CoordinatorOverviewPalette.OWN_OBSERVER_KEY] = OverviewObserverInfo(
                CoordinatorOverviewPalette.OWN_OBSERVER_KEY, ownDisplayName, ownEmail, true, palette[0], ownCodes.sorted(),
            )
            nextIdx = 1
        }
        submissions
            .sortedWith(compareBy<CoordinatorSubmissionEntity>({ it.observerName.lowercase() }, { it.observerKey }))
            .forEach { sub ->
                val codes = CoordinatorImportParser.parseStringArrayJson(sub.countedUtmBlocksJson)
                    .map(ExchangeFilterEngine::normalizeUtmDisplayCode)
                    .filter(String::isNotEmpty).distinct().sorted()
                observers[sub.observerKey] = OverviewObserverInfo(
                    sub.observerKey, sub.observerName.trim().ifBlank { sub.observerKey },
                    sub.observerEmail.trim(), false, palette[nextIdx++ % palette.size], codes,
                )
            }
        return observers
    }

    private fun mapCoordinatorData(
        coordObs: List<CoordinatorObservationEntity>,
        coordStations: List<CoordinatorStationVisitEntity>,
        coordLinks: List<CoordinatorSimultaneousLinkEntity>,
        observers: Map<String, OverviewObserverInfo>,
        allObs: MutableList<OverviewObservation>,
        allStations: MutableList<OverviewStationVisit>,
        allLinks: MutableList<OverviewSimultaneousLink>,
        years: MutableSet<Int>,
        explicitGroups: MutableSet<Pair<String, String>>,
    ) {
        val fallbackColor = CoordinatorOverviewPalette.OBSERVER_COLORS[1]
        val lookup = HashMap<Pair<String, String>, OverviewObservation>()
        coordObs.forEach { e ->
            val info = observers[e.observerKey]
            val year = resolveYear(e.surveyYear, e.surveyDate, e.observedAtMillis).also { if (it > 0) years += it }
            val item = OverviewObservation(
                uniqueId = "coord:${e.id}", observerKey = e.observerKey,
                observerName = e.observerName.trim().ifBlank { info?.displayName ?: e.observerKey },
                observerEmail = info?.email.orEmpty(), isLocalOwn = false,
                colorArgb = info?.colorArgb ?: fallbackColor, surveyYear = year,
                surveyDate = e.surveyDate.trim().ifBlank {
                    if (e.observedAtMillis > 0L) SurveyNightClock.surveyNightDate(e.observedAtMillis) else ""
                },
                roundNumber = e.roundNumber, observationCode = e.observationCode.trim(),
                observationTime = e.observationTime.trim().ifBlank { formatTimeFromMillis(e.observedAtMillis) },
                observedAtMillis = e.observedAtMillis, species = e.species.trim().ifBlank { "Steenuil" },
                individualCount = e.individualCount.coerceAtLeast(1), behaviorType = e.behaviorType.trim(),
                observationType = e.observationType.trim(), simultaneous = e.simultaneous,
                simultaneousGroupId = e.simultaneousGroupId.trim(), triggerPhase = e.triggerPhase.trim(),
                responseLatencySeconds = e.responseLatencySeconds,
                hasCoordinates = e.hasCoordinates && ObservationGeometryHelper.isValidCoordinate(e.latitude, e.longitude),
                latitude = e.latitude, longitude = e.longitude,
                hasObserverCoordinates = e.hasObserverCoordinates &&
                    ObservationGeometryHelper.isValidCoordinate(e.observerLatitude, e.observerLongitude),
                observerLatitude = e.observerLatitude, observerLongitude = e.observerLongitude,
                utmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(e.utmCode),
                utmQuadrant = e.utmQuadrant.trim(),
                stationUtmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(e.stationUtmCode),
                headingDegrees = e.headingDegrees, distanceMeters = e.distanceMeters,
                hasDistance = e.hasDistance, directionAndDistance = e.directionAndDistance.trim(),
                temperatureC = e.temperatureC.trim(), precipitation = e.precipitation.trim(),
                cloudCover = e.cloudCover.trim(), wind = e.wind.trim(),
                windBeaufort = e.windBeaufort, windSpeedMs = e.windSpeedMs,
                moonPhase = e.moonPhase.trim(), notes = e.notes.trim(),
            )
            allObs += item
            lookup[e.observerKey to e.id] = item
            if (e.originalObservationId.isNotBlank()) lookup[e.observerKey to e.originalObservationId] = item
        }
        coordStations.forEach { e ->
            val info = observers[e.observerKey]
            val year = resolveYear(e.surveyYear, e.surveyDate, e.startedAtMillis).also { if (it > 0) years += it }
            allStations += OverviewStationVisit(
                "coord-sv:${e.id}", e.observerKey, e.observerName.trim().ifBlank { info?.displayName ?: e.observerKey },
                false, year, e.roundNumber, ExchangeFilterEngine.normalizeUtmDisplayCode(e.utmCode),
                e.quadrant.trim(), e.surveyDate.trim(), e.latitude, e.longitude, e.outcome.trim(),
            )
        }
        coordLinks.forEach { l ->
            val fromObs = lookup[l.observerKey to l.fromObservationId]
            val toObs = lookup[l.observerKey to l.toObservationId]
            appendLinkIfValid(
                l.observerKey, l.simultaneousGroupId.trim(),
                fromObs?.uniqueId ?: "coord:${l.fromObservationId}", toObs?.uniqueId ?: "coord:${l.toObservationId}",
                l.fromLatitude, l.fromLongitude, l.toLatitude, l.toLongitude,
                fromObs, toObs, l.distanceMeters, allLinks, explicitGroups,
            )
        }
    }

    private fun mapLocalOwnData(
        ownInfo: OverviewObserverInfo,
        localObs: List<ObservationEntity>,
        localStations: List<StationVisitEntity>,
        localFieldVisits: List<FieldSurveyVisitEntity>,
        localRounds: List<SurveyRoundEntity>,
        localLinks: List<SimultaneousLinkEntity>,
        allObs: MutableList<OverviewObservation>,
        allStations: MutableList<OverviewStationVisit>,
        allLinks: MutableList<OverviewSimultaneousLink>,
        years: MutableSet<Int>,
        explicitGroups: MutableSet<Pair<String, String>>,
    ) {
        val ownKey = CoordinatorOverviewPalette.OWN_OBSERVER_KEY
        val visitsById = localFieldVisits.associateBy { it.id }
        val roundsById = localRounds.associateBy { it.id }
        val lookup = HashMap<String, OverviewObservation>()
        localObs.forEach { e ->
            val fv = e.visitId?.let { visitsById[it] }
            val round = roundsById[e.roundId]
            val refMillis = e.observedAtMillis.takeIf { it > 0L } ?: e.createdAtMillis
            val date = fv?.surveyDate?.takeIf(String::isNotBlank)
                ?: if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else round?.surveyDate.orEmpty()
            val year = (fv?.surveyYear?.takeIf { it > 0 } ?: round?.surveyYear?.takeIf { it > 0 }
                ?: resolveYear(0, date, refMillis)).also { if (it > 0) years += it }
            val roundNum = e.roundNumber.takeIf { it > 0 } ?: fv?.roundNumber?.takeIf { it > 0 }
                ?: round?.roundNumber?.takeIf { it > 0 } ?: 0
            val item = OverviewObservation(
                uniqueId = "local:${e.id}", observerKey = ownKey, observerName = ownInfo.displayName,
                observerEmail = ownInfo.email, isLocalOwn = true, colorArgb = ownInfo.colorArgb,
                surveyYear = year, surveyDate = date, roundNumber = roundNum,
                observationCode = e.observationCode.trim(),
                observationTime = e.observationTime.trim().ifBlank { formatTimeFromMillis(refMillis) },
                observedAtMillis = refMillis, species = e.species.trim().ifBlank { "Steenuil" },
                individualCount = e.individualCount.coerceAtLeast(1), behaviorType = e.behaviorType.trim(),
                observationType = e.observationType.trim(), simultaneous = e.simultaneous,
                simultaneousGroupId = e.simultaneousGroupId.trim(), triggerPhase = e.triggerPhase.trim(),
                responseLatencySeconds = e.responseLatencySeconds,
                hasCoordinates = e.hasCoordinates && ObservationGeometryHelper.isValidCoordinate(e.latitude, e.longitude),
                latitude = e.latitude, longitude = e.longitude,
                hasObserverCoordinates = e.hasObserverCoordinates &&
                    ObservationGeometryHelper.isValidCoordinate(e.observerLatitude, e.observerLongitude),
                observerLatitude = e.observerLatitude, observerLongitude = e.observerLongitude,
                utmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(e.utmCode),
                utmQuadrant = e.utmQuadrant.trim(),
                stationUtmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(e.stationUtmCode.ifBlank { fv?.utmCode.orEmpty() }),
                headingDegrees = e.headingDegrees, distanceMeters = e.distanceMeters,
                hasDistance = e.hasDistance, directionAndDistance = e.directionAndDistance.trim(),
                temperatureC = e.temperatureC.trim(), precipitation = e.precipitation.trim(),
                cloudCover = e.cloudCover.trim(), wind = e.wind.trim(),
                windBeaufort = e.windBeaufort, windSpeedMs = e.windSpeedMs,
                moonPhase = e.moonPhase.trim(), notes = e.notes.trim(),
            )
            allObs += item
            lookup[e.id] = item
        }
        localStations.forEach { e ->
            val fv = e.visitId?.let { visitsById[it] }
            val date = e.surveyDate.trim().ifBlank { fv?.surveyDate.orEmpty() }
            val year = (e.surveyYear.takeIf { it > 0 } ?: fv?.surveyYear?.takeIf { it > 0 }
                ?: resolveYear(0, date, e.startedAtMillis)).also { if (it > 0) years += it }
            val roundNum = e.roundNumber.takeIf { it > 0 } ?: fv?.roundNumber?.takeIf { it > 0 } ?: 0
            allStations += OverviewStationVisit(
                "local-sv:${e.id}", ownKey, ownInfo.displayName, true, year, roundNum,
                ExchangeFilterEngine.normalizeUtmDisplayCode(e.utmCode.ifBlank { fv?.utmCode.orEmpty() }),
                e.quadrant.trim(), date, e.latitude, e.longitude, e.outcome.trim(),
            )
        }
        localLinks.forEach { l ->
            val fromObs = lookup[l.fromObservationId]
            val toObs = lookup[l.toObservationId]
            appendLinkIfValid(
                ownKey, l.simultaneousGroupId.trim(),
                fromObs?.uniqueId ?: "local:${l.fromObservationId}", toObs?.uniqueId ?: "local:${l.toObservationId}",
                l.fromLatitude, l.fromLongitude, l.toLatitude, l.toLongitude,
                fromObs, toObs, l.distanceMeters, allLinks, explicitGroups,
            )
        }
    }

    private fun appendLinkIfValid(
        observerKey: String, groupId: String, fromId: String, toId: String,
        rawFLat: Double, rawFLon: Double, rawTLat: Double, rawTLon: Double,
        fallbackFrom: OverviewObservation?, fallbackTo: OverviewObservation?, rawDist: Double,
        outLinks: MutableList<OverviewSimultaneousLink>, explicitGroups: MutableSet<Pair<String, String>>,
    ) {
        val fOk = ObservationGeometryHelper.isValidCoordinate(rawFLat, rawFLon)
        val tOk = ObservationGeometryHelper.isValidCoordinate(rawTLat, rawTLon)
        val fLat = if (fOk) rawFLat else fallbackFrom?.latitude ?: Double.NaN
        val fLon = if (fOk) rawFLon else fallbackFrom?.longitude ?: Double.NaN
        val tLat = if (tOk) rawTLat else fallbackTo?.latitude ?: Double.NaN
        val tLon = if (tOk) rawTLon else fallbackTo?.longitude ?: Double.NaN
        if (!ObservationGeometryHelper.isValidCoordinate(fLat, fLon) ||
            !ObservationGeometryHelper.isValidCoordinate(tLat, tLon)
        ) return
        val dist = if (rawDist.isFinite() && rawDist > 0.0) rawDist
        else ObservationGeometryHelper.distanceMeters(fLat, fLon, tLat, tLon)
        outLinks += OverviewSimultaneousLink(observerKey, groupId, fromId, toId, fLat, fLon, tLat, tLon, dist)
        if (groupId.isNotBlank()) explicitGroups += (observerKey to groupId)
    }

    private fun appendFallbackSimultaneousLinks(
        allObs: List<OverviewObservation>,
        explicitGroups: Set<Pair<String, String>>,
        allLinks: MutableList<OverviewSimultaneousLink>,
    ) {
        allObs.filter { it.simultaneous && it.simultaneousGroupId.isNotBlank() && it.hasCoordinates }
            .groupBy { it.observerKey to it.simultaneousGroupId }
            .forEach { (groupKey, members) ->
                if (groupKey in explicitGroups || members.size < 2) return@forEach
                val nodes = members.map { SimultaneousNode(it.uniqueId, it.latitude, it.longitude) }
                SimultaneousLinkBuilder.computeNearestEdges(nodes).forEach { e ->
                    allLinks += OverviewSimultaneousLink(
                        groupKey.first, groupKey.second, e.fromId, e.toId,
                        e.fromLatitude, e.fromLongitude, e.toLatitude, e.toLongitude, e.distanceMeters,
                    )
                }
            }
    }

    companion object {
        @OptIn(ExperimentalTime::class)
        fun resolveYear(explicitYear: Int, surveyDate: String, timestampMillis: Long): Int {
            if (explicitYear in 2000..2100) return explicitYear
            val trimmed = surveyDate.trim()
            if (trimmed.length >= 4) {
                trimmed.substring(0, 4).toIntOrNull()?.takeIf { it in 2000..2100 }?.let { return it }
            }
            if (timestampMillis > 0L) {
                return runCatching {
                    Instant.fromEpochMilliseconds(timestampMillis)
                        .toLocalDateTime(TimeZone.currentSystemDefault()).year
                }.getOrDefault(0)
            }
            return 0
        }

        @OptIn(ExperimentalTime::class)
        fun formatTimeFromMillis(millis: Long): String {
            if (millis <= 0L) return ""
            return runCatching {
                val ldt = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())
                "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
            }.getOrDefault("")
        }
    }
}
