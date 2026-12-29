package be.npmiddenkust.athena.feature.settings

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.HomeLocation
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.UtmUtil
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Gedeelde Nederlandse UI-teksten en pure-Kotlin formatters voor het Instellingenscherm,
 * de profieldialoog en de thuislocatie-optiesdialoog (1-op-1 met `strings.xml`).
 */
object SettingsStrings {
    const val TITLE = "Instellingen"
    const val SUBTITLE = "Vertrekplaats Thuis & toegewezen UTM-hokken"
    const val ACTION_BACK = "Terug"
    const val ACTION_CANCEL = "Annuleren"
    const val ACTION_SAVE = "Opslaan"
    const val LOADING_PROGRESS = "Basisgegevens laden…"

    // Fout- en statusmeldingen
    const val BASE_LOAD_FAILED = "Basisgegevens konden niet worden geladen"
    const val PROFILE_SAVE_FAILED = "Basisgegevens konden niet worden opgeslagen"
    const val PROFILE_SAVING_PROGRESS = "Gegevens & rol opslaan…"
    const val PROFILE_SAVED_TOAST = "Persoonsgegevens en rol opgeslagen"
    const val UTM_UPDATED_TOAST = "Toegewezen UTM-hokken opgeslagen"

    // Persoonsgegevens & rol
    const val PROFILE_CARD_TITLE = "Persoonsgegevens & rol"
    const val PROFILE_DIALOG_SUBTITLE =
        "Naam, e-mailadres en rol zijn verplicht. Adres, telefoonnummer en projectverantwoordelijke zijn optioneel."
    const val PROFILE_CARD_SUMMARY_INCOMPLETE =
        "Vul nog je naam en e-mailadres in (adres en telefoon zijn optioneel)."
    const val EDIT_PROFILE_BUTTON = "Persoonsgegevens & rol bewerken"
    const val OPEN_ADMIN_PROFILE_BUTTON = "Persoonsgegevens & rol beheren in Administratie"

    const val HINT_FULL_NAME_REQUIRED = "Volledige naam *"
    const val HINT_EMAIL_REQUIRED = "E-mailadres *"
    const val HINT_STREET_OPTIONAL = "Straat + nummer (optioneel)"
    const val HINT_POSTAL_CODE_OPTIONAL = "Postnummer (optioneel)"
    const val HINT_MUNICIPALITY_OPTIONAL = "Woonplaats (optioneel)"
    const val HINT_PHONE_OPTIONAL = "Telefoonnummer of GSM (optioneel)"
    const val ROLE_TITLE_REQUIRED = "Rol binnen het project *"
    const val ROLE_OBSERVER = "Gewone waarnemer"
    const val ROLE_COORDINATOR = "Projectverantwoordelijke"
    const val ROLE_BADGE_OBSERVER = "Waarnemer"
    const val ROLE_BADGE_COORDINATOR = "Verantwoordelijke"
    const val HINT_COORDINATOR_NAME_OPTIONAL = "Naam projectverantwoordelijke (optioneel)"
    const val HINT_COORDINATOR_EMAIL_OPTIONAL = "E-mailadres projectverantwoordelijke (optioneel)"
    const val COORDINATOR_OPTIONAL_EXPLANATION =
        "Optioneel bij het starten — pas verplicht wanneer je waarnemingen per e-mail doorstuurt."
    const val COORDINATOR_STATUS_ACTIVE = "U bent ingesteld als projectverantwoordelijke"

    const val ERROR_FULL_NAME = "Vul je volledige naam in"
    const val ERROR_EMAIL_EMPTY = "Vul je e-mailadres in"
    const val ERROR_EMAIL_INVALID = "Vul een geldig e-mailadres in"
    const val ERROR_COORDINATOR_EMAIL_INVALID =
        "Vul een geldig e-mailadres van de projectverantwoordelijke in"

