package be.npmiddenkust.athena

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.administration.AdministrationScreen
import be.npmiddenkust.athena.feature.administration.AdministrationUiEvent
import be.npmiddenkust.athena.feature.administration.AdministrationViewModel
import be.npmiddenkust.athena.feature.administration.ImportSourceItem
import be.npmiddenkust.athena.platform.AndroidHardResetController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdministrationActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "AdministrationActivity"
        const val EXTRA_FOCUS_PROFILE = "be.npmiddenkust.athena.FOCUS_PROFILE"
    }

    private var pendingManualExchangePackage: BuiltExchangePackage? = null
    private var pendingManualSurveyExport: SurveyExportPayload? = null

    private val viewModel: AdministrationViewModel by viewModels {
        val focusProfile = intent.getBooleanExtra(EXTRA_FOCUS_PROFILE, false)
        intent.removeExtra(EXTRA_FOCUS_PROFILE)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = applicationContext
                val db = SurveyDatabaseProvider.database(appContext)
                val prefs = AthenaPreferencesProvider(appContext)
                val userProfileRepo = UserProfileStore.repository(appContext)
                val fileStorage = AthenaStorage.fileStorage(appContext)
                return AdministrationViewModel(
                    userProfileRepository = userProfileRepo,
                    exchangePackageBuilder = ExchangePackageBuilder(
                        database = db,
                        userProfileRepository = userProfileRepo,
                        identityRepository = ProjectDataIdentityRepository(prefs.projectDataMetaDataStore),
                        fileStorage = fileStorage,
                    ),
                    coordinatorImportRepository = CoordinatorImportRepository(db),
                    surveyExportCoordinator = SurveyExportCoordinator(
                        database = db,
                        userProfileRepository = userProfileRepo,
                        fileStorage = fileStorage,
                    ),
                    fileStorage = fileStorage,
                    hardResetController = AndroidHardResetController(
                        context = appContext,
                        databaseProvider = { SurveyDatabaseProvider.database(appContext) },
                        isProtocolActiveProvider = { ProtocolSessionController.state.value.phase.isActive },
                    ),
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                    focusProfileOnLoad = focusProfile,
                ) as T
            }
        }
    }

    private val openImportDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isEmpty()) return@registerForActivityResult
            val appContext = applicationContext
            val items = uris.map { uri ->
                val displayName = CoordinatorImportManager.resolveDisplayName(appContext, uri)
                ImportSourceItem(
                    displayName = displayName,
                    loadRawJson = { CoordinatorImportManager.readRawJsonFromUri(appContext, uri) },
                )
            }
            viewModel.startImportQueue(items)
        }

    private val createExchangeJsonLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(AthenaExchangeManager.MIME_TYPE_JSON)) { uri ->
            savePendingManualExchangeJson(uri)
        }

    private val createCsvDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.CSV.mimeType)) { uri ->
            savePendingManualSurveyExport(uri)
        }

    private val createGeoJsonDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.GEOJSON.mimeType)) { uri ->
            savePendingManualSurveyExport(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            LaunchedEffect(Unit) {
                viewModel.events.collect(::handleUiEvent)
            }

            AthenaGlassTheme {
                AdministrationScreen(
                    uiState = uiState,
                    onBackClick = { finish() },
                    onFormChange = viewModel::onFormChange,
                    onRoleSelected = viewModel::onRoleSelected,
                    onSaveRoleSettingsClick = viewModel::onSaveRoleSettings,
                    onScopeSelected = viewModel::onScopeSelected,
                    onYearSelected = viewModel::onYearSelected,
                    onToggleRound = viewModel::onToggleRound,
                    onToggleUtm = viewModel::onToggleUtm,
                    onEmailToCoordinatorClick = viewModel::onEmailToCoordinatorClick,
                    onSaveExchangeJsonClick = viewModel::onSaveExchangeJsonClick,
                    onExportScientificClick = viewModel::onExportScientificSurvey,
                    onImportSubmissionsClick = viewModel::onImportSubmissionsClick,
                    onScanImportsFolderClick = viewModel::onScanImportsFolderClick,
                    onOpenTotalMapClick = viewModel::onOpenCoordinatorTotalMapClick,
                    onIncludeOwnDataChanged = viewModel::onIncludeOwnDataChanged,
                    onExportConsolidatedClick = viewModel::onExportCoordinatorDataset,
                    onRequestDeleteSubmission = viewModel::onRequestDeleteSubmission,
                    onSelectImportStrategy = viewModel::onSelectImportStrategy,
                    onConfirmImportItem = viewModel::onConfirmImportItem,
                    onSkipImportItem = viewModel::onSkipImportItem,
                    onConfirmDeleteSubmission = viewModel::onConfirmDeleteSubmission,
                    onDismissDeleteSubmission = viewModel::onDismissDeleteSubmission,
                    onRequestHardResetClick = viewModel::onRequestHardReset,
                    onAdvanceHardResetStep = viewModel::onAdvanceHardResetStep,
                    onDismissHardResetDialog = viewModel::onDismissHardResetDialog,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    private fun handleUiEvent(event: AdministrationUiEvent) {
        when (event) {
            is AdministrationUiEvent.ShowMessage -> showToast(event.message, event.isLong)
            is AdministrationUiEvent.LaunchEmailExchange -> launchEmailForExchange(event.profile, event.pkg)
            is AdministrationUiEvent.RequestManualExchangeSave -> launchManualExchangeSave(event.pkg)
            is AdministrationUiEvent.RequestManualSurveyExport -> launchManualSurveyExport(event.payload)
            AdministrationUiEvent.RequestImportDocumentPicker -> launchImportPicker()
            AdministrationUiEvent.OpenCoordinatorTotalMap -> {
                startActivity(Intent(this, CoordinatorOverviewMapActivity::class.java))
            }
        }
    }

    private fun launchEmailForExchange(profile: UserProfile, built: BuiltExchangePackage) {
        lifecycleScope.launch {
            try {
                val cached = AthenaExchangeManager.cacheBuiltPackage(applicationContext, built)
                if (isFinishing || isDestroyed) return@launch
                val launched = AthenaExchangeManager.launchEmailIntent(this@AdministrationActivity, profile, cached)
                if (!launched) {
                    showToast(getString(R.string.admin_email_no_app_found), isLong = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verzenden van uitwisselingspakket per e-mail mislukt", e)
                showToast(e.message ?: getString(R.string.admin_exchange_failed), isLong = true)
            }
        }
    }

    private fun launchManualExchangeSave(built: BuiltExchangePackage) {
        pendingManualExchangePackage = built
        try {
            createExchangeJsonLauncher.launch(built.fileName)
        } catch (_: ActivityNotFoundException) {
            pendingManualExchangePackage = null
            lifecycleScope.launch {
                runCatching { AthenaExchangeManager.cacheBuiltPackage(applicationContext, built) }
                    .onSuccess { cached ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = AthenaExchangeManager.MIME_TYPE_JSON
                            putExtra(Intent.EXTRA_SUBJECT, cached.fileName)
                            putExtra(Intent.EXTRA_STREAM, cached.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            startActivity(Intent.createChooser(shareIntent, getString(R.string.admin_email_chooser_title)))
                        } catch (_: ActivityNotFoundException) {
                            showToast(getString(R.string.admin_exchange_failed), isLong = true)
                        }
                    }
                    .onFailure { showToast(getString(R.string.admin_exchange_failed), isLong = true) }
            }
        }
    }

    private fun savePendingManualExchangeJson(uri: Uri?) {
        val built = pendingManualExchangePackage
        pendingManualExchangePackage = null
        if (built == null || uri == null || isFinishing || isDestroyed) return
        lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(applicationContext, uri, built.jsonContent)
                if (!isFinishing && !isDestroyed) {
                    showToast(getString(R.string.admin_exchange_saved_manual_format, built.fileName), isLong = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatig opslaan van uitwisselingsbestand mislukt", e)
                showToast(e.message ?: getString(R.string.admin_exchange_failed), isLong = true)
            }
        }
    }

    private fun launchManualSurveyExport(payload: SurveyExportPayload) {
        pendingManualSurveyExport = payload
        try {
            when (payload.format) {
                SurveyExportFormat.CSV -> createCsvDocumentLauncher.launch(payload.fileName)
                SurveyExportFormat.GEOJSON -> createGeoJsonDocumentLauncher.launch(payload.fileName)
            }
        } catch (_: ActivityNotFoundException) {
            pendingManualSurveyExport = null
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = payload.format.mimeType
                putExtra(Intent.EXTRA_SUBJECT, payload.fileName)
                putExtra(Intent.EXTRA_TEXT, payload.content)
            }
            try {
                startActivity(Intent.createChooser(shareIntent, getString(R.string.observations_export_share_title)))
            } catch (_: ActivityNotFoundException) {
                showToast(getString(R.string.observations_export_failed), isLong = true)
            }
        }
    }

    private fun savePendingManualSurveyExport(uri: Uri?) {
        val payload = pendingManualSurveyExport
        pendingManualSurveyExport = null
        if (payload == null || uri == null || isFinishing || isDestroyed) return
        lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(applicationContext, uri, payload.content)
                if (!isFinishing && !isDestroyed) {
                    showToast(getString(R.string.observations_export_manual_saved_format, payload.fileName), isLong = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatige wetenschappelijke export mislukt", e)
                showToast(e.message ?: getString(R.string.observations_export_failed), isLong = true)
            }
        }
    }

    private fun launchImportPicker() {
        try {
            openImportDocumentsLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Geen bestandsbeheerder beschikbaar voor JSON-import", e)
            showToast(getString(R.string.admin_load_failed), isLong = true)
        }
    }

    private fun showToast(message: String, isLong: Boolean) {
        if (isFinishing || isDestroyed) return
        Toast.makeText(this, message, if (isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
}
