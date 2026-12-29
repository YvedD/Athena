package be.npmiddenkust.athena.feature.administration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.CoordinatorImportRepository
import be.npmiddenkust.athena.CoordinatorSubmissionOverview
import be.npmiddenkust.athena.ExchangeFilter
import be.npmiddenkust.athena.ExchangeFilterEngine
import be.npmiddenkust.athena.ExchangePackageBuilder
import be.npmiddenkust.athena.ExchangeSourceSnapshot
import be.npmiddenkust.athena.ExportScope
import be.npmiddenkust.athena.ImportStrategy
import be.npmiddenkust.athena.SurveyExportCoordinator
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.SurveyExportResult
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.data.AthenaFileStorage
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.platform.HardResetController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Multiplatform ViewModel voor het Administratiescherm (`AdministrationScreen`).
 * Beheert persoonsgegevens & rol, uitwisselingsfilters met live voorvertoning,
 * JSON/e-mail-export, wetenschappelijke CSV/GeoJSON-export, coördinator-importwachtrij
 * en de 3-traps Harde RESET.
 */
class AdministrationViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val exchangePackageBuilder: ExchangePackageBuilder,
    private val coordinatorImportRepository: CoordinatorImportRepository,
    private val surveyExportCoordinator: SurveyExportCoordinator,
    private val fileStorage: AthenaFileStorage? = null,
    private val hardResetController: HardResetController? = null,
    private val onProjectDataChanged: () -> Unit = {},
    private val focusProfileOnLoad: Boolean = false,
) : ViewModel() {

    private companion object {
        val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }

    private val _uiState = MutableStateFlow(
        AdministrationUiState(
            isHardResetSupported = hardResetController != null,
        ),
    )
    val uiState: StateFlow<AdministrationUiState> = _uiState.asStateFlow()

    private val _events = Channel<AdministrationUiEvent>(Channel.BUFFERED)
    val events: Flow<AdministrationUiEvent> = _events.receiveAsFlow()

    private var sourceSnapshot: ExchangeSourceSnapshot? = null
    private var lastLoadedDataVersion: Long = -1L
    private var didFocusProfileOnce: Boolean = false

    // Actieve importwachtrij
    private var importQueue: List<ImportSourceItem> = emptyList()
    private var importQueueIndex: Int = 0
    private var importedCount: Int = 0
    private var skippedOrFailedCount: Int = 0

    init {
        loadAdministrationData()
    }

    fun onResume() {
        viewModelScope.launch {
            refreshImportsScanAvailability()
            if (sourceSnapshot != null && lastLoadedDataVersion != ObservationDataEvents.dataVersion.value) {
                loadAdministrationData()
            }
        }
    }

    fun loadAdministrationData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = sourceSnapshot == null) }
            try {
                val dataVersion = ObservationDataEvents.dataVersion.value
                val snapshot = exchangePackageBuilder.loadSourceSnapshot()
                val submissions = coordinatorImportRepository.loadSubmissionOverviews()
                val canScan = isImportsFolderScannable(snapshot.profile.role)

                lastLoadedDataVersion = dataVersion
                sourceSnapshot = snapshot

                val filterOptions = ExchangeFilterEngine.extractFilterOptions(snapshot)
                val yearOptions = buildList {
                    add(YearFilterOption(null, AdministrationStrings.FILTER_ALL_YEARS))
                    filterOptions.availableYears.forEach { year ->
                        add(YearFilterOption(year, year.toString()))
                    }
                }
                val roundsToShow = (setOf(1, 2, 3) + filterOptions.availableRounds).sorted()
                val currentState = _uiState.value
                val validSelectedYear = currentState.selectedYear
                    ?.takeIf { y -> yearOptions.any { it.year == y } }
                val validSelectedRounds = currentState.selectedRounds.intersect(roundsToShow.toSet())
                val validSelectedUtms = currentState.selectedUtmCodes.intersect(filterOptions.availableUtmCodes.toSet())

                val filter = buildFilter(
                    scope = currentState.selectedScope,
                    year = validSelectedYear,
                    rounds = validSelectedRounds,
                    utms = validSelectedUtms,
                )
                val stats = ExchangeFilterEngine.computePreviewStats(snapshot, filter)
                val shouldScrollTop = focusProfileOnLoad && !didFocusProfileOnce
                if (shouldScrollTop) didFocusProfileOnce = true

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        persistedProfile = snapshot.profile,
                        form = AdministrationFormState.fromProfile(snapshot.profile),
                        yearOptions = yearOptions,
                        selectedYear = validSelectedYear,
                        availableRounds = roundsToShow,
                        selectedRounds = validSelectedRounds,
                        availableUtmCodes = filterOptions.availableUtmCodes,
                        selectedUtmCodes = validSelectedUtms,
                        previewStats = stats,
                        coordinatorSubmissions = submissions,
                        canScanImportsFolder = canScan,
                        scrollToTopToken = if (shouldScrollTop) state.scrollToTopToken + 1 else state.scrollToTopToken,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _events.send(AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.LOAD_FAILED))
            }
        }
    }

    private suspend fun refreshImportsScanAvailability() {
        val canScan = isImportsFolderScannable(_uiState.value.persistedProfile.role)
        _uiState.update { it.copy(canScanImportsFolder = canScan) }
    }

    private suspend fun isImportsFolderScannable(role: UserRole): Boolean {
        if (role != UserRole.PROJECT_COORDINATOR) return false
        val storage = fileStorage ?: return false
        return runCatching { storage.isStorageReady() }.getOrDefault(false)
    }

    // --- Formulier persoonsgegevens & rol ---

    fun onFormChange(transform: (AdministrationFormState) -> AdministrationFormState) {
        _uiState.update { state -> state.copy(form = transform(state.form)) }
    }

    fun onRoleSelected(role: UserRole) {
        _uiState.update { state ->
            val updated = state.form.copy(
                role = role,
                coordinatorNameError = if (role == UserRole.PROJECT_COORDINATOR) null else state.form.coordinatorNameError,
                coordinatorEmailError = if (role == UserRole.PROJECT_COORDINATOR) null else state.form.coordinatorEmailError,
            )
            state.copy(form = updated)
        }
    }

    fun onSaveRoleSettings() {
        if (_uiState.value.isBusy) return
        if (!validatePersonalInputs()) {
            _uiState.update { it.copy(scrollToTopToken = it.scrollToTopToken + 1) }
            return
        }
        val form = _uiState.value.form
        if (form.role == UserRole.OBSERVER && !validateOptionalCoordinatorEmail()) return

        viewModelScope.launch {
            setBusy(AdministrationStrings.ROLE_SAVING_PROGRESS)
            try {
                userProfileRepository.updatePersonalAndRole(
                    fullName = form.fullName.trim(),
                    email = form.email.trim(),
                    streetAndNumber = form.streetAndNumber.trim(),
                    postalCode = form.postalCode.trim(),
                    municipality = form.municipality.trim(),
                    phone = form.phone.trim(),
                    role = form.role,
                    coordinatorName = form.coordinatorName.trim(),
                    coordinatorEmail = form.coordinatorEmail.trim(),
                )
                val updatedProfile = userProfileRepository.read()
                sourceSnapshot = sourceSnapshot?.copy(profile = updatedProfile)
                val canScan = isImportsFolderScannable(updatedProfile.role)
                onProjectDataChanged()

                _uiState.update {
                    it.copy(
                        persistedProfile = updatedProfile,
                        canScanImportsFolder = canScan,
                    )
                }
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        AdministrationStrings.ROLE_SAVED_TOAST,
                        isLong = false,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        e.message ?: AdministrationStrings.ROLE_SAVE_FAILED,
                    ),
                )
            } finally {
                clearBusy()
            }
        }
    }

    // --- Uitwisselingsfilters & live preview ---

    fun onScopeSelected(scope: ExportScope) {
        _uiState.update { state ->
            val next = state.copy(selectedScope = scope)
            next.withRecomputedPreview()
        }
    }

    fun onYearSelected(year: Int?) {
        _uiState.update { state ->
            val next = state.copy(selectedYear = year)
            next.withRecomputedPreview()
        }
    }

    fun onToggleRound(roundNumber: Int) {
        _uiState.update { state ->
            val updated = state.selectedRounds.toMutableSet().apply {
                if (!add(roundNumber)) remove(roundNumber)
            }
            state.copy(selectedRounds = updated).withRecomputedPreview()
        }
    }

    fun onToggleUtm(utmCode: String) {
        _uiState.update { state ->
            val updated = state.selectedUtmCodes.toMutableSet().apply {
                if (!add(utmCode)) remove(utmCode)
            }
            state.copy(selectedUtmCodes = updated).withRecomputedPreview()
        }
    }

    private fun AdministrationUiState.withRecomputedPreview(): AdministrationUiState {
        val snapshot = sourceSnapshot ?: return this
        val stats = ExchangeFilterEngine.computePreviewStats(snapshot, currentFilter(this))
        return copy(previewStats = stats)
    }

    private fun currentFilter(state: AdministrationUiState = _uiState.value): ExchangeFilter =
        buildFilter(
            scope = state.selectedScope,
            year = state.selectedYear,
            rounds = state.selectedRounds,
            utms = state.selectedUtmCodes,
        )

    private fun buildFilter(
        scope: ExportScope,
        year: Int?,
        rounds: Set<Int>,
        utms: Set<String>,
    ): ExchangeFilter = if (scope == ExportScope.FULL) {
        ExchangeFilter(scope = ExportScope.FULL)
    } else {
        ExchangeFilter(
            scope = ExportScope.PARTIAL,
            surveyYear = year,
            roundNumbers = rounds,
            utmCodes = utms,
        )
    }

    // --- Uitwisseling (e-mail & JSON opslaan) ---

    fun onEmailToCoordinatorClick() {
        if (_uiState.value.isBusy) return
        if (!validatePersonalInputs()) {
            _uiState.update { it.copy(scrollToTopToken = it.scrollToTopToken + 1) }
            sendMessage(AdministrationStrings.FILL_PERSONAL_FIRST)
            return
        }
        val form = _uiState.value.form
        if (form.role == UserRole.OBSERVER && !validateObserverCoordinatorInputs()) {
            _uiState.update { it.copy(scrollToTopToken = it.scrollToTopToken + 1) }
            sendMessage(AdministrationStrings.EXCHANGE_MISSING_COORDINATOR)
            return
        }

        val filter = currentFilter()
        val snapshot = sourceSnapshot
        if (snapshot != null) {
            val stats = ExchangeFilterEngine.computePreviewStats(snapshot, filter)
            if (stats.observationCount == 0 && stats.stationVisitCount == 0) {
                sendMessage(AdministrationStrings.EXCHANGE_EMPTY_SELECTION)
                return
            }
        }

        viewModelScope.launch {
            setBusy(AdministrationStrings.EXCHANGE_BUILDING_PROGRESS)
            try {
                var profile = _uiState.value.persistedProfile
                val needsUpdate = profile.fullName.trim() != form.fullName.trim() ||
                    profile.email.trim() != form.email.trim() ||
                    profile.streetAndNumber.trim() != form.streetAndNumber.trim() ||
                    profile.postalCode.trim() != form.postalCode.trim() ||
                    profile.municipality.trim() != form.municipality.trim() ||
                    profile.phone.trim() != form.phone.trim() ||
                    profile.role != form.role ||
                    profile.coordinatorName.trim() != form.coordinatorName.trim() ||
                    profile.coordinatorEmail.trim() != form.coordinatorEmail.trim()
                if (needsUpdate) {
                    userProfileRepository.updatePersonalAndRole(
                        fullName = form.fullName.trim(),
                        email = form.email.trim(),
                        streetAndNumber = form.streetAndNumber.trim(),
                        postalCode = form.postalCode.trim(),
                        municipality = form.municipality.trim(),
                        phone = form.phone.trim(),
                        role = form.role,
                        coordinatorName = form.coordinatorName.trim(),
                        coordinatorEmail = form.coordinatorEmail.trim(),
                    )
                    profile = userProfileRepository.read()
                    sourceSnapshot = sourceSnapshot?.copy(profile = profile)
                    val canScan = isImportsFolderScannable(profile.role)
                    onProjectDataChanged()
                    _uiState.update { it.copy(persistedProfile = profile, canScanImportsFolder = canScan) }
                }

                val pkg = exchangePackageBuilder.buildPackage(filter = filter, writeArchive = true)
                if (pkg.observationCount == 0 && pkg.stationVisitCount == 0) {
                    _events.send(AdministrationUiEvent.ShowMessage(AdministrationStrings.EXCHANGE_EMPTY_SELECTION))
                    return@launch
                }
                clearBusy()
                _events.send(AdministrationUiEvent.LaunchEmailExchange(profile, pkg))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.EXCHANGE_FAILED))
            } finally {
                clearBusy()
            }
        }
    }

    fun onSaveExchangeJsonClick() {
        if (_uiState.value.isBusy) return
        val filter = currentFilter()
        val snapshot = sourceSnapshot
        if (snapshot != null) {
            val stats = ExchangeFilterEngine.computePreviewStats(snapshot, filter)
            if (stats.observationCount == 0 && stats.stationVisitCount == 0) {
                sendMessage(AdministrationStrings.EXCHANGE_EMPTY_SELECTION)
                return
            }
        }

        viewModelScope.launch {
            setBusy(AdministrationStrings.EXCHANGE_BUILDING_PROGRESS)
            try {
                val pkg = exchangePackageBuilder.buildPackage(filter = filter, writeArchive = true)
                if (pkg.observationCount == 0 && pkg.stationVisitCount == 0) {
                    _events.send(AdministrationUiEvent.ShowMessage(AdministrationStrings.EXCHANGE_EMPTY_SELECTION))
                    return@launch
                }
                val savedSafPath = pkg.archiveSavedPath
                if (savedSafPath != null) {
                    _events.send(
                        AdministrationUiEvent.ShowMessage(
                            AdministrationStrings.exchangeSavedSaf(
                                path = savedSafPath,
                                obs = pkg.observationCount,
                                visits = pkg.stationVisitCount,
                                links = pkg.simultaneousLinkCount,
                            ),
                        ),
                    )
                } else {
                    clearBusy()
                    _events.send(AdministrationUiEvent.RequestManualExchangeSave(pkg))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.EXCHANGE_FAILED))
            } finally {
                clearBusy()
            }
        }
    }

    // --- Wetenschappelijke & geconsolideerde export ---

    fun onExportScientificSurvey(format: SurveyExportFormat) {
        if (_uiState.value.isBusy) return
        runSurveyExport(
            format = format,
            emptyMessage = AdministrationStrings.EXPORT_EMPTY,
        ) {
            surveyExportCoordinator.export(format)
        }
    }

    fun onIncludeOwnDataChanged(include: Boolean) {
        _uiState.update { it.copy(includeOwnDataInCoordinatorExport = include) }
    }

    fun onExportCoordinatorDataset(format: SurveyExportFormat) {
        if (_uiState.value.isBusy) return
        val includeOwn = _uiState.value.includeOwnDataInCoordinatorExport
        runSurveyExport(
            format = format,
            emptyMessage = AdministrationStrings.COORDINATOR_CONSOLIDATED_EMPTY,
        ) {
            surveyExportCoordinator.exportCoordinatorDataset(format, includeOwn)
        }
    }

    private fun runSurveyExport(
        format: SurveyExportFormat,
        emptyMessage: String,
        action: suspend () -> SurveyExportResult,
    ) {
        viewModelScope.launch {
            val progressMsg = when (format) {
                SurveyExportFormat.CSV -> AdministrationStrings.EXPORTING_CSV
                SurveyExportFormat.GEOJSON -> AdministrationStrings.EXPORTING_GEOJSON
            }
            setBusy(progressMsg)
            try {
                when (val result = action()) {
                    SurveyExportResult.Empty -> {
                        _events.send(AdministrationUiEvent.ShowMessage(emptyMessage))
                    }
                    is SurveyExportResult.SavedToSaf -> {
                        val message = when (format) {
                            SurveyExportFormat.CSV -> AdministrationStrings.csvSaved(
                                result.displayPath,
                                result.observationCount,
                                result.nullVisitCount,
                            )
                            SurveyExportFormat.GEOJSON -> AdministrationStrings.geoJsonSaved(
                                result.displayPath,
                                result.featureCount,
                            )
                        }
                        _events.send(AdministrationUiEvent.ShowMessage(message))
                    }
                    is SurveyExportResult.RequiresManualDestination -> {
                        clearBusy()
                        _events.send(AdministrationUiEvent.RequestManualSurveyExport(result.payload))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.EXPORT_FAILED))
            } finally {
                clearBusy()
            }
        }
    }

    // --- Coördinator-import & submissions ---

    fun onImportSubmissionsClick() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _events.send(AdministrationUiEvent.RequestImportDocumentPicker)
        }
    }

    fun onOpenCoordinatorTotalMapClick() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _events.send(AdministrationUiEvent.OpenCoordinatorTotalMap)
        }
    }

    fun onScanImportsFolderClick() {
        if (_uiState.value.isBusy) return
        val storage = fileStorage ?: return
        viewModelScope.launch {
            setBusy(AdministrationStrings.COORDINATOR_SCAN_PROGRESS)
            try {
                val scanned = storage.listFiles("imports")
                    .filter { it.name.lowercase().endsWith(".json") }
                    .sortedWith(compareByDescending<be.npmiddenkust.athena.data.StoredFileInfo> { it.lastModifiedMillis }.thenBy { it.name })
                clearBusy()
                if (scanned.isEmpty()) {
                    _events.send(AdministrationUiEvent.ShowMessage(AdministrationStrings.COORDINATOR_SCAN_EMPTY))
                    return@launch
                }
                val items = scanned.map { file ->
                    ImportSourceItem(
                        displayName = file.name,
                        loadRawJson = {
                            storage.readText("imports", file.name)
                                ?: throw IllegalStateException("Kon bestand ${file.name} niet lezen.")
                        },
                    )
                }
                startImportQueue(items)
            } catch (e: CancellationException) {
                clearBusy()
                throw e
            } catch (e: Exception) {
                clearBusy()
                _events.send(
                    AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.COORDINATOR_SCAN_FAILED),
                )
            }
        }
    }

    fun startImportQueue(items: List<ImportSourceItem>) {
        if (_uiState.value.isBusy || items.isEmpty()) return
        importQueue = items
        importQueueIndex = 0
        importedCount = 0
        skippedOrFailedCount = 0
        processNextImportItem()
    }

    private fun processNextImportItem() {
        if (importQueueIndex >= importQueue.size) {
            val doneImported = importedCount
            val doneSkipped = skippedOrFailedCount
            importQueue = emptyList()
            clearBusy()
            viewModelScope.launch {
                reloadSubmissionsInternal()
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        AdministrationStrings.importDone(doneImported, doneSkipped),
                    ),
                )
            }
            return
        }

        val item = importQueue[importQueueIndex]
        viewModelScope.launch {
            setBusy(AdministrationStrings.COORDINATOR_PREVIEW_PROGRESS)
            try {
                val rawJson = item.loadRawJson()
                val preview = coordinatorImportRepository.previewFromJson(rawJson, item.displayName)
                val existing = preview.match.existingSubmission
                val isPartial = preview.parsed.exportScope.equals(
                    CoordinatorSubmissionEntity.SCOPE_PARTIAL,
                    ignoreCase = true,
                )
                val defaultStrategy = when {
                    existing != null && isPartial -> ImportStrategy.MERGE_PARTIAL
                    else -> ImportStrategy.REPLACE_OBSERVER
                }
                _uiState.update {
                    it.copy(
                        isBusy = true,
                        progressMessage = null,
                        activeImportDialog = ActiveImportDialogState(
                            preview = preview,
                            queueIndex = importQueueIndex,
                            queueSize = importQueue.size,
                            selectedStrategy = defaultStrategy,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                clearBusy()
                throw e
            } catch (e: Exception) {
                skippedOrFailedCount += 1
                importQueueIndex += 1
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        AdministrationStrings.importFileFailed(
                            item.displayName,
                            e.message ?: AdministrationStrings.LOAD_FAILED,
                        ),
                    ),
                )
                processNextImportItem()
            }
        }
    }

    fun onSelectImportStrategy(strategy: ImportStrategy) {
        _uiState.update { state ->
            val current = state.activeImportDialog ?: return@update state
            state.copy(activeImportDialog = current.copy(selectedStrategy = strategy))
        }
    }

    fun onConfirmImportItem() {
        val active = _uiState.value.activeImportDialog ?: return
        _uiState.update { it.copy(activeImportDialog = null) }
        viewModelScope.launch {
            setBusy(AdministrationStrings.COORDINATOR_IMPORT_PROGRESS)
            try {
                coordinatorImportRepository.commitImport(
                    parsed = active.preview.parsed,
                    existingSubmission = active.preview.match.existingSubmission,
                    strategy = active.selectedStrategy,
                )
                importedCount += 1
            } catch (e: CancellationException) {
                clearBusy()
                throw e
            } catch (e: Exception) {
                skippedOrFailedCount += 1
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        AdministrationStrings.importFileFailed(
                            active.preview.parsed.sourceFileName,
                            e.message ?: AdministrationStrings.LOAD_FAILED,
                        ),
                    ),
                )
            }
            importQueueIndex += 1
            processNextImportItem()
        }
    }

    fun onSkipImportItem() {
        if (_uiState.value.activeImportDialog == null) return
        _uiState.update { it.copy(activeImportDialog = null) }
        skippedOrFailedCount += 1
        importQueueIndex += 1
        processNextImportItem()
    }

    fun onRequestDeleteSubmission(overview: CoordinatorSubmissionOverview) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(deleteConfirmTarget = overview) }
    }

    fun onDismissDeleteSubmission() {
        _uiState.update { it.copy(deleteConfirmTarget = null) }
    }

    fun onConfirmDeleteSubmission() {
        val target = _uiState.value.deleteConfirmTarget ?: return
        _uiState.update { it.copy(deleteConfirmTarget = null) }
        viewModelScope.launch {
            setBusy(null)
            try {
                val deleted = coordinatorImportRepository.deleteSubmission(target.submission.observerKey)
                reloadSubmissionsInternal()
                if (deleted) {
                    _events.send(
                        AdministrationUiEvent.ShowMessage(
                            AdministrationStrings.deletedToast(target.submission.observerName),
                            isLong = false,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    AdministrationUiEvent.ShowMessage(
                        e.message ?: AdministrationStrings.COORDINATOR_DELETE_FAILED,
                    ),
                )
            } finally {
                clearBusy()
            }
        }
    }

    private suspend fun reloadSubmissionsInternal() {
        runCatching { coordinatorImportRepository.loadSubmissionOverviews() }
            .onSuccess { list -> _uiState.update { it.copy(coordinatorSubmissions = list) } }
    }

    // --- Harde RESET (3-traps bevestiging) ---

    fun onRequestHardReset() {
        if (_uiState.value.isBusy) return
        val controller = hardResetController ?: return
        if (controller.isProtocolActive()) {
            sendMessage(AdministrationStrings.HARD_RESET_BLOCKED_PROTOCOL)
            return
        }
        _uiState.update { it.copy(hardResetDialog = HardResetDialogState(step = 1)) }
    }

    fun onDismissHardResetDialog() {
        _uiState.update { it.copy(hardResetDialog = null) }
    }

    fun onAdvanceHardResetStep() {
        val current = _uiState.value.hardResetDialog ?: return
        val controller = hardResetController ?: return
        if (controller.isProtocolActive()) {
            _uiState.update { it.copy(hardResetDialog = null) }
            sendMessage(AdministrationStrings.HARD_RESET_BLOCKED_PROTOCOL)
            return
        }
        if (current.step < 3) {
            _uiState.update { it.copy(hardResetDialog = current.copy(step = current.step + 1)) }
            return
        }

        _uiState.update { it.copy(hardResetDialog = null) }
        viewModelScope.launch {
            setBusy(AdministrationStrings.HARD_RESET_PROGRESS)
            try {
                val success = controller.performHardReset()
                if (success) {
                    controller.restartApp()
                } else {
                    _events.send(AdministrationUiEvent.ShowMessage(AdministrationStrings.HARD_RESET_BLOCKED_PROTOCOL))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    AdministrationUiEvent.ShowMessage(e.message ?: AdministrationStrings.HARD_RESET_FAILED),
                )
            } finally {
                clearBusy()
            }
        }
    }

    // --- Validatie & hulpmethodes ---

    private fun validatePersonalInputs(): Boolean {
        val form = _uiState.value.form
        val fullName = form.fullName.trim()
        val email = form.email.trim()

        val nameErr = if (fullName.isEmpty()) AdministrationStrings.ERROR_FULL_NAME else null
        val emailErr = when {
            email.isEmpty() -> AdministrationStrings.ERROR_EMAIL_EMPTY
            !EMAIL_REGEX.matches(email) -> AdministrationStrings.ERROR_EMAIL_INVALID
            else -> null
        }
        _uiState.update {
            it.copy(form = it.form.copy(fullNameError = nameErr, emailError = emailErr))
        }
        return nameErr == null && emailErr == null
    }

    private fun validateOptionalCoordinatorEmail(): Boolean {
        val email = _uiState.value.form.coordinatorEmail.trim()
        val err = if (email.isNotEmpty() && !EMAIL_REGEX.matches(email)) {
            AdministrationStrings.ERROR_COORDINATOR_EMAIL_INVALID
        } else {
            null
        }
        _uiState.update { it.copy(form = it.form.copy(coordinatorEmailError = err)) }
        return err == null
    }

    private fun validateObserverCoordinatorInputs(): Boolean {
        val form = _uiState.value.form
        val name = form.coordinatorName.trim()
        val email = form.coordinatorEmail.trim()

        val nameErr = if (name.isEmpty()) AdministrationStrings.ERROR_COORDINATOR_NAME else null
        val emailErr = when {
            email.isEmpty() -> AdministrationStrings.ERROR_COORDINATOR_EMAIL_EMPTY
            !EMAIL_REGEX.matches(email) -> AdministrationStrings.ERROR_COORDINATOR_EMAIL_INVALID
            else -> null
        }
        _uiState.update {
            it.copy(form = it.form.copy(coordinatorNameError = nameErr, coordinatorEmailError = emailErr))
        }
        return nameErr == null && emailErr == null
    }

    private fun setBusy(progressMessage: String?) {
        _uiState.update { it.copy(isBusy = true, progressMessage = progressMessage) }
    }

    private fun clearBusy() {
        _uiState.update { it.copy(isBusy = false, progressMessage = null) }
    }

    private fun sendMessage(message: String, isLong: Boolean = true) {
        viewModelScope.launch {
            _events.send(AdministrationUiEvent.ShowMessage(message, isLong))
        }
    }
}