    // UTM-hokken
    const val UTM_TITLE = "Toegewezen UTM-hokken (1 × 1 km)"
    const val UTM_DESCRIPTION =
        "Kies je toegewezen UTM-hokken visueel op de kaart of voer een hokcode in (bv. DS9876). Zonder zone gebruikt Athena 31U."
    const val UTM_PICK_ON_MAP_BUTTON = "UTM-hokken op kaart kiezen"
    const val UTM_MANUAL_LABEL = "Of handmatig toevoegen via code"
    const val UTM_HINT = "UTM-hokcode (bv. DS9876)"
    const val UTM_ADD_BUTTON = "Hok toevoegen"
    const val UTM_NONE_ASSIGNED = "Nog geen UTM-hokken toegewezen."
    const val UTM_INVALID_CODE = "Gebruik een code zoals DS9876 of 31U DS9876 (1 km)"
    const val UTM_DUPLICATE_CODE = "Dit hok is al toegevoegd"
    const val UTM_ADD_FIRST_FOR_CACHE =
        "Selecteer eerst minstens één UTM-hok om de kaart offline op te slaan."

    // Vertrekplaats Thuis
    const val HOME_TITLE = "Vertrekplaats Thuis"
    const val HOME_INTRO =
        "Stel je vertrekplaats in via je huidige GPS-locatie, door ze op de kaart aan te wijzen of via je optioneel woonadres."
    const val HOME_PROMPT =
        "Nog geen vertrekplaats Thuis ingesteld. Gebruik je huidige locatie, kies op de kaart of zoek via je adres."
    const val HOME_SAVE_BUTTON = "Thuis instellen"
    const val HOME_UPDATE_BUTTON = "Thuis bijwerken"
    const val HOME_PICK_ON_MAP_BUTTON = "Thuislocatie op kaart aanwijzen"
    const val HOME_GEOCODING_PROGRESS = "Thuislocatie opzoeken…"
    const val HOME_GPS_PROGRESS = "Huidige locatie bepalen…"
    const val HOME_SAVED_TOAST = "Vertrekplaats Thuis opgeslagen"
    const val HOME_SAVE_FAILED = "Thuislocatie kon niet worden opgeslagen"

    const val HOME_DIALOG_TITLE = "Vertrekplaats Thuis instellen"
    const val HOME_GPS_NO_FIX =
        "Er is geen woonadres ingevuld en er kon geen huidige GPS-locatie worden bepaald. Je kan je thuislocatie wel rechtstreeks op de kaart aanwijzen."
    const val HOME_GPS_PERMISSION_DENIED =
        "Locatietoestemming werd geweigerd. Je kan je thuislocatie wel op de kaart aanwijzen."
    const val HOME_USE_CURRENT_LOCATION = "Huidige locatie bewaren"
    const val HOME_USE_GPS_OPTION = "Huidige GPS-locatie gebruiken"
    const val HOME_USE_ADDRESS_OPTION = "Opzoeken via ingevuld adres"
    const val HOME_PICK_MAP_OPTION = "Op kaart aanwijzen"

    // Offline kaartcache
    const val CACHE_TITLE = "Offline kaartcache"
    const val CACHE_DESCRIPTION =
        "Sla kaarttegels (topografisch, donker/roodlicht en satelliet) voor je toegewezen UTM-hokken vooraf op voor veldwerk zonder mobiel bereik."
    const val CACHE_DOWNLOAD_BUTTON = "Kaart offline opslaan"
    const val CACHE_CANCEL_BUTTON = "Download annuleren"
    const val CACHE_CLEAR_BUTTON = "Offline kaartcache wissen"
    const val CACHE_CLEAR_CONFIRM_TITLE = "Offline kaartcache wissen?"
    const val CACHE_CLEAR_CONFIRM_MESSAGE =
        "Alle lokaal opgeslagen kaarttegels en gecachete routelijnen worden verwijderd. Je waarnemingen en instellingen blijven bewaard."
    const val CACHE_CLEAR_CONFIRM_ACTION = "Cache wissen"
    const val CACHE_CLEARED_TOAST = "Offline kaartcache gewist"
    const val CACHE_PREPARING = "Kaarttegels berekenen…"
    const val CACHE_CANCELLED_TOAST = "Offline kaart opslaan geannuleerd."
    const val CACHE_FAILED_TOAST =
        "Offline kaart opslaan mislukt. Controleer je internetverbinding."

