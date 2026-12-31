package be.npmiddenkust.athena

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.start.StartNavigationDestination
import be.npmiddenkust.athena.feature.start.StartScreen
import be.npmiddenkust.athena.feature.start.StartStrings
import be.npmiddenkust.athena.feature.start.StartUiEvent
import be.npmiddenkust.athena.feature.start.StartUpdatePromptInfo
import be.npmiddenkust.athena.feature.start.StartViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class StartActivity : AppCompatActivity() {

    private val viewModel: StartViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StartViewModel(
                    userProfileRepository = UserProfileStore.repository(applicationContext),
                    whatsNewRepository = WhatsNewPreferences.repository(applicationContext),
                    fileStorage = AthenaStorage.fileStorage(applicationContext),
                    isUpdateFeatureSupported = true,
                ) as T
            }
        }
    }

    private var availableUpdate: AvailableAppUpdate? = null
    private var pendingApk: File? = null
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null

    private val installSourceSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val apk = pendingApk
            if (apk != null && AppUpdateManager.canInstallPackages(this)) {
                openInstaller(apk)
            } else if (apk != null) {
                Toast.makeText(
                    this,
                    getString(R.string.install_permission_denied),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }

    private val pickStorage: ActivityResultLauncher<Intent> =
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
                    ProjectDataJsonStore.syncAsync(this@StartActivity)
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.storage_ready_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@StartActivity,
                        getString(R.string.storage_pick_folder_toast),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SurveyDatabaseProvider.ensureOpen()
        enableEdgeToEdge()

        val shouldShowDialogsOnLaunch = savedInstanceState == null &&
            intent.getBooleanExtra(EXTRA_SHOW_WELCOME_ON_LAUNCH, false)
        if (shouldShowDialogsOnLaunch) {
            intent.removeExtra(EXTRA_SHOW_WELCOME_ON_LAUNCH)
        }
        val shouldOpenSettingsOnLaunch = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)
        if (shouldOpenSettingsOnLaunch) {
            intent.removeExtra(EXTRA_OPEN_SETTINGS)
        }

        viewModel.initialize(
            shouldShowDialogsOnLaunch = shouldShowDialogsOnLaunch,
            shouldOpenSettingsOnLaunch = shouldOpenSettingsOnLaunch,
        )

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            LaunchedEffect(viewModel) {
                viewModel.events.collect { event ->
                    handleUiEvent(event)
                }
            }

            AthenaGlassTheme {
                StartScreen(
                    uiState = uiState,
                    onWelcomeInfoClick = viewModel::onWelcomeInfoClicked,
                    onWhatsNewInfoClick = viewModel::onWhatsNewInfoClicked,
                    onOpenProtocolPdfClick = { ProtocolDocumentOpener.open(this@StartActivity) },
                    onSettingsClick = viewModel::onOpenSettingsClicked,
                    onCheckUpdatesClick = {
                        checkForAppUpdate(showUpToDate = true, promptIfAvailable = true)
                    },
                    onScoutStationsClick = viewModel::onScoutStationsClicked,
                    onStartNavigationClick = viewModel::onStartNavigationClicked,
                    onStartProtocolClick = viewModel::onStartProtocolClicked,
                    onOpenOverviewAndObservationsClick = viewModel::onOpenOverviewAndObservationsClicked,
                    onOpenCoordinatorMapClick = viewModel::onOpenCoordinatorMapClicked,
                    onOpenAdministrationClick = viewModel::onOpenAdministrationClicked,
                    onExitAppClick = ::closeApplication,
                    onWelcomeDontShowAgainChanged = viewModel::onWelcomeHiddenChanged,
                    onDismissWelcomeDialog = viewModel::dismissWelcomeDialog,
                    onWhatsNewDismissedChanged = viewModel::onWhatsNewDismissedChanged,
                    onDismissWhatsNewDialog = viewModel::dismissWhatsNewDialog,
                    onConfirmUpdateDownload = { promptInfo ->
                        viewModel.dismissUpdatePrompt()
                        val update = availableUpdate?.takeIf {
                            it.versionName == promptInfo.versionName &&
                                it.buildNumber == promptInfo.buildNumber
                        } ?: availableUpdate
                        if (update != null) {
                            downloadAndInstall(update)
                        }
                    },
                    onDismissUpdatePrompt = viewModel::dismissUpdatePrompt,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshOnResume()
        checkForAppUpdate(showUpToDate = false, promptIfAvailable = false)
    }

    private fun handleUiEvent(event: StartUiEvent) {
        if (isFinishing || isDestroyed || viewModel.uiState.value.isClosingApp) return
        when (event) {
            is StartUiEvent.ShowMessage -> {
                Toast.makeText(
                    this,
                    event.message,
                    if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
            }
            is StartUiEvent.Navigate -> {
                when (event.destination) {
                    StartNavigationDestination.SCOUT_STATIONS -> {
                        startActivity(Intent(this, ScoutStationsActivity::class.java))
                    }
                    StartNavigationDestination.ASSIGNED_ROUTE -> {
                        startActivity(Intent(this, AssignedRouteActivity::class.java))
                    }
                    StartNavigationDestination.START_PROTOCOL -> {
                        openMainActivity(MainActivity.LAUNCH_MODE_START_PROTOCOL)
                    }
                    StartNavigationDestination.OVERVIEW_AND_OBSERVATIONS -> {
                        openMainActivity(MainActivity.LAUNCH_MODE_OVERVIEW)
                    }
                    StartNavigationDestination.OBSERVATIONS_LIST -> {
                        startActivity(Intent(this, ObservationsActivity::class.java))
                    }
                    StartNavigationDestination.COORDINATOR_OVERVIEW_MAP -> {
                        startActivity(Intent(this, CoordinatorOverviewMapActivity::class.java))
                    }
                    StartNavigationDestination.ADMINISTRATION -> {
                        openAdministration(focusProfile = false)
                    }
                    StartNavigationDestination.ADMINISTRATION_FOCUS_PROFILE -> {
                        openAdministration(focusProfile = true)
                    }
                    StartNavigationDestination.SETTINGS -> {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    }
                    StartNavigationDestination.STORAGE_PICKER -> {
                        launchStoragePicker()
                    }
                }
            }
        }
    }

    private fun launchStoragePicker() {
        if (isFinishing || isDestroyed) return
        try {
            pickStorage.launch(AthenaStorage.createPickerIntent())
        } catch (_: Exception) {
            Toast.makeText(
                this,
                getString(R.string.storage_picker_unavailable_toast),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openAdministration(focusProfile: Boolean = false) {
        val intent = Intent(this, AdministrationActivity::class.java).apply {
            if (focusProfile) {
                putExtra(AdministrationActivity.EXTRA_FOCUS_PROFILE, true)
            }
        }
        startActivity(intent)
    }

    private fun openMainActivity(launchMode: String) {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_LAUNCH_MODE, launchMode)
            },
        )
        finish()
    }

    private fun checkForAppUpdate(showUpToDate: Boolean, promptIfAvailable: Boolean) {
        if (viewModel.uiState.value.isClosingApp) return
        if (updateCheckJob?.isActive == true) {
            if (!showUpToDate) return
            updateCheckJob?.cancel()
        }
        if (showUpToDate) {
            viewModel.setProgressMessage(StartStrings.UPDATE_CHECKING_PROGRESS)
        }
        val appContext = applicationContext
        updateCheckJob = lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val checkResult = AppUpdateManager.checkForUpdate(appContext, force = true)
                    if (checkResult is UpdateCheckResult.UpToDate) {
                        AppUpdateManager.cleanupDownloadedApk(appContext)
                    }
                    checkResult
                }
                if (isFinishing || isDestroyed || viewModel.uiState.value.isClosingApp) return@launch
                when (result) {
                    is UpdateCheckResult.Available -> {
                        availableUpdate = result.update
                        viewModel.setUpdateAvailable(
                            updateInfo = StartUpdatePromptInfo(
                                versionName = result.update.versionName,
                                buildNumber = result.update.buildNumber,
                            ),
                            showPrompt = promptIfAvailable,
                        )
                    }
                    UpdateCheckResult.UpToDate -> {
                        availableUpdate = null
                        viewModel.setUpdateAvailable(updateInfo = null, showPrompt = false)
                        if (showUpToDate) {
                            Toast.makeText(
                                this@StartActivity,
                                getString(R.string.update_none_found),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    UpdateCheckResult.Skipped -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isFinishing || isDestroyed || viewModel.uiState.value.isClosingApp) return@launch
                if (showUpToDate) {
                    Toast.makeText(
                        this@StartActivity,
                        error.message ?: getString(R.string.update_check_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                if (showUpToDate && !viewModel.uiState.value.isClosingApp) {
                    viewModel.setProgressMessage(null)
                }
            }
        }
    }

    private fun downloadAndInstall(update: AvailableAppUpdate) {
        if (viewModel.uiState.value.isClosingApp) return
        viewModel.setProgressMessage(StartStrings.UPDATE_DOWNLOADING_PROGRESS)
        val appContext = applicationContext
        updateDownloadJob?.cancel()
        updateDownloadJob = lifecycleScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    AppUpdateManager.downloadApk(appContext, update)
                }
                if (isFinishing || isDestroyed || viewModel.uiState.value.isClosingApp) return@launch
                viewModel.setProgressMessage(null)
                pendingApk = apk
                if (!AppUpdateManager.canInstallPackages(this@StartActivity)) {
                    installSourceSettings.launch(
                        AppUpdateManager.installSourceSettingsIntent(this@StartActivity),
                    )
                } else {
                    openInstaller(apk)
                }
            } catch (error: CancellationException) {
                if (!viewModel.uiState.value.isClosingApp) {
                    viewModel.setProgressMessage(null)
                }
                throw error
            } catch (error: Exception) {
                if (!viewModel.uiState.value.isClosingApp) {
                    viewModel.setProgressMessage(null)
                }
                if (isFinishing || isDestroyed || viewModel.uiState.value.isClosingApp) return@launch
                Toast.makeText(
                    this@StartActivity,
                    error.message ?: getString(R.string.update_download_failed),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun openInstaller(apk: File) {
        pendingApk = null
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(intent)
    }

    private fun closeApplication() {
        if (!viewModel.beginClosingApp()) return
        val context = applicationContext
        updateCheckJob?.cancel()
        updateDownloadJob?.cancel()
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ProjectDataJsonStore.awaitPendingSync()
                    SurveyDatabaseProvider.flushAndClose()
                    UserProfileStore.flush(context)
                    WhatsNewPreferences.repository(context).flush()
                    flushSharedPreferences(context)
                }
                removeAllTasksAndExit(context)
            } catch (error: CancellationException) {
                SurveyDatabaseProvider.resumeAfterFailedClose()
                throw error
            } catch (error: Exception) {
                Log.e("StartActivity", "Athena veilig afsluiten mislukt", error)
                SurveyDatabaseProvider.resumeAfterFailedClose()
                if (isDestroyed || isFinishing) return@launch
                viewModel.cancelClosingAppOnFailure()
                Toast.makeText(
                    this@StartActivity,
                    getString(R.string.exit_failed_toast),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun removeAllTasksAndExit(context: Context) {
        var removedViaAppTasks = false
        val appTasks = context.getSystemService(ActivityManager::class.java)?.appTasks.orEmpty()
        appTasks.forEach { task ->
            runCatching { task.setExcludeFromRecents(true) }
            if (runCatching { task.finishAndRemoveTask() }.isSuccess) {
                removedViaAppTasks = true
            }
        }
        if (!removedViaAppTasks && !isDestroyed) {
            finishAffinity()
            finishAndRemoveTask()
        }
    }

    private fun flushSharedPreferences(context: Context) {
        listOf("athena_storage", "app_updates", "survey_state", PREFS_START_UI).forEach { name ->
            val saved = context.getSharedPreferences(name, MODE_PRIVATE).edit().commit()
            if (!saved) throw IOException("Voorkeuren '$name' konden niet worden weggeschreven")
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "be.npmiddenkust.athena.OPEN_SETTINGS"
        const val EXTRA_SHOW_WELCOME_ON_LAUNCH = "be.npmiddenkust.athena.SHOW_WELCOME_ON_LAUNCH"
        private const val PREFS_START_UI = "athena_start_ui"
    }
}
