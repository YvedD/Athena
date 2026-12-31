package be.npmiddenkust.athena.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SurveyDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun saveRound(round: SurveyRoundEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateRound(round: SurveyRoundEntity): Int

    @Query("SELECT * FROM survey_rounds WHERE surveyYear = :year AND roundNumber = :number LIMIT 1")
    suspend fun findRound(year: Int, number: Int): SurveyRoundEntity?

    @Query("SELECT * FROM survey_rounds WHERE surveyYear = :year ORDER BY roundNumber")
    suspend fun getRoundsForYear(year: Int): List<SurveyRoundEntity>

    @Query("SELECT * FROM survey_rounds ORDER BY surveyYear, roundNumber")
    suspend fun getAllSurveyRounds(): List<SurveyRoundEntity>

    @Query("SELECT * FROM survey_rounds ORDER BY surveyYear, roundNumber")
    fun observeAllSurveyRounds(): Flow<List<SurveyRoundEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFieldSurveyVisit(visit: FieldSurveyVisitEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateFieldSurveyVisit(visit: FieldSurveyVisitEntity): Int

    @Query("SELECT * FROM field_survey_visits WHERE id = :visitId LIMIT 1")
    suspend fun findFieldSurveyVisitById(visitId: String): FieldSurveyVisitEntity?

    @Query("SELECT * FROM field_survey_visits WHERE surveyYear = :year AND utmCode = :utmCode AND surveyDate = :surveyDate LIMIT 1")
    suspend fun findFieldSurveyVisit(year: Int, utmCode: String, surveyDate: String): FieldSurveyVisitEntity?

    @Query("SELECT * FROM field_survey_visits WHERE surveyYear = :year AND utmCode = :utmCode AND roundNumber = :roundNumber LIMIT 1")
    suspend fun findFieldSurveyVisitByRound(year: Int, utmCode: String, roundNumber: Int): FieldSurveyVisitEntity?

    @Query("SELECT * FROM field_survey_visits WHERE surveyYear = :year AND utmCode = :utmCode ORDER BY roundNumber")
    suspend fun getFieldSurveyVisitsForUtm(year: Int, utmCode: String): List<FieldSurveyVisitEntity>

    @Query("SELECT * FROM field_survey_visits ORDER BY surveyYear, utmCode, surveyDate")
    suspend fun getAllFieldSurveyVisits(): List<FieldSurveyVisitEntity>

    @Query("SELECT * FROM field_survey_visits ORDER BY surveyYear, utmCode, surveyDate")
    fun observeAllFieldSurveyVisits(): Flow<List<FieldSurveyVisitEntity>>

    @Query("DELETE FROM survey_stations WHERE roundId = :roundId")
    suspend fun deleteStationsForRound(roundId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveStations(stations: List<SurveyStationEntity>)

    @Query("SELECT * FROM survey_stations WHERE roundId = :roundId ORDER BY sequenceNumber")
    suspend fun getStationsForRound(roundId: String): List<SurveyStationEntity>

    @Query("SELECT * FROM survey_stations WHERE roundId = :roundId AND stationCode = :stationCode LIMIT 1")
    suspend fun findStation(roundId: String, stationCode: String): SurveyStationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertObservation(observation: ObservationEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateObservation(observation: ObservationEntity): Int

    @Query("DELETE FROM observations WHERE id = :observationId")
    suspend fun deleteObservation(observationId: String): Int

    @Query("SELECT * FROM observations WHERE id = :observationId LIMIT 1")
    suspend fun findObservation(observationId: String): ObservationEntity?

    @Query("SELECT * FROM observations ORDER BY createdAtMillis DESC")
    suspend fun getAllObservations(): List<ObservationEntity>

    @Query("SELECT * FROM observations ORDER BY createdAtMillis DESC")
    fun observeAllObservations(): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM observations WHERE roundId = :roundId ORDER BY createdAtMillis DESC")
    suspend fun getObservationsForRound(roundId: String): List<ObservationEntity>

    @Query("SELECT COUNT(*) FROM observations WHERE roundId = :roundId")
    suspend fun countObservationsForRound(roundId: String): Int

    @Query("SELECT observationCode FROM observations WHERE roundId = :roundId")
    suspend fun getObservationCodesForRound(roundId: String): List<String>

    @Query("SELECT observationCode FROM observations WHERE visitId = :visitId")
    suspend fun getObservationCodesForVisit(visitId: String): List<String>

    @Query("SELECT * FROM observations WHERE visitId = :visitId ORDER BY createdAtMillis")
    suspend fun getObservationsForVisit(visitId: String): List<ObservationEntity>

    @Query("SELECT * FROM observations WHERE stationUtmCode = :utmCode OR (stationUtmCode = '' AND utmCode = :utmCode)")
    suspend fun getObservationsForStationUtm(utmCode: String): List<ObservationEntity>

    @Query("SELECT observationCode FROM observations WHERE (stationUtmCode = :utmCode OR (stationUtmCode = '' AND utmCode = :utmCode)) AND observedAtMillis >= :startMillis AND observedAtMillis < :endMillis")
    suspend fun getObservationCodesForStationUtmInRange(
        utmCode: String,
        startMillis: Long,
        endMillis: Long,
    ): List<String>

    @Query("SELECT COUNT(*) FROM observations")
    suspend fun countObservations(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStationVisit(visit: StationVisitEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateStationVisit(visit: StationVisitEntity): Int

    @Query("SELECT * FROM station_visits WHERE id = :stationVisitId LIMIT 1")
    suspend fun findStationVisit(stationVisitId: String): StationVisitEntity?

    @Query("DELETE FROM station_visits WHERE id = :stationVisitId")
    suspend fun deleteStationVisit(stationVisitId: String): Int

    @Query("SELECT * FROM station_visits WHERE visitId = :visitId ORDER BY startedAtMillis")
    suspend fun getStationVisitsForVisit(visitId: String): List<StationVisitEntity>

    @Query("SELECT * FROM station_visits WHERE surveyYear = :year AND surveyDate = :surveyDate ORDER BY startedAtMillis")
    suspend fun getStationVisitsForDate(year: Int, surveyDate: String): List<StationVisitEntity>

    @Query("SELECT * FROM station_visits ORDER BY surveyYear, surveyDate, startedAtMillis")
    suspend fun getAllStationVisits(): List<StationVisitEntity>

    @Query("SELECT * FROM station_visits ORDER BY surveyYear, surveyDate, startedAtMillis")
    fun observeAllStationVisits(): Flow<List<StationVisitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSimultaneousLinks(links: List<SimultaneousLinkEntity>)

    @Query("DELETE FROM simultaneous_links WHERE simultaneousGroupId = :groupId")
    suspend fun deleteSimultaneousLinksForGroup(groupId: String)

    @Query("DELETE FROM simultaneous_links WHERE fromObservationId = :observationId OR toObservationId = :observationId")
    suspend fun deleteSimultaneousLinksForObservation(observationId: String)

    @Query("SELECT * FROM simultaneous_links WHERE simultaneousGroupId = :groupId ORDER BY createdAtMillis")
    suspend fun getSimultaneousLinksForGroup(groupId: String): List<SimultaneousLinkEntity>

    @Query("SELECT * FROM simultaneous_links ORDER BY createdAtMillis")
    suspend fun getAllSimultaneousLinks(): List<SimultaneousLinkEntity>

    @Query("SELECT * FROM simultaneous_links ORDER BY createdAtMillis")
    fun observeAllSimultaneousLinks(): Flow<List<SimultaneousLinkEntity>>

    @Query("SELECT * FROM observations WHERE simultaneousGroupId = :groupId ORDER BY createdAtMillis")
    suspend fun getObservationsInSimultaneousGroup(groupId: String): List<ObservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlannedStation(station: PlannedStationEntity)

    @Query("SELECT * FROM planned_stations WHERE id = :id LIMIT 1")
    suspend fun findPlannedStationById(id: String): PlannedStationEntity?

    @Query("SELECT * FROM planned_stations WHERE utmCode = :utmCode AND quadrant = :quadrant LIMIT 1")
    suspend fun findPlannedStationByUtmQuadrant(utmCode: String, quadrant: String): PlannedStationEntity?

    @Query("SELECT * FROM planned_stations ORDER BY utmCode, quadrant")
    suspend fun getAllPlannedStations(): List<PlannedStationEntity>

    @Query("SELECT * FROM planned_stations ORDER BY utmCode, quadrant")
    fun observeAllPlannedStations(): Flow<List<PlannedStationEntity>>

    @Query("DELETE FROM planned_stations WHERE id = :id")
    suspend fun deletePlannedStation(id: String): Int

    @Query("DELETE FROM planned_stations")
    suspend fun deleteAllPlannedStations()

    @Query("DELETE FROM simultaneous_links")
    suspend fun deleteAllSimultaneousLinks()

    @Query("DELETE FROM observations")
    suspend fun deleteAllObservations()

    @Query("DELETE FROM station_visits")
    suspend fun deleteAllStationVisits()

    @Query("DELETE FROM survey_stations")
    suspend fun deleteAllSurveyStations()

    @Query("DELETE FROM field_survey_visits")
    suspend fun deleteAllFieldSurveyVisits()

    @Query("DELETE FROM survey_rounds")
    suspend fun deleteAllSurveyRounds()
}
