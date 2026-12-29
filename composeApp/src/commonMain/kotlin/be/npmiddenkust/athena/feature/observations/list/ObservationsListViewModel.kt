package be.npmiddenkust.athena.feature.observations.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.SurveyExportCoordinator
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.SurveyExportResult
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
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

/**
 * Multiplatform ViewModel voor `ObservationsListScreen`:
 * - Laadt waarnemingen (`createdAtMillis DESC`) en standplaatsbezoeken (`maxOf(startedAtMillis, createdAtMillis) DESC`)
 * - Reageert live op `ObservationDataEvents.dataVersion`
 * - Filtert op type (waarnemingen vs nulwaarnemingen/standplaatsen), jaar, telronde, UTM-hok en vrije zoektekst
 * - Orkestreert CSV/GeoJSON-export en veilige verwijdering (incl. herberekening `simultaneous_links`).
 */
class ObservationsListViewModel(
    private val surveyDao: SurveyDao,
    private val observationBatchRepository: ObservationBatchRepository,
    private val exportCoordinator: SurveyExportCoordinator,
    private val onProjectDataChanged: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(ObservationsListUiState())
    val uiState: StateFlow<ObservationsListUiState> = _uiState.asStateFlow()

    private val _events = Channel<ObservationsListUiEvent>(Channel.BUFFERED)
    val events: Flow<ObservationsListUiEvent> = _events.receiveAsFlow()

    private var allObservations: List<ObservationEntity> = emptyList()
    private var allStationVisits: List<StationVisitEntity> = emptyList()
    private var lastLoadedDataVersion: Long = -1L

    init {
        observeDataChanges()
    }

    private fun observeDataChanges() {
        viewModelScope.launch {
            ObservationDataEvents.dataVersion.collect { version ->
                if (version != lastLoadedDataVersion) {
                    loadRecordsInternal()
                }
            }
        }
    }

    fun refreshIfChanged() {
        if (ObservationDataEvents.dataVersion.value != lastLoadedDataVersion) {
            reload()
        }
    }

    fun reload() {
        viewModelScope.launch {
            loadRecordsInternal()
        }
    }

    private data class LoadedRecordsSnapshot(
        val version: Long,
        val observations: List<ObservationEntity>,
        val stationVisits: List<StationVisitEntity>,
    )

    private suspend fun loadRecordsInternal() {
        try {
            val snapshot = withContext(Dispatchers.IO) {
                val version = ObservationDataEvents.dataVersion.value
                val obs = surveyDao.getAllObservations()
                val visits = surveyDao.getAllStationVisits()
                    .sortedByDescending { maxOf(it.startedAtMillis, it.createdAtMillis) }
                LoadedRecordsSnapshot(version, obs, visits)
            }
            lastLoadedDataVersion = snapshot.version
            allObservations = snapshot.observations
            allStationVisits = snapshot.stationVisits
            recomputeFilteredState()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            lastLoadedDataVersion = -1L
            _uiState.update {
                it.copy(
                    isLoading = false,
                    items = emptyList(),
                    emptyStateMessage = ObservationsListStrings.LOAD_FAILED,
                )
            }
        }
    }

    // --- Filters & Zoekopdracht ---

    fun onFilterModeSelected(mode: ObservationRecordFilterMode) {
        if (_uiState.value.filterMode == mode) return
        _uiState.update { it.copy(filterMode = mode) }
        recomputeFilteredState()
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeFilteredState()
    }

    fun onYearFilterSelected(year: Int?) {
        _uiState.update { it.copy(selectedYear = year) }
        recomputeFilteredState()
    }

    fun onRoundFilterSelected(round: Int?) {
        _uiState.update { it.copy(selectedRound = round) }
        recomputeFilteredState()
    }

    fun onUtmBlockFilterSelected(utmBlock: String?) {
        _uiState.update { it.copy(selectedUtmBlock = utmBlock) }
        recomputeFilteredState()
    }

    fun onClearAllFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                selectedYear = null,
                selectedRound = null,
                selectedUtmBlock = null,
            )
        }
        recomputeFilteredState()
    }

    private fun recomputeFilteredState() {
        val current = _uiState.value
        val availableYears = buildAvailableYears()
        val availableUtms = buildAvailableUtmBlocks()
        val effectiveYear = current.selectedYear?.takeIf { it in availableYears }
        val effectiveUtm = current.selectedUtmBlock?.takeIf { it in availableUtms }
        val normalizedQuery = current.searchQuery.trim().lowercase()

        when (current.filterMode) {
            ObservationRecordFilterMode.OBSERVATIONS -> {
                val filtered = allObservations.filter { obs ->
                    (effectiveYear == null || resolveObservationYear(obs) == effectiveYear) &&
                        (current.selectedRound == null || obs.roundNumber == current.selectedRound) &&
                        (effectiveUtm == null || matchesObservationUtm(obs, effectiveUtm)) &&
                        (normalizedQuery.isEmpty() || matchesObservationQuery(obs, normalizedQuery))
                }
                val emptyMessage = when {
                    allObservations.isEmpty() -> ObservationsListStrings.OBSERVATIONS_EMPTY
                    filtered.isEmpty() -> ObservationsListStrings.SEARCH_EMPTY
                    else -> null
                }
                val uiItems = filtered.map { obs ->
                    ObservationListItemUi(
                        id = obs.id,
                        isStationVisit = false,
                        detailText = ObservationsListStrings.formatObservationDetail(obs),
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        availableYears = availableYears,
                        selectedYear = effectiveYear,
                        availableUtmBlocks = availableUtms,
                        selectedUtmBlock = effectiveUtm,
                        items = uiItems,
                        emptyStateMessage = emptyMessage,
                    )
                }
            }

            ObservationRecordFilterMode.STATION_VISITS -> {
                val filtered = allStationVisits.filter { visit ->
                    (effectiveYear == null || resolveStationVisitYear(visit) == effectiveYear) &&
                        (current.selectedRound == null || visit.roundNumber == current.selectedRound) &&
                        (effectiveUtm == null || normalizeUtm(visit.utmCode) == effectiveUtm) &&
                        (normalizedQuery.isEmpty() || matchesStationVisitQuery(visit, normalizedQuery))
                }
                val emptyMessage = when {
                    allStationVisits.isEmpty() -> ObservationsListStrings.STATION_VISITS_EMPTY
                    filtered.isEmpty() -> ObservationsListStrings.SEARCH_EMPTY
                    else -> null
                }
                val uiItems = filtered.map { visit ->
                    ObservationListItemUi(
                        id = visit.id,
                        isStationVisit = true,
                        detailText = ObservationsListStrings.formatStationVisitDetail(visit),
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        availableYears = availableYears,
                        selectedYear = effectiveYear,
                        availableUtmBlocks = availableUtms,
                        selectedUtmBlock = effectiveUtm,
                        items = uiItems,
                        emptyStateMessage = emptyMessage,
                    )
                }
            }
        }
    }

    private fun buildAvailableYears(): List<Int> {
        val years = LinkedHashSet<Int>()
        allObservations.forEach { obs ->
            resolveObservationYear(obs)?.let(years::add)
        }
        allStationVisits.forEach { visit ->
            resolveStationVisitYear(visit)?.let(years::add)
        }
        return years.sortedDescending()
    }

    private fun buildAvailableUtmBlocks(): List<String> {
        val blocks = LinkedHashSet<String>()
        allObservations.forEach { obs ->
            normalizeUtm(obs.stationUtmCode).takeIf(String::isNotEmpty)?.let(blocks::add)
            normalizeUtm(obs.utmCode).takeIf(String::isNotEmpty)?.let(blocks::add)
        }
        allStationVisits.forEach { visit ->
            normalizeUtm(visit.utmCode).takeIf(String::isNotEmpty)?.let(blocks::add)
        }
        return blocks.sorted()
    }

    private fun resolveObservationYear(obs: ObservationEntity): Int? {
        val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
        return if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else null
    }

    private fun resolveStationVisitYear(visit: StationVisitEntity): Int? {
        if (visit.surveyYear > 0) return visit.surveyYear
        val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
        return if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else null
    }

    private fun normalizeUtm(raw: String): String =
        FieldSurveyVisitRepository.normalizeUtmCode(raw)

    private fun matchesObservationUtm(obs: ObservationEntity, normalizedUtm: String): Boolean =
        normalizeUtm(obs.utmCode) == normalizedUtm ||
            normalizeUtm(obs.stationUtmCode) == normalizedUtm

    private fun matchesObservationQuery(
        observation: ObservationEntity,
        normalizedQuery: String,
    ): Boolean =
        observation.utmCode.lowercase().contains(normalizedQuery) ||
            observation.stationUtmCode.lowercase().contains(normalizedQuery) ||
            observation.species.lowercase().contains(normalizedQuery) ||
            observation.notes.lowercase().contains(normalizedQuery) ||
            observation.observationCode.lowercase().contains(normalizedQuery) ||
            observation.observationType.lowercase().contains(normalizedQuery)

    private fun matchesStationVisitQuery(
        visit: StationVisitEntity,
        normalizedQuery: String,
    ): Boolean {
        val outcomeLabel = ObservationsListStrings.formatStationOutcome(visit.outcome)
        return visit.utmCode.lowercase().contains(normalizedQuery) ||
            visit.quadrant.lowercase().contains(normalizedQuery) ||
            visit.notes.lowercase().contains(normalizedQuery) ||
            visit.surveyDate.lowercase().contains(normalizedQuery) ||
            visit.outcome.lowercase().contains(normalizedQuery) ||
            outcomeLabel.lowercase().contains(normalizedQuery)
    }

    // --- Navigatie & Beheer ---

    fun onOpenAdministrationClicked() {
        viewModelScope.launch {
            _events.send(ObservationsListUiEvent.OpenAdministration)
        }
    }

    fun onManageItemClicked(item: ObservationListItemUi) {
        viewModelScope.launch {
            if (item.isStationVisit) {
                _events.send(ObservationsListUiEvent.OpenStationVisitManager(item.id))
            } else {
                _events.send(ObservationsListUiEvent.OpenObservationManager(item.id))
            }
        }
    }

    // --- Export CSV / GeoJSON ---

    fun onExportClicked(format: SurveyExportFormat) {
        if (_uiState.value.isExporting) return
        val progressText = _uiState.value.progressForFormat(format)
        _uiState.update { it.copy(isExporting = true, progressMessage = progressText) }
        viewModelScope.launch {
            try {
                when (val result = exportCoordinator.export(format)) {
                    SurveyExportResult.Empty -> {
                        _events.send(
                            ObservationsListUiEvent.ShowMessage(ObservationsListStrings.EXPORT_EMPTY),
                        )
                    }

                    is SurveyExportResult.SavedToSaf -> {
                        val msg = when (format) {
                            SurveyExportFormat.CSV -> ObservationsListStrings.csvSavedToast(
                                displayPath = result.displayPath,
                                obsCount = result.observationCount,
                                nullVisitCount = result.nullVisitCount,
                            )

                            SurveyExportFormat.GEOJSON -> ObservationsListStrings.geoJsonSavedToast(
                                displayPath = result.displayPath,
                                featureCount = result.featureCount,
                            )
                        }
                        _events.send(ObservationsListUiEvent.ShowMessage(msg))
                    }

                    is SurveyExportResult.RequiresManualDestination -> {
                        _events.send(
                            ObservationsListUiEvent.RequestManualExportSave(result.payload),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    ObservationsListUiEvent.ShowMessage(
                        e.message ?: ObservationsListStrings.EXPORT_FAILED,
                    ),
                )
            } finally {
                _uiState.update { it.copy(isExporting = false, progressMessage = null) }
            }
        }
    }

    fun setExternalProgress(message: String?) {
        _uiState.update { it.copy(progressMessage = message) }
    }

    // --- Veilig Verwijderen ---

    fun onRequestDeleteItem(item: ObservationListItemUi) {
        val pending = if (item.isStationVisit) {
            PendingRecordDeletion.StationVisit(item.id)
        } else {
            PendingRecordDeletion.Observation(item.id)
        }
        _uiState.update { it.copy(pendingDeletion = pending) }
    }

    fun onDismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeletion = null) }
    }

    fun onConfirmDelete() {
        val pending = _uiState.value.pendingDeletion ?: return
        val progressMsg = when (pending) {
            is PendingRecordDeletion.Observation -> ObservationsListStrings.OBS_DELETING_PROGRESS
            is PendingRecordDeletion.StationVisit -> ObservationsListStrings.VISIT_DELETING_PROGRESS
        }
        _uiState.update { it.copy(pendingDeletion = null, progressMessage = progressMsg) }

        viewModelScope.launch {
            try {
                when (pending) {
                    is PendingRecordDeletion.Observation -> {
                        val deleted = withContext(Dispatchers.IO) {
                            observationBatchRepository.deleteObservationSafely(pending.id)
                        }
                        check(deleted) { "Waarneming bestaat niet meer (${pending.id})" }
                        onProjectDataChanged()
                    }

                    is PendingRecordDeletion.StationVisit -> {
                        val deletedCount = withContext(Dispatchers.IO) {
                            surveyDao.deleteStationVisit(pending.id)
                        }
                        check(deletedCount == 1) {
                            "Standplaatsbezoek bestaat niet meer (${pending.id})"
                        }
                        onProjectDataChanged()
                        ObservationDataEvents.notifyChanged()
                    }
                }
                loadRecordsInternal()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val errorText = when (pending) {
                    is PendingRecordDeletion.Observation -> ObservationsListStrings.OBS_DELETE_FAILED
                    is PendingRecordDeletion.StationVisit -> ObservationsListStrings.VISIT_DELETE_FAILED
                }
                _events.send(ObservationsListUiEvent.ShowMessage(errorText))
                loadRecordsInternal()
            } finally {
                _uiState.update { it.copy(progressMessage = null) }
            }
        }
    }
}
