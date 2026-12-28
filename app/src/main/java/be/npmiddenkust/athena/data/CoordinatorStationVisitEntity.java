package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "coordinator_station_visits",
        foreignKeys = {
                @ForeignKey(
                        entity = CoordinatorSubmissionEntity.class,
                        parentColumns = "observerKey",
                        childColumns = "observerKey",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("observerKey"),
                @Index("utmCode"),
                @Index("surveyYear")
        }
)
public class CoordinatorStationVisitEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull public String observerKey = "";
    @NonNull public String originalVisitId = "";
    @NonNull public String observerName = "";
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

    public CoordinatorStationVisitEntity() {}
}
