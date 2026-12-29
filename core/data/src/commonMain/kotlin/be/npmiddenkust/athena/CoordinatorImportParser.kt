package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

enum class ImportStrategy {
    REPLACE_OBSERVER,
    MERGE_PARTIAL,
    IMPORT_AS_NEW_OBSERVER
}

data class CoordinatorSubmissionOverview(
    val submission: CoordinatorSubmissionEntity,
    val countedUtmCodes: List<String>,
    val assignedUtmCodes: List<String>,
    val stationVisitCount: Int,
    val simultaneousLinkCount: Int
)

data class ParsedObservationRecord(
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

data class ParsedStationVisitRecord(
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

data class ParsedSimultaneousLinkRecord(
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

data class ParsedImportSubmission(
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
    val nullVisitCount: Int
)

data class ImportCommitResult(
    val observerKey: String,
    val observerName: String,
    val strategy: ImportStrategy,
    val observationCount: Int,
    val stationVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCount: Int
)

/**
 * Pure KMP `kotlinx.serialization`-parser voor Athena project- en uitwisselingsbestanden
 * (`schema == "be.npmiddenkust.athena.project-data"`, `schemaVersion` 2 en 3).
 */
@OptIn(ExperimentalTime::class)
object CoordinatorImportParser {
    const val EXPECTED_SCHEMA = ProjectDataJsonSerializer.SCHEMA_NAME
    const val MAX_IMPORT_BYTES = 25 * 1024 * 1024
    const val UNKNOWN_OBSERVER_NAME = "Onbekende waarnemer"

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

    fun parseJson(rawJson: String, sourceFileName: String): ParsedImportSubmission {
        val root = try {
            Json.parseToJsonElement(rawJson).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException(
                "Bestand '$sourceFileName' is geen geldig JSON-bestand.",
                e
            )
        }

        val schema = root.optStr("schema")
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

        val survey = root.optObj("survey")
            ?: throw IllegalArgumentException(
                "Bestand '$sourceFileName' mist het verplichte onderdeel 'survey'."
            )
        val user = root.optObj("user")
        val exchange = root.optObj("exchange")

        val roundsById = parseSurveyRounds(survey.optArr("surveyRounds"))
        val firstRound = roundsById.values.firstOrNull()
        val fieldVisitsById = parseFieldVisits(survey.optArr("fieldVisits"))

        val dataSetId = root.optStr("dataSetId")
        val observerName = firstNonBlank(
            exchange?.optStr("observerName"),
            user?.optStr("fullName"),
            firstRound?.observerName
        ).ifBlank { UNKNOWN_OBSERVER_NAME }
        val observerEmail = firstNonBlank(
            exchange?.optStr("observerEmail"),
            user?.optStr("email"),
            firstRound?.email
        )
        val observerPhone = firstNonBlank(
            user?.optStr("phone"),
            firstRound?.phone
        )
        val municipality = firstNonBlank(
            user?.optObj("address")?.optStr("municipality"),
            firstRound?.municipality
        )

        val rawScope = exchange?.optStr("exportScope")?.uppercase().orEmpty()
        val exportScope = if (rawScope == CoordinatorSubmissionEntity.SCOPE_PARTIAL) {
            CoordinatorSubmissionEntity.SCOPE_PARTIAL
        } else {
            CoordinatorSubmissionEntity.SCOPE_FULL
        }

        val exportedAtMillis = parseIsoMillis(exchange?.optStr("exportedAt"))
            ?: parseIsoMillis(root.optStr("updatedAt"))
            ?: parseIsoMillis(root.optStr("createdAt"))
            ?: Clock.System.now().toEpochMilliseconds()

        val rawObservations = survey.optArr("observations")
        val observations = parseObservations(
            array = rawObservations,
            fieldVisitsById = fieldVisitsById,
            roundsById = roundsById
        )

        val stationVisits = parseStationVisitsWithFallback(
            stationVisitsArray = survey.optArr("stationVisits"),
            fieldVisitsById = fieldVisitsById,
            observations = observations,
            rawObservationsArray = rawObservations
        )

        val simultaneousLinks = parseOrReconstructSimultaneousLinks(
            linksArray = survey.optArr("simultaneousLinks"),
            observations = observations,
            defaultCreatedAtMillis = exportedAtMillis
        )

        val assignedUtmCodes = parseAssignedUtmCodes(survey.optArr("assignedUtmBlocks"))
        val countedUtmCodes = computeCountedUtmCodes(
            exchangeCountedArray = exchange?.optArr("countedUtmCodes"),
            observations = observations,
            stationVisits = stationVisits
        )
        val nullVisitCount = stationVisits.count {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }

        val candidateObserverKey = CoordinatorImportMatcher.deriveCandidateObserverKey(
            dataSetId = dataSetId,
            observerEmail = observerEmail,
            observerName = observerName,
            sourceFileName = sourceFileName
        )

        return ParsedImportSubmission(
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
            nullVisitCount = nullVisitCount
        )
    }

    fun parseStringArrayJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = Json.parseToJsonElement(raw).jsonArray
            array.mapNotNull { element ->
                (element as? JsonPrimitive)?.content?.trim()?.takeIf(String::isNotEmpty)
            }
        }.getOrDefault(emptyList())
    }

    fun toJsonArrayString(items: Collection<String>): String =
        buildJsonArray { items.forEach { add(JsonPrimitive(it)) } }.toString()

    private fun parseSurveyRounds(array: JsonArray?): Map<String, ParsedRoundMeta> {
        if (array == null) return emptyMap()
        val result = LinkedHashMap<String, ParsedRoundMeta>(array.size)
        array.forEachIndexed { i, element ->
            val obj = element as? JsonObject ?: return@forEachIndexed
            val id = obj.optStr("id")
            val key = id.ifBlank { "round-$i" }
            val surveyYear = obj.optInt("year", obj.optInt("surveyYear", 0))
            result[key] = ParsedRoundMeta(
                id = key,
                surveyYear = surveyYear,
                roundNumber = obj.optInt("roundNumber", 0),
                surveyDate = obj.optStr("surveyDate"),
                observerName = obj.optStr("observerName"),
                email = obj.optStr("email"),
                phone = obj.optStr("phone"),
                municipality = obj.optStr("municipality")
            )
        }
        return result
    }

    private fun parseFieldVisits(array: JsonArray?): Map<String, ParsedFieldVisitMeta> {
        if (array == null) return emptyMap()
        val result = LinkedHashMap<String, ParsedFieldVisitMeta>(array.size)
        array.forEachIndexed { i, element ->
            val obj = element as? JsonObject ?: return@forEachIndexed
            val id = obj.optStr("id")
            val key = id.ifBlank { "fv-$i" }
            val loc = obj.optObj("stationLocation") ?: obj.optObj("location")
            val startedAt = parseIsoMillis(obj.optStr("startedAt")) ?: 0L
            val createdAt = parseIsoMillis(obj.optStr("createdAt")) ?: startedAt
            val refMillis = startedAt.takeIf { it > 0L } ?: createdAt
            val rawDate = obj.optStr("surveyDate")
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
                utmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(obj.optStr("utmCode")),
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
        array: JsonArray?,
        fieldVisitsById: Map<String, ParsedFieldVisitMeta>,
        roundsById: Map<String, ParsedRoundMeta>
    ): List<ParsedObservationRecord> {
        if (array == null) return emptyList()
        val list = ArrayList<ParsedObservationRecord>(array.size)
        val seenIds = HashSet<String>()

        array.forEachIndexed { i, element ->
            val obj = element as? JsonObject ?: return@forEachIndexed
            val rawId = obj.optStr("id").ifBlank { "obs-$i" }
            val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"

            val visitId = obj.optStr("visitId")
            val roundId = obj.optStr("roundId")
            val fieldVisit = fieldVisitsById[visitId]
            val roundMeta = roundsById[roundId]

            val observedAtMillis = parseIsoMillis(obj.optStr("observedAt"))
                ?: parseIsoMillis(obj.optStr("createdAt"))
                ?: 0L

            val surveyDate = firstNonBlank(
                obj.optStr("surveyDate"),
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

            val targetLocation = obj.optObj("targetLocation")
            val targetLat = targetLocation?.optDouble("latitude", Double.NaN) ?: Double.NaN
            val targetLon = targetLocation?.optDouble("longitude", Double.NaN) ?: Double.NaN
            val hasCoordinates = targetLocation != null && isValidCoord(targetLat, targetLon)

            val utmObj = targetLocation?.optObj("utm")
            val rawUtmCode = firstNonBlank(
                utmObj?.optStr("blockCode"),
                utmObj?.optStr("gridSquare"),
                obj.optStr("utmCode")
            )
            val normalizedUtmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(rawUtmCode)
            val utmQuadrant = firstNonBlank(
                utmObj?.optStr("quadrant"),
                obj.optStr("utmQuadrant")
            )

            val stationUtmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(
                firstNonBlank(
                    obj.optStr("stationUtmCode"),
                    fieldVisit?.utmCode,
                    normalizedUtmCode
                )
            )

            val observerLocation = obj.optObj("observerLocation")
            val obsLat = observerLocation?.optDouble("latitude", Double.NaN) ?: Double.NaN
            val obsLon = observerLocation?.optDouble("longitude", Double.NaN) ?: Double.NaN
            val hasObserverCoordinates = observerLocation != null && isValidCoord(obsLat, obsLon)

            val weather = obj.optObj("weather")
            val windBeaufort = if (obj.hasNonNull("windBeaufort")) {
                obj.optInt("windBeaufort", -1)
            } else {
                weather?.optInt("windBeaufort", -1) ?: -1
            }
            val windSpeedMs = if (obj.hasNonNull("windSpeedMs")) {
                obj.optDouble("windSpeedMs", -1.0).takeIf(Double::isFinite) ?: -1.0
            } else {
                weather?.optDouble("windSpeedMs", -1.0)?.takeIf(Double::isFinite) ?: -1.0
            }

            val headingDegrees = obj.optDouble("headingDegrees", 0.0).takeIf(Double::isFinite) ?: 0.0
            val distanceMeters = obj.optDouble("distanceMeters", 0.0).takeIf(Double::isFinite) ?: 0.0
            val hasDistance = obj.optBool("hasDistance", false)

            list.add(
                ParsedObservationRecord(
                    originalObservationId = originalId,
                    surveyYear = resolvedSurveyYear,
                    surveyDate = surveyDate,
                    roundNumber = roundNumber,
                    observationCode = obj.optStr("observationCode"),
                    observationTime = obj.optStr("observationTime"),
                    observedAtMillis = observedAtMillis,
                    species = obj.optStr("species").ifBlank { "Steenuil" },
                    individualCount = obj.optInt("individualCount", 1).coerceAtLeast(1),
                    behaviorType = obj.optStr("behaviorType"),
                    observationType = obj.optStr("observationType"),
                    simultaneous = obj.optBool("simultaneous", false),
                    simultaneousGroupId = obj.optStr("simultaneousGroupId"),
                    triggerPhase = obj.optStr("triggerPhase"),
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
                    directionAndDistance = obj.optStr("directionAndDistance"),
                    temperatureC = weather?.optStr("temperatureC").orEmpty(),
                    precipitation = weather?.optStr("precipitation").orEmpty(),
                    cloudCover = weather?.optStr("cloudCover").orEmpty(),
                    wind = weather?.optStr("wind").orEmpty(),
                    windBeaufort = windBeaufort,
                    windSpeedMs = windSpeedMs,
                    moonPhase = weather?.optStr("moonPhase").orEmpty(),
                    notes = obj.optStr("notes")
                )
            )
        }
        return list
    }

    private fun parseStationVisitsWithFallback(
        stationVisitsArray: JsonArray?,
        fieldVisitsById: Map<String, ParsedFieldVisitMeta>,
        observations: List<ParsedObservationRecord>,
        rawObservationsArray: JsonArray?
    ): List<ParsedStationVisitRecord> {
        if (stationVisitsArray != null && stationVisitsArray.isNotEmpty()) {
            val visits = ArrayList<ParsedStationVisitRecord>(stationVisitsArray.size)
            val seenIds = HashSet<String>()
            stationVisitsArray.forEachIndexed { i, element ->
                val obj = element as? JsonObject ?: return@forEachIndexed
                val rawId = obj.optStr("id").ifBlank { "sv-$i" }
                val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"
                val parentVisitId = obj.optStr("visitId")
                val fieldVisit = fieldVisitsById[parentVisitId]

                val startedAt = parseIsoMillis(obj.optStr("startedAt")) ?: 0L
                val endedAt = parseIsoMillis(obj.optStr("endedAt")) ?: 0L
                val createdAt = parseIsoMillis(obj.optStr("createdAt")) ?: 0L
                val refMillis = startedAt.takeIf { it > 0L } ?: createdAt

                val surveyDate = firstNonBlank(
                    obj.optStr("surveyDate"),
                    fieldVisit?.surveyDate,
                    if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
                )
                val resolvedYear = obj.optInt("surveyYear", 0).takeIf { it > 0 }
                    ?: fieldVisit?.surveyYear?.takeIf { it > 0 }
                    ?: parseYearFromDate(surveyDate)
                    ?: if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else 0
                val roundNumber = obj.optInt("roundNumber", 0).takeIf { it > 0 }
                    ?: fieldVisit?.roundNumber?.takeIf { it > 0 }
                    ?: 0
                val utmCode = ExchangeFilterEngine.normalizeUtmDisplayCode(
                    firstNonBlank(obj.optStr("utmCode"), fieldVisit?.utmCode)
                )

                val loc = obj.optObj("location")
                val lat = loc?.optDouble("latitude", Double.NaN)?.takeIf(Double::isFinite)
                    ?: fieldVisit?.stationLatitude
                    ?: 0.0
                val lon = loc?.optDouble("longitude", Double.NaN)?.takeIf(Double::isFinite)
                    ?: fieldVisit?.stationLongitude
                    ?: 0.0

                val weather = obj.optObj("weather")
                visits.add(
                    ParsedStationVisitRecord(
                        originalVisitId = originalId,
                        surveyYear = resolvedYear,
                        roundNumber = roundNumber,
                        utmCode = utmCode,
                        quadrant = obj.optStr("quadrant"),
                        surveyDate = surveyDate,
                        latitude = if (isValidCoord(lat, lon)) lat else 0.0,
                        longitude = if (isValidCoord(lat, lon)) lon else 0.0,
                        startedAtMillis = startedAt,
                        endedAtMillis = endedAt,
                        playbackDurationSeconds = obj.optInt("playbackDurationSeconds", 0).coerceAtLeast(0),
                        outcome = obj.optStr("outcome").ifBlank {
                            StationVisitEntity.OUTCOME_NO_RESPONSE
                        },
                        temperatureC = weather?.optStr("temperatureC").orEmpty(),
                        precipitation = weather?.optStr("precipitation").orEmpty(),
                        cloudCover = weather?.optStr("cloudCover").orEmpty(),
                        wind = weather?.optStr("wind").orEmpty(),
                        windBeaufort = weather?.optInt("windBeaufort", -1) ?: -1,
                        windSpeedMs = weather?.optDouble("windSpeedMs", -1.0)?.takeIf(Double::isFinite) ?: -1.0,
                        moonPhase = weather?.optStr("moonPhase").orEmpty(),
                        notes = obj.optStr("notes")
                    )
                )
            }
            return visits
        }

        if (fieldVisitsById.isEmpty()) return emptyList()

        val observedVisitIds = HashSet<String>()
        rawObservationsArray?.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val vid = obj.optStr("visitId")
            if (vid.isNotEmpty()) observedVisitIds += vid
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
        linksArray: JsonArray?,
        observations: List<ParsedObservationRecord>,
        defaultCreatedAtMillis: Long
    ): List<ParsedSimultaneousLinkRecord> {
        val result = ArrayList<ParsedSimultaneousLinkRecord>()
        val coveredGroupIds = HashSet<String>()
        val seenIds = HashSet<String>()

        if (linksArray != null && linksArray.isNotEmpty()) {
            linksArray.forEachIndexed { i, element ->
                val obj = element as? JsonObject ?: return@forEachIndexed
                val fromLoc = obj.optObj("fromLocation")
                val toLoc = obj.optObj("toLocation")
                val fromLat = fromLoc?.optDouble("latitude", Double.NaN) ?: Double.NaN
                val fromLon = fromLoc?.optDouble("longitude", Double.NaN) ?: Double.NaN
                val toLat = toLoc?.optDouble("latitude", Double.NaN) ?: Double.NaN
                val toLon = toLoc?.optDouble("longitude", Double.NaN) ?: Double.NaN
                if (!isValidCoord(fromLat, fromLon) || !isValidCoord(toLat, toLon)) {
                    return@forEachIndexed
                }

                val rawId = obj.optStr("id").ifBlank { "link-$i" }
                val originalId = if (seenIds.add(rawId)) rawId else "$rawId#$i"
                val groupId = obj.optStr("simultaneousGroupId")
                if (groupId.isNotEmpty()) {
                    coveredGroupIds += groupId
                }
                val distance = obj.optDouble("distanceMeters", 0.0)
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val linkStyle = obj.optStr("linkStyle")
                    .ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
                val createdAt = parseIsoMillis(obj.optStr("createdAt")) ?: defaultCreatedAtMillis

                result.add(
                    ParsedSimultaneousLinkRecord(
                        originalLinkId = originalId,
                        simultaneousGroupId = groupId,
                        origFromObservationId = obj.optStr("fromObservationId"),
                        origToObservationId = obj.optStr("toObservationId"),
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

    private fun parseAssignedUtmCodes(array: JsonArray?): List<String> {
        if (array == null) return emptyList()
        val codes = linkedSetOf<String>()
        array.forEach { element ->
            val raw = when (element) {
                is JsonObject -> firstNonBlank(element.optStr("displayCode"), element.optStr("code"))
                is JsonPrimitive -> element.content.trim()
                else -> ""
            }
            val normalized = ExchangeFilterEngine.normalizeUtmDisplayCode(raw)
            if (normalized.isNotEmpty()) codes += normalized
        }
        return codes.sorted()
    }

    private fun computeCountedUtmCodes(
        exchangeCountedArray: JsonArray?,
        observations: List<ParsedObservationRecord>,
        stationVisits: List<ParsedStationVisitRecord>
    ): List<String> {
        val codes = linkedSetOf<String>()
        exchangeCountedArray?.forEach { element ->
            val raw = (element as? JsonPrimitive)?.content.orEmpty()
            val normalized = ExchangeFilterEngine.normalizeUtmDisplayCode(raw)
            if (normalized.isNotEmpty()) codes += normalized
        }
        observations.forEach { obs ->
            val normalized = ExchangeFilterEngine.normalizeUtmDisplayCode(
                obs.stationUtmCode.ifBlank { obs.utmCode }
            )
            if (normalized.isNotEmpty()) codes += normalized
        }
        stationVisits.forEach { visit ->
            val normalized = ExchangeFilterEngine.normalizeUtmDisplayCode(visit.utmCode)
            if (normalized.isNotEmpty()) codes += normalized
        }
        return codes.sorted()
    }

    internal fun parseIsoMillis(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: return null
        runCatching {
            return Instant.parse(text).toEpochMilliseconds()
        }
        runCatching {
            val date = LocalDate.parse(text)
            return LocalDateTime(date, LocalTime(0, 0, 0)).toInstant(TimeZone.UTC).toEpochMilliseconds()
        }
        return null
    }

    private fun parseYearFromDate(surveyDate: String): Int? {
        if (surveyDate.length < 4) return null
        return surveyDate.substring(0, 4).toIntOrNull()?.takeIf { it in 1990..2100 }
    }

    private fun JsonObject.hasNonNull(key: String): Boolean {
        val element = this[key] ?: return false
        return element !is JsonNull
    }

    private fun JsonObject.optStr(key: String): String {
        val element = this[key] ?: return ""
        if (element is JsonNull) return ""
        return (element as? JsonPrimitive)?.content?.trim().orEmpty()
    }

    private fun JsonObject.optInt(key: String, default: Int): Int {
        val element = this[key] as? JsonPrimitive ?: return default
        return element.intOrNull ?: default
    }

    private fun JsonObject.optDouble(key: String, default: Double): Double {
        val element = this[key] as? JsonPrimitive ?: return default
        return element.doubleOrNull ?: default
    }

    private fun JsonObject.optBool(key: String, default: Boolean): Boolean {
        val element = this[key] as? JsonPrimitive ?: return default
        return element.booleanOrNull ?: default
    }

    private fun JsonObject.optObj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.optArr(key: String): JsonArray? = this[key] as? JsonArray

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    internal fun isValidCoord(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lat in -90.0..90.0 && lon.isFinite() && lon in -180.0..180.0
}
