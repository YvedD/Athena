package be.npmiddenkust.athena

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundEntity
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

internal object ProjectDataJsonStore {
    const val FILE_NAME = "athena-project-data.json"
    private const val TEMP_FILE_NAME = "athena-project-data.tmp"
    private const val BACKUP_FILE_NAME = "athena-project-data.backup"
    private const val MIME_TYPE = "application/json"
    private const val SCHEMA_NAME = "be.npmiddenkust.athena.project-data"
    private const val SCHEMA_VERSION = 2
    private const val TAG = "ProjectDataJsonStore"
    private const val PREFERENCES = "project_data_json"
    private const val DATA_SET_ID = "data_set_id"
    private const val DATA_SET_CREATED_AT = "data_set_created_at"
    private const val DEBOUNCE_DELAY_MS = 1_500L
    private const val RESULTS_FOLDER_CACHE_TTL_MS = 5 * 60_000L
    private const val HEX_CHARS = "0123456789abcdef"

    private data class CachedResultsFolder(
        val treeUri: Uri,
        val folder: DocumentFile,
        val cachedAtElapsedMs: Long
    )

    private class DocumentSnapshot(
        val contentHash: String,
        private val dataSetId: String,
        private val createdAtIso: String,
        private val updatedAtIso: String,
        private val user: JSONObject,
        private val survey: JSONObject
    ) {
        fun toPrettyJson(): String =
            JSONObject()
                .put("schema", SCHEMA_NAME)
                .put("schemaVersion", SCHEMA_VERSION)
                .put("dataSetId", dataSetId)
                .put("createdAt", createdAtIso)
                .put("updatedAt", updatedAtIso)
                .put("user", user)
                .put("survey", survey)
                .toString(2)
    }

    private val stateLock = Any()
    private val syncMutex = Mutex()
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var pendingSyncJob: Job? = null
    private var activeSyncJob: Job? = null
    private var hasPendingSync: Boolean = false
    @SuppressLint("StaticFieldLeak")
    private var pendingContext: Context? = null

    private var cachedResultsFolder: CachedResultsFolder? = null
    private var lastWrittenTreeUri: Uri? = null
    private var lastWrittenContentHash: String? = null

    fun syncAsync(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(stateLock) {
            pendingContext = appContext
            hasPendingSync = true
            pendingSyncJob?.cancel()
            pendingSyncJob = syncScope.launch {
                delay(DEBOUNCE_DELAY_MS.milliseconds)
                val currentJob = currentCoroutineContext()[Job]
                synchronized(stateLock) {
                    if (pendingSyncJob === currentJob) {
                        pendingSyncJob = null
                        ensureActiveSyncLocked()
                    }
                }
            }
        }
    }

    suspend fun awaitPendingSync() {
        while (true) {
            val jobToJoin = synchronized(stateLock) {
                pendingSyncJob?.cancel()
                pendingSyncJob = null
                if (activeSyncJob?.isActive == true) {
                    activeSyncJob
                } else if (hasPendingSync) {
                    ensureActiveSyncLocked()
                } else {
                    null
                }
            }
            if (jobToJoin == null) break
            jobToJoin.join()
        }
        syncMutex.withLock { }
    }

    private fun ensureActiveSyncLocked(): Job? {
        if (activeSyncJob?.isActive == true) {
            return activeSyncJob
        }
        if (!hasPendingSync) {
            return null
        }
        val job = syncScope.launch {
            drainPendingSyncs()
        }
        activeSyncJob = job
        return job
    }

    private suspend fun drainPendingSyncs() {
        val selfJob = currentCoroutineContext()[Job]
        try {
            while (true) {
                val contextToSync = synchronized(stateLock) {
                    if (!hasPendingSync || (pendingSyncJob?.isActive == true)) {
                        if (activeSyncJob === selfJob) {
                            activeSyncJob = null
                        }
                        null
                    } else {
                        val ctx = pendingContext
                        hasPendingSync = false
                        pendingContext = null
                        ctx
                    }
                } ?: break
                try {
                    syncIfAccessible(contextToSync)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.e(TAG, "Projectgegevens konden niet naar JSON worden gesynchroniseerd", error)
                }
            }
        } finally {
            synchronized(stateLock) {
                if (activeSyncJob === selfJob) {
                    activeSyncJob = null
                }
            }
        }
    }

