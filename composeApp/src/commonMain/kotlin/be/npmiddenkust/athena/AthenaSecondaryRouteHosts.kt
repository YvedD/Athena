package be.npmiddenkust.athena

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.navigation.AssignedRouteEvent
import be.npmiddenkust.athena.feature.navigation.AssignedRouteScreen
import be.npmiddenkust.athena.feature.navigation.AssignedRouteViewModel
import be.npmiddenkust.athena.feature.navigation.NavigationEvent
import be.npmiddenkust.athena.feature.navigation.NavigationScreen
import be.npmiddenkust.athena.feature.navigation.NavigationTargetSpec
import be.npmiddenkust.athena.feature.navigation.NavigationViewModel
import be.npmiddenkust.athena.feature.reposition.RepositionBaseMapLayer
import be.npmiddenkust.athena.feature.reposition.RepositionMapScreen
import be.npmiddenkust.athena.feature.reposition.RepositionUiEvent
import be.npmiddenkust.athena.feature.reposition.RepositionViewModel
import be.npmiddenkust.athena.feature.scout.ScoutStationsScreen
import be.npmiddenkust.athena.feature.scout.ScoutStationsViewModel
import be.npmiddenkust.athena.feature.scout.ScoutUiEvent
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerEvent
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerScreen
import be.npmiddenkust.athena.feature.settings.HomeLocationPickerViewModel
import be.npmiddenkust.athena.feature.settings.SettingsScreen
import be.npmiddenkust.athena.feature.settings.SettingsUiEvent
import be.npmiddenkust.athena.feature.settings.SettingsViewModel
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerEvent
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerScreen
import be.npmiddenkust.athena.feature.settings.UtmBlockPickerViewModel

@Composable
internal fun RepositionRouteHost(
    route: AthenaRoute.LocationReposition,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onSavedAndClose: () -> Unit,
    onCancel: () -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        val (layer, isRed) = when (activeNightVisionMode) {
            NightVisionMode.RED_LIGHT -> RepositionBaseMapLayer.DARK to true
            NightVisionMode.DARK -> RepositionBaseMapLayer.DARK to false
            NightVisionMode.DAY -> RepositionBaseMapLayer.SATELLITE to false
        }
        RepositionViewModel(
            mode = route.mode,
            observationId = route.observationId,
            stationVisitId = route.stationVisitId,
            surveyDao = dependencies.surveyDao,
            observationBatchRepository = dependencies.observationBatchRepository,
            initialBaseLayer = layer,
            initialRedLightEnabled = isRed,
            subGridLineStyle = dependencies.subGridLineStyle,
            onProjectDataChanged = dependencies.onProjectDataChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                RepositionUiEvent.CloseCancelled -> onCancel()
                is RepositionUiEvent.SavedAndClose -> {
                    platformHost.showMessage(event.message, false)
                    onSavedAndClose()
                }
                is RepositionUiEvent.ShowErrorAndClose -> {
                    platformHost.showMessage(event.message, true)
                    onCancel()
                }
                is RepositionUiEvent.ShowMessage -> platformHost.showMessage(event.message, true)
            }
        }
    }

    RepositionMapScreen(
        uiState = uiState,
        onBackClick = viewModel::onExitRequested,
        onSelectBaseLayer = viewModel::onSelectBaseLayer,
        onToggleRedLight = viewModel::onToggleRedLight,
        onRecenterClick = viewModel::onRecenterClick,
        onMapTap = viewModel::onMapTap,
        onMarkerClick = viewModel::onMarkerClick,
        onCameraChanged = viewModel::onCameraChanged,
        onSelectOwl = { id -> viewModel.onSelectOwl(id, panToOwl = true) },
        onResetSelectedClick = viewModel::onResetSelectedClick,
        onResetAllClick = viewModel::onResetAllClick,
        onProvisionalConfirmClick = viewModel::onProvisionalConfirmClick,
        onStationScopeChanged = viewModel::onStationScopeChanged,
        onFinalConfirmApplyClick = viewModel::onFinalConfirmApplyClick,
        onDismissDialog = viewModel::onDismissDialog,
        onConfirmDiscard = viewModel::onConfirmDiscard,
    )
}

