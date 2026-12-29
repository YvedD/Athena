package be.npmiddenkust.athena.feature.reposition

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal const val REPOSITION_STATION_PROXIMITY_METERS = 65.0
internal const val REPOSITION_MOVE_THRESHOLD_METERS = 0.5
internal val DEFAULT_REPOSITION_CENTER = GeoCoordinate(51.23, 2.98)

/**
 * Bewerkingsmodus van de interactieve kaart-editor:
 * - [OWLS]: één of meerdere roepende exemplaren verplaatsen op de kaart;
 * - [STATION]: de afspeelplaats / standplaats verplaatsen op de kaart.
 */
enum class RepositionMode {
    OWLS,
    STATION,
}

/**
 * Basiskaartlaag binnen de herpositionerings-editor.
 */
enum class RepositionBaseMapLayer {
    TOPO,
    DARK,
    SATELLITE,
}

/**
 * Berekent de verschuiving in afgeronde meters tussen twee WGS84-posities.
 */
fun shiftMeters(from: GeoCoordinate?, to: GeoCoordinate?): Int {
    if (from == null || to == null) return 0
    return ObservationGeometryHelper.distanceMeters(
        from.latitude,
        from.longitude,
        to.latitude,
        to.longitude,
    ).roundToInt()
}

/**
 * Bepaalt of een positie met minstens [REPOSITION_MOVE_THRESHOLD_METERS] is verschoven.
 */
fun isPositionModified(original: GeoCoordinate?, current: GeoCoordinate?): Boolean = when {
    original == null && current == null -> false
    original == null || current == null -> true
    else -> ObservationGeometryHelper.distanceMeters(
        original.latitude,
        original.longitude,
        current.latitude,
        current.longitude,
    ) >= REPOSITION_MOVE_THRESHOLD_METERS
}

/**
 * Bewerkbare toestand van één roepend exemplaar in de kaart-editor.
 */
@Immutable
data class EditableOwl(
    val entity: ObservationEntity,
    val originalPos: GeoCoordinate?,
    val observerPos: GeoCoordinate?,
    val currentPos: GeoCoordinate?,
) {
    val id: String
        get() = entity.id

    val displayCode: String
        get() = entity.observationCode.trim().ifBlank { "?" }

    val displaySpecies: String
        get() = entity.species.trim().ifBlank { "Steenuil" }

    val isSimultaneous: Boolean
        get() = entity.simultaneous || entity.simultaneousGroupId.isNotBlank()

    val isModified: Boolean
        get() = isPositionModified(originalPos, currentPos)

    val shiftMeters: Int
        get() = shiftMeters(originalPos, currentPos)
}

/**
 * Eén overzichtskaart in de stap-2 bevestigingsdialoog (oud vs. nieuw + verschuiving).
 */
@Immutable
data class RepositionSummaryItem(
    val id: String,
    val title: String,
    val badge: String,
    val oldLine: String,
    val newLine: String,
    val extraLine: String? = null,
)

/**
 * Volledige samenvatting voor de verplichte dubbele bevestiging (stap 2 van 2).
 */
@Immutable
data class RepositionSummary(
    val items: List<RepositionSummaryItem>,
    val touchesSimultaneous: Boolean,
    val showStationScope: Boolean,
    val scopeAllLabel: String = "",
    val scopeSingleLabel: String = "",
)

/**
 * Intern laadresultaat uit Room voor de kaart-editor.
 */
internal data class LoadedRepositionData(
    val primaryObservation: ObservationEntity?,
    val primaryStationVisit: StationVisitEntity?,
    val linkedFieldVisit: FieldSurveyVisitEntity?,
    val matchedStationVisits: List<StationVisitEntity>,
    val owls: List<EditableOwl>,
    val initialStationPos: GeoCoordinate?,
)

internal fun formatUtmLabel(point: GeoCoordinate): String {
    val cell = UtmUtil.cellFor(point.latitude, point.longitude)
    return if (cell != null) {
        "${cell.hok} kw. ${cell.kwadrant.ifBlank { "-" }}"
    } else {
        "-"
    }
}

internal fun formatCoordinate5(value: Double): String {
    if (!value.isFinite()) return "0.00000"
    val scaled = (value * 100_000.0).roundToLong()
    val sign = if (scaled < 0L) "-" else ""
    val absScaled = abs(scaled)
    val whole = absScaled / 100_000L
    val frac = (absScaled % 100_000L).toString().padStart(5, '0')
    return "$sign$whole.$frac"
}

internal fun formatCoordsAndUtm(point: GeoCoordinate): String {
    val cell = UtmUtil.cellFor(point.latitude, point.longitude)
    val latStr = formatCoordinate5(point.latitude)
    val lonStr = formatCoordinate5(point.longitude)
    return if (cell != null) {
        "UTM ${cell.hok} kw. ${cell.kwadrant.ifBlank { "-" }} · $latStr, $lonStr"
    } else {
        "$latStr, $lonStr"
    }
}

