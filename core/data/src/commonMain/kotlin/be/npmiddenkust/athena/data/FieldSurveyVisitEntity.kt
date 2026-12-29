package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "field_survey_visits",
    indices = [
        Index(value = ["surveyYear", "utmCode", "surveyDate"]),
        Index(value = ["surveyYear", "utmCode", "roundNumber"], unique = true)
    ]
)
class FieldSurveyVisitEntity(
    @PrimaryKey
    var id: String = "",
    var surveyYear: Int = 0,
    var roundNumber: Int = 0,
    var utmCode: String = "",
    var surveyDate: String = "",
    var stationLatitude: Double = 0.0,
    var stationLongitude: Double = 0.0,
    var startedAtMillis: Long = 0L,
    var createdAtMillis: Long = 0L,
)
