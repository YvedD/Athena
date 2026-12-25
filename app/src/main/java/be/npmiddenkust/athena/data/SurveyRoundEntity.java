package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "survey_rounds",
        indices = {@Index(value = {"surveyYear", "roundNumber"}, unique = true)}
)
public class SurveyRoundEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    public int surveyYear;
    public int roundNumber;
    @NonNull public String observerName = "";
    @NonNull public String organization = "";
    @NonNull public String streetAddress = "";
    @ColumnInfo(defaultValue = "''")
    @NonNull public String postalCode = "";
    @NonNull public String municipality = "";
    @NonNull public String phone = "";
    @NonNull public String email = "";
    @NonNull public String coObservers = "";
    @NonNull public String surveyDate = "";
    @NonNull public String mapSheetNumber = "";
    @NonNull public String areaMunicipality = "";
    @NonNull public String temperatureC = "";
    @NonNull public String precipitation = "";
    @NonNull public String cloudCover = "";
    @NonNull public String moonPhase = "";
    @NonNull public String wind = "";
    @NonNull public String stationsJson = "[]";
    public long createdAtMillis;
    public long updatedAtMillis;

    public SurveyRoundEntity() {}
}
