package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "survey_stations",
    foreignKeys = [
        ForeignKey(
            entity = SurveyRoundEntity::class,
            parentColumns = ["id"],
            childColumns = ["roundId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("roundId"),
        Index(value = ["roundId", "stationCode"])
    ]
)
class SurveyStationEntity(
    @PrimaryKey
    var id: String = "",
    var roundId: String = "",
    var sequenceNumber: Int = 0,
    var stationCode: String = "",
    var cassetteStartTime: String = "",
    var observationNumber1: String = "",
    var callFrom1: String = "",
    var observationNumber2: String = "",
    var callFrom2: String = "",
    var observationNumber3: String = "",
    var callFrom3: String = "",
    var hasCoordinates: Boolean = false,
    var latitude: Double = 0.0,
    var longitude: Double = 0.0,
    var utmCode: String = "",
    var utmQuadrant: String = "",
    var createdAtMillis: Long = 0L,
)
