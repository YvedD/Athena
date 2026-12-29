package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.ProjectDataSyncManager
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ComputedSimultaneousEdge
import be.npmiddenkust.athena.data.ObservationBatchRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SavedSimultaneousBatch
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.SurveyDao
import be.npmiddenkust.athena.data.SurveyStationEntity
import be.npmiddenkust.athena.platform.ProtocolSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Resultaat van een tap op de kaart tijdens een [SimultaneousPlacementSession].
 */
sealed interface SimultaneousTapResult {
    data class PendingConfirmation(val point: PendingSimultaneousPoint) : SimultaneousTapResult
    data class Error(val message: String) : SimultaneousTapResult
}

/**
 * Resultaat na het bevestigen van één simultaan exemplaar (tijdstip + opmerking).
 */
sealed interface SimultaneousConfirmResult {
    data class InvalidTime(val message: String) : SimultaneousConfirmResult
    data class ContinuePlacing(val updatedSession: SimultaneousPlacementSession) : SimultaneousConfirmResult
    data class ReadyToSaveBatch(val completedSession: SimultaneousPlacementSession) : SimultaneousConfirmResult
}

/**
 * Domeincoördinator voor multi-exemplaar simultane registratie op de kaart:
 * - exact aantal exemplaren (`totalExpectedCount >= 2`)
 * - individuele tijdsregistratie per tiklocatie (behoud van exacte seconden tenzij gewijzigd)
 * - live preview van onderlinge kortste verbindingen via [SimultaneousLinkBuilder]
 * - atomaire batch-opslag via [ObservationBatchRepository] en [ProjectDataSyncManager]
 */