internal fun computeBearingAndDistanceText(from: GeoCoordinate, to: GeoCoordinate): String {
    val (distance, heading) = GeoMath.distanceAndBearing(
        from.latitude,
        from.longitude,
        to.latitude,
        to.longitude,
    )
    return ObservationGeometryHelper.formatDirectionAndDistance(heading, distance)
}

internal object RepositionStrings {
    const val BACK = "← Terug"
    const val TITLE_OWLS = "Roepende exemplaren verplaatsen"
    const val TITLE_STATION = "Afspeelplaats wijzigen"
    const val HINT_OWLS =
        "Kies een exemplaar en tik op de juiste kaartlocatie. Tik op een andere marker om te wisselen."
    const val HINT_STATION =
        "Tik op de kaart om de afspeelplaats te verplaatsen. Cirkels en peilingspijlen bewegen live mee."
    const val LAYER_TOPO = "Topografisch"
    const val LAYER_DARK = "Donker"
    const val LAYER_SATELLITE = "Satelliet"
    const val LAYER_RED_LIGHT = "Roodlicht"
    const val RECENTER = "Centreer"
    const val LOADING = "Kaartgegevens laden…"
    const val RECORD_NOT_FOUND = "Het gevraagde record kon niet worden geladen."
    const val ACTIVE_STATION_TITLE = "Afspeelplaats (standplaats)"
    const val ACTIVE_OWL_NO_LOCATION =
        "Nog geen kaartlocatie · tik op de kaart om dit exemplaar te plaatsen"
    const val ACTIVE_STATION_NO_LOCATION =
        "Nog geen standplaatscoördinaten · tik op de kaart om de afspeelplaats te kiezen"
    const val DELTA_NEW_PLACEMENT = "Nieuwe locatie op kaart geplaatst"
    const val RESET_SINGLE = "Herstel"
    const val RESET_ALL = "Herstel wijzigingen"
    const val CANCEL = "Annuleren"
    const val PROVISIONAL_CONFIRM_DEFAULT = "Voorlopig bevestigen"
    const val PROVISIONAL_CONFIRM_ONE = "Bevestig 1 verplaatsing"
    const val PROVISIONAL_CONFIRM_STATION = "Voorlopig bevestigen (afspeelplaats)"
    const val DISCARD_TITLE = "Verplaatsingen annuleren?"
    const val DISCARD_MESSAGE =
        "Je hebt nog voorlopige kaartverplaatsingen die niet definitief zijn opgeslagen. Wil je de kaart-editor sluiten zonder op te slaan?"
    const val DISCARD_CONFIRM = "Sluiten zonder opslaan"
    const val CONFIRM_STEP_BADGE = "DUBBELE BEVESTIGING · STAP 2 VAN 2"
    const val CONFIRM_TITLE = "Verplaatsingen definitief toepassen?"
    const val CONFIRM_SUBTITLE =
        "Controleer de oude en nieuwe posities hieronder voordat ze in de databank worden opgeslagen."
    const val CONFIRM_OLD_NONE = "Oud: Geen eerdere locatie"
    const val CONFIRM_NEW_BADGE = "Nieuw"
    const val CONFIRM_SIMULTANEOUS_NOTE =
        "De groene stippelpijlen (◄- - - -►) tussen dichtstbijzijnde simultane exemplaren worden direct opnieuw berekend en opgeslagen."
    const val STATION_SCOPE_HEADER = "Toepassingsbereik afspeelplaats"
    const val STATION_SCOPE_SINGLE_OBS = "Alleen deze ene waarneming bijwerken"
    const val STATION_SCOPE_SINGLE_VISIT = "Alleen dit standplaatsbezoek bijwerken"
    const val CONFIRM_BACK_TO_MAP = "Terug naar kaart"
    const val CONFIRM_APPLY = "Definitief toepassen"
    const val SAVING_PROGRESS = "Verplaatsingen definitief opslaan…"
    const val SAVED_TOAST = "Locatie(s) definitief opgeslagen"
    const val SAVE_FAILED = "Opslaan van de kaartwijzigingen is mislukt."

    fun owlChipLabel(owl: EditableOwl): String = if (owl.isModified) {
        "Ex. ${owl.displayCode} • verplaatst"
    } else {
        "Ex. ${owl.displayCode} (${owl.displaySpecies})"
    }

