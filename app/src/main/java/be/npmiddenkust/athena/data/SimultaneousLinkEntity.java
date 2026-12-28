package be.npmiddenkust.athena.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "simultaneous_links",
        foreignKeys = {
                @ForeignKey(
                        entity = ObservationEntity.class,
                        parentColumns = "id",
                        childColumns = "fromObservationId",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = ObservationEntity.class,
                        parentColumns = "id",
                        childColumns = "toObservationId",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("simultaneousGroupId"),
                @Index("fromObservationId"),
                @Index("toObservationId"),
                @Index("visitId")
        }
)
public class SimultaneousLinkEntity {
    public static final String STYLE_GREEN_DASHED_ARROW = "GREEN_DASHED_ARROW";

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String simultaneousGroupId = "";

    @Nullable
    public String visitId;

    @NonNull
    public String fromObservationId = "";

    @NonNull
    public String toObservationId = "";

    public double fromLatitude;
    public double fromLongitude;
    public double toLatitude;
    public double toLongitude;
    public double distanceMeters;

    @NonNull
    public String linkStyle = STYLE_GREEN_DASHED_ARROW;

    public long createdAtMillis;

    public SimultaneousLinkEntity() {}
}
