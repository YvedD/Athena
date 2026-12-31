package be.npmiddenkust.athena

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.administration.AdministrationScreen
import be.npmiddenkust.athena.feature.administration.AdministrationUiEvent
import be.npmiddenkust.athena.feature.administration.AdministrationViewModel
import be.npmiddenkust.athena.feature.coordinator.CoordinatorMapLayerStyle
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewScreen
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewUiEvent
import be.npmiddenkust.athena.feature.coordinator.CoordinatorOverviewViewModel
import be.npmiddenkust.athena.feature.fieldmap.FieldMapEvent
import be.npmiddenkust.athena.feature.fieldmap.FieldMapLaunchMode
import be.npmiddenkust.athena.feature.fieldmap.FieldMapScreen
import be.npmiddenkust.athena.feature.fieldmap.FieldMapViewModel
import be.npmiddenkust.athena.feature.observations.list.ObservationsListScreen
import be.npmiddenkust.athena.feature.observations.list.ObservationsListUiEvent
import be.npmiddenkust.athena.feature.observations.list.ObservationsListViewModel
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerScreen
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerUiEvent
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerViewModel
import be.npmiddenkust.athena.feature.observations.manager.ObservationRecordMode
import be.npmiddenkust.athena.feature.observations.manager.RepositionMapMode
import be.npmiddenkust.athena.feature.reposition.RepositionMode
import be.npmiddenkust.athena.feature.start.StartNavigationDestination
import be.npmiddenkust.athena.feature.start.StartScreen
import be.npmiddenkust.athena.feature.start.StartUiEvent
import be.npmiddenkust.athena.feature.start.StartViewModel

@Composable
internal fun StartRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    sessionKey: Int = 0,
    onNavigate: (AthenaRoute) -> Unit,
) {
    val viewModel = remember(dependencies, sessionKey) {
        StartViewModel(
            userProfileRepository = dependencies.userProfileRepository,
            whatsNewRepository = dependencies.whatsNewRepository,
            fileStorage = dependencies.fileStorage,
            isUpdateFeatureSupported = dependencies.isUpdateFeatureSupported,
            isExitAppSupported = dependencies.isExitAppSupported,
        ).also {
            it.initialize(shouldShowDialogsOnLaunch = true, shouldOpenSettingsOnLaunch = false)
        }
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StartUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                is StartUiEvent.Navigate -> when (event.destination) {
                    StartNavigationDestination.SCOUT_STATIONS -> onNavigate(AthenaRoute.ScoutStations)
                    StartNavigationDestination.ASSIGNED_ROUTE -> onNavigate(AthenaRoute.AssignedRoute)
                    StartNavigationDestination.START_PROTOCOL ->
                        onNavigate(AthenaRoute.FieldMap(FieldMapLaunchMode.START_PROTOCOL))
                    StartNavigationDestination.OVERVIEW_AND_OBSERVATIONS ->
                        onNavigate(AthenaRoute.FieldMap(FieldMapLaunchMode.OVERVIEW))
                    StartNavigationDestination.OBSERVATIONS_LIST -> onNavigate(AthenaRoute.Observations)
                    StartNavigationDestination.COORDINATOR_OVERVIEW_MAP ->
                        onNavigate(AthenaRoute.CoordinatorOverview)
                    StartNavigationDestination.ADMINISTRATION ->
                        onNavigate(AthenaRoute.Administration(focusProfile = false))
                    StartNavigationDestination.ADMINISTRATION_FOCUS_PROFILE ->
                        onNavigate(AthenaRoute.Administration(focusProfile = true))
                    StartNavigationDestination.SETTINGS -> onNavigate(AthenaRoute.Settings)
                    StartNavigationDestination.STORAGE_PICKER -> platformHost.openStoragePicker()
                }
            }
        }
    }

    StartScreen(
        uiState = uiState,
        onWelcomeInfoClick = viewModel::onWelcomeInfoClicked,
        onWhatsNewInfoClick = viewModel::onWhatsNewInfoClicked,
        onOpenProtocolPdfClick = platformHost.openProtocolPdf,
        onSettingsClick = viewModel::onOpenSettingsClicked,
        onCheckUpdatesClick = platformHost.checkForUpdates,
        onScoutStationsClick = viewModel::onScoutStationsClicked,
        onStartNavigationClick = viewModel::onStartNavigationClicked,
        onStartProtocolClick = viewModel::onStartProtocolClicked,
        onOpenOverviewAndObservationsClick = viewModel::onOpenOverviewAndObservationsClicked,
        onOpenCoordinatorMapClick = viewModel::onOpenCoordinatorMapClicked,
        onOpenAdministrationClick = viewModel::onOpenAdministrationClicked,
        onExitAppClick = platformHost.exitApp,
        onWelcomeDontShowAgainChanged = viewModel::onWelcomeHiddenChanged,
        onDismissWelcomeDialog = viewModel::dismissWelcomeDialog,
        onWhatsNewDismissedChanged = viewModel::onWhatsNewDismissedChanged,
        onDismissWhatsNewDialog = viewModel::dismissWhatsNewDialog,
        onConfirmUpdateDownload = { viewModel.dismissUpdatePrompt() },
        onDismissUpdatePrompt = viewModel::dismissUpdatePrompt,
    )
}

