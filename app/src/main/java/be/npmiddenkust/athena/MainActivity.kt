package be.npmiddenkust.athena

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.fieldmap.FieldMapEvent
import be.npmiddenkust.athena.feature.fieldmap.FieldMapLaunchMode
import be.npmiddenkust.athena.feature.fieldmap.FieldMapScreen
import be.npmiddenkust.athena.feature.fieldmap.FieldMapViewModel
import be.npmiddenkust.athena.feature.fieldmap.PendingProtocolStart
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.platform.AndroidLocationAndCompassProvider
import be.npmiddenkust.athena.platform.AndroidProtocolAudioController
import be.npmiddenkust.athena.platform.AndroidVoiceCaptureController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Dunne Compose-host voor de Veldkaart & Overzichtskaart ([FieldMapScreen]), inclusief
 * Android runtime-permissies (`ACCESS_FINE_LOCATION`, `RECORD_AUDIO`, `POST_NOTIFICATIONS`,
 * `BLUETOOTH_CONNECT`), Bluetooth HID-knopondersteuning en roodlicht-nachtzichtmodus.
 */
class MainActivity : AppCompatActivity() {

    private var protocolControllerRef: AndroidProtocolAudioController? = null
    private var pendingNotificationProtocolStart: PendingProtocolStart? = null
    private var requestedBluetoothConnectOnce: Boolean = false

