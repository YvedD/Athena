package be.npmiddenkust.athena.data

import android.content.Context
import java.util.UUID

internal data class SavedSimultaneousBatch(
    val observations: List<ObservationEntity>,
    val links: List<SimultaneousLinkEntity>
)

internal object FieldSurveyVisitStore {
    private data class SimultaneousLinkMutation(
        val updatedPartners: List<ObservationEntity>,
        val affectedGroupIds: Set<String>
    )

    suspend fun saveObservation(
        context: Context,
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
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        val surveyRound = SurveyRoundStore.ensureRound(appContext, year, roundNumber)

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val anchoredStation = resolveAnchoredStationInTransaction(
                dao = dao,
                stationVisitId = stationVisitId,
                candidateLatitude = if (observation.hasObserverCoordinates) observation.observerLatitude else stationLatitude,
                candidateLongitude = if (observation.hasObserverCoordinates) observation.observerLongitude else stationLongitude,
                excludeObservationId = observation.id.takeIf(String::isNotBlank)
            )
            if (observation.hasObserverCoordinates && anchoredStation != null) {
                applyStationAnchorToObservation(observation, anchoredStation.first, anchoredStation.second)
            }
            val effectiveUtmCode = observation.stationUtmCode.ifBlank { utmCode }
            val effectiveStationLat = anchoredStation?.first ?: stationLatitude
            val effectiveStationLon = anchoredStation?.second ?: stationLongitude

            val visit = ensureFieldVisitInTransaction(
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
                    codesForDate(dao, effectiveUtmCode, surveyDate)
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

    /**
     * Slaat meerdere simultaan roepende exemplaren op één standplaats atomair op in één
     * Room-transactie, inclusief opeenvolgende waarnemingscodes (`A`, `B`, `C`, ...) en alle
     * kortste onderlinge verbindingspijlen (`simultaneous_links`) tussen dichtstbijzijnde exemplaren.
     */
    suspend fun saveSimultaneousObservationsBatch(
        context: Context,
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
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        val surveyRound = SurveyRoundStore.ensureRound(appContext, year, roundNumber)

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val anchoredStation = resolveAnchoredStationInTransaction(
                dao = dao,
                stationVisitId = stationVisitId,
                candidateLatitude = stationLatitude,
                candidateLongitude = stationLongitude
            )
            val effectiveStationLat = anchoredStation?.first ?: stationLatitude
            val effectiveStationLon = anchoredStation?.second ?: stationLongitude
            val effectiveUtmCode = anchoredStation?.let {
                be.npmiddenkust.athena.UtmUtil.cellFor(it.first, it.second)?.hok
            }?.takeIf(String::isNotBlank) ?: utmCode

            val visit = ensureFieldVisitInTransaction(
                dao = dao,
                year = year,
                utmCode = effectiveUtmCode,
                surveyDate = surveyDate,
                roundNumber = roundNumber,
                stationLatitude = effectiveStationLat,
                stationLongitude = effectiveStationLon,
                startedAtMillis = startedAtMillis
            )

            val now = System.currentTimeMillis()
            val groupId = UUID.randomUUID().toString()
            val usedCodes = (
                dao.getObservationCodesForVisit(visit.id) +
                    codesForDate(dao, effectiveUtmCode, surveyDate)
                ).distinct().toMutableList()

            observations.forEach { obs ->
                if (obs.id.isBlank()) {
                    obs.id = UUID.randomUUID().toString()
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
                    applyStationAnchorToObservation(obs, effectiveStationLat, effectiveStationLon)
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

    /**
     * Werkt een bestaande waarneming atomair bij in Room, inclusief ronde/veldbezoek-koppeling,
     * het koppelen of ontkoppelen van simultane partnerwaarnemingen en het herberekenen van alle
     * betrokken `simultaneous_links`.
     */
    suspend fun updateObservation(
        context: Context,
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String> = emptyList()
    ): List<ObservationEntity> {
        require(observation.roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        val refMillis = observation.observedAtMillis.takeIf { it > 0L }
            ?: observation.createdAtMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val targetYear = SurveyNightClock.surveyNightYear(refMillis)
        val targetDate = SurveyNightClock.surveyNightDate(refMillis)
        val surveyRound = SurveyRoundStore.ensureRound(appContext, targetYear, observation.roundNumber)
        observation.roundId = surveyRound.id

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val previous = dao.findObservation(observation.id)
            val previousGroupId = previous?.simultaneousGroupId.orEmpty().trim()
            val resolvedUtm = observation.stationUtmCode.ifBlank { observation.utmCode }
            if (resolvedUtm.isNotBlank()) {
                val targetVisit = ensureFieldVisitInTransaction(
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

    /**
     * Werkt meerdere waarnemingen (plus optioneel het gekoppelde [FieldSurveyVisitEntity] en
     * [StationVisitEntity]-records) atomair bij in één Room-transactie en herberekent voor elke
     * betrokken niet-lege `simultaneousGroupId` direct de opgeslagen pijlen in `simultaneous_links`
     * via [rebuildSimultaneousLinksInTransaction].
     */
    suspend fun updateObservationsBatch(
        context: Context,
        observations: List<ObservationEntity>,
        updatedFieldVisit: FieldSurveyVisitEntity? = null,
        updatedStationVisits: List<StationVisitEntity> = emptyList()
    ) {
        if (observations.isEmpty() && updatedFieldVisit == null && updatedStationVisits.isEmpty()) {
            return
        }
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        SurveyDatabaseProvider.withWriteTransaction(database) {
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

    /**
     * Verwijdert een waarneming atomair uit Room, ruimt haar simultane verbindingen op, zet een
     * eventueel als enige overgebleven partner terug op `simultaneous = false` en herberekent
     * de onderlinge pijlen indien er nog 2 of meer groepsleden overblijven.
     */
    suspend fun deleteObservationSafely(
        context: Context,
        observationId: String
    ): Boolean {
        if (observationId.isBlank()) return false
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val existing = dao.findObservation(observationId) ?: return@withWriteTransaction false
            val oldGroupId = existing.simultaneousGroupId.trim()
            dao.deleteSimultaneousLinksForObservation(observationId)
            val deleted = dao.deleteObservation(observationId)
            if (deleted <= 0) return@withWriteTransaction false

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

    /**
     * Haalt eerdere waarnemingen van dezelfde inventarisatienacht op (via [SurveyNightClock])
     * om simultane koppeling (`A ---- B`) in de dialoog aan te bieden.
     */
    suspend fun recentNightObservations(
        context: Context,
        surveyDate: String,
        excludeObservationId: String? = null
    ): List<ObservationEntity> {
        val dao = SurveyDatabaseProvider.database(context.applicationContext).surveyDao()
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
        val groupId = existingGroupIds.firstOrNull() ?: UUID.randomUUID().toString()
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
                            toUpdate.putIfAbsent(other.id, other)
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
            createdAtMillis = System.currentTimeMillis()
        )
        if (links.isNotEmpty()) {
            dao.insertSimultaneousLinks(links)
        }
        return links
    }

    /**
     * Legt bij de start van het veldprotocol direct en eenmalig een [StationVisitEntity] vast
     * met de exacte initiële GPS-coördinaten (`latitude`, `longitude`) en status [StationVisitEntity.OUTCOME_IN_PROGRESS].
     * Er wordt geen ronde automatisch bepaald; de ronde wordt pas vastgelegd zodra de gebruiker deze
     * expliciet kiest bij een waarneming of bij het afronden (nulwaarneming / bosuil-afbreking).
     */
    suspend fun startStationVisit(
        context: Context,
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long = System.currentTimeMillis(),
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            StationVisitEntity().apply {
                id = UUID.randomUUID().toString()
                visitId = null
                this.surveyYear = surveyYear
                roundNumber = 0
                this.utmCode = utmCode
                this.quadrant = quadrant
                this.surveyDate = surveyDate
                this.latitude = latitude
                this.longitude = longitude
                this.startedAtMillis = startedAtMillis
                this.endedAtMillis = 0L
                this.playbackDurationSeconds = 0
                this.outcome = StationVisitEntity.OUTCOME_IN_PROGRESS
                this.notes = ""
                createdAtMillis = System.currentTimeMillis()
            }.also { dao.insertStationVisit(it) }
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Rondt een eerder gestart [StationVisitEntity] af (`outcome`, eindtijd, afspeelduur, weer,
     * notities) zonder de eenmaal vastgelegde standplaats-coördinaten (`latitude`, `longitude`)
     * te overschrijven. Koppelt het standplaatsbezoek aan de expliciet gekozen [roundNumber].
     */
    suspend fun finalizeStationVisit(
        context: Context,
        stationVisitId: String,
        endedAtMillis: Long = System.currentTimeMillis(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        roundNumber: Int? = null
    ): StationVisitEntity {
        require(stationVisitId.isNotBlank()) { "Standplaats-ID ontbreekt" }
        require(outcome.isNotBlank()) { "Resultaat van standplaatsbezoek ontbreekt" }
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()

        val preExisting = checkNotNull(dao.findStationVisit(stationVisitId)) {
            "Standplaatsbezoek bestaat niet meer ($stationVisitId)"
        }
        val resolvedRound = roundNumber?.takeIf { it in 1..3 }
            ?: preExisting.roundNumber.takeIf { it in 1..3 }
            ?: throw IllegalArgumentException("Kies eerst een telronde (Ronde 1, 2 of 3)")
        val resolvedYear = preExisting.surveyYear.takeIf { it > 0 }
            ?: SurveyNightClock.surveyNightYear(
                preExisting.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
            )
        val resolvedDate = preExisting.surveyDate.ifBlank {
            SurveyNightClock.surveyNightDate(
                preExisting.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
            )
        }
        SurveyRoundStore.ensureRound(appContext, resolvedYear, resolvedRound)

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val existing = checkNotNull(dao.findStationVisit(stationVisitId)) {
                "Standplaatsbezoek bestaat niet meer ($stationVisitId)"
            }
            if (existing.utmCode.isNotBlank()) {
                val fieldVisit = ensureFieldVisitInTransaction(
                    dao = dao,
                    year = resolvedYear,
                    utmCode = existing.utmCode,
                    surveyDate = resolvedDate,
                    roundNumber = resolvedRound,
                    stationLatitude = existing.latitude,
                    stationLongitude = existing.longitude,
                    startedAtMillis = existing.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
                )
                existing.visitId = fieldVisit.id
            }
            existing.surveyYear = resolvedYear
            existing.surveyDate = resolvedDate
            existing.roundNumber = resolvedRound
            existing.endedAtMillis = endedAtMillis
            existing.playbackDurationSeconds = playbackDurationSeconds.coerceAtLeast(0)
            existing.outcome = outcome
            if (weather != null) {
                existing.temperatureC = weather.temperatureC
                existing.precipitation = weather.precipitation
                existing.cloudCover = weather.cloudCover
                existing.wind = weather.wind
                existing.windBeaufort = weather.windBeaufort ?: -1
                existing.windSpeedMs = weather.windSpeedMs ?: -1.0
                existing.moonPhase = weather.moonPhase
            }
            if (notes.isNotBlank()) {
                existing.notes = notes
            }
            val updated = dao.updateStationVisit(existing)
            check(updated == 1) { "Standplaatsbezoek kon niet worden bijgewerkt ($stationVisitId)" }
            existing
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Verwijdert een nog lopend (`IN_PROGRESS`) standplaatsbezoek indien de gebruiker het protocol
     * direct afbreekt zonder dat er waarnemingen voor zijn vastgelegd.
     */
    suspend fun deleteStationVisitIfEmpty(
        context: Context,
        stationVisitId: String
    ): Boolean {
        if (stationVisitId.isBlank()) return false
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val existing = dao.findStationVisit(stationVisitId) ?: return@withWriteTransaction false
            if (existing.outcome != StationVisitEntity.OUTCOME_IN_PROGRESS) {
                return@withWriteTransaction false
            }
            dao.deleteStationVisit(stationVisitId) > 0
        }.also { deleted ->
            if (deleted) {
                ObservationDataEvents.notifyChanged()
            }
        }
    }

    /**
     * Slaat een standplaatsbezoek (bv. nulwaarneming `NO_RESPONSE`, `ABORTED_TAWNY_OWL`,
     * `ABORTED_WEATHER` of `OBSERVATION`) atomair op in `field_survey_visits` + `station_visits`
     * voor de expliciet gekozen [roundNumber] (1..3).
     */
    suspend fun recordStationVisit(
        context: Context,
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long,
        endedAtMillis: Long = System.currentTimeMillis(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        roundNumber: Int,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        require(outcome.isNotBlank()) { "Resultaat van standplaatsbezoek ontbreekt" }
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        SurveyRoundStore.ensureRound(appContext, surveyYear, roundNumber)

        return SurveyDatabaseProvider.withWriteTransaction(database) {
            val visit = ensureFieldVisitInTransaction(
                dao = dao,
                year = surveyYear,
                utmCode = utmCode,
                surveyDate = surveyDate,
                roundNumber = roundNumber,
                stationLatitude = latitude,
                stationLongitude = longitude,
                startedAtMillis = startedAtMillis
            )

            StationVisitEntity().apply {
                id = UUID.randomUUID().toString()
                visitId = visit.id
                this.surveyYear = surveyYear
                this.roundNumber = roundNumber
                this.utmCode = utmCode
                this.quadrant = quadrant
                this.surveyDate = surveyDate
                this.latitude = latitude
                this.longitude = longitude
                this.startedAtMillis = startedAtMillis
                this.endedAtMillis = endedAtMillis
                this.playbackDurationSeconds = playbackDurationSeconds
                this.outcome = outcome
                temperatureC = weather?.temperatureC.orEmpty()
                precipitation = weather?.precipitation.orEmpty()
                cloudCover = weather?.cloudCover.orEmpty()
                wind = weather?.wind.orEmpty()
                windBeaufort = weather?.windBeaufort ?: -1
                windSpeedMs = weather?.windSpeedMs ?: -1.0
                moonPhase = weather?.moonPhase.orEmpty()
                this.notes = notes
                createdAtMillis = System.currentTimeMillis()
            }.also { dao.insertStationVisit(it) }
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Garandeert een [FieldSurveyVisitEntity] voor `(year, utmCode, roundNumber)` binnen een
     * bestaande Room-transactie (voor de expliciet gekozen telronde).
     */
    suspend fun ensureFieldVisitInTransaction(
        dao: SurveyDao,
        year: Int,
        utmCode: String,
        surveyDate: String,
        roundNumber: Int,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long
    ): FieldSurveyVisitEntity {
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val existing = dao.findFieldSurveyVisitByRound(year, utmCode, roundNumber)
        if (existing != null) {
            return existing
        }
        return FieldSurveyVisitEntity().apply {
            id = UUID.randomUUID().toString()
            surveyYear = year
            this.roundNumber = roundNumber
            this.utmCode = utmCode
            this.surveyDate = surveyDate
            this.stationLatitude = stationLatitude
            this.stationLongitude = stationLongitude
            this.startedAtMillis = startedAtMillis
            createdAtMillis = System.currentTimeMillis()
        }.also { dao.insertFieldSurveyVisit(it) }
    }

    suspend fun observationCodesForDate(
        context: Context,
        utmCode: String,
        surveyDate: String
    ): List<String> = codesForDate(
        SurveyDatabaseProvider.database(context.applicationContext).surveyDao(),
        utmCode,
        surveyDate
    )

    /**
     * Geeft per telronde (1..3) de reeds geregistreerde inventarisatienacht-datums (`yyyy-MM-dd`)
     * voor een UTM-hok in het opgegeven jaar, op basis van `observations`, `station_visits` en
     * `field_survey_visits`. Bedoeld om een zachte protocolwaarschuwing te tonen wanneer een
     * gebruiker voor hetzelfde UTM-hok en dezelfde ronde op een andere avond opnieuw telt.
     */
    suspend fun existingRoundDatesForUtm(
        context: Context,
        year: Int,
        utmCode: String,
        excludeObservationId: String? = null,
        excludeStationVisitId: String? = null
    ): Map<Int, List<String>> {
        val normalizedUtm = normalizeUtmCode(utmCode)
        if (normalizedUtm.isEmpty() || year <= 0) return emptyMap()
        val dao = SurveyDatabaseProvider.database(context.applicationContext).surveyDao()
        val datesByRound = LinkedHashMap<Int, LinkedHashSet<String>>()

        dao.getAllObservations().forEach { obs ->
            if (obs.id == excludeObservationId) return@forEach
            if (obs.roundNumber !in 1..3) return@forEach
            val obsUtm = normalizeUtmCode(obs.stationUtmCode.ifBlank { obs.utmCode })
            if (obsUtm != normalizedUtm) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            if (refMillis <= 0L) return@forEach
            if (SurveyNightClock.surveyNightYear(refMillis) != year) return@forEach
            val date = SurveyNightClock.surveyNightDate(refMillis)
            if (date.isNotBlank()) {
                datesByRound.getOrPut(obs.roundNumber) { linkedSetOf() } += date
            }
        }

        dao.getAllStationVisits().forEach { sv ->
            if (sv.id == excludeStationVisitId) return@forEach
            if (sv.roundNumber !in 1..3) return@forEach
            if (sv.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) return@forEach
            val svUtm = normalizeUtmCode(sv.utmCode)
            if (svUtm != normalizedUtm) return@forEach
            val refMillis = sv.startedAtMillis.takeIf { it > 0L } ?: sv.createdAtMillis
            val svYear = sv.surveyYear.takeIf { it > 0 }
                ?: if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else 0
            if (svYear != year) return@forEach
            val date = sv.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            if (date.isNotBlank()) {
                datesByRound.getOrPut(sv.roundNumber) { linkedSetOf() } += date
            }
        }

        if (excludeObservationId == null && excludeStationVisitId == null) {
            dao.getFieldSurveyVisitsForUtm(year, normalizedUtm).forEach { visit ->
                if (visit.roundNumber in 1..3 && visit.surveyDate.isNotBlank()) {
                    datesByRound.getOrPut(visit.roundNumber) { linkedSetOf() } += visit.surveyDate.trim()
                }
            }
        }

        return datesByRound.mapValues { (_, dates) -> dates.sorted() }
    }

    /**
     * Bouwt een zachte protocolwaarschuwing wanneer de gekozen telronde voor hetzelfde UTM-hok
     * al op een andere avonddatum werd gebruikt (protocol: minimaal 1 volledig UTM-hok van
     * 4 kwadranten op één avond afwerken).
     */
    fun formatOtherNightWarning(
        context: Context,
        utmCode: String,
        roundNumber: Int,
        currentSurveyDate: String,
        existingRoundDates: Map<Int, List<String>>
    ): String? {
        if (roundNumber !in 1..3 || utmCode.isBlank() || currentSurveyDate.isBlank()) return null
        val otherDates = existingRoundDates[roundNumber]
            ?.filter { it.isNotBlank() && it != currentSurveyDate }
            .orEmpty()
        if (otherDates.isEmpty()) return null
        val formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val formattedDates = otherDates.joinToString(", ") { iso ->
            runCatching { java.time.LocalDate.parse(iso).format(formatter) }.getOrDefault(iso)
        }
        return context.getString(
            be.npmiddenkust.athena.R.string.round_other_night_warning_format,
            roundNumber,
            utmCode.trim(),
            formattedDates
        )
    }

    suspend fun resolveProtocolStart(
        context: Context,
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String
    ): StationAnchorResolver.ProtocolStartResolution {
        val dao = SurveyDatabaseProvider.database(context.applicationContext).surveyDao()
        return StationAnchorResolver.resolveForProtocolStart(
            currentLatitude = latitude,
            currentLongitude = longitude,
            utmCode = utmCode,
            quadrant = quadrant,
            stationVisits = dao.getAllStationVisits(),
            observations = dao.getAllObservations()
        )
    }

    private suspend fun resolveAnchoredStationInTransaction(
        dao: SurveyDao,
        stationVisitId: String?,
        candidateLatitude: Double,
        candidateLongitude: Double,
        excludeObservationId: String? = null
    ): Pair<Double, Double>? {
        if (!stationVisitId.isNullOrBlank()) {
            val activeStation = dao.findStationVisit(stationVisitId)
            if (activeStation != null &&
                StationAnchorResolver.isValidNonZeroCoordinate(
                    activeStation.latitude,
                    activeStation.longitude
                )
            ) {
                return activeStation.latitude to activeStation.longitude
            }
        }
        if (!StationAnchorResolver.isValidNonZeroCoordinate(candidateLatitude, candidateLongitude)) {
            return null
        }
        val snapped = StationAnchorResolver.buildIndex(
            stationVisits = dao.getAllStationVisits(),
            observations = dao.getAllObservations(),
            excludeObservationId = excludeObservationId
        ).snapStation(candidateLatitude, candidateLongitude)
        return if (snapped != null) {
            snapped.latitude to snapped.longitude
        } else {
            candidateLatitude to candidateLongitude
        }
    }

    private fun applyStationAnchorToObservation(
        observation: ObservationEntity,
        latitude: Double,
        longitude: Double
    ) {
        if (!StationAnchorResolver.isValidNonZeroCoordinate(latitude, longitude)) return
        ObservationGeometryHelper.applyObserverLocation(observation, latitude, longitude)
    }

    private fun normalizeUtmCode(raw: String): String =
        raw.trim().uppercase(java.util.Locale.ROOT).filterNot(Char::isWhitespace)

    private suspend fun codesForDate(
        dao: SurveyDao,
        utmCode: String,
        surveyDate: String
    ): List<String> {
        val (startMillis, endMillis) = SurveyNightClock.nightWindowMillis(surveyDate)
        return dao.getObservationCodesForStationUtmInRange(utmCode, startMillis, endMillis)
    }
}
