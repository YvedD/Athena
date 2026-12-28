package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "coordinator_observations",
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
                @Index("stationUtmCode"),
                @Index("surveyYear")
        }
)
public class CoordinatorObservationEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull public String observerKey = "";
    @NonNull public String originalObservationId = "";
    @NonNull public String observerName = "";
    public int surveyYear;
    @NonNull public String surveyDate = "";
    public int roundNumber;
    @NonNull public String observationCode = "";
    @NonNull public String observationTime = "";
    public long observedAtMillis;
    @NonNull public String species = "Steenuil";
    public int individualCount = 1;
    @NonNull public String behaviorType = "";
    @NonNull public String observationType = "";
    public boolean simultaneous;
    @NonNull public String simultaneousGroupId = "";
    @NonNull public String triggerPhase = "";
    public int responseLatencySeconds = -1;
    public boolean hasCoordinates;
    public double latitude;
    public double longitude;
    public boolean hasObserverCoordinates;
    public double observerLatitude;
    public double observerLongitude;
    @NonNull public String utmCode = "";
    @NonNull public String utmQuadrant = "";
    @NonNull public String stationUtmCode = "";
    public double headingDegrees;
    public double distanceMeters;
    public boolean hasDistance;
    @NonNull public String directionAndDistance = "";
    @NonNull public String temperatureC = "";
    @NonNull public String precipitation = "";
    @NonNull public String cloudCover = "";
    @NonNull public String wind = "";
    public int windBeaufort = -1;
    public double windSpeedMs = -1.0;
    @NonNull public String moonPhase = "";
    @NonNull public String notes = "";

    public CoordinatorObservationEntity() {}
}
