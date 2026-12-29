package be.npmiddenkust.athena

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class ProjectDataIdentity(
    val dataSetId: String,
    val createdAtMillis: Long
)

/**
 * Bewaart de stabiele `dataSetId` en `createdAt` voor project- en uitwisselings-JSON
 * in multiplatform [DataStore].
 */
class ProjectDataIdentityRepository(
    private val dataStore: DataStore<Preferences>
) {
    @OptIn(ExperimentalUuidApi::class)
    suspend fun getOrCreate(nowMillis: Long): ProjectDataIdentity = withContext(Dispatchers.IO) {
        val current = dataStore.data.first()
        val existingId = current[KEY_DATA_SET_ID]
        val existingCreatedAt = current[KEY_DATA_SET_CREATED_AT]
        if (!existingId.isNullOrBlank() && existingCreatedAt != null && existingCreatedAt > 0L) {
            return@withContext ProjectDataIdentity(existingId, existingCreatedAt)
        }
        val resolvedId = existingId?.takeIf(String::isNotBlank) ?: Uuid.random().toString()
        val resolvedCreatedAt = existingCreatedAt?.takeIf { it > 0L } ?: nowMillis
        dataStore.edit { editable ->
            editable[KEY_DATA_SET_ID] = resolvedId
            editable[KEY_DATA_SET_CREATED_AT] = resolvedCreatedAt
        }
        ProjectDataIdentity(resolvedId, resolvedCreatedAt)
    }

    companion object {
        private val KEY_DATA_SET_ID = stringPreferencesKey("data_set_id")
        private val KEY_DATA_SET_CREATED_AT = longPreferencesKey("data_set_created_at")
    }
}
