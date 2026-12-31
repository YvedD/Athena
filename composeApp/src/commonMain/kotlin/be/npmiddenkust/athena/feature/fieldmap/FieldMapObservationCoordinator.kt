package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.ParsedVoiceObservation
import be.npmiddenkust.athena.ProjectDataSyncManager
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationCodes
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyStationEntity
import be.npmiddenkust.athena.platform.ProtocolSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal data class FieldMapRoomSnapshot(
    val observations: List<ObservationEntity>,
    val stationVisits: List<StationVisitEntity>,
    val simultaneousLinks: List<SimultaneousLinkEntity>,
    val plannedStations: List<PlannedStationEntity>,
)

internal sealed interface VoiceDraftResolution {
    data class Ready(
        val draft: PendingObservationDraft,
        val consumedPickRequest: Boolean = false,
        val shouldStopProtocolToPostListen: Boolean = false,
    ) : VoiceDraftResolution

    data class Error(val message: String, val isLong: Boolean = false) : VoiceDraftResolution
}

/**
 * Coördineert Room-opslag, concept-waarnemingen (handmatig, protocol-prik en spraakinvoer)
 * en JSON-synchronisatie voor [FieldMapViewModel].
 */
@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
internal class FieldMapObservationCoordinator(
    private val surveyDao: SurveyDao,
    private val fieldVisitRepository: FieldSurveyVisitRepository,
    private val observationBatchRepository: ObservationBatchRepository,
    private val protocolCoordinator: ProtocolSessionCoordinator,
    private val projectDataSyncManager: ProjectDataSyncManager? = null,
    private val onProjectDataChanged: () -> Unit = {},
) {

    suspend fun loadRoomSnapshot(): FieldMapRoomSnapshot = withContext(Dispatchers.IO) {
        FieldMapRoomSnapshot(
            observations = surveyDao.getAllObservations(),
            stationVisits = surveyDao.getAllStationVisits(),
            simultaneousLinks = surveyDao.getAllSimultaneousLinks(),
            plannedStations = surveyDao.getAllPlannedStations(),
        )
    }

    suspend fun buildDraft(
        target: GeoCoordinate?,
        observer: GeoCoordinate,
        observedAtMillis: Long,
        protocolStartedAtMillis: Long,
        stationUtmCode: String,
        transcript: String,
        coordinateSource: String,
        species: String = FieldMapHelpers.SPECIES_LITTLE_OWL,
        headingDegrees: Double? = null,
        distanceMeters: Double? = null,
        triggerPhase: String = "",
        responseLatencySeconds: Int = -1,
        isProtocolObservation: Boolean = false,
        behaviorType: String = FieldMapHelpers.BEHAVIOR_TERRITORIAL_CALL,
        observationType: String = "Roepend",
        individualCount: Int = 1,
        simultaneous: Boolean = false,
        stationVisitId: String = "",
        hasExplicitTargetPin: Boolean = target != null,
    ): PendingObservationDraft? {
        val stationCell = UtmUtil.cellFor(observer.latitude, observer.longitude) ?: return null
        val targetCell = target?.let { UtmUtil.cellFor(it.latitude, it.longitude) }
        if (target != null && targetCell == null) return null

        val surveyDate = SurveyNightClock.surveyNightDate(observedAtMillis)
        val surveyYear = SurveyNightClock.surveyNightYear(observedAtMillis)
        val resolvedUtm = stationUtmCode.ifBlank { stationCell.hok }

        val contextData = withContext(Dispatchers.IO) {
            Triple(
                fieldVisitRepository.observationCodesForDate(resolvedUtm, surveyDate).distinct(),
                observationBatchRepository.recentNightObservations(surveyDate),
                fieldVisitRepository.existingRoundDatesForUtm(surveyYear, resolvedUtm),
            )
        }
        val now = Clock.System.now().toEpochMilliseconds()
        val obs = ObservationEntity().apply {
            id = Uuid.random().toString()
            this.stationUtmCode = resolvedUtm
            observationCode = ObservationCodes.next(contextData.first)
            observationTime = FieldMapHelpers.formatHm(observedAtMillis)
            this.observationType = observationType
            this.behaviorType = behaviorType
            this.individualCount = individualCount.coerceAtLeast(1)
            this.simultaneous = simultaneous
            this.species = species
            notes = transcript
            this.triggerPhase = triggerPhase
            this.responseLatencySeconds = responseLatencySeconds
            hasCoordinates = target != null && targetCell != null
            if (target != null && targetCell != null) {
                latitude = target.latitude
                longitude = target.longitude
                utmCode = targetCell.hok
                utmQuadrant = targetCell.kwadrant
                mgrs = targetCell.mgrs
                utmEasting = targetCell.easting
                utmNorthing = targetCell.northing
            }
            hasObserverCoordinates = true
            observerLatitude = observer.latitude
            observerLongitude = observer.longitude
            this.coordinateSource = coordinateSource
            createdAtMillis = now
            this.observedAtMillis = observedAtMillis
            if (headingDegrees != null && distanceMeters != null) {
                this.headingDegrees = headingDegrees
                this.distanceMeters = distanceMeters
                hasDistance = true
                directionAndDistance = FieldMapHelpers.formatBearingAndDistance(headingDegrees, distanceMeters)
            } else if (headingDegrees != null) {
                this.headingDegrees = headingDegrees
                hasDistance = false
                directionAndDistance = FieldMapHelpers.formatBearingOnly(headingDegrees)
            }
        }
        return PendingObservationDraft(
            observation = obs,
            surveyYear = surveyYear,
            surveyDate = surveyDate,
            stationUtmCode = resolvedUtm,
            stationQuadrant = stationCell.kwadrant,
            stationLatitude = observer.latitude,
            stationLongitude = observer.longitude,
            protocolStartedAtMillis = protocolStartedAtMillis,
            isProtocolObservation = isProtocolObservation,
            recentNightObservations = contextData.second,
            existingRoundDatesByRound = contextData.third,
            stationVisitId = stationVisitId,
            hasExplicitTargetPin = hasExplicitTargetPin && target != null && targetCell != null,
        )
    }

    suspend fun buildEditDraft(observation: ObservationEntity): PendingObservationDraft {
        val refMillis = observation.observedAtMillis.takeIf { it > 0L }
            ?: observation.createdAtMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()
        val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
        val surveyYear = SurveyNightClock.surveyNightYear(refMillis)
        val stationUtm = observation.stationUtmCode.ifBlank { observation.utmCode }
        val (recentNight, roundDates) = withContext(Dispatchers.IO) {
            runCatching {
                observationBatchRepository.recentNightObservations(surveyDate, observation.id)
            }.getOrDefault(emptyList()) to runCatching {
                fieldVisitRepository.existingRoundDatesForUtm(surveyYear, stationUtm, observation.id)
            }.getOrDefault(emptyMap())
        }
        return PendingObservationDraft(
            observation = FieldMapHelpers.cloneObservationEntity(observation),
            surveyYear = surveyYear,
            surveyDate = surveyDate,
            stationUtmCode = stationUtm,
            stationQuadrant = observation.utmQuadrant,
            stationLatitude = if (observation.hasObserverCoordinates) observation.observerLatitude else observation.latitude,
            stationLongitude = if (observation.hasObserverCoordinates) observation.observerLongitude else observation.longitude,
            protocolStartedAtMillis = refMillis,
            isProtocolObservation = false,
            recentNightObservations = recentNight,
            existingRoundDatesByRound = roundDates,
            isEditExisting = true,
        )
    }

    suspend fun resolveVoiceObservation(
        parsed: ParsedVoiceObservation,
        state: FieldMapUiState,
        frozenHeading: Float?,
        capturedProtocol: ProtocolSnapshot?,
        capturedAtMillis: Long,
    ): VoiceDraftResolution {
        val headingToUse = FieldMapHelpers.normalizeBearingDegrees(
            parsed.explicitBearingDegrees
                ?: frozenHeading?.toDouble()
                ?: state.currentHeadingDegrees.toDouble(),
        )
        val liveProtocol = state.protocol
        val effectiveProtocol = when {
            liveProtocol.phase.isActive -> liveProtocol
            capturedProtocol != null &&
                capturedProtocol.phase.isActive &&
                (liveProtocol.protocolStartedAtMillis == 0L ||
                    liveProtocol.protocolStartedAtMillis == capturedProtocol.protocolStartedAtMillis) ->
                capturedProtocol
            else -> liveProtocol
        }

        val gps = state.currentLocation?.coordinate
        val pickRequest = state.activeOwlPickRequest
        val resolvedStandalone = protocolCoordinator.resolveAnchoredObservationStation(
            gpsPoint = gps,
            liveProtocol = effectiveProtocol,
            stationVisits = state.stationVisits,
            observations = state.observations,
        )
        val referenceObserver =
            pickRequest?.takeIf {
                FieldMapHelpers.hasValidStationCoordinates(it.stationLatitude, it.stationLongitude)
            }?.let { GeoCoordinate(it.stationLatitude, it.stationLongitude) }
                ?: effectiveProtocol.takeIf {
                    it.phase.isActive &&
                        FieldMapHelpers.hasValidStationCoordinates(it.stationLatitude, it.stationLongitude)
                }?.let { GeoCoordinate(it.stationLatitude, it.stationLongitude) }
                ?: resolvedStandalone?.point
                ?: gps
                ?: return VoiceDraftResolution.Error("Nog geen GPS-positie beschikbaar")

        val stationCell = UtmUtil.cellFor(referenceObserver.latitude, referenceObserver.longitude)
            ?: return VoiceDraftResolution.Error(
                "UTM-hok van de standplaats kon niet worden bepaald",
                isLong = true,
            )

        val target = parsed.distanceMeters?.let { dist ->
            FieldMapHelpers.destinationPoint(referenceObserver, dist, headingToUse)
        }
        val coordinateSource = if (target != null) "VOICE_ESTIMATED" else "VOICE_PARTIAL"
        val resolvedBehavior = parsed.behaviorHint ?: FieldMapHelpers.BEHAVIOR_TERRITORIAL_CALL
        val resolvedType = if (resolvedBehavior == FieldMapHelpers.BEHAVIOR_SIGHT) "Zicht" else "Roepend"
        val resolvedCount = if (resolvedBehavior == FieldMapHelpers.BEHAVIOR_DUET_PAIR) 2 else 1

        if (pickRequest != null) {
            val draft = buildDraft(
                target = target,
                observer = GeoCoordinate(pickRequest.stationLatitude, pickRequest.stationLongitude),
                observedAtMillis = pickRequest.observedAtMillis,
                protocolStartedAtMillis = pickRequest.protocolStartedAtMillis,
                stationUtmCode = pickRequest.stationUtmCode.ifBlank { stationCell.hok },
                transcript = parsed.rawTranscript,
                coordinateSource = coordinateSource,
                species = parsed.species,
                headingDegrees = headingToUse,
                distanceMeters = parsed.distanceMeters,
                triggerPhase = pickRequest.triggerPhase,
                responseLatencySeconds = pickRequest.responseLatencySeconds,
                isProtocolObservation = pickRequest.isProtocolObservation,
                behaviorType = resolvedBehavior,
                observationType = resolvedType,
                individualCount = resolvedCount,
                simultaneous = parsed.isSimultaneousHint,
                stationVisitId = pickRequest.stationVisitId,
            ) ?: return VoiceDraftResolution.Error("De locatie of het UTM-hok kon niet worden bepaald", true)
            return VoiceDraftResolution.Ready(draft = draft, consumedPickRequest = true)
        }

        if (effectiveProtocol.phase.isActive) {
            val triggerPhase = protocolCoordinator.resolveTriggerPhaseForVoice(effectiveProtocol)
            val latencySeconds = protocolCoordinator.resolveLatencySecondsForVoice(
                snapshot = effectiveProtocol,
                triggerPhase = triggerPhase,
                observedAtMillis = capturedAtMillis,
            )
            val stationPoint = if (effectiveProtocol.stationUtmCode.isNotBlank()) {
                GeoCoordinate(effectiveProtocol.stationLatitude, effectiveProtocol.stationLongitude)
            } else {
                referenceObserver
            }
            val draft = buildDraft(
                target = target,
                observer = stationPoint,
                observedAtMillis = capturedAtMillis,
                protocolStartedAtMillis = effectiveProtocol.protocolStartedAtMillis.takeIf { it > 0L }
                    ?: capturedAtMillis,
                stationUtmCode = effectiveProtocol.stationUtmCode.ifBlank { stationCell.hok },
                transcript = parsed.rawTranscript,
                coordinateSource = coordinateSource,
                species = parsed.species,
                headingDegrees = headingToUse,
                distanceMeters = parsed.distanceMeters,
                triggerPhase = triggerPhase,
                responseLatencySeconds = latencySeconds,
                isProtocolObservation = true,
                behaviorType = resolvedBehavior,
                observationType = resolvedType,
                individualCount = resolvedCount,
                simultaneous = parsed.isSimultaneousHint,
                stationVisitId = effectiveProtocol.stationVisitId,
            ) ?: return VoiceDraftResolution.Error("De locatie of het UTM-hok kon niet worden bepaald", true)
            return VoiceDraftResolution.Ready(
                draft = draft,
                shouldStopProtocolToPostListen = liveProtocol.phase.isPrePostListenActive,
            )
        }

        val draft = buildDraft(
            target = target,
            observer = referenceObserver,
            observedAtMillis = capturedAtMillis,
            protocolStartedAtMillis = capturedAtMillis,
            stationUtmCode = resolvedStandalone?.utmCode?.ifBlank { stationCell.hok } ?: stationCell.hok,
            transcript = parsed.rawTranscript,
            coordinateSource = coordinateSource,
            species = parsed.species,
            headingDegrees = headingToUse,
            distanceMeters = parsed.distanceMeters,
            behaviorType = resolvedBehavior,
            observationType = resolvedType,
            individualCount = resolvedCount,
            simultaneous = parsed.isSimultaneousHint,
            stationVisitId = resolvedStandalone?.stationVisitId.orEmpty(),
        ) ?: return VoiceDraftResolution.Error("De locatie of het UTM-hok kon niet worden bepaald", true)
        return VoiceDraftResolution.Ready(draft = draft)
    }

    suspend fun saveDraft(
        draft: PendingObservationDraft,
        edited: ObservationEntity,
        linkedSimultaneousIds: List<String>,
    ) = withContext(Dispatchers.IO) {
        if (draft.isEditExisting) {
            observationBatchRepository.updateObservation(
                observation = edited,
                linkedSimultaneousIds = linkedSimultaneousIds,
            )
        } else {
            observationBatchRepository.saveObservation(
                year = draft.surveyYear,
                utmCode = draft.stationUtmCode,
                surveyDate = draft.surveyDate,
                stationLatitude = draft.stationLatitude,
                stationLongitude = draft.stationLongitude,
                startedAtMillis = draft.protocolStartedAtMillis,
                observation = edited,
                linkedSimultaneousIds = linkedSimultaneousIds,
                stationVisitId = if (draft.isProtocolObservation) draft.stationVisitId else "",
                roundNumber = edited.roundNumber,
            )
            ensureSurveyStationRow(edited)
        }
        projectDataSyncManager?.syncAsync()
        onProjectDataChanged()
    }

    suspend fun deleteObservation(observationId: String): Boolean = withContext(Dispatchers.IO) {
        observationBatchRepository.deleteObservationSafely(observationId).also { deleted ->
            if (deleted) {
                projectDataSyncManager?.syncAsync()
                onProjectDataChanged()
            }
        }
    }

    private suspend fun ensureSurveyStationRow(observation: ObservationEntity) {
        if (observation.stationCode.isBlank()) return
        if (surveyDao.findStation(observation.roundId, observation.stationCode) != null) return
        val stations = surveyDao.getStationsForRound(observation.roundId)
        surveyDao.saveStations(
            listOf(
                SurveyStationEntity().apply {
                    id = Uuid.random().toString()
                    roundId = observation.roundId
                    sequenceNumber = (stations.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
                    stationCode = observation.stationCode
                    observationNumber1 = observation.observationCode
                    callFrom1 = observation.observationTime
                    createdAtMillis = Clock.System.now().toEpochMilliseconds()
                },
            ),
        )
    }
}
