package be.npmiddenkust.athena.data

import android.content.Context
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal object SurveyRoundStore {
    fun ensureRound(context: Context, year: Int, number: Int): SurveyRoundEntity {
        require(number in 1..3)
        val dao = SurveyDatabaseProvider.database(context).surveyDao()
        dao.findRound(year, number)?.let { return it }

        val profile = runBlocking { UserProfileStore.read(context.applicationContext) }
        return buildRoundEntity(year, number, profile).also(dao::saveRound)
    }

    suspend fun ensureRoundSuspend(
        context: Context,
        year: Int,
        number: Int
    ): SurveyRoundEntity {
        require(number in 1..3)
        val appContext = context.applicationContext
        val existing = SurveyDatabaseProvider.withDb(appContext) { db ->
            db.surveyDao().findRound(year, number)
        }
        if (existing != null) return existing

        val profile = UserProfileStore.read(appContext)
        return SurveyDatabaseProvider.withDb(appContext) { db ->
            val dao = db.surveyDao()
            dao.findRound(year, number)?.let { return@withDb it }
            buildRoundEntity(year, number, profile).also(dao::saveRound)
        }
    }

    private fun buildRoundEntity(
        year: Int,
        number: Int,
        profile: UserProfile
    ): SurveyRoundEntity {
        val now = System.currentTimeMillis()
        return SurveyRoundEntity().apply {
            id = UUID.randomUUID().toString()
            surveyYear = year
            roundNumber = number
            observerName = profile.fullName
            streetAddress = profile.streetAndNumber
            postalCode = profile.postalCode
            municipality = profile.municipality
            email = profile.email
            phone = profile.phone
            surveyDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            createdAtMillis = now
            updatedAtMillis = now
        }
    }

    fun saveFormRound(context: Context, year: Int, data: JSONObject): SurveyRoundEntity {
        val number = data.optInt("ronde", 1).coerceIn(1, 3)
        val dao = SurveyDatabaseProvider.database(context).surveyDao()
        val now = System.currentTimeMillis()
        val row = dao.findRound(year, number) ?: ensureRound(context, year, number)
        row.apply {
            observerName = data.optString("waarnemer_naam").ifBlank { observerName }
            streetAddress = data.optString("waarnemer_straat").ifBlank { streetAddress }
            postalCode = data.optString("waarnemer_postcode").ifBlank { postalCode }
            municipality = data.optString("waarnemer_gemeente").ifBlank { municipality }
            phone = data.optString("waarnemer_tel").ifBlank { phone }
            email = data.optString("waarnemer_email").ifBlank { email }
            coObservers = data.optString("medewaarnemers")
            surveyDate = data.optString("teldatum").ifBlank { surveyDate }
            mapSheetNumber = data.optString("stafkaartnummer")
            areaMunicipality = data.optString("gemeente_telgebied")
            temperatureC = data.optString("temperatuur_c")
            precipitation = data.optString("neerslag")
            cloudCover = data.optString("bewolking")
            moonPhase = data.optString("maan")
            wind = data.optString("wind")
            stationsJson = data.optJSONArray("standplaatsen")?.toString() ?: "[]"
            updatedAtMillis = now
        }
        check(dao.updateRound(row) == 1) {
            "Ronde bestaat niet meer (${row.id})"
        }
        dao.deleteStationsForRound(row.id)
        val sourceStations = data.optJSONArray("standplaatsen") ?: JSONArray()
        val stations = ArrayList<SurveyStationEntity>(sourceStations.length())
        for (i in 0 until sourceStations.length()) {
            val source = sourceStations.optJSONObject(i) ?: continue
            val calls = source.optJSONArray("waarnemingen") ?: JSONArray()
            val first = calls.optJSONObject(0) ?: JSONObject()
            val second = calls.optJSONObject(1) ?: JSONObject()
            val third = calls.optJSONObject(2) ?: JSONObject()
            stations += SurveyStationEntity().apply {
                id = UUID.randomUUID().toString()
                roundId = row.id
                sequenceNumber = i + 1
                stationCode = source.optString("code")
                cassetteStartTime = source.optString("startuur_casette")
                observationNumber1 = first.optString("nr")
                callFrom1 = first.optString("roept_vanaf")
                observationNumber2 = second.optString("nr")
                callFrom2 = second.optString("roept_vanaf")
                observationNumber3 = third.optString("nr")
                callFrom3 = third.optString("roept_vanaf")
                hasCoordinates = source.has("lat") && source.has("lon")
                if (hasCoordinates) {
                    latitude = source.optDouble("lat")
                    longitude = source.optDouble("lon")
                }
                utmCode = source.optString("utm")
                utmQuadrant = source.optString("kwadrant")
                createdAtMillis = now
            }
        }
        if (stations.isNotEmpty()) dao.saveStations(stations)
        return row
    }

    fun toFormJson(
        row: SurveyRoundEntity,
        stations: List<SurveyStationEntity>? = null
    ): JSONObject = JSONObject().apply {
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
            JSONArray(row.stationsJson)
        } else {
            JSONArray().apply {
                stations.forEach { station ->
                    val calls = JSONArray()
                    listOf(
                        station.observationNumber1 to station.callFrom1,
                        station.observationNumber2 to station.callFrom2,
                        station.observationNumber3 to station.callFrom3
                    ).forEach { (number, callFrom) ->
                        if (number.isNotBlank() || callFrom.isNotBlank()) {
                            calls.put(JSONObject().put("nr", number).put("roept_vanaf", callFrom))
                        }
                    }
                    val stationJson = JSONObject()
                            .put("code", station.stationCode)
                            .put("startuur_casette", station.cassetteStartTime)
                            .put("waarnemingen", calls)
                    if (station.hasCoordinates) {
                        stationJson.put("lat", station.latitude)
                        stationJson.put("lon", station.longitude)
                        stationJson.put("utm", station.utmCode)
                        stationJson.put("kwadrant", station.utmQuadrant)
                    }
                    put(stationJson)
                }
            }
        }
        put("standplaatsen", stationArray)
    }
}
