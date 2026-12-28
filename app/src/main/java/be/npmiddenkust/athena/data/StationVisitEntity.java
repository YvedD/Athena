package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "station_visits",
        foreignKeys = {
                @ForeignKey(
                        entity = FieldSurveyVisitEntity.class,
                        parentColumns = "id",
                        childColumns = "visitId",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("visitId"),
                @Index(value = {"surveyYear", "utmCode", "quadrant"})
        }
)
public class StationVisitEntity {
    public static final String OUTCOME_IN_PROGRESS = "IN_PROGRESS";
    public static final String OUTCOME_OBSERVATION = "OBSERVATION";
    public static final String OUTCOME_NO_RESPONSE = "NO_RESPONSE";
    public static final String OUTCOME_ABORTED_TAWNY_OWL = "ABORTED_TAWNY_OWL";
    public static final String OUTCOME_ABORTED_WEATHER = "ABORTED_WEATHER";

    @PrimaryKey
    @NonNull
    public String id = "";

    @Nullable
    public String visitId;
    public int surveyYear;
    public int roundNumber;
    @NonNull public String utmCode = "";
    @NonNull public String quadrant = "";
    @NonNull public String surveyDate = "";
    public double latitude;
    public double longitude;
    public long startedAtMillis;
    public long endedAtMillis;
    public int playbackDurationSeconds;
    @NonNull public String outcome = "";
    @NonNull public String temperatureC = "";
    @NonNull public String precipitation = "";
    @NonNull public String cloudCover = "";
    @NonNull public String wind = "";
    public int windBeaufort = -1;
    public double windSpeedMs = -1.0;
    @NonNull public String moonPhase = "";
    @NonNull public String notes = "";
    public long createdAtMillis;

    public StationVisitEntity() {}
}
