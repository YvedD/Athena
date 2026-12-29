package be.npmiddenkust.athena

import android.content.Context
import android.util.Log
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.SurveyDatabaseProvider

/**
 * Dunne Android-facade bovenop [ProjectDataSyncManager] en [ProjectDataJsonSerializer] (`:core:data`).
 */
internal object ProjectDataJsonStore {
    const val FILE_NAME = ProjectDataSyncManager.FILE_NAME
    private const val TAG = "ProjectDataJsonStore"

    private val lock = Any()

    @Volatile
    private var syncManager: ProjectDataSyncManager? = null

    private fun manager(context: Context): ProjectDataSyncManager =
        syncManager ?: synchronized(lock) {
            syncManager ?: run {
                val appContext = context.applicationContext ?: context
                val prefs = AthenaPreferencesProvider(appContext)
                ProjectDataSyncManager(
                    database = SurveyDatabaseProvider.database(appContext),
                    userProfileRepository = UserProfileRepository(prefs.userProfileDataStore),
                    identityRepository = ProjectDataIdentityRepository(prefs.projectDataMetaDataStore),
                    fileStorage = AthenaStorage.fileStorage(appContext),
                    onSyncError = { error ->
                        Log.e(TAG, "Projectgegevens konden niet naar JSON worden gesynchroniseerd", error)
                    }
                )
            }.also { syncManager = it }
        }

    fun syncAsync(context: Context) {
        manager(context).syncAsync()
    }

    suspend fun awaitPendingSync() {
        syncManager?.awaitPendingSync()
    }

    suspend fun syncIfAccessible(context: Context): Boolean =
        manager(context).syncIfAccessible()
}
