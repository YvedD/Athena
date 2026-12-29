package be.npmiddenkust.athena.feature.reposition

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Laadt gerelateerde waarnemingen/standplaatsen voor [RepositionViewModel] en voert de atomaire
 * Room-opslag (inclusief herberekening van peiling, afstand, UTM en simultaanpijlen) uit.
 */
@OptIn(ExperimentalTime::class)
internal class RepositionRepository(
    private val surveyDao: SurveyDao,
    private val observationBatchRepository: ObservationBatchRepository,
) {
    suspend fun load(
        mode: RepositionMode,
        observationId: String,
        stationVisitId: String,
    ): LoadedRepositionData? = when (mode) {
        RepositionMode.OWLS -> loadForOwls(observationId)
        RepositionMode.STATION -> if (observationId.isNotEmpty()) {
            loadStationForObservation(observationId)
        } else {
            loadStationForVisit(stationVisitId)
        }
    }

    private suspend fun loadForOwls(observationId: String): LoadedRepositionData? {
        val primary = surveyDao.findObservation(observationId) ?: return null
        val visitId = primary.visitId?.takeIf(String::isNotBlank)
        val fieldVisit = visitId?.let { surveyDao.findFieldSurveyVisitById(it) }
        val sameVisitObs = visitId?.let { surveyDao.getObservationsForVisit(it) }.orEmpty()
        val sameGroupObs = primary.simultaneousGroupId
            .takeIf(String::isNotBlank)
            ?.let { surveyDao.getObservationsInSimultaneousGroup(it) }
            .orEmpty()
        val refMillis = primary.observedAtMillis.takeIf { it > 0L }
            ?: primary.createdAtMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()
        val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
        val sameStationNightObs = observationBatchRepository
            .recentNightObservations(surveyDate, excludeObservationId = primary.id)
            .filter { candidate -> matchesSameStation(primary, candidate) }

        val allRelated = (listOf(primary) + sameVisitObs + sameGroupObs + sameStationNightObs)
            .distinctBy { it.id }
            .sortedWith(
                compareBy<ObservationEntity>(
                    { it.observationCode.trim().ifBlank { "ZZZ" } },
                    { it.createdAtMillis },
                ),
            )

        val visitStations = visitId?.let { surveyDao.getStationVisitsForVisit(it) }.orEmpty()
        val fallbackStation = resolveStationPointFromObservation(primary)
            ?: allRelated.firstNotNullOfOrNull(::resolveStationPointFromObservation)
            ?: resolveStationPointFromFieldVisit(fieldVisit)
            ?: visitStations.firstNotNullOfOrNull(::resolveStationPointFromStationVisit)

        val owlItems = allRelated.map { obs ->
            val targetPoint = resolveTargetPoint(obs)
            EditableOwl(
                entity = obs,
                originalPos = targetPoint,
                observerPos = resolveStationPointFromObservation(obs) ?: fallbackStation,
                currentPos = targetPoint,
            )
        }
        return LoadedRepositionData(
            primaryObservation = primary,
            primaryStationVisit = null,
            linkedFieldVisit = fieldVisit,
            matchedStationVisits = visitStations,
            owls = owlItems,
            initialStationPos = fallbackStation,
        )
    }

    private suspend fun loadStationForObservation(observationId: String): LoadedRepositionData? {
        val primary = surveyDao.findObservation(observationId) ?: return null
        val visitId = primary.visitId?.takeIf(String::isNotBlank)
        val fieldVisit = visitId?.let { surveyDao.findFieldSurveyVisitById(it) }
        val allVisitObs = visitId?.let { surveyDao.getObservationsForVisit(it) }
            .orEmpty()
            .ifEmpty { listOf(primary) }
        val allVisitStations = visitId?.let { surveyDao.getStationVisitsForVisit(it) }.orEmpty()

        val anchorPos = resolveStationPointFromObservation(primary)
            ?: resolveStationPointFromFieldVisit(fieldVisit)
            ?: allVisitStations.firstNotNullOfOrNull(::resolveStationPointFromStationVisit)

        val matchedStations = when {
            allVisitStations.size <= 1 -> allVisitStations
            anchorPos != null -> allVisitStations.filter { sv ->
                val pt = resolveStationPointFromStationVisit(sv)
                pt != null && ObservationGeometryHelper.distanceMeters(
                    anchorPos.latitude,
                    anchorPos.longitude,
                    pt.latitude,
                    pt.longitude,
                ) <= REPOSITION_STATION_PROXIMITY_METERS
            }
            else -> emptyList()
        }

        val stationObs = (listOf(primary) + allVisitObs)
            .distinctBy { it.id }
            .filter { obs ->
                obs.id == primary.id ||
                    allVisitStations.size <= 1 ||
                    !obs.hasObserverCoordinates ||
                    (anchorPos != null && isWithinStationProximity(obs, anchorPos))
            }
            .sortedWith(
                compareBy<ObservationEntity>(
                    { it.observationCode.trim().ifBlank { "ZZZ" } },
                    { it.createdAtMillis },
                ),
            )

        val owlItems = stationObs.map { obs ->
            val target = resolveTargetPoint(obs)
            EditableOwl(
                entity = obs,
                originalPos = target,
                observerPos = anchorPos,
                currentPos = target,
            )
        }
        return LoadedRepositionData(
            primaryObservation = primary,
            primaryStationVisit = null,
            linkedFieldVisit = fieldVisit,
            matchedStationVisits = matchedStations,
            owls = owlItems,
            initialStationPos = anchorPos,
        )
    }

    private suspend fun loadStationForVisit(stationVisitId: String): LoadedRepositionData? {
        val primaryStation = surveyDao.findStationVisit(stationVisitId) ?: return null
        val visitId = primaryStation.visitId?.takeIf(String::isNotBlank)
        val fieldVisit = visitId?.let { surveyDao.findFieldSurveyVisitById(it) }
        val allVisitObs = visitId?.let { surveyDao.getObservationsForVisit(it) }.orEmpty()
        val allVisitStations = visitId?.let { surveyDao.getStationVisitsForVisit(it) }
            .orEmpty()
            .ifEmpty { listOf(primaryStation) }

        val anchorPos = resolveStationPointFromStationVisit(primaryStation)
            ?: resolveStationPointFromFieldVisit(fieldVisit)

        val stationObs = allVisitObs
            .filter { obs ->
                allVisitStations.size <= 1 ||
                    !obs.hasObserverCoordinates ||
                    (anchorPos != null && isWithinStationProximity(obs, anchorPos))
            }
            .sortedWith(
                compareBy<ObservationEntity>(
                    { it.observationCode.trim().ifBlank { "ZZZ" } },
                    { it.createdAtMillis },
                ),
            )

        val owlItems = stationObs.map { obs ->
            val target = resolveTargetPoint(obs)
            EditableOwl(
                entity = obs,
                originalPos = target,
                observerPos = anchorPos,
                currentPos = target,
            )
        }
        return LoadedRepositionData(
            primaryObservation = null,
            primaryStationVisit = primaryStation,
            linkedFieldVisit = fieldVisit,
            matchedStationVisits = listOf(primaryStation),
            owls = owlItems,
            initialStationPos = anchorPos,
        )
    }

    suspend fun commitOwlMoves(movedOwls: List<EditableOwl>) {
        val updatedObservations = ArrayList<ObservationEntity>(movedOwls.size)
        movedOwls.forEach { owl ->
            val newPos = owl.currentPos ?: return@forEach
            val fresh = surveyDao.findObservation(owl.id)
                ?: error("Waarneming bestaat niet meer (${owl.id})")
            ObservationGeometryHelper.applyTargetLocation(
                observation = fresh,
                latitude = newPos.latitude,
                longitude = newPos.longitude,
                coordinateSource = ObservationGeometryHelper.SOURCE_MANUAL_MAP,
            )
            updatedObservations.add(fresh)
        }
        observationBatchRepository.updateObservationsBatch(observations = updatedObservations)
    }

    suspend fun commitStationMove(
        newStation: GeoCoordinate,
        applyToAllStationRecords: Boolean,
        owls: List<EditableOwl>,
        matchedStationVisits: List<StationVisitEntity>,
        linkedFieldVisit: FieldSurveyVisitEntity?,
        primaryObservationId: String?,
        primaryStationVisitId: String?,
    ) {
        val newCell = UtmUtil.cellFor(newStation.latitude, newStation.longitude)
        if (applyToAllStationRecords) {
            val updatedObservations = owls.mapNotNull { owl ->
                val fresh = surveyDao.findObservation(owl.id) ?: return@mapNotNull null
                ObservationGeometryHelper.applyObserverLocation(
                    observation = fresh,
                    observerLatitude = newStation.latitude,
                    observerLongitude = newStation.longitude,
                )
                fresh
            }
            val updatedStationVisits = matchedStationVisits.mapNotNull { sv ->
                val fresh = surveyDao.findStationVisit(sv.id) ?: return@mapNotNull null
                fresh.latitude = newStation.latitude
                fresh.longitude = newStation.longitude
                if (newCell != null) {
                    fresh.utmCode = newCell.hok
                    fresh.quadrant = newCell.kwadrant
                }
                fresh
            }
            val updatedFieldVisit = linkedFieldVisit?.id
                ?.takeIf(String::isNotBlank)
                ?.let { surveyDao.findFieldSurveyVisitById(it) }
                ?.apply {
                    stationLatitude = newStation.latitude
                    stationLongitude = newStation.longitude
                    val candidateUtm = newCell?.hok.orEmpty()
                    if (candidateUtm.isNotBlank() && candidateUtm != utmCode) {
                        val existingInTargetUtm =
                            surveyDao.getFieldSurveyVisitsForUtm(surveyYear, candidateUtm)
                        val conflict = existingInTargetUtm.any { other ->
                            other.id != id && other.roundNumber == roundNumber
                        }
                        if (!conflict) {
                            utmCode = candidateUtm
                        }
                    }
                }
            observationBatchRepository.updateObservationsBatch(
                observations = updatedObservations,
                updatedFieldVisit = updatedFieldVisit,
                updatedStationVisits = updatedStationVisits,
            )
        } else if (!primaryObservationId.isNullOrBlank()) {
            val fresh = surveyDao.findObservation(primaryObservationId)
                ?: error("Waarneming bestaat niet meer ($primaryObservationId)")
            ObservationGeometryHelper.applyObserverLocation(
                observation = fresh,
                observerLatitude = newStation.latitude,
                observerLongitude = newStation.longitude,
            )
            observationBatchRepository.updateObservationsBatch(observations = listOf(fresh))
        } else if (!primaryStationVisitId.isNullOrBlank()) {
            val fresh = surveyDao.findStationVisit(primaryStationVisitId)
                ?: error("Standplaatsbezoek bestaat niet meer ($primaryStationVisitId)")
            fresh.latitude = newStation.latitude
            fresh.longitude = newStation.longitude
            if (newCell != null) {
                fresh.utmCode = newCell.hok
                fresh.quadrant = newCell.kwadrant
            }
            observationBatchRepository.updateObservationsBatch(
                observations = emptyList(),
                updatedFieldVisit = null,
                updatedStationVisits = listOf(fresh),
            )
        }
    }

    private fun matchesSameStation(primary: ObservationEntity, candidate: ObservationEntity): Boolean {
        val pStation = resolveStationPointFromObservation(primary)
        val cStation = resolveStationPointFromObservation(candidate)
        if (pStation != null && cStation != null) {
            return ObservationGeometryHelper.distanceMeters(
                pStation.latitude,
                pStation.longitude,
                cStation.latitude,
                cStation.longitude,
            ) <= REPOSITION_STATION_PROXIMITY_METERS
        }
        return primary.stationCode.isNotBlank() &&
            primary.stationCode.equals(candidate.stationCode, ignoreCase = true)
    }

    private fun isWithinStationProximity(obs: ObservationEntity, anchor: GeoCoordinate): Boolean {
        val pt = resolveStationPointFromObservation(obs) ?: return false
        return ObservationGeometryHelper.distanceMeters(
            anchor.latitude,
            anchor.longitude,
            pt.latitude,
            pt.longitude,
        ) <= REPOSITION_STATION_PROXIMITY_METERS
    }

    private fun resolveTargetPoint(obs: ObservationEntity): GeoCoordinate? {
        if (!obs.hasCoordinates) return null
        if (!ObservationGeometryHelper.isValidCoordinate(obs.latitude, obs.longitude)) return null
        if (obs.latitude == 0.0 && obs.longitude == 0.0) return null
        return GeoCoordinate(obs.latitude, obs.longitude)
    }

    private fun resolveStationPointFromObservation(obs: ObservationEntity): GeoCoordinate? {
        if (!obs.hasObserverCoordinates) return null
        if (!ObservationGeometryHelper.isValidCoordinate(obs.observerLatitude, obs.observerLongitude)) {
            return null
        }
        if (obs.observerLatitude == 0.0 && obs.observerLongitude == 0.0) return null
        return GeoCoordinate(obs.observerLatitude, obs.observerLongitude)
    }

    private fun resolveStationPointFromFieldVisit(visit: FieldSurveyVisitEntity?): GeoCoordinate? {
        if (visit == null) return null
        if (!ObservationGeometryHelper.isValidCoordinate(visit.stationLatitude, visit.stationLongitude)) {
            return null
        }
        if (visit.stationLatitude == 0.0 && visit.stationLongitude == 0.0) return null
        return GeoCoordinate(visit.stationLatitude, visit.stationLongitude)
    }

    private fun resolveStationPointFromStationVisit(sv: StationVisitEntity?): GeoCoordinate? {
        if (sv == null) return null
        if (!ObservationGeometryHelper.isValidCoordinate(sv.latitude, sv.longitude)) return null
        if (sv.latitude == 0.0 && sv.longitude == 0.0) return null
        return GeoCoordinate(sv.latitude, sv.longitude)
    }
}
