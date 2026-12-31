package be.npmiddenkust.athena.feature.start

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.WhatsNewCatalog
import be.npmiddenkust.athena.WhatsNewRelease

/**
 * Gedeelde Nederlandse UI-teksten voor Splash, Start, WelcomeGuide en WhatsNew
 * (1-op-1 overgenomen uit `start_screen_strings.xml` en `strings.xml`).
 */
object StartStrings {
    const val APP_NAME = "Athena"
    const val SPLASH_OWL_DESC = "Steenuil"
    const val BADGE_EXCLAMATION = "!"

    const val START_TITLE = "Welkom bij Athena"
    const val START_SUBTITLE = "Je veldwerk, updates en instellingen op één plek."
    const val CHECK_FOR_UPDATES = "Controleer op updates"

    const val START_SCOUT_STATIONS_BUTTON = "Afspeelpunten verkennen"
    const val START_NAVIGATION_BUTTON = "Start navigatie"
    const val START_PROTOCOL_BUTTON = "Start protocol"
    const val START_OPEN_OVERVIEW_AND_OBSERVATIONS = "Overzichtskaart & waarnemingen"
    const val START_OPEN_COORDINATOR_TOTAL_MAP = "Totaalkaart openen"
    const val START_OPEN_ADMINISTRATION = "Administratie & Export"
    const val START_OPEN_ADMINISTRATION_COORDINATOR = "Administratie & Totaalkaart"
    const val EXIT_APP = "App afsluiten"
    const val EXIT_SAVING_PROGRESS = "App correct afsluiten…"

    const val WELCOME_INFO_BUTTON_DESC = "Welkomstgids en uitleg tonen"
    const val WHATS_NEW_BUTTON_DESC = "Wat is nieuw in Athena tonen"
    const val PROTOCOL_PDF_BUTTON_DESC =
        "Open het volledige standaardprotocol van Verwaerde et al. (1999) in een PDF-viewer"
    const val PROFILE_SETTINGS_DESC = "Basisgegevens instellen"

    const val PROFILE_LOADING_PROGRESS = "Basisgegevens laden…"
    const val PROFILE_LOAD_FAILED = "Opgeslagen gegevens konden niet worden geladen"
    const val PROFILE_BASE_LOAD_FAILED = "Basisgegevens konden niet worden geladen"
    const val PROFILE_FILL_PERSONAL_FIRST =
        "Vul eerst je naam en e-mailadres in via Administratie."
    const val PROFILE_ROUTE_NEED_HOME =
        "Stel eerst je vertrekplaats Thuis in via Instellingen om een route te berekenen."
    const val PROFILE_ADD_UTM_FIRST =
        "Voeg eerst minstens één UTM-hok toe via Instellingen."

    const val PROFILE_SUMMARY_MISSING_PERSONAL =
        "Vul eerst je naam en e-mailadres in via Administratie."
    const val PROFILE_SUMMARY_MISSING_UTM =
        "Voeg minstens één UTM-hok toe via Instellingen."
    const val PROFILE_SUMMARY_COMPLETE =
        "Je gegevens en UTM-hokken zijn ingesteld."
    const val PROFILE_SUMMARY_ROLE_COORDINATOR =
        "Rol: Projectverantwoordelijke"
    const val PROFILE_SUMMARY_ROLE_OBSERVER_NO_COORDINATOR =
        "Waarnemer • Projectverantwoordelijke nog niet ingesteld"

    fun profileSummaryRoleObserverWithCoordinator(coordinatorName: String): String =
        "Waarnemer • Verantwoordelijke: $coordinatorName"

    fun buildProfileSummary(profile: UserProfile): String {
        val statusLine = when {
            !UserProfileRepository.isComplete(profile) -> PROFILE_SUMMARY_MISSING_PERSONAL
            profile.assignedUtmBlocks.isEmpty() -> PROFILE_SUMMARY_MISSING_UTM
            else -> PROFILE_SUMMARY_COMPLETE
        }
        val roleLine = when (profile.role) {
            UserRole.PROJECT_COORDINATOR -> PROFILE_SUMMARY_ROLE_COORDINATOR
            UserRole.OBSERVER -> {
                val coordinatorName = profile.coordinatorName.trim()
                if (coordinatorName.isNotEmpty()) {
                    profileSummaryRoleObserverWithCoordinator(coordinatorName)
                } else {
                    PROFILE_SUMMARY_ROLE_OBSERVER_NO_COORDINATOR
                }
            }
        }
        return "$statusLine\n$roleLine"
    }

