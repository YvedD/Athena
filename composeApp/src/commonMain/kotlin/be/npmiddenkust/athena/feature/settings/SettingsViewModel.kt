package be.npmiddenkust.athena.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.npmiddenkust.athena.HomeAddressGeocoder
import be.npmiddenkust.athena.HomeLocation
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.UserProfileRepository
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.UtmUtil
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
 * Multiplatform ViewModel voor het Instellingenscherm (`SettingsScreen`),
 * inclusief validatie van persoonsgegevens & rol, beheer van 1 × 1 km UTM-hokken,
 * vertrekplaats Thuis (adres-geocoding, GPS-voorstel & kaartkiezer), offline kaartcache
 * en de `Documents/Athena`-opslagmap.
 */
class SettingsViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val fileStorage: AthenaFileStorage? = null,
    isOfflineCacheSupported: Boolean = true,
    isManualStoragePickerSupported: Boolean = true,
    private val onProjectDataChanged: () -> Unit = {},
) : ViewModel() {

    private companion object {
        val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            isOfflineCacheSupported = isOfflineCacheSupported,
            isManualStoragePickerSupported = isManualStoragePickerSupported,
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsUiEvent>(Channel.BUFFERED)
    val events: Flow<SettingsUiEvent> = _events.receiveAsFlow()

    init {
        loadInitialProfile()
    }

    private fun loadInitialProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val profile = userProfileRepository.read()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        profile = profile,
                    )
                }
                refreshStorageStatusInternal()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _events.send(SettingsUiEvent.ShowMessage(SettingsStrings.BASE_LOAD_FAILED))
            }
        }
    }

    fun refreshQuietly() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            runCatching { userProfileRepository.read() }
                .onSuccess { latest ->
                    _uiState.update { it.copy(profile = latest) }
                }
            refreshStorageStatusInternal()
        }
    }

    fun refreshStorageStatus() {
        viewModelScope.launch { refreshStorageStatusInternal() }
    }

    private suspend fun refreshStorageStatusInternal() {
        val storage = fileStorage ?: return
        val ready = runCatching { storage.isStorageReady() }.getOrDefault(false)
        _uiState.update {
            it.copy(
                storageStatus = if (ready) {
                    SettingsStorageStatus.READY
                } else {
                    SettingsStorageStatus.NEEDS_PERMISSION
                },
            )
        }
    }

    fun setExternalProgress(message: String?) {
        _uiState.update {
            it.copy(
                isBusy = message != null,
                progressMessage = message,
            )
        }
    }

    // --- Persoonsgegevens & Rol (ProfileSettingsDialog) ---

    fun onOpenProfileDialog() {
        if (_uiState.value.isBusy) return
        _uiState.update { state ->
            state.copy(profileDialogState = ProfileFormState.fromProfile(state.profile))
        }
    }

    fun onDismissProfileDialog() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(profileDialogState = null) }
    }

    fun updateProfileForm(transform: (ProfileFormState) -> ProfileFormState) {
        _uiState.update { state ->
            val current = state.profileDialogState ?: return@update state
            state.copy(profileDialogState = transform(current))
        }
    }

    fun onSaveProfileDialog() {
        if (_uiState.value.isBusy) return
        val form = _uiState.value.profileDialogState ?: return

        val fullName = form.fullName.trim()
        val email = form.email.trim()
        val coordinatorName = form.coordinatorName.trim()
        val coordinatorEmail = form.coordinatorEmail.trim()

        val fullNameError = if (fullName.isEmpty()) SettingsStrings.ERROR_FULL_NAME else null
        val emailError = when {
            email.isEmpty() -> SettingsStrings.ERROR_EMAIL_EMPTY
            !EMAIL_REGEX.matches(email) -> SettingsStrings.ERROR_EMAIL_INVALID
            else -> null
        }
        val coordinatorEmailError = if (
            form.role == UserRole.OBSERVER &&
            coordinatorEmail.isNotEmpty() &&
            !EMAIL_REGEX.matches(coordinatorEmail)
        ) {
            SettingsStrings.ERROR_COORDINATOR_EMAIL_INVALID
        } else {
            null
        }

        if (fullNameError != null || emailError != null || coordinatorEmailError != null) {
            _uiState.update {
                it.copy(
                    profileDialogState = form.copy(
                        fullNameError = fullNameError,
                        emailError = emailError,
                        coordinatorEmailError = coordinatorEmailError,
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progressMessage = SettingsStrings.PROFILE_SAVING_PROGRESS,
                )
            }
            try {
                userProfileRepository.updatePersonalAndRole(
                    fullName = fullName,
                    email = email,
                    streetAndNumber = form.streetAndNumber.trim(),
                    postalCode = form.postalCode.trim(),
                    municipality = form.municipality.trim(),
                    phone = form.phone.trim(),
                    role = form.role,
                    coordinatorName = coordinatorName,
                    coordinatorEmail = coordinatorEmail,
                )
                onProjectDataChanged()
                val updated = userProfileRepository.read()
                _uiState.update {
                    it.copy(
                        profile = updated,
                        profileDialogState = null,
                    )
                }
                _events.send(
                    SettingsUiEvent.ShowMessage(
                        message = SettingsStrings.PROFILE_SAVED_TOAST,
                        isLong = false,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    SettingsUiEvent.ShowMessage(
                        message = e.message ?: SettingsStrings.PROFILE_SAVE_FAILED,
                    ),
                )
            } finally {
                _uiState.update { it.copy(isBusy = false, progressMessage = null) }
            }
        }
    }

    fun onOpenAdminProfileClicked() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _events.send(SettingsUiEvent.OpenAdminProfile)
        }
    }

    // --- Toegewezen UTM-hokken ---

    fun onManualUtmInputChanged(input: String) {
        _uiState.update {
            it.copy(
                manualUtmInput = input,
                manualUtmError = null,
            )
        }
    }

    fun onPickUtmOnMapClicked() {
        val state = _uiState.value
        if (state.isBusy) return
        viewModelScope.launch {
            _events.send(
                SettingsUiEvent.OpenUtmBlockPicker(
                    selectedBlocks = state.sortedAssignedBlocks,
                    homeLatitude = state.profile.homeLocation?.latitude,
                    homeLongitude = state.profile.homeLocation?.longitude,
                ),
            )
        }
    }

    fun onAddManualUtmBlockClicked() {
        val state = _uiState.value
        if (state.isBusy) return
        val block = UtmUtil.parseAssignedBlock(state.manualUtmInput)
        if (block == null) {
            _uiState.update { it.copy(manualUtmError = SettingsStrings.UTM_INVALID_CODE) }
            return
        }
        if (block.code in state.profile.assignedUtmBlocks) {
            _uiState.update { it.copy(manualUtmError = SettingsStrings.UTM_DUPLICATE_CODE) }
            return
        }
        _uiState.update { it.copy(manualUtmInput = "", manualUtmError = null) }
        val updated = state.profile.assignedUtmBlocks.toMutableSet().apply { add(block.code) }
        persistAssignedBlocks(updated, showSavedToast = true)
    }

    fun onRemoveUtmBlockClicked(code: String) {
        val state = _uiState.value
        if (state.isBusy) return
        val updated = state.profile.assignedUtmBlocks.toMutableSet().apply { remove(code) }
        persistAssignedBlocks(updated, showSavedToast = false)
    }

    fun onUtmBlocksPickedFromMap(selectedRawCodes: List<String>) {
        val cleaned = selectedRawCodes
            .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
            .toSet()
        persistAssignedBlocks(cleaned, showSavedToast = true)
    }

    private fun persistAssignedBlocks(updatedBlocks: Set<String>, showSavedToast: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                userProfileRepository.saveAssignedUtmBlocks(updatedBlocks)
                onProjectDataChanged()
                val refreshed = userProfileRepository.read()
                _uiState.update { it.copy(profile = refreshed) }
                if (showSavedToast) {
                    _events.send(
                        SettingsUiEvent.ShowMessage(
                            message = SettingsStrings.UTM_UPDATED_TOAST,
                            isLong = false,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _events.send(SettingsUiEvent.ShowMessage(SettingsStrings.PROFILE_SAVE_FAILED))
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    // --- Vertrekplaats Thuis ---

    private fun hasCompleteAddress(profile: UserProfile): Boolean =
        profile.streetAndNumber.isNotBlank() &&
            profile.postalCode.isNotBlank() &&
            profile.municipality.isNotBlank()

    fun onUpdateHomeLocationClicked() {
        val state = _uiState.value
        if (state.isBusy) return
        if (!hasCompleteAddress(state.profile)) {
            viewModelScope.launch {
                _events.send(SettingsUiEvent.RequestCurrentGpsForHome)
            }
        } else {
            val addressLabel = listOf(
                state.profile.streetAndNumber.trim(),
                state.profile.postalCode.trim(),
                state.profile.municipality.trim(),
            ).filter(String::isNotBlank).joinToString(", ")
            _uiState.update {
                it.copy(homeLocationDialog = HomeLocationDialogState.ChooseMethod(addressLabel))
            }
        }
    }

    fun onPickHomeOnMapClicked(
        overrideLat: Double? = null,
        overrideLon: Double? = null,
    ) {
        val state = _uiState.value
        if (state.isBusy) return
        val home = state.profile.homeLocation
        val lat = overrideLat ?: home?.latitude
        val lon = overrideLon ?: home?.longitude
        _uiState.update { it.copy(homeLocationDialog = null) }
        viewModelScope.launch {
            _events.send(SettingsUiEvent.OpenHomeLocationPicker(lat, lon))
        }
    }

    fun onDismissHomeLocationDialog() {
        _uiState.update { it.copy(homeLocationDialog = null) }
    }

    fun onRequestGpsFromHomeDialog() {
        _uiState.update { it.copy(homeLocationDialog = null) }
        viewModelScope.launch {
            _events.send(SettingsUiEvent.RequestCurrentGpsForHome)
        }
    }

    fun onGpsLocationObtained(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) {
            onGpsLocationUnavailable(permissionDenied = false)
            return
        }
        val label = SettingsStrings.buildCoordinateHomeLabel(latitude, longitude, fromMap = false)
        _uiState.update {
            it.copy(
                homeLocationDialog = HomeLocationDialogState.GpsProposal(
                    latitude = latitude,
                    longitude = longitude,
                    label = label,
                ),
            )
        }
    }

    fun onGpsLocationUnavailable(permissionDenied: Boolean) {
        _uiState.update {
            it.copy(homeLocationDialog = HomeLocationDialogState.NoGps(permissionDenied))
        }
    }

    fun onConfirmGpsHomeProposal(proposal: HomeLocationDialogState.GpsProposal) {
        _uiState.update { it.copy(homeLocationDialog = null) }
        saveHomeLocation(
            HomeLocation(
                latitude = proposal.latitude,
                longitude = proposal.longitude,
                addressLabel = proposal.label,
            ),
        )
    }

    fun onHomeLocationPickedFromMap(latitude: Double, longitude: Double, rawLabel: String?) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val fallbackLabel = SettingsStrings.buildCoordinateHomeLabel(latitude, longitude, fromMap = true)
        val cleanLabel = rawLabel.orEmpty().trim().ifBlank { fallbackLabel }
        saveHomeLocation(HomeLocation(latitude, longitude, cleanLabel))
    }

    fun onGeocodeEnteredAddressAsHome() {
        val profile = _uiState.value.profile
        if (_uiState.value.isBusy) return
        _uiState.update {
            it.copy(
                homeLocationDialog = null,
                isBusy = true,
                progressMessage = SettingsStrings.HOME_GEOCODING_PROGRESS,
            )
        }
        val street = profile.streetAndNumber.trim()
        val postalCode = profile.postalCode.trim()
        val municipality = profile.municipality.trim()
        viewModelScope.launch {
            try {
                val location = HomeAddressGeocoder.geocode(
                    street = street,
                    postalCode = postalCode,
                    municipality = municipality,
                )
                userProfileRepository.saveHomeLocation(location)
                onProjectDataChanged()
                _uiState.update { state ->
                    state.copy(profile = state.profile.copy(homeLocation = location))
                }
                _events.send(SettingsUiEvent.ShowMessage(SettingsStrings.HOME_SAVED_TOAST))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    SettingsUiEvent.ShowMessage(e.message ?: SettingsStrings.HOME_SAVE_FAILED),
                )
            } finally {
                _uiState.update { it.copy(isBusy = false, progressMessage = null) }
            }
        }
    }

    private fun saveHomeLocation(location: HomeLocation) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                userProfileRepository.saveHomeLocation(location)
                onProjectDataChanged()
                _uiState.update { state ->
                    state.copy(profile = state.profile.copy(homeLocation = location))
                }
                _events.send(SettingsUiEvent.ShowMessage(SettingsStrings.HOME_SAVED_TOAST))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    SettingsUiEvent.ShowMessage(e.message ?: SettingsStrings.HOME_SAVE_FAILED),
                )
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    // --- Offline kaartcache & Opslagmap ---

    fun updateOfflineCacheSize(sizeBytes: Long) {
        _uiState.update {
            it.copy(offlineCache = it.offlineCache.copy(cacheSizeBytes = sizeBytes.coerceAtLeast(0L)))
        }
    }

    fun onDownloadOfflineCacheClicked() {
        val state = _uiState.value
        if (state.isBusy || state.offlineCache.isDownloading) return
        val blocks = state.profile.assignedUtmBlocks
        if (blocks.isEmpty()) {
            viewModelScope.launch {
                _events.send(SettingsUiEvent.ShowMessage(SettingsStrings.UTM_ADD_FIRST_FOR_CACHE))
            }
            return
        }
        viewModelScope.launch {
            _events.send(SettingsUiEvent.RequestOfflineCacheDownload(blocks))
        }
    }

    fun onCancelOfflineCacheDownloadClicked() {
        viewModelScope.launch {
            _events.send(SettingsUiEvent.CancelOfflineCacheDownload)
        }
    }

    fun updateOfflineCacheDownloadProgress(isDownloading: Boolean, downloaded: Int = 0, total: Int = 0) {
        _uiState.update {
            it.copy(
                offlineCache = it.offlineCache.copy(
                    isDownloading = isDownloading,
                    downloadedTiles = downloaded,
                    totalTiles = total,
                ),
            )
        }
    }

    fun onRequestClearOfflineCacheClicked() {
        if (_uiState.value.isBusy || _uiState.value.offlineCache.isDownloading) return
        _uiState.update {
            it.copy(offlineCache = it.offlineCache.copy(showClearConfirmDialog = true))
        }
    }

    fun onDismissClearOfflineCacheDialog() {
        _uiState.update {
            it.copy(offlineCache = it.offlineCache.copy(showClearConfirmDialog = false))
        }
    }

    fun onConfirmClearOfflineCache() {
        _uiState.update {
            it.copy(offlineCache = it.offlineCache.copy(showClearConfirmDialog = false))
        }
        viewModelScope.launch {
            _events.send(SettingsUiEvent.RequestClearOfflineCache)
        }
    }

    fun onPickStorageClicked() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _events.send(SettingsUiEvent.OpenStoragePicker)
        }
    }
}
