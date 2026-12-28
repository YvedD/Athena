package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "coordinator_station_visits",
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
        Index("utmCode"),
        Index("surveyYear")
    ]
)
class CoordinatorStationVisitEntity(
    @PrimaryKey
    var id: String = "",
    var observerKey: String = "",
    var originalVisitId: String = "",
    var observerName: String = "",
    var surveyYear: Int = 0,
    var roundNumber: Int = 0,
    var utmCode: String = "",
    var quadrant: String = "",
    var surveyDate: String = "",
    var latitude: Double = 0.0,
    var longitude: Double = 0.0,
    var startedAtMillis: Long = 0L,
    var endedAtMillis: Long = 0L,
    var playbackDurationSeconds: Int = 0,
    var outcome: String = "",
    var temperatureC: String = "",
    var precipitation: String = "",
    var cloudCover: String = "",
    var wind: String = "",
    var windBeaufort: Int = -1,
    var windSpeedMs: Double = -1.0,
    var moonPhase: String = "",
    var notes: String = "",
)
