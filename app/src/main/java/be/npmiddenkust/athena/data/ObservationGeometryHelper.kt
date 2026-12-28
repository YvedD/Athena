package be.npmiddenkust.athena.data

import android.location.Location
import be.npmiddenkust.athena.UtmUtil
import kotlin.math.roundToInt

/**
 * Pure geometrie-hulpfuncties voor het bijwerken en herberekenen van doel- en
 * standplaatscoördinaten, UTM/MGRS-velden, peiling en afstand op [ObservationEntity].
 */
object ObservationGeometryHelper {

    const val SOURCE_MANUAL_MAP = "MANUAL_MAP"

    fun applyTargetLocation(
        observation: ObservationEntity,
        latitude: Double,
        longitude: Double,
        coordinateSource: String = SOURCE_MANUAL_MAP
    ) {
        require(isValidCoordinate(latitude, longitude)) {
            "Ongeldige doelcoördinaten: ($latitude, $longitude)"
        }
        observation.hasCoordinates = true
        observation.latitude = latitude
        observation.longitude = longitude
        observation.coordinateSource = coordinateSource

        val cell = UtmUtil.cellFor(latitude, longitude)
        if (cell != null) {
            observation.utmCode = cell.hok
            observation.utmQuadrant = cell.kwadrant
            observation.mgrs = cell.mgrs
            observation.utmEasting = cell.easting
            observation.utmNorthing = cell.northing
        } else {
            observation.utmCode = ""
            observation.utmQuadrant = ""
            observation.mgrs = ""
            observation.utmEasting = 0.0
            observation.utmNorthing = 0.0
        }

        recalculateBearingAndDistance(observation)
    }

    fun applyObserverLocation(
        observation: ObservationEntity,
        observerLatitude: Double,
        observerLongitude: Double
    ) {
        require(isValidCoordinate(observerLatitude, observerLongitude)) {
            "Ongeldige standplaatscoördinaten: ($observerLatitude, $observerLongitude)"
        }
        observation.hasObserverCoordinates = true
        observation.observerLatitude = observerLatitude
        observation.observerLongitude = observerLongitude

        UtmUtil.cellFor(observerLatitude, observerLongitude)?.let { cell ->
            observation.stationUtmCode = cell.hok
        }

        recalculateBearingAndDistance(observation)
    }

    fun clearTargetLocation(observation: ObservationEntity) {
        observation.hasCoordinates = false
        observation.latitude = 0.0
        observation.longitude = 0.0
        observation.utmCode = ""
        observation.utmQuadrant = ""
        observation.mgrs = ""
        observation.utmEasting = 0.0
        observation.utmNorthing = 0.0
        observation.coordinateSource = ""
        observation.hasDistance = false
        observation.distanceMeters = 0.0
        observation.headingDegrees = 0.0
        observation.directionAndDistance = ""
    }

    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) {
            return 0.0
        }
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0].toDouble().takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    }

    fun formatDirectionAndDistance(headingDegrees: Double, distanceMeters: Double): String {
        val normalizedHeading = if (headingDegrees.isFinite()) {
            ((headingDegrees.roundToInt() % 360) + 360) % 360
        } else {
            0
        }
        val roundedDistance = if (distanceMeters.isFinite()) {
            distanceMeters.roundToInt().coerceAtLeast(0)
        } else {
            0
        }
        return "$normalizedHeading° / $roundedDistance m"
    }

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    private fun recalculateBearingAndDistance(observation: ObservationEntity) {
        if (!observation.hasObserverCoordinates || !observation.hasCoordinates) {
            return
        }
        if (!isValidCoordinate(observation.observerLatitude, observation.observerLongitude) ||
            !isValidCoordinate(observation.latitude, observation.longitude)
        ) {
            return
        }
        val results = FloatArray(2)
        Location.distanceBetween(
            observation.observerLatitude,
            observation.observerLongitude,
            observation.latitude,
            observation.longitude,
            results
        )
        val distance = results[0].toDouble().takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val rawBearing = results[1].toDouble()
        val heading = if (rawBearing.isFinite()) {
            ((rawBearing % 360.0) + 360.0) % 360.0
        } else {
            0.0
        }
        observation.headingDegrees = heading
        observation.distanceMeters = distance
        observation.hasDistance = true
        observation.directionAndDistance = formatDirectionAndDistance(heading, distance)
    }
}
