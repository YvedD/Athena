package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaFileStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

/**
 * Multiplatform coördinator voor gedebouncete synchronisatie van `athena-project-data.json`
 * naar `results/` via [AthenaFileStorage].
 */
@OptIn(ExperimentalTime::class)
class ProjectDataSyncManager(
    private val database: AthenaDatabase,
    private val userProfileRepository: UserProfileRepository,
    private val identityRepository: ProjectDataIdentityRepository,
    private val fileStorage: AthenaFileStorage,
    private val onSyncError: (Throwable) -> Unit = {}
) {
    private val stateMutex = Mutex()
    private val syncMutex = Mutex()
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var pendingSyncJob: Job? = null
    private var activeSyncJob: Job? = null
    private var hasPendingSync: Boolean = false

    private var lastWrittenToken: String? = null
    private var lastWrittenContentHash: String? = null

    fun syncAsync() {
        syncScope.launch {
            stateMutex.withLock {
                hasPendingSync = true
                pendingSyncJob?.cancel()
                pendingSyncJob = syncScope.launch {
                    delay(DEBOUNCE_DELAY_MS.milliseconds)
                    stateMutex.withLock {
                        pendingSyncJob = null
                        ensureActiveSyncLocked()
                    }
                }
            }
        }
    }

    suspend fun awaitPendingSync() {
        while (true) {
            val jobToJoin = stateMutex.withLock {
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
        try {
            while (true) {
                val shouldRun = stateMutex.withLock {
                    if (!hasPendingSync || pendingSyncJob?.isActive == true) {
                        activeSyncJob = null
                        false
                    } else {
                        hasPendingSync = false
                        true
                    }
                }
                if (!shouldRun) break
                try {
                    syncIfAccessible()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    onSyncError(error)
                }
            }
        } finally {
            stateMutex.withLock {
                activeSyncJob = null
            }
        }
    }

    suspend fun syncIfAccessible(): Boolean = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!fileStorage.isStorageReady()) {
                invalidateCache()
                return@withContext false
            }
            val storageToken = fileStorage.currentStorageToken()
            if (storageToken.isNullOrBlank()) {
                invalidateCache()
                return@withContext false
            }

            val profile = userProfileRepository.read()
            val dao = database.surveyDao()
            val rounds = dao.getAllSurveyRounds()
            val visits = dao.getAllFieldSurveyVisits()
            val stationVisits = dao.getAllStationVisits()
            val plannedStations = dao.getAllPlannedStations()
            val observations = dao.getAllObservations()
            val simultaneousLinks = dao.getAllSimultaneousLinks()
            val now = Clock.System.now().toEpochMilliseconds()
            val identity = identityRepository.getOrCreate(now)
            val snapshot = ProjectDataJsonSerializer.buildProjectSnapshot(
                profile = profile,
                rounds = rounds,
                visits = visits,
                stationVisits = stationVisits,
                observations = observations,
                simultaneousLinks = simultaneousLinks,
                identity = identity,
                nowMillis = now,
                plannedStations = plannedStations
            )
            if (lastWrittenToken == storageToken && lastWrittenContentHash == snapshot.contentHash) {
                return@withContext true
            }
            val json = snapshot.toPrettyJson()
            val written = fileStorage.writeText(
                folder = "results",
                fileName = FILE_NAME,
                content = json,
                mimeType = MIME_TYPE,
                atomic = true
            )
            if (written == null) {
                invalidateCache()
                return@withContext false
            }
            lastWrittenToken = storageToken
            lastWrittenContentHash = snapshot.contentHash
            true
        }
    }

    private fun invalidateCache() {
        lastWrittenToken = null
        lastWrittenContentHash = null
    }

    companion object {
        const val FILE_NAME = "athena-project-data.json"
        private const val MIME_TYPE = "application/json"
        private const val DEBOUNCE_DELAY_MS = 1_500L
    }
}
