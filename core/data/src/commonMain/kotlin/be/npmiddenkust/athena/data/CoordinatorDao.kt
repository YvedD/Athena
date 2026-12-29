package be.npmiddenkust.athena.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CoordinatorDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubmission(submission: CoordinatorSubmissionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObservations(observations: List<CoordinatorObservationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStationVisits(visits: List<CoordinatorStationVisitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSimultaneousLinks(links: List<CoordinatorSimultaneousLinkEntity>)

    @Query("SELECT * FROM coordinator_submissions ORDER BY importedAtMillis DESC, observerName ASC")
    suspend fun getAllSubmissions(): List<CoordinatorSubmissionEntity>

    @Query("SELECT * FROM coordinator_submissions ORDER BY importedAtMillis DESC, observerName ASC")
    fun observeAllSubmissions(): Flow<List<CoordinatorSubmissionEntity>>

    @Query("SELECT * FROM coordinator_submissions WHERE observerKey = :observerKey LIMIT 1")
    suspend fun findSubmissionByKey(observerKey: String): CoordinatorSubmissionEntity?

    @Query("SELECT * FROM coordinator_submissions WHERE dataSetId = :dataSetId AND dataSetId != '' LIMIT 1")
    suspend fun findSubmissionByDataSetId(dataSetId: String): CoordinatorSubmissionEntity?

    @Query("DELETE FROM coordinator_submissions WHERE observerKey = :observerKey")
    suspend fun deleteSubmissionByKey(observerKey: String): Int

    @Query("SELECT * FROM coordinator_observations ORDER BY surveyDate, observationTime, id")
    suspend fun getAllCoordinatorObservations(): List<CoordinatorObservationEntity>

    @Query("SELECT * FROM coordinator_observations ORDER BY surveyDate, observationTime, id")
    fun observeAllCoordinatorObservations(): Flow<List<CoordinatorObservationEntity>>

    @Query("SELECT * FROM coordinator_observations WHERE observerKey = :observerKey ORDER BY surveyDate, observationTime, id")
    suspend fun getObservationsForObserver(observerKey: String): List<CoordinatorObservationEntity>

    @Query("SELECT COUNT(*) FROM coordinator_observations WHERE observerKey = :observerKey")
    suspend fun countObservationsForObserver(observerKey: String): Int

    @Query("SELECT * FROM coordinator_station_visits ORDER BY surveyYear, surveyDate, startedAtMillis, id")
    suspend fun getAllCoordinatorStationVisits(): List<CoordinatorStationVisitEntity>

    @Query("SELECT * FROM coordinator_station_visits ORDER BY surveyYear, surveyDate, startedAtMillis, id")
    fun observeAllCoordinatorStationVisits(): Flow<List<CoordinatorStationVisitEntity>>

    @Query("SELECT * FROM coordinator_station_visits WHERE observerKey = :observerKey ORDER BY surveyYear, surveyDate, startedAtMillis, id")
    suspend fun getStationVisitsForObserver(observerKey: String): List<CoordinatorStationVisitEntity>

    @Query("SELECT COUNT(*) FROM coordinator_station_visits WHERE observerKey = :observerKey")
    suspend fun countStationVisitsForObserver(observerKey: String): Int

    @Query("SELECT * FROM coordinator_simultaneous_links ORDER BY observerKey, simultaneousGroupId, id")
    suspend fun getAllCoordinatorSimultaneousLinks(): List<CoordinatorSimultaneousLinkEntity>

    @Query("SELECT * FROM coordinator_simultaneous_links ORDER BY observerKey, simultaneousGroupId, id")
    fun observeAllCoordinatorSimultaneousLinks(): Flow<List<CoordinatorSimultaneousLinkEntity>>

    @Query("SELECT * FROM coordinator_simultaneous_links WHERE observerKey = :observerKey ORDER BY simultaneousGroupId, id")
    suspend fun getSimultaneousLinksForObserver(observerKey: String): List<CoordinatorSimultaneousLinkEntity>

    @Query("SELECT COUNT(*) FROM coordinator_simultaneous_links WHERE observerKey = :observerKey")
    suspend fun countSimultaneousLinksForObserver(observerKey: String): Int

    @Query("DELETE FROM coordinator_simultaneous_links WHERE observerKey = :observerKey AND simultaneousGroupId = :groupId")
    suspend fun deleteSimultaneousLinksForObserverGroup(observerKey: String, groupId: String)

    @Query("DELETE FROM coordinator_simultaneous_links")
    suspend fun deleteAllSimultaneousLinks()

    @Query("DELETE FROM coordinator_observations")
    suspend fun deleteAllObservations()

    @Query("DELETE FROM coordinator_station_visits")
    suspend fun deleteAllStationVisits()

    @Query("DELETE FROM coordinator_submissions")
    suspend fun deleteAllSubmissions()
}