    suspend fun syncIfAccessible(context: Context): Boolean = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            if (!AthenaStorage.hasPersistedAccess(appContext)) {
                invalidateCache()
                return@withContext false
            }
            val treeUri = AthenaStorage.savedTreeUri(appContext)
            if (treeUri == null) {
                invalidateCache()
                return@withContext false
            }
            val (folder, fromCache) = resolveResultsFolder(appContext, treeUri)
                ?: return@withContext false

            val profile = UserProfileStore.read(appContext)
            val dao = SurveyDatabaseProvider.database(appContext).surveyDao()
            val rounds = dao.getAllSurveyRounds()
            val visits = dao.getAllFieldSurveyVisits()
            val stationVisits = dao.getAllStationVisits()
            val observations = dao.getAllObservations()
            val simultaneousLinks = dao.getAllSimultaneousLinks()
            val snapshot = buildSnapshot(
                appContext,
                profile,
                rounds,
                visits,
                stationVisits,
                observations,
                simultaneousLinks
            )
            if (lastWrittenTreeUri == treeUri && lastWrittenContentHash == snapshot.contentHash) {
                return@withContext true
            }
            val json = snapshot.toPrettyJson()
            try {
                writeDocument(appContext, folder, json)
            } catch (error: IOException) {
                if (!fromCache) throw error
                invalidateCache()
                val (freshFolder, _) = resolveResultsFolder(appContext, treeUri)
                    ?: return@withContext false
                writeDocument(appContext, freshFolder, json)
            }
            lastWrittenTreeUri = treeUri
            lastWrittenContentHash = snapshot.contentHash
            true
        }
    }

    private fun invalidateCache() {
        cachedResultsFolder = null
        lastWrittenTreeUri = null
        lastWrittenContentHash = null
    }

    private fun resolveResultsFolder(context: Context, treeUri: Uri): Pair<DocumentFile, Boolean>? {
        val nowElapsed = SystemClock.elapsedRealtime()
        val cached = cachedResultsFolder
        if (cached != null && cached.treeUri == treeUri) {
            val withinTtl = (nowElapsed - cached.cachedAtElapsedMs) < RESULTS_FOLDER_CACHE_TTL_MS
            if (withinTtl && cached.folder.exists()) {
                return cached.folder to true
            }
            if (!cached.folder.exists()) {
                invalidateCache()
            }
        } else if (cached != null) {
            invalidateCache()
        }

        if (!AthenaStorage.ensureStructure(context)) {
            cachedResultsFolder = null
            return null
        }
        val folder = AthenaStorage.folder(context, "results")
            ?: throw IOException("De map Documents/Athena/results is niet beschikbaar.")
        cachedResultsFolder = CachedResultsFolder(
            treeUri = treeUri,
            folder = folder,
            cachedAtElapsedMs = nowElapsed
        )
        return folder to false
    }

    private fun buildSnapshot(
        context: Context,
        profile: UserProfile,
        rounds: List<SurveyRoundEntity>,
        visits: List<FieldSurveyVisitEntity>,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
        simultaneousLinks: List<SimultaneousLinkEntity>
    ): DocumentSnapshot {
        val assignedBlocks = profile.assignedUtmBlocks
            .mapNotNull(UtmUtil::parseAssignedBlock)
            .distinctBy { it.code }
            .sortedBy { it.code }
        val centers = profile.assignedQuadrants.associateBy {
            it.blockCode to it.quadrant
        }
        val standplaatsen = profile.assignedStandplaatsen
            .filterNot { it.source == "ROUTE" }
            .associateBy { it.blockCode to it.quadrant }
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
        val stationVisitsJson = JSONArray()
        stationVisits.forEach { stationVisitsJson.put(stationVisitJson(it)) }
        val simultaneousLinksJson = JSONArray()
        simultaneousLinks.forEach { simultaneousLinksJson.put(simultaneousLinkJson(it)) }

        val user = JSONObject()
            .put("fullName", profile.fullName)
            .put("email", profile.email)
            .put("phone", profile.phone)
            .put("role", profile.role.name)
            .put(
                "coordinator",
                JSONObject()
                    .put("name", profile.coordinatorName)
                    .put("email", profile.coordinatorEmail)
            )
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
            .put("stationVisits", stationVisitsJson)
            .put(
                "homeLocation",
                profile.homeLocation?.let {
                    JSONObject()
                        .put("addressLabel", it.addressLabel)
                        .put("location", coordinateJson(it.latitude, it.longitude))
                } ?: JSONObject.NULL
            )
            .put("observations", observationsJson)
            .put("simultaneousLinks", simultaneousLinksJson)

        val now = System.currentTimeMillis()
        val (id, createdAt) = dataSetIdentity(context, now)
        val createdAtIso = iso8601(createdAt)
        val canonicalContent = JSONObject()
            .put("schema", SCHEMA_NAME)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("dataSetId", id)
            .put("createdAt", createdAtIso)
            .put("user", user)
            .put("survey", survey)
            .toString()
        return DocumentSnapshot(
            contentHash = sha256Hex(canonicalContent),
            dataSetId = id,
            createdAtIso = createdAtIso,
            updatedAtIso = iso8601(now),
            user = user,
            survey = survey
        )
    }

    private fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            digest.forEach { byte ->
                val unsigned = byte.toInt() and 0xFF
                append(HEX_CHARS[unsigned ushr 4])
                append(HEX_CHARS[unsigned and 0x0F])
            }
        }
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
            .put("stationUtmCode", observation.stationUtmCode)
            .put("triggerPhase", observation.triggerPhase)
            .put("responseLatencySeconds", observation.responseLatencySeconds)
            .put("behaviorType", observation.behaviorType)
            .put("individualCount", observation.individualCount)
            .put("simultaneousGroupId", observation.simultaneousGroupId)
            .put("windBeaufort", observation.windBeaufort)
            .put("windSpeedMs", observation.windSpeedMs)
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

    private fun stationVisitJson(visit: StationVisitEntity): JSONObject =
        JSONObject()
            .put("id", visit.id)
            .put("visitId", visit.visitId ?: JSONObject.NULL)
            .put("surveyYear", visit.surveyYear)
            .put("roundNumber", visit.roundNumber)
            .put("utmCode", visit.utmCode)
            .put("quadrant", visit.quadrant)
            .put("surveyDate", visit.surveyDate)
            .put("location", coordinateJson(visit.latitude, visit.longitude))
            .put(
                "startedAt",
                if (visit.startedAtMillis > 0) iso8601(visit.startedAtMillis) else JSONObject.NULL
            )
            .put(
                "endedAt",
                if (visit.endedAtMillis > 0) iso8601(visit.endedAtMillis) else JSONObject.NULL
            )
            .put("playbackDurationSeconds", visit.playbackDurationSeconds)
            .put("outcome", visit.outcome)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", visit.temperatureC)
                    .put("precipitation", visit.precipitation)
                    .put("cloudCover", visit.cloudCover)
                    .put("wind", visit.wind)
                    .put("windBeaufort", visit.windBeaufort)
                    .put("windSpeedMs", visit.windSpeedMs)
                    .put("moonPhase", visit.moonPhase)
            )
            .put("notes", visit.notes)
            .put("createdAt", iso8601(visit.createdAtMillis))

    private fun simultaneousLinkJson(link: SimultaneousLinkEntity): JSONObject =
        JSONObject()
            .put("id", link.id)
            .put("simultaneousGroupId", link.simultaneousGroupId)
            .put("visitId", link.visitId ?: JSONObject.NULL)
            .put("fromObservationId", link.fromObservationId)
            .put("toObservationId", link.toObservationId)
            .put("fromLocation", coordinateJson(link.fromLatitude, link.fromLongitude))
            .put("toLocation", coordinateJson(link.toLatitude, link.toLongitude))
            .put("distanceMeters", link.distanceMeters)
            .put(
                "linkStyle",
                link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
            )
            .put("createdAt", iso8601(link.createdAtMillis))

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
