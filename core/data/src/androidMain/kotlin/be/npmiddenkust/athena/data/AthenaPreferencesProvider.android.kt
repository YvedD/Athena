package be.npmiddenkust.athena.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile

/**
 * Android-implementatie met procesbrede DataStore-singletons en eenmalige, stille migratie
 * vanuit de bestaande Android `SharedPreferences`-bestanden zodat gebruikers na een update
 * al hun profiel-, Wat-is-nieuw-, nachtzicht- en dataset-instellingen behouden.
 */
actual class AthenaPreferencesProvider(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    actual val userProfileDataStore: DataStore<Preferences>
        get() = getOrCreate(
            context = appContext,
            storeName = STORE_USER_PROFILE,
            legacySharedPrefsName = STORE_USER_PROFILE
        )

    actual val whatsNewDataStore: DataStore<Preferences>
        get() = getOrCreate(
            context = appContext,
            storeName = STORE_WHATS_NEW,
            legacySharedPrefsName = LEGACY_PREFS_WHATS_NEW
        )

    actual val nightVisionDataStore: DataStore<Preferences>
        get() = getOrCreate(
            context = appContext,
            storeName = STORE_NIGHT_VISION,
            legacySharedPrefsName = LEGACY_PREFS_NIGHT_VISION
        )

    actual val projectDataMetaDataStore: DataStore<Preferences>
        get() = getOrCreate(
            context = appContext,
            storeName = STORE_PROJECT_DATA_META,
            legacySharedPrefsName = LEGACY_PREFS_PROJECT_DATA
        )

    companion object {
        private const val STORE_USER_PROFILE = "user_profile"
        private const val STORE_WHATS_NEW = "athena_whats_new"
        private const val STORE_NIGHT_VISION = "athena_night_vision"
        private const val STORE_PROJECT_DATA_META = "project_data_json"

        private const val LEGACY_PREFS_WHATS_NEW = "athena_start_ui"
        private const val LEGACY_PREFS_NIGHT_VISION = "athena_night_vision"
        private const val LEGACY_PREFS_PROJECT_DATA = "project_data_json"

        private val lock = Any()
        private val instances = HashMap<String, DataStore<Preferences>>()

        private fun getOrCreate(
            context: Context,
            storeName: String,
            legacySharedPrefsName: String?
        ): DataStore<Preferences> = synchronized(lock) {
            instances[storeName] ?: PreferenceDataStoreFactory.create(
                migrations = if (legacySharedPrefsName != null) {
                    listOf(SharedPreferencesMigration(context, legacySharedPrefsName))
                } else {
                    emptyList()
                },
                produceFile = { context.preferencesDataStoreFile(storeName) }
            ).also { instances[storeName] = it }
        }
    }
}