@Composable
internal fun FieldMapRouteHost(
    route: AthenaRoute.FieldMap,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onNightVisionChanged: (NightVisionMode) -> Unit,
    onNavigate: (AthenaRoute) -> Unit,
    onPopToStart: () -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        FieldMapViewModel(
            surveyDao = dependencies.surveyDao,
            fieldVisitRepository = dependencies.fieldVisitRepository,
            stationVisitRepository = dependencies.stationVisitRepository,
            observationBatchRepository = dependencies.observationBatchRepository,
            userProfileRepository = dependencies.userProfileRepository,
            nightVisionPreferencesRepository = dependencies.nightVisionPreferencesRepository,
            locationAndCompassProvider = dependencies.locationAndCompassProvider,
            voiceCaptureController = dependencies.voiceCaptureController,
            protocolAudioController = dependencies.protocolAudioController,
            projectDataSyncManager = dependencies.projectDataSyncManager,
            initialThemeMode = activeNightVisionMode,
            subGridLineStyle = dependencies.subGridLineStyle,
            onProjectDataChanged = dependencies.onProjectDataChanged,
            onPersistThemeMode = onNightVisionChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(route) {
        viewModel.applyLaunchMode(route.launchMode)
    }
    DisposableEffect(viewModel) {
        viewModel.startHardwareTracking()
        onDispose {
            viewModel.stopHardwareTracking()
            platformHost.setKeepScreenOn(false)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FieldMapEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                FieldMapEvent.RequestLocationPermission -> platformHost.requestLocationPermission()
                FieldMapEvent.RequestAudioPermission -> platformHost.requestAudioPermission()
                is FieldMapEvent.RequestNotificationPermission ->
                    platformHost.requestNotificationPermission(event.pendingStart) {
                        viewModel.proceedWithProtocolLaunch(event.pendingStart)
                    }
                is FieldMapEvent.OpenObservationManager ->
                    onNavigate(AthenaRoute.ObservationManager(ObservationRecordMode.OBSERVATION, event.observationId))
                is FieldMapEvent.KeepScreenOnChanged -> platformHost.setKeepScreenOn(event.keepOn)
            }
        }
    }

    FieldMapScreen(
        uiState = uiState,
        onMapViewportChanged = { center, zoom, box -> viewModel.onMapViewportChanged(center, zoom, box) },
        onMapTap = { coord, bounds, w, h -> viewModel.onMapTap(coord, bounds, w, h) },
        onMarkerClick = viewModel::onMarkerClick,
        onSelectOverviewMode = viewModel::setOverviewMode,
        onToggleSubGrid500m = viewModel::setShowSubGrid500m,
        onSelectDayMode = viewModel::setDayMode,
        onToggleRedLightMode = viewModel::setRedLightMode,
        onToggleSatelliteMode = viewModel::setSatelliteMode,
        onVoiceInputClick = viewModel::startVoiceCapture,
        onVoiceHelpClick = viewModel::showVoiceInputHelp,
        onCompassHelpClick = viewModel::showCompassCalibrationHelp,
        onStartProtocolClick = viewModel::requestStartProtocol,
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
        onOpenObservationsTab = { onNavigate(AthenaRoute.Observations) },
        onOpenStartTab = onPopToStart,
        onOpenAdministration = { onNavigate(AthenaRoute.Administration()) },
        onOpenSettings = { onNavigate(AthenaRoute.Settings) },
    )
}

