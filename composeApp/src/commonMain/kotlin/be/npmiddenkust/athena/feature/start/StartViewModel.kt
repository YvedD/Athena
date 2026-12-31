package be.npmiddenkust.athena.feature.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.WhatsNewCatalog
import be.npmiddenkust.athena.WhatsNewRepository
import be.npmiddenkust.athena.data.AthenaFileStorage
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
 * Multiplatform ViewModel voor het startscherm (`StartScreen`), inclusief:
 * - Profielsamenvatting & gebruikersrol (`Gewone waarnemer` vs `Projectverantwoordelijke`)
 * - Opslagstatus (`AthenaFileStorage`)
 * - Ongelezen "Wat is nieuw?"-badge + auto-openen bij lancering (`WhatsNew` of `WelcomeGuide`)
 * - Optionele update-knop en update-badge (`isUpdateFeatureSupported = false` op iOS)
 * - Veilig afsluitstatusbeheer.
 */
class StartViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val whatsNewRepository: WhatsNewRepository,
    private val fileStorage: AthenaFileStorage? = null,
    isUpdateFeatureSupported: Boolean = true,
    isExitAppSupported: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StartUiState(
            isUpdateFeatureSupported = isUpdateFeatureSupported,
            isExitAppSupported = isExitAppSupported,
            whatsNewReleases = WhatsNewCatalog.releases,
        ),
    )
    val uiState: StateFlow<StartUiState> = _uiState.asStateFlow()

    private val _events = Channel<StartUiEvent>(Channel.BUFFERED)
    val events: Flow<StartUiEvent> = _events.receiveAsFlow()

    private var launchSequenceHandled = false

    init {
        observeProfile()
    }

    private fun observeProfile() {
        viewModelScope.launch {
            runCatching {
                userProfileRepository.profileFlow.collect { profile ->
                    applyProfile(profile)
                }
            }
        }
    }

    /**
     * Initiële opstartlading bij het openen van het startscherm.
     */
    fun initialize(
        shouldShowDialogsOnLaunch: Boolean,
        shouldOpenSettingsOnLaunch: Boolean,
    ) {
        viewModelScope.launch {
            try {
                val profile = userProfileRepository.read()
                applyProfile(profile)
                refreshStorageStatusInternal()
                if (shouldOpenSettingsOnLaunch) {
                    _events.send(StartUiEvent.Navigate(StartNavigationDestination.SETTINGS))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_LOAD_FAILED))
            }
        }

        viewModelScope.launch {
            val whatsNewState = runCatching { whatsNewRepository.readState() }.getOrNull() ?: return@launch
            if (_uiState.value.isClosingApp) return@launch

            _uiState.update { state ->
                state.copy(
                    hasUnreadWhatsNewBadge = whatsNewState.hasUnreadBadge,
                    isLatestWhatsNewDismissed = whatsNewState.isLatestDismissed,
                )
            }

            if (!shouldShowDialogsOnLaunch || launchSequenceHandled) return@launch
            launchSequenceHandled = true

            if (whatsNewState.shouldAutoShow) {
                openWhatsNewInternal(isLatestDismissed = false)
            } else {
                val welcomeHidden = runCatching { whatsNewRepository.isWelcomeGuideHidden() }
                    .getOrDefault(false)
                if (!welcomeHidden && !_uiState.value.isClosingApp) {
                    _uiState.update { state ->
                        state.copy(
                            showWelcomeDialog = true,
                            isWelcomeHiddenOnStartup = false,
                        )
                    }
                }
            }
        }
    }

    /**
     * Ververst profiel, opslagstatus en "Wat is nieuw?"-badge wanneer het startscherm hervat wordt.
     */
    fun refreshOnResume() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            runCatching {
                val profile = userProfileRepository.read()
                if (!_uiState.value.isClosingApp) {
                    applyProfile(profile)
                }
            }
            refreshStorageStatusInternal()
            runCatching {
                val whatsNewState = whatsNewRepository.readState()
                if (!_uiState.value.isClosingApp) {
                    _uiState.update { state ->
                        state.copy(
                            hasUnreadWhatsNewBadge = whatsNewState.hasUnreadBadge,
                            isLatestWhatsNewDismissed = whatsNewState.isLatestDismissed,
                        )
                    }
                }
            }
        }
    }

    fun refreshStorageStatus() {
        viewModelScope.launch {
            refreshStorageStatusInternal()
        }
    }

    private suspend fun refreshStorageStatusInternal() {
        val storage = fileStorage ?: return
        val ready = runCatching { storage.isStorageReady() }.getOrDefault(false)
        _uiState.update { state ->
            state.copy(
                storageStatus = if (ready) {
                    StartStorageStatus.READY
                } else {
                    StartStorageStatus.NEEDS_PERMISSION
                },
            )
        }
    }

    private fun applyProfile(profile: UserProfile) {
        _uiState.update { state ->
            state.copy(
                profile = profile,
                profileSummary = StartStrings.buildProfileSummary(profile),
            )
        }
    }

    // --- Top-actie-iconen & dialogen ---

    fun onWelcomeInfoClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            val hidden = runCatching { whatsNewRepository.isWelcomeGuideHidden() }
                .getOrDefault(false)
            if (!_uiState.value.isClosingApp) {
                _uiState.update { state ->
                    state.copy(
                        showWelcomeDialog = true,
                        isWelcomeHiddenOnStartup = hidden,
                    )
                }
            }
        }
    }

    fun onWelcomeHiddenChanged(hidden: Boolean) {
        _uiState.update { it.copy(isWelcomeHiddenOnStartup = hidden) }
        viewModelScope.launch {
            runCatching { whatsNewRepository.setWelcomeGuideHidden(hidden) }
        }
    }

    fun dismissWelcomeDialog() {
        val hidden = _uiState.value.isWelcomeHiddenOnStartup
        _uiState.update { it.copy(showWelcomeDialog = false) }
        viewModelScope.launch {
            runCatching { whatsNewRepository.setWelcomeGuideHidden(hidden) }
        }
    }

    fun onWhatsNewInfoClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            val whatsNewState = runCatching { whatsNewRepository.readState() }.getOrNull()
            if (!_uiState.value.isClosingApp) {
                openWhatsNewInternal(
                    isLatestDismissed = whatsNewState?.isLatestDismissed
                        ?: _uiState.value.isLatestWhatsNewDismissed,
                )
            }
        }
    }

    private fun openWhatsNewInternal(isLatestDismissed: Boolean) {
        _uiState.update { state ->
            state.copy(
                showWhatsNewDialog = true,
                hasUnreadWhatsNewBadge = false,
                isLatestWhatsNewDismissed = isLatestDismissed,
            )
        }
        viewModelScope.launch {
            runCatching { whatsNewRepository.markSeen() }
        }
    }

    fun onWhatsNewDismissedChanged(dismissed: Boolean) {
        _uiState.update { it.copy(isLatestWhatsNewDismissed = dismissed) }
        viewModelScope.launch {
            runCatching { whatsNewRepository.setLatestDismissed(dismissed) }
        }
    }

    fun dismissWhatsNewDialog() {
        val dismissed = _uiState.value.isLatestWhatsNewDismissed
        _uiState.update { it.copy(showWhatsNewDialog = false) }
        viewModelScope.launch {
            runCatching { whatsNewRepository.setLatestDismissed(dismissed) }
        }
    }

    // --- Hoofdknoppen met exacte profielcontroles uit StartActivity ---

    fun onScoutStationsClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.SCOUT_STATIONS))
        }
    }

    fun onStartNavigationClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _uiState.update { it.copy(progressMessage = StartStrings.PROFILE_LOADING_PROGRESS) }
            try {
                val profile = userProfileRepository.read()
                applyProfile(profile)
                _uiState.update { it.copy(progressMessage = null) }
                when {
                    !UserProfileRepository.isComplete(profile) -> {
                        _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_FILL_PERSONAL_FIRST))
                        _events.send(
                            StartUiEvent.Navigate(StartNavigationDestination.ADMINISTRATION_FOCUS_PROFILE),
                        )
                    }
                    profile.homeLocation == null -> {
                        _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_ROUTE_NEED_HOME))
                        _events.send(StartUiEvent.Navigate(StartNavigationDestination.SETTINGS))
                    }
                    profile.assignedUtmBlocks.isEmpty() -> {
                        _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_ADD_UTM_FIRST))
                        _events.send(StartUiEvent.Navigate(StartNavigationDestination.SETTINGS))
                    }
                    else -> {
                        _events.send(StartUiEvent.Navigate(StartNavigationDestination.ASSIGNED_ROUTE))
                    }
                }
            } catch (error: CancellationException) {
                _uiState.update { it.copy(progressMessage = null) }
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(progressMessage = null) }
                _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_BASE_LOAD_FAILED))
            }
        }
    }

    fun onStartProtocolClicked() {
        openMainWithProfileCheck(StartNavigationDestination.START_PROTOCOL)
    }

    fun onOpenOverviewAndObservationsClicked() {
        openMainWithProfileCheck(StartNavigationDestination.OVERVIEW_AND_OBSERVATIONS)
    }

    private fun openMainWithProfileCheck(destination: StartNavigationDestination) {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _uiState.update { it.copy(progressMessage = StartStrings.PROFILE_LOADING_PROGRESS) }
            try {
                val profile = userProfileRepository.read()
                applyProfile(profile)
                _uiState.update { it.copy(progressMessage = null) }
                when {
                    !UserProfileRepository.isComplete(profile) -> {
                        _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_FILL_PERSONAL_FIRST))
                        _events.send(
                            StartUiEvent.Navigate(StartNavigationDestination.ADMINISTRATION_FOCUS_PROFILE),
                        )
                    }
                    profile.assignedUtmBlocks.isEmpty() -> {
                        _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_ADD_UTM_FIRST))
                        _events.send(StartUiEvent.Navigate(StartNavigationDestination.SETTINGS))
                    }
                    else -> {
                        _events.send(StartUiEvent.Navigate(destination))
                    }
                }
            } catch (error: CancellationException) {
                _uiState.update { it.copy(progressMessage = null) }
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(progressMessage = null) }
                _events.send(StartUiEvent.ShowMessage(StartStrings.PROFILE_BASE_LOAD_FAILED))
            }
        }
    }

    fun onOpenCoordinatorMapClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.COORDINATOR_OVERVIEW_MAP))
        }
    }

    fun onOpenAdministrationClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.ADMINISTRATION))
        }
    }

    fun onOpenSettingsClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.SETTINGS))
        }
    }

    fun onOpenObservationsClicked() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.OBSERVATIONS_LIST))
        }
    }

    fun onRequestStoragePicker() {
        if (_uiState.value.isClosingApp) return
        viewModelScope.launch {
            _events.send(StartUiEvent.Navigate(StartNavigationDestination.STORAGE_PICKER))
        }
    }

    // --- Updates & voortgangsdialogen (aangestuurd door platform-updater) ---

    fun setUpdateAvailable(updateInfo: StartUpdatePromptInfo?, showPrompt: Boolean = false) {
        if (!_uiState.value.isUpdateFeatureSupported) return
        _uiState.update { state ->
            state.copy(
                hasUpdateAvailableBadge = updateInfo != null,
                updatePrompt = if (showPrompt) updateInfo else state.updatePrompt,
            )
        }
    }

    fun dismissUpdatePrompt() {
        _uiState.update { it.copy(updatePrompt = null) }
    }

    fun setProgressMessage(message: String?) {
        _uiState.update { it.copy(progressMessage = message) }
    }

    // --- Afsluiten ---

    fun beginClosingApp(): Boolean {
        if (_uiState.value.isClosingApp) return false
        _uiState.update { state ->
            state.copy(
                isClosingApp = true,
                showWelcomeDialog = false,
                showWhatsNewDialog = false,
                updatePrompt = null,
                progressMessage = StartStrings.EXIT_SAVING_PROGRESS,
            )
        }
        return true
    }

    fun cancelClosingAppOnFailure() {
        _uiState.update { state ->
            state.copy(
                isClosingApp = false,
                progressMessage = null,
            )
        }
    }
}
