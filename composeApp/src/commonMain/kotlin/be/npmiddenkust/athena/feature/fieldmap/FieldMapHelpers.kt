package be.npmiddenkust.athena.feature.fieldmap

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationEntity
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Pure multiplatform hulpfuncties voor veldkaart-geometrie, tijdnotatie en het veilig klonen van
 * [ObservationEntity] zonder Android- of JVM-specifieke API's.
 */
@OptIn(ExperimentalTime::class)
object FieldMapHelpers {
    const val SPECIES_LITTLE_OWL = "Steenuil"
    const val SPECIES_TAWNY_OWL = "Bosuil"
    const val BEHAVIOR_TERRITORIAL_CALL = "TERRITORIAL_CALL"
    const val BEHAVIOR_DUET_PAIR = "DUET_PAIR"
    const val BEHAVIOR_ALARM_CONTACT = "ALARM_CONTACT"
    const val BEHAVIOR_SIGHT = "SIGHT"

    private const val EARTH_RADIUS_METERS = 6_371_008.8

    fun hasValidStationCoordinates(latitude: Double, longitude: Double): Boolean =
        GeoMath.isValidCoordinate(latitude, longitude) &&
            !(latitude == 0.0 && longitude == 0.0)

    fun hasValidCoordinates(record: ObservationEntity): Boolean =
        record.hasCoordinates && GeoMath.isValidCoordinate(record.latitude, record.longitude)

    fun normalizeBearingDegrees(degrees: Double): Double =
        if (degrees.isFinite()) ((degrees % 360.0) + 360.0) % 360.0 else 0.0

    fun normalizeUtmDisplayCode(utmCode: String): String =
        UtmUtil.parseAssignedBlock(utmCode)?.displayCode
            ?: utmCode.trim().uppercase()

    /**
     * Berekent het bestemmingspunt vanaf [origin] op [distanceMeters] langs [bearingDegrees]
     * (ware noorden, graden met de klok mee).
     */
    fun destinationPoint(
        origin: GeoCoordinate,
        distanceMeters: Double,
        bearingDegrees: Double,
    ): GeoCoordinate {
        if (!origin.isValid || !distanceMeters.isFinite() || distanceMeters <= 0.0) {
            return origin
        }
        val lat1 = origin.latitude * PI / 180.0
        val lon1 = origin.longitude * PI / 180.0
        val bearingRad = normalizeBearingDegrees(bearingDegrees) * PI / 180.0
        val angularDistance = distanceMeters / EARTH_RADIUS_METERS

        val sinLat1 = sin(lat1)
        val cosLat1 = cos(lat1)
        val sinAd = sin(angularDistance)
        val cosAd = cos(angularDistance)

        val lat2 = asin((sinLat1 * cosAd + cosLat1 * sinAd * cos(bearingRad)).coerceIn(-1.0, 1.0))
        val lon2 = lon1 + atan2(
            sin(bearingRad) * sinAd * cosLat1,
            cosAd - sinLat1 * sin(lat2),
        )
        val latDeg = (lat2 * 180.0 / PI).coerceIn(-90.0, 90.0)
        val lonDeg = (((lon2 * 180.0 / PI) + 540.0) % 360.0) - 180.0
        return GeoCoordinate(latDeg, lonDeg)
    }

    fun formatBearingAndDistance(headingDegrees: Double, distanceMeters: Double): String {
        val h = normalizeBearingDegrees(headingDegrees).roundToInt() % 360
        val d = if (distanceMeters.isFinite()) distanceMeters.roundToInt().coerceAtLeast(0) else 0
        return "$h° · $d m"
    }

    fun formatBearingOnly(headingDegrees: Double): String {
        val h = normalizeBearingDegrees(headingDegrees).roundToInt() % 360
        return "$h°"
    }

    fun formatHm(epochMillis: Long): String {
        val ldt = Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
    }

    fun formatHms(epochMillis: Long): String {
        val ldt = Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return "${ldt.hour.toString().padStart(2, '0')}:" +
            "${ldt.minute.toString().padStart(2, '0')}:" +
            ldt.second.toString().padStart(2, '0')
    }

    fun formatProtocolTimer(remainingMillis: Long): String {
        val totalSeconds = ((remainingMillis + 999L) / 1_000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }

    /**
     * Behoudt de exacte seconden van [originalMillis] als [enteredHm] gelijk bleef aan [originalFormattedHm];
     * anders wordt de opgegeven `HH:mm` op dezelfde datum toegepast met 00 seconden.
     */
    fun adjustTimeKeepingSecondsIfUnchanged(
        originalMillis: Long,
        originalFormattedHm: String,
        enteredHm: String,
    ): Long {
        if (enteredHm == originalFormattedHm) return originalMillis
        val parts = enteredHm.split(":")
        if (parts.size != 2) return originalMillis
        val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return originalMillis
        val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return originalMillis
        val zone = TimeZone.currentSystemDefault()
        val originalDate = Instant.fromEpochMilliseconds(originalMillis).toLocalDateTime(zone).date
        val updated = LocalDateTime(originalDate, LocalTime(hour, minute, 0, 0))
        return updated.toInstant(zone).toEpochMilliseconds()
    }

    fun isValidTimeHm(value: String): Boolean =
        Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(value.trim())

    fun cloneObservationEntity(source: ObservationEntity): ObservationEntity =
        ObservationEntity().apply {
            id = source.id
            roundId = source.roundId
            visitId = source.visitId
            roundNumber = source.roundNumber
            observationCode = source.observationCode
            observationTime = source.observationTime
            observationType = source.observationType
            simultaneous = source.simultaneous
            directionAndDistance = source.directionAndDistance
            hasDistance = source.hasDistance
            distanceMeters = source.distanceMeters
            headingDegrees = source.headingDegrees
            notes = source.notes
            species = source.species
            stationCode = source.stationCode
            hasCoordinates = source.hasCoordinates
            latitude = source.latitude
            longitude = source.longitude
            hasObserverCoordinates = source.hasObserverCoordinates
            observerLatitude = source.observerLatitude
            observerLongitude = source.observerLongitude
            utmCode = source.utmCode
            utmQuadrant = source.utmQuadrant
            mgrs = source.mgrs
            utmEasting = source.utmEasting
            utmNorthing = source.utmNorthing
            coordinateSource = source.coordinateSource
            temperatureC = source.temperatureC
            precipitation = source.precipitation
            cloudCover = source.cloudCover
            moonPhase = source.moonPhase
            wind = source.wind
            observedAtMillis = source.observedAtMillis
            createdAtMillis = source.createdAtMillis
            stationUtmCode = source.stationUtmCode
            triggerPhase = source.triggerPhase
            responseLatencySeconds = source.responseLatencySeconds
            behaviorType = source.behaviorType
            individualCount = source.individualCount
            simultaneousGroupId = source.simultaneousGroupId
            windBeaufort = source.windBeaufort
            windSpeedMs = source.windSpeedMs
        }
}
