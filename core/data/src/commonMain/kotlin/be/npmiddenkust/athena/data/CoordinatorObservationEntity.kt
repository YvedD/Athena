package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "coordinator_observations",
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
        Index("stationUtmCode"),
        Index("surveyYear")
    ]
)
class CoordinatorObservationEntity(
    @PrimaryKey
    var id: String = "",
    var observerKey: String = "",
    var originalObservationId: String = "",
    var observerName: String = "",
    var surveyYear: Int = 0,
    var surveyDate: String = "",
    var roundNumber: Int = 0,
    var observationCode: String = "",
    var observationTime: String = "",
    var observedAtMillis: Long = 0L,
    var species: String = "Steenuil",
    var individualCount: Int = 1,
    var behaviorType: String = "",
    var observationType: String = "",
    var simultaneous: Boolean = false,
    var simultaneousGroupId: String = "",
    var triggerPhase: String = "",
    var responseLatencySeconds: Int = -1,
    var hasCoordinates: Boolean = false,
    var latitude: Double = 0.0,
    var longitude: Double = 0.0,
    var hasObserverCoordinates: Boolean = false,
    var observerLatitude: Double = 0.0,
    var observerLongitude: Double = 0.0,
    var utmCode: String = "",
    var utmQuadrant: String = "",
    var stationUtmCode: String = "",
    var headingDegrees: Double = 0.0,
    var distanceMeters: Double = 0.0,
    var hasDistance: Boolean = false,
    var directionAndDistance: String = "",
    var temperatureC: String = "",
    var precipitation: String = "",
    var cloudCover: String = "",
    var wind: String = "",
    var windBeaufort: Int = -1,
    var windSpeedMs: Double = -1.0,
    var moonPhase: String = "",
    var notes: String = "",
)
