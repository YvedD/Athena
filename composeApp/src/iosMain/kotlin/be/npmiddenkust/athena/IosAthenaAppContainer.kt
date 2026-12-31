package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaDatabaseFactory
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.IosFileStorage
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.PlannedStationRepository
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyRoundRepository
import be.npmiddenkust.athena.data.buildDatabase
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.administration.ImportSourceItem
import be.npmiddenkust.athena.map.IosMapRuntimeBridge
import be.npmiddenkust.athena.map.IosScreenBrightnessController
import be.npmiddenkust.athena.platform.IosFileStorageAndShare
import be.npmiddenkust.athena.platform.IosHardResetController
import be.npmiddenkust.athena.platform.IosLocationAndCompassProvider
import be.npmiddenkust.athena.platform.IosProtocolAudioController
import be.npmiddenkust.athena.platform.IosTtsSpeakerController
import be.npmiddenkust.athena.platform.IosVoiceCaptureController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.UIKit.UIApplication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Korte melding voor Glassmorph-toastweergave op iOS.
 */
data class IosToastMessage(
    val id: Long,
    val message: String,
    val isLong: Boolean,
)

@Serializable
private data class CachedRoutePointDto(
    val lat: Double,
    val lon: Double,
)

/**
 * Centrale iOS-dependencycontainer die alle `iosMain` platformcontrollers samenbrengt voor
 * [AthenaRootApp].
 *
 * Belangrijke App Store-garanties:
 * - Android-only GitHub APK-updater (`AppUpdateManager`) is volledig uitgeschakeld en verborgen
 *   (`isUpdateFeatureSupported = false`).
 * - Programmatisch afsluiten (`exitProcess`) wordt nooit aangeroepen (`isExitAppSupported = false`);
 *   een harde reset herstelt de root Compose-navigatiestate schoon naar [AthenaRoute.Start].
 */
class IosAthenaAppContainer {

