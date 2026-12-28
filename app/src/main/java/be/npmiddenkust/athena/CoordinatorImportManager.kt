package be.npmiddenkust.athena

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import be.npmiddenkust.athena.data.CoordinatorObservationEntity
import be.npmiddenkust.athena.data.CoordinatorSimultaneousLinkEntity
import be.npmiddenkust.athena.data.CoordinatorStationVisitEntity
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal enum class ImportStrategy {
    REPLACE_OBSERVER,
    MERGE_PARTIAL,
    IMPORT_AS_NEW_OBSERVER
}

internal data class ScannedImportFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

internal data class CoordinatorSubmissionOverview(
    val submission: CoordinatorSubmissionEntity,
    val countedUtmCodes: List<String>,
    val assignedUtmCodes: List<String>,
    val stationVisitCount: Int,
    val simultaneousLinkCount: Int
)

internal data class ParsedObservationRecord(
    val originalObservationId: String,
    val surveyYear: Int,
    val surveyDate: String,
    val roundNumber: Int,
    val observationCode: String,
    val observationTime: String,
    val observedAtMillis: Long,
    val species: String,
    val individualCount: Int,
    val behaviorType: String,
    val observationType: String,
    val simultaneous: Boolean,
    val simultaneousGroupId: String,
    val triggerPhase: String,
    val responseLatencySeconds: Int,
    val hasCoordinates: Boolean,
    val latitude: Double,
    val longitude: Double,
    val hasObserverCoordinates: Boolean,
    val observerLatitude: Double,
    val observerLongitude: Double,
    val utmCode: String,
    val utmQuadrant: String,
    val stationUtmCode: String,
    val headingDegrees: Double,
    val distanceMeters: Double,
    val hasDistance: Boolean,
    val directionAndDistance: String,
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val windBeaufort: Int,
    val windSpeedMs: Double,
    val moonPhase: String,
    val notes: String
)

internal data class ParsedStationVisitRecord(
    val originalVisitId: String,
    val surveyYear: Int,
    val roundNumber: Int,
    val utmCode: String,
    val quadrant: String,
    val surveyDate: String,
    val latitude: Double,
    val longitude: Double,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val playbackDurationSeconds: Int,
    val outcome: String,
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val windBeaufort: Int,
    val windSpeedMs: Double,
    val moonPhase: String,
    val notes: String
)

internal data class ParsedSimultaneousLinkRecord(
    val originalLinkId: String,
    val simultaneousGroupId: String,
    val origFromObservationId: String,
    val origToObservationId: String,
    val fromLatitude: Double,
    val fromLongitude: Double,
    val toLatitude: Double,
    val toLongitude: Double,
    val distanceMeters: Double,
    val linkStyle: String,
    val createdAtMillis: Long
)

internal data class ImportPreview(
    val sourceUri: Uri,
    val sourceFileName: String,
    val schemaVersion: Int,
    val candidateObserverKey: String,
    val dataSetId: String,
    val observerName: String,
    val observerEmail: String,
    val observerPhone: String,
    val municipality: String,
    val exportScope: String,
    val exportedAtMillis: Long,
    val assignedUtmCodes: List<String>,
    val countedUtmCodes: List<String>,
    val observations: List<ParsedObservationRecord>,
    val stationVisits: List<ParsedStationVisitRecord>,
    val simultaneousLinks: List<ParsedSimultaneousLinkRecord>,
    val nullVisitCount: Int,
    val existingSubmission: CoordinatorSubmissionEntity?,
    val existingStationVisitCount: Int,
    val existingSimultaneousLinkCount: Int,
    val existingCountedUtmCodes: List<String>,
    val matchedExistingByIdentity: Boolean
) {
    val isPartial: Boolean
        get() = exportScope.equals(CoordinatorSubmissionEntity.SCOPE_PARTIAL, ignoreCase = true)

    val isUpdate: Boolean
        get() = existingSubmission != null

    val observationCount: Int
        get() = observations.size

    val stationVisitCount: Int
        get() = stationVisits.size

    val simultaneousLinkCount: Int
        get() = simultaneousLinks.size
}

internal data class ImportCommitResult(
    val observerKey: String,
    val observerName: String,
    val strategy: ImportStrategy,
    val observationCount: Int,
    val stationVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCount: Int
)

internal object CoordinatorImportManager {
    private const val EXPECTED_SCHEMA = "be.npmiddenkust.athena.project-data"
    private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024
    private const val UNKNOWN_OBSERVER_NAME = "Onbekende waarnemer"

    private data class ParsedRoundMeta(
        val id: String,
        val surveyYear: Int,
        val roundNumber: Int,
        val surveyDate: String,
        val observerName: String,
        val email: String,
        val phone: String,
        val municipality: String
    )

    private data class ParsedFieldVisitMeta(
        val id: String,
        val surveyYear: Int,
        val roundNumber: Int,
        val utmCode: String,
        val surveyDate: String,
        val stationLatitude: Double,
        val stationLongitude: Double,
        val startedAtMillis: Long,
        val createdAtMillis: Long
    )

