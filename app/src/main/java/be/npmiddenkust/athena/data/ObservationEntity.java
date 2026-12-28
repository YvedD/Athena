package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "observations",
        foreignKeys = {
                @ForeignKey(
                        entity = SurveyRoundEntity.class,
                        parentColumns = "id",
                        childColumns = "roundId",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = FieldSurveyVisitEntity.class,
                        parentColumns = "id",
                        childColumns = "visitId",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("roundId"),
                @Index("createdAtMillis"),
                @Index("visitId"),
                @Index("stationUtmCode"),
                @Index(value = {"stationUtmCode", "observedAtMillis"})
        }
)
public class ObservationEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String roundId = "";
    @Nullable
    public String visitId;
    public int roundNumber;
    @NonNull public String observationCode = "";
    @NonNull public String observationTime = "";
    @NonNull public String observationType = "";
    public boolean simultaneous;
    @NonNull public String directionAndDistance = "";
    public boolean hasDistance;
    public double distanceMeters;
    public double headingDegrees;
    @NonNull public String notes = "";
    @NonNull public String species = "Steenuil";
    @NonNull public String stationCode = "";
    public boolean hasCoordinates;
    public double latitude;
    public double longitude;
    public boolean hasObserverCoordinates;
    public double observerLatitude;
    public double observerLongitude;
    @NonNull public String utmCode = "";
    @NonNull public String utmQuadrant = "";
    @NonNull public String mgrs = "";
    public double utmEasting;
    public double utmNorthing;
    @NonNull public String coordinateSource = "";
    @NonNull public String temperatureC = "";
    @NonNull public String precipitation = "";
    @NonNull public String cloudCover = "";
    @NonNull public String moonPhase = "";
    @NonNull public String wind = "";
    public long observedAtMillis;
    public long createdAtMillis;

    @ColumnInfo(defaultValue = "''")
    @NonNull public String stationUtmCode = "";
    @ColumnInfo(defaultValue = "''")
    @NonNull public String triggerPhase = "";
    @ColumnInfo(defaultValue = "-1")
    public int responseLatencySeconds = -1;
    @ColumnInfo(defaultValue = "''")
    @NonNull public String behaviorType = "";
    @ColumnInfo(defaultValue = "1")
    public int individualCount = 1;
    @ColumnInfo(defaultValue = "''")
    @NonNull public String simultaneousGroupId = "";
    @ColumnInfo(defaultValue = "-1")
    public int windBeaufort = -1;
    @ColumnInfo(defaultValue = "-1.0")
    public double windSpeedMs = -1.0;

    public ObservationEntity() {}
}
