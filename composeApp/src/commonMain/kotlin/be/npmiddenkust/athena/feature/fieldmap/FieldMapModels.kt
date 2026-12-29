package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.platform.ProtocolSnapshot

/**
 * Startmodus waarmee de Veldkaart / Overzichtskaart geopend kan worden vanaf het startscherm.
 */
enum class FieldMapLaunchMode {
    DEFAULT,
    START_PROTOCOL,
    OVERVIEW,
}

/**
 * Hoofdmodus van het kaartscherm: roterende veldwerkkaart of noord-boven overzichtskaart.
 */
enum class FieldMapMode {
    FIELDWORK,
    OVERVIEW,
}

/**
 * Type informatie-popup bij het pauzeren of stoppen van het veldprotocol (`master`-commit `e5e0645`).
 */
enum class ProtocolInfoPopupType {
    PAUSED,
    STOPPED_POST_LISTEN,
}

/**
 * Context waarvoor de telronde-selectiedialoog tijdens/na een protocol wordt getoond.
 */
enum class SelectRoundDialogContext {
    NULL_STATION_VISIT,
    TAWNY_OWL_ABORT,
    COMPLETED_STATION_VISIT,
}

/**
 * Concept-waarneming met alle context voor de editor-dialoog (zowel protocol-, spraak- als
 * handmatige waarnemingen).
 */
@Immutable
data class PendingObservationDraft(
    val observation: ObservationEntity,
    val surveyYear: Int,
    val surveyDate: String,
    val stationUtmCode: String,
    val stationQuadrant: String = "",
    val stationLatitude: Double,
    val stationLongitude: Double,
    val protocolStartedAtMillis: Long,
    val isProtocolObservation: Boolean,
    val recentNightObservations: List<ObservationEntity> = emptyList(),
    val existingRoundDatesByRound: Map<Int, List<String>> = emptyMap(),
    val stationVisitId: String = "",
    val isEditExisting: Boolean = false,
)

/**
 * Prik-verzoek om een roepende Steenuil of Bosuil op de kaart aan te tikken tijdens of
 * onmiddellijk na een protocol.
 */
@Immutable
data class ProtocolOwlPickRequest(
    val stationLatitude: Double,
    val stationLongitude: Double,
    val stationUtmCode: String,
    val stationQuadrant: String,
    val protocolStartedAtMillis: Long,
    val observedAtMillis: Long,
    val triggerPhase: String,
    val responseLatencySeconds: Int,
    val species: String,
    val note: String,
    val isProtocolObservation: Boolean,
    val stationVisitId: String = "",
)

/**
 * Onveranderlijke sessietoestand voor het afzonderlijk op de kaart plaatsen van meerdere
 * simultaan roepende exemplaren (`totalExpectedCount >= 2`).
 */
@Immutable
data class SimultaneousPlacementSession(
    val stationPoint: GeoCoordinate,
    val stationUtmCode: String,
    val stationQuadrant: String,
    val stationVisitId: String,
    val surveyYear: Int,
    val surveyDate: String,
    val protocolStartedAtMillis: Long,
    val isProtocolObservation: Boolean,
    val totalExpectedCount: Int,
    val templateObservation: ObservationEntity,
    val placedObservations: List<ObservationEntity> = emptyList(),
) {
    val nextExemplarNumber: Int
        get() = (placedObservations.size + 1).coerceAtMost(totalExpectedCount)

    val canUndoLast: Boolean
        get() = placedObservations.size >= 2

    val isComplete: Boolean
        get() = placedObservations.size >= totalExpectedCount
}

/**
 * Aangetikt punt dat wacht op bevestiging (individueel tijdstip + eventuele opmerking)
 * tijdens een [SimultaneousPlacementSession].
 */
@Immutable
data class PendingSimultaneousPoint(
    val exemplarIndex: Int,
    val totalCount: Int,
    val target: GeoCoordinate,
    val utmCode: String,
    val quadrant: String,
    val mgrs: String,
    val utmEasting: Double,
    val utmNorthing: Double,
    val tapMillis: Long,
    val tapTimeHm: String,
    val tapExactTimeHms: String,
    val headingDegrees: Double,
    val distanceMeters: Double,
    val responseLatencySeconds: Int,
    val species: String,
    val templateNotes: String,
) {
    val isLastExemplar: Boolean
        get() = exemplarIndex >= totalCount
}

/**
 * Gevalideerde standplaats klaar om als `OUTCOME_IN_PROGRESS` vastgelegd en gestart te worden.
 */
