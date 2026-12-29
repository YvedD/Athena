package be.npmiddenkust.athena

import android.content.Context
import be.npmiddenkust.athena.data.AthenaPreferencesProvider

/**
 * Dunne Android-facade bovenop [UserProfileRepository] (`:core:data`) met multiplatform DataStore
 * en automatische eenmalige migratie vanuit bestaande Android-opslag.
 */
internal object UserProfileStore {

    fun repository(context: Context): UserProfileRepository =
        UserProfileRepository(
            AthenaPreferencesProvider(context.applicationContext ?: context).userProfileDataStore
        )

    suspend fun read(context: Context): UserProfile =
        repository(context).read()

    suspend fun save(context: Context, profile: UserProfile) {
        repository(context).save(profile)
    }

    suspend fun updatePersonalAndRole(
        context: Context,
        fullName: String,
        email: String,
        streetAndNumber: String,
        postalCode: String,
        municipality: String,
        phone: String,
        role: UserRole,
        coordinatorName: String,
        coordinatorEmail: String
    ) {
        repository(context).updatePersonalAndRole(
            fullName = fullName,
            email = email,
            streetAndNumber = streetAndNumber,
            postalCode = postalCode,
            municipality = municipality,
            phone = phone,
            role = role,
            coordinatorName = coordinatorName,
            coordinatorEmail = coordinatorEmail
        )
    }

    suspend fun saveAssignedUtmBlocks(context: Context, blocks: Set<String>) {
        repository(context).saveAssignedUtmBlocks(blocks)
    }

    suspend fun updateRoleAndCoordinator(
        context: Context,
        role: UserRole,
        coordinatorName: String,
        coordinatorEmail: String
    ) {
        repository(context).updateRoleAndCoordinator(
            role = role,
            coordinatorName = coordinatorName,
            coordinatorEmail = coordinatorEmail
        )
    }

    suspend fun saveAssignedQuadrants(context: Context, quadrants: List<AssignedQuadrant>) {
        repository(context).saveAssignedQuadrants(quadrants)
    }

    suspend fun replaceAssignedStandplaatsFromUser(
        context: Context,
        standplaats: AssignedStandplaats
    ): Boolean = repository(context).replaceAssignedStandplaatsFromUser(standplaats)

    suspend fun saveHomeLocation(context: Context, location: HomeLocation) {
        repository(context).saveHomeLocation(location)
    }

    suspend fun flush(context: Context) {
        repository(context).flush()
    }

    fun isComplete(profile: UserProfile): Boolean =
        UserProfileRepository.isComplete(profile)
}