    // Updates
    const val UPDATE_CHECKING_PROGRESS = "Op updates controleren…"
    const val UPDATE_DOWNLOADING_PROGRESS = "Update downloaden…"
    const val UPDATE_AVAILABLE_TITLE = "Nieuwe Athena-versie"
    const val UPDATE_DOWNLOAD_INSTALL = "Download en installeer"
    const val ACTION_LATER = "Later"

    fun updateAvailableMessage(versionName: String, buildNumber: Long): String =
        "$versionName (build $buildNumber) is beschikbaar."

    // Welkom-dialoog
    const val WELCOME_DIALOG_TITLE = "Welkom bij Athena"
    const val WELCOME_DIALOG_SUBTITLE = "Snelstartgids voor je veldwerk"
    const val WELCOME_DIALOG_INTRO =
        "Fijn dat je Athena gebruikt! Deze app ondersteunt je van voorbereiding tot veldbezoek, gebaseerd op het gestandaardiseerde Steenuil-inventarisatieprotocol van Verwaerde et al. (1999). Je kan dit overzicht later altijd opnieuw openen via het uitroepteken-icoontje linksboven op het startscherm."
    const val WELCOME_PROTOCOL_SECTION_HEADER = "Wetenschappelijk protocol"
    const val WELCOME_PROTOCOL_SOURCE_TITLE = "Verwaerde et al. (1999) — Steenuilprotocol"
    const val WELCOME_PROTOCOL_BADGE_PDF = "PDF"
    const val WELCOME_PROTOCOL_SOURCE_BODY =
        "Athena volgt het gestandaardiseerde inventarisatieprotocol uit Oriolus 65(3), pp. 109–116 (Verwaerde, Van Nieuwenhuyse, Nollet & Bracquené, 1999): 1 × 1 km UTM-hokken met 4 kwadranten van 500 × 500 m, het officiële protocolgeluid (inclusief pauzes), 5 minuten naluisteren en registratie van zowel waarnemingen als nulwaarnemingen."
    const val WELCOME_PROTOCOL_OPEN_PDF_BUTTON = "Lees origineel protocol (PDF)"
    const val WELCOME_DIALOG_FEATURES_HEADER = "Wat deze app in huis heeft"

    const val WELCOME_FEATURE_MAPS_TITLE = "Verschillende kaartweergaves"
    const val WELCOME_FEATURE_MAPS_BODY =
        "Op de veldwerkkaart schakel je vlot tussen een donkere nachtweergave (ideaal voor avond- en nachtwerk), een topografische dagkaart en satellietbeelden om landschapselementen en gebouwen duidelijk te herkennen. Op de overzichtkaart zie resultaten, toegewezen UTM hokken, en standplaatspunt."

    const val WELCOME_FEATURE_VOICE_TITLE = "Spraakinvoer in het veld"
    const val WELCOME_FEATURE_VOICE_BODY =
        "Richt de bovenkant van je toestel naar de roepende vogel en spreek je waarneming direct in. Athena bepaalt automatisch de richting via het kompas en zet de waarneming meteen op de kaart."
    const val WELCOME_FEATURE_VOICE_TIP =
        "Tip: richt je toestel naar de roep en spreek vlot in — bijvoorbeeld: \"Steenuil 80 meter\" of \"Steenuil op 100 meter\". Het kompas wordt meteen bij het begin van je zin vastgezet."

    const val WELCOME_FEATURE_PROFILE_TITLE = "Persoonsgegevens instellen"
    const val WELCOME_FEATURE_PROFILE_BODY =
        "Via het tandwiel-icoon rechtsboven vul je éénmalig je naam, adres, telefoonnummer en e-mailadres in. Je kan daar ook je woonadres opslaan als vertrekpunt \"Thuis\"."

    const val WELCOME_FEATURE_UTM_TITLE = "UTM-hokken instellen"
    const val WELCOME_FEATURE_UTM_BODY =
        "In Instellingen voeg je jouw toegewezen 1 × 1 km UTM-hokken toe (bv. DS9876 of 31U DS9876). Per veldtocht vink je eenvoudig aan welke hokken je wil meenemen."

    const val WELCOME_FEATURE_NAVIGATION_TITLE = "Navigatiemodel & beste route"
    const val WELCOME_FEATURE_NAVIGATION_BODY =
        "Met het navigatie-icoon bovenaan (of vanuit Instellingen) berekent Athena automatisch de meest efficiënte route vanaf \"Thuis\" langs jouw geselecteerde UTM-hokken, compleet met routekaart."

    const val WELCOME_FEATURE_UPDATES_TITLE = "Automatisch updatesysteem"
    const val WELCOME_FEATURE_UPDATES_BODY =
        "Athena controleert zelf op nieuwere versies van de app. Zodra er een update klaarstaat verschijnt er een melding bij de updateknop en kan je de nieuwe versie rechtstreeks downloaden en installeren."