    fun activeOwlTitle(owl: EditableOwl): String = "Ex. ${owl.displayCode} · ${owl.displaySpecies}"
    fun bearingInline(formatted: String): String = "Peiling $formatted"
    fun deltaMoved(meters: Int): String = "Verschuiving: $meters m vanaf oorspronkelijke positie"
    fun simultaneousEdgesLive(count: Int): String = " · $count simultane pijl(en) herberekend"
    fun stationLinkedOwls(count: Int): String = "$count gekoppeld(e) roepend(e) exempla(a)r(en) op deze standplaats"
    fun badgeChanges(count: Int): String = "$count gewijzigd"
    fun provisionalConfirmMany(count: Int): String = "Bevestig $count verplaatsingen"
    fun confirmShiftBadge(meters: Int): String = "Δ $meters m"
    fun confirmOldLine(point: GeoCoordinate): String =
        "Oud: ${formatUtmLabel(point)} (${formatCoordinate5(point.latitude)}, ${formatCoordinate5(point.longitude)})"
    fun confirmNewLine(point: GeoCoordinate): String =
        "Nieuw: ${formatUtmLabel(point)} (${formatCoordinate5(point.latitude)}, ${formatCoordinate5(point.longitude)})"
    fun confirmBearingLine(formatted: String): String = "Nieuwe peiling & afstand: $formatted"
    fun confirmStationRecalcNote(count: Int): String =
        "Peiling en afstand van $count roepend(e) exempla(a)r(en) worden automatisch herberekend."
    fun stationScopeAllObs(count: Int): String =
        "Alle $count waarnemingen & het bezoek op deze standplaats bijwerken (aanbevolen)"
    fun stationScopeAllVisit(count: Int): String =
        "Het standplaatsbezoek & alle $count gekoppelde waarnemingen bijwerken (aanbevolen)"
}

internal fun buildRepositionSummary(
    state: RepositionUiState,
    primaryObservation: ObservationEntity?,
    matchedStationVisits: List<StationVisitEntity>,
    linkedFieldVisit: FieldSurveyVisitEntity?,
): RepositionSummary? {
    if (state.mode == RepositionMode.OWLS) {
        val moved = state.modifiedOwls
        if (moved.isEmpty()) return null
        val items = moved.mapNotNull { owl ->
            val newPos = owl.currentPos ?: return@mapNotNull null
            val stationRef = owl.observerPos ?: state.currentStationPos
            val bearingLine = stationRef?.let { st ->
                RepositionStrings.confirmBearingLine(computeBearingAndDistanceText(st, newPos))
            }
            RepositionSummaryItem(
                id = owl.id,
                title = RepositionStrings.activeOwlTitle(owl),
                badge = if (owl.originalPos != null) {
                    RepositionStrings.confirmShiftBadge(owl.shiftMeters)
                } else {
                    RepositionStrings.CONFIRM_NEW_BADGE
                },
                oldLine = owl.originalPos?.let(RepositionStrings::confirmOldLine)
                    ?: RepositionStrings.CONFIRM_OLD_NONE,
                newLine = RepositionStrings.confirmNewLine(newPos),
                extraLine = bearingLine,
            )
        }
        return RepositionSummary(
            items = items,
            touchesSimultaneous = moved.any { it.isSimultaneous },
            showStationScope = false,
        )
    }

    val newStation = state.currentStationPos ?: return null
    val locatedOwls = state.owls.count { it.currentPos != null }
    val item = RepositionSummaryItem(
        id = "station",
        title = RepositionStrings.ACTIVE_STATION_TITLE,
        badge = if (state.originalStationPos != null) {
            RepositionStrings.confirmShiftBadge(state.stationShiftMeters)
        } else {
            RepositionStrings.CONFIRM_NEW_BADGE
        },
        oldLine = state.originalStationPos?.let(RepositionStrings::confirmOldLine)
            ?: RepositionStrings.CONFIRM_OLD_NONE,
        newLine = RepositionStrings.confirmNewLine(newStation),
        extraLine = locatedOwls.takeIf { it > 0 }?.let(RepositionStrings::confirmStationRecalcNote),
    )
    val openedFromObservation = primaryObservation != null
    val showScope = if (openedFromObservation) {
        state.owls.size > 1 || matchedStationVisits.isNotEmpty() || linkedFieldVisit != null
    } else {
        state.owls.isNotEmpty()
    }
    return RepositionSummary(
        items = listOf(item),
        touchesSimultaneous = false,
        showStationScope = showScope,
        scopeAllLabel = if (openedFromObservation) {
            RepositionStrings.stationScopeAllObs(state.owls.size.coerceAtLeast(1))
        } else {
            RepositionStrings.stationScopeAllVisit(state.owls.size)
        },
        scopeSingleLabel = if (openedFromObservation) {
            RepositionStrings.STATION_SCOPE_SINGLE_OBS
        } else {
            RepositionStrings.STATION_SCOPE_SINGLE_VISIT
        },
    )
}