@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class SimultaneousPlacementCoordinator(
    private val surveyDao: SurveyDao,
    private val observationBatchRepository: ObservationBatchRepository,
    private val projectDataSyncManager: ProjectDataSyncManager? = null,
    private val onProjectDataChanged: () -> Unit = {},
) {

    fun startSession(
        firstObservation: ObservationEntity,
        totalExpectedCount: Int,
        stationPoint: GeoCoordinate,
        fallbackCenter: GeoCoordinate,
        stationUtmCode: String,
        stationQuadrant: String,
        stationVisitId: String,
        surveyYear: Int,
        surveyDate: String,
        protocolStartedAtMillis: Long,
        isProtocolObservation: Boolean,
        includeFirstObservationAsPlaced: Boolean = true,
    ): SimultaneousPlacementSession? {
        if (totalExpectedCount < 2) return null

        val resolvedStationPoint = when {
            FieldMapHelpers.hasValidStationCoordinates(stationPoint.latitude, stationPoint.longitude) ->
                stationPoint
            FieldMapHelpers.hasValidCoordinates(firstObservation) ->
                GeoCoordinate(firstObservation.latitude, firstObservation.longitude)
            else -> fallbackCenter
        }

        val template = FieldMapHelpers.cloneObservationEntity(firstObservation).apply {
            individualCount = 1
            simultaneous = true
            hasObserverCoordinates = true
            observerLatitude = resolvedStationPoint.latitude
            observerLongitude = resolvedStationPoint.longitude
            this.stationUtmCode = stationUtmCode
        }

        val placed = buildList {
            if (includeFirstObservationAsPlaced && FieldMapHelpers.hasValidCoordinates(firstObservation)) {
                add(
                    FieldMapHelpers.cloneObservationEntity(template).apply {
                        id = firstObservation.id.ifBlank { Uuid.random().toString() }
                    },
                )
            }
        }

        return SimultaneousPlacementSession(
            stationPoint = resolvedStationPoint,
            stationUtmCode = stationUtmCode,
            stationQuadrant = stationQuadrant,
            stationVisitId = stationVisitId,
            surveyYear = surveyYear,
            surveyDate = surveyDate,
            protocolStartedAtMillis = protocolStartedAtMillis,
            isProtocolObservation = isProtocolObservation,
            totalExpectedCount = totalExpectedCount,
            templateObservation = template,
            placedObservations = placed,
        )
    }

    fun handleMapTap(
        session: SimultaneousPlacementSession,
        target: GeoCoordinate,
        liveProtocol: ProtocolSnapshot,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): SimultaneousTapResult {
        val cell = UtmUtil.cellFor(target.latitude, target.longitude)
            ?: return SimultaneousTapResult.Error(
                "De locatie of het UTM-hok van het gekozen punt kon niet worden bepaald.",
            )

        val responseLatencySeconds = if (session.isProtocolObservation &&
            liveProtocol.playbackStartedAtMillis > 0L &&
            (liveProtocol.protocolStartedAtMillis == 0L ||
                liveProtocol.protocolStartedAtMillis == session.protocolStartedAtMillis)
        ) {
            ((nowMillis - liveProtocol.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }

        val (distanceMeters, headingDegrees) = GeoMath.distanceAndBearing(
            session.stationPoint.latitude,
            session.stationPoint.longitude,
            target.latitude,
            target.longitude,
        )

        val pending = PendingSimultaneousPoint(
            exemplarIndex = session.placedObservations.size + 1,
            totalCount = session.totalExpectedCount,
            target = target,
            utmCode = cell.hok,
            quadrant = cell.kwadrant,
            mgrs = cell.mgrs,
            utmEasting = cell.easting,
            utmNorthing = cell.northing,
            tapMillis = nowMillis,
            tapTimeHm = FieldMapHelpers.formatHm(nowMillis),
            tapExactTimeHms = FieldMapHelpers.formatHms(nowMillis),
            headingDegrees = FieldMapHelpers.normalizeBearingDegrees(headingDegrees),
            distanceMeters = distanceMeters,
            responseLatencySeconds = responseLatencySeconds,
            species = session.templateObservation.species.ifBlank { FieldMapHelpers.SPECIES_LITTLE_OWL },
            templateNotes = session.templateObservation.notes.trim(),
        )
        return SimultaneousTapResult.PendingConfirmation(pending)
    }

    fun confirmPoint(
        session: SimultaneousPlacementSession,
        pending: PendingSimultaneousPoint,
        enteredTimeHm: String,
        pointNotes: String,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): SimultaneousConfirmResult {
        val normalizedTime = enteredTimeHm.trim()
        if (!FieldMapHelpers.isValidTimeHm(normalizedTime)) {
            return SimultaneousConfirmResult.InvalidTime("Gebruik formaat HH:mm (bv. 21:35)")
        }

        val resolvedObservedAtMillis = FieldMapHelpers.adjustTimeKeepingSecondsIfUnchanged(
            originalMillis = pending.tapMillis,
            originalFormattedHm = pending.tapTimeHm,
            enteredHm = normalizedTime,
        )

        val trimmedExtra = pointNotes.trim()
        val combinedNotes = when {
            trimmedExtra.isEmpty() -> pending.templateNotes
            pending.templateNotes.isEmpty() || trimmedExtra == pending.templateNotes -> trimmedExtra
            else -> "${pending.templateNotes} · $trimmedExtra"
        }

        val nextObservation = FieldMapHelpers.cloneObservationEntity(session.templateObservation).apply {
            id = Uuid.random().toString()
            observationCode = if (session.placedObservations.isEmpty()) {
                session.templateObservation.observationCode
            } else {
                ""
            }
            observationTime = normalizedTime
            observedAtMillis = resolvedObservedAtMillis
            createdAtMillis = nowMillis
            individualCount = 1
            simultaneous = true
            simultaneousGroupId = ""
            notes = combinedNotes
            hasCoordinates = true
            latitude = pending.target.latitude
            longitude = pending.target.longitude
            utmCode = pending.utmCode
            utmQuadrant = pending.quadrant
            mgrs = pending.mgrs
            utmEasting = pending.utmEasting
            utmNorthing = pending.utmNorthing
            coordinateSource = "MAP"
            hasObserverCoordinates = true
            observerLatitude = session.stationPoint.latitude
            observerLongitude = session.stationPoint.longitude
            hasDistance = true
            headingDegrees = pending.headingDegrees
            distanceMeters = pending.distanceMeters
            directionAndDistance = FieldMapHelpers.formatBearingAndDistance(
                pending.headingDegrees,
                pending.distanceMeters,
            )
            responseLatencySeconds = pending.responseLatencySeconds
        }

        val updatedSession = session.copy(
            placedObservations = session.placedObservations + nextObservation,
        )
        return if (updatedSession.isComplete) {
            SimultaneousConfirmResult.ReadyToSaveBatch(updatedSession)
        } else {
            SimultaneousConfirmResult.ContinuePlacing(updatedSession)
        }
    }

    /**
     * Maakt het laatst geplaatste exemplaar ongedaan zodat de gebruiker dat punt opnieuw kan prikken.
     */
    fun undoLastPoint(session: SimultaneousPlacementSession): Pair<SimultaneousPlacementSession, Int>? {
        if (!session.canUndoLast) return null
        val removedIndex = session.placedObservations.size
        return session.copy(
            placedObservations = session.placedObservations.dropLast(1),
        ) to removedIndex
    }

    /**
     * Verwijdert het laatste exemplaar na een mislukte batch-opslag zodat de gebruiker opnieuw kan bewaren.
     */
    fun rollbackLastPoint(session: SimultaneousPlacementSession): SimultaneousPlacementSession {
        if (session.placedObservations.isEmpty()) return session
        return session.copy(placedObservations = session.placedObservations.dropLast(1))
    }

    fun computePreviewEdges(session: SimultaneousPlacementSession): List<ComputedSimultaneousEdge> {
        if (session.placedObservations.size < 2) return emptyList()
        val nodes = session.placedObservations.mapIndexedNotNull { index, obs ->
            if (!FieldMapHelpers.hasValidCoordinates(obs)) {
                null
            } else {
                SimultaneousNode(
                    id = obs.id.ifBlank { "preview_$index" },
                    latitude = obs.latitude,
                    longitude = obs.longitude,
                )
            }
        }
        return SimultaneousLinkBuilder.computeNearestEdges(nodes)
    }

    /**
     * Slaat alle geplaatste simultane exemplaren en hun kortste onderlinge verbindingen
     * (`SimultaneousLinkBuilder`) atomair op in Room en start de JSON-synchronisatie.
     */
    suspend fun saveSessionBatch(
        session: SimultaneousPlacementSession,
    ): SavedSimultaneousBatch = withContext(Dispatchers.IO) {
        val batch = observationBatchRepository.saveSimultaneousObservationsBatch(
            year = session.surveyYear,
            utmCode = session.stationUtmCode,
            surveyDate = session.surveyDate,
            stationLatitude = session.stationPoint.latitude,
            stationLongitude = session.stationPoint.longitude,
            startedAtMillis = session.protocolStartedAtMillis,
            stationVisitId = if (session.isProtocolObservation) {
                session.stationVisitId.ifBlank { null }
            } else {
                null
            },
            observations = session.placedObservations.toList(),
            roundNumber = session.templateObservation.roundNumber,
        )

        val firstSaved = batch.observations.firstOrNull()
        if (firstSaved != null &&
            firstSaved.stationCode.isNotBlank() &&
            surveyDao.findStation(firstSaved.roundId, firstSaved.stationCode) == null
        ) {
            val stations = surveyDao.getStationsForRound(firstSaved.roundId)
            surveyDao.saveStations(
                listOf(
                    SurveyStationEntity().apply {
                        id = Uuid.random().toString()
                        roundId = firstSaved.roundId
                        sequenceNumber = (stations.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
                        stationCode = firstSaved.stationCode
                        observationNumber1 = firstSaved.observationCode
                        callFrom1 = firstSaved.observationTime
                        createdAtMillis = Clock.System.now().toEpochMilliseconds()
                    },
                ),
            )
        }

        projectDataSyncManager?.syncAsync()
        onProjectDataChanged()
        batch
    }
}
