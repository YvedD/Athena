package be.npmiddenkust.athena

import android.Manifest
import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.settings.SettingsScreen
import be.npmiddenkust.athena.feature.settings.SettingsStrings
import be.npmiddenkust.athena.feature.settings.SettingsUiEvent
import be.npmiddenkust.athena.feature.settings.SettingsViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private companion object {
        const val TAG = "SettingsActivity"
    }

    private val viewModel: SettingsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = applicationContext
                return SettingsViewModel(
                    userProfileRepository = UserProfileStore.repository(appContext),
                    fileStorage = AthenaStorage.fileStorage(appContext),
                    isOfflineCacheSupported = true,
                    isManualStoragePickerSupported = true,
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                ) as T
            }
        }
    }

    private var offlineCacheJob: Job? = null

    private val utmPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val selected = result.data
                ?.getStringArrayListExtra(UtmBlockPickerMapActivity.EXTRA_SELECTED_UTM_BLOCKS)
                ?: return@registerForActivityResult
            viewModel.onUtmBlocksPickedFromMap(selected)
        }

    private val homeLocationPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val lat = data.getDoubleExtra(HomeLocationPickerMapActivity.EXTRA_LATITUDE, Double.NaN)
            val lon = data.getDoubleExtra(HomeLocationPickerMapActivity.EXTRA_LONGITUDE, Double.NaN)
            val label = data.getStringExtra(HomeLocationPickerMapActivity.EXTRA_ADDRESS_LABEL)
            viewModel.onHomeLocationPickedFromMap(lat, lon, label)
        }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                fetchCurrentGpsForHome()
            } else {
                viewModel.onGpsLocationUnavailable(permissionDenied = true)
            }
        }

    private val pickStorageLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (uri == null) {
                Toast.makeText(
                    this,
                    getString(R.string.storage_pick_folder_toast),
                    Toast.LENGTH_LONG,
                ).show()
                return@registerForActivityResult
            }
            lifecycleScope.launch {
                val ok = AthenaStorage.onTreePickedSuspend(applicationContext, uri)
                viewModel.refreshStorageStatus()
                if (ok) {
                    ProjectDataJsonStore.syncAsync(this@SettingsActivity)
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.storage_ready_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.storage_pick_folder_toast),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshCacheSize()

        setContent {
            AthenaGlassTheme {
                val uiState by viewModel.uiState.collectAsState()

                LaunchedEffect(viewModel) {
                    viewModel.events.collect(::handleUiEvent)
                }

                SettingsScreen(
                    uiState = uiState,
                    onBackClick = ::finish,
                    onPickUtmOnMapClick = viewModel::onPickUtmOnMapClicked,
                    onManualUtmInputChanged = viewModel::onManualUtmInputChanged,
                    onAddManualUtmBlockClick = viewModel::onAddManualUtmBlockClicked,
                    onRemoveUtmBlockClick = viewModel::onRemoveUtmBlockClicked,
                    onUpdateHomeLocationClick = viewModel::onUpdateHomeLocationClicked,
                    onPickHomeOnMapClick = viewModel::onPickHomeOnMapClicked,
                    onDismissHomeDialog = viewModel::onDismissHomeLocationDialog,
                    onUseAddressForHomeClick = viewModel::onGeocodeEnteredAddressAsHome,
                    onConfirmGpsHomeProposal = viewModel::onConfirmGpsHomeProposal,
                    onRequestCurrentGpsForHomeClick = viewModel::onRequestGpsFromHomeDialog,
                    onEditProfileClick = viewModel::onOpenProfileDialog,
                    onDismissProfileDialog = viewModel::onDismissProfileDialog,
                    onProfileFormChange = viewModel::updateProfileForm,
                    onSaveProfileClick = viewModel::onSaveProfileDialog,
                    onOpenAdminProfileClick = viewModel::onOpenAdminProfileClicked,
                    onDownloadOfflineCacheClick = viewModel::onDownloadOfflineCacheClicked,
                    onCancelOfflineCacheDownloadClick = viewModel::onCancelOfflineCacheDownloadClicked,
                    onRequestClearOfflineCacheClick = viewModel::onRequestClearOfflineCacheClicked,
                    onConfirmClearOfflineCache = viewModel::onConfirmClearOfflineCache,
                    onDismissClearOfflineCacheDialog = viewModel::onDismissClearOfflineCacheDialog,
                    onPickStorageClick = viewModel::onPickStorageClicked,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshQuietly()
        refreshCacheSize()
    }

    override fun onDestroy() {
        offlineCacheJob?.cancel()
        offlineCacheJob = null
        super.onDestroy()
    }

    private fun handleUiEvent(event: SettingsUiEvent) {
        when (event) {
            is SettingsUiEvent.OpenUtmBlockPicker -> {
                val intent = Intent(this, UtmBlockPickerMapActivity::class.java).apply {
                    putStringArrayListExtra(
                        UtmBlockPickerMapActivity.EXTRA_SELECTED_UTM_BLOCKS,
                        ArrayList(event.selectedBlocks),
                    )
                    val lat = event.homeLatitude
                    val lon = event.homeLongitude
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        putExtra(UtmBlockPickerMapActivity.EXTRA_HOME_LATITUDE, lat)
                        putExtra(UtmBlockPickerMapActivity.EXTRA_HOME_LONGITUDE, lon)
                    }
                }
                utmPickerLauncher.launch(intent)
            }

            is SettingsUiEvent.OpenHomeLocationPicker -> {
                val intent = Intent(this, HomeLocationPickerMapActivity::class.java).apply {
                    val lat = event.initialLatitude
                    val lon = event.initialLongitude
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        putExtra(HomeLocationPickerMapActivity.EXTRA_INITIAL_LATITUDE, lat)
                        putExtra(HomeLocationPickerMapActivity.EXTRA_INITIAL_LONGITUDE, lon)
                    }
                }
                homeLocationPickerLauncher.launch(intent)
            }

            SettingsUiEvent.RequestCurrentGpsForHome -> {
                if (DeviceLocationHelper.hasLocationPermission(this)) {
                    fetchCurrentGpsForHome()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            }

            SettingsUiEvent.OpenAdminProfile -> {
                startActivity(
                    Intent(this, AdministrationActivity::class.java)
                        .putExtra(AdministrationActivity.EXTRA_FOCUS_PROFILE, true),
                )
            }

            SettingsUiEvent.OpenStoragePicker -> {
                try {
                    pickStorageLauncher.launch(AthenaStorage.createPickerIntent())
                } catch (_: Exception) {
                    showToast(getString(R.string.storage_picker_unavailable_toast), isLong = true)
                }
            }

            is SettingsUiEvent.RequestOfflineCacheDownload -> {
                startOfflineCacheDownload(event.assignedBlocks)
            }

            SettingsUiEvent.CancelOfflineCacheDownload -> {
                offlineCacheJob?.cancel()
            }

            SettingsUiEvent.RequestClearOfflineCache -> {
                clearOfflineCache()
            }

            is SettingsUiEvent.ShowMessage -> {
                showToast(event.message, event.isLong)
            }
        }
    }

    private fun fetchCurrentGpsForHome() {
        viewModel.setExternalProgress(SettingsStrings.HOME_GPS_PROGRESS)
        lifecycleScope.launch {
            val location: Location? = try {
                DeviceLocationHelper.fetchCurrentLocation(applicationContext)
            } catch (e: CancellationException) {
                viewModel.setExternalProgress(null)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Huidige locatie bepalen mislukt", e)
                null
            } finally {
                viewModel.setExternalProgress(null)
            }

            if (isFinishing || isDestroyed) return@launch
            if (location != null) {
                viewModel.onGpsLocationObtained(location.latitude, location.longitude)
            } else {
                viewModel.onGpsLocationUnavailable(permissionDenied = false)
            }
        }
    }

    private fun startOfflineCacheDownload(assignedBlocks: Set<String>) {
        offlineCacheJob?.cancel()
        viewModel.updateOfflineCacheDownloadProgress(isDownloading = true, downloaded = 0, total = 0)
        val appContext = applicationContext
        offlineCacheJob = lifecycleScope.launch {
            try {
                val result = OfflineMapCacheManager.downloadTilesForBlockCodes(
                    context = appContext,
                    blockCodes = assignedBlocks,
                    onProgress = { done, total ->
                        viewModel.updateOfflineCacheDownloadProgress(
                            isDownloading = true,
                            downloaded = done,
                            total = total,
                        )
                    },
                )
                refreshCacheSize()
                if (!isFinishing && !isDestroyed) {
                    showToast(
                        SettingsStrings.cacheCompleted(
                            downloaded = result.downloadedTiles,
                            alreadyCached = result.alreadyCachedTiles,
                            failed = result.failedTiles,
                        ),
                        isLong = true,
                    )
                }
            } catch (e: CancellationException) {
                if (!isFinishing && !isDestroyed) {
                    showToast(SettingsStrings.CACHE_CANCELLED_TOAST, isLong = false)
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Offline kaartcache downloaden mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    showToast(e.message ?: SettingsStrings.CACHE_FAILED_TOAST, isLong = true)
                }
            } finally {
                viewModel.updateOfflineCacheDownloadProgress(isDownloading = false)
            }
        }
    }

    private fun clearOfflineCache() {
        lifecycleScope.launch {
            runCatching { OfflineMapCacheManager.clearCache(applicationContext) }
            refreshCacheSize()
            if (!isFinishing && !isDestroyed) {
                showToast(SettingsStrings.CACHE_CLEARED_TOAST, isLong = false)
            }
        }
    }

    private fun refreshCacheSize() {
        lifecycleScope.launch {
            val bytes = runCatching {
                OfflineMapCacheManager.readCacheSizeBytes(applicationContext)
            }.getOrDefault(0L)
            viewModel.updateOfflineCacheSize(bytes)
        }
    }

    private fun showToast(message: String, isLong: Boolean) {
        Toast.makeText(
            this,
            message,
            if (isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
        ).show()
    }
}
