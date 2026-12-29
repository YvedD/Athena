package be.npmiddenkust.athena.feature.observations.list

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.SurveyExportPayload
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Gedeelde Nederlandse UI-teksten en 1-op-1 pure-Kotlin detailformatters voor de
 * historische waarnemingen- en standplaatsenlijst (`ObservationsListScreen`).
 */
@OptIn(ExperimentalTime::class)
object ObservationsListStrings {
    const val TITLE = "Historische waarnemingen"
    const val SUBTITLE = "Alle opgeslagen waarnemingen, van alle telrondes en datums."
    const val ACTION_BACK = "Terug"
    const val ACTION_MANAGE = "Beheren"
    const val ACTION_DELETE = "Verwijderen"
    const val ACTION_CANCEL = "Annuleren"
    const val TAP_TO_MANAGE_HINT = "Tik om te beheren →"

    const val EXPORT_CSV = "Export CSV"
    const val EXPORT_GEOJSON = "Export GeoJSON"
    const val OPEN_ADMINISTRATION = "Administratie & Mailen"
    const val EXPORTING_CSV = "CSV-export voorbereiden…"
    const val EXPORTING_GEOJSON = "GeoJSON-export voorbereiden…"
    const val EXPORT_EMPTY = "Geen waarnemingen of standplaatsbezoeken om te exporteren."
    const val EXPORT_FAILED = "Exporteren mislukt."
    const val EXPORT_SHARE_TITLE = "Export delen"

    const val FILTER_OBSERVATIONS = "Waarnemingen"
    const val FILTER_STATION_VISITS = "Nulwaarnemingen / Standplaatsen"
    const val FILTER_ALL_YEARS = "Alle jaren"
    const val FILTER_ALL_UTM = "Alle UTM-hokken"
    const val FILTER_ROUND_ALL = "Alle rondes"
    const val FILTER_RESET = "Filters wissen"
    const val SEARCH_HINT = "Filter op UTM-hok, soort of opmerking…"

    const val LOAD_FAILED = "Waarnemingen konden niet uit de database worden geladen."
    const val OBSERVATIONS_EMPTY = "Er zijn nog geen opgeslagen waarnemingen."
    const val STATION_VISITS_EMPTY =
        "Er zijn nog geen opgeslagen standplaatsbezoeken of nulwaarnemingen."
    const val SEARCH_EMPTY = "Geen resultaten gevonden voor deze filter."

    const val UNKNOWN_DATE = "Datum onbekend"
    const val NO_LOCATION = "Geen kaartlocatie"
    const val ROUND_UNASSIGNED = "Geen ronde"
    const val SIMULTANEOUS_SUFFIX = " · Simultaan"

    const val OUTCOME_NO_RESPONSE = "Nulwaarneming (geen reactie)"
    const val OUTCOME_OBSERVATION = "Standplaats met waarneming"
    const val OUTCOME_ABORTED_TAWNY_OWL = "Afgebroken: Bosuil"
    const val OUTCOME_ABORTED_WEATHER = "Afgebroken: Weer"
    const val OUTCOME_IN_PROGRESS = "Standplaats in uitvoering"

    const val OBS_DELETE_TITLE = "Waarneming verwijderen?"
    const val OBS_DELETE_MESSAGE = "Deze actie verwijdert de waarneming definitief."
    const val OBS_DELETING_PROGRESS = "Waarneming verwijderen…"
    const val OBS_DELETE_FAILED = "Waarneming kon niet worden verwijderd"

    const val VISIT_DELETE_TITLE = "Standplaatsbezoek verwijderen?"
    const val VISIT_DELETE_MESSAGE =
        "Deze actie verwijdert het standplaatsbezoek of de nulwaarneming definitief."
    const val VISIT_DELETING_PROGRESS = "Standplaatsbezoek verwijderen…"
    const val VISIT_DELETE_FAILED = "Standplaatsbezoek kon niet worden verwijderd."

    fun roundLabel(roundNumber: Int): String =
        if (roundNumber in 1..3) "Ronde $roundNumber" else ROUND_UNASSIGNED

    fun roundChipLabel(roundNumber: Int?): String =
        if (roundNumber == null) FILTER_ROUND_ALL else "R$roundNumber"

    fun csvSavedToast(displayPath: String, obsCount: Int, nullVisitCount: Int): String =
        "CSV opgeslagen in $displayPath ($obsCount waarnemingen, $nullVisitCount nulwaarnemingen)."

    fun geoJsonSavedToast(displayPath: String, featureCount: Int): String =
        "GeoJSON opgeslagen in $displayPath ($featureCount kaartfeatures)."

    fun manualSavedToast(fileName: String): String =
        "Export opgeslagen als $fileName."

    fun formatStationOutcome(outcome: String): String =
        when (outcome) {
            StationVisitEntity.OUTCOME_NO_RESPONSE -> OUTCOME_NO_RESPONSE
            StationVisitEntity.OUTCOME_OBSERVATION -> OUTCOME_OBSERVATION
            StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL -> OUTCOME_ABORTED_TAWNY_OWL
            StationVisitEntity.OUTCOME_ABORTED_WEATHER -> OUTCOME_ABORTED_WEATHER
            StationVisitEntity.OUTCOME_IN_PROGRESS -> OUTCOME_IN_PROGRESS
            else -> outcome.ifBlank { OUTCOME_NO_RESPONSE }
        }

