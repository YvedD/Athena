package be.npmiddenkust.athena.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface CoordinatorDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertSubmission(CoordinatorSubmissionEntity submission);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertObservations(List<CoordinatorObservationEntity> observations);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertStationVisits(List<CoordinatorStationVisitEntity> visits);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertSimultaneousLinks(List<CoordinatorSimultaneousLinkEntity> links);

    @Query("SELECT * FROM coordinator_submissions ORDER BY importedAtMillis DESC, observerName ASC")
    List<CoordinatorSubmissionEntity> getAllSubmissions();

    @Query("SELECT * FROM coordinator_submissions WHERE observerKey = :observerKey LIMIT 1")
    CoordinatorSubmissionEntity findSubmissionByKey(String observerKey);

    @Query("SELECT * FROM coordinator_submissions WHERE dataSetId = :dataSetId AND dataSetId != '' LIMIT 1")
    CoordinatorSubmissionEntity findSubmissionByDataSetId(String dataSetId);

    @Query("DELETE FROM coordinator_submissions WHERE observerKey = :observerKey")
    int deleteSubmissionByKey(String observerKey);

    @Query("SELECT * FROM coordinator_observations ORDER BY surveyDate, observationTime, id")
    List<CoordinatorObservationEntity> getAllCoordinatorObservations();

    @Query("SELECT * FROM coordinator_observations WHERE observerKey = :observerKey ORDER BY surveyDate, observationTime, id")
    List<CoordinatorObservationEntity> getObservationsForObserver(String observerKey);

    @Query("SELECT COUNT(*) FROM coordinator_observations WHERE observerKey = :observerKey")
    int countObservationsForObserver(String observerKey);

    @Query("SELECT * FROM coordinator_station_visits ORDER BY surveyYear, surveyDate, startedAtMillis, id")
    List<CoordinatorStationVisitEntity> getAllCoordinatorStationVisits();

    @Query("SELECT * FROM coordinator_station_visits WHERE observerKey = :observerKey ORDER BY surveyYear, surveyDate, startedAtMillis, id")
    List<CoordinatorStationVisitEntity> getStationVisitsForObserver(String observerKey);

    @Query("SELECT COUNT(*) FROM coordinator_station_visits WHERE observerKey = :observerKey")
    int countStationVisitsForObserver(String observerKey);

    @Query("SELECT * FROM coordinator_simultaneous_links ORDER BY observerKey, simultaneousGroupId, id")
    List<CoordinatorSimultaneousLinkEntity> getAllCoordinatorSimultaneousLinks();

    @Query("SELECT * FROM coordinator_simultaneous_links WHERE observerKey = :observerKey ORDER BY simultaneousGroupId, id")
    List<CoordinatorSimultaneousLinkEntity> getSimultaneousLinksForObserver(String observerKey);

    @Query("SELECT COUNT(*) FROM coordinator_simultaneous_links WHERE observerKey = :observerKey")
    int countSimultaneousLinksForObserver(String observerKey);

    @Query("DELETE FROM coordinator_simultaneous_links WHERE observerKey = :observerKey AND simultaneousGroupId = :groupId")
    void deleteSimultaneousLinksForObserverGroup(String observerKey, String groupId);
}
