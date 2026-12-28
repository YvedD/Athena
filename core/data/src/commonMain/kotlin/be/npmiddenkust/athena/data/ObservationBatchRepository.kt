package be.npmiddenkust.athena.data

import be.npmiddenkust.athena.UtmUtil
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class SavedSimultaneousBatch(
    val observations: List<ObservationEntity>,
    val links: List<SimultaneousLinkEntity>
)

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class ObservationBatchRepository(
    private val database: AthenaDatabase,
    private val fieldVisitRepository: FieldSurveyVisitRepository,
    private val surveyRoundRepository: SurveyRoundRepository
) {
    private val dao: SurveyDao
        get() = database.surveyDao()

    private data class SimultaneousLinkMutation(
        val updatedPartners: List<ObservationEntity>,
        val affectedGroupIds: Set<String>
    )

    suspend fun saveObservation(
        year: Int,
        utmCode: String,
        surveyDate: String,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long,
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String> = emptyList(),
        stationVisitId: String = "",
        roundNumber: Int = observation.roundNumber
    ): List<ObservationEntity> {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val surveyRound = surveyRoundRepository.ensureRound(year, roundNumber)

        return database.runWriteTransaction {
            val anchoredStation = fieldVisitRepository.resolveAnchoredStationInTransaction(
                dao = dao,
                stationVisitId = stationVisitId,
                candidateLatitude = if (observation.hasObserverCoordinates) observation.observerLatitude else stationLatitude,
                candidateLongitude = if (observation.hasObserverCoordinates) observation.observerLongitude else stationLongitude,
                excludeObservationId = observation.id.takeIf(String::isNotBlank)
            )
            if (observation.hasObserverCoordinates && anchoredStation != null) {
                fieldVisitRepository.applyStationAnchorToObservation(
                    observation,
                    anchoredStation.first,
                    anchoredStation.second
                )
            }
            val effectiveUtmCode = observation.stationUtmCode.ifBlank { utmCode }
            val effectiveStationLat = anchoredStation?.first ?: stationLatitude
            val effectiveStationLon = anchoredStation?.second ?: stationLongitude

            val visit = fieldVisitRepository.ensureFieldVisitInTransaction(
                dao = dao,
                year = year,
                utmCode = effectiveUtmCode,
                surveyDate = surveyDate,
                roundNumber = roundNumber,
                stationLatitude = effectiveStationLat,
                stationLongitude = effectiveStationLon,
                startedAtMillis = startedAtMillis
            )

            observation.stationUtmCode = effectiveUtmCode
            observation.visitId = visit.id
            observation.roundNumber = roundNumber
            observation.roundId = surveyRound.id
            val usedCodes = (
                dao.getObservationCodesForVisit(visit.id) +
                    fieldVisitRepository.codesForDate(dao, effectiveUtmCode, surveyDate)
                ).distinct()
            if (observation.observationCode.isBlank() ||
                usedCodes.any { it.equals(observation.observationCode, ignoreCase = true) }
            ) {
                observation.observationCode = ObservationCodes.next(usedCodes)
            }
            val mutation = applySimultaneousLinksInTransaction(
                dao = dao,
                observation = observation,
                linkedSimultaneousIds = linkedSimultaneousIds,
                previousGroupId = ""
            )
            dao.insertObservation(observation)
            mutation.affectedGroupIds.forEach { groupId ->
                rebuildSimultaneousLinksInTransaction(dao, groupId)
            }
            if (stationVisitId.isNotBlank()) {
                val activeStation = dao.findStationVisit(stationVisitId)
                if (activeStation != null) {
                    if (activeStation.roundNumber !in 1..3 || activeStation.visitId.isNullOrBlank()) {
                        activeStation.roundNumber = roundNumber
                        activeStation.visitId = visit.id
                    }
                    if (activeStation.outcome != StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL) {
                        activeStation.outcome = StationVisitEntity.OUTCOME_OBSERVATION
                    }
                    dao.updateStationVisit(activeStation)
                }
            }
            mutation.updatedPartners
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    suspend fun saveSimultaneousObservationsBatch(
        year: Int,
        utmCode: String,
        surveyDate: String,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long,
        stationVisitId: String? = null,
        observations: List<ObservationEntity>,
        roundNumber: Int = observations.firstOrNull()?.roundNumber ?: 0
    ): SavedSimultaneousBatch {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        require(observations.isNotEmpty()) { "Geen simultane waarnemingen om op te slaan" }
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val surveyRound = surveyRoundRepository.ensureRound(year, roundNumber)

        return database.runWriteTransaction {
            val anchoredStation = fieldVisitRepository.resolveAnchoredStationInTransaction(
                dao = dao,
                stationVisitId = stationVisitId,
                candidateLatitude = stationLatitude,
                candidateLongitude = stationLongitude
            )
            val effectiveStationLat = anchoredStation?.first ?: stationLatitude
            val effectiveStationLon = anchoredStation?.second ?: stationLongitude
            val effectiveUtmCode = anchoredStation?.let {
                UtmUtil.cellFor(it.first, it.second)?.hok
            }?.takeIf(String::isNotBlank) ?: utmCode

            val visit = fieldVisitRepository.ensureFieldVisitInTransaction(
                dao = dao,
                year = year,
                utmCode = effectiveUtmCode,
                surveyDate = surveyDate,
                roundNumber = roundNumber,
                stationLatitude = effectiveStationLat,
                stationLongitude = effectiveStationLon,
                startedAtMillis = startedAtMillis
            )

            val now = Clock.System.now().toEpochMilliseconds()
            val groupId = Uuid.random().toString()
            val usedCodes = (
                dao.getObservationCodesForVisit(visit.id) +
                    fieldVisitRepository.codesForDate(dao, effectiveUtmCode, surveyDate)
                ).distinct().toMutableList()

            observations.forEach { obs ->
                if (obs.id.isBlank()) {
                    obs.id = Uuid.random().toString()
                }
                if (obs.createdAtMillis <= 0L) {
                    obs.createdAtMillis = now
                }
                if (obs.observationCode.isBlank() ||
                    usedCodes.any { it.equals(obs.observationCode, ignoreCase = true) }
                ) {
                    obs.observationCode = ObservationCodes.next(usedCodes)
                }
                usedCodes += obs.observationCode
                if (anchoredStation != null && (obs.hasObserverCoordinates || StationAnchorResolver.isValidNonZeroCoordinate(effectiveStationLat, effectiveStationLon))) {
                    fieldVisitRepository.applyStationAnchorToObservation(
                        obs,
                        effectiveStationLat,
                        effectiveStationLon
                    )
                }
                obs.individualCount = 1
                obs.simultaneous = true
                obs.simultaneousGroupId = groupId
                obs.stationUtmCode = effectiveUtmCode
                obs.visitId = visit.id
                obs.roundNumber = roundNumber
                obs.roundId = surveyRound.id
                dao.insertObservation(obs)
            }

            val links = SimultaneousLinkBuilder.buildEntities(
                groupId = groupId,
                visitId = visit.id,
                observations = observations,
                createdAtMillis = now
            )
            if (links.isNotEmpty()) {
                dao.insertSimultaneousLinks(links)
            }

            if (!stationVisitId.isNullOrBlank()) {
                val activeStation = dao.findStationVisit(stationVisitId)
                if (activeStation != null) {
                    if (activeStation.roundNumber !in 1..3 || activeStation.visitId.isNullOrBlank()) {
                        activeStation.roundNumber = roundNumber
                        activeStation.visitId = visit.id
                    }
                    if (activeStation.outcome != StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL) {
                        activeStation.outcome = StationVisitEntity.OUTCOME_OBSERVATION
                    }
                    dao.updateStationVisit(activeStation)
                }
            }

            SavedSimultaneousBatch(
                observations = observations,
                links = links
            )
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    suspend fun updateObservation(
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String> = emptyList()
    ): List<ObservationEntity> {
        require(observation.roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val refMillis = observation.observedAtMillis.takeIf { it > 0L }
            ?: observation.createdAtMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()
        val targetYear = SurveyNightClock.surveyNightYear(refMillis)
        val targetDate = SurveyNightClock.surveyNightDate(refMillis)
        val surveyRound = surveyRoundRepository.ensureRound(targetYear, observation.roundNumber)
        observation.roundId = surveyRound.id

        return database.runWriteTransaction {
            val previous = dao.findObservation(observation.id)
            val previousGroupId = previous?.simultaneousGroupId.orEmpty().trim()
            val resolvedUtm = observation.stationUtmCode.ifBlank { observation.utmCode }
            if (resolvedUtm.isNotBlank()) {
                val targetVisit = fieldVisitRepository.ensureFieldVisitInTransaction(
                    dao = dao,
                    year = targetYear,
                    utmCode = resolvedUtm,
                    surveyDate = targetDate,
                    roundNumber = observation.roundNumber,
                    stationLatitude = if (observation.hasObserverCoordinates) observation.observerLatitude else observation.latitude,
                    stationLongitude = if (observation.hasObserverCoordinates) observation.observerLongitude else observation.longitude,
                    startedAtMillis = refMillis
                )
                observation.visitId = targetVisit.id
            }
            val mutation = applySimultaneousLinksInTransaction(
                dao = dao,
                observation = observation,
                linkedSimultaneousIds = linkedSimultaneousIds,
                previousGroupId = previousGroupId
            )
            val updated = dao.updateObservation(observation)
            check(updated == 1) { "Waarneming bestaat niet meer (${observation.id})" }
            mutation.affectedGroupIds.forEach { groupId ->
                rebuildSimultaneousLinksInTransaction(dao, groupId)
            }
            mutation.updatedPartners
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    suspend fun updateObservationsBatch(
        observations: List<ObservationEntity>,
        updatedFieldVisit: FieldSurveyVisitEntity? = null,
        updatedStationVisits: List<StationVisitEntity> = emptyList()
    ) {
        if (observations.isEmpty() && updatedFieldVisit == null && updatedStationVisits.isEmpty()) {
            return
        }
        database.runWriteTransaction {
            if (updatedFieldVisit != null) {
                val updatedVisit = dao.updateFieldSurveyVisit(updatedFieldVisit)
                check(updatedVisit == 1) { "Veldbezoek bestaat niet meer (${updatedFieldVisit.id})" }
            }
            updatedStationVisits.forEach { stationVisit ->
                val updatedStation = dao.updateStationVisit(stationVisit)
                check(updatedStation == 1) { "Standplaatsbezoek bestaat niet meer (${stationVisit.id})" }
            }
            val affectedGroupIds = LinkedHashSet<String>()
            observations.forEach { observation ->
                val previousGroupId = dao.findObservation(observation.id)
                    ?.simultaneousGroupId
                    .orEmpty()
                    .trim()
                if (previousGroupId.isNotBlank()) {
                    affectedGroupIds += previousGroupId
                }
                val updated = dao.updateObservation(observation)
                check(updated == 1) { "Waarneming bestaat niet meer (${observation.id})" }
                val currentGroupId = observation.simultaneousGroupId.trim()
                if (currentGroupId.isNotBlank()) {
                    affectedGroupIds += currentGroupId
                }
            }
            affectedGroupIds.forEach { groupId ->
                rebuildSimultaneousLinksInTransaction(dao, groupId)
            }
        }
        ObservationDataEvents.notifyChanged()
    }

    suspend fun deleteObservationSafely(observationId: String): Boolean {
        if (observationId.isBlank()) return false
        return database.runWriteTransaction {
            val existing = dao.findObservation(observationId) ?: return@runWriteTransaction false
            val oldGroupId = existing.simultaneousGroupId.trim()
            dao.deleteSimultaneousLinksForObservation(observationId)
            val deleted = dao.deleteObservation(observationId)
            if (deleted <= 0) return@runWriteTransaction false

            if (oldGroupId.isNotBlank()) {
                val remaining = dao.getObservationsInSimultaneousGroup(oldGroupId)
                if (remaining.size == 1) {
                    val orphan = remaining.first()
                    if (orphan.simultaneous || orphan.simultaneousGroupId.isNotBlank()) {
                        orphan.simultaneous = false
                        orphan.simultaneousGroupId = ""
                        dao.updateObservation(orphan)
                    }
                    dao.deleteSimultaneousLinksForGroup(oldGroupId)
                } else {
                    rebuildSimultaneousLinksInTransaction(dao, oldGroupId)
                }
            }
            true
        }.also { deleted ->
            if (deleted) {
                ObservationDataEvents.notifyChanged()
            }
        }
    }

    suspend fun recentNightObservations(
        surveyDate: String,
        excludeObservationId: String? = null
    ): List<ObservationEntity> {
        val (startMillis, endMillis) = SurveyNightClock.nightWindowMillis(surveyDate)
        return dao.getAllObservations()
            .filter { obs ->
                obs.id != excludeObservationId &&
                    obs.observedAtMillis in startMillis until endMillis
            }
            .sortedBy { it.createdAtMillis }
    }

    private suspend fun applySimultaneousLinksInTransaction(
        dao: SurveyDao,
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String>,
        previousGroupId: String
    ): SimultaneousLinkMutation {
        val affectedGroupIds = LinkedHashSet<String>()
        if (previousGroupId.isNotBlank()) {
            affectedGroupIds += previousGroupId
        }
        val updatedById = LinkedHashMap<String, ObservationEntity>()

        val targetIds = linkedSimultaneousIds
            .map(String::trim)
            .filter { it.isNotBlank() && it != observation.id }
            .distinct()

        if (!observation.simultaneous) {
            observation.simultaneousGroupId = ""
            if (previousGroupId.isNotBlank()) {
                detachOrphanIfSingleInGroup(
                    dao = dao,
                    groupId = previousGroupId,
                    excludeObservationId = observation.id,
                    updatedById = updatedById
                )
            }
            return SimultaneousLinkMutation(
                updatedPartners = updatedById.values.toList(),
                affectedGroupIds = affectedGroupIds
            )
        }

        if (targetIds.isEmpty()) {
            if (previousGroupId.isNotBlank()) {
                observation.simultaneousGroupId = ""
                detachOrphanIfSingleInGroup(
                    dao = dao,
                    groupId = previousGroupId,
                    excludeObservationId = observation.id,
                    updatedById = updatedById
                )
            } else if (observation.simultaneousGroupId.isNotBlank()) {
                affectedGroupIds += observation.simultaneousGroupId.trim()
            }
            return SimultaneousLinkMutation(
                updatedPartners = updatedById.values.toList(),
                affectedGroupIds = affectedGroupIds
            )
        }

        val targets = targetIds.mapNotNull { dao.findObservation(it) }
        if (targets.isEmpty()) {
            if (previousGroupId.isNotBlank()) {
                observation.simultaneousGroupId = ""
                detachOrphanIfSingleInGroup(
                    dao = dao,
                    groupId = previousGroupId,
                    excludeObservationId = observation.id,
                    updatedById = updatedById
                )
            }
            return SimultaneousLinkMutation(
                updatedPartners = updatedById.values.toList(),
                affectedGroupIds = affectedGroupIds
            )
        }

        val targetIdSet = targets.mapTo(HashSet()) { it.id }
        val previousMembers = if (previousGroupId.isNotBlank()) {
            dao.getObservationsInSimultaneousGroup(previousGroupId)
                .filter { it.id != observation.id }
        } else {
            emptyList()
        }
        val overlapsPreviousGroup = previousGroupId.isNotBlank() &&
            targets.any { it.simultaneousGroupId == previousGroupId }

        val existingGroupIds = buildSet {
            if (overlapsPreviousGroup) {
                add(previousGroupId)
            } else if (previousGroupId.isBlank()) {
                observation.simultaneousGroupId.takeIf(String::isNotBlank)?.let(::add)
            }
            targets.forEach { target ->
                target.simultaneousGroupId.takeIf(String::isNotBlank)?.let(::add)
            }
        }
        val groupId = existingGroupIds.firstOrNull() ?: Uuid.random().toString()
        affectedGroupIds += existingGroupIds
        affectedGroupIds += groupId

        observation.simultaneous = true
        observation.simultaneousGroupId = groupId

        if (previousGroupId.isNotBlank()) {
            if (overlapsPreviousGroup) {
                previousMembers
                    .filterNot { it.id in targetIdSet }
                    .forEach { removed ->
                        if (removed.simultaneous || removed.simultaneousGroupId.isNotBlank()) {
                            removed.simultaneous = false
                            removed.simultaneousGroupId = ""
                            dao.updateObservation(removed)
                            updatedById[removed.id] = removed
                        }
                    }
            } else if (previousMembers.size == 1) {
                val orphan = previousMembers.first()
                if (orphan.simultaneous || orphan.simultaneousGroupId.isNotBlank()) {
                    orphan.simultaneous = false
                    orphan.simultaneousGroupId = ""
                    dao.updateObservation(orphan)
                    updatedById[orphan.id] = orphan
                }
            }
        }

        val toUpdate = LinkedHashMap<String, ObservationEntity>()
        targets.forEach { target ->
            toUpdate[target.id] = target
        }
        if (existingGroupIds.size > 1) {
            existingGroupIds
                .filterNot { overlapsPreviousGroup && it == previousGroupId }
                .forEach { mergeGroupId ->
                    dao.getObservationsInSimultaneousGroup(mergeGroupId)
                        .filter { it.id != observation.id }
                        .forEach { other ->
                            if (other.id !in toUpdate) {
                                toUpdate[other.id] = other
                            }
                        }
                }
        }

        toUpdate.values.forEach { partner ->
            if (!partner.simultaneous || partner.simultaneousGroupId != groupId) {
                partner.simultaneous = true
                partner.simultaneousGroupId = groupId
                dao.updateObservation(partner)
                updatedById[partner.id] = partner
            }
        }

        return SimultaneousLinkMutation(
            updatedPartners = updatedById.values.toList(),
            affectedGroupIds = affectedGroupIds
        )
    }

    private suspend fun detachOrphanIfSingleInGroup(
        dao: SurveyDao,
        groupId: String,
        excludeObservationId: String,
        updatedById: MutableMap<String, ObservationEntity>
    ) {
        val remaining = dao.getObservationsInSimultaneousGroup(groupId)
            .filter { it.id != excludeObservationId }
        if (remaining.size == 1) {
            val orphan = remaining.first()
            if (orphan.simultaneous || orphan.simultaneousGroupId.isNotBlank()) {
                orphan.simultaneous = false
                orphan.simultaneousGroupId = ""
                dao.updateObservation(orphan)
                updatedById[orphan.id] = orphan
            }
        }
    }

    private suspend fun rebuildSimultaneousLinksInTransaction(
        dao: SurveyDao,
        groupId: String
    ): List<SimultaneousLinkEntity> {
        val normalizedGroupId = groupId.trim()
        if (normalizedGroupId.isBlank()) return emptyList()
        dao.deleteSimultaneousLinksForGroup(normalizedGroupId)
        val members = dao.getObservationsInSimultaneousGroup(normalizedGroupId)
        if (members.size < 2) {
            return emptyList()
        }
        val visitId = members.firstNotNullOfOrNull { it.visitId?.takeIf(String::isNotBlank) }
        val links = SimultaneousLinkBuilder.buildEntities(
            groupId = normalizedGroupId,
            visitId = visitId,
            observations = members,
            createdAtMillis = Clock.System.now().toEpochMilliseconds()
        )
        if (links.isNotEmpty()) {
            dao.insertSimultaneousLinks(links)
        }
        return links
    }
}