    fun formatObservationDetail(
        observation: ObservationEntity,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = buildString {
        val date = if (observation.observedAtMillis > 0L) {
            formatEpochDate(observation.observedAtMillis, timeZone)
        } else {
            UNKNOWN_DATE
        }
        val rLabel = roundLabel(observation.roundNumber)
        append(
            "$date · $rLabel · [${observation.observationCode}] " +
                "${observation.observationTime} — ${observation.observationType} · ${observation.species}",
        )
        if (observation.simultaneous) {
            append(SIMULTANEOUS_SUFFIX)
        }
        observation.directionAndDistance.takeIf(String::isNotBlank)?.let { append("\n$it") }
        observation.notes.takeIf(String::isNotBlank)?.let { append("\n$it") }
        if (observation.hasCoordinates) {
            append("\nUTM ${observation.utmCode} · kwadrant ${observation.utmQuadrant}")
        } else {
            append("\n$NO_LOCATION")
        }
    }

    fun formatStationVisitDetail(
        visit: StationVisitEntity,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = buildString {
        val formattedDate = visit.surveyDate
            .takeIf(String::isNotBlank)
            ?.let { raw -> runCatching { formatLocalDate(LocalDate.parse(raw)) }.getOrNull() }
            ?: visit.startedAtMillis.takeIf { it > 0L }?.let { formatEpochDate(it, timeZone) }
            ?: UNKNOWN_DATE

        val outcomeLabel = formatStationOutcome(visit.outcome)
        val rLabel = roundLabel(visit.roundNumber)
        append("$formattedDate · $rLabel · $outcomeLabel")

        if (visit.utmCode.isNotBlank()) {
            append("\nUTM ${visit.utmCode} · kwadrant ${visit.quadrant.ifBlank { "-" }}")
        }
        if (visit.startedAtMillis > 0L) {
            val startTime = formatEpochTime(visit.startedAtMillis, timeZone)
            append("\n")
            if (visit.playbackDurationSeconds > 0) {
                append("Start $startTime · afspeelduur ${visit.playbackDurationSeconds} s")
            } else {
                append("Start $startTime")
            }
        }
        if (visit.latitude != 0.0 || visit.longitude != 0.0) {
            append(
                "\nStandplaats: ${formatCoordinate5(visit.latitude)}, ${formatCoordinate5(visit.longitude)}",
            )
        }
        visit.notes.takeIf(String::isNotBlank)?.let { append("\n$it") }
    }

    private fun formatEpochDate(epochMillis: Long, timeZone: TimeZone): String {
        val dt = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
        return formatLocalDate(dt.date)
    }

    private fun formatLocalDate(date: LocalDate): String {
        val d = date.day.toString().padStart(2, '0')
        val m = date.month.number.toString().padStart(2, '0')
        val y = date.year.toString().padStart(4, '0')
        return "$d/$m/$y"
    }

    private fun formatEpochTime(epochMillis: Long, timeZone: TimeZone): String {
        val dt = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
        val h = dt.hour.toString().padStart(2, '0')
        val min = dt.minute.toString().padStart(2, '0')
        return "$h:$min"
    }

    private fun formatCoordinate5(value: Double): String {
        if (!value.isFinite()) return "0.00000"
        val sign = if (value < 0.0) "-" else ""
        val scaled = (abs(value) * 100_000.0).roundToLong()
        val intPart = scaled / 100_000L
        val fracPart = (scaled % 100_000L).toString().padStart(5, '0')
        return "$sign$intPart.$fracPart"
    }
}

enum class ObservationRecordFilterMode {
    OBSERVATIONS,
    STATION_VISITS,
}

@Immutable
data class ObservationListItemUi(
    val id: String,
    val isStationVisit: Boolean,
    val detailText: String,
)

@Immutable
sealed interface PendingRecordDeletion {
    data class Observation(val id: String) : PendingRecordDeletion
    data class StationVisit(val id: String) : PendingRecordDeletion
}

sealed interface ObservationsListUiEvent {
    data class OpenObservationManager(val observationId: String) : ObservationsListUiEvent
    data class OpenStationVisitManager(val stationVisitId: String) : ObservationsListUiEvent
    data object OpenAdministration : ObservationsListUiEvent
    data class RequestManualExportSave(val payload: SurveyExportPayload) : ObservationsListUiEvent
    data class ShowMessage(val message: String, val isLong: Boolean = true) : ObservationsListUiEvent
}

@Immutable
data class ObservationsListUiState(
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val progressMessage: String? = null,
    val filterMode: ObservationRecordFilterMode = ObservationRecordFilterMode.OBSERVATIONS,
    val searchQuery: String = "",
    val availableYears: List<Int> = emptyList(),
    val selectedYear: Int? = null,
    val selectedRound: Int? = null,
    val availableUtmBlocks: List<String> = emptyList(),
    val selectedUtmBlock: String? = null,
    val items: List<ObservationListItemUi> = emptyList(),
    val emptyStateMessage: String? = null,
    val pendingDeletion: PendingRecordDeletion? = null,
) {
    val hasActiveExtraFilters: Boolean
        get() = selectedYear != null || selectedRound != null ||
            selectedUtmBlock != null || searchQuery.isNotBlank()

    fun progressForFormat(format: SurveyExportFormat): String =
        when (format) {
            SurveyExportFormat.CSV -> ObservationsListStrings.EXPORTING_CSV
            SurveyExportFormat.GEOJSON -> ObservationsListStrings.EXPORTING_GEOJSON
        }
}
