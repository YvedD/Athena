package be.npmiddenkust.athena

import android.content.Context
import android.util.Patterns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class AssignedQuadrant(
    val blockCode: String,
    val quadrant: Int,
    val latitude: Double,
    val longitude: Double
)

internal data class AssignedStandplaats(
    val blockCode: String,
    val quadrant: Int,
    val latitude: Double,
    val longitude: Double,
    val source: String = "USER_SELECTED",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

internal data class HomeLocation(
    val latitude: Double,
    val longitude: Double,
    val addressLabel: String
)

internal enum class UserRole {
    OBSERVER,
    PROJECT_COORDINATOR
}

internal data class UserProfile(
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

private val Context.userProfileDataStore by preferencesDataStore(name = "user_profile")

internal object UserProfileStore {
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

    suspend fun read(context: Context): UserProfile = withContext(Dispatchers.IO) {
        val preferences = context.userProfileDataStore.data.first()
        val oldFullName = listOf(
            preferences[legacyFirstNameKey].orEmpty(),
            preferences[legacyLastNameKey].orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" ")
        UserProfile(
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

    suspend fun save(context: Context, profile: UserProfile) {
        withContext(Dispatchers.IO) {
            context.userProfileDataStore.edit { preferences ->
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
        withContext(Dispatchers.IO) {
            context.userProfileDataStore.edit { preferences ->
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

    suspend fun saveAssignedUtmBlocks(context: Context, blocks: Set<String>) {
        withContext(Dispatchers.IO) {
            context.userProfileDataStore.edit { preferences ->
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
        context: Context,
        role: UserRole,
        coordinatorName: String,
        coordinatorEmail: String
    ) {
        withContext(Dispatchers.IO) {
            context.userProfileDataStore.edit { preferences ->
                preferences[userRoleKey] = role.name
                preferences[coordinatorNameKey] = coordinatorName.trim()
                preferences[coordinatorEmailKey] = coordinatorEmail.trim()
            }
        }
    }

    suspend fun saveAssignedQuadrants(context: Context, quadrants: List<AssignedQuadrant>) {
        withContext(Dispatchers.IO) {
            require(quadrants.all {
                it.blockCode.isNotBlank() &&
                    it.quadrant in 1..4 &&
                    it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                    it.longitude.isFinite() && it.longitude in -180.0..180.0
            }) { "Ongeldige UTM-kwadrantlocatie." }
            context.userProfileDataStore.edit { preferences ->
                preferences[assignedQuadrantsKey] = encodeAssignedQuadrants(quadrants)
            }
        }
    }

    suspend fun replaceAssignedStandplaatsFromUser(
        context: Context,
        standplaats: AssignedStandplaats
    ): Boolean = withContext(Dispatchers.IO) {
        require(standplaats.blockCode.isNotBlank() &&
            standplaats.quadrant in 1..4 &&
            standplaats.latitude.isFinite() && standplaats.latitude in -90.0..90.0 &&
            standplaats.longitude.isFinite() && standplaats.longitude in -180.0..180.0 &&
            standplaats.source == "USER_SELECTED"
        ) { "Ongeldige handmatig gekozen standplaats." }
        var wasAssigned = false
        context.userProfileDataStore.edit { preferences ->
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

    suspend fun saveHomeLocation(context: Context, location: HomeLocation) {
        withContext(Dispatchers.IO) {
            require(
                location.latitude.isFinite() && location.latitude in -90.0..90.0 &&
                    location.longitude.isFinite() && location.longitude in -180.0..180.0 &&
                    location.addressLabel.isNotBlank()
            ) { "Ongeldige thuislocatie." }
            context.userProfileDataStore.edit { preferences ->
                preferences[homeLocationKey] = JSONObject()
                    .put("latitude", location.latitude)
                    .put("longitude", location.longitude)
                    .put("addressLabel", location.addressLabel)
                    .toString()
            }
        }
    }

    suspend fun flush(context: Context) {
        withContext(Dispatchers.IO) {
            context.userProfileDataStore.updateData { it }
        }
    }

    fun isComplete(profile: UserProfile): Boolean =
        profile.fullName.isNotBlank() &&
            Patterns.EMAIL_ADDRESS.matcher(profile.email.trim()).matches()

    private fun encodeAssignedQuadrants(quadrants: List<AssignedQuadrant>): String =
        JSONArray().apply {
            quadrants.forEach { quadrant ->
                put(
                    JSONObject()
                        .put("blockCode", quadrant.blockCode)
                        .put("quadrant", quadrant.quadrant)
                        .put("latitude", quadrant.latitude)
                        .put("longitude", quadrant.longitude)
                )
            }
        }.toString()

    private fun decodeAssignedQuadrants(value: String): List<AssignedQuadrant> {
        if (value.isBlank()) return emptyList()
        val json = JSONArray(value)
        return (0 until json.length()).map { index ->
            val item = json.getJSONObject(index)
            AssignedQuadrant(
                blockCode = item.getString("blockCode"),
                quadrant = item.getInt("quadrant"),
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude")
            )
        }
    }

    private fun encodeAssignedStandplaatsen(standplaatsen: List<AssignedStandplaats>): String =
        JSONArray().apply {
            standplaatsen.forEach { standplaats ->
                put(
                    JSONObject()
                        .put("blockCode", standplaats.blockCode)
                        .put("quadrant", standplaats.quadrant)
                        .put("latitude", standplaats.latitude)
                        .put("longitude", standplaats.longitude)
                        .put("source", standplaats.source)
                        .put("updatedAtMillis", standplaats.updatedAtMillis)
                )
            }
        }.toString()

    private fun decodeAssignedStandplaatsen(value: String): List<AssignedStandplaats> {
        if (value.isBlank()) return emptyList()
        val json = JSONArray(value)
        return (0 until json.length()).mapNotNull { index ->
            val item = json.getJSONObject(index)
            val source = item.optString("source", "ROUTE")
            if (source == "ROUTE") {
                null
            } else {
                AssignedStandplaats(
                    blockCode = item.getString("blockCode"),
                    quadrant = item.getInt("quadrant"),
                    latitude = item.getDouble("latitude"),
                    longitude = item.getDouble("longitude"),
                    source = source,
                    updatedAtMillis = item.optLong("updatedAtMillis", 0L)
                )
            }
        }
    }

    private fun decodeHomeLocation(value: String): HomeLocation? {
        if (value.isBlank()) return null
        val json = JSONObject(value)
        return HomeLocation(
            latitude = json.getDouble("latitude"),
            longitude = json.getDouble("longitude"),
            addressLabel = json.getString("addressLabel")
        )
    }

    private fun decodeUserRole(value: String?): UserRole =
        value?.trim()?.let { raw ->
            UserRole.entries.firstOrNull { it.name == raw }
        } ?: UserRole.OBSERVER
}
