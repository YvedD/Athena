package be.npmiddenkust.athena.feature.observations.manager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.number
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class ObservationManagerViewModel(
    private val mode: ObservationRecordMode,
    private val recordId: String,
    private val surveyDao: SurveyDao,
    private val fieldVisitRepository: FieldSurveyVisitRepository,
    private val observationBatchRepository: ObservationBatchRepository,
    private val stationVisitRepository: StationVisitRepository,
    private val onProjectDataChanged: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ObservationManagerUiState(
            mode = mode,
            recordId = recordId,
            headerTitle = if (mode == ObservationRecordMode.OBSERVATION) {
                "Waarneming beheren"
            } else {
                "Standplaatsbezoek beheren"
            },
        ),
    )
    val uiState: StateFlow<ObservationManagerUiState> = _uiState.asStateFlow()

    private val _events = Channel<ObservationManagerUiEvent>(Channel.BUFFERED)
    val events: Flow<ObservationManagerUiEvent> = _events.receiveAsFlow()

    private var loadedObservation: ObservationEntity? = null
    private var loadedStationVisit: StationVisitEntity? = null
    private var existingRoundDatesByRound: Map<Int, List<String>> = emptyMap()
    private var simultaneousGroupSize: Int = 0
    private var loadedPartnersSurveyDate: String = ""

    init {
        loadRecord()
    }

    fun reloadAfterReposition() = loadRecord(showRepositionToast = true)

    fun loadRecord(showRepositionToast: Boolean = false) {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                when (mode) {
                    ObservationRecordMode.OBSERVATION -> loadObservation()
                    ObservationRecordMode.STATION_VISIT -> loadStationVisit()
                }
                if (showRepositionToast) {
                    _events.send(ObservationManagerUiEvent.ShowMessage("Kaartlocatie(s) bijgewerkt"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _events.send(ObservationManagerUiEvent.ShowMessage("Record niet gevonden in de database.", isLong = true))
                _events.send(ObservationManagerUiEvent.CloseWithResult(false))
            }
        }
    }

    private suspend fun loadObservation() {
        val loaded = withContext(Dispatchers.IO) {
            val obs = surveyDao.findObservation(recordId) ?: return@withContext null
            val refMillis = obs.observedAtMillis.takeIf { it > 0L }
                ?: obs.createdAtMillis.takeIf { it > 0L }
                ?: Clock.System.now().toEpochMilliseconds()
            val surveyYear = SurveyNightClock.surveyNightYear(refMillis)
            val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
            val utm = obs.stationUtmCode.ifBlank { obs.utmCode }
            val sameVisitObs = obs.visitId?.takeIf(String::isNotBlank)
                ?.let { surveyDao.getObservationsForVisit(it) }.orEmpty()
            val sameGroupObs = obs.simultaneousGroupId.takeIf(String::isNotBlank)
                ?.let { surveyDao.getObservationsInSimultaneousGroup(it) }.orEmpty()
            val related = (sameVisitObs + sameGroupObs)
                .filter { it.id != obs.id }
                .distinctBy { it.id }
                .sortedWith(compareBy({ it.observationCode }, { it.createdAtMillis }))
            val candidates = observationBatchRepository.recentNightObservations(surveyDate, excludeObservationId = obs.id)
            val roundDates = if (utm.isNotBlank()) {
                fieldVisitRepository.existingRoundDatesForUtm(surveyYear, utm, excludeObservationId = obs.id)
            } else emptyMap()
            LoadedObsData(obs, related, candidates, roundDates, sameGroupObs.size, surveyDate)
        } ?: run {
            _events.send(ObservationManagerUiEvent.ShowMessage("Record niet gevonden in de database.", isLong = true))
            _events.send(ObservationManagerUiEvent.CloseWithResult(false))
            return
        }

        val obs = loaded.observation
        loadedObservation = obs
        loadedStationVisit = null
        existingRoundDatesByRound = loaded.roundDates
        simultaneousGroupSize = loaded.simultaneousGroupSize
        loadedPartnersSurveyDate = loaded.surveyDate

        val ldt = ObservationManagerHelpers.resolveInitialDateTime(
            obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis,
            obs.observationTime,
        )
        val speciesPair = resolveSpeciesUi(obs.species)
        val preCheckedIds = if (obs.simultaneousGroupId.isNotBlank()) {
            loaded.candidates.filter { it.simultaneousGroupId == obs.simultaneousGroupId }.mapTo(HashSet()) { it.id }
        } else emptySet()

        _uiState.update { state ->
            recompute(
                state.copy(
                    isLoading = false,
                    hasUnsavedChanges = false,
                    observationCode = obs.observationCode,
                    year = ldt.year,
                    month = ldt.month.number,
                    day = ldt.day,
                    hour = ldt.hour,
                    minute = ldt.minute,
                    selectedRound = obs.roundNumber.takeIf { it in 1..3 } ?: 0,
                    selectedSpeciesChip = speciesPair.first,
                    customSpecies = speciesPair.second,
                    behaviorCode = resolveBehaviorUi(obs.behaviorType, obs.observationType),
                    individualCount = obs.individualCount.coerceIn(1, ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT),
                    triggerPhaseCode = obs.triggerPhase.trim(),
                    triggerPhaseOptions = buildTriggerOptions(obs.triggerPhase),
                    responseLatencyText = if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else "",
                    hasTargetLocation = obs.hasCoordinates,
                    owlLatText = if (obs.hasCoordinates) ObservationManagerHelpers.formatDecimal(obs.latitude, 6) else "",
                    owlLonText = if (obs.hasCoordinates) ObservationManagerHelpers.formatDecimal(obs.longitude, 6) else "",
                    stationLatText = if (obs.hasObserverCoordinates) ObservationManagerHelpers.formatDecimal(obs.observerLatitude, 6) else "",
                    stationLonText = if (obs.hasObserverCoordinates) ObservationManagerHelpers.formatDecimal(obs.observerLongitude, 6) else "",
                    relatedOwls = loaded.related.map { other ->
                        RelatedOwlItem(other.id, "Ex. ${other.observationCode.ifBlank { "?" }} (${other.species.ifBlank { "Steenuil" }})")
                    },
                    isSimultaneousChecked = obs.simultaneous || preCheckedIds.isNotEmpty(),
                    simultaneousPartners = loaded.candidates.map { partner ->
                        SimultaneousPartnerItem(
                            id = partner.id,
                            label = "Ex. ${partner.observationCode.ifBlank { "?" }} · ${partner.observationTime.ifBlank { "--:--" }} (${partner.species.ifBlank { "Steenuil" }})",
                            isSelected = partner.id in preCheckedIds,
                        )
                    },
                    temperatureC = obs.temperatureC,
                    precipitation = obs.precipitation,
                    cloudCover = obs.cloudCover,
                    moonPhase = obs.moonPhase,
                    wind = obs.wind,
                    windBeaufortText = if (obs.windBeaufort in 0..12) obs.windBeaufort.toString() else "",
                    windSpeedText = if (obs.windSpeedMs >= 0.0) ObservationManagerHelpers.formatDecimal(obs.windSpeedMs, 1) else "",
                    notes = obs.notes,
                ),
            )
        }
    }

    private suspend fun loadStationVisit() {
        val loaded = withContext(Dispatchers.IO) {
            val visit = surveyDao.findStationVisit(recordId) ?: return@withContext null
            val roundDates = if (visit.utmCode.isNotBlank()) {
                fieldVisitRepository.existingRoundDatesForUtm(visit.surveyYear, visit.utmCode, excludeStationVisitId = visit.id)
            } else emptyMap()
            visit to roundDates
        } ?: run {
            _events.send(ObservationManagerUiEvent.ShowMessage("Record niet gevonden in de database.", isLong = true))
            _events.send(ObservationManagerUiEvent.CloseWithResult(false))
            return
        }

        val visit = loaded.first
        loadedObservation = null
        loadedStationVisit = visit
        existingRoundDatesByRound = loaded.second
        simultaneousGroupSize = 0

        val ldt = ObservationManagerHelpers.resolveInitialDateTime(
            visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis,
            "",
        )
        val hasCoords = visit.latitude != 0.0 || visit.longitude != 0.0
        val outcomeCode = ObservationBehaviorCodes.stationOutcomeOptions
            .firstOrNull { it.code.equals(visit.outcome.trim(), ignoreCase = true) }?.code
            ?: StationVisitEntity.OUTCOME_NO_RESPONSE

        _uiState.update { state ->
            recompute(
                state.copy(
                    isLoading = false,
                    hasUnsavedChanges = false,
                    stationOutcomeCode = outcomeCode,
                    playbackDurationText = if (visit.playbackDurationSeconds > 0) visit.playbackDurationSeconds.toString() else "",
                    year = ldt.year,
                    month = ldt.month.number,
                    day = ldt.day,
                    hour = ldt.hour,
                    minute = ldt.minute,
                    selectedRound = visit.roundNumber.takeIf { it in 1..3 } ?: 0,
                    stationLatText = if (hasCoords) ObservationManagerHelpers.formatDecimal(visit.latitude, 6) else "",
                    stationLonText = if (hasCoords) ObservationManagerHelpers.formatDecimal(visit.longitude, 6) else "",
                    temperatureC = visit.temperatureC,
                    precipitation = visit.precipitation,
                    cloudCover = visit.cloudCover,
                    moonPhase = visit.moonPhase,
                    wind = visit.wind,
                    windBeaufortText = if (visit.windBeaufort in 0..12) visit.windBeaufort.toString() else "",
                    windSpeedText = if (visit.windSpeedMs >= 0.0) ObservationManagerHelpers.formatDecimal(visit.windSpeedMs, 1) else "",
                    notes = visit.notes,
                ),
            )
        }
    }

    fun onObservationCodeChanged(value: String) = updateDirty { copy(observationCode = value) }
    fun onStationOutcomeSelected(code: String) = updateDirty { copy(stationOutcomeCode = code) }
    fun onPlaybackDurationChanged(value: String) = updateDirty { copy(playbackDurationText = value, playbackDurationError = null) }
    fun onRoundSelected(round: Int) = updateDirty { copy(selectedRound = round) }
    fun onSpeciesChipSelected(chipKey: String) = updateDirty { copy(selectedSpeciesChip = chipKey, customSpeciesError = null) }
    fun onCustomSpeciesChanged(value: String) = updateDirty { copy(customSpecies = value, customSpeciesError = null) }
    fun onBehaviorSelected(code: String) = updateDirty { copy(behaviorCode = code) }
    fun onCountDelta(delta: Int) = updateDirty {
        copy(individualCount = (individualCount + delta).coerceIn(1, ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT))
    }
    fun onTriggerPhaseSelected(code: String) = updateDirty { copy(triggerPhaseCode = code) }
    fun onResponseLatencyChanged(value: String) = updateDirty { copy(responseLatencyText = value, responseLatencyError = null) }
    fun onHasTargetLocationChanged(checked: Boolean) = updateDirty {
        copy(hasTargetLocation = checked, isManualOwlCoordsExpanded = if (checked) isManualOwlCoordsExpanded else false, owlCoordError = null)
    }
    fun onToggleManualOwlCoords() = _uiState.update { it.copy(isManualOwlCoordsExpanded = !it.isManualOwlCoordsExpanded) }
    fun onToggleManualStationCoords() = _uiState.update { it.copy(isManualStationCoordsExpanded = !it.isManualStationCoordsExpanded) }
    fun onOwlLatChanged(value: String) = updateDirty { copy(owlLatText = value, owlCoordError = null) }
    fun onOwlLonChanged(value: String) = updateDirty { copy(owlLonText = value, owlCoordError = null) }
    fun onStationLatChanged(value: String) = updateDirty { copy(stationLatText = value, stationCoordError = null) }
    fun onStationLonChanged(value: String) = updateDirty { copy(stationLonText = value, stationCoordError = null) }
    fun onSimultaneousCheckedChanged(checked: Boolean) = updateDirty {
        copy(
            isSimultaneousChecked = checked,
            simultaneousPartners = if (!checked) simultaneousPartners.map { it.copy(isSelected = false) } else simultaneousPartners,
        )
    }
    fun onSimultaneousPartnerToggled(partnerId: String) = updateDirty {
        val updated = simultaneousPartners.map { if (it.id == partnerId) it.copy(isSelected = !it.isSelected) else it }
        copy(simultaneousPartners = updated, isSimultaneousChecked = if (updated.any { it.isSelected }) true else isSimultaneousChecked)
    }
    fun onTemperatureChanged(value: String) = updateDirty { copy(temperatureC = value) }
    fun onPrecipitationChanged(value: String) = updateDirty { copy(precipitation = value) }
    fun onCloudCoverChanged(value: String) = updateDirty { copy(cloudCover = value) }
    fun onMoonPhaseChanged(value: String) = updateDirty { copy(moonPhase = value) }
    fun onWindChanged(value: String) = updateDirty { copy(wind = value) }
    fun onWindBeaufortChanged(value: String) = updateDirty { copy(windBeaufortText = value, windBeaufortError = null) }
    fun onWindSpeedChanged(value: String) = updateDirty { copy(windSpeedText = value, windSpeedError = null) }
    fun onNotesChanged(value: String) = updateDirty { copy(notes = value) }

    fun onOpenDatePicker() = _uiState.update { it.copy(showDatePicker = true) }
    fun onDismissDatePicker() = _uiState.update { it.copy(showDatePicker = false) }
    fun onDatePicked(year: Int, month: Int, day: Int) {
        _uiState.update { recompute(it.copy(year = year, month = month, day = day, showDatePicker = false, hasUnsavedChanges = true)) }
        refreshNightContextIfNeeded()
    }
    fun onOpenTimePicker() = _uiState.update { it.copy(showTimePicker = true) }
    fun onDismissTimePicker() = _uiState.update { it.copy(showTimePicker = false) }
    fun onTimePicked(hour: Int, minute: Int) {
        _uiState.update { recompute(it.copy(hour = hour, minute = minute, showTimePicker = false, hasUnsavedChanges = true)) }
        refreshNightContextIfNeeded()
    }

    fun onRelatedOwlClicked(observationId: String) {
        viewModelScope.launch { _events.send(ObservationManagerUiEvent.OpenRelatedObservation(observationId)) }
    }

    fun onBackRequested() {
        val state = _uiState.value
        if (state.isSavingOrDeleting) return
        if (state.hasUnsavedChanges) _uiState.update { it.copy(confirmDialog = ManagerConfirmDialogState.DiscardChanges) }
        else viewModelScope.launch { _events.send(ObservationManagerUiEvent.CloseWithResult(false)) }
    }

    fun onRepositionMapClicked(targetMode: RepositionMapMode) {
        val state = _uiState.value
        if (state.isSavingOrDeleting) return
        if (state.hasUnsavedChanges) _uiState.update { it.copy(confirmDialog = ManagerConfirmDialogState.UnsavedBeforeMap(targetMode)) }
        else viewModelScope.launch { _events.send(ObservationManagerUiEvent.OpenRepositionMap(targetMode, recordId)) }
    }

    fun onDeleteClicked() {
        if (_uiState.value.isSavingOrDeleting) return
        val dialog = when (mode) {
            ObservationRecordMode.OBSERVATION -> {
                val obs = loadedObservation ?: return
                val inGroup = obs.simultaneous || obs.simultaneousGroupId.isNotBlank() || simultaneousGroupSize > 1
                ManagerConfirmDialogState.DeleteRecord(
                    title = "Waarneming verwijderen?",
                    message = if (inGroup) {
                        "Deze waarneming maakt deel uit van een simultane groep. Bij verwijderen worden de gekoppelde simultaanlijnen automatisch herberekend. Doorgaan?"
                    } else "Weet je zeker dat je deze waarneming definitief wilt verwijderen?",
                )
            }
            ObservationRecordMode.STATION_VISIT -> ManagerConfirmDialogState.DeleteRecord(
                title = "Standplaatsbezoek verwijderen?",
                message = "Weet je zeker dat je dit standplaatsbezoek definitief wilt verwijderen?",
            )
        }
        _uiState.update { it.copy(confirmDialog = dialog) }
    }

    fun onDismissConfirmDialog() = _uiState.update { it.copy(confirmDialog = null) }

    fun onConfirmDialogAccepted() {
        val dialog = _uiState.value.confirmDialog ?: return
        _uiState.update { it.copy(confirmDialog = null) }
        when (dialog) {
            ManagerConfirmDialogState.DiscardChanges -> viewModelScope.launch { _events.send(ObservationManagerUiEvent.CloseWithResult(false)) }
            is ManagerConfirmDialogState.UnsavedBeforeMap -> saveCurrentRecord(dialog.mode)
            is ManagerConfirmDialogState.DeleteRecord -> performDelete()
        }
    }

    fun onSaveClicked() = saveCurrentRecord(null)

    private fun saveCurrentRecord(afterSaveRepositionMode: RepositionMapMode?) {
        val state = _uiState.value
        if (state.isSavingOrDeleting) return
        val common = when (val res = ObservationManagerValidator.validateCommonWindAndRound(state)) {
            is ValidationResult.Invalid -> {
                _uiState.value = res.updatedState
                res.toastMessage?.let { msg -> viewModelScope.launch { _events.send(ObservationManagerUiEvent.ShowMessage(msg)) } }
                return
            }
            is ValidationResult.Valid -> res.value
        }

        when (mode) {
            ObservationRecordMode.OBSERVATION -> {
                val original = loadedObservation ?: return
                when (val res = ObservationManagerValidator.validateObservation(state, original, common.first, common.second)) {
                    is ValidationResult.Invalid -> _uiState.value = res.updatedState
                    is ValidationResult.Valid -> executeSave(afterSaveRepositionMode) {
                        observationBatchRepository.updateObservation(res.value.edited, res.value.linkedIds)
                        loadedObservation = res.value.edited
                    }
                }
            }
            ObservationRecordMode.STATION_VISIT -> {
                val original = loadedStationVisit ?: return
                when (val res = ObservationManagerValidator.validateStationVisit(state, original, common.first, common.second)) {
                    is ValidationResult.Invalid -> _uiState.value = res.updatedState
                    is ValidationResult.Valid -> executeSave(afterSaveRepositionMode) {
                        stationVisitRepository.updateStationVisit(res.value)
                        loadedStationVisit = res.value
                    }
                }
            }
        }
    }

    private fun executeSave(afterSaveRepositionMode: RepositionMapMode?, block: suspend () -> Unit) {
        _uiState.update { it.copy(isSavingOrDeleting = true, progressMessage = "Wijzigingen opslaan…") }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
                onProjectDataChanged()
                _uiState.update { it.copy(isSavingOrDeleting = false, progressMessage = null, hasUnsavedChanges = false) }
                _events.send(ObservationManagerUiEvent.ShowMessage("Wijzigingen opgeslagen"))
                if (afterSaveRepositionMode != null) {
                    _events.send(ObservationManagerUiEvent.OpenRepositionMap(afterSaveRepositionMode, recordId))
                } else {
                    _events.send(ObservationManagerUiEvent.CloseWithResult(true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSavingOrDeleting = false, progressMessage = null) }
                _events.send(ObservationManagerUiEvent.ShowMessage(e.message?.takeIf(String::isNotBlank) ?: "Opslaan mislukt. Controleer de ingevoerde waarden.", isLong = true))
            }
        }
    }

    private fun performDelete() {
        val progressMsg = if (mode == ObservationRecordMode.OBSERVATION) "Waarneming verwijderen…" else "Standplaatsbezoek verwijderen…"
        _uiState.update { it.copy(isSavingOrDeleting = true, progressMessage = progressMsg) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val deleted = when (mode) {
                        ObservationRecordMode.OBSERVATION -> observationBatchRepository.deleteObservationSafely(recordId)
                        ObservationRecordMode.STATION_VISIT -> stationVisitRepository.deleteStationVisit(recordId)
                    }
                    check(deleted) { "Record bestaat niet meer ($recordId)" }
                }
                onProjectDataChanged()
                _uiState.update { it.copy(isSavingOrDeleting = false, progressMessage = null, hasUnsavedChanges = false) }
                _events.send(ObservationManagerUiEvent.ShowMessage("Record verwijderd"))
                _events.send(ObservationManagerUiEvent.CloseWithResult(true))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isSavingOrDeleting = false, progressMessage = null) }
                val errMsg = if (mode == ObservationRecordMode.OBSERVATION) "Waarneming verwijderen mislukt." else "Standplaatsbezoek verwijderen mislukt."
                _events.send(ObservationManagerUiEvent.ShowMessage(errMsg, isLong = true))
            }
        }
    }

    private fun refreshNightContextIfNeeded() {
        val state = _uiState.value
        val epochMillis = ObservationManagerHelpers.toEpochMillis(state.year, state.month, state.day, state.hour, state.minute)
        val newSurveyDate = SurveyNightClock.surveyNightDate(epochMillis)
        val newSurveyYear = SurveyNightClock.surveyNightYear(epochMillis)
        val utm = ObservationManagerValidator.activeUtmCode(state, loadedObservation, loadedStationVisit)

        viewModelScope.launch {
            try {
                val reloadCandidates = mode == ObservationRecordMode.OBSERVATION && newSurveyDate != loadedPartnersSurveyDate
                val result = withContext(Dispatchers.IO) {
                    val c = if (reloadCandidates) observationBatchRepository.recentNightObservations(newSurveyDate, excludeObservationId = loadedObservation?.id) else null
                    val dates = if (utm.isNotBlank()) {
                        fieldVisitRepository.existingRoundDatesForUtm(newSurveyYear, utm, loadedObservation?.id, loadedStationVisit?.id)
                    } else emptyMap()
                    c to dates
                }
                existingRoundDatesByRound = result.second
                _uiState.update { current ->
                    val updatedPartners = result.first?.let { candidates ->
                        loadedPartnersSurveyDate = newSurveyDate
                        val checkedIds = current.simultaneousPartners.filter { it.isSelected }.mapTo(HashSet()) { it.id }
                        candidates.map { partner ->
                            SimultaneousPartnerItem(
                                id = partner.id,
                                label = "Ex. ${partner.observationCode.ifBlank { "?" }} · ${partner.observationTime.ifBlank { "--:--" }} (${partner.species.ifBlank { "Steenuil" }})",
                                isSelected = partner.id in checkedIds,
                            )
                        }
                    } ?: current.simultaneousPartners
                    recompute(current.copy(simultaneousPartners = updatedPartners))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun updateDirty(transform: ObservationManagerUiState.() -> ObservationManagerUiState) {
        _uiState.update { current -> recompute(current.transform().copy(hasUnsavedChanges = true)) }
    }

    private fun recompute(state: ObservationManagerUiState): ObservationManagerUiState =
        ObservationManagerValidator.recomputeDerived(state, loadedObservation, loadedStationVisit, existingRoundDatesByRound)

    private fun resolveSpeciesUi(rawSpecies: String): Pair<String, String> {
        val trimmed = rawSpecies.trim().ifBlank { ObservationBehaviorCodes.presetSpecies.first() }
        val match = ObservationBehaviorCodes.presetSpecies.firstOrNull { it.equals(trimmed, ignoreCase = true) }
        return if (match != null) match to "" else ObservationBehaviorCodes.SPECIES_OTHER_KEY to trimmed
    }

    private fun resolveBehaviorUi(behaviorType: String, observationType: String): String = when {
        behaviorType.equals(ObservationBehaviorCodes.DUET_PAIR, ignoreCase = true) -> ObservationBehaviorCodes.DUET_PAIR
        behaviorType.equals(ObservationBehaviorCodes.ALARM_CONTACT, ignoreCase = true) -> ObservationBehaviorCodes.ALARM_CONTACT
        behaviorType.equals(ObservationBehaviorCodes.SIGHT, ignoreCase = true) ||
            (behaviorType.isBlank() && observationType.equals("Zicht", ignoreCase = true)) -> ObservationBehaviorCodes.SIGHT
        else -> ObservationBehaviorCodes.TERRITORIAL_CALL
    }

    private fun buildTriggerOptions(savedTrigger: String): List<ManagerSpinnerOption> {
        val trimmed = savedTrigger.trim()
        val base = ObservationBehaviorCodes.defaultTriggerPhaseOptions
        return if (trimmed.isNotBlank() && base.none { it.code.equals(trimmed, ignoreCase = true) }) {
            base + ManagerSpinnerOption(trimmed, ObservationBehaviorCodes.formatTriggerPhaseLabel(trimmed))
        } else base
    }

    private data class LoadedObsData(
        val observation: ObservationEntity,
        val related: List<ObservationEntity>,
        val candidates: List<ObservationEntity>,
        val roundDates: Map<Int, List<String>>,
        val simultaneousGroupSize: Int,
        val surveyDate: String,
    )
}
