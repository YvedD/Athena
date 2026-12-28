package be.npmiddenkust.athena.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "survey_rounds",
    indices = [Index(value = ["surveyYear", "roundNumber"], unique = true)]
)
class SurveyRoundEntity(
    @PrimaryKey
    var id: String = "",
    var surveyYear: Int = 0,
    var roundNumber: Int = 0,
    var observerName: String = "",
    var organization: String = "",
    var streetAddress: String = "",
    @ColumnInfo(defaultValue = "''")
    var postalCode: String = "",
    var municipality: String = "",
    var phone: String = "",
    var email: String = "",
    var coObservers: String = "",
    var surveyDate: String = "",
    var mapSheetNumber: String = "",
    var areaMunicipality: String = "",
    var temperatureC: String = "",
    var precipitation: String = "",
    var cloudCover: String = "",
    var moonPhase: String = "",
    var wind: String = "",
    var stationsJson: String = "[]",
    var createdAtMillis: Long = 0L,
    var updatedAtMillis: Long = 0L,
)
