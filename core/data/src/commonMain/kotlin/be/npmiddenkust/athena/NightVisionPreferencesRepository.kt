package be.npmiddenkust.athena

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Multiplatform DataStore-opslag voor de voorkeuren van de kaart- en nachtzichtmodus.
 */
class NightVisionPreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {
    suspend fun getSavedModeName(): String? = withContext(Dispatchers.IO) {
        dataStore.data.first()[KEY_MAP_THEME_MODE]
    }

    suspend fun getLastNonRedModeName(): String? = withContext(Dispatchers.IO) {
        dataStore.data.first()[KEY_LAST_NON_RED_MODE]
    }

    suspend fun saveSelectedModeName(modeName: String, isRedLight: Boolean) {
        withContext(Dispatchers.IO) {
            dataStore.edit { editable ->
                editable[KEY_MAP_THEME_MODE] = modeName
                if (!isRedLight) {
                    editable[KEY_LAST_NON_RED_MODE] = modeName
                }
            }
        }
    }

    companion object {
        private val KEY_MAP_THEME_MODE = stringPreferencesKey("map_theme_mode")
        private val KEY_LAST_NON_RED_MODE = stringPreferencesKey("last_non_red_mode")
    }
}
