package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "simultaneous_links",
    foreignKeys = [
        ForeignKey(
            entity = ObservationEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromObservationId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ObservationEntity::class,
            parentColumns = ["id"],
            childColumns = ["toObservationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("simultaneousGroupId"),
        Index("fromObservationId"),
        Index("toObservationId"),
        Index("visitId")
    ]
)
class SimultaneousLinkEntity(
    @PrimaryKey
    var id: String = "",
    var simultaneousGroupId: String = "",
    var visitId: String? = null,
    var fromObservationId: String = "",
    var toObservationId: String = "",
    var fromLatitude: Double = 0.0,
    var fromLongitude: Double = 0.0,
    var toLatitude: Double = 0.0,
    var toLongitude: Double = 0.0,
    var distanceMeters: Double = 0.0,
    var linkStyle: String = STYLE_GREEN_DASHED_ARROW,
    var createdAtMillis: Long = 0L,
) {
    companion object {
        const val STYLE_GREEN_DASHED_ARROW: String = "GREEN_DASHED_ARROW"
    }
}
