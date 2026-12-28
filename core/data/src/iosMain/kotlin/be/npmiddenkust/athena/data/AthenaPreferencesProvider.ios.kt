package be.npmiddenkust.athena.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
actual class AthenaPreferencesProvider {

    actual val userProfileDataStore: DataStore<Preferences>
        get() = getOrCreate("user_profile.preferences_pb")

    actual val whatsNewDataStore: DataStore<Preferences>
        get() = getOrCreate("athena_whats_new.preferences_pb")

    actual val nightVisionDataStore: DataStore<Preferences>
        get() = getOrCreate("athena_night_vision.preferences_pb")

    actual val projectDataMetaDataStore: DataStore<Preferences>
        get() = getOrCreate("project_data_json.preferences_pb")

    companion object {
        private val instances = HashMap<String, DataStore<Preferences>>()

        private fun getOrCreate(fileName: String): DataStore<Preferences> {
            return instances[fileName] ?: PreferenceDataStoreFactory.createWithPath(
                produceFile = {
                    val docsUrl = NSFileManager.defaultManager.URLForDirectory(
                        directory = NSDocumentDirectory,
                        inDomain = NSUserDomainMask,
                        appropriateForURL = null,
                        create = true,
                        error = null
                    )
                    val basePath = requireNotNull(docsUrl?.path) {
                        "Kon iOS Documents-map niet bepalen voor DataStore."
                    }
                    "$basePath/$fileName".toPath()
                }
            ).also { instances[fileName] = it }
        }
    }
}