@Composable
internal fun AssignedRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onBack: () -> Unit,
    onStartNavigation: (RouteMode, List<NavigationTargetSpec>) -> Unit,
) {
    val viewModel = remember(dependencies) {
        AssignedRouteViewModel(
            userProfileRepository = dependencies.userProfileRepository,
            surveyDao = dependencies.surveyDao,
            initialNightVisionMode = activeNightVisionMode,
            onPersistCachedRoute = platformHost.persistCachedRoute,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AssignedRouteEvent.NavigateBack -> onBack()
                is AssignedRouteEvent.LaunchNavigation -> {
                    val mode = runCatching { RouteMode.valueOf(event.modeName) }.getOrDefault(RouteMode.BICYCLE)
                    onStartNavigation(mode, event.targets)
                }
                is AssignedRouteEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                else -> Unit
            }
        }
    }

    AssignedRouteScreen(
        uiState = uiState,
        onBackClick = viewModel::onBackClick,
        onSelectRouteMode = viewModel::onSelectRouteMode,
        onSelectRoundTrip = viewModel::onSelectRoundTrip,
        onToggleBlockSelection = viewModel::onToggleBlockSelection,
        onCalculateRouteClick = viewModel::onCalculateRouteClick,
        onSavePngClick = viewModel::onSavePngClick,
        onStartNavigationClick = viewModel::onStartNavigationClick,
        onCacheOfflineMapClick = viewModel::onCacheOfflineMapClick,
        onCancelOfflineDownloadClick = viewModel::onCancelOfflineDownloadClick,
        showSavePngButton = false,
        showOfflineCacheButton = dependencies.isOfflineCacheSupported,
    )
}

