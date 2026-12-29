package be.npmiddenkust.athena.feature.observations.manager

import be.npmiddenkust.athena.ProtocolConstants
import be.npmiddenkust.athena.data.StationVisitEntity

enum class ObservationRecordMode {
    OBSERVATION,
    STATION_VISIT,
}

enum class RepositionMapMode {
    OWLS,
    STATION_FOR_OBSERVATION,
    STATION_FOR_VISIT,
}

object ObservationBehaviorCodes {
    const val TERRITORIAL_CALL = "TERRITORIAL_CALL"
    const val DUET_PAIR = "DUET_PAIR"
    const val ALARM_CONTACT = "ALARM_CONTACT"
    const val SIGHT = "SIGHT"

    const val SPECIES_OTHER_KEY = "__OTHER__"
    const val MAX_INDIVIDUAL_COUNT = 20

    val presetSpecies: List<String> = listOf(
        "Steenuil",
        "Bosuil",
        "Kerkuil",
        "Ransuil",
        "Velduil",
    )

    val behaviorOptions: List<BehaviorOption> = listOf(
        BehaviorOption(TERRITORIAL_CALL, "Territoriumroep (♂)", "Roepend"),
        BehaviorOption(DUET_PAIR, "Duet / paar (♂+♀)", "Roepend"),
        BehaviorOption(ALARM_CONTACT, "Alarm / contact", "Roepend"),
        BehaviorOption(SIGHT, "Zicht", "Zicht"),
    )

    val defaultTriggerPhaseOptions: List<ManagerSpinnerOption> = listOf(
        ManagerSpinnerOption("", "Niet opgegeven / handmatig"),
        ManagerSpinnerOption(ProtocolConstants.TRIGGER_PLAYBACK, "Tijdens geluidssessie"),
        ManagerSpinnerOption(ProtocolConstants.TRIGGER_POST_LISTEN, "Tijdens 5 min naluisteren"),
        ManagerSpinnerOption(ProtocolConstants.TRIGGER_SPONTANEOUS, "Spontaan (zonder afspelen)"),
    )

    val stationOutcomeOptions: List<ManagerSpinnerOption> = listOf(
        ManagerSpinnerOption(StationVisitEntity.OUTCOME_OBSERVATION, "Waarneming gedaan"),
        ManagerSpinnerOption(StationVisitEntity.OUTCOME_NO_RESPONSE, "Geen reactie (nulwaarneming)"),
        ManagerSpinnerOption(StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL, "Afgebroken (Bosuil)"),
        ManagerSpinnerOption(StationVisitEntity.OUTCOME_ABORTED_WEATHER, "Afgebroken (Weer)"),
        ManagerSpinnerOption(StationVisitEntity.OUTCOME_IN_PROGRESS, "Bezoek bezig"),
    )

    fun formatTriggerPhaseLabel(code: String): String = when (code.trim().uppercase()) {
        ProtocolConstants.TRIGGER_PLAYBACK -> "Tijdens geluidssessie"
        ProtocolConstants.TRIGGER_SPONTANEOUS -> "Spontaan (zonder afspelen)"
        ProtocolConstants.TRIGGER_POST_LISTEN -> "Tijdens 5 min naluisteren"
        ProtocolConstants.TRIGGER_SESSION_1 -> "Sessie 1"
        ProtocolConstants.TRIGGER_INTERVAL_1 -> "Pauze 1"
        ProtocolConstants.TRIGGER_SESSION_2 -> "Sessie 2"
        ProtocolConstants.TRIGGER_INTERVAL_2 -> "Pauze 2"
        ProtocolConstants.TRIGGER_SESSION_3 -> "Sessie 3"
        "" -> "Niet opgegeven / handmatig"
        else -> code.trim()
    }
}

data class BehaviorOption(
    val code: String,
    val label: String,
    val observationType: String,
)

data class ManagerSpinnerOption(
    val code: String,
    val label: String,
)

data class RelatedOwlItem(
    val id: String,
    val label: String,
)

data class SimultaneousPartnerItem(
    val id: String,
    val label: String,
    val isSelected: Boolean,
)

