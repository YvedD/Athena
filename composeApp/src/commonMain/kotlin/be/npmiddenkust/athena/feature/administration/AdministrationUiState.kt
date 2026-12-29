package be.npmiddenkust.athena.feature.administration

import be.npmiddenkust.athena.BuiltExchangePackage
import be.npmiddenkust.athena.CoordinatorSubmissionOverview
import be.npmiddenkust.athena.ExchangePreviewStats
import be.npmiddenkust.athena.ExportScope
import be.npmiddenkust.athena.ImportStrategy
import be.npmiddenkust.athena.ResolvedImportPreview
import be.npmiddenkust.athena.SurveyExportPayload
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserRole
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class YearFilterOption(
    val year: Int?,
    val label: String,
)

data class AdministrationFormState(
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
    val coordinatorNameError: String? = null,
    val coordinatorEmailError: String? = null,
) {
    companion object {
        fun fromProfile(profile: UserProfile): AdministrationFormState = AdministrationFormState(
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

/**
 * Platformonafhankelijk item in de coördinator-importwachtrij.
 */
data class ImportSourceItem(
    val displayName: String,
    val loadRawJson: suspend () -> String,
)

data class ActiveImportDialogState(
    val preview: ResolvedImportPreview,
    val queueIndex: Int,
    val queueSize: Int,
    val selectedStrategy: ImportStrategy,
)

data class HardResetDialogState(
    val step: Int = 1,
)

data class AdministrationUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val progressMessage: String? = null,
    val persistedProfile: UserProfile = UserProfile(),
    val form: AdministrationFormState = AdministrationFormState(),
    val selectedScope: ExportScope = ExportScope.FULL,
    val yearOptions: List<YearFilterOption> = listOf(
        YearFilterOption(null, AdministrationStrings.FILTER_ALL_YEARS),
    ),
    val selectedYear: Int? = null,
    val availableRounds: List<Int> = listOf(1, 2, 3),
    val selectedRounds: Set<Int> = emptySet(),
    val availableUtmCodes: List<String> = emptyList(),
    val selectedUtmCodes: Set<String> = emptySet(),
    val previewStats: ExchangePreviewStats = ExchangePreviewStats(
        observationCount = 0,
        stationVisitCount = 0,
        nullVisitCount = 0,
        simultaneousLinkCount = 0,
        countedUtmCodes = emptySet(),
    ),
    val coordinatorSubmissions: List<CoordinatorSubmissionOverview> = emptyList(),
    val includeOwnDataInCoordinatorExport: Boolean = true,
    val canScanImportsFolder: Boolean = false,
    val activeImportDialog: ActiveImportDialogState? = null,
    val deleteConfirmTarget: CoordinatorSubmissionOverview? = null,
    val hardResetDialog: HardResetDialogState? = null,
    val isHardResetSupported: Boolean = false,
    val scrollToTopToken: Int = 0,
) {
    val isPersistedCoordinator: Boolean
        get() = persistedProfile.role == UserRole.PROJECT_COORDINATOR

    val emailButtonLabel: String
        get() {
            val coordName = form.coordinatorName.trim()
                .ifBlank { persistedProfile.coordinatorName.trim() }
            return when {
                form.role == UserRole.PROJECT_COORDINATOR ->
                    AdministrationStrings.EMAIL_BACKUP_DEFAULT
                coordName.isNotEmpty() ->
                    AdministrationStrings.emailToCoordinatorNamed(coordName)
                else ->
                    AdministrationStrings.EMAIL_TO_COORDINATOR_DEFAULT
            }
        }
}

sealed interface AdministrationUiEvent {
    data class ShowMessage(val message: String, val isLong: Boolean = true) : AdministrationUiEvent
    data class LaunchEmailExchange(
        val profile: UserProfile,
        val pkg: BuiltExchangePackage,
    ) : AdministrationUiEvent

    data class RequestManualExchangeSave(val pkg: BuiltExchangePackage) : AdministrationUiEvent
    data class RequestManualSurveyExport(val payload: SurveyExportPayload) : AdministrationUiEvent
    data object RequestImportDocumentPicker : AdministrationUiEvent
    data object OpenCoordinatorTotalMap : AdministrationUiEvent
}

object AdministrationStrings {
    const val ACTION_BACK = "Terug"
    const val ACTION_CANCEL = "Annuleren"
    const val TITLE = "Administratie"
    const val SUBTITLE_OBSERVER = "Gegevens doorsturen en exporteren"
    const val SUBTITLE_COORDINATOR = "Coördinatie, export en projectbeheer"
    const val LOADING = "Administratiegegevens laden…"
    const val LOAD_FAILED = "Kon de administratiegegevens niet laden."
    const val ROLE_BADGE_OBSERVER = "Waarnemer"
    const val ROLE_BADGE_COORDINATOR = "Verantwoordelijke"

    // Sectie 1: Persoonsgegevens & rol
    const val CARD_PROFILE_ROLE_TITLE = "Persoonsgegevens & rol"
    const val CARD_PROFILE_ROLE_SUBTITLE =
        "Naam, e-mailadres en rol zijn verplicht. Adres, telefoonnummer en projectverantwoordelijke zijn optioneel."
    const val HINT_FULL_NAME = "Volledige naam *"
    const val HINT_EMAIL = "E-mailadres *"
    const val HINT_STREET = "Straat + nummer (optioneel)"
    const val HINT_POSTAL_CODE = "Postnummer (optioneel)"
    const val HINT_MUNICIPALITY = "Woonplaats (optioneel)"
    const val HINT_PHONE = "Telefoonnummer of GSM (optioneel)"
    const val ROLE_TITLE = "Rol binnen het project *"
    const val ROLE_OBSERVER = "Gewone waarnemer"
    const val ROLE_COORDINATOR = "Projectverantwoordelijke"
    const val HINT_COORDINATOR_NAME = "Naam projectverantwoordelijke (optioneel)"
    const val HINT_COORDINATOR_EMAIL = "E-mailadres projectverantwoordelijke (optioneel)"
    const val COORDINATOR_OPTIONAL_EXPLANATION =
        "Optioneel bij het starten — pas verplicht wanneer je gegevens wilt doorsturen per e-mail."
    const val COORDINATOR_STATUS_ACTIVE = "U bent ingesteld als projectverantwoordelijke"
    const val SAVE_PROFILE_ROLE_BUTTON = "Persoonsgegevens & rol opslaan"
    const val ROLE_SAVING_PROGRESS = "Gegevens & rol opslaan…"
    const val ROLE_SAVED_TOAST = "Persoonsgegevens en rol opgeslagen"
    const val ROLE_SAVE_FAILED = "Opslaan van persoonsgegevens en rol is mislukt."

    const val ERROR_FULL_NAME = "Vul je volledige naam in."
    const val ERROR_EMAIL_EMPTY = "Vul je e-mailadres in."
    const val ERROR_EMAIL_INVALID = "Geef een geldig e-mailadres op."
    const val ERROR_COORDINATOR_NAME = "Vul de naam van de projectverantwoordelijke in."
    const val ERROR_COORDINATOR_EMAIL_EMPTY = "Vul het e-mailadres van de projectverantwoordelijke in."
    const val ERROR_COORDINATOR_EMAIL_INVALID = "Geef een geldig e-mailadres op voor de projectverantwoordelijke."
    const val FILL_PERSONAL_FIRST = "Vul eerst je naam en e-mailadres in via Administratie."

    // Sectie 2 & 3: Uitwisseling & Wetenschappelijke export
    const val CARD_EXCHANGE_TITLE = "Gegevens doorsturen per e-mail"
    const val CARD_EXCHANGE_SUBTITLE_OBSERVER =
        "Verpak je waarnemingen, echte standplaatsen en simultane pijlen in één Athena-bestand en mail dit rechtstreeks door."
    const val CARD_EXCHANGE_SUBTITLE_COORDINATOR =
        "Optioneel: maak een volledig of gedeeltelijk uitwisselingsbestand (.json) als back-up of om eigen tellingen te delen."
    const val SCOPE_FULL = "Volledige dataset (aanbevolen)"
    const val SCOPE_PARTIAL = "Deelgegevens selecteren"
    const val SCOPE_FULL_EXPLANATION =
        "Bij een nieuwe volledige verzending worden je eerdere gegevens bij de projectverantwoordelijke automatisch bijgewerkt zonder dubbele records."
    const val SCOPE_PARTIAL_EXPLANATION =
        "Filter op jaar, telronde of UTM-hokken. Groene simultane pijlen waarvan beide waarnemingen binnen de selectie vallen worden automatisch meegenomen."
    const val FILTER_YEAR_LABEL = "Inventarisatiejaar"
    const val FILTER_ALL_YEARS = "Alle jaren"
    const val FILTER_ROUNDS_LABEL = "Telrondes (leeg = alle rondes)"
    const val FILTER_UTMS_LABEL = "UTM-hokken (leeg = alle hokken)"
    const val FILTER_UTMS_EMPTY = "Nog geen UTM-hokken gevonden in je profiel of tellingen."
    const val EMAIL_TO_COORDINATOR_DEFAULT = "Verstuur naar projectverantwoordelijke"
    const val EMAIL_BACKUP_DEFAULT = "Verstuur uitwisselingsbestand per e-mail"
    const val SAVE_EXCHANGE_JSON_BUTTON = "Uitwisselingsbestand (.json) opslaan"
    const val EXCHANGE_BUILDING_PROGRESS = "Uitwisselingsbestand voorbereiden…"
    const val EXCHANGE_EMPTY_SELECTION =
        "Geen waarnemingen of standplaatsen in deze selectie om te versturen of op te slaan."
    const val EXCHANGE_MISSING_COORDINATOR =
        "Vul eerst een geldige naam en e-mailadres van de projectverantwoordelijke in."
    const val EXCHANGE_FAILED = "Voorbereiden van het uitwisselingsbestand is mislukt."

    const val CARD_SCIENTIFIC_EXPORT_TITLE = "Wetenschappelijke export (CSV & GeoJSON)"
    const val CARD_SCIENTIFIC_EXPORT_SUBTITLE =
        "Exporteer je eigen waarnemingen, nulbezoeken en simultane pijlen naar CSV of GeoJSON."
    const val EXPORT_CSV_BUTTON = "CSV"
    const val EXPORT_GEOJSON_BUTTON = "GeoJSON"
    const val EXPORTING_CSV = "CSV-export voorbereiden…"
    const val EXPORTING_GEOJSON = "GeoJSON-export voorbereiden…"
    const val EXPORT_EMPTY = "Geen waarnemingen of standplaatsen om te exporteren."
    const val EXPORT_FAILED = "Exporteren is mislukt."

    // Sectie 4: Coördinatorbeheer
    const val CARD_COORDINATOR_TITLE = "Beheer Projectverantwoordelijke"
    const val CARD_COORDINATOR_SUBTITLE =
        "Importeer .json-inzendingen van waarnemers, bekijk de geconsolideerde totaalkaart en exporteer het volledige projectbestand."
    const val COORDINATOR_IMPORT_BUTTON = "Inzending(en) importeren"
    const val COORDINATOR_SCAN_IMPORTS_BUTTON = "Map Athena/imports scannen"
    const val COORDINATOR_TOTAL_MAP_BUTTON = "Totaalkaart openen"
    const val COORDINATOR_CONSOLIDATED_HEADER = "Geconsolideerde CSV / GeoJSON export"
    const val COORDINATOR_INCLUDE_OWN_DATA = "Eigen tellingen mee opnemen"
    const val COORDINATOR_EXPORT_CSV_BUTTON = "Totaal CSV"
    const val COORDINATOR_EXPORT_GEOJSON_BUTTON = "Totaal GeoJSON"
    const val COORDINATOR_OBSERVERS_HEADER = "Geïmporteerde waarnemers"
    const val COORDINATOR_OBSERVERS_EMPTY =
        "Nog geen waarnemersinzendingen geïmporteerd. Gebruik de knop hierboven om één of meerdere .json-bestanden in te lezen."
    const val COORDINATOR_DELETE_BUTTON = "Verwijderen"
    const val COORDINATOR_DELETE_DIALOG_TITLE = "Waarnemer verwijderen?"
    const val COORDINATOR_DELETE_FAILED = "Verwijderen van de waarnemer is mislukt."
    const val COORDINATOR_SCOPE_FULL_BADGE = "Volledig"
    const val COORDINATOR_SCOPE_PARTIAL_BADGE = "Deel"
    const val COORDINATOR_SCAN_PROGRESS = "Map Athena/imports scannen…"
    const val COORDINATOR_SCAN_EMPTY = "Geen .json-inzendingen gevonden in Documents/Athena/imports."
    const val COORDINATOR_SCAN_FAILED = "Scannen van map Athena/imports is mislukt."
    const val COORDINATOR_PREVIEW_PROGRESS = "Inzending controleren…"
    const val COORDINATOR_IMPORT_PROGRESS = "Inzending opslaan…"
    const val COORDINATOR_CONSOLIDATED_EMPTY =
        "Geen waarnemingen of standplaatsen beschikbaar voor geconsolideerde export."

    // Importbevestigingsdialoog
    const val IMPORT_BADGE_NEW = "Nieuwe waarnemer"
    const val IMPORT_BADGE_UPDATE = "Update bestaande waarnemer"
    const val IMPORT_BADGE_IDENTITY_MATCH = "Mogelijke match op naam/e-mail"
    const val IMPORT_INCOMING_HEADER = "Nieuwe inzending"
    const val IMPORT_EXISTING_HEADER = "Bestaande gegevens in coördinatorbeheer"
    const val IMPORT_STRATEGY_HEADER = "Hoe wil je deze inzending verwerken?"
    const val IMPORT_WARNING_PARTIAL =
        "Let op: dit bestand is een deel-export (PARTIAL). Als je alle oude gegevens vervangt, verdwijnen eerdere tellingen uit andere rondes of UTM-hokken van deze waarnemer. Kies bij twijfel voor samenvoegen."
    const val IMPORT_SAFE_REPLACE_NOTE =
        "De vorige gegevens van deze waarnemer worden atomair vervangen door deze nieuwere volledige inzending. Andere waarnemers en je eigen lokale tellingen blijven volledig onaangeroerd."
    const val IMPORT_STRATEGY_MERGE = "Alleen betrokken records bijwerken (samenvoegen / merge)"
    const val IMPORT_STRATEGY_REPLACE = "Alle oude gegevens van deze waarnemer vervangen"
    const val IMPORT_STRATEGY_NEW_OBSERVER = "Importeren als afzonderlijke nieuwe waarnemer"
    const val IMPORT_CONFIRM_BUTTON = "Importeren"
    const val IMPORT_CONFIRM_UPDATE_BUTTON = "Bijwerken"
    const val IMPORT_CANCEL_BUTTON = "Overslaan"

    // Harde RESET
    const val HARD_RESET_TITLE = "Harde RESET (opnieuw beginnen)"
    const val HARD_RESET_SUBTITLE =
        "Wis alle lokale waarnemingen, standplaatsen, telrondes, geïmporteerde inzendingen en tijdelijke bestanden om met een schone lei te starten."
    const val HARD_RESET_PRESERVED_NOTE =
        "Blijft bewaard: je persoonsgegevens, thuislocatie, map-toestemming, app-updates en gedownloade offline kaarten."
    const val HARD_RESET_BUTTON = "Harde RESET uitvoeren…"
    const val HARD_RESET_BLOCKED_PROTOCOL =
        "Harde RESET is geblokkeerd terwijl een telprotocol actief is. Stop eerst het actieve protocol."
    const val HARD_RESET_PROGRESS = "Veldwerkdata wissen en Athena opnieuw klaarzetten…"
    const val HARD_RESET_FAILED = "Harde RESET kon niet worden uitgevoerd."

    fun emailToCoordinatorNamed(name: String): String = "Verstuur naar $name"
    fun liveSummary(obs: Int, visits: Int, links: Int, utms: Int): String =
        "Geselecteerd: $obs waarnemingen, $visits standplaatsen, $links simultane pijlen in $utms UTM-hokken"

    fun liveUtms(utms: String): String = "UTM-hokken: $utms"
    fun exchangeSavedSaf(path: String, obs: Int, visits: Int, links: Int): String =
        "Uitwisselingsbestand opgeslagen in $path ($obs waarnemingen, $visits standplaatsen, $links simultane pijlen)."

    fun csvSaved(path: String, obs: Int, nullVisits: Int): String =
        "CSV opgeslagen in $path ($obs waarnemingen, $nullVisits nulbezoeken)."

    fun geoJsonSaved(path: String, features: Int): String =
        "GeoJSON opgeslagen in $path ($features kaartobjecten)."

    fun observersBadge(count: Int, totalObs: Int): String = "$count waarnemer(s) • $totalObs wn."
    fun submissionStats(utms: Int, obs: Int, visits: Int, links: Int): String =
        "$utms UTM-hokken • $obs waarnemingen • $visits standplaatsen • $links simultane pijlen"

    fun submissionUpdated(dateText: String): String = "Bijgewerkt: $dateText"
    fun deleteDialogMessage(name: String, obs: Int, visits: Int, links: Int): String =
        "Alle geïmporteerde gegevens van $name ($obs waarnemingen, $visits standplaatsen, $links simultane pijlen) worden uit je coördinatoroverzicht verwijderd. Je eigen lokale tellingen blijven onaangeroerd."

    fun deletedToast(name: String): String = "Inzending van $name verwijderd."
    fun importFileFailed(fileName: String, error: String): String =
        "Bestand \"$fileName\" kon niet worden ingelezen: $error"

    fun importDone(imported: Int, skippedOrFailed: Int): String =
        if (skippedOrFailed > 0) {
            "Import voltooid: $imported verwerkt, $skippedOrFailed overgeslagen/mislukt."
        } else {
            "Import voltooid: $imported bestand(en) verwerkt."
        }

    fun importQueueProgress(current: Int, total: Int): String = "Bestand $current van $total"
    fun importFileInfo(fileName: String, isPartial: Boolean, exportedDate: String): String {
        val scope = if (isPartial) "deelgegevens" else "volledig"
        return "Bestand: $fileName • Bereik: $scope • Export: $exportedDate"
    }

    fun importIncomingStats(obs: Int, visits: Int, nullVisits: Int, links: Int, utms: Int): String =
        "$obs waarnemingen • $visits standplaatsen ($nullVisits zonder waarneming) • $links simultane pijlen • $utms UTM-hokken"

    fun importExistingStats(name: String, obs: Int, visits: Int, links: Int, utms: Int, updated: String): String =
        "Huidige stand voor $name: $obs waarnemingen • $visits standplaatsen • $links simultane pijlen • $utms UTM-hokken (laatst bijgewerkt: $updated)"

    fun importWarningIdentity(existingName: String): String =
        "Let op: dit bestand heeft een andere dataset-ID, maar de naam of het e-mailadres komt overeen met \"$existingName\". Bevestig of je de bestaande gegevens wilt bijwerken of dit als een aparte waarnemer wilt bewaren."

    fun importWarningPartialAndIdentity(existingName: String): String =
        "Let op: dit is een deel-export (PARTIAL) met een andere dataset-ID, maar naam/e-mail komt overeen met \"$existingName\". Kies of je wilt samenvoegen met deze waarnemer, alles wilt vervangen, of als aparte waarnemer wilt importeren."

    fun formatUtmPreview(codes: List<String>): String =
        if (codes.size <= 10) codes.joinToString(", ")
        else codes.take(10).joinToString(", ") + " (+${codes.size - 10})"

    @OptIn(ExperimentalTime::class)
    fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        val dt = Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return "${dt.day.toString().padStart(2, '0')}/${dt.month.number.toString().padStart(2, '0')}/${dt.year} " +
            "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
    }
}
