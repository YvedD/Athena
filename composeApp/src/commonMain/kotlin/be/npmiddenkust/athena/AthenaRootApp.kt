package be.npmiddenkust.athena

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import be.npmiddenkust.athena.data.AthenaFileStorage
import be.npmiddenkust.athena.data.CoordinatorDao
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.PlannedStationRepository
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.administration.ImportSourceItem
import be.npmiddenkust.athena.feature.fieldmap.FieldMapLaunchMode
import be.npmiddenkust.athena.feature.fieldmap.PendingProtocolStart
import be.npmiddenkust.athena.feature.navigation.NavigationTargetSpec
import be.npmiddenkust.athena.feature.observations.manager.ObservationRecordMode
import be.npmiddenkust.athena.feature.reposition.RepositionMode
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.platform.HardResetController
import be.npmiddenkust.athena.platform.LocationAndCompassProvider
import be.npmiddenkust.athena.platform.ProtocolAudioController
import be.npmiddenkust.athena.platform.TtsSpeakerController
import be.npmiddenkust.athena.platform.VoiceCaptureController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Alle 12 schermen van Athena binnen de gedeelde Compose Multiplatform root-navigatie
 * (identieke app-flow op zowel Android als iOS).
 */
sealed interface AthenaRoute {
    data object Start : AthenaRoute
    data object ScoutStations : AthenaRoute
    data class FieldMap(
        val launchMode: FieldMapLaunchMode = FieldMapLaunchMode.DEFAULT,
    ) : AthenaRoute

    data object Observations : AthenaRoute
    data class ObservationManager(
        val mode: ObservationRecordMode,
        val recordId: String,
    ) : AthenaRoute

    data class Administration(
        val focusProfile: Boolean = false,
    ) : AthenaRoute

    data object CoordinatorOverview : AthenaRoute
    data class LocationReposition(
        val mode: RepositionMode,
        val observationId: String = "",
        val stationVisitId: String = "",
    ) : AthenaRoute

    data object AssignedRoute : AthenaRoute
    data class Navigation(
        val routeMode: RouteMode,
        val targets: List<NavigationTargetSpec>,
    ) : AthenaRoute

    data object Settings : AthenaRoute
    data class UtmBlockPicker(
        val initialSelectedBlocks: List<String>,
        val homePoint: GeoCoordinate? = null,
    ) : AthenaRoute

    data class HomeLocationPicker(
        val initialPoint: GeoCoordinate? = null,
    ) : AthenaRoute
}

/**
 * Gedeelde afhankelijkheden voor [AthenaRootApp], aangeleverd door de Android- of iOS-entrypoint.
 */
data class AthenaAppDependencies(
    val surveyDao: SurveyDao,
    val coordinatorDao: CoordinatorDao,
    val fieldVisitRepository: FieldSurveyVisitRepository,
    val stationVisitRepository: StationVisitRepository,
    val plannedStationRepository: PlannedStationRepository? = null,
    val observationBatchRepository: ObservationBatchRepository,
    val surveyExportCoordinator: SurveyExportCoordinator,
    val exchangePackageBuilder: ExchangePackageBuilder,
    val coordinatorImportRepository: CoordinatorImportRepository,
    val userProfileRepository: UserProfileRepository,
    val whatsNewRepository: WhatsNewRepository,
    val nightVisionPreferencesRepository: NightVisionPreferencesRepository,
    val fileStorage: AthenaFileStorage? = null,
    val projectDataSyncManager: ProjectDataSyncManager? = null,
    val locationAndCompassProvider: LocationAndCompassProvider,
    val voiceCaptureController: VoiceCaptureController,
    val protocolAudioController: ProtocolAudioController,
    val ttsSpeakerController: TtsSpeakerController,
    val hardResetController: HardResetController? = null,
    val isUpdateFeatureSupported: Boolean = false,
    val isExitAppSupported: Boolean = true,
    val isOfflineCacheSupported: Boolean = false,
    val isManualStoragePickerSupported: Boolean = false,
    val initialNightVisionMode: NightVisionMode = NightVisionMode.DAY,
    val subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    val onProjectDataChanged: () -> Unit = {},
)

/**
 * Platform-callbacks vanuit [AthenaRootApp] naar de host-Activity (Android) of UIViewController (iOS).
 */
data class AthenaPlatformHost(
    val showMessage: (message: String, isLong: Boolean) -> Unit = { _, _ -> },
    val openProtocolPdf: () -> Unit = {},
    val openStoragePicker: () -> Unit = {},
    val checkForUpdates: () -> Unit = {},
    val exitApp: () -> Unit = {},
    val requestLocationPermission: () -> Unit = {},
    val requestAudioPermission: () -> Unit = {},
    val requestNotificationPermission: (PendingProtocolStart, onReady: () -> Unit) -> Unit = { _, onReady -> onReady() },
    val setKeepScreenOn: (Boolean) -> Unit = {},
    val setRedLightWindowDimming: (Boolean) -> Unit = {},
    val persistNightVisionMode: (NightVisionMode) -> Unit = {},
    val exportSurveyManually: (SurveyExportPayload) -> Unit = {},
    val exportExchangeEmail: (UserProfile, BuiltExchangePackage) -> Unit = { _, _ -> },
    val exportExchangeJson: (BuiltExchangePackage) -> Unit = {},
    val openImportFilePicker: () -> Unit = {},
    val importItemsFlow: Flow<List<ImportSourceItem>>? = null,
    val persistCachedRoute: suspend (List<GeoCoordinate>, RouteMode) -> Unit = { _, _ -> },
    val loadCachedRoutePolyline: suspend () -> List<GeoCoordinate> = { emptyList() },
)

