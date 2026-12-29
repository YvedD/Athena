package be.npmiddenkust.athena.data

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class StationVisitRepository(
    private val database: AthenaDatabase,
    private val fieldVisitRepository: FieldSurveyVisitRepository,
    private val surveyRoundRepository: SurveyRoundRepository
) {
    private val dao: SurveyDao
        get() = database.surveyDao()

    /**
     * Legt bij de start van het veldprotocol direct en eenmalig een [StationVisitEntity] vast
     * met de exacte initiële GPS-coördinaten (`latitude`, `longitude`) en status [StationVisitEntity.OUTCOME_IN_PROGRESS].
     */
    suspend fun startStationVisit(
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long = Clock.System.now().toEpochMilliseconds(),
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        return database.runWriteTransaction {
            StationVisitEntity().apply {
                id = Uuid.random().toString()
                visitId = null
                this.surveyYear = surveyYear
                roundNumber = 0
                this.utmCode = utmCode
                this.quadrant = quadrant
                this.surveyDate = surveyDate
                this.latitude = latitude
                this.longitude = longitude
                this.startedAtMillis = startedAtMillis
                this.endedAtMillis = 0L
                this.playbackDurationSeconds = 0
                this.outcome = StationVisitEntity.OUTCOME_IN_PROGRESS
                this.notes = ""
                createdAtMillis = Clock.System.now().toEpochMilliseconds()
            }.also { dao.insertStationVisit(it) }
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Rondt een eerder gestart [StationVisitEntity] af zonder de eenmaal vastgelegde
     * standplaats-coördinaten (`latitude`, `longitude`) te overschrijven.
     */
    suspend fun finalizeStationVisit(
        stationVisitId: String,
        endedAtMillis: Long = Clock.System.now().toEpochMilliseconds(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        roundNumber: Int? = null
    ): StationVisitEntity {
        require(stationVisitId.isNotBlank()) { "Standplaats-ID ontbreekt" }
        require(outcome.isNotBlank()) { "Resultaat van standplaatsbezoek ontbreekt" }

        val preExisting = checkNotNull(dao.findStationVisit(stationVisitId)) {
            "Standplaatsbezoek bestaat niet meer ($stationVisitId)"
        }
        val resolvedRound = roundNumber?.takeIf { it in 1..3 }
            ?: preExisting.roundNumber.takeIf { it in 1..3 }
            ?: throw IllegalArgumentException("Kies eerst een telronde (Ronde 1, 2 of 3)")
        val resolvedYear = preExisting.surveyYear.takeIf { it > 0 }
            ?: SurveyNightClock.surveyNightYear(
                preExisting.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
            )
        val resolvedDate = preExisting.surveyDate.ifBlank {
            SurveyNightClock.surveyNightDate(
                preExisting.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
            )
        }
        surveyRoundRepository.ensureRound(resolvedYear, resolvedRound)

        return database.runWriteTransaction {
            val existing = checkNotNull(dao.findStationVisit(stationVisitId)) {
                "Standplaatsbezoek bestaat niet meer ($stationVisitId)"
            }
            if (existing.utmCode.isNotBlank()) {
                val fieldVisit = fieldVisitRepository.ensureFieldVisitInTransaction(
                    dao = dao,
                    year = resolvedYear,
                    utmCode = existing.utmCode,
                    surveyDate = resolvedDate,
                    roundNumber = resolvedRound,
                    stationLatitude = existing.latitude,
                    stationLongitude = existing.longitude,
                    startedAtMillis = existing.startedAtMillis.takeIf { it > 0L } ?: endedAtMillis
                )
                existing.visitId = fieldVisit.id
            }
            existing.surveyYear = resolvedYear
            existing.surveyDate = resolvedDate
            existing.roundNumber = resolvedRound
            existing.endedAtMillis = endedAtMillis
            existing.playbackDurationSeconds = playbackDurationSeconds.coerceAtLeast(0)
            existing.outcome = outcome
            if (weather != null) {
                existing.temperatureC = weather.temperatureC
                existing.precipitation = weather.precipitation
                existing.cloudCover = weather.cloudCover
                existing.wind = weather.wind
                existing.windBeaufort = weather.windBeaufort ?: -1
                existing.windSpeedMs = weather.windSpeedMs ?: -1.0
                existing.moonPhase = weather.moonPhase
            }
            if (notes.isNotBlank()) {
                existing.notes = notes
            }
            val updated = dao.updateStationVisit(existing)
            check(updated == 1) { "Standplaatsbezoek kon niet worden bijgewerkt ($stationVisitId)" }
            existing
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Verwijdert een nog lopend (`IN_PROGRESS`) standplaatsbezoek indien de gebruiker het protocol
     * direct afbreekt zonder dat er waarnemingen voor zijn vastgelegd.
     */
    suspend fun deleteStationVisitIfEmpty(stationVisitId: String): Boolean {
        if (stationVisitId.isBlank()) return false
        return database.runWriteTransaction {
            val existing = dao.findStationVisit(stationVisitId) ?: return@runWriteTransaction false
            if (existing.outcome != StationVisitEntity.OUTCOME_IN_PROGRESS) {
                return@runWriteTransaction false
            }
            dao.deleteStationVisit(stationVisitId) > 0
        }.also { deleted ->
            if (deleted) {
                ObservationDataEvents.notifyChanged()
            }
        }
    }

    /**
     * Slaat een standplaatsbezoek atomair op in `field_survey_visits` + `station_visits`
     * voor de expliciet gekozen [roundNumber] (1..3).
     */
    suspend fun recordStationVisit(
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long,
        endedAtMillis: Long = Clock.System.now().toEpochMilliseconds(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        roundNumber: Int,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        require(outcome.isNotBlank()) { "Resultaat van standplaatsbezoek ontbreekt" }
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        surveyRoundRepository.ensureRound(surveyYear, roundNumber)

        return database.runWriteTransaction {
            val visit = fieldVisitRepository.ensureFieldVisitInTransaction(
                dao = dao,
                year = surveyYear,
                utmCode = utmCode,
                surveyDate = surveyDate,
                roundNumber = roundNumber,
                stationLatitude = latitude,
                stationLongitude = longitude,
                startedAtMillis = startedAtMillis
            )

            StationVisitEntity().apply {
                id = Uuid.random().toString()
                visitId = visit.id
                this.surveyYear = surveyYear
                this.roundNumber = roundNumber
                this.utmCode = utmCode
                this.quadrant = quadrant
                this.surveyDate = surveyDate
                this.latitude = latitude
                this.longitude = longitude
                this.startedAtMillis = startedAtMillis
                this.endedAtMillis = endedAtMillis
                this.playbackDurationSeconds = playbackDurationSeconds
                this.outcome = outcome
                temperatureC = weather?.temperatureC.orEmpty()
                precipitation = weather?.precipitation.orEmpty()
                cloudCover = weather?.cloudCover.orEmpty()
                wind = weather?.wind.orEmpty()
                windBeaufort = weather?.windBeaufort ?: -1
                windSpeedMs = weather?.windSpeedMs ?: -1.0
                moonPhase = weather?.moonPhase.orEmpty()
                this.notes = notes
                createdAtMillis = Clock.System.now().toEpochMilliseconds()
            }.also { dao.insertStationVisit(it) }
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Werkt een bestaand [StationVisitEntity] atomair bij (incl. `survey_rounds` en `field_survey_visits`).
     */
    suspend fun updateStationVisit(visit: StationVisitEntity): StationVisitEntity {
        require(visit.id.isNotBlank()) { "Standplaats-ID ontbreekt" }
        require(visit.roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val refMillis = visit.startedAtMillis.takeIf { it > 0L }
            ?: visit.createdAtMillis.takeIf { it > 0L }
            ?: Clock.System.now().toEpochMilliseconds()
        val targetYear = visit.surveyYear.takeIf { it > 0 } ?: SurveyNightClock.surveyNightYear(refMillis)
        val targetDate = visit.surveyDate.trim().ifBlank { SurveyNightClock.surveyNightDate(refMillis) }
        visit.surveyYear = targetYear
        visit.surveyDate = targetDate
        surveyRoundRepository.ensureRound(targetYear, visit.roundNumber)

        return database.runWriteTransaction {
            val resolvedUtm = visit.utmCode.trim()
            if (resolvedUtm.isNotBlank()) {
                val fieldVisit = fieldVisitRepository.ensureFieldVisitInTransaction(
                    dao = dao,
                    year = targetYear,
                    utmCode = resolvedUtm,
                    surveyDate = targetDate,
                    roundNumber = visit.roundNumber,
                    stationLatitude = visit.latitude,
                    stationLongitude = visit.longitude,
                    startedAtMillis = refMillis
                )
                visit.visitId = fieldVisit.id
            }
            val updated = dao.updateStationVisit(visit)
            check(updated == 1) { "Standplaatsbezoek bestaat niet meer (${visit.id})" }
            visit
        }.also {
            ObservationDataEvents.notifyChanged()
        }
    }

    /**
     * Verwijdert een [StationVisitEntity] veilig en meldt de wijziging via [ObservationDataEvents].
     */
    suspend fun deleteStationVisit(stationVisitId: String): Boolean {
        if (stationVisitId.isBlank()) return false
        return database.runWriteTransaction {
            dao.deleteStationVisit(stationVisitId) > 0
        }.also { deleted ->
            if (deleted) {
                ObservationDataEvents.notifyChanged()
            }
        }
    }
}