@Composable
internal fun ObservationsRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    onBack: () -> Unit,
    onNavigate: (AthenaRoute) -> Unit,
) {
    val viewModel = remember(dependencies) {
        ObservationsListViewModel(
            surveyDao = dependencies.surveyDao,
            observationBatchRepository = dependencies.observationBatchRepository,
            exportCoordinator = dependencies.surveyExportCoordinator,
            onProjectDataChanged = dependencies.onProjectDataChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ObservationsListUiEvent.OpenObservationManager ->
                    onNavigate(AthenaRoute.ObservationManager(ObservationRecordMode.OBSERVATION, event.observationId))
                is ObservationsListUiEvent.OpenStationVisitManager ->
                    onNavigate(AthenaRoute.ObservationManager(ObservationRecordMode.STATION_VISIT, event.stationVisitId))
                ObservationsListUiEvent.OpenAdministration -> onNavigate(AthenaRoute.Administration())
                is ObservationsListUiEvent.RequestManualExportSave -> platformHost.exportSurveyManually(event.payload)
                is ObservationsListUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
            }
        }
    }

    ObservationsListScreen(
        uiState = uiState,
        showTopBarAndBackdrop = true,
        onBackClick = onBack,
        onExportCsvClick = { viewModel.onExportClicked(SurveyExportFormat.CSV) },
        onExportGeoJsonClick = { viewModel.onExportClicked(SurveyExportFormat.GEOJSON) },
        onOpenAdministrationClick = viewModel::onOpenAdministrationClicked,
        onFilterModeSelected = viewModel::onFilterModeSelected,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onYearFilterSelected = viewModel::onYearFilterSelected,
        onRoundFilterSelected = viewModel::onRoundFilterSelected,
        onUtmBlockFilterSelected = viewModel::onUtmBlockFilterSelected,
        onClearAllFiltersClick = viewModel::onClearAllFilters,
        onManageItemClick = viewModel::onManageItemClicked,
        onRequestDeleteItemClick = viewModel::onRequestDeleteItem,
        onConfirmDeleteClick = viewModel::onConfirmDelete,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
    )
}

@Composable
internal fun ObservationManagerRouteHost(
    route: AthenaRoute.ObservationManager,
    reloadToken: Int,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    onBack: () -> Unit,
    onNavigate: (AthenaRoute) -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        ObservationManagerViewModel(
            mode = route.mode,
            recordId = route.recordId,
            surveyDao = dependencies.surveyDao,
            fieldVisitRepository = dependencies.fieldVisitRepository,
            observationBatchRepository = dependencies.observationBatchRepository,
            stationVisitRepository = dependencies.stationVisitRepository,
            onProjectDataChanged = dependencies.onProjectDataChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(reloadToken) {
        if (reloadToken > 0) viewModel.reloadAfterReposition()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ObservationManagerUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                is ObservationManagerUiEvent.CloseWithResult -> onBack()
                is ObservationManagerUiEvent.OpenRelatedObservation ->
                    onNavigate(AthenaRoute.ObservationManager(ObservationRecordMode.OBSERVATION, event.observationId))
                is ObservationManagerUiEvent.OpenRepositionMap -> {
                    val target = when (event.mode) {
                        RepositionMapMode.OWLS ->
                            AthenaRoute.LocationReposition(RepositionMode.OWLS, observationId = event.recordId)
                        RepositionMapMode.STATION_FOR_OBSERVATION ->
                            AthenaRoute.LocationReposition(RepositionMode.STATION, observationId = event.recordId)
                        RepositionMapMode.STATION_FOR_VISIT ->
                            AthenaRoute.LocationReposition(RepositionMode.STATION, stationVisitId = event.recordId)
                    }
                    onNavigate(target)
                }
            }
        }
    }

    ObservationManagerScreen(
        uiState = uiState,
        onBackClick = viewModel::onBackRequested,
        onObservationCodeChanged = viewModel::onObservationCodeChanged,
        onStationOutcomeSelected = viewModel::onStationOutcomeSelected,
        onPlaybackDurationChanged = viewModel::onPlaybackDurationChanged,
        onOpenDatePicker = viewModel::onOpenDatePicker,
        onDismissDatePicker = viewModel::onDismissDatePicker,
        onDatePicked = viewModel::onDatePicked,
        onOpenTimePicker = viewModel::onOpenTimePicker,
        onDismissTimePicker = viewModel::onDismissTimePicker,
        onTimePicked = viewModel::onTimePicked,
        onRoundSelected = viewModel::onRoundSelected,
        onSpeciesChipSelected = viewModel::onSpeciesChipSelected,
        onCustomSpeciesChanged = viewModel::onCustomSpeciesChanged,
        onBehaviorSelected = viewModel::onBehaviorSelected,
        onCountDelta = viewModel::onCountDelta,
        onTriggerPhaseSelected = viewModel::onTriggerPhaseSelected,
        onResponseLatencyChanged = viewModel::onResponseLatencyChanged,
        onHasTargetLocationChanged = viewModel::onHasTargetLocationChanged,
        onToggleManualOwlCoords = viewModel::onToggleManualOwlCoords,
        onOwlLatChanged = viewModel::onOwlLatChanged,
        onOwlLonChanged = viewModel::onOwlLonChanged,
        onRepositionOwlsClick = { viewModel.onRepositionMapClicked(RepositionMapMode.OWLS) },
        onToggleManualStationCoords = viewModel::onToggleManualStationCoords,
        onStationLatChanged = viewModel::onStationLatChanged,
        onStationLonChanged = viewModel::onStationLonChanged,
        onRepositionStationClick = {
            val mode = if (route.mode == ObservationRecordMode.OBSERVATION) {
                RepositionMapMode.STATION_FOR_OBSERVATION
            } else {
                RepositionMapMode.STATION_FOR_VISIT
            }
            viewModel.onRepositionMapClicked(mode)
        },
        onRelatedOwlClick = viewModel::onRelatedOwlClicked,
        onSimultaneousCheckedChanged = viewModel::onSimultaneousCheckedChanged,
        onSimultaneousPartnerToggle = viewModel::onSimultaneousPartnerToggled,
        onTemperatureChanged = viewModel::onTemperatureChanged,
        onPrecipitationChanged = viewModel::onPrecipitationChanged,
        onCloudCoverChanged = viewModel::onCloudCoverChanged,
        onMoonPhaseChanged = viewModel::onMoonPhaseChanged,
        onWindChanged = viewModel::onWindChanged,
        onWindBeaufortChanged = viewModel::onWindBeaufortChanged,
        onWindSpeedChanged = viewModel::onWindSpeedChanged,
        onNotesChanged = viewModel::onNotesChanged,
        onDeleteClick = viewModel::onDeleteClicked,
        onSaveClick = viewModel::onSaveClicked,
        onConfirmDialogAccepted = viewModel::onConfirmDialogAccepted,
        onDismissConfirmDialog = viewModel::onDismissConfirmDialog,
    )
}