@Composable
internal fun ScoutStationsRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onBack: () -> Unit,
) {
    val plannedRepo = dependencies.plannedStationRepository
    if (plannedRepo == null) {
        LaunchedEffect(Unit) {
            platformHost.showMessage("Verkenningsopslag is niet beschikbaar.", true)
            onBack()
        }
        return
    }
    val haptic = LocalHapticFeedback.current
    val viewModel = remember(dependencies) {
        ScoutStationsViewModel(
            plannedStationRepository = plannedRepo,
            surveyDao = dependencies.surveyDao,
            userProfileRepository = dependencies.userProfileRepository,
            locationAndCompassProvider = dependencies.locationAndCompassProvider,
            initialNightVisionMode = activeNightVisionMode,
            subGridLineStyle = dependencies.subGridLineStyle,
            onProjectDataChanged = dependencies.onProjectDataChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(viewModel) {
        viewModel.onHostResumed()
        onDispose {
            viewModel.onHostPaused()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ScoutUiEvent.NavigateBack -> onBack()
                ScoutUiEvent.RequestLocationPermission -> platformHost.requestLocationPermission()
                ScoutUiEvent.HapticGrab,
                ScoutUiEvent.HapticSaved,
                -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ScoutUiEvent.HapticQuadrantCrossed,
                ScoutUiEvent.HapticHistoricalSnap,
                -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                is ScoutUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
            }
        }
    }

    ScoutStationsScreen(
        uiState = uiState,
        onBackClick = viewModel::onBackClick,
        onCycleMapLayerClick = viewModel::onCycleMapLayerClick,
        onToggleCoverageDialog = viewModel::onToggleCoverageDialog,
        onDismissCoverageDialog = viewModel::onDismissCoverageDialog,
        onJumpToQuadrant = viewModel::onJumpToQuadrant,
        onToggleFollowGpsClick = viewModel::onToggleFollowGpsClick,
        onUserMapGesture = viewModel::onUserMapGesture,
        onCameraChanged = viewModel::onCameraChanged,
        onMapTap = viewModel::onMapTap,
        onMapLongPress = viewModel::onMapLongPress,
        onMarkerClick = viewModel::onMarkerClick,
        onMarkCurrentLocationClick = viewModel::onMarkCurrentLocationClick,
        onDraftPinGrabbed = viewModel::onDraftPinGrabbed,
        onDraftPinDragged = viewModel::onDraftPinDragged,
        onDraftPinReleased = viewModel::onDraftPinReleased,
        onResetDraftToGpsClick = viewModel::onResetDraftToGpsClick,
        onCancelDraftClick = viewModel::onCancelDraftClick,
        onConfirmSaveDraftClick = viewModel::onConfirmSaveDraftClick,
        onStartMoveSelectedStationClick = viewModel::onStartMoveSelectedStationClick,
        onRequestDeleteSelectedStationClick = viewModel::onRequestDeleteSelectedStationClick,
        onDismissSelectedStation = viewModel::onDismissSelectedStation,
        onConfirmDeleteStationClick = viewModel::onConfirmDeleteStationClick,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
    )
}

@Composable
internal fun NavigationRouteHost(
    route: AthenaRoute.Navigation,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onNightVisionChanged: (NightVisionMode) -> Unit,
    onCloseToStart: () -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        NavigationViewModel(
            routeMode = route.routeMode,
            targets = route.targets,
            locationProvider = dependencies.locationAndCompassProvider,
            ttsSpeaker = dependencies.ttsSpeakerController,
            initialNightVisionMode = activeNightVisionMode,
            loadCachedRoutePolyline = platformHost.loadCachedRoutePolyline,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(viewModel) {
        platformHost.setKeepScreenOn(true)
        viewModel.onHostResumed(activeNightVisionMode)
        onDispose {
            viewModel.onHostPaused()
            platformHost.setKeepScreenOn(false)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                NavigationEvent.RequestLocationPermission -> platformHost.requestLocationPermission()
                is NavigationEvent.SetRedLightPreference -> {
                    val next = if (event.enabled) NightVisionMode.RED_LIGHT else NightVisionMode.DARK
                    onNightVisionChanged(next)
                    viewModel.syncNightVisionMode(next)
                }
                NavigationEvent.CloseToStartScreen -> onCloseToStart()
                is NavigationEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
            }
        }
    }

    NavigationScreen(
        uiState = uiState,
        onToggleRedLightClick = viewModel::onToggleRedLightClick,
        onCameraZoomChanged = viewModel::onCameraZoomChanged,
        onSkipToNextStationClick = viewModel::onSkipToNextStationClick,
        onCloseNavigationClick = viewModel::onCloseNavigationClick,
    )
}

@Composable
internal fun SettingsRouteHost(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    pendingUtmBlocks: List<String>?,
    onConsumePendingUtmBlocks: () -> Unit,
    pendingHomeLocation: Triple<Double, Double, String>?,
    onConsumePendingHomeLocation: () -> Unit,
    onBack: () -> Unit,
    onNavigate: (AthenaRoute) -> Unit,
) {
    val viewModel = remember(dependencies) {
        SettingsViewModel(
            userProfileRepository = dependencies.userProfileRepository,
            fileStorage = dependencies.fileStorage,
            isOfflineCacheSupported = dependencies.isOfflineCacheSupported,
            isManualStoragePickerSupported = dependencies.isManualStoragePickerSupported,
            onProjectDataChanged = dependencies.onProjectDataChanged,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(pendingUtmBlocks) {
        if (pendingUtmBlocks != null) {
            viewModel.onUtmBlocksPickedFromMap(pendingUtmBlocks)
            onConsumePendingUtmBlocks()
        }
    }
    LaunchedEffect(pendingHomeLocation) {
        if (pendingHomeLocation != null) {
            viewModel.onHomeLocationPickedFromMap(
                pendingHomeLocation.first,
                pendingHomeLocation.second,
                pendingHomeLocation.third,
            )
            onConsumePendingHomeLocation()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsUiEvent.OpenUtmBlockPicker -> {
                    val home = if (event.homeLatitude != null && event.homeLongitude != null) {
                        GeoCoordinate(event.homeLatitude, event.homeLongitude)
                    } else null
                    onNavigate(AthenaRoute.UtmBlockPicker(event.selectedBlocks, home))
                }
                is SettingsUiEvent.OpenHomeLocationPicker -> {
                    val init = if (event.initialLatitude != null && event.initialLongitude != null) {
                        GeoCoordinate(event.initialLatitude, event.initialLongitude)
                    } else null
                    onNavigate(AthenaRoute.HomeLocationPicker(init))
                }
                SettingsUiEvent.RequestCurrentGpsForHome -> platformHost.requestLocationPermission()
                SettingsUiEvent.OpenAdminProfile -> onNavigate(AthenaRoute.Administration(focusProfile = true))
                SettingsUiEvent.OpenStoragePicker -> platformHost.openStoragePicker()
                is SettingsUiEvent.ShowMessage -> platformHost.showMessage(event.message, event.isLong)
                else -> Unit
            }
        }
    }

    SettingsScreen(
        uiState = uiState,
        onBackClick = onBack,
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

@Composable
internal fun UtmBlockPickerRouteHost(
    route: AthenaRoute.UtmBlockPicker,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onBack: () -> Unit,
    onFinished: (List<String>) -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        UtmBlockPickerViewModel(
            locationProvider = dependencies.locationAndCompassProvider,
            initialSelectedBlocks = route.initialSelectedBlocks,
            initialHomePoint = route.homePoint,
            initialRedLightEnabled = activeNightVisionMode == NightVisionMode.RED_LIGHT,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                UtmBlockPickerEvent.NavigateBack -> onBack()
                UtmBlockPickerEvent.RequestLocationPermission -> platformHost.requestLocationPermission()
                is UtmBlockPickerEvent.FinishWithSelectedBlocks -> onFinished(event.selectedCodes)
                is UtmBlockPickerEvent.ShowMessage -> platformHost.showMessage(event.message, false)
            }
        }
    }

    UtmBlockPickerScreen(
        uiState = uiState,
        onBackClick = viewModel::onBackClick,
        onMapTap = viewModel::onMapTap,
        onCameraChanged = viewModel::onCameraChanged,
        onSelectBaseLayer = viewModel::onSelectBaseLayer,
        onToggleRedLight = viewModel::onToggleRedLight,
        onMyLocationClick = viewModel::onMyLocationClick,
        onFocusSelectedBlock = viewModel::onFocusSelectedBlock,
        onRemoveSelectedBlock = viewModel::onRemoveSelectedBlock,
        onConfirmPendingBlock = viewModel::onConfirmPendingBlock,
        onDismissPendingBlock = viewModel::onDismissPendingBlock,
        onSaveClick = viewModel::onSaveClick,
    )
}

@Composable
internal fun HomeLocationPickerRouteHost(
    route: AthenaRoute.HomeLocationPicker,
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost,
    activeNightVisionMode: NightVisionMode,
    onBack: () -> Unit,
    onFinished: (Double, Double, String) -> Unit,
) {
    val viewModel = remember(route, dependencies) {
        HomeLocationPickerViewModel(
            locationProvider = dependencies.locationAndCompassProvider,
            initialPoint = route.initialPoint,
            initialRedLightEnabled = activeNightVisionMode == NightVisionMode.RED_LIGHT,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                HomeLocationPickerEvent.NavigateBack -> onBack()
                HomeLocationPickerEvent.RequestLocationPermission -> platformHost.requestLocationPermission()
                is HomeLocationPickerEvent.FinishWithSelection ->
                    onFinished(event.latitude, event.longitude, event.addressLabel)
                is HomeLocationPickerEvent.ShowMessage -> platformHost.showMessage(event.message, false)
            }
        }
    }

    HomeLocationPickerScreen(
        uiState = uiState,
        onBackClick = viewModel::onBackClick,
        onMapTap = viewModel::onMapTap,
        onSelectBaseLayer = viewModel::onSelectBaseLayer,
        onToggleRedLight = viewModel::onToggleRedLight,
        onUseCurrentGpsClick = viewModel::onUseCurrentGpsClick,
        onSaveClick = viewModel::onSaveClick,
    )
}