    const val WELCOME_FEATURE_OBSERVATIONS_TITLE = "Waarnemingenbeheer & export"
    const val WELCOME_BETA_BADGE = "NIEUW"
    const val WELCOME_FEATURE_OBSERVATIONS_BODY =
        "Via het tabblad Waarnemingen bekijk, bewerk en filter je jouw geregistreerde veldwaarnemingen overzichtelijk op één plaats, en exporteer je ze eenvoudig als CSV of GeoJSON."

    const val WELCOME_DONT_SHOW_AGAIN = "Niet meer opnieuw tonen bij het opstarten"
    const val WELCOME_CLOSE_BUTTON = "Begrepen"

    // Wat is nieuw-dialoog
    const val WHATS_NEW_DIALOG_TITLE = "Wat is nieuw in Athena"
    const val WHATS_NEW_DIALOG_SUBTITLE = "Overzicht van nieuwe en eerdere functies"
    const val WHATS_NEW_VERSION_SELECTOR_LABEL = "Kies versie"
    const val WHATS_NEW_SECTION_HIGHLIGHTS = "Nieuw & verbeterd in deze update"
    const val WHATS_NEW_SECTION_EARLIER = "Ook nog steeds beschikbaar"
    const val WHATS_NEW_DONT_SHOW_AGAIN =
        "Niet meer tonen bij opstarten (tot de volgende grote update)"
    const val WHATS_NEW_BADGE_LATEST = "NIEUWSTE"
    const val WHATS_NEW_BADGE_NEW = "NIEUW"
    const val WHATS_NEW_BADGE_IMPROVED = "VERBETERD"
    const val WHATS_NEW_BADGE_BASE = "BASIS"

    fun whatsNewDropdownLatestSuffix(dateLabel: String): String =
        "$dateLabel • Nieuwste versie"
}

/**
 * Beschikbare update-informatie voor het startscherm (Android APK self-updater; uitgeschakeld op iOS).
 */
@Immutable
data class StartUpdatePromptInfo(
    val versionName: String,
    val buildNumber: Long,
)

/**
 * Opslagstatus van de `Documents/Athena`-werkmap.
 */
enum class StartStorageStatus {
    UNKNOWN,
    READY,
    NEEDS_PERMISSION,
}

/**
 * Doelscherm bij navigatie vanaf het startscherm.
 */
enum class StartNavigationDestination {
    SCOUT_STATIONS,
    ASSIGNED_ROUTE,
    START_PROTOCOL,
    OVERVIEW_AND_OBSERVATIONS,
    OBSERVATIONS_LIST,
    COORDINATOR_OVERVIEW_MAP,
    ADMINISTRATION,
    ADMINISTRATION_FOCUS_PROFILE,
    SETTINGS,
    STORAGE_PICKER,
}

/**
 * Eenmalige UI-events vanuit [StartViewModel] naar het host-platform (Android Activity / iOS host).
 */
sealed interface StartUiEvent {
    data class Navigate(val destination: StartNavigationDestination) : StartUiEvent
    data class ShowMessage(val message: String, val isLong: Boolean = true) : StartUiEvent
}

/**
 * Volledige, onveranderlijke UI-toestand van [StartScreen].
 */
@Immutable
data class StartUiState(
    val profile: UserProfile = UserProfile(),
    val profileSummary: String = StartStrings.buildProfileSummary(UserProfile()),
    val storageStatus: StartStorageStatus = StartStorageStatus.UNKNOWN,
    val hasUnreadWhatsNewBadge: Boolean = false,
    val isUpdateFeatureSupported: Boolean = true,
    val isExitAppSupported: Boolean = true,
    val hasUpdateAvailableBadge: Boolean = false,
    val updatePrompt: StartUpdatePromptInfo? = null,
    val showWelcomeDialog: Boolean = false,
    val isWelcomeHiddenOnStartup: Boolean = false,
    val showWhatsNewDialog: Boolean = false,
    val isLatestWhatsNewDismissed: Boolean = false,
    val whatsNewReleases: List<WhatsNewRelease> = WhatsNewCatalog.releases,
    val isClosingApp: Boolean = false,
    val progressMessage: String? = null,
) {
    val userRole: UserRole
        get() = profile.role

    val isCoordinator: Boolean
        get() = profile.role == UserRole.PROJECT_COORDINATOR

    val administrationButtonLabel: String
        get() = if (isCoordinator) {
            StartStrings.START_OPEN_ADMINISTRATION_COORDINATOR
        } else {
            StartStrings.START_OPEN_ADMINISTRATION
        }

    val exitButtonLabel: String
        get() = if (isClosingApp) {
            StartStrings.EXIT_SAVING_PROGRESS
        } else {
            StartStrings.EXIT_APP
        }
}
