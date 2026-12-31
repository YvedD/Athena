package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.ProjectDataSyncManager
import be.npmiddenkust.athena.ProtocolConstants
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.StationVisitRepository
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.WeatherService
import be.npmiddenkust.athena.data.WeatherSnapshot
import be.npmiddenkust.athena.platform.ProtocolAudioController
import be.npmiddenkust.athena.platform.ProtocolSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Uitkomst van een aanvraag om een veldprotocol te starten vanaf de huidige GPS-positie.
 */
sealed interface ProtocolStartCheckResult {
    data class AlreadyActive(val stationPoint: GeoCoordinate?) : ProtocolStartCheckResult
    data object AlreadyStarting : ProtocolStartCheckResult
    data object NeedLocationPermission : ProtocolStartCheckResult
    data object WaitingForGpsFix : ProtocolStartCheckResult
    data class InvalidUtm(val message: String) : ProtocolStartCheckResult
    data class ReadyToLaunch(
        val request: PendingProtocolStart,
        val reusedStationMessage: String? = null,
    ) : ProtocolStartCheckResult

    data class ConfirmNewStation(
        val regularAnchor: StationAnchorResolver.CanonicalStation,
        val distanceMeters: Double,
        val candidateStart: PendingProtocolStart,
    ) : ProtocolStartCheckResult
}

/**
 * Effecten die door [ProtocolSessionCoordinator.onProtocolSnapshotChanged] worden teruggegeven
 * zodat [FieldMapViewModel] de UI-state en dialogen deterministisch kan bijwerken.
 */
data class ProtocolTransitionEffects(
    val sessionReset: Boolean = false,
    val autoOpenPickRequest: ProtocolOwlPickRequest? = null,
    val collapseOverlay: Boolean? = null,
    val clearPickRequest: Boolean = false,
    val clearProtocolSimultaneousSession: Boolean = false,
    val clearGpsWaitBanner: Boolean = false,
    val autoFinalizeStation: AutoFinalizeStationRequest? = null,
    val requestRoundSelection: SelectRoundRequest? = null,
)

data class AutoFinalizeStationRequest(
    val snapshot: ProtocolSnapshot,
    val outcome: String,
    val notes: String,
    val roundNumber: Int,
    val toastFormat: ((StationVisitEntity) -> String)? = null,
)

/**
 * Domeincoördinator voor het volledige levenscyclusbeheer van een Steenuil-veldprotocol:
 * - starten op exacte GPS-standplaats (met 75m hergebruik / bevestiging bij nieuw afspeelpunt)
 * - direct eenmalig opslaan als [StationVisitEntity.OUTCOME_IN_PROGRESS]
 * - automatische start bij eerste GPS-fix
 * - reactiefase en exacte reactielatentie (spraak, prikmodus, snelkeuze `+1`, noodstop)
 * - bosuil-noodstop, pauzeren en stoppen inclusief info-popups (`master`-commit `e5e0645`)
 * - synchronisatie met [ProtocolAudioController] en [ProjectDataSyncManager]
 */
