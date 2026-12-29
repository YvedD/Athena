package be.npmiddenkust.athena.data

import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileRepository
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class SurveyRoundRepository(
    private val database: AthenaDatabase,
    private val userProfileRepository: UserProfileRepository
) {
    private val dao: SurveyDao
        get() = database.surveyDao()

    suspend fun ensureRound(year: Int, number: Int): SurveyRoundEntity {
        require(number in 1..3)
        dao.findRound(year, number)?.let { return it }

        val profile = userProfileRepository.read()
        dao.findRound(year, number)?.let { return it }
        return buildRoundEntity(year, number, profile).also { dao.saveRound(it) }
    }

    private fun buildRoundEntity(
        year: Int,
        number: Int,
        profile: UserProfile
    ): SurveyRoundEntity {
        val now = Clock.System.now().toEpochMilliseconds()
        val localDate = Instant.fromEpochMilliseconds(now)
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
        val formattedDate = buildString {
            append(localDate.day.toString().padStart(2, '0'))
            append('/')
            append(localDate.month.number.toString().padStart(2, '0'))
            append('/')
            append(localDate.year.toString().padStart(4, '0'))
        }
        return SurveyRoundEntity().apply {
            id = Uuid.random().toString()
            surveyYear = year
            roundNumber = number
            observerName = profile.fullName
            streetAddress = profile.streetAndNumber
            postalCode = profile.postalCode
            municipality = profile.municipality
            email = profile.email
            phone = profile.phone
            surveyDate = formattedDate
            createdAtMillis = now
            updatedAtMillis = now
        }
    }

    suspend fun saveFormRoundJson(year: Int, jsonString: String): SurveyRoundEntity {
        val data = Json.parseToJsonElement(jsonString).jsonObject
        val number = (data["ronde"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 3)
        val now = Clock.System.now().toEpochMilliseconds()
        val row = dao.findRound(year, number) ?: ensureRound(year, number)

        val standplaatsenArray = (data["standplaatsen"] as? JsonArray) ?: JsonArray(emptyList())
        row.apply {
            observerName = data.optStr("waarnemer_naam").ifBlank { observerName }
            streetAddress = data.optStr("waarnemer_straat").ifBlank { streetAddress }
            postalCode = data.optStr("waarnemer_postcode").ifBlank { postalCode }
            municipality = data.optStr("waarnemer_gemeente").ifBlank { municipality }
            phone = data.optStr("waarnemer_tel").ifBlank { phone }
            email = data.optStr("waarnemer_email").ifBlank { email }
            coObservers = data.optStr("medewaarnemers")
            surveyDate = data.optStr("teldatum").ifBlank { surveyDate }
            mapSheetNumber = data.optStr("stafkaartnummer")
            areaMunicipality = data.optStr("gemeente_telgebied")
            temperatureC = data.optStr("temperatuur_c")
            precipitation = data.optStr("neerslag")
            cloudCover = data.optStr("bewolking")
            moonPhase = data.optStr("maan")
            wind = data.optStr("wind")
            stationsJson = standplaatsenArray.toString()
            updatedAtMillis = now
        }
        check(dao.updateRound(row) == 1) {
            "Ronde bestaat niet meer (${row.id})"
        }
        dao.deleteStationsForRound(row.id)
        val stations = ArrayList<SurveyStationEntity>(standplaatsenArray.size)
        standplaatsenArray.forEachIndexed { i, element ->
            val source = element as? JsonObject ?: return@forEachIndexed
            val calls = (source["waarnemingen"] as? JsonArray) ?: JsonArray(emptyList())
            val first = calls.getOrNull(0) as? JsonObject
            val second = calls.getOrNull(1) as? JsonObject
            val third = calls.getOrNull(2) as? JsonObject
            val lat = source["lat"]?.jsonPrimitive?.doubleOrNull
            val lon = source["lon"]?.jsonPrimitive?.doubleOrNull
            stations += SurveyStationEntity().apply {
                id = Uuid.random().toString()
                roundId = row.id
                sequenceNumber = i + 1
                stationCode = source.optStr("code")
                cassetteStartTime = source.optStr("startuur_casette")
                observationNumber1 = first?.optStr("nr").orEmpty()
                callFrom1 = first?.optStr("roept_vanaf").orEmpty()
                observationNumber2 = second?.optStr("nr").orEmpty()
                callFrom2 = second?.optStr("roept_vanaf").orEmpty()
                observationNumber3 = third?.optStr("nr").orEmpty()
                callFrom3 = third?.optStr("roept_vanaf").orEmpty()
                hasCoordinates = lat != null && lon != null
                if (hasCoordinates && lat != null && lon != null) {
                    latitude = lat
                    longitude = lon
                }
                utmCode = source.optStr("utm")
                utmQuadrant = source.optStr("kwadrant")
                createdAtMillis = now
            }
        }
        if (stations.isNotEmpty()) dao.saveStations(stations)
        return row
    }

    companion object {
        fun toFormJsonString(
            row: SurveyRoundEntity,
            stations: List<SurveyStationEntity>? = null
        ): String = toFormJsonObject(row, stations).toString()

        fun toFormJsonObject(
            row: SurveyRoundEntity,
            stations: List<SurveyStationEntity>? = null
        ): JsonObject = buildJsonObject {
            put("ronde", row.roundNumber)
            put("waarnemer_naam", row.observerName)
            put("waarnemer_straat", row.streetAddress)
            put("waarnemer_postcode", row.postalCode)
            put("waarnemer_gemeente", row.municipality)
            put("waarnemer_tel", row.phone)
            put("waarnemer_email", row.email)
            put("medewaarnemers", row.coObservers)
            put("teldatum", row.surveyDate)
            put("stafkaartnummer", row.mapSheetNumber)
            put("gemeente_telgebied", row.areaMunicipality)
            put("temperatuur_c", row.temperatureC)
            put("neerslag", row.precipitation)
            put("bewolking", row.cloudCover)
            put("maan", row.moonPhase)
            put("wind", row.wind)
            val stationArray = if (stations == null) {
                runCatching { Json.parseToJsonElement(row.stationsJson).jsonArray }
                    .getOrDefault(JsonArray(emptyList()))
            } else {
                buildJsonArray {
                    stations.forEach { station ->
                        val calls = buildJsonArray {
                            listOf(
                                station.observationNumber1 to station.callFrom1,
                                station.observationNumber2 to station.callFrom2,
                                station.observationNumber3 to station.callFrom3
                            ).forEach { (number, callFrom) ->
                                if (number.isNotBlank() || callFrom.isNotBlank()) {
                                    add(
                                        buildJsonObject {
                                            put("nr", number)
                                            put("roept_vanaf", callFrom)
                                        }
                                    )
                                }
                            }
                        }
                        add(
                            buildJsonObject {
                                put("code", station.stationCode)
                                put("startuur_casette", station.cassetteStartTime)
                                put("waarnemingen", calls)
                                if (station.hasCoordinates) {
                                    put("lat", station.latitude)
                                    put("lon", station.longitude)
                                    put("utm", station.utmCode)
                                    put("kwadrant", station.utmQuadrant)
                                }
                            }
                        )
                    }
                }
            }
            put("standplaatsen", stationArray)
        }

        private fun JsonObject.optStr(key: String): String {
            val primitive = this[key] as? JsonPrimitive ?: return ""
            if (primitive.isString) return primitive.content
            return primitive.content.takeUnless { it == "null" }.orEmpty()
        }
    }
}
