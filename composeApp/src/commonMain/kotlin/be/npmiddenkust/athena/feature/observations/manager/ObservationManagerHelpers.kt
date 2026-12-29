package be.npmiddenkust.athena.feature.observations.manager

import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
internal object ObservationManagerHelpers {

    const val COORD_EPSILON = 1e-6

    fun parseCoordinate(raw: String?): Double? =
        raw?.trim()?.replace(',', '.')?.toDoubleOrNull()

    fun formatDecimal(value: Double, decimals: Int): String {
        if (!value.isFinite()) return ""
        val factor = 10.0.pow(decimals)
        val scaled = (value * factor).roundToLong()
        val negative = scaled < 0L
        val absScaled = abs(scaled)
        val intPart = absScaled / factor.toLong()
        val fracPart = (absScaled % factor.toLong()).toString().padStart(decimals, '0')
        return buildString {
            if (negative) append('-')
            append(intPart)
            append('.')
            append(fracPart)
        }
    }

    fun resolveInitialDateTime(epochMillis: Long, timeFallback: String): LocalDateTime {
        val zone = TimeZone.currentSystemDefault()
        val baseMillis = epochMillis.takeIf { it > 0L } ?: Clock.System.now().toEpochMilliseconds()
        val ldt = Instant.fromEpochMilliseconds(baseMillis).toLocalDateTime(zone)
        var hour = ldt.hour
        var minute = ldt.minute
        if (epochMillis <= 0L && timeFallback.matches(Regex("\\d{1,2}:\\d{2}"))) {
            val parts = timeFallback.split(":")
            hour = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: hour
            minute = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: minute
        }
        return LocalDateTime(ldt.date, LocalTime(hour, minute, 0, 0))
    }

