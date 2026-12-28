package be.npmiddenkust.athena.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "observations",
    foreignKeys = [
        ForeignKey(
            entity = SurveyRoundEntity::class,
            parentColumns = ["id"],
            childColumns = ["roundId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FieldSurveyVisitEntity::class,
            parentColumns = ["id"],
            childColumns = ["visitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("roundId"),
        Index("createdAtMillis"),
        Index("visitId"),
        Index("stationUtmCode"),
        Index(value = ["stationUtmCode", "observedAtMillis"])
    ]
)
class ObservationEntity(
    @PrimaryKey
    var id: String = "",
    var roundId: String = "",
    var visitId: String? = null,
    var roundNumber: Int = 0,
    var observationCode: String = "",
    var observationTime: String = "",
    var observationType: String = "",
    var simultaneous: Boolean = false,
    var directionAndDistance: String = "",
    var hasDistance: Boolean = false,
    var distanceMeters: Double = 0.0,
    var headingDegrees: Double = 0.0,
    var notes: String = "",
    var species: String = "Steenuil",
    var stationCode: String = "",
    var hasCoordinates: Boolean = false,
    var latitude: Double = 0.0,
    var longitude: Double = 0.0,
    var hasObserverCoordinates: Boolean = false,
    var observerLatitude: Double = 0.0,
    var observerLongitude: Double = 0.0,
    var utmCode: String = "",
    var utmQuadrant: String = "",
    var mgrs: String = "",
    var utmEasting: Double = 0.0,
    var utmNorthing: Double = 0.0,
    var coordinateSource: String = "",
    var temperatureC: String = "",
    var precipitation: String = "",
    var cloudCover: String = "",
    var moonPhase: String = "",
    var wind: String = "",
    var observedAtMillis: Long = 0L,
    var createdAtMillis: Long = 0L,
    @ColumnInfo(defaultValue = "''")
    var stationUtmCode: String = "",
    @ColumnInfo(defaultValue = "''")
    var triggerPhase: String = "",
    @ColumnInfo(defaultValue = "-1")
    var responseLatencySeconds: Int = -1,
    @ColumnInfo(defaultValue = "''")
    var behaviorType: String = "",
    @ColumnInfo(defaultValue = "1")
    var individualCount: Int = 1,
    @ColumnInfo(defaultValue = "''")
    var simultaneousGroupId: String = "",
    @ColumnInfo(defaultValue = "-1")
    var windBeaufort: Int = -1,
    @ColumnInfo(defaultValue = "-1.0")
    var windSpeedMs: Double = -1.0,
)
