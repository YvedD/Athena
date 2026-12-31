package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class ProjectDataSnapshot(
    val contentHash: String,
    val dataSetId: String,
    val createdAtIso: String,
    val updatedAtIso: String,
    val user: JsonObject,
    val survey: JsonObject
) {
    fun toPrettyJson(): String {
        val root = buildJsonObject {
            put("schema", ProjectDataJsonSerializer.SCHEMA_NAME)
            put("schemaVersion", ProjectDataJsonSerializer.SCHEMA_VERSION_PROJECT)
            put("dataSetId", dataSetId)
            put("createdAt", createdAtIso)
            put("updatedAt", updatedAtIso)
            put("user", user)
            put("survey", survey)
        }
        return ProjectDataJsonSerializer.prettyJson.encodeToString(JsonObject.serializer(), root)
    }
}

/**
 * Multiplatform `kotlinx.serialization`-serializer voor het Athena-project- en
 * uitwisselingsformaat (`schema == "be.npmiddenkust.athena.project-data"`,
 * `schemaVersion` 2 en 3). 100% achterwaarts compatibel met bestaande bestanden.
 */
@OptIn(ExperimentalTime::class, ExperimentalSerializationApi::class)
object ProjectDataJsonSerializer {
    const val SCHEMA_NAME = "be.npmiddenkust.athena.project-data"
    const val SCHEMA_VERSION_PROJECT = 2
    const val SCHEMA_VERSION_EXCHANGE = 3

    internal val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    private val compactJson = Json {
        prettyPrint = false
    }

    fun buildProjectSnapshot(
        profile: UserProfile,
        rounds: List<SurveyRoundEntity>,
        visits: List<FieldSurveyVisitEntity>,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        simultaneousLinks: List<SimultaneousLinkEntity>,
        identity: ProjectDataIdentity,
        nowMillis: Long,
        plannedStations: List<PlannedStationEntity> = emptyList()
    ): ProjectDataSnapshot {
        val user = buildUserJson(profile)
        val survey = buildSurveyJson(
            profile = profile,
            utmFilter = emptySet(),
            rounds = rounds,
            visits = visits,
            stationVisits = stationVisits,
            observations = observations,
            simultaneousLinks = simultaneousLinks,
            plannedStations = plannedStations
        )
        val createdAtIso = formatIso8601Utc(identity.createdAtMillis)
        val canonicalRoot = buildJsonObject {
            put("schema", SCHEMA_NAME)
            put("schemaVersion", SCHEMA_VERSION_PROJECT)
            put("dataSetId", identity.dataSetId)
            put("createdAt", createdAtIso)
            put("user", user)
            put("survey", survey)
        }
        val canonicalString = compactJson.encodeToString(JsonObject.serializer(), canonicalRoot)
        return ProjectDataSnapshot(
            contentHash = sha256Hex(canonicalString),
            dataSetId = identity.dataSetId,
            createdAtIso = createdAtIso,
            updatedAtIso = formatIso8601Utc(nowMillis),
            user = user,
            survey = survey
        )
    }

