package be.npmiddenkust.athena

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Serializable
data class AssignedQuadrant(
    val blockCode: String,
    val quadrant: Int,
    val latitude: Double,
    val longitude: Double
)

@OptIn(ExperimentalTime::class)
@Serializable
data class AssignedStandplaats(
    val blockCode: String,
    val quadrant: Int,
    val latitude: Double,
    val longitude: Double,
    val source: String = "USER_SELECTED",
    val updatedAtMillis: Long = Clock.System.now().toEpochMilliseconds()
)

enum class UserRole {
    OBSERVER,
    PROJECT_COORDINATOR
}

data class UserProfile(
    val fullName: String = "",
    val streetAndNumber: String = "",
    val postalCode: String = "",
    val municipality: String = "",
    val email: String = "",
    val phone: String = "",
    val role: UserRole = UserRole.OBSERVER,
    val coordinatorName: String = "",
    val coordinatorEmail: String = "",
    val assignedUtmBlocks: Set<String> = emptySet(),
    val assignedQuadrants: List<AssignedQuadrant> = emptyList(),
    val assignedStandplaatsen: List<AssignedStandplaats> = emptyList(),
    val homeLocation: HomeLocation? = null
)

@Serializable
private data class HomeLocationDto(
    val latitude: Double,
    val longitude: Double,
    val addressLabel: String
)

@Serializable
private data class AssignedStandplaatsDto(
    val blockCode: String,
    val quadrant: Int,
    val latitude: Double,
    val longitude: Double,
    val source: String = "ROUTE",
    val updatedAtMillis: Long = 0L
)

