package be.npmiddenkust.athena

import android.content.Context
import android.util.Patterns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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
    val source: String = "ROUTE",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

internal data class NavigationRouteTarget(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val isHome: Boolean = false
)

internal data class NavigationRoutePlan(
    val mode: String,
    val targets: List<NavigationRouteTarget>,
    val nextTargetIndex: Int,
    val canResume: Boolean = false
)

internal data class HomeLocation(
    val latitude: Double,
    val longitude: Double,
    val addressLabel: String
)

internal data class UserProfile(
    val fullName: String = "",
    val streetAndNumber: String = "",
    val postalCode: String = "",
    val municipality: String = "",
    val email: String = "",
    val phone: String = "",
    val assignedUtmBlocks: Set<String> = emptySet(),
    val assignedQuadrants: List<AssignedQuadrant> = emptyList(),
    val assignedStandplaatsen: List<AssignedStandplaats> = emptyList(),
    val navigationRoutePlan: NavigationRoutePlan? = null,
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
    private val assignedUtmBlocksKey = stringPreferencesKey("assigned_utm_blocks")
    private val assignedQuadrantsKey = stringPreferencesKey("assigned_utm_quadrants")
    private val assignedStandplaatsenKey = stringPreferencesKey("assigned_road_standplaatsen")
    private val navigationRoutePlanKey = stringPreferencesKey("navigation_route_plan")
    private val homeLocationKey = stringPreferencesKey("home_location")

    suspend fun read(context: Context): UserProfile {
        val preferences = context.userProfileDataStore.data.first()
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
            navigationRoutePlan = decodeNavigationRoutePlan(
                preferences[navigationRoutePlanKey].orEmpty()
            ),
            homeLocation = decodeHomeLocation(preferences[homeLocationKey].orEmpty())
        )
    }

    suspend fun save(context: Context, profile: UserProfile) {
        context.userProfileDataStore.edit { preferences ->
            val previousBlocks = preferences[assignedUtmBlocksKey].orEmpty()
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            val blocksChanged = previousBlocks != profile.assignedUtmBlocks
            preferences[fullNameKey] = profile.fullName
            preferences[streetAndNumberKey] = profile.streetAndNumber
            preferences[postalCodeKey] = profile.postalCode
            preferences[municipalityKey] = profile.municipality
            preferences[emailKey] = profile.email
            preferences[phoneKey] = profile.phone
            preferences[assignedUtmBlocksKey] = profile.assignedUtmBlocks.sorted().joinToString("\n")
            if (blocksChanged) {
                preferences[assignedQuadrantsKey] = ""
                preferences[assignedStandplaatsenKey] = ""
                preferences[navigationRoutePlanKey] = ""
            }
            preferences.remove(legacyFirstNameKey)
            preferences.remove(legacyLastNameKey)
            preferences.remove(legacyOrganizationKey)
        }
    }

    suspend fun saveAssignedQuadrants(context: Context, quadrants: List<AssignedQuadrant>) {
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

    suspend fun saveAssignedStandplaatsen(
        context: Context,
        standplaatsen: List<AssignedStandplaats>
    ) {
        require(standplaatsen.all {
            it.blockCode.isNotBlank() &&
                it.quadrant in 1..4 &&
                it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                it.longitude.isFinite() && it.longitude in -180.0..180.0 &&
                it.source in setOf("ROUTE", "USER_SELECTED")
        }) { "Ongeldige standplaatslocatie." }
        context.userProfileDataStore.edit { preferences ->
            val existing = decodeAssignedStandplaatsen(
                preferences[assignedStandplaatsenKey].orEmpty()
            )
            val byQuadrant = (existing + standplaatsen)
                .associateBy { it.blockCode to it.quadrant }
            preferences[assignedStandplaatsenKey] = encodeAssignedStandplaatsen(
                byQuadrant.values.sortedWith(
                    compareBy<AssignedStandplaats> { it.blockCode }.thenBy { it.quadrant }
                )
            )
        }
    }

    suspend fun replaceAssignedStandplaatsFromUser(
        context: Context,
        standplaats: AssignedStandplaats
    ): Boolean {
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

            val navigationPlan = decodeNavigationRoutePlan(
                preferences[navigationRoutePlanKey].orEmpty()
            )
            if (navigationPlan != null) {
                val targetLabel =
                    "UTM ${standplaats.blockCode} · kwadrant ${standplaats.quadrant}"
                preferences[navigationRoutePlanKey] = encodeNavigationRoutePlan(
                    navigationPlan.copy(
                        targets = navigationPlan.targets.map { target ->
                            if (target.label == targetLabel) {
                                target.copy(
                                    latitude = standplaats.latitude,
                                    longitude = standplaats.longitude
                                )
                            } else {
                                target
                            }
                        }
                    )
                )
            }
            wasAssigned = true
        }
        return wasAssigned
    }

    suspend fun saveNavigationRoutePlan(context: Context, plan: NavigationRoutePlan) {
        require(RouteMode.values().any { it.name == plan.mode }) {
            "Ongeldige vervoerswijze voor navigatie."
        }
        require(plan.targets.size >= 2 && plan.nextTargetIndex in 0..plan.targets.size) {
            "Ongeldige navigatieroute."
        }
        require(plan.targets.all {
            it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                it.longitude.isFinite() && it.longitude in -180.0..180.0 &&
                it.label.isNotBlank()
        }) { "Ongeldig navigatiepunt." }
        context.userProfileDataStore.edit { preferences ->
            preferences[navigationRoutePlanKey] = encodeNavigationRoutePlan(plan)
        }
    }

    suspend fun readNavigationRoutePlan(context: Context): NavigationRoutePlan? =
        decodeNavigationRoutePlan(
            context.userProfileDataStore.data.first()[navigationRoutePlanKey].orEmpty()
        )

    suspend fun updateNavigationProgress(context: Context, nextTargetIndex: Int) {
        context.userProfileDataStore.edit { preferences ->
            val plan = decodeNavigationRoutePlan(
                preferences[navigationRoutePlanKey].orEmpty()
            ) ?: return@edit
            require(nextTargetIndex in 0..plan.targets.size) {
                "Ongeldige voortgang van de navigatieroute."
            }
            preferences[navigationRoutePlanKey] = encodeNavigationRoutePlan(
                plan.copy(
                    nextTargetIndex = nextTargetIndex,
                    canResume = nextTargetIndex < plan.targets.size
                )
            )
        }
    }

    suspend fun advanceNavigationAfterProtocol(
        context: Context,
        latitude: Double,
        longitude: Double
    ): NavigationRoutePlan? {
        require(latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0
        ) { "Ongeldige locatie voor navigatie." }
        var updatedPlan: NavigationRoutePlan? = null
        context.userProfileDataStore.edit { preferences ->
            val plan = decodeNavigationRoutePlan(
                preferences[navigationRoutePlanKey].orEmpty()
            ) ?: return@edit
            val stationIndexes = plan.targets.indices.filterNot { plan.targets[it].isHome }
            val nearestStation = stationIndexes.minByOrNull { index ->
                distanceMeters(
                    latitude,
                    longitude,
                    plan.targets[index].latitude,
                    plan.targets[index].longitude
                )
            }
            val stationIndex = nearestStation?.takeIf { index ->
                distanceMeters(
                    latitude,
                    longitude,
                    plan.targets[index].latitude,
                    plan.targets[index].longitude
                ) <= 100.0
            }
            val nextTargetIndex = stationIndex
                ?.let { maxOf(plan.nextTargetIndex, it + 1) }
                ?: plan.nextTargetIndex
            val advancedPlan = plan.copy(
                nextTargetIndex = nextTargetIndex,
                canResume = nextTargetIndex < plan.targets.size
            )
            updatedPlan = advancedPlan
            preferences[navigationRoutePlanKey] = encodeNavigationRoutePlan(advancedPlan)
        }
        return updatedPlan?.takeIf { it.nextTargetIndex < it.targets.size }
    }

    suspend fun saveHomeLocation(context: Context, location: HomeLocation) {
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

    suspend fun flush(context: Context) {
        context.userProfileDataStore.updateData { it }
    }

    fun isComplete(profile: UserProfile): Boolean =
        profile.fullName.isNotBlank() &&
            profile.streetAndNumber.isNotBlank() &&
            profile.postalCode.isNotBlank() &&
            profile.municipality.isNotBlank() &&
            profile.phone.isNotBlank() &&
            Patterns.EMAIL_ADDRESS.matcher(profile.email).matches()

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
        return (0 until json.length()).map { index ->
            val item = json.getJSONObject(index)
            AssignedStandplaats(
                blockCode = item.getString("blockCode"),
                quadrant = item.getInt("quadrant"),
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude"),
                source = item.optString("source", "ROUTE"),
                updatedAtMillis = item.optLong("updatedAtMillis", 0L)
            )
        }
    }

    private fun encodeNavigationRoutePlan(plan: NavigationRoutePlan): String =
        JSONObject()
            .put("mode", plan.mode)
            .put("nextTargetIndex", plan.nextTargetIndex)
            .put("canResume", plan.canResume)
            .put("targets", JSONArray().apply {
                plan.targets.forEach { target ->
                    put(
                        JSONObject()
                            .put("latitude", target.latitude)
                            .put("longitude", target.longitude)
                            .put("label", target.label)
                            .put("isHome", target.isHome)
                    )
                }
            })
            .toString()

    private fun decodeNavigationRoutePlan(value: String): NavigationRoutePlan? {
        if (value.isBlank()) return null
        val json = JSONObject(value)
        val targetsJson = json.getJSONArray("targets")
        val targets = (0 until targetsJson.length()).map { index ->
            val item = targetsJson.getJSONObject(index)
            NavigationRouteTarget(
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude"),
                label = item.getString("label"),
                isHome = item.optBoolean("isHome", false)
            )
        }
        val plan = NavigationRoutePlan(
            mode = json.getString("mode"),
            targets = targets,
            nextTargetIndex = json.getInt("nextTargetIndex"),
            canResume = json.optBoolean("canResume", false)
        )
        require(RouteMode.values().any { it.name == plan.mode } &&
            plan.targets.size >= 2 &&
            plan.nextTargetIndex in 0..plan.targets.size &&
            plan.targets.all {
                it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                    it.longitude.isFinite() && it.longitude in -180.0..180.0 &&
                    it.label.isNotBlank()
            }
        ) { "Ongeldig opgeslagen navigatieplan." }
        return plan
    }

    private fun distanceMeters(
        latitude1: Double,
        longitude1: Double,
        latitude2: Double,
        longitude2: Double
    ): Double {
        val earthRadiusMeters = 6_371_000.0
        val latitudeDelta = Math.toRadians(latitude2 - latitude1)
        val longitudeDelta = Math.toRadians(longitude2 - longitude1)
        val a = sin(latitudeDelta / 2.0) * sin(latitudeDelta / 2.0) +
            cos(Math.toRadians(latitude1)) * cos(Math.toRadians(latitude2)) *
            sin(longitudeDelta / 2.0) * sin(longitudeDelta / 2.0)
        return earthRadiusMeters * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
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
}
