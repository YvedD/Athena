package be.npmiddenkust.athena

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WhatsNewState(
    val shouldAutoShow: Boolean,
    val hasUnreadBadge: Boolean,
    val isLatestDismissed: Boolean
)

/**
 * Slaat per grote 'Wat is nieuw'-editie op of de gebruiker deze al gezien of verborgen heeft.
 *
 * Omdat de voorkeur gekoppeld is aan het oplopende [WhatsNewRelease.id], springt de dialoog
 * automatisch opnieuw één keer open zodra een volgende belangrijke update verschijnt.
 */
object WhatsNewPreferences {
    const val PREFS_NAME = "athena_start_ui"
    private const val KEY_LAST_DISMISSED_ID = "whats_new_last_dismissed_id"
    private const val KEY_LAST_SEEN_ID = "whats_new_last_seen_id"
    private const val KEY_LEGACY_HIDE_WELCOME = "hide_welcome_dialog"
    private const val LEGACY_MIGRATED_ID = 1

    suspend fun readState(
        context: Context,
        latestReleaseId: Int = WhatsNewCatalog.latest.id
    ): WhatsNewState = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var lastDismissedId = prefs.getInt(KEY_LAST_DISMISSED_ID, 0)
        if (lastDismissedId == 0 && prefs.getBoolean(KEY_LEGACY_HIDE_WELCOME, false)) {
            // Bestaande gebruikers die de oude v1.0 welkomstgids hadden verborgen, krijgen
            // toch eenmalig de nieuwe belangrijke update (id >= 2) te zien.
            lastDismissedId = LEGACY_MIGRATED_ID
            prefs.edit().putInt(KEY_LAST_DISMISSED_ID, lastDismissedId).apply()
        }
        val lastSeenId = prefs.getInt(KEY_LAST_SEEN_ID, 0)
        val isLatestDismissed = lastDismissedId >= latestReleaseId
        WhatsNewState(
            shouldAutoShow = !isLatestDismissed,
            hasUnreadBadge = lastSeenId < latestReleaseId,
            isLatestDismissed = isLatestDismissed
        )
    }

    fun markSeen(
        context: Context,
        releaseId: Int = WhatsNewCatalog.latest.id
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentSeen = prefs.getInt(KEY_LAST_SEEN_ID, 0)
        if (releaseId > currentSeen) {
            prefs.edit().putInt(KEY_LAST_SEEN_ID, releaseId).apply()
        }
    }

    fun setLatestDismissed(
        context: Context,
        dismissed: Boolean,
        releaseId: Int = WhatsNewCatalog.latest.id
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val targetId = if (dismissed) releaseId else (releaseId - 1).coerceAtLeast(0)
        prefs.edit().putInt(KEY_LAST_DISMISSED_ID, targetId).apply()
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
