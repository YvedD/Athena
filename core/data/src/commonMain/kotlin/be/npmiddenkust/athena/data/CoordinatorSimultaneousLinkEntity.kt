package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "coordinator_simultaneous_links",
    foreignKeys = [
        ForeignKey(
            entity = CoordinatorSubmissionEntity::class,
            parentColumns = ["observerKey"],
            childColumns = ["observerKey"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("observerKey"),
        Index("simultaneousGroupId")
    ]
)
class CoordinatorSimultaneousLinkEntity(
    @PrimaryKey
    var id: String = "",
    var observerKey: String = "",
    var originalLinkId: String = "",
    var simultaneousGroupId: String = "",
    var fromObservationId: String = "",
    var toObservationId: String = "",
    var fromLatitude: Double = 0.0,
    var fromLongitude: Double = 0.0,
    var toLatitude: Double = 0.0,
    var toLongitude: Double = 0.0,
    var distanceMeters: Double = 0.0,
    var linkStyle: String = SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW,
    var createdAtMillis: Long = 0L,
)
