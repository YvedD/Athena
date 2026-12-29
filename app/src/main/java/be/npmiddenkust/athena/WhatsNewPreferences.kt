package be.npmiddenkust.athena

import android.content.Context
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Dunne Android-facade bovenop [WhatsNewRepository] (`:core:data`) met KMP DataStore
 * en stille eenmalige migratie vanuit `athena_start_ui` SharedPreferences.
 */
object WhatsNewPreferences {
    const val PREFS_NAME = "athena_start_ui"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun repository(context: Context): WhatsNewRepository =
        WhatsNewRepository(
            AthenaPreferencesProvider(context.applicationContext ?: context).whatsNewDataStore
        )

    suspend fun readState(
        context: Context,
        latestReleaseId: Int = WhatsNewCatalog.latest.id
    ): WhatsNewState = repository(context).readState(latestReleaseId)

    fun markSeen(
        context: Context,
        releaseId: Int = WhatsNewCatalog.latest.id
    ) {
        val repo = repository(context)
        ioScope.launch {
            repo.markSeen(releaseId)
        }
    }

    fun setLatestDismissed(
        context: Context,
        dismissed: Boolean,
        releaseId: Int = WhatsNewCatalog.latest.id
    ) {
        val repo = repository(context)
        ioScope.launch {
            repo.setLatestDismissed(dismissed, releaseId)
        }
    }

    suspend fun reset(context: Context) {
        repository(context).reset()
    }

    fun reset(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_LAST_DISMISSED_ID)
            .remove(KEY_LAST_SEEN_ID)
            .remove(KEY_LEGACY_HIDE_WELCOME)
            .commit()
    }
}