    private val viewModel: FieldMapViewModel by viewModels {
        val appContext = applicationContext
        val initialMode = resolveComposeNightMode()
        val subGridStyle = MapSubGridLineStyle.fromConfigString(
            getString(R.string.map_subgrid_500m_line_style),
        )
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SurveyDatabaseProvider.database(appContext)
                val fieldVisitRepo = FieldSurveyVisitRepository(db)
                val roundRepo = SurveyRoundStore.repository(appContext)
                val protocolCtrl = AndroidProtocolAudioController(
                    context = appContext,
                    protocolStateFlow = ProtocolSessionController.state,
                    onStartError = { ProtocolSessionController.setState(it) },
                    onResetToIdle = { ProtocolSessionController.resetToIdle() },
                )
                protocolControllerRef = protocolCtrl
                return FieldMapViewModel(
                    surveyDao = db.surveyDao(),
                    fieldVisitRepository = fieldVisitRepo,
                    stationVisitRepository = StationVisitRepository(db, fieldVisitRepo, roundRepo),
                    observationBatchRepository = ObservationBatchRepository(db, fieldVisitRepo, roundRepo),
                    userProfileRepository = UserProfileStore.repository(appContext),
                    nightVisionPreferencesRepository = NightVisionPreferencesRepository(
                        AthenaPreferencesProvider(appContext).nightVisionDataStore,
                    ),
                    locationAndCompassProvider = AndroidLocationAndCompassProvider(appContext),
                    voiceCaptureController = AndroidVoiceCaptureController(appContext),
                    protocolAudioController = protocolCtrl,
                    initialThemeMode = initialMode,
                    subGridLineStyle = subGridStyle,
                    onProjectDataChanged = { ProjectDataJsonStore.syncAsync(appContext) },
                    onPersistThemeMode = { mode ->
                        NightVisionHelper.setUserSelectedMode(appContext, toHelperMode(mode))
                    },
                ) as T
            }
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            viewModel.onLocationPermissionResult(granted)
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onAudioPermissionResult(granted)
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            val pending = pendingNotificationProtocolStart ?: return@registerForActivityResult
            pendingNotificationProtocolStart = null
            viewModel.proceedWithProtocolLaunch(pending)
        }

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Optionele permissie voor gekoppelde Bluetooth-speaker/HID-knop; protocol blijft altijd bruikbaar.
        }

    private val pickStorage: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (uri == null) {
                Toast.makeText(this, getString(R.string.storage_pick_folder_toast), Toast.LENGTH_LONG).show()
                launchStoragePicker()
                return@registerForActivityResult
            }
            lifecycleScope.launch {
                val ok = AthenaStorage.onTreePickedSuspend(applicationContext, uri)
                if (ok) {
                    ProjectDataJsonStore.syncAsync(this@MainActivity)
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this@MainActivity, getString(R.string.storage_ready_toast), Toast.LENGTH_SHORT).show()
                    }
                } else if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this@MainActivity, getString(R.string.storage_pick_folder_toast), Toast.LENGTH_LONG).show()
                    launchStoragePicker()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(appContext) }

        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val ready = AthenaStorage.isStorageReady(appContext)
                if (!ready && !isFinishing && !isDestroyed) {
                    launchStoragePicker()
                }
            }
            handleLaunchModeIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            LaunchedEffect(uiState.isRedLightMode) {
                NightVisionHelper.applyWindowNightDimming(
                    window = window,
                    redLightEnabled = uiState.isRedLightMode,
                    includeRedScrim = false,
                )
            }
            LaunchedEffect(viewModel) {
                viewModel.events.collect(::handleFieldMapEvent)
            }

            BackHandler(
                enabled = uiState.activeObservationEditor != null ||
                    uiState.simultaneousSession != null ||
                    uiState.activeOwlPickRequest != null ||
                    uiState.pendingLocationPick != null,
            ) {
                when {
                    uiState.activeObservationEditor != null -> viewModel.closeObservationEditor()
                    else -> viewModel.cancelActivePickOrSimultaneous()
                }
            }

            AthenaGlassTheme(nightVisionMode = uiState.themeMode) {
                FieldMapScreen(
                    uiState = uiState,
                    onMapViewportChanged = { center, zoom, box ->
                        viewModel.onMapViewportChanged(center, zoom, box)
                    },
                    onMapTap = { coord, bounds, w, h ->
                        viewModel.onMapTap(coord, bounds, w, h)
                    },
                    onMarkerClick = viewModel::onMarkerClick,
                    onSelectOverviewMode = viewModel::setOverviewMode,
                    onToggleSubGrid500m = viewModel::setShowSubGrid500m,
                    onSelectDayMode = viewModel::setDayMode,
                    onToggleRedLightMode = viewModel::setRedLightMode,
                    onToggleSatelliteMode = viewModel::setSatelliteMode,
                    onVoiceInputClick = viewModel::startVoiceCapture,
                    onVoiceHelpClick = viewModel::showVoiceInputHelp,
                    onCompassHelpClick = viewModel::showCompassCalibrationHelp,
                    onStartProtocolClick = {
                        ensureBluetoothConnectPermissionOnce()
                        viewModel.requestStartProtocol()
                    },
                    onManualObservationClick = viewModel::openManualObservation,
                    onCenterMapClick = viewModel::centerOnLocationOrStation,
                    onToggleMapRotationFreeze = viewModel::toggleMapRotationFrozen,
                    onCancelGpsWaitClick = viewModel::cancelGpsWaitForProtocol,
                    onUndoSimultaneousClick = viewModel::undoLastSimultaneousPoint,
                    onCancelPickOrSimultaneousClick = viewModel::cancelActivePickOrSimultaneous,
                    onToggleProtocolOverlayCollapsed = viewModel::toggleProtocolOverlayCollapsed,
                    onQuickPickLittleOwl = viewModel::quickPickLittleOwl,
                    onPlayOrResumeProtocol = viewModel::playOrResumeProtocol,
                    onPauseProtocol = viewModel::pauseProtocol,
                    onStopProtocolToPostListen = viewModel::stopPlaybackAndPostListen,
                    onCancelReadyProtocol = viewModel::cancelReadyProtocol,
                    onAddPostListenObservation = viewModel::startExtraProtocolObservation,
                    onFinishStationEarly = viewModel::finishProtocolEarly,
                    onAbortTawnyOwl = viewModel::abortForTawnyOwl,
                    onSaveNullVisit = viewModel::saveNullStationVisit,
                    onRegisterTawnyOwl = viewModel::startRegisterTawnyOwl,
                    onRequestCloseProtocol = viewModel::requestCloseProtocol,
                    onDismissDialog = viewModel::dismissDialog,
                    onOpenObservationManager = viewModel::openObservationManager,
                    onEditObservation = viewModel::openEditObservation,
                    onRequestDeleteObservation = viewModel::requestDeleteObservation,
                    onConfirmDeleteObservation = viewModel::confirmDeleteObservation,
                    onSaveObservationFromEditor = viewModel::saveObservationFromEditor,
                    onCloseObservationEditor = viewModel::closeObservationEditor,
                    onPickLocationForDraft = viewModel::requestPickLocationForDraft,
                    onStartMultiSimultaneousPlacement = viewModel::startMultiSimultaneousPlacement,
                    onConfirmSimultaneousPoint = viewModel::confirmSimultaneousPoint,
                    onRepickSimultaneousPoint = viewModel::repickSimultaneousPoint,
                    onConfirmNewStationStart = viewModel::confirmNewStationStart,
                    onSelectRound = viewModel::selectRoundForPendingDialog,
                    onConfirmDiscardProtocol = viewModel::confirmDiscardProtocol,
                    onOpenObservationsTab = {
                        startActivity(Intent(this@MainActivity, ObservationsActivity::class.java))
                    },
                    onOpenStartTab = {
                        startActivity(Intent(this@MainActivity, StartActivity::class.java))
                    },
                    onOpenAdministration = {
                        startActivity(Intent(this@MainActivity, AdministrationActivity::class.java))
                    },
                    onOpenSettings = {
                        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchModeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        ProjectDataJsonStore.syncAsync(this)
        viewModel.syncThemeModeFromHost(resolveComposeNightMode())
        viewModel.startHardwareTracking()
        NightVisionHelper.applyWindowNightDimming(
            window = window,
            redLightEnabled = viewModel.uiState.value.isRedLightMode,
            includeRedScrim = false,
        )
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, redLightEnabled = false)
        viewModel.stopHardwareTracking()
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, redLightEnabled = false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        protocolControllerRef?.release()
        protocolControllerRef = null
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isHardwareTriggerKey = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> true
            KeyEvent.KEYCODE_ENTER -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event?.device?.isExternal == true
            } else {
                event?.device != null && !event.device.isVirtual
            }
            else -> false
        }
        if (isHardwareTriggerKey && (event == null || event.repeatCount == 0)) {
            if (viewModel.onHardwareButtonPressed()) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleLaunchModeIntent(intent: Intent?) {
        val launchModeExtra = intent?.getStringExtra(EXTRA_LAUNCH_MODE)
        intent?.removeExtra(EXTRA_LAUNCH_MODE)
        val mode = when (launchModeExtra) {
            LAUNCH_MODE_START_PROTOCOL -> {
                ensureBluetoothConnectPermissionOnce()
                FieldMapLaunchMode.START_PROTOCOL
            }
            LAUNCH_MODE_OVERVIEW -> FieldMapLaunchMode.OVERVIEW
            else -> FieldMapLaunchMode.DEFAULT
        }
        viewModel.applyLaunchMode(mode)
    }

    private fun handleFieldMapEvent(event: FieldMapEvent) {
        when (event) {
            is FieldMapEvent.ShowMessage -> Toast.makeText(
                this,
                event.message,
                if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
            ).show()

            FieldMapEvent.RequestLocationPermission -> locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )

            FieldMapEvent.RequestAudioPermission ->
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)

            is FieldMapEvent.RequestNotificationPermission -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    pendingNotificationProtocolStart = event.pendingStart
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.proceedWithProtocolLaunch(event.pendingStart)
                }
            }

            is FieldMapEvent.OpenObservationManager -> startActivity(
                ObservationManagerActivity.createObservationIntent(this, event.observationId),
            )

            is FieldMapEvent.KeepScreenOnChanged -> {
                if (event.keepOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    private fun ensureBluetoothConnectPermissionOnce() {
        if (requestedBluetoothConnectOnce || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestedBluetoothConnectOnce = true
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    private fun launchStoragePicker() {
        if (isFinishing || isDestroyed) return
        try {
            pickStorage.launch(AthenaStorage.createPickerIntent())
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.storage_picker_unavailable_toast), Toast.LENGTH_LONG).show()
        }
    }

    private fun resolveComposeNightMode(): NightVisionMode =
        when (NightVisionHelper.resolveActiveMode(this)) {
            NightVisionHelper.MapThemeMode.DAY -> NightVisionMode.DAY
            NightVisionHelper.MapThemeMode.DARK -> NightVisionMode.DARK
            NightVisionHelper.MapThemeMode.RED_LIGHT -> NightVisionMode.RED_LIGHT
        }

    private fun toHelperMode(mode: NightVisionMode): NightVisionHelper.MapThemeMode =
        when (mode) {
            NightVisionMode.DAY -> NightVisionHelper.MapThemeMode.DAY
            NightVisionMode.DARK -> NightVisionHelper.MapThemeMode.DARK
            NightVisionMode.RED_LIGHT -> NightVisionHelper.MapThemeMode.RED_LIGHT
        }

    companion object {
        const val EXTRA_LAUNCH_MODE = "be.npmiddenkust.athena.LAUNCH_MODE"
        const val LAUNCH_MODE_START_PROTOCOL = "start_protocol"
        const val LAUNCH_MODE_OVERVIEW = "overview"
    }
}
