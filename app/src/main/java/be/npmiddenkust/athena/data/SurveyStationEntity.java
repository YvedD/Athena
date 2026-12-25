package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "survey_stations",
        foreignKeys = @ForeignKey(
                entity = SurveyRoundEntity.class,
                parentColumns = "id",
                childColumns = "roundId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index("roundId"), @Index(value = {"roundId", "stationCode"})}
)
public class SurveyStationEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String roundId = "";
    public int sequenceNumber;
    @NonNull public String stationCode = "";
    @NonNull public String cassetteStartTime = "";
    @NonNull public String observationNumber1 = "";
    @NonNull public String callFrom1 = "";
    @NonNull public String observationNumber2 = "";
    @NonNull public String callFrom2 = "";
    @NonNull public String observationNumber3 = "";
    @NonNull public String callFrom3 = "";
    public boolean hasCoordinates;
    public double latitude;
    public double longitude;
    @NonNull public String utmCode = "";
    @NonNull public String utmQuadrant = "";
    public long createdAtMillis;

    public SurveyStationEntity() {}
}