    fun buildExchangeJson(
        profile: UserProfile,
        filtered: FilteredExchangeDataset,
        filter: ExchangeFilter,
        identity: ProjectDataIdentity,
        nowMillis: Long
    ): String {
        val normalizedUtmFilter = if (filter.scope == ExportScope.PARTIAL) {
            filter.utmCodes.map(ExchangeFilterEngine::normalizeUtmDisplayCode)
                .filter { it.isNotEmpty() }
                .toSet()
        } else {
            emptySet()
        }

        val user = buildUserJson(profile)
        val survey = buildSurveyJson(
            profile = profile,
            utmFilter = normalizedUtmFilter,
            rounds = filtered.rounds,
            visits = filtered.fieldVisits,
            stationVisits = filtered.stationVisits,
            observations = filtered.observations,
            simultaneousLinks = filtered.simultaneousLinks
        )

        val filterJson = buildJsonObject {
            if (filter.scope == ExportScope.PARTIAL && filter.surveyYear != null) {
                put("surveyYear", filter.surveyYear)
            } else {
                put("surveyYear", JsonNull)
            }
            put(
                "roundNumbers",
                buildJsonArray {
                    if (filter.scope == ExportScope.PARTIAL) {
                        filter.roundNumbers.sorted().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                    }
                }
            )
            put(
                "utmCodes",
                buildJsonArray {
                    if (filter.scope == ExportScope.PARTIAL) {
                        normalizedUtmFilter.sorted().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                    }
                }
            )
        }

        val exchange = buildJsonObject {
            put("exportScope", filter.scope.name)
            put("exportedAt", formatIso8601Utc(nowMillis))
            put("filter", filterJson)
            put("observerName", profile.fullName.trim())
            put("observerEmail", profile.email.trim())
            put("coordinatorName", profile.coordinatorName.trim())
            put("coordinatorEmail", profile.coordinatorEmail.trim())
            put(
                "countedUtmCodes",
                buildJsonArray {
                    filtered.countedUtmCodes.sorted().forEach {
                        add(kotlinx.serialization.json.JsonPrimitive(it))
                    }
                }
            )
        }

        val root = buildJsonObject {
            put("schema", SCHEMA_NAME)
            put("schemaVersion", SCHEMA_VERSION_EXCHANGE)
            put("dataSetId", identity.dataSetId)
            put("createdAt", formatIso8601Utc(identity.createdAtMillis))
            put("updatedAt", formatIso8601Utc(nowMillis))
            put("user", user)
            put("survey", survey)
            put("exchange", exchange)
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun buildUserJson(profile: UserProfile): JsonObject = buildJsonObject {
        put("fullName", profile.fullName)
        put("email", profile.email)
        put("phone", profile.phone)
        put("role", profile.role.name)
        put(
            "coordinator",
            buildJsonObject {
                put("name", profile.coordinatorName)
                put("email", profile.coordinatorEmail)
            }
        )
        put(
            "address",
            buildJsonObject {
                put("streetAndNumber", profile.streetAndNumber)
                put("postalCode", profile.postalCode)
                put("municipality", profile.municipality)
            }
        )
    }

    private fun buildSurveyJson(
        profile: UserProfile,
        utmFilter: Set<String>,
        rounds: List<SurveyRoundEntity>,
        visits: List<FieldSurveyVisitEntity>,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        simultaneousLinks: List<SimultaneousLinkEntity>,
        plannedStations: List<PlannedStationEntity> = emptyList()
    ): JsonObject {
        val allAssignedBlocks = profile.assignedUtmBlocks
            .mapNotNull(UtmUtil::parseAssignedBlock)
            .distinctBy { it.code }
            .sortedBy { it.code }
        val assignedBlocks = if (utmFilter.isEmpty()) {
            allAssignedBlocks
        } else {
            allAssignedBlocks.filter {
                it.displayCode in utmFilter || it.code in utmFilter
            }
        }
        val centers = profile.assignedQuadrants.associateBy { it.blockCode to it.quadrant }
        val plannedByDisplayQuad = plannedStations.associateBy {
            ExchangeFilterEngine.normalizeUtmDisplayCode(it.utmCode) to it.quadrant.trim().toIntOrNull()
        }
        val standplaatsen = profile.assignedStandplaatsen
            .filterNot { it.source == "ROUTE" }
            .associateBy { it.blockCode to it.quadrant }

        val quadrants = buildJsonArray {
            assignedBlocks.forEach { block ->
                (1..4).forEach { quadrantNumber ->
                    val key = block.code to quadrantNumber
                    val center = centers[key]
                    val plannedMatch = plannedByDisplayQuad[block.displayCode to quadrantNumber]
                    val standplaats = plannedMatch?.let {
                        AssignedStandplaats(
                            blockCode = block.code,
                            quadrant = quadrantNumber,
                            latitude = it.latitude,
                            longitude = it.longitude,
                            source = it.source,
                            updatedAtMillis = it.updatedAtMillis
                        )
                    } ?: standplaatsen[key]
                    add(
                        buildJsonObject {
                            put("id", "${block.code}-Q$quadrantNumber")
                            put("utmBlockCode", block.code)
                            put("quadrantNumber", quadrantNumber)
                            if (center != null) {
                                put("center", coordinateJson(center.latitude, center.longitude))
                            } else {
                                put("center", JsonNull)
                            }
                            if (standplaats != null) {
                                put("standplaats", standplaatsJson(standplaats))
                            } else {
                                put("standplaats", JsonNull)
                            }
                        }
                    )
                }
            }
        }

        val filteredPlanned = if (utmFilter.isEmpty()) {
            plannedStations
        } else {
            plannedStations.filter {
                ExchangeFilterEngine.normalizeUtmDisplayCode(it.utmCode) in utmFilter
            }
        }

        val blockArray = buildJsonArray {
            assignedBlocks.forEach { block ->
                add(
                    buildJsonObject {
                        put("code", block.code)
                        put("displayCode", block.displayCode)
                        put("zone", block.zone)
                        put("hemisphere", block.hemisphere.name)
                    }
                )
            }
        }

        return buildJsonObject {
            put("assignedUtmBlocks", blockArray)
            put("quadrants", quadrants)
            put("plannedStations", buildJsonArray { filteredPlanned.forEach { add(plannedStationJson(it)) } })
            put("surveyRounds", buildJsonArray { rounds.forEach { add(surveyRoundJson(it)) } })
            put("fieldVisits", buildJsonArray { visits.forEach { add(fieldVisitJson(it)) } })
            put("stationVisits", buildJsonArray { stationVisits.forEach { add(stationVisitJson(it)) } })
            val home = profile.homeLocation
            if (home != null) {
                put(
                    "homeLocation",
                    buildJsonObject {
                        put("addressLabel", home.addressLabel)
                        put("location", coordinateJson(home.latitude, home.longitude))
                    }
                )
            } else {
                put("homeLocation", JsonNull)
            }
            put("observations", buildJsonArray { observations.forEach { add(observationJson(it)) } })
            put(
                "simultaneousLinks",
                buildJsonArray { simultaneousLinks.forEach { add(simultaneousLinkJson(it)) } }
            )
        }
    }

    private fun plannedStationJson(station: PlannedStationEntity): JsonObject = buildJsonObject {
        put("id", station.id)
        put("utmCode", station.utmCode)
        put("quadrant", station.quadrant)
        put("mgrs", station.mgrs)
        put("location", coordinateJson(station.latitude, station.longitude))
        put("source", station.source)
        put("isFieldVerified", station.isFieldVerified)
        if (station.gpsAccuracyMeters >= 0f) {
            put("gpsAccuracyMeters", station.gpsAccuracyMeters.toDouble())
        } else {
            put("gpsAccuracyMeters", JsonNull)
        }
        put("displacementFromGpsMeters", station.displacementFromGpsMeters)
        put("createdAt", formatIso8601Utc(station.createdAtMillis))
        put("updatedAt", formatIso8601Utc(station.updatedAtMillis))
    }

    private fun standplaatsJson(standplaats: AssignedStandplaats): JsonObject {
        val gridCell = UtmUtil.cellFor(standplaats.latitude, standplaats.longitude)
        val location = buildJsonObject {
            put("latitude", standplaats.latitude)
            put("longitude", standplaats.longitude)
            put("crs", "EPSG:4326")
            if (gridCell != null) {
                put(
                    "utm",
                    buildJsonObject {
                        put("gridSquare", gridCell.hok)
                        put("quadrant", gridCell.kwadrant)
                        put("mgrs", gridCell.mgrs)
                        put("eastingMeters", gridCell.easting)
                        put("northingMeters", gridCell.northing)
                    }
                )
            } else {
                put("utm", JsonNull)
            }
        }
        return buildJsonObject {
            put("location", location)
            put("source", standplaats.source)
            if (standplaats.updatedAtMillis > 0) {
                put("updatedAt", formatIso8601Utc(standplaats.updatedAtMillis))
            } else {
                put("updatedAt", JsonNull)
            }
        }
    }

    private fun observationJson(observation: ObservationEntity): JsonObject = buildJsonObject {
        put("id", observation.id)
        put("roundId", observation.roundId)
        val visitId = observation.visitId
        if (visitId != null) put("visitId", visitId) else put("visitId", JsonNull)
        put("roundNumber", observation.roundNumber)
        put("observationCode", observation.observationCode)
        put("species", observation.species)
        put("observationType", observation.observationType)
        put("stationCode", observation.stationCode)
        put("observationTime", observation.observationTime)
        put("simultaneous", observation.simultaneous)
        put("notes", observation.notes)
        if (observation.hasCoordinates) {
            put(
                "targetLocation",
                buildJsonObject {
                    put("latitude", observation.latitude)
                    put("longitude", observation.longitude)
                    put("crs", "EPSG:4326")
                    put(
                        "utm",
                        buildJsonObject {
                            put("blockCode", observation.utmCode)
                            put("quadrant", observation.utmQuadrant)
                            put("mgrs", observation.mgrs)
                            put("eastingMeters", observation.utmEasting)
                            put("northingMeters", observation.utmNorthing)
                        }
                    )
                }
            )
        } else {
            put("targetLocation", JsonNull)
        }
        if (observation.hasObserverCoordinates) {
            put(
                "observerLocation",
                coordinateJson(observation.observerLatitude, observation.observerLongitude)
            )
        } else {
            put("observerLocation", JsonNull)
        }
        put("directionAndDistance", observation.directionAndDistance)
        put("hasDistance", observation.hasDistance)
        put("distanceMeters", observation.distanceMeters)
        put("headingDegrees", observation.headingDegrees)
        put(
            "weather",
            buildJsonObject {
                put("temperatureC", observation.temperatureC)
                put("precipitation", observation.precipitation)
                put("cloudCover", observation.cloudCover)
                put("wind", observation.wind)
                put("moonPhase", observation.moonPhase)
            }
        )
        put("coordinateSource", observation.coordinateSource)
        put("stationUtmCode", observation.stationUtmCode)
        put("triggerPhase", observation.triggerPhase)
        put("responseLatencySeconds", observation.responseLatencySeconds)
        put("behaviorType", observation.behaviorType)
        put("individualCount", observation.individualCount)
        put("simultaneousGroupId", observation.simultaneousGroupId)
        put("windBeaufort", observation.windBeaufort)
        put("windSpeedMs", observation.windSpeedMs)
        put("observedAt", formatIso8601Utc(observation.observedAtMillis))
        put("createdAt", formatIso8601Utc(observation.createdAtMillis))
    }

    private fun surveyRoundJson(round: SurveyRoundEntity): JsonObject = buildJsonObject {
        put("id", round.id)
        put("year", round.surveyYear)
        put("roundNumber", round.roundNumber)
        put("observerName", round.observerName)
        put("organization", round.organization)
        put("streetAddress", round.streetAddress)
        put("postalCode", round.postalCode)
        put("municipality", round.municipality)
        put("phone", round.phone)
        put("email", round.email)
        put("coObservers", round.coObservers)
        put("surveyDate", round.surveyDate)
        put("mapSheetNumber", round.mapSheetNumber)
        put("areaMunicipality", round.areaMunicipality)
        put(
            "weather",
            buildJsonObject {
                put("temperatureC", round.temperatureC)
                put("precipitation", round.precipitation)
                put("cloudCover", round.cloudCover)
                put("moonPhase", round.moonPhase)
                put("wind", round.wind)
            }
        )
        val stations = runCatching { Json.parseToJsonElement(round.stationsJson).jsonArray }
            .getOrDefault(JsonArray(emptyList()))
        put("stations", stations)
        put("createdAt", formatIso8601Utc(round.createdAtMillis))
        put("updatedAt", formatIso8601Utc(round.updatedAtMillis))
    }

    private fun fieldVisitJson(visit: FieldSurveyVisitEntity): JsonObject = buildJsonObject {
        put("id", visit.id)
        put("surveyYear", visit.surveyYear)
        put("roundNumber", visit.roundNumber)
        put("utmCode", visit.utmCode)
        put("surveyDate", visit.surveyDate)
        put("stationLocation", coordinateJson(visit.stationLatitude, visit.stationLongitude))
        put("startedAt", formatIso8601Utc(visit.startedAtMillis))
        put("createdAt", formatIso8601Utc(visit.createdAtMillis))
    }

    private fun stationVisitJson(visit: StationVisitEntity): JsonObject = buildJsonObject {
        put("id", visit.id)
        val visitId = visit.visitId
        if (visitId != null) put("visitId", visitId) else put("visitId", JsonNull)
        put("surveyYear", visit.surveyYear)
        put("roundNumber", visit.roundNumber)
        put("utmCode", visit.utmCode)
        put("quadrant", visit.quadrant)
        put("surveyDate", visit.surveyDate)
        put("location", coordinateJson(visit.latitude, visit.longitude))
        if (visit.startedAtMillis > 0) {
            put("startedAt", formatIso8601Utc(visit.startedAtMillis))
        } else {
            put("startedAt", JsonNull)
        }
        if (visit.endedAtMillis > 0) {
            put("endedAt", formatIso8601Utc(visit.endedAtMillis))
        } else {
            put("endedAt", JsonNull)
        }
        put("playbackDurationSeconds", visit.playbackDurationSeconds)
        put("outcome", visit.outcome)
        put(
            "weather",
            buildJsonObject {
                put("temperatureC", visit.temperatureC)
                put("precipitation", visit.precipitation)
                put("cloudCover", visit.cloudCover)
                put("wind", visit.wind)
                put("windBeaufort", visit.windBeaufort)
                put("windSpeedMs", visit.windSpeedMs)
                put("moonPhase", visit.moonPhase)
            }
        )
        put("notes", visit.notes)
        put("createdAt", formatIso8601Utc(visit.createdAtMillis))
    }

    private fun simultaneousLinkJson(link: SimultaneousLinkEntity): JsonObject = buildJsonObject {
        put("id", link.id)
        put("simultaneousGroupId", link.simultaneousGroupId)
        val visitId = link.visitId
        if (visitId != null) put("visitId", visitId) else put("visitId", JsonNull)
        put("fromObservationId", link.fromObservationId)
        put("toObservationId", link.toObservationId)
        put("fromLocation", coordinateJson(link.fromLatitude, link.fromLongitude))
        put("toLocation", coordinateJson(link.toLatitude, link.toLongitude))
        put("distanceMeters", link.distanceMeters)
        put("linkStyle", link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW })
        put("createdAt", formatIso8601Utc(link.createdAtMillis))
    }

    private fun coordinateJson(latitude: Double, longitude: Double): JsonObject = buildJsonObject {
        put("latitude", latitude)
        put("longitude", longitude)
        put("crs", "EPSG:4326")
    }

    fun formatIso8601Utc(epochMillis: Long): String {
        val instant = Instant.fromEpochMilliseconds(epochMillis)
        val dt = instant.toLocalDateTime(TimeZone.UTC)
        val millis = ((epochMillis % 1000L) + 1000L) % 1000L
        return buildString(24) {
            append(dt.year.toString().padStart(4, '0'))
            append('-')
            append(dt.month.number.toString().padStart(2, '0'))
            append('-')
            append(dt.day.toString().padStart(2, '0'))
            append('T')
            append(dt.hour.toString().padStart(2, '0'))
            append(':')
            append(dt.minute.toString().padStart(2, '0'))
            append(':')
            append(dt.second.toString().padStart(2, '0'))
            append('.')
            append(millis.toString().padStart(3, '0'))
            append('Z')
        }
    }

    internal fun sha256Hex(content: String): String {
        val input = content.encodeToByteArray()
        val digest = sha256(input)
        val hexChars = "0123456789abcdef"
        return buildString(digest.size * 2) {
            for (b in digest) {
                val u = b.toInt() and 0xFF
                append(hexChars[u ushr 4])
                append(hexChars[u and 0x0F])
            }
        }
    }

    private val SHA256_K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
        0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
        0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
        0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
        0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
        0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
        0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
    )

