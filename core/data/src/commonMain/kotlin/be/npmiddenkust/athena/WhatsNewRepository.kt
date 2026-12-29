package be.npmiddenkust.athena

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class WhatsNewState(
    val shouldAutoShow: Boolean,
    val hasUnreadBadge: Boolean,
    val isLatestDismissed: Boolean
)

/**
 * Multiplatform opslag voor de 'Wat is nieuw'-status per oplopende [WhatsNewRelease.id].
 */
class WhatsNewRepository(
    private val dataStore: DataStore<Preferences>
) {
    suspend fun readState(
        latestReleaseId: Int = WhatsNewCatalog.latest.id
    ): WhatsNewState = withContext(Dispatchers.IO) {
        val prefs = dataStore.data.first()
        var lastDismissedId = prefs[KEY_LAST_DISMISSED_ID] ?: 0
        if (lastDismissedId == 0 && (prefs[KEY_LEGACY_HIDE_WELCOME] == true)) {
            lastDismissedId = LEGACY_MIGRATED_ID
            dataStore.edit { editable ->
                editable[KEY_LAST_DISMISSED_ID] = lastDismissedId
            }
        }
        val lastSeenId = prefs[KEY_LAST_SEEN_ID] ?: 0
        val isLatestDismissed = lastDismissedId >= latestReleaseId
        WhatsNewState(
            shouldAutoShow = !isLatestDismissed,
            hasUnreadBadge = lastSeenId < latestReleaseId,
            isLatestDismissed = isLatestDismissed
        )
    }

    suspend fun markSeen(releaseId: Int = WhatsNewCatalog.latest.id) {
        withContext(Dispatchers.IO) {
            dataStore.edit { editable ->
                val currentSeen = editable[KEY_LAST_SEEN_ID] ?: 0
                if (releaseId > currentSeen) {
                    editable[KEY_LAST_SEEN_ID] = releaseId
                }
            }
        }
    }

    suspend fun setLatestDismissed(
        dismissed: Boolean,
        releaseId: Int = WhatsNewCatalog.latest.id
    ) {
        withContext(Dispatchers.IO) {
            val targetId = if (dismissed) releaseId else (releaseId - 1).coerceAtLeast(0)
            dataStore.edit { editable ->
                editable[KEY_LAST_DISMISSED_ID] = targetId
            }
        }
    }

    suspend fun isWelcomeGuideHidden(): Boolean = withContext(Dispatchers.IO) {
        val prefs = dataStore.data.first()
        prefs[KEY_HIDE_WELCOME_GUIDE] ?: (prefs[KEY_LEGACY_HIDE_WELCOME] == true)
    }

    suspend fun setWelcomeGuideHidden(hidden: Boolean) {
        withContext(Dispatchers.IO) {
            dataStore.edit { editable ->
                editable[KEY_HIDE_WELCOME_GUIDE] = hidden
                editable[KEY_LEGACY_HIDE_WELCOME] = hidden
            }
        }
    }

    suspend fun reset() {
        withContext(Dispatchers.IO) {
            dataStore.edit { editable ->
                editable.remove(KEY_LAST_DISMISSED_ID)
                editable.remove(KEY_LAST_SEEN_ID)
                editable.remove(KEY_LEGACY_HIDE_WELCOME)
            }
        }
    }

    suspend fun flush() {
        withContext(Dispatchers.IO) {
            dataStore.updateData { it }
        }
    }

    companion object {
        private val KEY_LAST_DISMISSED_ID = intPreferencesKey("whats_new_last_dismissed_id")
        private val KEY_LAST_SEEN_ID = intPreferencesKey("whats_new_last_seen_id")
        private val KEY_HIDE_WELCOME_GUIDE = booleanPreferencesKey("hide_welcome_guide_dialog")
        private val KEY_LEGACY_HIDE_WELCOME = booleanPreferencesKey("hide_welcome_dialog")
        private const val LEGACY_MIGRATED_ID = 1
    }
}