sealed interface ManagerConfirmDialogState {
    data object DiscardChanges : ManagerConfirmDialogState

    data class UnsavedBeforeMap(
        val mode: RepositionMapMode,
    ) : ManagerConfirmDialogState

    data class DeleteRecord(
        val title: String,
        val message: String,
    ) : ManagerConfirmDialogState
}

data class ObservationManagerUiState(
    val mode: ObservationRecordMode = ObservationRecordMode.OBSERVATION,
    val recordId: String = "",
    val isLoading: Boolean = true,
    val isSavingOrDeleting: Boolean = false,
    val progressMessage: String? = null,
    val hasUnsavedChanges: Boolean = false,

    // Header
    val headerTitle: String = "Record beheren",
    val headerSubtitle: String = "",
    val headerBadgeText: String = "",

    // Sectie 1: Identiteit, datum/tijd, ronde
    val observationCode: String = "",
    val stationOutcomeCode: String = StationVisitEntity.OUTCOME_NO_RESPONSE,
    val stationOutcomeOptions: List<ManagerSpinnerOption> = ObservationBehaviorCodes.stationOutcomeOptions,
    val playbackDurationText: String = "",
    val playbackDurationError: String? = null,
    val year: Int = 2026,
    val month: Int = 1,
    val day: Int = 1,
    val hour: Int = 21,
    val minute: Int = 0,
    val formattedDateButton: String = "Datum: --/--/----",
    val formattedTimeButton: String = "Tijd: --:--",
    val selectedRound: Int = 0,
    val roundStatusOk: Boolean = false,
    val roundStatusHint: String = "Kies eerst een telronde (Ronde 1, 2 of 3)",
    val roundProtocolWarning: String? = null,

    // Sectie 2: Soort, aantal, gedrag, reactiefase, latentietijd
    val selectedSpeciesChip: String = ObservationBehaviorCodes.presetSpecies.first(),
    val customSpecies: String = "",
    val customSpeciesError: String? = null,
    val behaviorCode: String = ObservationBehaviorCodes.TERRITORIAL_CALL,
    val individualCount: Int = 1,
    val triggerPhaseCode: String = "",
    val triggerPhaseOptions: List<ManagerSpinnerOption> = ObservationBehaviorCodes.defaultTriggerPhaseOptions,
    val responseLatencyText: String = "",
    val responseLatencyError: String? = null,

    // Sectie 3: Locaties
    val hasTargetLocation: Boolean = false,
    val owlLatText: String = "",
    val owlLonText: String = "",
    val owlLocationSummary: String = "",
    val owlCoordError: String? = null,
    val isManualOwlCoordsExpanded: Boolean = false,
    val stationLatText: String = "",
    val stationLonText: String = "",
    val stationLocationSummary: String = "",
    val stationCoordError: String? = null,
    val isManualStationCoordsExpanded: Boolean = false,
    val relatedOwls: List<RelatedOwlItem> = emptyList(),

    // Sectie 4: Simultane waarnemingen
    val isSimultaneousChecked: Boolean = false,
    val simultaneousPartners: List<SimultaneousPartnerItem> = emptyList(),

    // Sectie 5: Weer & opmerkingen
    val temperatureC: String = "",
    val precipitation: String = "",
    val cloudCover: String = "",
    val moonPhase: String = "",
    val wind: String = "",
    val windBeaufortText: String = "",
    val windBeaufortError: String? = null,
    val windSpeedText: String = "",
    val windSpeedError: String? = null,
    val notes: String = "",

    // Dialogen
    val confirmDialog: ManagerConfirmDialogState? = null,
    val showDatePicker: Boolean = false,
    val showTimePicker: Boolean = false,
)

sealed interface ObservationManagerUiEvent {
    data class ShowMessage(val message: String, val isLong: Boolean = false) : ObservationManagerUiEvent
    data class CloseWithResult(val changed: Boolean) : ObservationManagerUiEvent
    data class OpenRepositionMap(val mode: RepositionMapMode, val recordId: String) : ObservationManagerUiEvent
    data class OpenRelatedObservation(val observationId: String) : ObservationManagerUiEvent
}