    private fun sha256(data: ByteArray): ByteArray {
        val bitLen = data.size.toLong() * 8L
        val paddedLen = (((data.size + 9) + 63) / 64) * 64
        val padded = ByteArray(paddedLen)
        data.copyInto(padded)
        padded[data.size] = 0x80.toByte()
        for (i in 0..7) {
            padded[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xFF).toByte()
        }

        var h0 = 0x6a09e667
        var h1 = 0xbb67ae85.toInt()
        var h2 = 0x3c6ef372
        var h3 = 0xa54ff53a.toInt()
        var h4 = 0x510e527f
        var h5 = 0x9b05688c.toInt()
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19

        val w = IntArray(64)
        var offset = 0
        while (offset < paddedLen) {
            for (i in 0 until 16) {
                val j = offset + i * 4
                w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                    ((padded[j + 1].toInt() and 0xFF) shl 16) or
                    ((padded[j + 2].toInt() and 0xFF) shl 8) or
                    (padded[j + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + SHA256_K[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj
                h = g; g = f; f = e; e = d + temp1
                d = c; c = b; b = a; a = temp1 + temp2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            offset += 64
        }

        val out = ByteArray(32)
        val hs = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
        for (i in 0 until 8) {
            out[i * 4] = (hs[i] ushr 24).toByte()
            out[i * 4 + 1] = (hs[i] ushr 16).toByte()
            out[i * 4 + 2] = (hs[i] ushr 8).toByte()
            out[i * 4 + 3] = hs[i].toByte()
        }
        return out
    }
}
