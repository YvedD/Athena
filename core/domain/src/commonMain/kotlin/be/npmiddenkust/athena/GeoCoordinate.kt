package be.npmiddenkust.athena

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Platformonafhankelijke WGS84-coördinaat voor domein- en netwerklogica.
 */
data class GeoCoordinate(
    val latitude: Double,
    val longitude: Double
) {
    val isValid: Boolean
        get() = GeoMath.isValidCoordinate(latitude, longitude)
}

/**
 * Pure-Kotlin WGS84 geodetische hulpfuncties (vervangt `android.location.Location.distanceBetween`).
 */
object GeoMath {
    private const val WGS84_A = 6_378_137.0
    private const val WGS84_F = 1.0 / 298.257223563
    private const val WGS84_B = WGS84_A * (1.0 - WGS84_F)
    private const val MEAN_EARTH_RADIUS_M = 6_371_008.8

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double = distanceAndBearing(lat1, lon1, lat2, lon2).first

    fun bearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double = distanceAndBearing(lat1, lon1, lat2, lon2).second

    /**
     * Berekent geodetische afstand (meter) en beginpeiling (graden in `[0, 360)`) op de WGS84-ellipsoïde
     * via Vincenty's inverse formule, met Haversine-terugval bij antipodale punten.
     */
    fun distanceAndBearing(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Pair<Double, Double> {
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) {
            return 0.0 to 0.0
        }
        if (lat1 == lat2 && lon1 == lon2) {
            return 0.0 to 0.0
        }

        val phi1 = lat1.toRadians()
        val phi2 = lat2.toRadians()
        val l = (lon2 - lon1).toRadians()

        val u1 = atan2((1.0 - WGS84_F) * sin(phi1), cos(phi1))
        val u2 = atan2((1.0 - WGS84_F) * sin(phi2), cos(phi2))
        val sinU1 = sin(u1)
        val cosU1 = cos(u1)
        val sinU2 = sin(u2)
        val cosU2 = cos(u2)

        var lambda = l
        var sinSigma = 0.0
        var cosSigma = 0.0
        var sigma = 0.0
        var cosSqAlpha = 0.0
        var cos2SigmaM = 0.0
        var sinLambda = 0.0
        var cosLambda = 0.0
        var converged = false

        for (iter in 0 until 20) {
            sinLambda = sin(lambda)
            cosLambda = cos(lambda)
            val term1 = cosU2 * sinLambda
            val term2 = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
            sinSigma = sqrt(term1 * term1 + term2 * term2)
            if (sinSigma == 0.0) {
                return 0.0 to 0.0
            }
            cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            cosSqAlpha = 1.0 - sinAlpha * sinAlpha
            cos2SigmaM = if (cosSqAlpha != 0.0) {
                cosSigma - 2.0 * sinU1 * sinU2 / cosSqAlpha
            } else {
                0.0
            }
            val c = (WGS84_F / 16.0) * cosSqAlpha * (4.0 + WGS84_F * (4.0 - 3.0 * cosSqAlpha))
            val prevLambda = lambda
            lambda = l + (1.0 - c) * WGS84_F * sinAlpha * (
                sigma + c * sinSigma * (
                    cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM)
                    )
                )
            if (abs(lambda - prevLambda) < 1e-12) {
                converged = true
                break
            }
        }

        if (!converged) {
            return haversineFallback(phi1, phi2, l)
        }

        val uSq = cosSqAlpha * (WGS84_A * WGS84_A - WGS84_B * WGS84_B) / (WGS84_B * WGS84_B)
        val a = 1.0 + (uSq / 16384.0) * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val b = (uSq / 1024.0) * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))
        val deltaSigma = b * sinSigma * (
            cos2SigmaM + (b / 4.0) * (
                cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                    (b / 6.0) * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                    (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                )
            )
        val distance = (WGS84_B * a * (sigma - deltaSigma)).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val initialBearingRad = atan2(
            cosU2 * sinLambda,
            cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
        )
        val bearing = normalizeBearing(initialBearingRad.toDegrees())
        return distance to bearing
    }

    private fun haversineFallback(phi1: Double, phi2: Double, deltaLon: Double): Pair<Double, Double> {
        val dPhi = phi2 - phi1
        val a = sin(dPhi / 2.0).pow(2) + cos(phi1) * cos(phi2) * sin(deltaLon / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        val distance = MEAN_EARTH_RADIUS_M * c
        val y = sin(deltaLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLon)
        val bearing = normalizeBearing(atan2(y, x).toDegrees())
        return distance to bearing
    }

    private fun normalizeBearing(degrees: Double): Double =
        if (degrees.isFinite()) ((degrees % 360.0) + 360.0) % 360.0 else 0.0

    internal fun Double.toRadians(): Double = this * (PI / 180.0)
    internal fun Double.toDegrees(): Double = this * (180.0 / PI)
}
