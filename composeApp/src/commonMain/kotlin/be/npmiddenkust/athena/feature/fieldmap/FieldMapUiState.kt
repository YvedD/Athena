package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridRenderData
import be.npmiddenkust.athena.platform.DeviceLocationSnapshot
import be.npmiddenkust.athena.platform.ProtocolSnapshot
import be.npmiddenkust.athena.platform.VoiceCaptureState

/**
 * Standaard startpositie van de Veldkaart (Bredene, UTM DS9876).
 */
val DEFAULT_FIELD_MAP_CENTER = GeoCoordinate(51.238, 2.976)

/**
 * Onveranderlijke UI-toestand voor zowel de roterende Veldkaart als de Overzichtskaart,
 * inclusief protocol-overlay, thema/roodlicht/satelliet, GPS-lock-banner, simultane plaatsing,
 * spraakherkenning en actieve dialogen.
 */
@Immutable
data class FieldMapUiState(
    val mode: FieldMapMode = FieldMapMode.FIELDWORK,
    val themeMode: NightVisionMode = NightVisionMode.DAY,
    val isSatelliteMode: Boolean = false,
    val showSubGrid500m: Boolean = true,
    val subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    val camera: MapCameraSpec = MapCameraSpec(
        center = DEFAULT_FIELD_MAP_CENTER,
        zoom = 14.0,
        orientationDegrees = 0f,
        requestId = 1L,
    ),
    val lastCenter: GeoCoordinate = DEFAULT_FIELD_MAP_CENTER,
    val fieldMapCenter: GeoCoordinate = DEFAULT_FIELD_MAP_CENTER,
    val currentLocation: DeviceLocationSnapshot? = null,
    val currentHeadingDegrees: Float = 0f,
    val utmGrid: UtmGridRenderData? = null,
    val currentDisplayedUtmCode: String = "",
    val currentDisplayedQuadrant: String = "",
    val gpsStatusText: String = "",
    val observations: List<ObservationEntity> = emptyList(),
    val simultaneousLinks: List<SimultaneousLinkEntity> = emptyList(),
    val stationVisits: List<StationVisitEntity> = emptyList(),
    val assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList(),
    val assignedQuadrantCenters: List<GeoCoordinate> = emptyList(),
    val homeLocation: GeoCoordinate? = null,
    val completedQuadrants: List<CompletedQuadrantPolygon> = emptyList(),
    val currentUtmQuadrantProgress: QuadrantProgressSummary? = null,
    val protocolQuadrantProgress: QuadrantProgressSummary? = null,
    val protocol: ProtocolSnapshot = ProtocolSnapshot(),
    val isProtocolOverlayCollapsed: Boolean = false,
    val protocolSessionObservationCount: Int = 0,
    val stationVisitRecordedForSessionMillis: Long = 0L,
    val isStartingProtocol: Boolean = false,
    val isResolvingProtocolStation: Boolean = false,
    val pendingAutoStartProtocolOnFirstGpsFix: Boolean = false,
    val activeOwlPickRequest: ProtocolOwlPickRequest? = null,
    val pendingLocationPick: PendingObservationDraft? = null,
    val activeObservationEditor: PendingObservationDraft? = null,
    val simultaneousSession: SimultaneousPlacementSession? = null,
    val voiceCaptureState: VoiceCaptureState = VoiceCaptureState.IDLE,
    val dialogState: FieldMapDialogState = FieldMapDialogState.None,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val errorMessage: String? = null,
) {
    val isOverviewMode: Boolean
        get() = mode == FieldMapMode.OVERVIEW

    val isDayMode: Boolean
        get() = themeMode == NightVisionMode.DAY

    val isRedLightMode: Boolean
        get() = themeMode == NightVisionMode.RED_LIGHT && !isSatelliteMode

    val isLightMapBackground: Boolean
        get() = isDayMode && !isSatelliteMode

    val effectiveMapLayer: AthenaMapLayer
        get() = when {
            isSatelliteMode -> AthenaMapLayer.SATELLITE
            themeMode == NightVisionMode.RED_LIGHT -> AthenaMapLayer.RED_LIGHT
            themeMode == NightVisionMode.DARK -> AthenaMapLayer.DARK
            else -> AthenaMapLayer.TOPO
        }

    val mapOrientationDegrees: Float
        get() = if (isOverviewMode) 0f else ((360f - currentHeadingDegrees) % 360f + 360f) % 360f

    val showProtocolCard: Boolean
        get() = protocol.phase != ProtocolPhase.IDLE

    val showPickBanner: Boolean
        get() = simultaneousSession != null || activeOwlPickRequest != null || pendingLocationPick != null

    val showProtocolOverlayRoot: Boolean
        get() = showProtocolCard || showPickBanner

    val showTopUtmAndChips: Boolean
        get() = !showProtocolOverlayRoot

    val showGpsWaitBanner: Boolean
        get() = pendingAutoStartProtocolOnFirstGpsFix &&
            !isOverviewMode &&
            !showProtocolCard &&
            simultaneousSession == null &&
            pendingLocationPick == null

    val showStartProtocolButton: Boolean
        get() = !isOverviewMode &&
            !showProtocolCard &&
            simultaneousSession == null &&
            pendingLocationPick == null &&
            !showGpsWaitBanner

    val showVoiceButton: Boolean
        get() = !isOverviewMode

    val keepScreenOn: Boolean
        get() = protocol.phase.isActive

    val showQuickPickLittleOwlButton: Boolean
        get() = protocol.phase.isActive

    val showPlaybackControls: Boolean
        get() = protocol.phase.isPrePostListenActive

    val canPlayOrResumeProtocol: Boolean
        get() = protocol.phase == ProtocolPhase.READY || protocol.phase == ProtocolPhase.PAUSED

    val canPauseProtocol: Boolean
        get() = protocol.phase == ProtocolPhase.PLAYBACK

    val canStopProtocolToPostListen: Boolean
        get() = protocol.phase.isPrePostListenActive

    val showCancelReadyButton: Boolean
        get() = protocol.phase == ProtocolPhase.READY

    val showTawnyOwlAbortButton: Boolean
        get() = protocol.phase.isActive

    val showPostListenActions: Boolean
        get() = protocol.phase == ProtocolPhase.POST_LISTEN

    val showTerminalActions: Boolean
        get() = protocol.phase.isTerminal

    val showVolumeZeroWarning: Boolean
        get() = protocol.isVolumeZeroWarning && protocol.phase.isPrePostListenActive

    val showSaveNullButton: Boolean
        get() = protocol.phase == ProtocolPhase.COMPLETED &&
            protocolSessionObservationCount == 0 &&
            (protocol.protocolStartedAtMillis == 0L ||
                stationVisitRecordedForSessionMillis != protocol.protocolStartedAtMillis)

    val showRegisterTawnyOwlButton: Boolean
        get() = protocol.phase == ProtocolPhase.ABORTED_TAWNY_OWL

    val protocolFormattedTimer: String
        get() = FieldMapHelpers.formatProtocolTimer(protocol.remainingMillis)

    val protocolCompactTimerText: String
        get() = if (protocol.phase == ProtocolPhase.PAUSED) {
            "⏸ $protocolFormattedTimer"
        } else {
            protocolFormattedTimer
        }

    val protocolStationLabel: String
        get() = when {
            protocol.stationUtmCode.isBlank() -> "Standplaats"
            protocol.stationQuadrant.isNotBlank() ->
                "Standplaats · UTM ${protocol.stationUtmCode} · kw. ${protocol.stationQuadrant}"
            else -> "Standplaats · UTM ${protocol.stationUtmCode}"
        }

    val protocolPhaseTitle: String
        get() = when (protocol.phase) {
            ProtocolPhase.READY -> "Klaar om af te spelen"
            ProtocolPhase.PLAYBACK -> "Geluid speelt af"
            ProtocolPhase.PAUSED -> "Gepauzeerd"
            ProtocolPhase.POST_LISTEN -> "Naluisteren (5 min)"
            ProtocolPhase.COMPLETED -> "Protocol afgerond"
            ProtocolPhase.ABORTED_TAWNY_OWL -> "Afgebroken wegens Bosuil"
            ProtocolPhase.ERROR -> "Protocolfout"
            ProtocolPhase.IDLE -> ""
        }

    val protocolPhaseDetail: String
        get() = when (protocol.phase) {
            ProtocolPhase.READY ->
                "Tik op ▶ Start om het protocolgeluid te starten, of tik op +1 als er al een Steenuil roept."
            ProtocolPhase.PLAYBACK ->
                "Protocolgeluid actief. Tik op ⏸ Pauze, ■ Stop (5 min naluisteren) of direct op +1 bij reactie."
            ProtocolPhase.PAUSED ->
                "Geluid gepauzeerd. Tik op ▶ Hervat om verder te gaan waar je gebleven was."
            ProtocolPhase.POST_LISTEN ->
                "Luister nog 5 minuten na en registreer eventuele extra of simultane exemplaren."
            ProtocolPhase.COMPLETED ->
                if (protocolSessionObservationCount > 0) {
                    "Punt afgerond met $protocolSessionObservationCount waarneming(en) opgeslagen."
                } else {
                    "Geen reactie na volledig protocol. Sla de nulwaarneming op om dit punt af te ronden."
                }
            ProtocolPhase.ABORTED_TAWNY_OWL ->
                "Afgebroken wegens Bosuil (predatierisico). Registreer optioneel de Bosuil op de kaart."
            ProtocolPhase.ERROR ->
                protocol.errorMessage?.takeIf(String::isNotBlank)
                    ?: "Er trad een fout op tijdens het afspelen van het protocol."
            ProtocolPhase.IDLE -> ""
        }

    val activeEditorProtocolSubtitle: String?
        get() {
            if (protocol.phase == ProtocolPhase.IDLE) return null
            val parts = buildList {
                if (protocolPhaseTitle.isNotBlank()) add(protocolPhaseTitle)
                if (protocol.phase.isActive) add(protocolCompactTimerText)
                if (protocol.stationUtmCode.isNotBlank()) add("UTM ${protocol.stationUtmCode}")
            }
            return parts.joinToString(" · ").ifBlank { null }
        }

    val pickBannerText: String?
        get() {
            val sim = simultaneousSession
            if (sim != null) {
                return "Simultaan exemplaar ${sim.nextExemplarNumber} van " +
                    "${sim.totalExpectedCount} — tik op de Veldkaart waar dit exemplaar roept"
            }
            if (pendingLocationPick != null) {
                return "Tik op de Veldkaart om de waarnemingslocatie te kiezen"
            }
            val pick = activeOwlPickRequest ?: return null
            return if (pick.species.equals(FieldMapHelpers.SPECIES_TAWNY_OWL, ignoreCase = true)) {
                "Tik op de kaart waar de Bosuil roept of zit"
            } else {
                "Tik waar de Steenuil roept (1 of meerdere exemplaren, of gebruik spraakinvoer)"
            }
        }

    val pickBannerProgressText: String?
        get() {
            val sim = simultaneousSession ?: return null
            val placedCount = sim.placedObservations.size
            val nextNumber = sim.nextExemplarNumber
            return (1..sim.totalExpectedCount).joinToString(" · ") { index ->
                when {
                    index <= placedCount -> "Ex. $index ✓"
                    index == nextNumber -> "Ex. $index (nu)"
                    else -> "Ex. $index"
                }
            }
        }

    val canUndoSimultaneousPoint: Boolean
        get() = simultaneousSession?.canUndoLast == true

    val overviewStatusText: String
        get() {
            val locatedCount = observations.count(FieldMapHelpers::hasValidCoordinates)
            val missingCount = observations.size - locatedCount
            val stationCount = StationAnchorResolver
                .buildIndex(stationVisits, observations)
                .stations
                .size
            return formatOverviewStatusText(
                stationCount = stationCount,
                locatedObservationCount = locatedCount,
                missingObservationCount = missingCount,
            )
        }

    companion object {
        fun formatOverviewStatusText(
            stationCount: Int,
            locatedObservationCount: Int,
            missingObservationCount: Int,
        ): String = when {
            stationCount == 0 && locatedObservationCount == 0 ->
                "Nog geen kaartwaarnemingen of standplaatsen opgeslagen"
            stationCount > 0 && locatedObservationCount == 0 && missingObservationCount == 0 ->
                "$stationCount standplaatsen"
            stationCount > 0 && missingObservationCount > 0 ->
                "$stationCount standplaatsen · $locatedObservationCount waarnemingen · $missingObservationCount zonder locatie"
            stationCount > 0 ->
                "$stationCount standplaatsen · $locatedObservationCount waarnemingen"
            missingObservationCount > 0 ->
                "$locatedObservationCount kaartwaarnemingen · $missingObservationCount zonder locatie"
            else ->
                "$locatedObservationCount kaartwaarnemingen"
        }
    }
}
