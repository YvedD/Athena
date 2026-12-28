package be.npmiddenkust.athena.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

/**
 * Levert multiplatform [DataStore]<[Preferences]>-instanties voor profiel,
 * Wat-is-nieuw-status, nachtzichtmodus en projectdata-identiteit.
 */
expect class AthenaPreferencesProvider {
    val userProfileDataStore: DataStore<Preferences>
    val whatsNewDataStore: DataStore<Preferences>
    val nightVisionDataStore: DataStore<Preferences>
    val projectDataMetaDataStore: DataStore<Preferences>
}