    // Opslagmap
    const val STORAGE_TITLE = "Opslagmap (Documents/Athena)"
    const val STORAGE_BADGE_READY = "KLAAR"
    const val STORAGE_BADGE_REQUIRED = "MAP KIEZEN"
    const val STORAGE_READY_DESC =
        "De werkmap Documents/Athena is actief voor automatische JSON-synchronisatie, geluiden, imports en exports."
    const val STORAGE_REQUIRED_DESC =
        "Kies de map Documents (of Athena) zodat Athena back-ups, geluiden en exports lokaal kan opslaan."
    const val STORAGE_PICK_BUTTON = "Opslagmap kiezen / vernieuwen"

    fun utmAssignedCount(count: Int): String = "$count toegewezen UTM-hok(ken)"

    fun formatUtmChipLabel(code: String): String {
        val block = UtmUtil.parseAssignedBlock(code)
        return block?.let { "${code.take(3)} ${it.displayCode}" } ?: code
    }

    fun formatCoordinate5(value: Double): String {
        if (!value.isFinite()) return "0.00000"
        val sign = if (value < 0.0) "-" else ""
        val scaled = (abs(value) * 100_000.0).roundToLong()
        val intPart = scaled / 100_000L
        val fracPart = (scaled % 100_000L).toString().padStart(5, '0')
        return "$sign$intPart.$fracPart"
    }

    fun homeLocationSavedStatus(home: HomeLocation): String =
        "Thuis opgeslagen: ${home.addressLabel} (${formatCoordinate5(home.latitude)}, ${formatCoordinate5(home.longitude)})"

    fun buildCoordinateHomeLabel(lat: Double, lon: Double, fromMap: Boolean): String {
        val hok = UtmUtil.cellFor(lat, lon)?.hok?.takeIf { it.isNotBlank() }
        return if (fromMap) {
            if (hok != null) "Gekozen op kaart ($hok)" else "Gekozen op kaart"
        } else {
            if (hok != null) "Huidige locatie ($hok)" else "Huidige locatie"
        }
    }

    fun homeGpsProposalMessage(label: String, lat: Double, lon: Double): String =
        "Er is geen woonadres ingevuld. Wil je je huidige locatie gebruiken als vertrekplaats Thuis?\n\n" +
            "$label (${formatCoordinate5(lat)}, ${formatCoordinate5(lon)})"

    fun homeChooseMethodMessage(addressLabel: String): String =
        "Kies hoe je je vertrekplaats Thuis wilt bijwerken. Ingevuld adres: $addressLabel"

    fun buildProfileCardSummary(profile: UserProfile): String {
        if (!UserProfileRepository.isComplete(profile)) {
            return PROFILE_CARD_SUMMARY_INCOMPLETE
        }
        val roleLabel = if (profile.role == UserRole.PROJECT_COORDINATOR) {
            ROLE_COORDINATOR
        } else {
            ROLE_OBSERVER
        }
        return buildString {
            append("${profile.fullName.trim()} (${profile.email.trim()})")
            append("\nRol: $roleLabel")
            val address = listOf(
                profile.streetAndNumber.trim(),
                profile.postalCode.trim(),
                profile.municipality.trim(),
            ).filter(String::isNotBlank).joinToString(", ")
            if (address.isNotEmpty()) append("\nAdres: $address")
            if (profile.phone.isNotBlank()) append("\nTel.: ${profile.phone.trim()}")
            if (profile.role == UserRole.OBSERVER && profile.coordinatorName.isNotBlank()) {
                append("\nVerantwoordelijke: ${profile.coordinatorName.trim()}")
            }
        }
    }

    fun formatCacheSize(bytes: Long): String {
        if (bytes <= 0L) return "Huidige cachegrootte: leeg (0 MB)"
        val tenthsMb = ((bytes.toDouble() / (1024.0 * 1024.0)) * 10.0).roundToLong()
        if (tenthsMb < 1L) {
            val kb = (bytes / 1024L).coerceAtLeast(1L)
            return "Huidige cachegrootte: $kb KB"
        }
        val whole = tenthsMb / 10L
        val dec = tenthsMb % 10L
        return "Huidige cachegrootte: $whole,$dec MB"
    }

