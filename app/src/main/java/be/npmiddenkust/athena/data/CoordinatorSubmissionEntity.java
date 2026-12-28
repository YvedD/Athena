package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "coordinator_submissions")
public class CoordinatorSubmissionEntity {
    public static final String SCOPE_FULL = "FULL";
    public static final String SCOPE_PARTIAL = "PARTIAL";

    @PrimaryKey
    @NonNull
    public String observerKey = "";

    @NonNull public String dataSetId = "";
    @NonNull public String observerName = "";
    @NonNull public String observerEmail = "";
    @NonNull public String observerPhone = "";
    @NonNull public String municipality = "";
    @NonNull public String exportScope = SCOPE_FULL;
    public long exportedAtMillis;
    public long importedAtMillis;
    @NonNull public String sourceFileName = "";
    @NonNull public String assignedUtmBlocksJson = "[]";
    @NonNull public String countedUtmBlocksJson = "[]";
    public int observationCount;
    public int nullVisitCount;

    public CoordinatorSubmissionEntity() {}
}
