package be.npmiddenkust.athena

import android.content.Context
import android.net.Uri
import android.util.Log
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

internal enum class SurveyExportFormat(
    val mimeType: String,
    val safMimeType: String
) {
    CSV("text/csv", "text/csv"),
    GEOJSON("application/geo+json", "application/geo+json")
}

internal data class SurveyExportPayload(
    val format: SurveyExportFormat,
    val fileName: String,
    val content: String,
    val observationCount: Int,
    val nullVisitCount: Int,
    val featureCount: Int
)

internal sealed class SurveyExportResult {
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

internal object SurveyExportManager {
    private const val TAG = "SurveyExportManager"
    private const val UTF8_BOM = "\uFEFF"
    private const val CSV_DELIMITER = ';'
    private const val CSV_CRLF = "\r\n"

    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val CSV_HEADERS = listOf(
        "record_type",
        "nachtdatum",
        "tijdstip",
        "ronde",
        "utm_hok",
        "kwadrant",
        "standplaats_lat",
        "standplaats_lon",
        "waarneming_code",
        "soort",
        "aantal",
        "roeptype",
        "reactiefase",
        "latentie_sec",
        "simultaan",
        "simultaan_groep",
        "richting_graden",
        "afstand_m",
        "uil_lat",
        "uil_lon",
        "temperatuur_c",
        "neerslag",
        "bewolking",
        "wind",
        "wind_beaufort",
        "maan",
        "opmerkingen"
    )

    private val COORDINATOR_CSV_HEADERS = listOf("waarnemer_naam") + CSV_HEADERS

    private data class ExportSourceData(
        val observations: List<ObservationEntity>,
        val stationVisits: List<StationVisitEntity>,
        val fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
        val roundsById: Map<String, SurveyRoundEntity>,
        val simultaneousLinks: List<SimultaneousLinkEntity>
    )

    private data class CsvSortableRow(
        val nightDate: String,
        val time: String,
        val recordTypeOrder: Int,
        val columns: List<String>
    )

