package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "coordinator_simultaneous_links",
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
                @Index("simultaneousGroupId")
        }
)
public class CoordinatorSimultaneousLinkEntity {
    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull public String observerKey = "";
    @NonNull public String originalLinkId = "";
    @NonNull public String simultaneousGroupId = "";
    @NonNull public String fromObservationId = "";
    @NonNull public String toObservationId = "";
    public double fromLatitude;
    public double fromLongitude;
    public double toLatitude;
    public double toLongitude;
    public double distanceMeters;
    @NonNull public String linkStyle = SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW;
    public long createdAtMillis;

    public CoordinatorSimultaneousLinkEntity() {}
}