class UserProfileRepository(
    private val dataStore: DataStore<Preferences>
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val profileFlow: Flow<UserProfile> = dataStore.data.map(::decodeProfile)

    suspend fun read(): UserProfile = withContext(Dispatchers.IO) {
        decodeProfile(dataStore.data.first())
    }

    suspend fun save(profile: UserProfile) {
        withContext(Dispatchers.IO) {
            dataStore.edit { preferences ->
                val previousBlocks = preferences[assignedUtmBlocksKey].orEmpty()
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                val normalizedNewBlocks = profile.assignedUtmBlocks
                    .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
                    .toSet()
                val blocksChanged = previousBlocks != profile.assignedUtmBlocks
                preferences[fullNameKey] = profile.fullName
                preferences[streetAndNumberKey] = profile.streetAndNumber
                preferences[postalCodeKey] = profile.postalCode
                preferences[municipalityKey] = profile.municipality
                preferences[emailKey] = profile.email
                preferences[phoneKey] = profile.phone
                preferences[userRoleKey] = profile.role.name
                preferences[coordinatorNameKey] = profile.coordinatorName.trim()
                preferences[coordinatorEmailKey] = profile.coordinatorEmail.trim()
                preferences[assignedUtmBlocksKey] = profile.assignedUtmBlocks.sorted().joinToString("\n")
                if (blocksChanged) {
                    preferences[assignedQuadrantsKey] = ""
                    val keptStandplaatsen = decodeAssignedStandplaatsen(
                        preferences[assignedStandplaatsenKey].orEmpty()
                    ).filter { it.blockCode in normalizedNewBlocks }
                    preferences[assignedStandplaatsenKey] =
                        if (keptStandplaatsen.isEmpty()) "" else encodeAssignedStandplaatsen(keptStandplaatsen)
                }
                preferences.remove(navigationRoutePlanKey)
                preferences.remove(legacyFirstNameKey)
                preferences.remove(legacyLastNameKey)
                preferences.remove(legacyOrganizationKey)
            }
        }
    }

    suspend fun updatePersonalAndRole(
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
        withContext(Dispatchers.IO) {
            dataStore.edit { preferences ->
                preferences[fullNameKey] = fullName.trim()
                preferences[emailKey] = email.trim()
                preferences[streetAndNumberKey] = streetAndNumber.trim()
                preferences[postalCodeKey] = postalCode.trim()
                preferences[municipalityKey] = municipality.trim()
                preferences[phoneKey] = phone.trim()
                preferences[userRoleKey] = role.name
                preferences[coordinatorNameKey] = coordinatorName.trim()
                preferences[coordinatorEmailKey] = coordinatorEmail.trim()
                preferences.remove(legacyFirstNameKey)
                preferences.remove(legacyLastNameKey)
                preferences.remove(legacyOrganizationKey)
            }
        }
    }

    suspend fun saveAssignedUtmBlocks(blocks: Set<String>) {
        withContext(Dispatchers.IO) {
            dataStore.edit { preferences ->
                val cleanedBlocks = blocks
                    .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
                    .toSet()
                val previousBlocks = preferences[assignedUtmBlocksKey].orEmpty()
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                val blocksChanged = previousBlocks != cleanedBlocks
                preferences[assignedUtmBlocksKey] = cleanedBlocks.sorted().joinToString("\n")
                if (blocksChanged) {
                    preferences[assignedQuadrantsKey] = ""
                    val keptStandplaatsen = decodeAssignedStandplaatsen(
                        preferences[assignedStandplaatsenKey].orEmpty()
                    ).filter { it.blockCode in cleanedBlocks }
                    preferences[assignedStandplaatsenKey] =
                        if (keptStandplaatsen.isEmpty()) "" else encodeAssignedStandplaatsen(keptStandplaatsen)
                    preferences.remove(navigationRoutePlanKey)
                }
            }
        }
    }

    suspend fun updateRoleAndCoordinator(
        role: UserRole,
        coordinatorName: String,
        coordinatorEmail: String
    ) {
        withContext(Dispatchers.IO) {
            dataStore.edit { preferences ->
                preferences[userRoleKey] = role.name
                preferences[coordinatorNameKey] = coordinatorName.trim()
                preferences[coordinatorEmailKey] = coordinatorEmail.trim()
            }
        }
    }

    suspend fun saveAssignedQuadrants(quadrants: List<AssignedQuadrant>) {
        withContext(Dispatchers.IO) {
            require(quadrants.all {
                it.blockCode.isNotBlank() &&
                    it.quadrant in 1..4 &&
                    it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                    it.longitude.isFinite() && it.longitude in -180.0..180.0
            }) { "Ongeldige UTM-kwadrantlocatie." }
            dataStore.edit { preferences ->
                preferences[assignedQuadrantsKey] = encodeAssignedQuadrants(quadrants)
            }
        }
    }

    suspend fun replaceAssignedStandplaatsFromUser(standplaats: AssignedStandplaats): Boolean =
        withContext(Dispatchers.IO) {
            require(
                standplaats.blockCode.isNotBlank() &&
                    standplaats.quadrant in 1..4 &&
                    standplaats.latitude.isFinite() && standplaats.latitude in -90.0..90.0 &&
                    standplaats.longitude.isFinite() && standplaats.longitude in -180.0..180.0 &&
                    standplaats.source == "USER_SELECTED"
            ) { "Ongeldige handmatig gekozen standplaats." }
            var wasAssigned = false
            dataStore.edit { preferences ->
                val assignedBlockCodes = preferences[assignedUtmBlocksKey].orEmpty()
                    .lineSequence()
                    .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
                    .toSet()
                if (standplaats.blockCode !in assignedBlockCodes) return@edit

                val existing = decodeAssignedStandplaatsen(
                    preferences[assignedStandplaatsenKey].orEmpty()
                )
                val updated = (existing.filterNot {
                    it.blockCode == standplaats.blockCode &&
                        it.quadrant == standplaats.quadrant
                } + standplaats).sortedWith(
                    compareBy<AssignedStandplaats> { it.blockCode }.thenBy { it.quadrant }
                )
                preferences[assignedStandplaatsenKey] = encodeAssignedStandplaatsen(updated)
                preferences.remove(navigationRoutePlanKey)
                wasAssigned = true
            }
            wasAssigned
        }

    suspend fun saveHomeLocation(location: HomeLocation) {
        withContext(Dispatchers.IO) {
            require(
                location.latitude.isFinite() && location.latitude in -90.0..90.0 &&
                    location.longitude.isFinite() && location.longitude in -180.0..180.0 &&
                    location.addressLabel.isNotBlank()
            ) { "Ongeldige thuislocatie." }
            dataStore.edit { preferences ->
                preferences[homeLocationKey] = json.encodeToString(
                    HomeLocationDto(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        addressLabel = location.addressLabel
                    )
                )
            }
        }
    }

    suspend fun flush() {
        withContext(Dispatchers.IO) {
            dataStore.updateData { it }
        }
    }

    private fun decodeProfile(preferences: Preferences): UserProfile {
        val oldFullName = listOf(
            preferences[legacyFirstNameKey].orEmpty(),
            preferences[legacyLastNameKey].orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" ")
        return UserProfile(
            fullName = preferences[fullNameKey].orEmpty().ifBlank { oldFullName },
            streetAndNumber = preferences[streetAndNumberKey].orEmpty(),
            postalCode = preferences[postalCodeKey].orEmpty(),
            municipality = preferences[municipalityKey].orEmpty(),
            email = preferences[emailKey].orEmpty(),
            phone = preferences[phoneKey].orEmpty(),
            role = decodeUserRole(preferences[userRoleKey]),
            coordinatorName = preferences[coordinatorNameKey].orEmpty(),
            coordinatorEmail = preferences[coordinatorEmailKey].orEmpty(),
            assignedUtmBlocks = preferences[assignedUtmBlocksKey].orEmpty()
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
            assignedQuadrants = decodeAssignedQuadrants(
                preferences[assignedQuadrantsKey].orEmpty()
            ),
            assignedStandplaatsen = decodeAssignedStandplaatsen(
                preferences[assignedStandplaatsenKey].orEmpty()
            ),
            homeLocation = decodeHomeLocation(preferences[homeLocationKey].orEmpty())
        )
    }

    private fun encodeAssignedQuadrants(quadrants: List<AssignedQuadrant>): String =
        json.encodeToString(quadrants)

    private fun decodeAssignedQuadrants(value: String): List<AssignedQuadrant> {
        if (value.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AssignedQuadrant>>(value) }
            .getOrDefault(emptyList())
    }

    private fun encodeAssignedStandplaatsen(standplaatsen: List<AssignedStandplaats>): String =
        json.encodeToString(
            standplaatsen.map {
                AssignedStandplaatsDto(
                    blockCode = it.blockCode,
                    quadrant = it.quadrant,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    source = it.source,
                    updatedAtMillis = it.updatedAtMillis
                )
            }
        )

    private fun decodeAssignedStandplaatsen(value: String): List<AssignedStandplaats> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<AssignedStandplaatsDto>>(value)
                .filterNot { it.source == "ROUTE" }
                .map {
                    AssignedStandplaats(
                        blockCode = it.blockCode,
                        quadrant = it.quadrant,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        source = it.source,
                        updatedAtMillis = it.updatedAtMillis
                    )
                }
        }.getOrDefault(emptyList())
    }

    private fun decodeHomeLocation(value: String): HomeLocation? {
        if (value.isBlank()) return null
        return runCatching {
            val dto = json.decodeFromString<HomeLocationDto>(value)
            HomeLocation(
                latitude = dto.latitude,
                longitude = dto.longitude,
                addressLabel = dto.addressLabel
            )
        }.getOrNull()
    }

    private fun decodeUserRole(value: String?): UserRole =
        value?.trim()?.let { raw ->
            UserRole.entries.firstOrNull { it.name == raw }
        } ?: UserRole.OBSERVER

    companion object {
        private val EMAIL_REGEX = Regex(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
        )

        private val fullNameKey = stringPreferencesKey("full_name")
        private val streetAndNumberKey = stringPreferencesKey("street_and_number")
        private val postalCodeKey = stringPreferencesKey("postal_code")
        private val municipalityKey = stringPreferencesKey("municipality")
        private val legacyFirstNameKey = stringPreferencesKey("first_name")
        private val legacyLastNameKey = stringPreferencesKey("last_name")
        private val legacyOrganizationKey = stringPreferencesKey("organization")
        private val emailKey = stringPreferencesKey("email")
        private val phoneKey = stringPreferencesKey("phone")
        private val userRoleKey = stringPreferencesKey("user_role")
        private val coordinatorNameKey = stringPreferencesKey("coordinator_name")
        private val coordinatorEmailKey = stringPreferencesKey("coordinator_email")
        private val assignedUtmBlocksKey = stringPreferencesKey("assigned_utm_blocks")
        private val assignedQuadrantsKey = stringPreferencesKey("assigned_utm_quadrants")
        private val assignedStandplaatsenKey = stringPreferencesKey("assigned_road_standplaatsen")
        private val navigationRoutePlanKey = stringPreferencesKey("navigation_route_plan")
        private val homeLocationKey = stringPreferencesKey("home_location")

        fun isComplete(profile: UserProfile): Boolean =
            profile.fullName.isNotBlank() &&
                EMAIL_REGEX.matches(profile.email.trim())
    }
}
