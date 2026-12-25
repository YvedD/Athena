package be.npmiddenkust.athena.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface SurveyDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void saveRound(SurveyRoundEntity round);

    @Update(onConflict = OnConflictStrategy.ABORT)
    int updateRound(SurveyRoundEntity round);

    @Query("SELECT * FROM survey_rounds WHERE surveyYear = :year AND roundNumber = :number LIMIT 1")
    SurveyRoundEntity findRound(int year, int number);

    @Query("SELECT * FROM survey_rounds WHERE surveyYear = :year ORDER BY roundNumber")
    List<SurveyRoundEntity> getRoundsForYear(int year);

    @Query("SELECT * FROM survey_rounds ORDER BY surveyYear, roundNumber")
    List<SurveyRoundEntity> getAllSurveyRounds();

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertFieldSurveyVisit(FieldSurveyVisitEntity visit);

    @Update(onConflict = OnConflictStrategy.ABORT)
    int updateFieldSurveyVisit(FieldSurveyVisitEntity visit);

    @Query("SELECT * FROM field_survey_visits WHERE surveyYear = :year AND utmCode = :utmCode AND surveyDate = :surveyDate LIMIT 1")
    FieldSurveyVisitEntity findFieldSurveyVisit(int year, String utmCode, String surveyDate);

    @Query("SELECT * FROM field_survey_visits WHERE surveyYear = :year AND utmCode = :utmCode ORDER BY roundNumber")
    List<FieldSurveyVisitEntity> getFieldSurveyVisitsForUtm(int year, String utmCode);

    @Query("SELECT * FROM field_survey_visits ORDER BY surveyYear, utmCode, surveyDate")
    List<FieldSurveyVisitEntity> getAllFieldSurveyVisits();

    @Query("DELETE FROM survey_stations WHERE roundId = :roundId")
    void deleteStationsForRound(String roundId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveStations(List<SurveyStationEntity> stations);

    @Query("SELECT * FROM survey_stations WHERE roundId = :roundId ORDER BY sequenceNumber")
    List<SurveyStationEntity> getStationsForRound(String roundId);

    @Query("SELECT * FROM survey_stations WHERE roundId = :roundId AND stationCode = :stationCode LIMIT 1")
    SurveyStationEntity findStation(String roundId, String stationCode);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertObservation(ObservationEntity observation);

    @Update(onConflict = OnConflictStrategy.ABORT)
    int updateObservation(ObservationEntity observation);

    @Query("DELETE FROM observations WHERE id = :observationId")
    int deleteObservation(String observationId);

    @Query("SELECT * FROM observations WHERE id = :observationId LIMIT 1")
    ObservationEntity findObservation(String observationId);

    @Query("SELECT * FROM observations ORDER BY createdAtMillis DESC")
    List<ObservationEntity> getAllObservations();

    @Query("SELECT * FROM observations WHERE roundId = :roundId ORDER BY createdAtMillis DESC")
    List<ObservationEntity> getObservationsForRound(String roundId);

    @Query("SELECT COUNT(*) FROM observations WHERE roundId = :roundId")
    int countObservationsForRound(String roundId);

    @Query("SELECT observationCode FROM observations WHERE roundId = :roundId")
    List<String> getObservationCodesForRound(String roundId);

    @Query("SELECT observationCode FROM observations WHERE visitId = :visitId")
    List<String> getObservationCodesForVisit(String visitId);

    @Query("SELECT * FROM observations WHERE visitId = :visitId ORDER BY createdAtMillis")
    List<ObservationEntity> getObservationsForVisit(String visitId);

    @Query("SELECT COUNT(*) FROM observations")
    int countObservations();
}