    private data class UnifiedObservationRecord(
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

    private data class UnifiedStationVisitRecord(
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

    private data class UnifiedSimultaneousLinkRecord(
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

    private data class CoordinatorExportSourceData(
        val observations: List<UnifiedObservationRecord>,
        val stationVisits: List<UnifiedStationVisitRecord>,
        val simultaneousLinks: List<UnifiedSimultaneousLinkRecord>
    )

    /**
     * Bouwt de gevraagde export op Dispatchers.IO en schrijft deze direct naar
     * `Documents/Athena/exports/` indien SAF gekoppeld is; anders wordt de payload teruggegeven
     * voor handmatige opslag via CreateDocument / Share-sheet.
     */
    suspend fun export(
        context: Context,
        format: SurveyExportFormat
    ): SurveyExportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val data = loadSourceData(appContext)

        val nullVisits = data.stationVisits.filter {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }
        if (data.observations.isEmpty() && data.stationVisits.isEmpty()) {
            return@withContext SurveyExportResult.Empty
        }

        val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val payload = when (format) {
            SurveyExportFormat.CSV -> {
                val content = buildCsv(data, nullVisits)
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
                val (content, featureCount) = buildGeoJson(data)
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

        if (AthenaStorage.hasPersistedAccess(appContext)) {
            val exportsFolder = AthenaStorage.folder(appContext, "exports")
            if (exportsFolder != null && exportsFolder.canWrite()) {
                val writtenName = writeToSafFolder(appContext, exportsFolder, payload)
                return@withContext SurveyExportResult.SavedToSaf(
                    fileName = writtenName,
                    displayPath = "Documents/Athena/exports/$writtenName",
                    observationCount = payload.observationCount,
                    nullVisitCount = payload.nullVisitCount,
                    featureCount = payload.featureCount
                )
            }
        }

        SurveyExportResult.RequiresManualDestination(payload)
    }

    /**
     * Exporteert alle geïmporteerde waarnemersdata uit de coördinator-tabellen (optioneel
     * aangevuld met eigen lokale tellingen) naar één geconsolideerde CSV (met `waarnemer_naam`)
     * of één geconsolideerde GeoJSON (inclusief standplaatsen, peilingspijlen en simultane pijlen).
     */
    suspend fun exportCoordinatorDataset(
        context: Context,
        format: SurveyExportFormat,
        includeOwnData: Boolean
    ): SurveyExportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val data = loadCoordinatorSourceData(appContext, includeOwnData)

        val nullVisits = data.stationVisits.filter {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }
        if (data.observations.isEmpty() && data.stationVisits.isEmpty()) {
            return@withContext SurveyExportResult.Empty
        }

        val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val payload = when (format) {
            SurveyExportFormat.CSV -> {
                val content = buildCoordinatorCsv(data, nullVisits)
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
                val (content, featureCount) = buildCoordinatorGeoJson(data)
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

        if (AthenaStorage.hasPersistedAccess(appContext)) {
            val exportsFolder = AthenaStorage.folder(appContext, "exports")
            if (exportsFolder != null && exportsFolder.canWrite()) {
                val writtenName = writeToSafFolder(appContext, exportsFolder, payload)
                return@withContext SurveyExportResult.SavedToSaf(
                    fileName = writtenName,
                    displayPath = "Documents/Athena/exports/$writtenName",
                    observationCount = payload.observationCount,
                    nullVisitCount = payload.nullVisitCount,
                    featureCount = payload.featureCount
                )
            }
        }

        SurveyExportResult.RequiresManualDestination(payload)
    }

    /**
     * Schrijft de exportinhoud naar een door de gebruiker gekozen Document-URI (CreateDocument).
     */
    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        content: String
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val stream = try {
            appContext.contentResolver.openOutputStream(uri, "wt")
                ?: appContext.contentResolver.openOutputStream(uri)
        } catch (_: Exception) {
            appContext.contentResolver.openOutputStream(uri)
        } ?: throw IOException("Kon het exportbestand niet openen om te schrijven.")

        stream.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    private suspend fun loadSourceData(appContext: Context): ExportSourceData =
        SurveyDatabaseProvider.withDb(appContext) { db ->
            val dao = db.surveyDao()
            ExportSourceData(
                observations = dao.getAllObservations(),
                stationVisits = dao.getAllStationVisits(),
                fieldVisitsById = dao.getAllFieldSurveyVisits().associateBy { it.id },
                roundsById = dao.getAllSurveyRounds().associateBy { it.id },
                simultaneousLinks = dao.getAllSimultaneousLinks()
            )
        }

    private suspend fun loadCoordinatorSourceData(
        appContext: Context,
        includeOwnData: Boolean
    ): CoordinatorExportSourceData {
        val ownProfile = if (includeOwnData) UserProfileStore.read(appContext) else null
        return SurveyDatabaseProvider.withDb(appContext) { db ->
            val coordinatorDao = db.coordinatorDao()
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
                val time = obs.observationTime.ifBlank { formatTime(obs.observedAtMillis) }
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
                        time = formatTime(visit.startedAtMillis),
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
                val surveyDao = db.surveyDao()
                val fieldVisitsById = surveyDao.getAllFieldSurveyVisits().associateBy { it.id }
                val roundsById = surveyDao.getAllSurveyRounds().associateBy { it.id }

                surveyDao.getAllObservations().forEach { obs ->
                    val nightDate = resolveObservationNightDate(obs, fieldVisitsById, roundsById)
                    val time = obs.observationTime.ifBlank {
                        formatTime(obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis)
                    }
                    val fieldVisit = obs.visitId?.let(fieldVisitsById::get)
                    val hasObsCoords = when {
                        obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) -> true
                        fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) -> true
                        else -> false
                    }
                    val obsLat = when {
                        obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                            obs.observerLatitude
                        fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                            fieldVisit.stationLatitude
                        else -> 0.0
                    }
                    val obsLon = when {
                        obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                            obs.observerLongitude
                        fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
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
                            hasHeading = hasMeaningfulHeading(obs),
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
                            time = formatTime(refMillis),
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

            CoordinatorExportSourceData(
                observations = observations,
                stationVisits = stationVisits,
                simultaneousLinks = simultaneousLinks
            )
        }
    }

    private fun writeToSafFolder(
        context: Context,
        exportsFolder: androidx.documentfile.provider.DocumentFile,
        payload: SurveyExportPayload
    ): String {
        exportsFolder.findFile(payload.fileName)?.delete()
        val target = exportsFolder.createFile(payload.format.safMimeType, payload.fileName)
            ?: throw IOException("Kon '${payload.fileName}' niet aanmaken in Documents/Athena/exports.")

        val stream = try {
            context.contentResolver.openOutputStream(target.uri, "wt")
                ?: context.contentResolver.openOutputStream(target.uri)
        } catch (_: Exception) {
            context.contentResolver.openOutputStream(target.uri)
        } ?: throw IOException("Kon '${payload.fileName}' niet openen om te schrijven.")

        try {
            stream.use { output ->
                output.write(payload.content.toByteArray(Charsets.UTF_8))
                output.flush()
            }
        } catch (error: Exception) {
            runCatching { target.delete() }
            Log.e(TAG, "Schrijven van exportbestand naar SAF mislukt", error)
            throw error
        }
        return target.name ?: payload.fileName
    }

    private fun buildCsv(
        data: ExportSourceData,
        nullVisits: List<StationVisitEntity>
    ): String {
        val rows = ArrayList<CsvSortableRow>(data.observations.size + nullVisits.size)

        data.observations.forEach { obs ->
            val nightDate = resolveObservationNightDate(obs, data.fieldVisitsById, data.roundsById)
            val time = obs.observationTime.ifBlank {
                formatTime(obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis)
            }
            val fieldVisit = obs.visitId?.let(data.fieldVisitsById::get)
            val stationLat = when {
                obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                    formatCoord(obs.observerLatitude)
                fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                    formatCoord(fieldVisit.stationLatitude)
                else -> ""
            }
            val stationLon = when {
                obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                    formatCoord(obs.observerLongitude)
                fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                    formatCoord(fieldVisit.stationLongitude)
                else -> ""
            }
            val hasHeading = hasMeaningfulHeading(obs)

            rows.add(
                CsvSortableRow(
                    nightDate = nightDate,
                    time = time,
                    recordTypeOrder = 0,
                    columns = listOf(
                        StationVisitEntity.OUTCOME_OBSERVATION,
                        nightDate,
                        time,
                        obs.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        obs.stationUtmCode.ifBlank { obs.utmCode },
                        obs.utmQuadrant,
                        stationLat,
                        stationLon,
                        obs.observationCode,
                        obs.species,
                        obs.individualCount.coerceAtLeast(1).toString(),
                        obs.behaviorType.ifBlank { obs.observationType },
                        obs.triggerPhase,
                        if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else "",
                        if (obs.simultaneous) "true" else "false",
                        obs.simultaneousGroupId,
                        if (hasHeading) formatDecimal(obs.headingDegrees) else "",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) formatDecimal(obs.distanceMeters) else "",
                        if (obs.hasCoordinates && isValidCoord(obs.latitude, obs.longitude)) formatCoord(obs.latitude) else "",
                        if (obs.hasCoordinates && isValidCoord(obs.latitude, obs.longitude)) formatCoord(obs.longitude) else "",
                        obs.temperatureC,
                        obs.precipitation,
                        obs.cloudCover,
                        obs.wind,
                        if (obs.windBeaufort >= 0) obs.windBeaufort.toString() else "",
                        obs.moonPhase,
                        obs.notes
                    )
                )
            )
        }

        nullVisits.forEach { visit ->
            val refMillis = visit.startedAtMillis.takeIf { it > 0 } ?: visit.createdAtMillis
            val nightDate = visit.surveyDate.ifBlank {
                if (refMillis > 0) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val time = formatTime(refMillis)
            val validCoords = isValidNonZeroCoord(visit.latitude, visit.longitude)

            rows.add(
                CsvSortableRow(
                    nightDate = nightDate,
                    time = time,
                    recordTypeOrder = 1,
                    columns = listOf(
                        visit.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE },
                        nightDate,
                        time,
                        visit.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        visit.utmCode,
                        visit.quadrant,
                        if (validCoords) formatCoord(visit.latitude) else "",
                        if (validCoords) formatCoord(visit.longitude) else "",
                        "",
                        "",
                        "0",
                        "",
                        "",
                        "",
                        "false",
                        "",
                        "",
                        "",
                        "",
                        "",
                        visit.temperatureC,
                        visit.precipitation,
                        visit.cloudCover,
                        visit.wind,
                        if (visit.windBeaufort >= 0) visit.windBeaufort.toString() else "",
                        visit.moonPhase,
                        visit.notes
                    )
                )
            )
        }

        rows.sortWith(
            compareBy<CsvSortableRow>({ it.nightDate }, { it.time }, { it.recordTypeOrder })
        )

        return buildString {
            append(UTF8_BOM)
            appendCsvRow(CSV_HEADERS)
            rows.forEach { row ->
                appendCsvRow(row.columns)
            }
        }
    }

    private fun buildGeoJson(data: ExportSourceData): Pair<String, Int> {
        val features = JSONArray()

        // 1. Point-features voor bezochte standplaatsen (incl. NO_RESPONSE / OBSERVATION / ABORTED_*)
        data.stationVisits.forEach { visit ->
            if (!isValidNonZeroCoord(visit.latitude, visit.longitude)) return@forEach
            val refMillis = visit.startedAtMillis.takeIf { it > 0 } ?: visit.createdAtMillis
            val nightDate = visit.surveyDate.ifBlank {
                if (refMillis > 0) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val properties = JSONObject()
                .put("type", "station_visit")
                .put("id", visit.id)
                .put("visit_id", visit.visitId.orEmpty())
                .put("outcome", visit.outcome)
                .put("nachtdatum", nightDate)
                .put("tijdstip", formatTime(refMillis))
                .put("survey_year", visit.surveyYear)
                .put("ronde", visit.roundNumber)
                .put("utm_hok", visit.utmCode)
                .put("kwadrant", visit.quadrant)
                .put("playback_duration_sec", visit.playbackDurationSeconds)
                .put("temperatuur_c", visit.temperatureC)
                .put("neerslag", visit.precipitation)
                .put("bewolking", visit.cloudCover)
                .put("wind", visit.wind)
                .put(
                    "wind_beaufort",
                    if (visit.windBeaufort >= 0) visit.windBeaufort else JSONObject.NULL
                )
                .put("maan", visit.moonPhase)
                .put("opmerkingen", visit.notes)

            features.put(
                geoJsonFeature(
                    geometry = geoJsonPointGeometry(visit.longitude, visit.latitude),
                    properties = properties
                )
            )
        }

        // 2. Point-features voor elke waargenomen uil + 3. LineString-features voor richtingspijlen
        data.observations.forEach { obs ->
            if (!obs.hasCoordinates || !isValidCoord(obs.latitude, obs.longitude)) return@forEach
            val nightDate = resolveObservationNightDate(obs, data.fieldVisitsById, data.roundsById)
            val time = obs.observationTime.ifBlank {
                formatTime(obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis)
            }
            val hasHeading = hasMeaningfulHeading(obs)
            val stationUtm = obs.stationUtmCode.ifBlank { obs.utmCode }

            val properties = JSONObject()
                .put("type", "observation")
                .put("id", obs.id)
                .put("nachtdatum", nightDate)
                .put("tijdstip", time)
                .put("ronde", obs.roundNumber)
                .put("utm_hok", stationUtm)
                .put("uil_utm_hok", obs.utmCode)
                .put("kwadrant", obs.utmQuadrant)
                .put("mgrs", obs.mgrs)
                .put("waarneming_code", obs.observationCode)
                .put("soort", obs.species)
                .put("aantal", obs.individualCount.coerceAtLeast(1))
                .put("waarneming_type", obs.observationType)
                .put("roeptype", obs.behaviorType.ifBlank { obs.observationType })
                .put("reactiefase", obs.triggerPhase)
                .put(
                    "latentie_sec",
                    if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds else JSONObject.NULL
                )
                .put("simultaan", obs.simultaneous)
                .put("simultaan_groep", obs.simultaneousGroupId)
                .put(
                    "richting_graden",
                    if (hasHeading) obs.headingDegrees else JSONObject.NULL
                )
                .put(
                    "afstand_m",
                    if (obs.hasDistance && obs.distanceMeters.isFinite()) obs.distanceMeters else JSONObject.NULL
                )
                .put("richting_en_afstand", obs.directionAndDistance)
                .put(
                    "standplaats_lat",
                    if (obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude)) {
                        obs.observerLatitude
                    } else {
                        JSONObject.NULL
                    }
                )
                .put(
                    "standplaats_lon",
                    if (obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude)) {
                        obs.observerLongitude
                    } else {
                        JSONObject.NULL
                    }
                )
                .put("temperatuur_c", obs.temperatureC)
                .put("neerslag", obs.precipitation)
                .put("bewolking", obs.cloudCover)
                .put("wind", obs.wind)
                .put(
                    "wind_beaufort",
                    if (obs.windBeaufort >= 0) obs.windBeaufort else JSONObject.NULL
                )
                .put("maan", obs.moonPhase)
                .put("opmerkingen", obs.notes)

            features.put(
                geoJsonFeature(
                    geometry = geoJsonPointGeometry(obs.longitude, obs.latitude),
                    properties = properties
                )
            )

            // 3. Richtingspijl: standplaats -> uil
            if (obs.hasObserverCoordinates &&
                isValidCoord(obs.observerLatitude, obs.observerLongitude)
            ) {
                val arrowProps = JSONObject()
                    .put("type", "bearing_arrow")
                    .put("observation_id", obs.id)
                    .put("waarneming_code", obs.observationCode)
                    .put("soort", obs.species)
                    .put("nachtdatum", nightDate)
                    .put("tijdstip", time)
                    .put("ronde", obs.roundNumber)
                    .put("utm_hok", stationUtm)
                    .put(
                        "richting_graden",
                        if (hasHeading) obs.headingDegrees else JSONObject.NULL
                    )
                    .put(
                        "afstand_m",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) obs.distanceMeters else JSONObject.NULL
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            obs.observerLongitude,
                            obs.observerLatitude,
                            obs.longitude,
                            obs.latitude
                        ),
                        properties = arrowProps
                    )
                )
            }
        }

        // 4. Simultane koppelingen: eerst opgeslagen MST-links uit Room, met fallback voor oudere records
        val observationsById = data.observations.associateBy { it.id }
        val persistedGroupIds = HashSet<String>()

        data.simultaneousLinks
            .sortedWith(
                compareBy<SimultaneousLinkEntity>(
                    { it.simultaneousGroupId },
                    { it.fromObservationId },
                    { it.toObservationId },
                    { it.id }
                )
            )
            .forEach { link ->
                if (!isValidCoord(link.fromLatitude, link.fromLongitude) ||
                    !isValidCoord(link.toLatitude, link.toLongitude)
                ) {
                    return@forEach
                }
                if (link.simultaneousGroupId.isNotBlank()) {
                    persistedGroupIds += link.simultaneousGroupId
                }
                val obsA = observationsById[link.fromObservationId]
                val obsB = observationsById[link.toObservationId]
                val nightDate = obsA?.let {
                    resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                } ?: obsB?.let {
                    resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                }.orEmpty()
                val species = obsA?.species?.takeIf(String::isNotBlank)
                    ?: obsB?.species.orEmpty()
                val linkProps = JSONObject()
                    .put("type", "simultaneous_link")
                    .put("id", link.id)
                    .put("simultaan_groep", link.simultaneousGroupId)
                    .put("observation_id_a", link.fromObservationId)
                    .put("waarneming_code_a", obsA?.observationCode.orEmpty())
                    .put("observation_id_b", link.toObservationId)
                    .put("waarneming_code_b", obsB?.observationCode.orEmpty())
                    .put("nachtdatum", nightDate)
                    .put("soort", species)
                    .put(
                        "link_style",
                        link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
                    )
                    .put(
                        "afstand_m",
                        if (link.distanceMeters.isFinite() && link.distanceMeters >= 0.0) {
                            link.distanceMeters
                        } else {
                            JSONObject.NULL
                        }
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            link.fromLongitude,
                            link.fromLatitude,
                            link.toLongitude,
                            link.toLatitude
                        ),
                        properties = linkProps
                    )
                )
            }

