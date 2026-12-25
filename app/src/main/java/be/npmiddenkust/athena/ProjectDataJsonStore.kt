package be.npmiddenkust.athena

import android.content.Context
import android.util.Log
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundEntity
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal object ProjectDataJsonStore {
    const val FILE_NAME = "athena-project-data.json"
    private const val TEMP_FILE_NAME = "athena-project-data.tmp"
    private const val BACKUP_FILE_NAME = "athena-project-data.backup"
    private const val MIME_TYPE = "application/json"
    private const val SCHEMA_NAME = "be.npmiddenkust.athena.project-data"
    private const val SCHEMA_VERSION = 1
    private const val TAG = "ProjectDataJsonStore"
    private const val PREFERENCES = "project_data_json"
    private const val DATA_SET_ID = "data_set_id"
    private const val DATA_SET_CREATED_AT = "data_set_created_at"

    private val syncMutex = Mutex()
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun syncAsync(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            try {
                syncIfAccessible(appContext)
            } catch (error: Exception) {
                Log.e(TAG, "Projectgegevens konden niet naar JSON worden gesynchroniseerd", error)
            }
        }
    }

    suspend fun syncIfAccessible(context: Context): Boolean = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (!AthenaStorage.hasPersistedAccess(appContext) ||
                !AthenaStorage.ensureStructure(appContext)
            ) {
                return@withContext false
            }
            val folder = AthenaStorage.folder(appContext, "results")
                ?: throw IOException("De map Documents/Athena/results is niet beschikbaar.")
            val profile = UserProfileStore.read(appContext)
            val dao = SurveyDatabaseProvider.database(appContext).surveyDao()
            val rounds = dao.getAllSurveyRounds()
            val visits = dao.getAllFieldSurveyVisits()
            val observations = dao.getAllObservations()
            val document = buildDocument(
                appContext,
                profile,
                rounds,
                visits,
                observations
            )
            writeDocument(appContext, folder, document.toString(2))
            true
        }
    }

    private fun buildDocument(
        context: Context,
        profile: UserProfile,
        rounds: List<SurveyRoundEntity>,
        visits: List<FieldSurveyVisitEntity>,
        observations: List<ObservationEntity>
    ): JSONObject {
        val assignedBlocks = profile.assignedUtmBlocks
            .mapNotNull(UtmUtil::parseAssignedBlock)
            .distinctBy { it.code }
            .sortedBy { it.code }
        val centers = profile.assignedQuadrants.associateBy {
            it.blockCode to it.quadrant
        }
        val standplaatsen = profile.assignedStandplaatsen.associateBy {
            it.blockCode to it.quadrant
        }
        val quadrants = JSONArray()
        assignedBlocks.forEach { block ->
            (1..4).forEach { quadrantNumber ->
                val key = block.code to quadrantNumber
                val center = centers[key]
                val standplaats = standplaatsen[key]
                quadrants.put(
                    JSONObject()
                        .put("id", "${block.code}-Q$quadrantNumber")
                        .put("utmBlockCode", block.code)
                        .put("quadrantNumber", quadrantNumber)
                        .put(
                            "center",
                            center?.let { coordinateJson(it.latitude, it.longitude) }
                                ?: JSONObject.NULL
                        )
                        .put(
                            "standplaats",
                            standplaats?.let(::standplaatsJson) ?: JSONObject.NULL
                        )
                )
            }
        }

        val blockArray = JSONArray()
        assignedBlocks.forEach { block ->
            blockArray.put(
                JSONObject()
                    .put("code", block.code)
                    .put("displayCode", block.displayCode)
                    .put("zone", block.zone)
                    .put("hemisphere", block.hemisphere.name)
            )
        }
        val observationsJson = JSONArray()
        observations.forEach { observationsJson.put(observationJson(it)) }
        val roundsJson = JSONArray()
        rounds.forEach { roundsJson.put(surveyRoundJson(it)) }
        val visitsJson = JSONArray()
        visits.forEach { visitsJson.put(fieldVisitJson(it)) }

        val user = JSONObject()
            .put("fullName", profile.fullName)
            .put("email", profile.email)
            .put("phone", profile.phone)
            .put(
                "address",
                JSONObject()
                    .put("streetAndNumber", profile.streetAndNumber)
                    .put("postalCode", profile.postalCode)
                    .put("municipality", profile.municipality)
            )

        val survey = JSONObject()
            .put("assignedUtmBlocks", blockArray)
            .put("quadrants", quadrants)
            .put("surveyRounds", roundsJson)
            .put("fieldVisits", visitsJson)
            .put(
                "homeLocation",
                profile.homeLocation?.let {
                    JSONObject()
                        .put("addressLabel", it.addressLabel)
                        .put("location", coordinateJson(it.latitude, it.longitude))
                } ?: JSONObject.NULL
            )
            .put("observations", observationsJson)
            .put(
                "navigationRoute",
                profile.navigationRoutePlan?.let { plan ->
                    JSONObject()
                        .put("mode", plan.mode)
                        .put("nextTargetIndex", plan.nextTargetIndex)
                        .put("canResume", plan.canResume)
                        .put("targets", JSONArray().apply {
                            plan.targets.forEach { target ->
                                put(
                                    JSONObject()
                                        .put("label", target.label)
                                        .put("isHome", target.isHome)
                                        .put(
                                            "location",
                                            coordinateJson(target.latitude, target.longitude)
                                        )
                                )
                            }
                        })
                } ?: JSONObject.NULL
            )

        val now = System.currentTimeMillis()
        val (id, createdAt) = dataSetIdentity(context, now)
        return JSONObject()
            .put("schema", SCHEMA_NAME)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("dataSetId", id)
            .put("createdAt", iso8601(createdAt))
            .put("updatedAt", iso8601(now))
            .put("user", user)
            .put("survey", survey)
    }

    private fun standplaatsJson(standplaats: AssignedStandplaats): JSONObject {
        val gridCell = UtmUtil.cellFor(standplaats.latitude, standplaats.longitude)
        val location = coordinateJson(standplaats.latitude, standplaats.longitude)
        location.put(
            "utm",
            gridCell?.let {
                JSONObject()
                    .put("gridSquare", it.hok)
                    .put("quadrant", it.kwadrant)
                    .put("mgrs", it.mgrs)
                    .put("eastingMeters", it.easting)
                    .put("northingMeters", it.northing)
            } ?: JSONObject.NULL
        )
        return JSONObject()
            .put("location", location)
            .put("source", standplaats.source)
            .put(
                "updatedAt",
                if (standplaats.updatedAtMillis > 0) {
                    iso8601(standplaats.updatedAtMillis)
                } else {
                    JSONObject.NULL
                }
            )
    }

    private fun observationJson(observation: ObservationEntity): JSONObject =
        JSONObject()
            .put("id", observation.id)
            .put("roundId", observation.roundId)
            .put("visitId", observation.visitId ?: JSONObject.NULL)
            .put("roundNumber", observation.roundNumber)
            .put("observationCode", observation.observationCode)
            .put("species", observation.species)
            .put("observationType", observation.observationType)
            .put("stationCode", observation.stationCode)
            .put("observationTime", observation.observationTime)
            .put("simultaneous", observation.simultaneous)
            .put("notes", observation.notes)
            .put("targetLocation", if (observation.hasCoordinates) {
                coordinateJson(observation.latitude, observation.longitude)
                    .put(
                        "utm",
                        JSONObject()
                            .put("blockCode", observation.utmCode)
                            .put("quadrant", observation.utmQuadrant)
                            .put("mgrs", observation.mgrs)
                            .put("eastingMeters", observation.utmEasting)
                            .put("northingMeters", observation.utmNorthing)
                    )
            } else {
                JSONObject.NULL
            })
            .put("observerLocation", if (observation.hasObserverCoordinates) {
                coordinateJson(
                    observation.observerLatitude,
                    observation.observerLongitude
                )
            } else {
                JSONObject.NULL
            })
            .put("directionAndDistance", observation.directionAndDistance)
            .put("hasDistance", observation.hasDistance)
            .put("distanceMeters", observation.distanceMeters)
            .put("headingDegrees", observation.headingDegrees)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", observation.temperatureC)
                    .put("precipitation", observation.precipitation)
                    .put("cloudCover", observation.cloudCover)
                    .put("wind", observation.wind)
                    .put("moonPhase", observation.moonPhase)
            )
            .put("coordinateSource", observation.coordinateSource)
            .put("observedAt", iso8601(observation.observedAtMillis))
            .put("createdAt", iso8601(observation.createdAtMillis))

    private fun surveyRoundJson(round: SurveyRoundEntity): JSONObject =
        JSONObject()
            .put("id", round.id)
            .put("year", round.surveyYear)
            .put("roundNumber", round.roundNumber)
            .put("observerName", round.observerName)
            .put("organization", round.organization)
            .put("streetAddress", round.streetAddress)
            .put("postalCode", round.postalCode)
            .put("municipality", round.municipality)
            .put("phone", round.phone)
            .put("email", round.email)
            .put("coObservers", round.coObservers)
            .put("surveyDate", round.surveyDate)
            .put("mapSheetNumber", round.mapSheetNumber)
            .put("areaMunicipality", round.areaMunicipality)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", round.temperatureC)
                    .put("precipitation", round.precipitation)
                    .put("cloudCover", round.cloudCover)
                    .put("moonPhase", round.moonPhase)
                    .put("wind", round.wind)
            )
            .put("stations", JSONArray(round.stationsJson))
            .put("createdAt", iso8601(round.createdAtMillis))
            .put("updatedAt", iso8601(round.updatedAtMillis))

    private fun fieldVisitJson(visit: FieldSurveyVisitEntity): JSONObject =
        JSONObject()
            .put("id", visit.id)
            .put("surveyYear", visit.surveyYear)
            .put("roundNumber", visit.roundNumber)
            .put("utmCode", visit.utmCode)
            .put("surveyDate", visit.surveyDate)
            .put(
                "stationLocation",
                coordinateJson(visit.stationLatitude, visit.stationLongitude)
            )
            .put("startedAt", iso8601(visit.startedAtMillis))
            .put("createdAt", iso8601(visit.createdAtMillis))

    private fun coordinateJson(latitude: Double, longitude: Double): JSONObject =
        JSONObject()
            .put("latitude", latitude)
            .put("longitude", longitude)
            .put("crs", "EPSG:4326")

    private fun dataSetIdentity(context: Context, now: Long): Pair<String, Long> {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val id = preferences.getString(DATA_SET_ID, null) ?: UUID.randomUUID().toString().also {
            preferences.edit()
                .putString(DATA_SET_ID, it)
                .putLong(DATA_SET_CREATED_AT, now)
                .apply()
        }
        val createdAt = preferences.getLong(DATA_SET_CREATED_AT, now).also {
            if (!preferences.contains(DATA_SET_CREATED_AT)) {
                preferences.edit().putLong(DATA_SET_CREATED_AT, it).apply()
            }
        }
        return id to createdAt
    }

    private fun writeDocument(context: Context, folder: DocumentFile, json: String) {
        folder.findFile(TEMP_FILE_NAME)?.let {
            if (!it.delete()) throw IOException("Tijdelijk projectbestand kon niet worden verwijderd.")
        }
        val temporary = folder.createFile(MIME_TYPE, TEMP_FILE_NAME)
            ?: throw IOException("Tijdelijk projectbestand kon niet worden aangemaakt.")
        try {
            val output = context.contentResolver.openOutputStream(temporary.uri, "wt")
                ?: throw IOException("JSON-bestand kon niet worden geopend.")
            OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                writer.write(json)
                writer.flush()
            }

            folder.findFile(BACKUP_FILE_NAME)?.let {
                if (!it.delete()) throw IOException("Oud projectbestand kon niet worden vervangen.")
            }
            val oldDocument = folder.findFile(FILE_NAME)
            if (oldDocument != null && !oldDocument.renameTo(BACKUP_FILE_NAME)) {
                throw IOException("Bestaand projectbestand kon niet veilig worden vervangen.")
            }
            if (!temporary.renameTo(FILE_NAME)) {
                folder.findFile(BACKUP_FILE_NAME)?.renameTo(FILE_NAME)
                throw IOException("Nieuw projectbestand kon niet op zijn plaats worden gezet.")
            }
            folder.findFile(BACKUP_FILE_NAME)?.delete()
        } finally {
            folder.findFile(TEMP_FILE_NAME)?.delete()
        }
    }

    private fun iso8601(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(timestamp))
}