    private val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }

    val database: AthenaDatabase = AthenaDatabaseFactory().buildDatabase()
    val preferencesProvider: AthenaPreferencesProvider = AthenaPreferencesProvider()
    val fileStorage: IosFileStorage = IosFileStorage()
    val fileStorageAndShare: IosFileStorageAndShare = IosFileStorageAndShare(fileStorage)

    val userProfileRepository: UserProfileRepository =
        UserProfileRepository(preferencesProvider.userProfileDataStore)
    val whatsNewRepository: WhatsNewRepository =
        WhatsNewRepository(preferencesProvider.whatsNewDataStore)
    val nightVisionPreferencesRepository: NightVisionPreferencesRepository =
        NightVisionPreferencesRepository(preferencesProvider.nightVisionDataStore)
    val projectDataIdentityRepository: ProjectDataIdentityRepository =
        ProjectDataIdentityRepository(preferencesProvider.projectDataMetaDataStore)

    val surveyRoundRepository: SurveyRoundRepository =
        SurveyRoundRepository(database, userProfileRepository)
    val fieldVisitRepository: FieldSurveyVisitRepository =
        FieldSurveyVisitRepository(database)
    val stationVisitRepository: StationVisitRepository =
        StationVisitRepository(database, fieldVisitRepository, surveyRoundRepository)
    val plannedStationRepository: PlannedStationRepository =
        PlannedStationRepository(database)
    val observationBatchRepository: ObservationBatchRepository =
        ObservationBatchRepository(database, fieldVisitRepository, surveyRoundRepository)
    val surveyExportCoordinator: SurveyExportCoordinator =
        SurveyExportCoordinator(database, userProfileRepository, fileStorage)
    val exchangePackageBuilder: ExchangePackageBuilder =
        ExchangePackageBuilder(database, userProfileRepository, projectDataIdentityRepository, fileStorage)
    val coordinatorImportRepository: CoordinatorImportRepository =
        CoordinatorImportRepository(database)
    val projectDataSyncManager: ProjectDataSyncManager = ProjectDataSyncManager(
        database = database,
        userProfileRepository = userProfileRepository,
        identityRepository = projectDataIdentityRepository,
        fileStorage = fileStorage,
    )

    val locationAndCompassProvider: IosLocationAndCompassProvider = IosLocationAndCompassProvider()
    val voiceCaptureController: IosVoiceCaptureController = IosVoiceCaptureController(externalScope = appScope)
    val protocolAudioController: IosProtocolAudioController = IosProtocolAudioController(externalScope = appScope)
    val ttsSpeakerController: IosTtsSpeakerController = IosTtsSpeakerController()

    private val _resetTrigger = MutableStateFlow(0)
    val resetTrigger: StateFlow<Int> = _resetTrigger.asStateFlow()

    private val _toastMessage = MutableStateFlow<IosToastMessage?>(null)
    val toastMessage: StateFlow<IosToastMessage?> = _toastMessage.asStateFlow()
    private var toastCounter: Long = 0L

    private val _importItemsFlow = MutableSharedFlow<List<ImportSourceItem>>(extraBufferCapacity = 4)

    val hardResetController: IosHardResetController = IosHardResetController(
        databaseProvider = { database },
        isProtocolActiveProvider = { protocolAudioController.snapshot.value.phase.isActive },
        preferencesProvider = preferencesProvider,
        fileStorageAndShare = fileStorageAndShare,
        onMapThemeReset = {
            IosScreenBrightnessController.setRedLightDimming(false)
        },
        onResetRootNavigation = {
            _resetTrigger.value = _resetTrigger.value + 1
        },
    )

    val dependencies: AthenaAppDependencies = AthenaAppDependencies(
        surveyDao = database.surveyDao(),
        coordinatorDao = database.coordinatorDao(),
        fieldVisitRepository = fieldVisitRepository,
        stationVisitRepository = stationVisitRepository,
        plannedStationRepository = plannedStationRepository,
        observationBatchRepository = observationBatchRepository,
        surveyExportCoordinator = surveyExportCoordinator,
        exchangePackageBuilder = exchangePackageBuilder,
        coordinatorImportRepository = coordinatorImportRepository,
        userProfileRepository = userProfileRepository,
        whatsNewRepository = whatsNewRepository,
        nightVisionPreferencesRepository = nightVisionPreferencesRepository,
        fileStorage = fileStorage,
        projectDataSyncManager = projectDataSyncManager,
        locationAndCompassProvider = locationAndCompassProvider,
        voiceCaptureController = voiceCaptureController,
        protocolAudioController = protocolAudioController,
        ttsSpeakerController = ttsSpeakerController,
        hardResetController = hardResetController,
        // Android-only GitHub APK-updater & exit-knop volledig verborgen op iOS (App Store vereiste)
        isUpdateFeatureSupported = false,
        isExitAppSupported = false,
        isOfflineCacheSupported = false,
        isManualStoragePickerSupported = false,
        initialNightVisionMode = NightVisionMode.DAY,
        onProjectDataChanged = { projectDataSyncManager.syncAsync() },
    )

    val platformHost: AthenaPlatformHost = AthenaPlatformHost(
        showMessage = { message, isLong ->
            showToast(message, isLong)
        },
        openProtocolPdf = {
            fileStorageAndShare.openProtocolPdf(onError = { showToast(it, isLong = true) })
        },
        openStoragePicker = {
            // Op iOS wordt Documents/Athena automatisch gebruikt zonder SAF-mappenkiezer
        },
        checkForUpdates = {
            // Uitgeschakeld op iOS (updates verlopen uitsluitend via TestFlight / App Store)
        },
        exitApp = {
            // Uitgeschakeld op iOS (Apple App Store Guideline 2.5.1)
        },
        requestLocationPermission = {
            locationAndCompassProvider.requestLocationPermission()
        },
        requestAudioPermission = {
            voiceCaptureController.requestPermissions()
        },
        requestNotificationPermission = { _, onReady ->
            onReady()
        },
        setKeepScreenOn = { keepOn ->
            dispatch_async(dispatch_get_main_queue()) {
                UIApplication.sharedApplication.idleTimerDisabled = keepOn
            }
        },
        setRedLightWindowDimming = { enabled ->
            IosScreenBrightnessController.setRedLightDimming(enabled)
        },
        persistNightVisionMode = { mode ->
            appScope.launch {
                val modeName = when (mode) {
                    NightVisionMode.DAY -> "DAY"
                    NightVisionMode.DARK -> "DARK"
                    NightVisionMode.RED_LIGHT -> "RED_LIGHT"
                }
                nightVisionPreferencesRepository.saveSelectedModeName(
                    modeName = modeName,
                    isRedLight = mode == NightVisionMode.RED_LIGHT,
                )
            }
        },
        exportSurveyManually = { payload ->
            fileStorageAndShare.shareSurveyExport(
                payload = payload,
                onError = { showToast(it, isLong = true) },
            )
        },
        exportExchangeEmail = { profile, pkg ->
            fileStorageAndShare.shareExchangePackage(
                pkg = pkg,
                profile = profile,
                onError = { showToast(it, isLong = true) },
            )
        },
        exportExchangeJson = { pkg ->
            fileStorageAndShare.shareExchangePackage(
                pkg = pkg,
                profile = null,
                onError = { showToast(it, isLong = true) },
            )
        },
        openImportFilePicker = {
            fileStorageAndShare.pickJsonFiles(
                allowMultiple = true,
                onPicked = { pickedFiles ->
                    val items = pickedFiles.map { file ->
                        ImportSourceItem(
                            displayName = file.displayName,
                            loadRawJson = { file.rawJson },
                        )
                    }
                    _importItemsFlow.tryEmit(items)
                },
                onError = { showToast(it, isLong = true) },
            )
        },
        importItemsFlow = _importItemsFlow.asSharedFlow(),
        persistCachedRoute = { points, _ ->
            val dto = points.map { CachedRoutePointDto(it.latitude, it.longitude) }
            val encoded = json.encodeToString(dto)
            fileStorage.writeText(
                folder = "logs",
                fileName = CACHED_ROUTE_FILE_NAME,
                content = encoded,
                atomic = true,
            )
        },
        loadCachedRoutePolyline = {
            val raw = fileStorage.readText("logs", CACHED_ROUTE_FILE_NAME)
            if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching {
                    json.decodeFromString<List<CachedRoutePointDto>>(raw)
                        .map { GeoCoordinate(it.lat, it.lon) }
                        .filter { it.isValid }
                }.getOrDefault(emptyList())
            }
        },
    )

    init {
        IosMapRuntimeBridge.configureDefaultRuntime()
        appScope.launch {
            fileStorage.ensureStructure()
        }
    }

    fun showToast(message: String, isLong: Boolean = false) {
        _toastMessage.value = IosToastMessage(
            id = ++toastCounter,
            message = message,
            isLong = isLong,
        )
    }

    fun dismissToast(id: Long) {
        if (_toastMessage.value?.id == id) {
            _toastMessage.value = null
        }
    }

    fun release() {
        locationAndCompassProvider.stopUpdates()
        voiceCaptureController.release()
        protocolAudioController.release()
        ttsSpeakerController.release()
        IosScreenBrightnessController.setRedLightDimming(false)
        appScope.cancel()
    }

    companion object {
        private const val CACHED_ROUTE_FILE_NAME = "cached_navigation_route.json"
    }
}
