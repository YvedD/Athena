package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaFileStorage
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

enum class SurveyExportFormat(
    val mimeType: String,
    val safMimeType: String
) {
    CSV("text/csv", "text/csv"),
    GEOJSON("application/geo+json", "application/geo+json")
}

data class SurveyExportPayload(
    val format: SurveyExportFormat,
    val fileName: String,
    val content: String,
    val observationCount: Int,
    val nullVisitCount: Int,
    val featureCount: Int
)

sealed class SurveyExportResult {
    data object Empty : SurveyExportResult()

    data class SavedToSaf(
        val fileName: String,
        val displayPath: String,
        val observationCount: Int,
        val nullVisitCount: Int,
        val featureCount: Int
    ) : SurveyExportResult()

    data class RequiresManualDestination(
        val payload: SurveyExportPayload
    ) : SurveyExportResult()
}

data class SurveyExportSourceData(
    val observations: List<ObservationEntity>,
    val stationVisits: List<StationVisitEntity>,
    val fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
    val roundsById: Map<String, SurveyRoundEntity>,
    val simultaneousLinks: List<SimultaneousLinkEntity>,
    val plannedStations: List<PlannedStationEntity> = emptyList()
)

data class UnifiedObservationRecord(
    val id: String,
    val observerKey: String,
    val observerName: String,
    val nightDate: String,
    val time: String,
    val roundNumber: Int,
    val stationUtmCode: String,
    val utmCode: String,
    val utmQuadrant: String,
    val mgrs: String,
    val observationCode: String,
    val species: String,
    val individualCount: Int,
    val observationType: String,
    val behaviorType: String,
    val triggerPhase: String,
    val responseLatencySeconds: Int,
    val simultaneous: Boolean,
    val simultaneousGroupId: String,
    val hasHeading: Boolean,
    val headingDegrees: Double,
    val hasDistance: Boolean,
    val distanceMeters: Double,
    val directionAndDistance: String,
    val hasCoordinates: Boolean,
    val latitude: Double,
    val longitude: Double,
    val hasObserverCoordinates: Boolean,
    val observerLatitude: Double,
    val observerLongitude: Double,
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val windBeaufort: Int,
    val moonPhase: String,
    val notes: String
)

data class UnifiedStationVisitRecord(
    val id: String,
    val visitId: String,
    val observerKey: String,
    val observerName: String,
    val surveyYear: Int,
    val roundNumber: Int,
    val utmCode: String,
    val quadrant: String,
    val nightDate: String,
    val time: String,
    val latitude: Double,
    val longitude: Double,
    val playbackDurationSeconds: Int,
    val outcome: String,
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val windBeaufort: Int,
    val moonPhase: String,
    val notes: String
)

data class UnifiedSimultaneousLinkRecord(
    val id: String,
    val observerKey: String,
    val observerName: String,
    val simultaneousGroupId: String,
    val fromObservationId: String,
    val toObservationId: String,
    val fromLatitude: Double,
    val fromLongitude: Double,
    val toLatitude: Double,
    val toLongitude: Double,
    val distanceMeters: Double,
    val linkStyle: String
)

data class CoordinatorExportSourceData(
    val observations: List<UnifiedObservationRecord>,
    val stationVisits: List<UnifiedStationVisitRecord>,
    val simultaneousLinks: List<UnifiedSimultaneousLinkRecord>
)

/**
 * Multiplatform coördinator voor CSV- en GeoJSON-export (individueel én coördinator-totaal).
 */