    fun toEpochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val ldt = LocalDateTime(
            LocalDate(year, month, day),
            LocalTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59), 0, 0),
        )
        return ldt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }

    fun formatDate(year: Int, month: Int, day: Int): String =
        "${day.toString().padStart(2, '0')}/${month.toString().padStart(2, '0')}/${year.toString().padStart(4, '0')}"

    fun formatTime(hour: Int, minute: Int): String =
        "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

    fun formatDateTimeFromEpoch(epochMillis: Long): LocalDateTime =
        Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())

    fun buildOwlLocationSummary(
        hasTargetLocation: Boolean,
        owlLatText: String,
        owlLonText: String,
        stationLatText: String,
        stationLonText: String,
        original: ObservationEntity?,
    ): String {
        if (!hasTargetLocation) {
            return "Geen kaartlocatie vastgelegd voor dit exemplaar."
        }
        val owlLat = parseCoordinate(owlLatText)
        val owlLon = parseCoordinate(owlLonText)
        if (owlLat == null || owlLon == null || !ObservationGeometryHelper.isValidCoordinate(owlLat, owlLon)) {
            return "Voer geldige breedte- en lengtegraad in"
        }
        val owlCell = UtmUtil.cellFor(owlLat, owlLon)
        val utmCode = owlCell?.hok ?: original?.utmCode.orEmpty()
        val quadrant = owlCell?.kwadrant ?: original?.utmQuadrant.orEmpty()
        val mgrs = owlCell?.mgrs ?: original?.mgrs.orEmpty()

        val stationLat = parseCoordinate(stationLatText)
        val stationLon = parseCoordinate(stationLonText)
        val validStation = stationLat != null && stationLon != null &&
            ObservationGeometryHelper.isValidCoordinate(stationLat, stationLon)
        val bearingAndDistance = if (validStation) {
            val temp = ObservationEntity()
            ObservationGeometryHelper.applyObserverLocation(temp, stationLat!!, stationLon!!)
            ObservationGeometryHelper.applyTargetLocation(temp, owlLat, owlLon)
            temp.directionAndDistance
        } else {
            original?.directionAndDistance.orEmpty()
        }

        return buildString {
            append("Coördinaten: ${formatDecimal(owlLat, 5)}, ${formatDecimal(owlLon, 5)}")
            if (utmCode.isNotBlank()) {
                append("\nUTM: $utmCode · kwadrant ${quadrant.ifBlank { "-" }}")
            }
            if (mgrs.isNotBlank()) {
                append("\nMGRS: $mgrs")
            }
            if (bearingAndDistance.isNotBlank()) {
                append("\nRichting & afstand: $bearingAndDistance")
            }
        }
    }

    fun buildStationLocationSummary(
        mode: ObservationRecordMode,
        stationLatText: String,
        stationLonText: String,
        originalObs: ObservationEntity?,
        originalVisit: StationVisitEntity?,
    ): String {
        val stationLat = parseCoordinate(stationLatText)
        val stationLon = parseCoordinate(stationLonText)
        val validStation = stationLat != null && stationLon != null &&
            ObservationGeometryHelper.isValidCoordinate(stationLat, stationLon)
        val stationCell = if (validStation) UtmUtil.cellFor(stationLat!!, stationLon!!) else null

        return if (mode == ObservationRecordMode.OBSERVATION) {
            if (validStation) {
                val stationUtm = stationCell?.hok ?: originalObs?.stationUtmCode.orEmpty()
                buildString {
                    append("Coördinaten: ${formatDecimal(stationLat!!, 5)}, ${formatDecimal(stationLon!!, 5)}")
                    if (stationUtm.isNotBlank()) {
                        append("\nUTM-hok: $stationUtm")
                    }
                }
            } else {
                val utmFallback = originalObs?.stationUtmCode.orEmpty()
                if (utmFallback.isNotBlank()) {
                    "UTM-hok $utmFallback (geen GPS-coördinaten)"
                } else {
                    "Geen standplaatscoördinaten vastgelegd."
                }
            }
        } else {
            if (validStation) {
                val stationUtm = stationCell?.hok ?: originalVisit?.utmCode.orEmpty()
                val stationQuad = stationCell?.kwadrant ?: originalVisit?.quadrant.orEmpty()
                buildString {
                    append("Coördinaten: ${formatDecimal(stationLat!!, 5)}, ${formatDecimal(stationLon!!, 5)}")
                    if (stationUtm.isNotBlank()) {
                        append("\nUTM: $stationUtm · kwadrant ${stationQuad.ifBlank { "-" }}")
                    }
                }
            } else {
                val utmFallback = originalVisit?.utmCode.orEmpty()
                if (utmFallback.isNotBlank()) {
                    "UTM-hok $utmFallback (geen GPS-coördinaten)"
                } else {
                    "Geen standplaatscoördinaten vastgelegd."
                }
            }
        }
    }

    fun cloneObservation(source: ObservationEntity): ObservationEntity =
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

    fun cloneStationVisit(source: StationVisitEntity): StationVisitEntity =
        StationVisitEntity().apply {
            id = source.id
            visitId = source.visitId
            surveyYear = source.surveyYear
            roundNumber = source.roundNumber
            utmCode = source.utmCode
            quadrant = source.quadrant
            surveyDate = source.surveyDate
            latitude = source.latitude
            longitude = source.longitude
            startedAtMillis = source.startedAtMillis
            endedAtMillis = source.endedAtMillis
            playbackDurationSeconds = source.playbackDurationSeconds
            outcome = source.outcome
            temperatureC = source.temperatureC
            precipitation = source.precipitation
            cloudCover = source.cloudCover
            wind = source.wind
            windBeaufort = source.windBeaufort
            windSpeedMs = source.windSpeedMs
            moonPhase = source.moonPhase
            notes = source.notes
            createdAtMillis = source.createdAtMillis
        }

    fun formatLocalDateNumber(date: LocalDate): Triple<Int, Int, Int> =
        Triple(date.year, date.month.number, date.day)
}
