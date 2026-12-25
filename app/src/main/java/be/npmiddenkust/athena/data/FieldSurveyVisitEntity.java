package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "field_survey_visits",
        indices = {
                @Index(value = {"surveyYear", "utmCode", "surveyDate"}, unique = true),
                @Index(value = {"surveyYear", "utmCode", "roundNumber"}, unique = true)
        }
)
public class FieldSurveyVisitEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    public int surveyYear;
    public int roundNumber;
    @NonNull public String utmCode = "";
    @NonNull public String surveyDate = "";
    public double stationLatitude;
    public double stationLongitude;
    public long startedAtMillis;
    public long createdAtMillis;

    public FieldSurveyVisitEntity() {}
}