        val fallbackSimultaneousGroups = data.observations
            .filter {
                it.hasCoordinates &&
                    isValidCoord(it.latitude, it.longitude) &&
                    it.simultaneousGroupId.isNotBlank() &&
                    it.simultaneousGroupId !in persistedGroupIds
            }
            .groupBy { it.simultaneousGroupId }

        fallbackSimultaneousGroups.toSortedMap().forEach { (groupId, groupMembers) ->
            val membersById = groupMembers.associateBy { it.id }
            val nodes = groupMembers.map { obs ->
                SimultaneousNode(obs.id, obs.latitude, obs.longitude)
            }
            val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
            edges.forEach { edge ->
                val a = membersById[edge.fromId]
                val b = membersById[edge.toId]
                val nightDate = a?.let {
                    resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                } ?: b?.let {
                    resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                }.orEmpty()
                val species = a?.species?.takeIf(String::isNotBlank)
                    ?: b?.species.orEmpty()
                val linkProps = JSONObject()
                    .put("type", "simultaneous_link")
                    .put("simultaan_groep", groupId)
                    .put("observation_id_a", edge.fromId)
                    .put("waarneming_code_a", a?.observationCode.orEmpty())
                    .put("observation_id_b", edge.toId)
                    .put("waarneming_code_b", b?.observationCode.orEmpty())
                    .put("nachtdatum", nightDate)
                    .put("soort", species)
                    .put("link_style", SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW)
                    .put(
                        "afstand_m",
                        if (edge.distanceMeters.isFinite() && edge.distanceMeters >= 0.0) {
                            edge.distanceMeters
                        } else {
                            JSONObject.NULL
                        }
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            edge.fromLongitude,
                            edge.fromLatitude,
                            edge.toLongitude,
                            edge.toLatitude
                        ),
                        properties = linkProps
                    )
                )
            }
        }

        val collection = JSONObject()
            .put("type", "FeatureCollection")
            .put("features", features)
        return collection.toString(2) to features.length()
    }

    private fun buildCoordinatorCsv(
        data: CoordinatorExportSourceData,
        nullVisits: List<UnifiedStationVisitRecord>
    ): String {
        val rows = ArrayList<CsvSortableRow>(data.observations.size + nullVisits.size)

        data.observations.forEach { obs ->
            val validStation = obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude)
            val validTarget = obs.hasCoordinates && isValidCoord(obs.latitude, obs.longitude)
            rows.add(
                CsvSortableRow(
                    nightDate = obs.nightDate,
                    time = obs.time,
                    recordTypeOrder = 0,
                    columns = listOf(
                        obs.observerName,
                        StationVisitEntity.OUTCOME_OBSERVATION,
                        obs.nightDate,
                        obs.time,
                        obs.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        obs.stationUtmCode.ifBlank { obs.utmCode },
                        obs.utmQuadrant,
                        if (validStation) formatCoord(obs.observerLatitude) else "",
                        if (validStation) formatCoord(obs.observerLongitude) else "",
                        obs.observationCode,
                        obs.species,
                        obs.individualCount.coerceAtLeast(1).toString(),
                        obs.behaviorType.ifBlank { obs.observationType },
                        obs.triggerPhase,
                        if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else "",
                        if (obs.simultaneous) "true" else "false",
                        obs.simultaneousGroupId,
                        if (obs.hasHeading) formatDecimal(obs.headingDegrees) else "",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) formatDecimal(obs.distanceMeters) else "",
                        if (validTarget) formatCoord(obs.latitude) else "",
                        if (validTarget) formatCoord(obs.longitude) else "",
                        obs.temperatureC,
                        obs.precipitation,
                        obs.cloudCover,
                        obs.wind,
                        if (obs.windBeaufort >= 0) obs.windBeaufort.toString() else "",
                        obs.moonPhase,
                        obs.notes
                    )
                )
            )
        }

        nullVisits.forEach { visit ->
            val validCoords = isValidNonZeroCoord(visit.latitude, visit.longitude)
            rows.add(
                CsvSortableRow(
                    nightDate = visit.nightDate,
                    time = visit.time,
                    recordTypeOrder = 1,
                    columns = listOf(
                        visit.observerName,
                        visit.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE },
                        visit.nightDate,
                        visit.time,
                        visit.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        visit.utmCode,
                        visit.quadrant,
                        if (validCoords) formatCoord(visit.latitude) else "",
                        if (validCoords) formatCoord(visit.longitude) else "",
                        "",
                        "",
                        "0",
                        "",
                        "",
                        "",
                        "false",
                        "",
                        "",
                        "",
                        "",
                        "",
                        visit.temperatureC,
                        visit.precipitation,
                        visit.cloudCover,
                        visit.wind,
                        if (visit.windBeaufort >= 0) visit.windBeaufort.toString() else "",
                        visit.moonPhase,
                        visit.notes
                    )
                )
            )
        }

        rows.sortWith(
            compareBy<CsvSortableRow>(
                { it.nightDate },
                { it.time },
                { it.columns.firstOrNull().orEmpty() },
                { it.recordTypeOrder }
            )
        )

        return buildString {
            append(UTF8_BOM)
            appendCsvRow(COORDINATOR_CSV_HEADERS)
            rows.forEach { row ->
                appendCsvRow(row.columns)
            }
        }
    }

    private fun buildCoordinatorGeoJson(data: CoordinatorExportSourceData): Pair<String, Int> {
        val features = JSONArray()

        // 1. Standplaatsbezoeken
        data.stationVisits.forEach { visit ->
            if (!isValidNonZeroCoord(visit.latitude, visit.longitude)) return@forEach
            val properties = JSONObject()
                .put("type", "station_visit")
                .put("id", visit.id)
                .put("visit_id", visit.visitId)
                .put("observer_key", visit.observerKey)
                .put("waarnemer_naam", visit.observerName)
                .put("outcome", visit.outcome)
                .put("nachtdatum", visit.nightDate)
                .put("tijdstip", visit.time)
                .put("survey_year", visit.surveyYear)
                .put("ronde", visit.roundNumber)
                .put("utm_hok", visit.utmCode)
                .put("kwadrant", visit.quadrant)
                .put("playback_duration_sec", visit.playbackDurationSeconds)
                .put("temperatuur_c", visit.temperatureC)
                .put("neerslag", visit.precipitation)
                .put("bewolking", visit.cloudCover)
                .put("wind", visit.wind)
                .put(
                    "wind_beaufort",
                    if (visit.windBeaufort >= 0) visit.windBeaufort else JSONObject.NULL
                )
                .put("maan", visit.moonPhase)
                .put("opmerkingen", visit.notes)

            features.put(
                geoJsonFeature(
                    geometry = geoJsonPointGeometry(visit.longitude, visit.latitude),
                    properties = properties
                )
            )
        }

        // 2. Waarnemingen + 3. Peilingspijlen (standplaats -> uil)
        data.observations.forEach { obs ->
            if (!obs.hasCoordinates || !isValidCoord(obs.latitude, obs.longitude)) return@forEach
            val stationUtm = obs.stationUtmCode.ifBlank { obs.utmCode }
            val hasValidObserver = obs.hasObserverCoordinates &&
                isValidCoord(obs.observerLatitude, obs.observerLongitude)

            val properties = JSONObject()
                .put("type", "observation")
                .put("id", obs.id)
                .put("observer_key", obs.observerKey)
                .put("waarnemer_naam", obs.observerName)
                .put("nachtdatum", obs.nightDate)
                .put("tijdstip", obs.time)
                .put("ronde", obs.roundNumber)
                .put("utm_hok", stationUtm)
                .put("uil_utm_hok", obs.utmCode)
                .put("kwadrant", obs.utmQuadrant)
                .put("mgrs", obs.mgrs)
                .put("waarneming_code", obs.observationCode)
                .put("soort", obs.species)
                .put("aantal", obs.individualCount.coerceAtLeast(1))
                .put("waarneming_type", obs.observationType)
                .put("roeptype", obs.behaviorType.ifBlank { obs.observationType })
                .put("reactiefase", obs.triggerPhase)
                .put(
                    "latentie_sec",
                    if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds else JSONObject.NULL
                )
                .put("simultaan", obs.simultaneous)
                .put("simultaan_groep", obs.simultaneousGroupId)
                .put(
                    "richting_graden",
                    if (obs.hasHeading) obs.headingDegrees else JSONObject.NULL
                )
                .put(
                    "afstand_m",
                    if (obs.hasDistance && obs.distanceMeters.isFinite()) obs.distanceMeters else JSONObject.NULL
                )
                .put("richting_en_afstand", obs.directionAndDistance)
                .put(
                    "standplaats_lat",
                    if (hasValidObserver) obs.observerLatitude else JSONObject.NULL
                )
                .put(
                    "standplaats_lon",
                    if (hasValidObserver) obs.observerLongitude else JSONObject.NULL
                )
                .put("temperatuur_c", obs.temperatureC)
                .put("neerslag", obs.precipitation)
                .put("bewolking", obs.cloudCover)
                .put("wind", obs.wind)
                .put(
                    "wind_beaufort",
                    if (obs.windBeaufort >= 0) obs.windBeaufort else JSONObject.NULL
                )
                .put("maan", obs.moonPhase)
                .put("opmerkingen", obs.notes)

            features.put(
                geoJsonFeature(
                    geometry = geoJsonPointGeometry(obs.longitude, obs.latitude),
                    properties = properties
                )
            )

            if (hasValidObserver) {
                val arrowProps = JSONObject()
                    .put("type", "bearing_arrow")
                    .put("observation_id", obs.id)
                    .put("observer_key", obs.observerKey)
                    .put("waarnemer_naam", obs.observerName)
                    .put("waarneming_code", obs.observationCode)
                    .put("soort", obs.species)
                    .put("nachtdatum", obs.nightDate)
                    .put("tijdstip", obs.time)
                    .put("ronde", obs.roundNumber)
                    .put("utm_hok", stationUtm)
                    .put(
                        "richting_graden",
                        if (obs.hasHeading) obs.headingDegrees else JSONObject.NULL
                    )
                    .put(
                        "afstand_m",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) obs.distanceMeters else JSONObject.NULL
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            obs.observerLongitude,
                            obs.observerLatitude,
                            obs.longitude,
                            obs.latitude
                        ),
                        properties = arrowProps
                    )
                )
            }
        }

        // 4. Simultane koppelingen (opgeslagen links + MST-fallback per waarnemer & groep)
        val observationsById = data.observations.associateBy { it.id }
        val persistedObserverGroups = HashSet<Pair<String, String>>()

        data.simultaneousLinks
            .sortedWith(
                compareBy<UnifiedSimultaneousLinkRecord>(
                    { it.observerName },
                    { it.simultaneousGroupId },
                    { it.fromObservationId },
                    { it.toObservationId },
                    { it.id }
                )
            )
            .forEach { link ->
                if (!isValidCoord(link.fromLatitude, link.fromLongitude) ||
                    !isValidCoord(link.toLatitude, link.toLongitude)
                ) {
                    return@forEach
                }
                if (link.simultaneousGroupId.isNotBlank()) {
                    persistedObserverGroups += (link.observerKey to link.simultaneousGroupId)
                }
                val obsA = observationsById[link.fromObservationId]
                val obsB = observationsById[link.toObservationId]
                val nightDate = obsA?.nightDate?.ifBlank { obsB?.nightDate.orEmpty() }
                    ?: obsB?.nightDate.orEmpty()
                val species = obsA?.species?.takeIf(String::isNotBlank)
                    ?: obsB?.species.orEmpty()
                val linkProps = JSONObject()
                    .put("type", "simultaneous_link")
                    .put("id", link.id)
                    .put("observer_key", link.observerKey)
                    .put("waarnemer_naam", link.observerName)
                    .put("simultaan_groep", link.simultaneousGroupId)
                    .put("observation_id_a", link.fromObservationId)
                    .put("waarneming_code_a", obsA?.observationCode.orEmpty())
                    .put("observation_id_b", link.toObservationId)
                    .put("waarneming_code_b", obsB?.observationCode.orEmpty())
                    .put("nachtdatum", nightDate)
                    .put("soort", species)
                    .put("link_style", SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW)
                    .put(
                        "afstand_m",
                        if (link.distanceMeters.isFinite() && link.distanceMeters >= 0.0) {
                            link.distanceMeters
                        } else {
                            JSONObject.NULL
                        }
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            link.fromLongitude,
                            link.fromLatitude,
                            link.toLongitude,
                            link.toLatitude
                        ),
                        properties = linkProps
                    )
                )
            }

        val fallbackGroups = data.observations
            .filter {
                it.hasCoordinates &&
                    isValidCoord(it.latitude, it.longitude) &&
                    it.simultaneousGroupId.isNotBlank() &&
                    (it.observerKey to it.simultaneousGroupId) !in persistedObserverGroups
            }
            .groupBy { it.observerKey to it.simultaneousGroupId }

        fallbackGroups.forEach { (keyPair, groupMembers) ->
            val (observerKey, groupId) = keyPair
            val membersById = groupMembers.associateBy { it.id }
            val nodes = groupMembers.map { obs ->
                SimultaneousNode(obs.id, obs.latitude, obs.longitude)
            }
            val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
            edges.forEach { edge ->
                val a = membersById[edge.fromId]
                val b = membersById[edge.toId]
                val observerName = a?.observerName ?: b?.observerName.orEmpty()
                val nightDate = a?.nightDate?.ifBlank { b?.nightDate.orEmpty() }
                    ?: b?.nightDate.orEmpty()
                val species = a?.species?.takeIf(String::isNotBlank)
                    ?: b?.species.orEmpty()
                val linkProps = JSONObject()
                    .put("type", "simultaneous_link")
                    .put("observer_key", observerKey)
                    .put("waarnemer_naam", observerName)
                    .put("simultaan_groep", groupId)
                    .put("observation_id_a", edge.fromId)
                    .put("waarneming_code_a", a?.observationCode.orEmpty())
                    .put("observation_id_b", edge.toId)
                    .put("waarneming_code_b", b?.observationCode.orEmpty())
                    .put("nachtdatum", nightDate)
                    .put("soort", species)
                    .put("link_style", SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW)
                    .put(
                        "afstand_m",
                        if (edge.distanceMeters.isFinite() && edge.distanceMeters >= 0.0) {
                            edge.distanceMeters
                        } else {
                            JSONObject.NULL
                        }
                    )
                features.put(
                    geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            edge.fromLongitude,
                            edge.fromLatitude,
                            edge.toLongitude,
                            edge.toLatitude
                        ),
                        properties = linkProps
                    )
                )
            }
        }

        val collection = JSONObject()
            .put("type", "FeatureCollection")
            .put("features", features)
        return collection.toString(2) to features.length()
    }

    private fun geoJsonFeature(geometry: JSONObject, properties: JSONObject): JSONObject =
        JSONObject()
            .put("type", "Feature")
            .put("geometry", geometry)
            .put("properties", properties)

    private fun geoJsonPointGeometry(longitude: Double, latitude: Double): JSONObject =
        JSONObject()
            .put("type", "Point")
            .put("coordinates", JSONArray().put(longitude).put(latitude))

    private fun geoJsonLineStringGeometry(
        startLon: Double,
        startLat: Double,
        endLon: Double,
        endLat: Double
    ): JSONObject =
        JSONObject()
            .put("type", "LineString")
            .put(
                "coordinates",
                JSONArray()
                    .put(JSONArray().put(startLon).put(startLat))
                    .put(JSONArray().put(endLon).put(endLat))
            )

    private fun resolveObservationNightDate(
        obs: ObservationEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
        roundsById: Map<String, SurveyRoundEntity>
    ): String {
        obs.visitId?.let { fieldVisitsById[it]?.surveyDate }
            ?.takeIf(String::isNotBlank)
            ?.let { return it }
        val refMillis = obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis
        if (refMillis > 0) {
            return SurveyNightClock.surveyNightDate(refMillis)
        }
        return roundsById[obs.roundId]?.surveyDate.orEmpty()
    }

    private fun hasMeaningfulHeading(obs: ObservationEntity): Boolean =
        obs.headingDegrees.isFinite() &&
            (obs.hasDistance || obs.headingDegrees != 0.0 || obs.directionAndDistance.isNotBlank())

    private fun formatTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER)
    }

    private fun formatCoord(value: Double): String =
        String.format(Locale.US, "%.6f", value)

    private fun formatDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value)

    private fun isValidCoord(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lat in -90.0..90.0 && lon.isFinite() && lon in -180.0..180.0

    private fun isValidNonZeroCoord(lat: Double, lon: Double): Boolean =
        isValidCoord(lat, lon) && (lat != 0.0 || lon != 0.0)

    private fun StringBuilder.appendCsvRow(columns: List<String>) {
        columns.forEachIndexed { index, value ->
            if (index > 0) append(CSV_DELIMITER)
            append(escapeCsv(value))
        }
        append(CSV_CRLF)
    }

    private fun escapeCsv(raw: String): String {
        val needsQuoting = raw.any {
            it == CSV_DELIMITER || it == '"' || it == '\n' || it == '\r'
        }
        if (!needsQuoting) return raw
        return buildString(raw.length + 2) {
            append('"')
            raw.forEach { ch ->
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }
}