@Immutable
data class PendingProtocolStart(
    val latitude: Double,
    val longitude: Double,
    val utmCode: String,
    val quadrant: String,
)

/**
 * Opgeloste ankerstandplaats voor een veldwaarneming (actief protocol > gekende standplaats > GPS).
 */
@Immutable
data class ResolvedObservationStation(
    val point: GeoCoordinate,
    val utmCode: String,
    val quadrant: String,
    val stationVisitId: String,
    val isFromActiveProtocol: Boolean,
)

/**
 * Afgewerkt 500 × 500 m kwadrant met de 4 hoekpunten voor weergave op de kaart.
 */
@Immutable
data class CompletedQuadrantPolygon(
    val utmCode: String,
    val quadrant: Int,
    val roundNumber: Int,
    val surveyDate: String,
    val corners: List<GeoCoordinate>,
)

/**
 * Voortgang van afgewerkte kwadranten (`1..4`) binnen één 1 × 1 km UTM-hok voor vanavond.
 */
@Immutable
data class QuadrantProgressSummary(
    val utmCode: String,
    val completedByQuadrant: Map<Int, Int>,
) {
    val completedCount: Int
        get() = completedByQuadrant.size

    val isComplete: Boolean
        get() = completedCount >= 4

    val formattedSlots: String
        get() = (1..4).joinToString(" · ") { q ->
            if (q in completedByQuadrant) "$q ✓" else "$q"
        }

    fun formatBannerText(): String = when {
        utmCode.isBlank() -> "Vanavond: 0/4 kwadranten afgewerkt"
        isComplete -> "Vanavond ($utmCode): 4/4 kwadranten ✓"
        else -> "Vanavond ($utmCode): $completedCount/4 kwadranten · $formattedSlots"
    }
}

/**
 * Gegevens voor de telronde-selectiedialoog bij nulwaarneming, bosuil-stop of voltooide standplaats.
 */
@Immutable
data class SelectRoundRequest(
    val title: String,
    val subtitle: String,
    val utmCode: String,
    val surveyYear: Int,
    val surveyDate: String,
    val existingRoundDatesByRound: Map<Int, List<String>>,
    val excludeStationVisitId: String?,
    val context: SelectRoundDialogContext,
    val protocolSnapshot: ProtocolSnapshot,
)

/**
 * Alle modale dialogen die op de Veldkaart / Overzichtskaart getoond kunnen worden.
 */
@Immutable
sealed interface FieldMapDialogState {
    data object None : FieldMapDialogState

    data class ObservationActions(
        val observation: ObservationEntity,
    ) : FieldMapDialogState

    data class ConfirmDeleteObservation(
        val observation: ObservationEntity,
    ) : FieldMapDialogState

    data class ObservationEditor(
        val draft: PendingObservationDraft,
    ) : FieldMapDialogState

    data class SimultaneousPointConfirm(
        val pendingPoint: PendingSimultaneousPoint,
        val isSaving: Boolean = false,
        val timeError: String? = null,
    ) : FieldMapDialogState

    data class NewStationConfirm(
        val regularAnchor: StationAnchorResolver.CanonicalStation,
        val distanceMeters: Double,
        val candidateStart: PendingProtocolStart,
    ) : FieldMapDialogState

    data class SelectRound(
        val request: SelectRoundRequest,
    ) : FieldMapDialogState

    data class ConfirmDiscardProtocol(
        val stationVisitId: String,
    ) : FieldMapDialogState

    data class ProtocolInfo(
        val type: ProtocolInfoPopupType,
        val title: String,
        val message: String,
    ) : FieldMapDialogState

    data object CompassCalibrationHelp : FieldMapDialogState

    data object VoiceInputHelp : FieldMapDialogState
}

/**
 * Eenmalige UI-events vanuit [FieldMapViewModel] (meldingen, permissie-aanvragen, navigatie).
 */
sealed interface FieldMapEvent {
    data class ShowMessage(
        val message: String,
        val isLong: Boolean = false,
    ) : FieldMapEvent

    data object RequestLocationPermission : FieldMapEvent

    data object RequestAudioPermission : FieldMapEvent

    data class RequestNotificationPermission(
        val pendingStart: PendingProtocolStart,
    ) : FieldMapEvent

    data class OpenObservationManager(
        val observationId: String,
    ) : FieldMapEvent

    data class KeepScreenOnChanged(
        val keepOn: Boolean,
    ) : FieldMapEvent
}