@OptIn(ExperimentalTime::class)
class ProtocolSessionCoordinator(
    private val fieldVisitRepository: FieldSurveyVisitRepository,
    private val stationVisitRepository: StationVisitRepository,
    private val protocolAudioController: ProtocolAudioController,
    private val projectDataSyncManager: ProjectDataSyncManager? = null,
    private val onProjectDataChanged: () -> Unit = {},
) {
    var trackedProtocolStartedAtMillis: Long = 0L
        private set
    var lastObservedProtocolPhase: ProtocolPhase = ProtocolPhase.IDLE
        private set
    var protocolSessionObservationCount: Int = 0
        private set
    var protocolSessionInitialTriggerUsed: Boolean = false
        private set
    var stationVisitRecordedForSessionMillis: Long = 0L
        private set
    var pendingAutoStartOnFirstGpsFix: Boolean = false
        private set
    var isStartingProtocol: Boolean = false
        private set
    var isResolvingProtocolStation: Boolean = false
        private set

    fun cancelWaitingForGpsFix() {
        pendingAutoStartOnFirstGpsFix = false
    }

    fun markInitialTriggerUsed() {
        protocolSessionInitialTriggerUsed = true
    }

    fun incrementSessionObservationCount(): Int {
        protocolSessionObservationCount++
        return protocolSessionObservationCount
    }

    fun markStationVisitRecorded(startedAtMillis: Long) {
        stationVisitRecordedForSessionMillis = startedAtMillis
    }

    fun clearStationVisitRecordedIfMatches(startedAtMillis: Long) {
        if (stationVisitRecordedForSessionMillis == startedAtMillis) {
            stationVisitRecordedForSessionMillis = 0L
        }
    }

    fun resolveAnchoredObservationStation(
        gpsPoint: GeoCoordinate?,
        liveProtocol: ProtocolSnapshot,
        stationVisits: List<StationVisitEntity>,
        observations: List<ObservationEntity>,
    ): ResolvedObservationStation? {
        if (liveProtocol.phase.isActive &&
            FieldMapHelpers.hasValidStationCoordinates(
                liveProtocol.stationLatitude,
                liveProtocol.stationLongitude,
            )
        ) {
            val cell = UtmUtil.cellFor(liveProtocol.stationLatitude, liveProtocol.stationLongitude)
            return ResolvedObservationStation(
                point = GeoCoordinate(liveProtocol.stationLatitude, liveProtocol.stationLongitude),
                utmCode = liveProtocol.stationUtmCode.ifBlank { cell?.hok.orEmpty() },
                quadrant = liveProtocol.stationQuadrant.ifBlank { cell?.kwadrant.orEmpty() },
                stationVisitId = liveProtocol.stationVisitId,
                isFromActiveProtocol = true,
            )
        }
        val live = gpsPoint?.takeIf {
            FieldMapHelpers.hasValidStationCoordinates(it.latitude, it.longitude)
        } ?: return null

        val snapped = StationAnchorResolver.buildIndex(stationVisits, observations)
            .snapStation(live.latitude, live.longitude)
        if (snapped != null) {
            val cell = UtmUtil.cellFor(snapped.latitude, snapped.longitude)
            return ResolvedObservationStation(
                point = GeoCoordinate(snapped.latitude, snapped.longitude),
                utmCode = snapped.utmCode.ifBlank { cell?.hok.orEmpty() },
                quadrant = snapped.quadrant.ifBlank { cell?.kwadrant.orEmpty() },
                stationVisitId = "",
                isFromActiveProtocol = false,
            )
        }
        val cell = UtmUtil.cellFor(live.latitude, live.longitude)
        return ResolvedObservationStation(
            point = live,
            utmCode = cell?.hok.orEmpty(),
            quadrant = cell?.kwadrant.orEmpty(),
            stationVisitId = "",
            isFromActiveProtocol = false,
        )
    }

    fun resolveTriggerPhaseForVoice(snapshot: ProtocolSnapshot): String = when (snapshot.phase) {
        ProtocolPhase.READY -> ProtocolConstants.TRIGGER_SPONTANEOUS
        ProtocolPhase.PLAYBACK,
        ProtocolPhase.PAUSED -> ProtocolConstants.TRIGGER_PLAYBACK
        ProtocolPhase.POST_LISTEN ->
            if (protocolSessionObservationCount == 0 && snapshot.lastTriggerPhase.isNotBlank()) {
                snapshot.lastTriggerPhase
            } else {
                ProtocolConstants.TRIGGER_POST_LISTEN
            }
        else -> ""
    }

    fun resolveLatencySecondsForVoice(
        snapshot: ProtocolSnapshot,
        triggerPhase: String,
        observedAtMillis: Long,
    ): Int {
        if (triggerPhase == ProtocolConstants.TRIGGER_SPONTANEOUS) return -1
        if (snapshot.phase == ProtocolPhase.POST_LISTEN &&
            protocolSessionObservationCount == 0 &&
            snapshot.lastLatencySeconds >= 0
        ) {
            return snapshot.lastLatencySeconds
        }
        return if (snapshot.playbackStartedAtMillis > 0L) {
            ((observedAtMillis - snapshot.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }
    }

    suspend fun evaluateProtocolStart(
        currentLocation: GeoCoordinate?,
        hasLocationPermission: Boolean,
        currentProtocol: ProtocolSnapshot,
    ): ProtocolStartCheckResult {
        if (currentProtocol.phase.isActive) {
            pendingAutoStartOnFirstGpsFix = false
            val stationPoint = if (FieldMapHelpers.hasValidStationCoordinates(
                    currentProtocol.stationLatitude,
                    currentProtocol.stationLongitude,
                )
            ) {
                GeoCoordinate(currentProtocol.stationLatitude, currentProtocol.stationLongitude)
            } else {
                null
            }
            return ProtocolStartCheckResult.AlreadyActive(stationPoint)
        }
        if (isStartingProtocol || isResolvingProtocolStation) {
            return ProtocolStartCheckResult.AlreadyStarting
        }
        if (!hasLocationPermission) {
            pendingAutoStartOnFirstGpsFix = true
            return ProtocolStartCheckResult.NeedLocationPermission
        }
        val fix = currentLocation?.takeIf {
            FieldMapHelpers.hasValidStationCoordinates(it.latitude, it.longitude)
        }
        if (fix == null) {
            pendingAutoStartOnFirstGpsFix = true
            return ProtocolStartCheckResult.WaitingForGpsFix
        }
        pendingAutoStartOnFirstGpsFix = false
        return resolveStationForProtocolStart(fix)
    }

    suspend fun resolveStationForProtocolStart(point: GeoCoordinate): ProtocolStartCheckResult {
        if (protocolAudioController.snapshot.value.phase.isActive ||
            isStartingProtocol ||
            isResolvingProtocolStation
        ) {
            return ProtocolStartCheckResult.AlreadyStarting
        }
        val cell = UtmUtil.cellFor(point.latitude, point.longitude)
            ?: return ProtocolStartCheckResult.InvalidUtm(
                "Het UTM-hok van de GPS-positie kon niet worden bepaald.",
            )

        isResolvingProtocolStation = true
        return try {
            val resolution = withContext(Dispatchers.IO) {
                fieldVisitRepository.resolveProtocolStart(
                    latitude = point.latitude,
                    longitude = point.longitude,
                    utmCode = cell.hok,
                    quadrant = cell.kwadrant,
                )
            }
            if (protocolAudioController.snapshot.value.phase.isActive) {
                return ProtocolStartCheckResult.AlreadyStarting
            }
            when (resolution) {
                is StationAnchorResolver.ProtocolStartResolution.ReuseExisting -> {
                    val anchor = resolution.anchor
                    val anchoredUtm = anchor.utmCode.ifBlank { cell.hok }
                    val anchoredQuad = anchor.quadrant.ifBlank { cell.kwadrant }
                    val prefix = if (anchor.isPlannedStation) {
                        "Vooraf verkend afspeelpunt gebruikt"
                    } else {
                        "Gekend afspeelpunt hergebruikt"
                    }
                    ProtocolStartCheckResult.ReadyToLaunch(
                        request = PendingProtocolStart(
                            latitude = anchor.latitude,
                            longitude = anchor.longitude,
                            utmCode = anchoredUtm,
                            quadrant = anchoredQuad,
                        ),
                        reusedStationMessage = "$prefix " +
                            "(UTM $anchoredUtm · kwadrant ${anchoredQuad.ifBlank { "-" }})",
                    )
                }
                is StationAnchorResolver.ProtocolStartResolution.OutsideRegularStation -> {
                    ProtocolStartCheckResult.ConfirmNewStation(
                        regularAnchor = resolution.regularAnchor,
                        distanceMeters = resolution.distanceMeters,
                        candidateStart = PendingProtocolStart(
                            latitude = point.latitude,
                            longitude = point.longitude,
                            utmCode = cell.hok,
                            quadrant = cell.kwadrant,
                        ),
                    )
                }
                StationAnchorResolver.ProtocolStartResolution.NewStation -> {
                    ProtocolStartCheckResult.ReadyToLaunch(
                        request = PendingProtocolStart(
                            latitude = point.latitude,
                            longitude = point.longitude,
                            utmCode = cell.hok,
                            quadrant = cell.kwadrant,
                        ),
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ProtocolStartCheckResult.ReadyToLaunch(
                request = PendingProtocolStart(
                    latitude = point.latitude,
                    longitude = point.longitude,
                    utmCode = cell.hok,
                    quadrant = cell.kwadrant,
                ),
            )
        } finally {
            isResolvingProtocolStation = false
        }
    }

    /**
     * Legt de exacte standplaats eenmalig vast als [StationVisitEntity.OUTCOME_IN_PROGRESS]
     * en start daarna [ProtocolAudioController.startProtocol].
     */
    suspend fun launchProtocol(
        request: PendingProtocolStart,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): StationVisitEntity? {
        if (isStartingProtocol || protocolAudioController.snapshot.value.phase.isActive) {
            return null
        }
        isStartingProtocol = true
        return try {
            val savedVisit = withContext(Dispatchers.IO) {
                stationVisitRepository.startStationVisit(
                    utmCode = request.utmCode,
                    quadrant = request.quadrant,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    startedAtMillis = nowMillis,
                )
            }
            projectDataSyncManager?.syncAsync()
            onProjectDataChanged()
            protocolAudioController.startProtocol(
                latitude = request.latitude,
                longitude = request.longitude,
                utmCode = request.utmCode,
                quadrant = request.quadrant,
                stationVisitId = savedVisit.id,
            )
            savedVisit
        } finally {
            isStartingProtocol = false
        }
    }

    /**
     * Snelkeuze-actie (`quickPickLittleOwl`, `master`-commit `e5e0645`):
     * pauzeert tijdens een actief protocol direct `PLAYBACK` (indien actief) en bouwt meteen
     * een [ProtocolOwlPickRequest] voor Steenuil met exacte reactiefase en latentie.
     */
    fun quickPickLittleOwl(
        snapshot: ProtocolSnapshot,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): ProtocolOwlPickRequest? {
        if (!snapshot.phase.isActive) return null
        if (snapshot.phase == ProtocolPhase.PLAYBACK) {
            protocolAudioController.pause()
        }
        val triggerPhase = resolveTriggerPhaseForVoice(snapshot)
        val latencySeconds = resolveLatencySecondsForVoice(snapshot, triggerPhase, nowMillis)
        return ProtocolOwlPickRequest(
            stationLatitude = snapshot.stationLatitude,
            stationLongitude = snapshot.stationLongitude,
            stationUtmCode = snapshot.stationUtmCode,
            stationQuadrant = snapshot.stationQuadrant,
            protocolStartedAtMillis = snapshot.protocolStartedAtMillis.takeIf { it > 0L } ?: nowMillis,
            observedAtMillis = nowMillis,
            triggerPhase = triggerPhase,
            responseLatencySeconds = latencySeconds,
            species = FieldMapHelpers.SPECIES_LITTLE_OWL,
            note = if (triggerPhase == ProtocolConstants.TRIGGER_SPONTANEOUS) {
                "Playback overgeslagen: bij aankomst al roepende Steenuilen"
            } else {
                ""
            },
            isProtocolObservation = true,
            stationVisitId = snapshot.stationVisitId,
        )
    }

    fun createOwlPickRequest(
        snapshot: ProtocolSnapshot,
        isExtra: Boolean,
        species: String,
        isProtocolObservation: Boolean,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): ProtocolOwlPickRequest {
        val triggerPhase = if (!isExtra && snapshot.lastTriggerPhase.isNotBlank()) {
            snapshot.lastTriggerPhase
        } else if (snapshot.phase == ProtocolPhase.POST_LISTEN) {
            ProtocolConstants.TRIGGER_POST_LISTEN
        } else {
            ""
        }
        val latencySeconds = if (!isExtra && snapshot.lastLatencySeconds >= 0) {
            snapshot.lastLatencySeconds
        } else if (isExtra && snapshot.playbackStartedAtMillis > 0L && isProtocolObservation) {
            ((nowMillis - snapshot.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }
        val note = when {
            species.equals(FieldMapHelpers.SPECIES_TAWNY_OWL, ignoreCase = true) ->
                "Afgebroken wegens Bosuil (predatierisico)"
            triggerPhase == ProtocolConstants.TRIGGER_SPONTANEOUS ->
                "Playback overgeslagen: bij aankomst al roepende Steenuilen"
            !isExtra -> "Waarneming na noodstop van het protocol"
            else -> ""
        }
        return ProtocolOwlPickRequest(
            stationLatitude = snapshot.stationLatitude,
            stationLongitude = snapshot.stationLongitude,
            stationUtmCode = snapshot.stationUtmCode,
            stationQuadrant = snapshot.stationQuadrant,
            protocolStartedAtMillis = snapshot.protocolStartedAtMillis.takeIf { it > 0L } ?: nowMillis,
            observedAtMillis = nowMillis,
            triggerPhase = triggerPhase,
            responseLatencySeconds = latencySeconds,
            species = species,
            note = note,
            isProtocolObservation = isProtocolObservation,
            stationVisitId = snapshot.stationVisitId,
        )
    }

    fun playOrResume() {
        val phase = protocolAudioController.snapshot.value.phase
        if (phase == ProtocolPhase.READY || phase == ProtocolPhase.PAUSED) {
            protocolAudioController.playOrResume()
        }
    }

    /**
     * Pauzeert het afspelen en retourneert [ProtocolInfoPopupType.PAUSED] voor de uitleg-popup (`e5e0645`).
     */
    fun pausePlayback(): ProtocolInfoPopupType? {
        if (protocolAudioController.snapshot.value.phase != ProtocolPhase.PLAYBACK) return null
        protocolAudioController.pause()
        return ProtocolInfoPopupType.PAUSED
    }

    /**
     * Stopt het afspelen (noodstop) naar 5 min naluisteren en retourneert
     * [ProtocolInfoPopupType.STOPPED_POST_LISTEN] voor de uitleg-popup (`e5e0645`).
     */
    fun stopPlaybackAndPostListen(): ProtocolInfoPopupType? {
        if (!protocolAudioController.snapshot.value.phase.isPrePostListenActive) return null
        protocolAudioController.stopPlaybackAndPostListen()
        return ProtocolInfoPopupType.STOPPED_POST_LISTEN
    }

    fun abortForTawnyOwl() {
        if (protocolAudioController.snapshot.value.phase.isActive) {
            protocolAudioController.abortForTawnyOwl()
        }
    }

    fun finishEarly() {
        if (protocolAudioController.snapshot.value.phase.isActive) {
            protocolAudioController.finishEarly()
        }
    }

    fun cancelProtocol() {
        protocolAudioController.cancelProtocol()
    }

    fun resetToIdle() {
        protocolAudioController.resetToIdle()
    }

    /**
     * Verwerkt een fysieke Bluetooth HID-knop of Volume-Down trigger tijdens actief protocol.
     * Geeft `true` terug wanneer de trigger is afgehandeld.
     */
    fun handleHardwareTrigger(): Boolean {
        val phase = protocolAudioController.snapshot.value.phase
        return if (phase.isPrePostListenActive) {
            protocolAudioController.stopPlaybackAndPostListen()
            true
        } else {
            false
        }
    }

    fun resolveSessionRound(
        snapshot: ProtocolSnapshot,
        stationVisits: List<StationVisitEntity>,
    ): Int {
        if (snapshot.stationVisitId.isNotBlank()) {
            stationVisits
                .firstOrNull { it.id == snapshot.stationVisitId }
                ?.roundNumber
                ?.takeIf { it in 1..3 }
                ?.let { return it }
        }
        return 0
    }

    suspend fun onProtocolSnapshotChanged(
        snapshot: ProtocolSnapshot,
        currentActivePick: ProtocolOwlPickRequest?,
        stationVisits: List<StationVisitEntity>,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): ProtocolTransitionEffects {
        var sessionReset = false
        var autoOpenPick: ProtocolOwlPickRequest? = null
        var collapseOverlay: Boolean? = null
        var clearPick = false
        var clearProtocolSim = false
        var clearGpsWait = false
        var autoFinalize: AutoFinalizeStationRequest? = null
        var roundSelect: SelectRoundRequest? = null

        if (snapshot.protocolStartedAtMillis > 0L &&
            snapshot.protocolStartedAtMillis != trackedProtocolStartedAtMillis
        ) {
            trackedProtocolStartedAtMillis = snapshot.protocolStartedAtMillis
            protocolSessionObservationCount = 0
            protocolSessionInitialTriggerUsed = false
            stationVisitRecordedForSessionMillis = 0L
            lastObservedProtocolPhase = ProtocolPhase.IDLE
            sessionReset = true
            collapseOverlay = false
            clearPick = true
        }

        // Na Noodstop of Reeds roepend: direct naar 5 min POST_LISTEN + uillocatie-prikmodus
        if (snapshot.phase == ProtocolPhase.POST_LISTEN &&
            snapshot.lastTriggerPhase.isNotBlank() &&
            !protocolSessionInitialTriggerUsed &&
            protocolSessionObservationCount == 0 &&
            currentActivePick == null
        ) {
            protocolSessionInitialTriggerUsed = true
            autoOpenPick = createOwlPickRequest(
                snapshot = snapshot,
                isExtra = false,
                species = FieldMapHelpers.SPECIES_LITTLE_OWL,
                isProtocolObservation = true,
                nowMillis = nowMillis,
            )
            collapseOverlay = true
        }

        // Bosuil-stop: automatisch StationVisitEntity (ABORTED_TAWNY_OWL) opslaan
        if (snapshot.phase == ProtocolPhase.ABORTED_TAWNY_OWL) {
            if (lastObservedProtocolPhase != ProtocolPhase.ABORTED_TAWNY_OWL) {
                collapseOverlay = false
                if (currentActivePick?.species?.equals(FieldMapHelpers.SPECIES_TAWNY_OWL, ignoreCase = true) != true) {
                    clearPick = true
                }
            }
            if (snapshot.protocolStartedAtMillis > 0L &&
                stationVisitRecordedForSessionMillis != snapshot.protocolStartedAtMillis &&
                snapshot.stationUtmCode.isNotBlank()
            ) {
                stationVisitRecordedForSessionMillis = snapshot.protocolStartedAtMillis
                val existingRound = resolveSessionRound(snapshot, stationVisits)
                if (existingRound in 1..3) {
                    autoFinalize = AutoFinalizeStationRequest(
                        snapshot = snapshot,
                        outcome = StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL,
                        notes = "Afgebroken wegens Bosuil (predatierisico)",
                        roundNumber = existingRound,
                        toastFormat = { visit ->
                            "Bosuil-stop opgeslagen voor UTM ${visit.utmCode} · kw. ${visit.quadrant}"
                        },
                    )
                } else {
                    roundSelect = buildSelectRoundRequest(
                        snapshot = snapshot,
                        context = SelectRoundDialogContext.TAWNY_OWL_ABORT,
                        subtitle = "Kies tot welke telronde deze bosuil-afbreking behoort " +
                            "(UTM ${snapshot.stationUtmCode} · kw. ${snapshot.stationQuadrant.ifBlank { "-" }})",
                        nowMillis = nowMillis,
                    )
                }
            }
        }

        // Voltooid met reeds opgeslagen waarneming(en): leg standplaatsbezoek (OBSERVATION) vast
        if (snapshot.phase == ProtocolPhase.COMPLETED) {
            if (lastObservedProtocolPhase != ProtocolPhase.COMPLETED) {
                collapseOverlay = false
                clearPick = true
            }
            if (protocolSessionObservationCount > 0 &&
                snapshot.protocolStartedAtMillis > 0L &&
                stationVisitRecordedForSessionMillis != snapshot.protocolStartedAtMillis &&
                snapshot.stationUtmCode.isNotBlank()
            ) {
                stationVisitRecordedForSessionMillis = snapshot.protocolStartedAtMillis
                val existingRound = resolveSessionRound(snapshot, stationVisits)
                if (existingRound in 1..3) {
                    autoFinalize = AutoFinalizeStationRequest(
                        snapshot = snapshot,
                        outcome = StationVisitEntity.OUTCOME_OBSERVATION,
                        notes = "",
                        roundNumber = existingRound,
                    )
                } else {
                    roundSelect = buildSelectRoundRequest(
                        snapshot = snapshot,
                        context = SelectRoundDialogContext.COMPLETED_STATION_VISIT,
                        subtitle = "Kies tot welke telronde dit standplaatsbezoek behoort " +
                            "(UTM ${snapshot.stationUtmCode} · kw. ${snapshot.stationQuadrant.ifBlank { "-" }})",
                        nowMillis = nowMillis,
                    )
                }
            }
        }

        if (snapshot.phase == ProtocolPhase.IDLE) {
            clearPick = true
            clearProtocolSim = true
            collapseOverlay = false
        }

        if (snapshot.phase.isActive && pendingAutoStartOnFirstGpsFix) {
            pendingAutoStartOnFirstGpsFix = false
            clearGpsWait = true
        }

        lastObservedProtocolPhase = snapshot.phase
        return ProtocolTransitionEffects(
            sessionReset = sessionReset,
            autoOpenPickRequest = autoOpenPick,
            collapseOverlay = collapseOverlay,
            clearPickRequest = clearPick,
            clearProtocolSimultaneousSession = clearProtocolSim,
            clearGpsWaitBanner = clearGpsWait,
            autoFinalizeStation = autoFinalize,
            requestRoundSelection = roundSelect,
        )
    }

    suspend fun buildSelectRoundRequest(
        snapshot: ProtocolSnapshot,
        context: SelectRoundDialogContext,
        subtitle: String,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): SelectRoundRequest {
        val refMillis = snapshot.protocolStartedAtMillis.takeIf { it > 0L } ?: nowMillis
        val surveyYear = SurveyNightClock.surveyNightYear(refMillis)
        val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
        val existingRoundDates = withContext(Dispatchers.IO) {
            runCatching {
                fieldVisitRepository.existingRoundDatesForUtm(
                    year = surveyYear,
                    utmCode = snapshot.stationUtmCode,
                    excludeStationVisitId = snapshot.stationVisitId.takeIf(String::isNotBlank),
                )
            }.getOrDefault(emptyMap())
        }
        return SelectRoundRequest(
            title = "Telronde kiezen",
            subtitle = subtitle,
            utmCode = snapshot.stationUtmCode,
            surveyYear = surveyYear,
            surveyDate = surveyDate,
            existingRoundDatesByRound = existingRoundDates,
            excludeStationVisitId = snapshot.stationVisitId.takeIf(String::isNotBlank),
            context = context,
            protocolSnapshot = snapshot,
        )
    }

    suspend fun finalizeStationVisit(
        snapshot: ProtocolSnapshot,
        outcome: String,
        notes: String,
        roundNumber: Int,
        endedAtMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): StationVisitEntity? {
        val startedAt = snapshot.protocolStartedAtMillis.takeIf { it > 0L } ?: endedAtMillis
        val stationLat = snapshot.stationLatitude
        val stationLon = snapshot.stationLongitude
        val resolvedCell = UtmUtil.cellFor(stationLat, stationLon)
        val utmCode = snapshot.stationUtmCode.ifBlank { resolvedCell?.hok.orEmpty() }
        val quadrant = snapshot.stationQuadrant.ifBlank { resolvedCell?.kwadrant.orEmpty() }
        if (utmCode.isBlank()) return null

        val weather: WeatherSnapshot? = try {
            WeatherService.fetchSuspend(stationLat, stationLon)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

        val savedVisit = withContext(Dispatchers.IO) {
            if (snapshot.stationVisitId.isNotBlank()) {
                stationVisitRepository.finalizeStationVisit(
                    stationVisitId = snapshot.stationVisitId,
                    endedAtMillis = endedAtMillis,
                    playbackDurationSeconds = snapshot.totalPlaybackSecondsElapsed,
                    outcome = outcome,
                    weather = weather,
                    notes = notes,
                    roundNumber = roundNumber,
                )
            } else {
                stationVisitRepository.recordStationVisit(
                    utmCode = utmCode,
                    quadrant = quadrant,
                    latitude = stationLat,
                    longitude = stationLon,
                    startedAtMillis = startedAt,
                    endedAtMillis = endedAtMillis,
                    playbackDurationSeconds = snapshot.totalPlaybackSecondsElapsed,
                    outcome = outcome,
                    roundNumber = roundNumber,
                    weather = weather,
                    notes = notes,
                )
            }
        }
        projectDataSyncManager?.syncAsync()
        onProjectDataChanged()
        return savedVisit
    }

    suspend fun deleteStationVisitIfEmpty(stationVisitId: String): Boolean {
        if (stationVisitId.isBlank()) return false
        return withContext(Dispatchers.IO) {
            stationVisitRepository.deleteStationVisitIfEmpty(stationVisitId)
        }.also { deleted ->
            if (deleted) {
                projectDataSyncManager?.syncAsync()
                onProjectDataChanged()
            }
        }
    }

    companion object {
        fun buildProtocolInfoDialog(type: ProtocolInfoPopupType): FieldMapDialogState.ProtocolInfo =
            when (type) {
                ProtocolInfoPopupType.PAUSED -> FieldMapDialogState.ProtocolInfo(
                    type = type,
                    title = "Protocol gepauzeerd",
                    message = "Het afspelen staat op pauze. Wanneer je op ▶ Hervat tikt, gaat het " +
                        "protocolgeluid exact verder waar je gebleven was.",
                )
                ProtocolInfoPopupType.STOPPED_POST_LISTEN -> FieldMapDialogState.ProtocolInfo(
                    type = type,
                    title = "5 minuten naluisteren gestart",
                    message = "Het protocolgeluid is definitief gestopt en de 5 minuten naluisteren " +
                        "lopen nu. Tik op de kaart om roepende Steenuilen vast te leggen.",
                )
            }
    }
}