@OptIn(ExperimentalTime::class)
class SurveyExportCoordinator(
    private val database: AthenaDatabase,
    private val userProfileRepository: UserProfileRepository,
    private val fileStorage: AthenaFileStorage? = null
) {
    suspend fun export(format: SurveyExportFormat): SurveyExportResult = withContext(Dispatchers.IO) {
        val data = loadSourceData()
        val nullVisits = data.stationVisits.filter {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }
        val isGeoJsonWithPlannedOnly = format == SurveyExportFormat.GEOJSON && data.plannedStations.isNotEmpty()
        if (data.observations.isEmpty() && data.stationVisits.isEmpty() && !isGeoJsonWithPlannedOnly) {
            return@withContext SurveyExportResult.Empty
        }

        val timestamp = formatTimestampNow()
        val payload = when (format) {
            SurveyExportFormat.CSV -> {
                val content = CsvSurveyExporter.buildCsv(data, nullVisits)
                SurveyExportPayload(
                    format = format,
                    fileName = "athena-waarnemingen-$timestamp.csv",
                    content = content,
                    observationCount = data.observations.size,
                    nullVisitCount = nullVisits.size,
                    featureCount = 0
                )
            }
            SurveyExportFormat.GEOJSON -> {
                val (content, featureCount) = GeoJsonSurveyExporter.buildGeoJson(data)
                SurveyExportPayload(
                    format = format,
                    fileName = "athena-kaart-$timestamp.geojson",
                    content = content,
                    observationCount = data.observations.size,
                    nullVisitCount = nullVisits.size,
                    featureCount = featureCount
                )
            }
        }

        tryWriteToStorage(payload)
    }

    suspend fun exportCoordinatorDataset(
        format: SurveyExportFormat,
        includeOwnData: Boolean
    ): SurveyExportResult = withContext(Dispatchers.IO) {
        val data = loadCoordinatorSourceData(includeOwnData)
        val nullVisits = data.stationVisits.filter {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }
        if (data.observations.isEmpty() && data.stationVisits.isEmpty()) {
            return@withContext SurveyExportResult.Empty
        }

        val timestamp = formatTimestampNow()
        val payload = when (format) {
            SurveyExportFormat.CSV -> {
                val content = CsvSurveyExporter.buildCoordinatorCsv(data, nullVisits)
                SurveyExportPayload(
                    format = format,
                    fileName = "athena-totaal-waarnemingen-$timestamp.csv",
                    content = content,
                    observationCount = data.observations.size,
                    nullVisitCount = nullVisits.size,
                    featureCount = 0
                )
            }
            SurveyExportFormat.GEOJSON -> {
                val (content, featureCount) = GeoJsonSurveyExporter.buildCoordinatorGeoJson(data)
                SurveyExportPayload(
                    format = format,
                    fileName = "athena-totaal-kaart-$timestamp.geojson",
                    content = content,
                    observationCount = data.observations.size,
                    nullVisitCount = nullVisits.size,
                    featureCount = featureCount
                )
            }
        }

        tryWriteToStorage(payload)
    }

    private suspend fun tryWriteToStorage(payload: SurveyExportPayload): SurveyExportResult {
        val storage = fileStorage
        if (storage != null && storage.isStorageReady()) {
            val savedPath = storage.writeText(
                folder = "exports",
                fileName = payload.fileName,
                content = payload.content,
                mimeType = payload.format.safMimeType,
                atomic = false
            )
            if (savedPath != null) {
                val writtenName = savedPath.substringAfterLast('/')
                return SurveyExportResult.SavedToSaf(
                    fileName = writtenName,
                    displayPath = savedPath,
                    observationCount = payload.observationCount,
                    nullVisitCount = payload.nullVisitCount,
                    featureCount = payload.featureCount
                )
            }
        }
        return SurveyExportResult.RequiresManualDestination(payload)
    }

    private suspend fun loadSourceData(): SurveyExportSourceData {
        val dao = database.surveyDao()
        return SurveyExportSourceData(
            observations = dao.getAllObservations(),
            stationVisits = dao.getAllStationVisits(),
            fieldVisitsById = dao.getAllFieldSurveyVisits().associateBy { it.id },
            roundsById = dao.getAllSurveyRounds().associateBy { it.id },
            simultaneousLinks = dao.getAllSimultaneousLinks(),
            plannedStations = dao.getAllPlannedStations()
        )
    }

    private suspend fun loadCoordinatorSourceData(includeOwnData: Boolean): CoordinatorExportSourceData {
        val ownProfile = if (includeOwnData) userProfileRepository.read() else null
        val coordinatorDao = database.coordinatorDao()
        val submissionsByKey = coordinatorDao.getAllSubmissions().associateBy { it.observerKey }

        val observations = ArrayList<UnifiedObservationRecord>()
        val stationVisits = ArrayList<UnifiedStationVisitRecord>()
        val simultaneousLinks = ArrayList<UnifiedSimultaneousLinkRecord>()

        coordinatorDao.getAllCoordinatorObservations().forEach { obs ->
            val observerName = obs.observerName.ifBlank {
                submissionsByKey[obs.observerKey]?.observerName.orEmpty()
            }.ifBlank { "Onbekende waarnemer" }
            val nightDate = obs.surveyDate.ifBlank {
                if (obs.observedAtMillis > 0L) SurveyNightClock.surveyNightDate(obs.observedAtMillis) else ""
            }
            val time = obs.observationTime.ifBlank { CsvSurveyExporter.formatTime(obs.observedAtMillis) }
            val hasHeading = obs.headingDegrees.isFinite() &&
                (obs.hasDistance || obs.headingDegrees != 0.0 || obs.directionAndDistance.isNotBlank())
            observations.add(
                UnifiedObservationRecord(
                    id = obs.id,
                    observerKey = obs.observerKey,
                    observerName = observerName,
                    nightDate = nightDate,
                    time = time,
                    roundNumber = obs.roundNumber,
                    stationUtmCode = obs.stationUtmCode.ifBlank { obs.utmCode },
                    utmCode = obs.utmCode,
                    utmQuadrant = obs.utmQuadrant,
                    mgrs = "",
                    observationCode = obs.observationCode,
                    species = obs.species,
                    individualCount = obs.individualCount.coerceAtLeast(1),
                    observationType = obs.observationType,
                    behaviorType = obs.behaviorType.ifBlank { obs.observationType },
                    triggerPhase = obs.triggerPhase,
                    responseLatencySeconds = obs.responseLatencySeconds,
                    simultaneous = obs.simultaneous,
                    simultaneousGroupId = obs.simultaneousGroupId,
                    hasHeading = hasHeading,
                    headingDegrees = obs.headingDegrees,
                    hasDistance = obs.hasDistance,
                    distanceMeters = obs.distanceMeters,
                    directionAndDistance = obs.directionAndDistance,
                    hasCoordinates = obs.hasCoordinates,
                    latitude = obs.latitude,
                    longitude = obs.longitude,
                    hasObserverCoordinates = obs.hasObserverCoordinates,
                    observerLatitude = obs.observerLatitude,
                    observerLongitude = obs.observerLongitude,
                    temperatureC = obs.temperatureC,
                    precipitation = obs.precipitation,
                    cloudCover = obs.cloudCover,
                    wind = obs.wind,
                    windBeaufort = obs.windBeaufort,
                    moonPhase = obs.moonPhase,
                    notes = obs.notes
                )
            )
        }

        coordinatorDao.getAllCoordinatorStationVisits().forEach { visit ->
            val observerName = visit.observerName.ifBlank {
                submissionsByKey[visit.observerKey]?.observerName.orEmpty()
            }.ifBlank { "Onbekende waarnemer" }
            val nightDate = visit.surveyDate.ifBlank {
                if (visit.startedAtMillis > 0L) SurveyNightClock.surveyNightDate(visit.startedAtMillis) else ""
            }
            stationVisits.add(
                UnifiedStationVisitRecord(
                    id = visit.id,
                    visitId = visit.originalVisitId,
                    observerKey = visit.observerKey,
                    observerName = observerName,
                    surveyYear = visit.surveyYear,
                    roundNumber = visit.roundNumber,
                    utmCode = visit.utmCode,
                    quadrant = visit.quadrant,
                    nightDate = nightDate,
                    time = CsvSurveyExporter.formatTime(visit.startedAtMillis),
                    latitude = visit.latitude,
                    longitude = visit.longitude,
                    playbackDurationSeconds = visit.playbackDurationSeconds,
                    outcome = visit.outcome,
                    temperatureC = visit.temperatureC,
                    precipitation = visit.precipitation,
                    cloudCover = visit.cloudCover,
                    wind = visit.wind,
                    windBeaufort = visit.windBeaufort,
                    moonPhase = visit.moonPhase,
                    notes = visit.notes
                )
            )
        }

        coordinatorDao.getAllCoordinatorSimultaneousLinks().forEach { link ->
            val observerName = submissionsByKey[link.observerKey]?.observerName
                ?.ifBlank { "Onbekende waarnemer" } ?: "Onbekende waarnemer"
            simultaneousLinks.add(
                UnifiedSimultaneousLinkRecord(
                    id = link.id,
                    observerKey = link.observerKey,
                    observerName = observerName,
                    simultaneousGroupId = link.simultaneousGroupId,
                    fromObservationId = link.fromObservationId,
                    toObservationId = link.toObservationId,
                    fromLatitude = link.fromLatitude,
                    fromLongitude = link.fromLongitude,
                    toLatitude = link.toLatitude,
                    toLongitude = link.toLongitude,
                    distanceMeters = link.distanceMeters,
                    linkStyle = link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
                )
            )
        }

        if (includeOwnData) {
            val localKey = "__local__"
            val localObserverName = ownProfile?.fullName?.trim()
                ?.takeIf(String::isNotBlank) ?: "Eigen tellingen"
            val surveyDao = database.surveyDao()
            val fieldVisitsById = surveyDao.getAllFieldSurveyVisits().associateBy { it.id }
            val roundsById = surveyDao.getAllSurveyRounds().associateBy { it.id }

            surveyDao.getAllObservations().forEach { obs ->
                val nightDate = CsvSurveyExporter.resolveObservationNightDate(obs, fieldVisitsById, roundsById)
                val time = obs.observationTime.ifBlank {
                    CsvSurveyExporter.formatTime(obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis)
                }
                val fieldVisit = obs.visitId?.let(fieldVisitsById::get)
                val hasObsCoords = when {
                    obs.hasObserverCoordinates && CsvSurveyExporter.isValidCoord(obs.observerLatitude, obs.observerLongitude) -> true
                    fieldVisit != null && CsvSurveyExporter.isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) -> true
                    else -> false
                }
                val obsLat = when {
                    obs.hasObserverCoordinates && CsvSurveyExporter.isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                        obs.observerLatitude
                    fieldVisit != null && CsvSurveyExporter.isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                        fieldVisit.stationLatitude
                    else -> 0.0
                }
                val obsLon = when {
                    obs.hasObserverCoordinates && CsvSurveyExporter.isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                        obs.observerLongitude
                    fieldVisit != null && CsvSurveyExporter.isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                        fieldVisit.stationLongitude
                    else -> 0.0
                }
                observations.add(
                    UnifiedObservationRecord(
                        id = "$localKey::${obs.id}",
                        observerKey = localKey,
                        observerName = localObserverName,
                        nightDate = nightDate,
                        time = time,
                        roundNumber = obs.roundNumber,
                        stationUtmCode = obs.stationUtmCode.ifBlank { obs.utmCode },
                        utmCode = obs.utmCode,
                        utmQuadrant = obs.utmQuadrant,
                        mgrs = obs.mgrs,
                        observationCode = obs.observationCode,
                        species = obs.species,
                        individualCount = obs.individualCount.coerceAtLeast(1),
                        observationType = obs.observationType,
                        behaviorType = obs.behaviorType.ifBlank { obs.observationType },
                        triggerPhase = obs.triggerPhase,
                        responseLatencySeconds = obs.responseLatencySeconds,
                        simultaneous = obs.simultaneous,
                        simultaneousGroupId = obs.simultaneousGroupId,
                        hasHeading = CsvSurveyExporter.hasMeaningfulHeading(obs),
                        headingDegrees = obs.headingDegrees,
                        hasDistance = obs.hasDistance,
                        distanceMeters = obs.distanceMeters,
                        directionAndDistance = obs.directionAndDistance,
                        hasCoordinates = obs.hasCoordinates,
                        latitude = obs.latitude,
                        longitude = obs.longitude,
                        hasObserverCoordinates = hasObsCoords,
                        observerLatitude = obsLat,
                        observerLongitude = obsLon,
                        temperatureC = obs.temperatureC,
                        precipitation = obs.precipitation,
                        cloudCover = obs.cloudCover,
                        wind = obs.wind,
                        windBeaufort = obs.windBeaufort,
                        moonPhase = obs.moonPhase,
                        notes = obs.notes
                    )
                )
            }

            surveyDao.getAllStationVisits().forEach { visit ->
                val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
                val nightDate = visit.surveyDate.ifBlank {
                    if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
                }
                stationVisits.add(
                    UnifiedStationVisitRecord(
                        id = "$localKey::${visit.id}",
                        visitId = visit.visitId.orEmpty(),
                        observerKey = localKey,
                        observerName = localObserverName,
                        surveyYear = visit.surveyYear,
                        roundNumber = visit.roundNumber,
                        utmCode = visit.utmCode,
                        quadrant = visit.quadrant,
                        nightDate = nightDate,
                        time = CsvSurveyExporter.formatTime(refMillis),
                        latitude = visit.latitude,
                        longitude = visit.longitude,
                        playbackDurationSeconds = visit.playbackDurationSeconds,
                        outcome = visit.outcome,
                        temperatureC = visit.temperatureC,
                        precipitation = visit.precipitation,
                        cloudCover = visit.cloudCover,
                        wind = visit.wind,
                        windBeaufort = visit.windBeaufort,
                        moonPhase = visit.moonPhase,
                        notes = visit.notes
                    )
                )
            }

            surveyDao.getAllSimultaneousLinks().forEach { link ->
                simultaneousLinks.add(
                    UnifiedSimultaneousLinkRecord(
                        id = "$localKey::${link.id}",
                        observerKey = localKey,
                        observerName = localObserverName,
                        simultaneousGroupId = link.simultaneousGroupId,
                        fromObservationId = "$localKey::${link.fromObservationId}",
                        toObservationId = "$localKey::${link.toObservationId}",
                        fromLatitude = link.fromLatitude,
                        fromLongitude = link.fromLongitude,
                        toLatitude = link.toLatitude,
                        toLongitude = link.toLongitude,
                        distanceMeters = link.distanceMeters,
                        linkStyle = link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
                    )
                )
            }
        }

        return CoordinatorExportSourceData(
            observations = observations,
            stationVisits = stationVisits,
            simultaneousLinks = simultaneousLinks
        )
    }

    private fun formatTimestampNow(): String {
        val dt = Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds())
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return buildString {
            append(dt.year.toString().padStart(4, '0'))
            append(dt.month.number.toString().padStart(2, '0'))
            append(dt.day.toString().padStart(2, '0'))
            append('-')
            append(dt.hour.toString().padStart(2, '0'))
            append(dt.minute.toString().padStart(2, '0'))
        }
    }
}