@Composable
internal fun AdministrationRouteHost(
    route: AthenaRoute.Administration,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    onBack: () -> Unit,
    onOpenTotalMap: () -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        AdministrationViewModel(
            userProfileRepository = dependencies.userProfileRepository,
            exchangePackageBuilder = dependencies.exchangePackageBuilder,
            coordinatorImportRepository = dependencies.coordinatorImportRepository,
            surveyExportCoordinator = dependencies.surveyExportCoordinator,
            fileStorage = dependencies.fileStorage,
            hardResetController = dependencies.hardResetController,
            onProjectDataChanged = dependencies.onProjectDataChanged,
            focusProfileOnLoad = route.focusProfile,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel, platformHost.importItemsFlow) {
        platformHost.importItemsFlow?.collect { items ->
            if (items.isNotEmpty()) {
                viewModel.startImportQueue(items)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AdministrationUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                is AdministrationUiEvent.LaunchEmailExchange ->
                    platformHost.exportExchangeEmail(event.profile, event.pkg)
                is AdministrationUiEvent.RequestManualExchangeSave -> platformHost.exportExchangeJson(event.pkg)
                is AdministrationUiEvent.RequestManualSurveyExport -> platformHost.exportSurveyManually(event.payload)
                AdministrationUiEvent.RequestImportDocumentPicker -> platformHost.openImportFilePicker()
                AdministrationUiEvent.OpenCoordinatorTotalMap -> onOpenTotalMap()
            }
        }
    }

    AdministrationScreen(
        uiState = uiState,
        onBackClick = onBack,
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

@Composable
internal fun CoordinatorOverviewRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onBack: () -> Unit,
) {
    val viewModel = remember(dependencies) {
        val initialLayer = if (activeNightVisionMode == NightVisionMode.DAY) {
            CoordinatorMapLayerStyle.TOPO
        } else {
            CoordinatorMapLayerStyle.DARK
        }
        CoordinatorOverviewViewModel(
            coordinatorDao = dependencies.coordinatorDao,
            surveyDao = dependencies.surveyDao,
            userProfileRepository = dependencies.userProfileRepository,
            initialLayerStyle = initialLayer,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is CoordinatorOverviewUiEvent.ShowMessage) {
                platformHost.showMessage(event.message, false)
            }
        }
    }

    CoordinatorOverviewScreen(
        uiState = uiState,
        onBackClick = onBack,
        onToggleFilterPanel = viewModel::onToggleFilterPanel,
        onFitToBoundsClick = viewModel::onFitToBoundsClick,
        onSelectLayerStyle = viewModel::onSelectLayerStyle,
        onSelectYear = viewModel::onSelectYear,
        onSelectObserver = viewModel::onSelectObserver,
        onSelectRound = viewModel::onSelectRound,
        onToggleOwnSurveys = viewModel::onToggleOwnSurveys,
        onToggleStations = viewModel::onToggleStations,
        onToggleArrows = viewModel::onToggleArrows,
        onMapTap = viewModel::onMapTap,
        onCameraChanged = viewModel::onCameraChanged,
        onViewportSizeChanged = viewModel::onViewportSizeChanged,
        onPopupPrevClick = { viewModel.onPopupStep(-1) },
        onPopupNextClick = { viewModel.onPopupStep(+1) },
        onDismissPopup = viewModel::onDismissPopup,
    )
}
