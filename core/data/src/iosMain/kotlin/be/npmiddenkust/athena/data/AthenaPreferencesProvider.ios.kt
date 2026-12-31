package be.npmiddenkust.athena.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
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
                    val fileManager = NSFileManager.defaultManager
                    val appSupportUrl = fileManager.URLForDirectory(
                        directory = NSApplicationSupportDirectory,
                        inDomain = NSUserDomainMask,
                        appropriateForURL = null,
                        create = true,
                        error = null,
                    )
                    val basePath = requireNotNull(appSupportUrl?.path) {
                        "Kon iOS Application Support-map niet bepalen voor DataStore."
                    }
                    if (!fileManager.fileExistsAtPath(basePath)) {
                        fileManager.createDirectoryAtPath(
                            path = basePath,
                            withIntermediateDirectories = true,
                            attributes = null,
                            error = null,
                        )
                    }
                    "$basePath/$fileName".toPath()
                },
            ).also { instances[fileName] = it }
        }
    }
}