/**
 * Gedeelde Compose Multiplatform root-applicatie met een interne navigatiestack over alle
 * 12 schermen van Athena.
 */
@Composable
fun AthenaRootApp(
    dependencies: AthenaAppDependencies,
    platformHost: AthenaPlatformHost = AthenaPlatformHost(),
    initialRoute: AthenaRoute = AthenaRoute.Start,
    resetTrigger: StateFlow<Int>? = null,
) {
    val backStack = remember(initialRoute) { mutableStateListOf(initialRoute) }
    var activeNightVisionMode by remember { mutableStateOf(dependencies.initialNightVisionMode) }
    var pickedUtmBlocksResult by remember { mutableStateOf<List<String>?>(null) }
    var pickedHomeLocationResult by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
    var managerReloadCounter by remember { mutableStateOf(0) }
    var sessionGeneration by remember { mutableStateOf(0) }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger == null) return@LaunchedEffect
        var initialObserved = false
        resetTrigger.collect {
            if (!initialObserved) {
                initialObserved = true
                return@collect
            }
            backStack.clear()
            backStack.add(AthenaRoute.Start)
            activeNightVisionMode = NightVisionMode.DAY
            platformHost.setRedLightWindowDimming(false)
            pickedUtmBlocksResult = null
            pickedHomeLocationResult = null
            managerReloadCounter = 0
            sessionGeneration++
        }
    }

    fun push(route: AthenaRoute) {
        backStack.add(route)
    }

    fun pop() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun popToStart() {
        backStack.clear()
        backStack.add(AthenaRoute.Start)
    }

    val currentRoute = backStack.lastOrNull() ?: AthenaRoute.Start

    AthenaGlassTheme(nightVisionMode = activeNightVisionMode) {
        when (currentRoute) {
            AthenaRoute.Start -> StartRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                sessionKey = sessionGeneration,
                onNavigate = ::push,
            )

            AthenaRoute.ScoutStations -> ScoutStationsRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onBack = ::pop,
            )

            is AthenaRoute.FieldMap -> FieldMapRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onNightVisionChanged = { mode ->
                    activeNightVisionMode = mode
                    platformHost.persistNightVisionMode(mode)
                    platformHost.setRedLightWindowDimming(mode == NightVisionMode.RED_LIGHT)
                },
                onNavigate = ::push,
                onPopToStart = ::popToStart,
            )

            AthenaRoute.Observations -> ObservationsRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                onBack = ::pop,
                onNavigate = ::push,
            )

            is AthenaRoute.ObservationManager -> ObservationManagerRouteHost(
                route = currentRoute,
                reloadToken = managerReloadCounter,
                dependencies = dependencies,
                platformHost = platformHost,
                onBack = ::pop,
                onNavigate = ::push,
            )

            is AthenaRoute.Administration -> AdministrationRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                onBack = ::pop,
                onOpenTotalMap = { push(AthenaRoute.CoordinatorOverview) },
            )

            AthenaRoute.CoordinatorOverview -> CoordinatorOverviewRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onBack = ::pop,
            )

            is AthenaRoute.LocationReposition -> RepositionRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onSavedAndClose = {
                    managerReloadCounter++
                    pop()
                },
                onCancel = ::pop,
            )

            AthenaRoute.AssignedRoute -> AssignedRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onBack = ::pop,
                onStartNavigation = { mode, targets ->
                    push(AthenaRoute.Navigation(mode, targets))
                },
            )

            is AthenaRoute.Navigation -> NavigationRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onNightVisionChanged = { mode ->
                    activeNightVisionMode = mode
                    platformHost.persistNightVisionMode(mode)
                    platformHost.setRedLightWindowDimming(mode == NightVisionMode.RED_LIGHT)
                },
                onCloseToStart = ::popToStart,
            )

            AthenaRoute.Settings -> SettingsRouteHost(
                dependencies = dependencies,
                platformHost = platformHost,
                pendingUtmBlocks = pickedUtmBlocksResult,
                onConsumePendingUtmBlocks = { pickedUtmBlocksResult = null },
                pendingHomeLocation = pickedHomeLocationResult,
                onConsumePendingHomeLocation = { pickedHomeLocationResult = null },
                onBack = ::pop,
                onNavigate = ::push,
            )

            is AthenaRoute.UtmBlockPicker -> UtmBlockPickerRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onBack = ::pop,
                onFinished = { codes ->
                    pickedUtmBlocksResult = codes
                    pop()
                },
            )

            is AthenaRoute.HomeLocationPicker -> HomeLocationPickerRouteHost(
                route = currentRoute,
                dependencies = dependencies,
                platformHost = platformHost,
                activeNightVisionMode = activeNightVisionMode,
                onBack = ::pop,
                onFinished = { lat, lon, label ->
                    pickedHomeLocationResult = Triple(lat, lon, label)
                    pop()
                },
            )
        }
    }
}