    suspend fun loadSubmissionOverviews(context: Context): List<CoordinatorSubmissionOverview> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            SurveyDatabaseProvider.withDb(appContext) { db ->
                val dao = db.coordinatorDao()
                val submissions = dao.getAllSubmissions()
                submissions.map { submission ->
                    CoordinatorSubmissionOverview(
                        submission = submission,
                        countedUtmCodes = parseStringArrayJson(submission.countedUtmBlocksJson),
                        assignedUtmCodes = parseStringArrayJson(submission.assignedUtmBlocksJson),
                        stationVisitCount = dao.countStationVisitsForObserver(submission.observerKey),
                        simultaneousLinkCount = dao.countSimultaneousLinksForObserver(submission.observerKey)
                    )
                }
            }
        }

    suspend fun deleteSubmission(context: Context, observerKey: String): Boolean =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            val deleted = SurveyDatabaseProvider.withDb(appContext) { db ->
                db.coordinatorDao().deleteSubmissionByKey(observerKey) > 0
            }
            if (deleted) {
                ObservationDataEvents.notifyChanged()
            }
            deleted
        }

    suspend fun scanImportsFolder(context: Context): List<ScannedImportFile> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            if (!AthenaStorage.hasPersistedAccess(appContext)) return@withContext emptyList()
            val importsFolder = AthenaStorage.folder(appContext, "imports") ?: return@withContext emptyList()
            if (!importsFolder.exists() || !importsFolder.canRead()) return@withContext emptyList()

            importsFolder.listFiles()
                .asSequence()
                .filter { file ->
                    file.isFile && (file.name?.lowercase(Locale.ROOT)?.endsWith(".json") == true)
                }
                .map { file ->
                    ScannedImportFile(
                        uri = file.uri,
                        displayName = file.name ?: "inzending.json",
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified()
                    )
                }
                .sortedWith(compareByDescending<ScannedImportFile> { it.lastModifiedMillis }.thenBy { it.displayName })
                .toList()
        }

    suspend fun previewImport(context: Context, uri: Uri): ImportPreview =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            val sourceFileName = resolveDisplayName(appContext, uri)
            val rawJson = readTextWithLimit(appContext, uri)

            val root = try {
                JSONObject(rawJson)
            } catch (e: JSONException) {
                throw IllegalArgumentException(
                    "Bestand '$sourceFileName' is geen geldig JSON-bestand.",
                    e
                )
            }

            val schema = root.optString("schema", "").trim()
            if (schema != EXPECTED_SCHEMA) {
                throw IllegalArgumentException(
                    "Bestand '$sourceFileName' is geen Athena project-databestand (verwacht schema '$EXPECTED_SCHEMA')."
                )
            }

            val schemaVersion = root.optInt("schemaVersion", -1)
            if (schemaVersion !in 2..3) {
                throw IllegalArgumentException(
                    "Niet-ondersteunde Athena schemaversie ($schemaVersion) in '$sourceFileName'."
                )
            }

            val survey = root.optJSONObject("survey")
                ?: throw IllegalArgumentException(
                    "Bestand '$sourceFileName' mist het verplichte onderdeel 'survey'."
                )
            val user = root.optJSONObject("user")
            val exchange = root.optJSONObject("exchange")

            val roundsById = parseSurveyRounds(survey.optJSONArray("surveyRounds"))
            val firstRound = roundsById.values.firstOrNull()
            val fieldVisitsById = parseFieldVisits(survey.optJSONArray("fieldVisits"))

            val dataSetId = root.optString("dataSetId", "").trim()
            val observerName = firstNonBlank(
                exchange?.optString("observerName"),
                user?.optString("fullName"),
                firstRound?.observerName
            ).ifBlank { UNKNOWN_OBSERVER_NAME }
            val observerEmail = firstNonBlank(
                exchange?.optString("observerEmail"),
                user?.optString("email"),
                firstRound?.email
            )
            val observerPhone = firstNonBlank(
                user?.optString("phone"),
                firstRound?.phone
            )
            val municipality = firstNonBlank(
                user?.optJSONObject("address")?.optString("municipality"),
                firstRound?.municipality
            )

            val rawScope = exchange?.optString("exportScope", "")?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val exportScope = if (rawScope == CoordinatorSubmissionEntity.SCOPE_PARTIAL) {
                CoordinatorSubmissionEntity.SCOPE_PARTIAL
            } else {
                CoordinatorSubmissionEntity.SCOPE_FULL
            }

            val exportedAtMillis = parseIsoMillis(exchange?.optString("exportedAt"))
                ?: parseIsoMillis(root.optString("updatedAt"))
                ?: parseIsoMillis(root.optString("createdAt"))
                ?: System.currentTimeMillis()

            val observations = parseObservations(
                array = survey.optJSONArray("observations"),
                fieldVisitsById = fieldVisitsById,
                roundsById = roundsById
            )

            val stationVisits = parseStationVisitsWithFallback(
                stationVisitsArray = survey.optJSONArray("stationVisits"),
                fieldVisitsById = fieldVisitsById,
                observations = observations,
                rawObservationsArray = survey.optJSONArray("observations")
            )

            val simultaneousLinks = parseOrReconstructSimultaneousLinks(
                linksArray = survey.optJSONArray("simultaneousLinks"),
                observations = observations,
                defaultCreatedAtMillis = exportedAtMillis
            )

            val assignedUtmCodes = parseAssignedUtmCodes(survey.optJSONArray("assignedUtmBlocks"))
            val countedUtmCodes = computeCountedUtmCodes(
                exchangeCountedArray = exchange?.optJSONArray("countedUtmCodes"),
                observations = observations,
                stationVisits = stationVisits
            )
            val nullVisitCount = stationVisits.count {
                it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
            }

            val candidateObserverKey = deriveCandidateObserverKey(
                dataSetId = dataSetId,
                observerEmail = observerEmail,
                observerName = observerName,
                sourceFileName = sourceFileName
            )

            val match = SurveyDatabaseProvider.withDb(appContext) { db ->
                val dao = db.coordinatorDao()
                val allExisting = dao.getAllSubmissions()
                val resolved = findMatchingSubmission(
                    existing = allExisting,
                    dataSetId = dataSetId,
                    observerEmail = observerEmail,
                    observerName = observerName
                )
                val existingEntity = resolved.first
                val existingStationVisits = if (existingEntity != null) {
                    dao.countStationVisitsForObserver(existingEntity.observerKey)
                } else {
                    0
                }
                val existingLinks = if (existingEntity != null) {
                    dao.countSimultaneousLinksForObserver(existingEntity.observerKey)
                } else {
                    0
                }
                MatchLookupResult(
                    existingSubmission = existingEntity,
                    matchedByIdentity = resolved.second,
                    existingStationVisitCount = existingStationVisits,
                    existingSimultaneousLinkCount = existingLinks,
                    existingCountedUtmCodes = existingEntity?.let {
                        parseStringArrayJson(it.countedUtmBlocksJson)
                    }.orEmpty()
                )
            }

            ImportPreview(
                sourceUri = uri,
                sourceFileName = sourceFileName,
                schemaVersion = schemaVersion,
                candidateObserverKey = candidateObserverKey,
                dataSetId = dataSetId,
                observerName = observerName,
                observerEmail = observerEmail,
                observerPhone = observerPhone,
                municipality = municipality,
                exportScope = exportScope,
                exportedAtMillis = exportedAtMillis,
                assignedUtmCodes = assignedUtmCodes,
                countedUtmCodes = countedUtmCodes,
                observations = observations,
                stationVisits = stationVisits,
                simultaneousLinks = simultaneousLinks,
                nullVisitCount = nullVisitCount,
                existingSubmission = match.existingSubmission,
                existingStationVisitCount = match.existingStationVisitCount,
                existingSimultaneousLinkCount = match.existingSimultaneousLinkCount,
                existingCountedUtmCodes = match.existingCountedUtmCodes,
                matchedExistingByIdentity = match.matchedByIdentity
            )
        }

    suspend fun commitImport(
        context: Context,
        preview: ImportPreview,
        strategy: ImportStrategy
    ): ImportCommitResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val nowMillis = System.currentTimeMillis()

        val result = SurveyDatabaseProvider.withDb(appContext) { db ->
            val dao = db.coordinatorDao()
            var commitResult: ImportCommitResult? = null

            SurveyDatabaseProvider.withWriteTransaction(db) {
                val effectiveStrategy = if (strategy == ImportStrategy.MERGE_PARTIAL && preview.existingSubmission == null) {
                    ImportStrategy.REPLACE_OBSERVER
                } else {
                    strategy
                }

                val targetObserverKey = when (effectiveStrategy) {
                    ImportStrategy.REPLACE_OBSERVER, ImportStrategy.MERGE_PARTIAL ->
                        preview.existingSubmission?.observerKey ?: preview.candidateObserverKey
                    ImportStrategy.IMPORT_AS_NEW_OBSERVER ->
                        allocateUniqueObserverKey(dao, preview.candidateObserverKey)
                }

                val observationEntities = preview.observations.map { record ->
                    toObservationEntity(targetObserverKey, preview.observerName, record)
                }
                val stationVisitEntities = preview.stationVisits.map { record ->
                    toStationVisitEntity(targetObserverKey, preview.observerName, record)
                }
                val linkEntities = preview.simultaneousLinks.map { record ->
                    toSimultaneousLinkEntity(targetObserverKey, record)
                }

                when (effectiveStrategy) {
                    ImportStrategy.REPLACE_OBSERVER, ImportStrategy.IMPORT_AS_NEW_OBSERVER -> {
                        if (effectiveStrategy == ImportStrategy.REPLACE_OBSERVER &&
                            preview.existingSubmission != null
                        ) {
                            // CASCADE wist atomair alle eerdere observaties, standplaatsen én simultane pijlen.
                            dao.deleteSubmissionByKey(targetObserverKey)
                        }

                        val submission = CoordinatorSubmissionEntity().apply {
                            observerKey = targetObserverKey
                            dataSetId = preview.dataSetId
                            observerName = preview.observerName
                            observerEmail = preview.observerEmail
                            observerPhone = preview.observerPhone
                            municipality = preview.municipality
                            exportScope = preview.exportScope
                            exportedAtMillis = preview.exportedAtMillis
                            importedAtMillis = nowMillis
                            sourceFileName = preview.sourceFileName
                            assignedUtmBlocksJson = toJsonArrayString(preview.assignedUtmCodes)
                            countedUtmBlocksJson = toJsonArrayString(preview.countedUtmCodes)
                            observationCount = observationEntities.size
                            nullVisitCount = preview.nullVisitCount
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

                        commitResult = ImportCommitResult(
                            observerKey = targetObserverKey,
                            observerName = submission.observerName,
                            strategy = effectiveStrategy,
                            observationCount = observationEntities.size,
                            stationVisitCount = stationVisitEntities.size,
                            simultaneousLinkCount = linkEntities.size,
                            countedUtmCount = preview.countedUtmCodes.size
                        )
                    }

                    ImportStrategy.MERGE_PARTIAL -> {
                        val existing = dao.findSubmissionByKey(targetObserverKey) ?: preview.existingSubmission
                        val mergedAssigned = linkedSetOf<String>().apply {
                            existing?.let { addAll(parseStringArrayJson(it.assignedUtmBlocksJson)) }
                            addAll(preview.assignedUtmCodes)
                        }.sorted()

                        val initialSubmission = CoordinatorSubmissionEntity().apply {
                            observerKey = targetObserverKey
                            dataSetId = preview.dataSetId.ifBlank { existing?.dataSetId.orEmpty() }
                            observerName = preview.observerName.ifBlank { existing?.observerName.orEmpty() }
                            observerEmail = preview.observerEmail.ifBlank { existing?.observerEmail.orEmpty() }
                            observerPhone = preview.observerPhone.ifBlank { existing?.observerPhone.orEmpty() }
                            municipality = preview.municipality.ifBlank { existing?.municipality.orEmpty() }
                            exportScope = existing?.exportScope?.takeIf {
                                it == CoordinatorSubmissionEntity.SCOPE_FULL
                            } ?: preview.exportScope
                            exportedAtMillis = maxOf(preview.exportedAtMillis, existing?.exportedAtMillis ?: 0L)
                            importedAtMillis = nowMillis
                            sourceFileName = preview.sourceFileName
                            assignedUtmBlocksJson = toJsonArrayString(mergedAssigned)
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

                        // Herbereken simultane pijlen voor alle getroffen simultane groepen zodat
                        // samengevoegde deel-imports nooit halve of verouderde pijlen achterlaten.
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
                                .filter { it.hasCoordinates && isValidCoord(it.latitude, it.longitude) }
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
                            existing?.let { addAll(parseStringArrayJson(it.countedUtmBlocksJson)) }
                            addAll(preview.countedUtmCodes)
                            allMergedObservations.forEach { obs ->
                                val code = AthenaExchangeManager.normalizeUtmDisplayCode(
                                    obs.stationUtmCode.ifBlank { obs.utmCode }
                                )
                                if (code.isNotEmpty()) add(code)
                            }
                            allMergedVisits.forEach { visit ->
                                val code = AthenaExchangeManager.normalizeUtmDisplayCode(visit.utmCode)
                                if (code.isNotEmpty()) add(code)
                            }
                        }.sorted()

                        val mergedNullVisits = allMergedVisits.count {
                            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
                        }
                        val mergedLinksCount = dao.countSimultaneousLinksForObserver(targetObserverKey)

                        initialSubmission.countedUtmBlocksJson = toJsonArrayString(mergedCountedUtms)
                        initialSubmission.observationCount = allMergedObservations.size
                        initialSubmission.nullVisitCount = mergedNullVisits
                        dao.upsertSubmission(initialSubmission)

                        commitResult = ImportCommitResult(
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

            checkNotNull(commitResult) { "Importtransactie leverde geen resultaat op." }
        }

        ObservationDataEvents.notifyChanged()
        result
    }

    private data class MatchLookupResult(
        val existingSubmission: CoordinatorSubmissionEntity?,
        val matchedByIdentity: Boolean,
        val existingStationVisitCount: Int,
        val existingSimultaneousLinkCount: Int,
        val existingCountedUtmCodes: List<String>
    )

    private fun findMatchingSubmission(
        existing: List<CoordinatorSubmissionEntity>,
        dataSetId: String,
        observerEmail: String,
        observerName: String
    ): Pair<CoordinatorSubmissionEntity?, Boolean> {
        if (dataSetId.isNotBlank()) {
            val exact = existing.firstOrNull {
                it.dataSetId.equals(dataSetId, ignoreCase = false) ||
                    it.observerKey.equals(dataSetId, ignoreCase = false)
            }
            if (exact != null) {
                return exact to false
            }
        }

        val normalizedEmail = normalizeEmail(observerEmail)
        if (normalizedEmail.isNotEmpty()) {
            val emailMatch = existing.firstOrNull {
                normalizeEmail(it.observerEmail) == normalizedEmail
            }
            if (emailMatch != null) {
                return emailMatch to true
            }
        }

        val normalizedName = normalizeName(observerName)
        if (normalizedName.isNotEmpty() && normalizedName != normalizeName(UNKNOWN_OBSERVER_NAME)) {
            val nameMatch = existing.firstOrNull {
                normalizeName(it.observerName) == normalizedName
            }
            if (nameMatch != null) {
                return nameMatch to true
            }
        }

        return null to false
    }

    private suspend fun allocateUniqueObserverKey(
        dao: be.npmiddenkust.athena.data.CoordinatorDao,
        baseKey: String
    ): String {
        val cleanBase = baseKey.ifBlank { "observer:${UUID.randomUUID()}" }
        if (dao.findSubmissionByKey(cleanBase) == null) {
            return cleanBase
        }
        var suffix = 2
        while (true) {
            val candidate = "$cleanBase#$suffix"
            if (dao.findSubmissionByKey(candidate) == null) {
                return candidate
            }
            suffix++
        }
    }

    private fun deriveCandidateObserverKey(
        dataSetId: String,
        observerEmail: String,
        observerName: String,
        sourceFileName: String
    ): String {
        if (dataSetId.isNotBlank()) return dataSetId
        val email = normalizeEmail(observerEmail)
        if (email.isNotEmpty()) return "email:$email"
        val name = normalizeName(observerName)
        if (name.isNotEmpty() && name != normalizeName(UNKNOWN_OBSERVER_NAME)) {
            return "name:$name"
        }
        val cleanFile = sourceFileName.trim().lowercase(Locale.ROOT).ifBlank { UUID.randomUUID().toString() }
        return "file:$cleanFile"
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

    private fun parseSurveyRounds(array: JSONArray?): Map<String, ParsedRoundMeta> {
        if (array == null) return emptyMap()
        val result = LinkedHashMap<String, ParsedRoundMeta>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val key = id.ifBlank { "round-$i" }
            result[key] = ParsedRoundMeta(
                id = key,
                surveyYear = obj.optInt("year", obj.optInt("surveyYear", 0)),
                roundNumber = obj.optInt("roundNumber", 0),
                surveyDate = obj.optString("surveyDate", "").trim(),
                observerName = obj.optString("observerName", "").trim(),
                email = obj.optString("email", "").trim(),
                phone = obj.optString("phone", "").trim(),
                municipality = obj.optString("municipality", "").trim()
            )
        }
        return result
    }

    private fun parseFieldVisits(array: JSONArray?): Map<String, ParsedFieldVisitMeta> {
        if (array == null) return emptyMap()
        val result = LinkedHashMap<String, ParsedFieldVisitMeta>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val key = id.ifBlank { "field-visit-$i" }
            val loc = obj.optJSONObject("stationLocation") ?: obj.optJSONObject("location")
            val startedAt = parseIsoMillis(obj.optString("startedAt")) ?: 0L
            val createdAt = parseIsoMillis(obj.optString("createdAt")) ?: startedAt
            val refMillis = startedAt.takeIf { it > 0L } ?: createdAt
            val rawDate = obj.optString("surveyDate", "").trim()
            val surveyDate = rawDate.ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val surveyYear = obj.optInt("surveyYear", 0).takeIf { it > 0 }
                ?: parseYearFromDate(surveyDate)
                ?: if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else 0
            result[key] = ParsedFieldVisitMeta(
                id = key,
                surveyYear = surveyYear,
                roundNumber = obj.optInt("roundNumber", 0),
                utmCode = AthenaExchangeManager.normalizeUtmDisplayCode(obj.optString("utmCode", "")),
                surveyDate = surveyDate,
                stationLatitude = loc?.optDouble("latitude", 0.0)?.takeIf(Double::isFinite) ?: 0.0,
                stationLongitude = loc?.optDouble("longitude", 0.0)?.takeIf(Double::isFinite) ?: 0.0,
                startedAtMillis = startedAt,
                createdAtMillis = createdAt
            )
        }
        return result
    }

    private fun parseObservations(
        array: JSONArray?,
        fieldVisitsById: Map<String, ParsedFieldVisitMeta>,
        roundsById: Map<String, ParsedRoundMeta>
    ): List<ParsedObservationRecord> {
        if (array == null) return emptyList()
        val list = ArrayList<ParsedObservationRecord>(array.length())
        val seenIds = HashSet<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawId = obj.optString("id", "").trim().ifBlank { "obs-$i" }
            val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"

            val visitId = optNonNullString(obj, "visitId")
            val roundId = optNonNullString(obj, "roundId")
            val fieldVisit = fieldVisitsById[visitId]
            val roundMeta = roundsById[roundId]

            val observedAtMillis = parseIsoMillis(optNonNullString(obj, "observedAt"))
                ?: parseIsoMillis(optNonNullString(obj, "createdAt"))
                ?: 0L

            val surveyDate = firstNonBlank(
                optNonNullString(obj, "surveyDate"),
                fieldVisit?.surveyDate,
                if (observedAtMillis > 0L) SurveyNightClock.surveyNightDate(observedAtMillis) else "",
                roundMeta?.surveyDate
            )
            val resolvedSurveyYear = obj.optInt("surveyYear", 0).takeIf { it > 0 }
                ?: fieldVisit?.surveyYear?.takeIf { it > 0 }
                ?: roundMeta?.surveyYear?.takeIf { it > 0 }
                ?: observedAtMillis.takeIf { it > 0L }?.let { SurveyNightClock.surveyNightYear(it) }
                ?: parseYearFromDate(surveyDate)
                ?: 0

            val roundNumber = obj.optInt("roundNumber", 0).takeIf { it > 0 }
                ?: fieldVisit?.roundNumber?.takeIf { it > 0 }
                ?: roundMeta?.roundNumber?.takeIf { it > 0 }
                ?: 0

            val targetLocation = obj.optJSONObject("targetLocation")
            val targetLat = targetLocation?.optDouble("latitude", Double.NaN) ?: Double.NaN
            val targetLon = targetLocation?.optDouble("longitude", Double.NaN) ?: Double.NaN
            val hasCoordinates = targetLocation != null && isValidCoord(targetLat, targetLon)

            val utmObj = targetLocation?.optJSONObject("utm")
            val rawUtmCode = firstNonBlank(
                utmObj?.optString("blockCode"),
                utmObj?.optString("gridSquare"),
                optNonNullString(obj, "utmCode")
            )
            val normalizedUtmCode = AthenaExchangeManager.normalizeUtmDisplayCode(rawUtmCode)
            val utmQuadrant = firstNonBlank(
                utmObj?.optString("quadrant"),
                optNonNullString(obj, "utmQuadrant")
            )

            val stationUtmCode = AthenaExchangeManager.normalizeUtmDisplayCode(
                firstNonBlank(
                    optNonNullString(obj, "stationUtmCode"),
                    fieldVisit?.utmCode,
                    normalizedUtmCode
                )
            )

            val observerLocation = obj.optJSONObject("observerLocation")
            val obsLat = observerLocation?.optDouble("latitude", Double.NaN) ?: Double.NaN
            val obsLon = observerLocation?.optDouble("longitude", Double.NaN) ?: Double.NaN
            val hasObserverCoordinates = observerLocation != null && isValidCoord(obsLat, obsLon)

            val weather = obj.optJSONObject("weather")
            val windBeaufort = if (obj.has("windBeaufort") && !obj.isNull("windBeaufort")) {
                obj.optInt("windBeaufort", -1)
            } else {
                weather?.optInt("windBeaufort", -1) ?: -1
            }
            val windSpeedMs = if (obj.has("windSpeedMs") && !obj.isNull("windSpeedMs")) {
                obj.optDouble("windSpeedMs", -1.0).takeIf(Double::isFinite) ?: -1.0
            } else {
                weather?.optDouble("windSpeedMs", -1.0)?.takeIf(Double::isFinite) ?: -1.0
            }

            val headingDegrees = obj.optDouble("headingDegrees", 0.0).takeIf(Double::isFinite) ?: 0.0
            val distanceMeters = obj.optDouble("distanceMeters", 0.0).takeIf(Double::isFinite) ?: 0.0
            val hasDistance = obj.optBoolean("hasDistance", false)

            list.add(
                ParsedObservationRecord(
                    originalObservationId = originalId,
                    surveyYear = resolvedSurveyYear,
                    surveyDate = surveyDate,
                    roundNumber = roundNumber,
                    observationCode = optNonNullString(obj, "observationCode"),
                    observationTime = optNonNullString(obj, "observationTime"),
                    observedAtMillis = observedAtMillis,
                    species = optNonNullString(obj, "species").ifBlank { "Steenuil" },
                    individualCount = obj.optInt("individualCount", 1).coerceAtLeast(1),
                    behaviorType = optNonNullString(obj, "behaviorType"),
                    observationType = optNonNullString(obj, "observationType"),
                    simultaneous = obj.optBoolean("simultaneous", false),
                    simultaneousGroupId = optNonNullString(obj, "simultaneousGroupId"),
                    triggerPhase = optNonNullString(obj, "triggerPhase"),
                    responseLatencySeconds = obj.optInt("responseLatencySeconds", -1),
                    hasCoordinates = hasCoordinates,
                    latitude = if (hasCoordinates) targetLat else 0.0,
                    longitude = if (hasCoordinates) targetLon else 0.0,
                    hasObserverCoordinates = hasObserverCoordinates,
                    observerLatitude = if (hasObserverCoordinates) obsLat else 0.0,
                    observerLongitude = if (hasObserverCoordinates) obsLon else 0.0,
                    utmCode = normalizedUtmCode,
                    utmQuadrant = utmQuadrant,
                    stationUtmCode = stationUtmCode,
                    headingDegrees = headingDegrees,
                    distanceMeters = distanceMeters,
                    hasDistance = hasDistance,
                    directionAndDistance = optNonNullString(obj, "directionAndDistance"),
                    temperatureC = weather?.optString("temperatureC", "")?.trim().orEmpty(),
                    precipitation = weather?.optString("precipitation", "")?.trim().orEmpty(),
                    cloudCover = weather?.optString("cloudCover", "")?.trim().orEmpty(),
                    wind = weather?.optString("wind", "")?.trim().orEmpty(),
                    windBeaufort = windBeaufort,
                    windSpeedMs = windSpeedMs,
                    moonPhase = weather?.optString("moonPhase", "")?.trim().orEmpty(),
                    notes = optNonNullString(obj, "notes")
                )
            )
        }
        return list
    }

    private fun parseStationVisitsWithFallback(
        stationVisitsArray: JSONArray?,
        fieldVisitsById: Map<String, ParsedFieldVisitMeta>,
        observations: List<ParsedObservationRecord>,
        rawObservationsArray: JSONArray?
    ): List<ParsedStationVisitRecord> {
        if (stationVisitsArray != null && stationVisitsArray.length() > 0) {
            val visits = ArrayList<ParsedStationVisitRecord>(stationVisitsArray.length())
            val seenIds = HashSet<String>()
            for (i in 0 until stationVisitsArray.length()) {
                val obj = stationVisitsArray.optJSONObject(i) ?: continue
                val rawId = obj.optString("id", "").trim().ifBlank { "sv-$i" }
                val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"
                val parentVisitId = optNonNullString(obj, "visitId")
                val fieldVisit = fieldVisitsById[parentVisitId]

                val startedAt = parseIsoMillis(optNonNullString(obj, "startedAt")) ?: 0L
                val endedAt = parseIsoMillis(optNonNullString(obj, "endedAt")) ?: 0L
                val createdAt = parseIsoMillis(optNonNullString(obj, "createdAt")) ?: 0L
                val refMillis = startedAt.takeIf { it > 0L } ?: createdAt

                val surveyDate = firstNonBlank(
                    optNonNullString(obj, "surveyDate"),
                    fieldVisit?.surveyDate,
                    if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
                )
                val surveyYear = obj.optInt("surveyYear", 0).takeIf { it > 0 }
                    ?: fieldVisit?.surveyYear?.takeIf { it > 0 }
                    ?: if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else 0
                val resolvedYear = if (surveyYear > 0) surveyYear else parseYearFromDate(surveyDate) ?: 0

                val roundNumber = obj.optInt("roundNumber", 0).takeIf { it > 0 }
                    ?: fieldVisit?.roundNumber?.takeIf { it > 0 }
                    ?: 0
                val utmCode = AthenaExchangeManager.normalizeUtmDisplayCode(
                    firstNonBlank(optNonNullString(obj, "utmCode"), fieldVisit?.utmCode)
                )

                val loc = obj.optJSONObject("location")
                val lat = loc?.optDouble("latitude", Double.NaN)?.takeIf(Double::isFinite)
                    ?: fieldVisit?.stationLatitude
                    ?: 0.0
                val lon = loc?.optDouble("longitude", Double.NaN)?.takeIf(Double::isFinite)
                    ?: fieldVisit?.stationLongitude
                    ?: 0.0

                val weather = obj.optJSONObject("weather")
                visits.add(
                    ParsedStationVisitRecord(
                        originalVisitId = originalId,
                        surveyYear = resolvedYear,
                        roundNumber = roundNumber,
                        utmCode = utmCode,
                        quadrant = optNonNullString(obj, "quadrant"),
                        surveyDate = surveyDate,
                        latitude = if (isValidCoord(lat, lon)) lat else 0.0,
                        longitude = if (isValidCoord(lat, lon)) lon else 0.0,
                        startedAtMillis = startedAt,
                        endedAtMillis = endedAt,
                        playbackDurationSeconds = obj.optInt("playbackDurationSeconds", 0).coerceAtLeast(0),
                        outcome = optNonNullString(obj, "outcome").ifBlank {
                            StationVisitEntity.OUTCOME_NO_RESPONSE
                        },
                        temperatureC = weather?.optString("temperatureC", "")?.trim().orEmpty(),
                        precipitation = weather?.optString("precipitation", "")?.trim().orEmpty(),
                        cloudCover = weather?.optString("cloudCover", "")?.trim().orEmpty(),
                        wind = weather?.optString("wind", "")?.trim().orEmpty(),
                        windBeaufort = weather?.optInt("windBeaufort", -1) ?: -1,
                        windSpeedMs = weather?.optDouble("windSpeedMs", -1.0)?.takeIf(Double::isFinite) ?: -1.0,
                        moonPhase = weather?.optString("moonPhase", "")?.trim().orEmpty(),
                        notes = optNonNullString(obj, "notes")
                    )
                )
            }
            return visits
        }

        // Fallback voor oudere v2-bestanden zonder `stationVisits`: reconstrueer uit `fieldVisits`.
        if (fieldVisitsById.isEmpty()) return emptyList()

        val observedVisitIds = HashSet<String>()
        if (rawObservationsArray != null) {
            for (i in 0 until rawObservationsArray.length()) {
                val obj = rawObservationsArray.optJSONObject(i) ?: continue
                val vid = optNonNullString(obj, "visitId")
                if (vid.isNotEmpty()) observedVisitIds += vid
            }
        }
        val observedDatesByUtm = observations
            .mapNotNull { obs ->
                val utm = obs.stationUtmCode.ifBlank { obs.utmCode }
                if (utm.isNotBlank() && obs.surveyDate.isNotBlank()) utm to obs.surveyDate else null
            }
            .toSet()

        return fieldVisitsById.values.map { fv ->
            val hasObservation = fv.id in observedVisitIds ||
                (fv.utmCode.isNotBlank() && fv.surveyDate.isNotBlank() && (fv.utmCode to fv.surveyDate) in observedDatesByUtm)
            ParsedStationVisitRecord(
                originalVisitId = "fv:${fv.id}",
                surveyYear = fv.surveyYear,
                roundNumber = fv.roundNumber,
                utmCode = fv.utmCode,
                quadrant = "",
                surveyDate = fv.surveyDate,
                latitude = fv.stationLatitude,
                longitude = fv.stationLongitude,
                startedAtMillis = fv.startedAtMillis,
                endedAtMillis = 0L,
                playbackDurationSeconds = 0,
                outcome = if (hasObservation) {
                    StationVisitEntity.OUTCOME_OBSERVATION
                } else {
                    StationVisitEntity.OUTCOME_NO_RESPONSE
                },
                temperatureC = "",
                precipitation = "",
                cloudCover = "",
                wind = "",
                windBeaufort = -1,
                windSpeedMs = -1.0,
                moonPhase = "",
                notes = ""
            )
        }
    }

    private fun parseOrReconstructSimultaneousLinks(
        linksArray: JSONArray?,
        observations: List<ParsedObservationRecord>,
        defaultCreatedAtMillis: Long
    ): List<ParsedSimultaneousLinkRecord> {
        val result = ArrayList<ParsedSimultaneousLinkRecord>()
        val coveredGroupIds = HashSet<String>()
        val seenIds = HashSet<String>()

        if (linksArray != null && linksArray.length() > 0) {
            for (i in 0 until linksArray.length()) {
                val obj = linksArray.optJSONObject(i) ?: continue
                val fromLoc = obj.optJSONObject("fromLocation")
                val toLoc = obj.optJSONObject("toLocation")
                val fromLat = fromLoc?.optDouble("latitude", Double.NaN) ?: Double.NaN
                val fromLon = fromLoc?.optDouble("longitude", Double.NaN) ?: Double.NaN
                val toLat = toLoc?.optDouble("latitude", Double.NaN) ?: Double.NaN
                val toLon = toLoc?.optDouble("longitude", Double.NaN) ?: Double.NaN
                if (!isValidCoord(fromLat, fromLon) || !isValidCoord(toLat, toLon)) {
                    continue
                }

                val rawId = optNonNullString(obj, "id").ifBlank { "link-$i" }
                val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"
                val groupId = optNonNullString(obj, "simultaneousGroupId")
                if (groupId.isNotEmpty()) {
                    coveredGroupIds += groupId
                }
                val distance = obj.optDouble("distanceMeters", 0.0)
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val linkStyle = optNonNullString(obj, "linkStyle")
                    .ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
                val createdAt = parseIsoMillis(optNonNullString(obj, "createdAt")) ?: defaultCreatedAtMillis

                result.add(
                    ParsedSimultaneousLinkRecord(
                        originalLinkId = originalId,
                        simultaneousGroupId = groupId,
                        origFromObservationId = optNonNullString(obj, "fromObservationId"),
                        origToObservationId = optNonNullString(obj, "toObservationId"),
                        fromLatitude = fromLat,
                        fromLongitude = fromLon,
                        toLatitude = toLat,
                        toLongitude = toLon,
                        distanceMeters = distance,
                        linkStyle = linkStyle,
                        createdAtMillis = createdAt
                    )
                )
            }
        }

        // Backward-compatibility: reconstrueer voor oudere v2-bestanden (of ontbrekende groepen)
        // exact dezelfde dichtstbijzijnde-buur-pijlen via SimultaneousLinkBuilder.
        val groupedObservations = observations
            .filter { it.simultaneousGroupId.isNotBlank() && it.hasCoordinates && isValidCoord(it.latitude, it.longitude) }
            .groupBy { it.simultaneousGroupId }

        groupedObservations.forEach { (groupId, groupObs) ->
            if (groupId in coveredGroupIds || groupObs.size < 2) return@forEach
            val nodes = groupObs.map { obs ->
                SimultaneousNode(
                    id = obs.originalObservationId,
                    latitude = obs.latitude,
                    longitude = obs.longitude
                )
            }
            val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
            edges.forEach { edge ->
                val reconstructedId = "reconstructed::$groupId::${edge.fromId}::${edge.toId}"
                result.add(
                    ParsedSimultaneousLinkRecord(
                        originalLinkId = reconstructedId,
                        simultaneousGroupId = groupId,
                        origFromObservationId = edge.fromId,
                        origToObservationId = edge.toId,
                        fromLatitude = edge.fromLatitude,
                        fromLongitude = edge.fromLongitude,
                        toLatitude = edge.toLatitude,
                        toLongitude = edge.toLongitude,
                        distanceMeters = edge.distanceMeters,
                        linkStyle = SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW,
                        createdAtMillis = defaultCreatedAtMillis
                    )
                )
            }
        }

        return result
    }

    private fun parseAssignedUtmCodes(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val codes = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            val raw = when (val item = array.opt(i)) {
                is JSONObject -> firstNonBlank(item.optString("displayCode"), item.optString("code"))
                is String -> item
                else -> ""
            }
            val normalized = AthenaExchangeManager.normalizeUtmDisplayCode(raw)
            if (normalized.isNotEmpty()) codes += normalized
        }
        return codes.sorted()
    }

    private fun computeCountedUtmCodes(
        exchangeCountedArray: JSONArray?,
        observations: List<ParsedObservationRecord>,
        stationVisits: List<ParsedStationVisitRecord>
    ): List<String> {
        val codes = linkedSetOf<String>()
        if (exchangeCountedArray != null) {
            for (i in 0 until exchangeCountedArray.length()) {
                val normalized = AthenaExchangeManager.normalizeUtmDisplayCode(
                    exchangeCountedArray.optString(i, "")
                )
                if (normalized.isNotEmpty()) codes += normalized
            }
        }
        observations.forEach { obs ->
            val normalized = AthenaExchangeManager.normalizeUtmDisplayCode(
                obs.stationUtmCode.ifBlank { obs.utmCode }
            )
            if (normalized.isNotEmpty()) codes += normalized
        }
        stationVisits.forEach { visit ->
            val normalized = AthenaExchangeManager.normalizeUtmDisplayCode(visit.utmCode)
            if (normalized.isNotEmpty()) codes += normalized
        }
        return codes.sorted()
    }

    private fun readTextWithLimit(context: Context, uri: Uri): String {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Kon het gekozen bestand niet openen.")
        inputStream.use { stream ->
            val buffer = ByteArray(16 * 1024)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_IMPORT_BYTES) {
                    throw IllegalArgumentException(
                        "Bestand is groter dan 25 MB en kan niet als Athena-inzending worden geïmporteerd."
                    )
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        }
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.trim()
        return segment?.takeIf { it.isNotEmpty() } ?: "inzending.json"
    }

    private fun parseIsoMillis(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: return null
        runCatching {
            return Instant.parse(text).toEpochMilli()
        }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.ROOT).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(text)?.time?.let { return it }
            }
        }
        return null
    }

    private fun parseYearFromDate(surveyDate: String): Int? {
        if (surveyDate.length < 4) return null
        return surveyDate.substring(0, 4).toIntOrNull()?.takeIf { it in 1990..2100 }
    }

    private fun optNonNullString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun normalizeEmail(raw: String): String =
        raw.trim().lowercase(Locale.ROOT)

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    internal fun parseStringArrayJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optString(i, "").trim()
                if (item.isNotEmpty()) list.add(item)
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun toJsonArrayString(items: Collection<String>): String =
        JSONArray().apply { items.forEach { put(it) } }.toString()

    private fun isValidCoord(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lat in -90.0..90.0 && lon.isFinite() && lon in -180.0..180.0
}
