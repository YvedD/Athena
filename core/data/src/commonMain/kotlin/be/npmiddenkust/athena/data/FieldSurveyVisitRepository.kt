package be.npmiddenkust.athena.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal suspend fun <T> AthenaDatabase.runWriteTransaction(block: suspend () -> T): T =
    useWriterConnection { transactor ->
        transactor.immediateTransaction {
            block()
        }
    }

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class FieldSurveyVisitRepository(
    private val database: AthenaDatabase
) {
    private val dao: SurveyDao
        get() = database.surveyDao()

    /**
     * Garandeert een [FieldSurveyVisitEntity] voor `(year, utmCode, roundNumber)` binnen een
     * bestaande Room-transactie (voor de expliciet gekozen telronde).
     */
    suspend fun ensureFieldVisitInTransaction(
        dao: SurveyDao,
        year: Int,
        utmCode: String,
        surveyDate: String,
        roundNumber: Int,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long
    ): FieldSurveyVisitEntity {
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val existing = dao.findFieldSurveyVisitByRound(year, utmCode, roundNumber)
        if (existing != null) {
            return existing
        }
        return FieldSurveyVisitEntity().apply {
            id = Uuid.random().toString()
            surveyYear = year
            this.roundNumber = roundNumber
            this.utmCode = utmCode
            this.surveyDate = surveyDate
            this.stationLatitude = stationLatitude
            this.stationLongitude = stationLongitude
            this.startedAtMillis = startedAtMillis
            createdAtMillis = Clock.System.now().toEpochMilliseconds()
        }.also { dao.insertFieldSurveyVisit(it) }
    }

    suspend fun observationCodesForDate(
        utmCode: String,
        surveyDate: String
    ): List<String> = codesForDate(dao, utmCode, surveyDate)

    internal suspend fun codesForDate(
        dao: SurveyDao,
        utmCode: String,
        surveyDate: String
    ): List<String> {
        val (startMillis, endMillis) = SurveyNightClock.nightWindowMillis(surveyDate)
        return dao.getObservationCodesForStationUtmInRange(utmCode, startMillis, endMillis)
    }

    /**
     * Geeft per telronde (1..3) de reeds geregistreerde inventarisatienacht-datums (`yyyy-MM-dd`)
     * voor een UTM-hok in het opgegeven jaar, op basis van `observations`, `station_visits` en
     * `field_survey_visits`.
     */
    suspend fun existingRoundDatesForUtm(
        year: Int,
        utmCode: String,
        excludeObservationId: String? = null,
        excludeStationVisitId: String? = null
    ): Map<Int, List<String>> {
        val normalizedUtm = normalizeUtmCode(utmCode)
        if (normalizedUtm.isEmpty() || year <= 0) return emptyMap()
        val datesByRound = LinkedHashMap<Int, LinkedHashSet<String>>()

        dao.getAllObservations().forEach { obs ->
            if (obs.id == excludeObservationId) return@forEach
            if (obs.roundNumber !in 1..3) return@forEach
            val obsUtm = normalizeUtmCode(obs.stationUtmCode.ifBlank { obs.utmCode })
            if (obsUtm != normalizedUtm) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            if (refMillis <= 0L) return@forEach
            if (SurveyNightClock.surveyNightYear(refMillis) != year) return@forEach
            val date = SurveyNightClock.surveyNightDate(refMillis)
            if (date.isNotBlank()) {
                datesByRound.getOrPut(obs.roundNumber) { linkedSetOf() } += date
            }
        }

        dao.getAllStationVisits().forEach { sv ->
            if (sv.id == excludeStationVisitId) return@forEach
            if (sv.roundNumber !in 1..3) return@forEach
            if (sv.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) return@forEach
            val svUtm = normalizeUtmCode(sv.utmCode)
            if (svUtm != normalizedUtm) return@forEach
            val refMillis = sv.startedAtMillis.takeIf { it > 0L } ?: sv.createdAtMillis
            val svYear = sv.surveyYear.takeIf { it > 0 }
                ?: if (refMillis > 0L) SurveyNightClock.surveyNightYear(refMillis) else 0
            if (svYear != year) return@forEach
            val date = sv.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            if (date.isNotBlank()) {
                datesByRound.getOrPut(sv.roundNumber) { linkedSetOf() } += date
            }
        }

        if (excludeObservationId == null && excludeStationVisitId == null) {
            dao.getFieldSurveyVisitsForUtm(year, normalizedUtm).forEach { visit ->
                if (visit.roundNumber in 1..3 && visit.surveyDate.isNotBlank()) {
                    datesByRound.getOrPut(visit.roundNumber) { linkedSetOf() } += visit.surveyDate.trim()
                }
            }
        }

        return datesByRound.mapValues { (_, dates) -> dates.sorted() }
    }

    suspend fun resolveProtocolStart(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String
    ): StationAnchorResolver.ProtocolStartResolution {
        return StationAnchorResolver.resolveForProtocolStart(
            currentLatitude = latitude,
            currentLongitude = longitude,
            utmCode = utmCode,
            quadrant = quadrant,
            stationVisits = dao.getAllStationVisits(),
            observations = dao.getAllObservations(),
            plannedStations = dao.getAllPlannedStations()
        )
    }

    internal suspend fun resolveAnchoredStationInTransaction(
        dao: SurveyDao,
        stationVisitId: String?,
        candidateLatitude: Double,
        candidateLongitude: Double,
        excludeObservationId: String? = null
    ): Pair<Double, Double>? {
        if (!stationVisitId.isNullOrBlank()) {
            val activeStation = dao.findStationVisit(stationVisitId)
            if (activeStation != null &&
                StationAnchorResolver.isValidNonZeroCoordinate(
                    activeStation.latitude,
                    activeStation.longitude
                )
            ) {
                return activeStation.latitude to activeStation.longitude
            }
        }
        if (!StationAnchorResolver.isValidNonZeroCoordinate(candidateLatitude, candidateLongitude)) {
            return null
        }
        val snapped = StationAnchorResolver.buildIndex(
            stationVisits = dao.getAllStationVisits(),
            observations = dao.getAllObservations(),
            plannedStations = dao.getAllPlannedStations(),
            excludeObservationId = excludeObservationId
        ).snapStation(candidateLatitude, candidateLongitude)
        return if (snapped != null) {
            snapped.latitude to snapped.longitude
        } else {
            candidateLatitude to candidateLongitude
        }
    }

    internal fun applyStationAnchorToObservation(
        observation: ObservationEntity,
        latitude: Double,
        longitude: Double
    ) {
        if (!StationAnchorResolver.isValidNonZeroCoordinate(latitude, longitude)) return
        ObservationGeometryHelper.applyObserverLocation(observation, latitude, longitude)
    }

    companion object {
        fun normalizeUtmCode(raw: String): String =
            raw.trim().uppercase().filterNot(Char::isWhitespace)

        /**
         * Formatteert andere avonddatums voor een telronde als `dd/MM/yyyy` (komma-gescheiden),
         * of geeft `null` terug als er geen afwijkende avonddatums zijn.
         */
        fun formatOtherNightDates(
            roundNumber: Int,
            utmCode: String,
            currentSurveyDate: String,
            existingRoundDates: Map<Int, List<String>>
        ): String? {
            if (roundNumber !in 1..3 || utmCode.isBlank() || currentSurveyDate.isBlank()) return null
            val otherDates = existingRoundDates[roundNumber]
                ?.filter { it.isNotBlank() && it != currentSurveyDate }
                .orEmpty()
            if (otherDates.isEmpty()) return null
            return otherDates.joinToString(", ") { iso ->
                runCatching {
                    val d = LocalDate.parse(iso)
                    "${d.day.toString().padStart(2, '0')}/${d.month.number.toString().padStart(2, '0')}/${d.year.toString().padStart(4, '0')}"
                }.getOrDefault(iso)
            }
        }
    }
}
