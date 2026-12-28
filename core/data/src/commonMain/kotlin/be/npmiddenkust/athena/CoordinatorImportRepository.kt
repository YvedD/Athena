package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.CoordinatorObservationEntity
import be.npmiddenkust.athena.data.CoordinatorSimultaneousLinkEntity
import be.npmiddenkust.athena.data.CoordinatorStationVisitEntity
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.runWriteTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

data class ResolvedImportPreview(
    val parsed: ParsedImportSubmission,
    val match: CoordinatorMatchResult
)

/**
 * Multiplatform repository voor het beheren, voorbeschouwen en atomair importeren
 * van waarnemersinzendingen in de coördinator-tabellen van [AthenaDatabase].
 */
@OptIn(ExperimentalTime::class)
class CoordinatorImportRepository(
    private val database: AthenaDatabase
) {
    private val dao
        get() = database.coordinatorDao()

    suspend fun loadSubmissionOverviews(): List<CoordinatorSubmissionOverview> =
        withContext(Dispatchers.IO) {
            val submissions = dao.getAllSubmissions()
            submissions.map { submission ->
                CoordinatorSubmissionOverview(
                    submission = submission,
                    countedUtmCodes = CoordinatorImportParser.parseStringArrayJson(submission.countedUtmBlocksJson),
                    assignedUtmCodes = CoordinatorImportParser.parseStringArrayJson(submission.assignedUtmBlocksJson),
                    stationVisitCount = dao.countStationVisitsForObserver(submission.observerKey),
                    simultaneousLinkCount = dao.countSimultaneousLinksForObserver(submission.observerKey)
                )
            }
        }

    suspend fun deleteSubmission(observerKey: String): Boolean = withContext(Dispatchers.IO) {
        val deleted = dao.deleteSubmissionByKey(observerKey) > 0
        if (deleted) {
            ObservationDataEvents.notifyChanged()
        }
        deleted
    }

    suspend fun previewFromJson(
        rawJson: String,
        sourceFileName: String
    ): ResolvedImportPreview = withContext(Dispatchers.IO) {
        val parsed = CoordinatorImportParser.parseJson(rawJson, sourceFileName)
        val match = CoordinatorImportMatcher.lookupMatch(
            dao = dao,
            dataSetId = parsed.dataSetId,
            observerEmail = parsed.observerEmail,
            observerName = parsed.observerName
        )
        ResolvedImportPreview(parsed = parsed, match = match)
    }

    suspend fun commitImport(
        parsed: ParsedImportSubmission,
        existingSubmission: CoordinatorSubmissionEntity?,
        strategy: ImportStrategy
    ): ImportCommitResult = withContext(Dispatchers.IO) {
        val nowMillis = Clock.System.now().toEpochMilliseconds()
        val result = database.runWriteTransaction {
            val effectiveStrategy = if (strategy == ImportStrategy.MERGE_PARTIAL && existingSubmission == null) {
                ImportStrategy.REPLACE_OBSERVER
            } else {
                strategy
            }

            val targetObserverKey = when (effectiveStrategy) {
                ImportStrategy.REPLACE_OBSERVER, ImportStrategy.MERGE_PARTIAL ->
                    existingSubmission?.observerKey ?: parsed.candidateObserverKey
                ImportStrategy.IMPORT_AS_NEW_OBSERVER ->
                    CoordinatorImportMatcher.allocateUniqueObserverKey(dao, parsed.candidateObserverKey)
            }

            val observationEntities = parsed.observations.map { record ->
                toObservationEntity(targetObserverKey, parsed.observerName, record)
            }
            val stationVisitEntities = parsed.stationVisits.map { record ->
                toStationVisitEntity(targetObserverKey, parsed.observerName, record)
            }
            val linkEntities = parsed.simultaneousLinks.map { record ->
                toSimultaneousLinkEntity(targetObserverKey, record)
            }

            when (effectiveStrategy) {
                ImportStrategy.REPLACE_OBSERVER, ImportStrategy.IMPORT_AS_NEW_OBSERVER -> {
                    if (effectiveStrategy == ImportStrategy.REPLACE_OBSERVER &&
                        existingSubmission != null
                    ) {
                        dao.deleteSubmissionByKey(targetObserverKey)
                    }

                    val submission = CoordinatorSubmissionEntity().apply {
                        observerKey = targetObserverKey
                        dataSetId = parsed.dataSetId
                        observerName = parsed.observerName
                        observerEmail = parsed.observerEmail
                        observerPhone = parsed.observerPhone
                        municipality = parsed.municipality
                        exportScope = parsed.exportScope
                        exportedAtMillis = parsed.exportedAtMillis
                        importedAtMillis = nowMillis
                        sourceFileName = parsed.sourceFileName
                        assignedUtmBlocksJson = CoordinatorImportParser.toJsonArrayString(parsed.assignedUtmCodes)
                        countedUtmBlocksJson = CoordinatorImportParser.toJsonArrayString(parsed.countedUtmCodes)
                        observationCount = observationEntities.size
                        nullVisitCount = parsed.nullVisitCount
                    }

                    dao.upsertSubmission(submission)
                    if (observationEntities.isNotEmpty()) {
                        dao.upsertObservations(observationEntities)
                    }
                    if (stationVisitEntities.isNotEmpty()) {
                        dao.upsertStationVisits(stationVisitEntities)
                    }
                    if (linkEntities.isNotEmpty()) {
                        dao.upsertSimultaneousLinks(linkEntities)
                    }

                    ImportCommitResult(
                        observerKey = targetObserverKey,
                        observerName = submission.observerName,
                        strategy = effectiveStrategy,
                        observationCount = observationEntities.size,
                        stationVisitCount = stationVisitEntities.size,
                        simultaneousLinkCount = linkEntities.size,
                        countedUtmCount = parsed.countedUtmCodes.size
                    )
                }

                ImportStrategy.MERGE_PARTIAL -> {
                    val existing = dao.findSubmissionByKey(targetObserverKey) ?: existingSubmission
                    val mergedAssigned = linkedSetOf<String>().apply {
                        existing?.let {
                            addAll(CoordinatorImportParser.parseStringArrayJson(it.assignedUtmBlocksJson))
                        }
                        addAll(parsed.assignedUtmCodes)
                    }.sorted()

                    val initialSubmission = CoordinatorSubmissionEntity().apply {
                        observerKey = targetObserverKey
                        dataSetId = parsed.dataSetId.ifBlank { existing?.dataSetId.orEmpty() }
                        observerName = parsed.observerName.ifBlank { existing?.observerName.orEmpty() }
                        observerEmail = parsed.observerEmail.ifBlank { existing?.observerEmail.orEmpty() }
                        observerPhone = parsed.observerPhone.ifBlank { existing?.observerPhone.orEmpty() }
                        municipality = parsed.municipality.ifBlank { existing?.municipality.orEmpty() }
                        exportScope = existing?.exportScope?.takeIf {
                            it == CoordinatorSubmissionEntity.SCOPE_FULL
                        } ?: parsed.exportScope
                        exportedAtMillis = maxOf(parsed.exportedAtMillis, existing?.exportedAtMillis ?: 0L)
                        importedAtMillis = nowMillis
                        sourceFileName = parsed.sourceFileName
                        assignedUtmBlocksJson = CoordinatorImportParser.toJsonArrayString(mergedAssigned)
                        countedUtmBlocksJson = existing?.countedUtmBlocksJson ?: "[]"
                        observationCount = existing?.observationCount ?: 0
                        nullVisitCount = existing?.nullVisitCount ?: 0
                    }
                    dao.upsertSubmission(initialSubmission)

                    if (observationEntities.isNotEmpty()) {
                        dao.upsertObservations(observationEntities)
                    }
                    if (stationVisitEntities.isNotEmpty()) {
                        dao.upsertStationVisits(stationVisitEntities)
                    }

                    val allMergedObservations = dao.getObservationsForObserver(targetObserverKey)
                    val allMergedVisits = dao.getStationVisitsForObserver(targetObserverKey)

                    val touchedGroupIds = linkedSetOf<String>()
                    observationEntities.forEach { obs ->
                        if (obs.simultaneousGroupId.isNotBlank()) {
                            touchedGroupIds += obs.simultaneousGroupId
                        }
                    }
                    linkEntities.forEach { link ->
                        if (link.simultaneousGroupId.isNotBlank()) {
                            touchedGroupIds += link.simultaneousGroupId
                        }
                    }

                    val incomingLinksByGroup = linkEntities.groupBy { it.simultaneousGroupId }
                    val mergedObsByGroup = allMergedObservations
                        .filter { it.simultaneousGroupId.isNotBlank() }
                        .groupBy { it.simultaneousGroupId }

                    touchedGroupIds.forEach { groupId ->
                        dao.deleteSimultaneousLinksForObserverGroup(targetObserverKey, groupId)
                        val groupObs = mergedObsByGroup[groupId].orEmpty()
                        val nodes = groupObs
                            .filter {
                                it.hasCoordinates &&
                                    CoordinatorImportParser.isValidCoord(it.latitude, it.longitude)
                            }
                            .map { obs ->
                                SimultaneousNode(
                                    id = obs.originalObservationId.ifBlank { obs.id },
                                    latitude = obs.latitude,
                                    longitude = obs.longitude
                                )
                            }
                        val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
                        val rebuiltLinks = if (edges.isNotEmpty()) {
                            edges.map { edge ->
                                val origLinkId = "merged::$groupId::${edge.fromId}::${edge.toId}"
                                CoordinatorSimultaneousLinkEntity().apply {
                                    id = "$targetObserverKey::$origLinkId"
                                    observerKey = targetObserverKey
                                    originalLinkId = origLinkId
                                    simultaneousGroupId = groupId
                                    fromObservationId = "$targetObserverKey::${edge.fromId}"
                                    toObservationId = "$targetObserverKey::${edge.toId}"
                                    fromLatitude = edge.fromLatitude
                                    fromLongitude = edge.fromLongitude
                                    toLatitude = edge.toLatitude
                                    toLongitude = edge.toLongitude
                                    distanceMeters = edge.distanceMeters
                                    linkStyle = SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW
                                    createdAtMillis = nowMillis
                                }
                            }
                        } else {
                            incomingLinksByGroup[groupId].orEmpty()
                        }
                        if (rebuiltLinks.isNotEmpty()) {
                            dao.upsertSimultaneousLinks(rebuiltLinks)
                        }
                    }

                    val ungroupedLinks = linkEntities.filter { it.simultaneousGroupId.isBlank() }
                    if (ungroupedLinks.isNotEmpty()) {
                        dao.upsertSimultaneousLinks(ungroupedLinks)
                    }

                    val mergedCountedUtms = linkedSetOf<String>().apply {
                        existing?.let {
                            addAll(CoordinatorImportParser.parseStringArrayJson(it.countedUtmBlocksJson))
                        }
                        addAll(parsed.countedUtmCodes)
                        allMergedObservations.forEach { obs ->
                            val code = ExchangeFilterEngine.normalizeUtmDisplayCode(
                                obs.stationUtmCode.ifBlank { obs.utmCode }
                            )
                            if (code.isNotEmpty()) add(code)
                        }
                        allMergedVisits.forEach { visit ->
                            val code = ExchangeFilterEngine.normalizeUtmDisplayCode(visit.utmCode)
                            if (code.isNotEmpty()) add(code)
                        }
                    }.sorted()

                    val mergedNullVisits = allMergedVisits.count {
                        it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
                    }
                    val mergedLinksCount = dao.countSimultaneousLinksForObserver(targetObserverKey)

                    initialSubmission.countedUtmBlocksJson = CoordinatorImportParser.toJsonArrayString(mergedCountedUtms)
                    initialSubmission.observationCount = allMergedObservations.size
                    initialSubmission.nullVisitCount = mergedNullVisits
                    dao.upsertSubmission(initialSubmission)

                    ImportCommitResult(
                        observerKey = targetObserverKey,
                        observerName = initialSubmission.observerName,
                        strategy = effectiveStrategy,
                        observationCount = allMergedObservations.size,
                        stationVisitCount = allMergedVisits.size,
                        simultaneousLinkCount = mergedLinksCount,
                        countedUtmCount = mergedCountedUtms.size
                    )
                }
            }
        }
        ObservationDataEvents.notifyChanged()
        result
    }

    private fun toObservationEntity(
        targetObserverKey: String,
        observerName: String,
        record: ParsedObservationRecord
    ): CoordinatorObservationEntity =
        CoordinatorObservationEntity().apply {
            id = "$targetObserverKey::${record.originalObservationId}"
            observerKey = targetObserverKey
            originalObservationId = record.originalObservationId
            this.observerName = observerName
            surveyYear = record.surveyYear
            surveyDate = record.surveyDate
            roundNumber = record.roundNumber
            observationCode = record.observationCode
            observationTime = record.observationTime
            observedAtMillis = record.observedAtMillis
            species = record.species
            individualCount = record.individualCount
            behaviorType = record.behaviorType
            observationType = record.observationType
            simultaneous = record.simultaneous
            simultaneousGroupId = record.simultaneousGroupId
            triggerPhase = record.triggerPhase
            responseLatencySeconds = record.responseLatencySeconds
            hasCoordinates = record.hasCoordinates
            latitude = record.latitude
            longitude = record.longitude
            hasObserverCoordinates = record.hasObserverCoordinates
            observerLatitude = record.observerLatitude
            observerLongitude = record.observerLongitude
            utmCode = record.utmCode
            utmQuadrant = record.utmQuadrant
            stationUtmCode = record.stationUtmCode
            headingDegrees = record.headingDegrees
            distanceMeters = record.distanceMeters
            hasDistance = record.hasDistance
            directionAndDistance = record.directionAndDistance
            temperatureC = record.temperatureC
            precipitation = record.precipitation
            cloudCover = record.cloudCover
            wind = record.wind
            windBeaufort = record.windBeaufort
            windSpeedMs = record.windSpeedMs
            moonPhase = record.moonPhase
            notes = record.notes
        }

    private fun toStationVisitEntity(
        targetObserverKey: String,
        observerName: String,
        record: ParsedStationVisitRecord
    ): CoordinatorStationVisitEntity =
        CoordinatorStationVisitEntity().apply {
            id = "$targetObserverKey::${record.originalVisitId}"
            observerKey = targetObserverKey
            originalVisitId = record.originalVisitId
            this.observerName = observerName
            surveyYear = record.surveyYear
            roundNumber = record.roundNumber
            utmCode = record.utmCode
            quadrant = record.quadrant
            surveyDate = record.surveyDate
            latitude = record.latitude
            longitude = record.longitude
            startedAtMillis = record.startedAtMillis
            endedAtMillis = record.endedAtMillis
            playbackDurationSeconds = record.playbackDurationSeconds
            outcome = record.outcome
            temperatureC = record.temperatureC
            precipitation = record.precipitation
            cloudCover = record.cloudCover
            wind = record.wind
            windBeaufort = record.windBeaufort
            windSpeedMs = record.windSpeedMs
            moonPhase = record.moonPhase
            notes = record.notes
        }

    private fun toSimultaneousLinkEntity(
        targetObserverKey: String,
        record: ParsedSimultaneousLinkRecord
    ): CoordinatorSimultaneousLinkEntity =
        CoordinatorSimultaneousLinkEntity().apply {
            id = "$targetObserverKey::${record.originalLinkId}"
            observerKey = targetObserverKey
            originalLinkId = record.originalLinkId
            simultaneousGroupId = record.simultaneousGroupId
            fromObservationId = "$targetObserverKey::${record.origFromObservationId}"
            toObservationId = "$targetObserverKey::${record.origToObservationId}"
            fromLatitude = record.fromLatitude
            fromLongitude = record.fromLongitude
            toLatitude = record.toLatitude
            toLongitude = record.toLongitude
            distanceMeters = record.distanceMeters
            linkStyle = record.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
            createdAtMillis = record.createdAtMillis
        }
}