    fun cacheProgress(done: Int, total: Int): String =
        if (total <= 0) CACHE_PREPARING else "Kaarttegels opslaan: $done / $total"

    fun cacheCompleted(downloaded: Int, alreadyCached: Int, failed: Int): String =
        if (failed == 0) {
            "Offline kaart opgeslagen ($downloaded nieuw, $alreadyCached reeds in cache)."
        } else {
            "Offline kaart deels opgeslagen ($downloaded nieuw, $alreadyCached in cache, $failed mislukt)."
        }
}

@Immutable
data class ProfileFormState(
    val fullName: String = "",
    val email: String = "",
    val streetAndNumber: String = "",
    val postalCode: String = "",
    val municipality: String = "",
    val phone: String = "",
    val role: UserRole = UserRole.OBSERVER,
    val coordinatorName: String = "",
    val coordinatorEmail: String = "",
    val fullNameError: String? = null,
    val emailError: String? = null,
    val coordinatorEmailError: String? = null,
) {
    companion object {
        fun fromProfile(profile: UserProfile): ProfileFormState = ProfileFormState(
            fullName = profile.fullName,
            email = profile.email,
            streetAndNumber = profile.streetAndNumber,
            postalCode = profile.postalCode,
            municipality = profile.municipality,
            phone = profile.phone,
            role = profile.role,
            coordinatorName = profile.coordinatorName,
            coordinatorEmail = profile.coordinatorEmail,
        )
    }
}

@Immutable
sealed interface HomeLocationDialogState {
    data class ChooseMethod(val addressLabel: String) : HomeLocationDialogState
    data class GpsProposal(
        val latitude: Double,
        val longitude: Double,
        val label: String,
    ) : HomeLocationDialogState
    data class NoGps(val permissionDenied: Boolean) : HomeLocationDialogState
}

@Immutable
data class OfflineCacheUiState(
    val cacheSizeBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val downloadedTiles: Int = 0,
    val totalTiles: Int = 0,
    val showClearConfirmDialog: Boolean = false,
)

enum class SettingsStorageStatus {
    UNKNOWN,
    READY,
    NEEDS_PERMISSION,
}

sealed interface SettingsUiEvent {
    data class OpenUtmBlockPicker(
        val selectedBlocks: List<String>,
        val homeLatitude: Double?,
        val homeLongitude: Double?,
    ) : SettingsUiEvent

    data class OpenHomeLocationPicker(
        val initialLatitude: Double?,
        val initialLongitude: Double?,
    ) : SettingsUiEvent

    data object RequestCurrentGpsForHome : SettingsUiEvent
    data object OpenAdminProfile : SettingsUiEvent
    data object OpenStoragePicker : SettingsUiEvent
    data class RequestOfflineCacheDownload(val assignedBlocks: Set<String>) : SettingsUiEvent
    data object CancelOfflineCacheDownload : SettingsUiEvent
    data object RequestClearOfflineCache : SettingsUiEvent
    data class ShowMessage(val message: String, val isLong: Boolean = true) : SettingsUiEvent
}

@Immutable
data class SettingsUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val progressMessage: String? = null,
    val profile: UserProfile = UserProfile(),
    val manualUtmInput: String = "",
    val manualUtmError: String? = null,
    val profileDialogState: ProfileFormState? = null,
    val homeLocationDialog: HomeLocationDialogState? = null,
    val offlineCache: OfflineCacheUiState = OfflineCacheUiState(),
    val storageStatus: SettingsStorageStatus = SettingsStorageStatus.UNKNOWN,
    val isOfflineCacheSupported: Boolean = true,
    val isManualStoragePickerSupported: Boolean = true,
) {
    val sortedAssignedBlocks: List<String>
        get() = profile.assignedUtmBlocks.sorted()

    val isProfileComplete: Boolean
        get() = UserProfileRepository.isComplete(profile)
}
