package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "station_visits",
    foreignKeys = [
        ForeignKey(
            entity = FieldSurveyVisitEntity::class,
            parentColumns = ["id"],
            childColumns = ["visitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("visitId"),
        Index(value = ["surveyYear", "utmCode", "quadrant"])
    ]
)
class StationVisitEntity(
    @PrimaryKey
    var id: String = "",
    var visitId: String? = null,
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
    var createdAtMillis: Long = 0L,
) {
    companion object {
        const val OUTCOME_IN_PROGRESS: String = "IN_PROGRESS"
        const val OUTCOME_OBSERVATION: String = "OBSERVATION"
        const val OUTCOME_NO_RESPONSE: String = "NO_RESPONSE"
        const val OUTCOME_ABORTED_TAWNY_OWL: String = "ABORTED_TAWNY_OWL"
        const val OUTCOME_ABORTED_WEATHER: String = "ABORTED_WEATHER"
    }
}
