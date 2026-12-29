package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Pure KMP CSV-exporter voor zowel eigen waarnemingen als de geconsolideerde
 * coördinatordataset. Behoudt exact de bestaande kolomvolgorde, UTF-8 BOM, `;`-scheiding
 * en CRLF-regeleindes.
 */
@OptIn(ExperimentalTime::class)
object CsvSurveyExporter {
    private const val UTF8_BOM = "\uFEFF"
    private const val CSV_DELIMITER = ';'
    private const val CSV_CRLF = "\r\n"

    val CSV_HEADERS: List<String> = listOf(
        "record_type",
        "nachtdatum",
        "tijdstip",
        "ronde",
        "utm_hok",
        "kwadrant",
        "standplaats_lat",
        "standplaats_lon",
        "waarneming_code",
        "soort",
        "aantal",
        "roeptype",
        "reactiefase",
        "latentie_sec",
        "simultaan",
        "simultaan_groep",
        "richting_graden",
        "afstand_m",
        "uil_lat",
        "uil_lon",
        "temperatuur_c",
        "neerslag",
        "bewolking",
        "wind",
        "wind_beaufort",
        "maan",
        "opmerkingen"
    )

    val COORDINATOR_CSV_HEADERS: List<String> = listOf("waarnemer_naam") + CSV_HEADERS

    private data class CsvSortableRow(
        val nightDate: String,
        val time: String,
        val recordTypeOrder: Int,
        val columns: List<String>
    )

    fun buildCsv(
        data: SurveyExportSourceData,
        nullVisits: List<StationVisitEntity>
    ): String {
        val rows = ArrayList<CsvSortableRow>(data.observations.size + nullVisits.size)

        data.observations.forEach { obs ->
            val nightDate = resolveObservationNightDate(obs, data.fieldVisitsById, data.roundsById)
            val time = obs.observationTime.ifBlank {
                formatTime(obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis)
            }
            val fieldVisit = obs.visitId?.let(data.fieldVisitsById::get)
            val stationLat = when {
                obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                    formatCoord(obs.observerLatitude)
                fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                    formatCoord(fieldVisit.stationLatitude)
                else -> ""
            }
            val stationLon = when {
                obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude) ->
                    formatCoord(obs.observerLongitude)
                fieldVisit != null && isValidNonZeroCoord(fieldVisit.stationLatitude, fieldVisit.stationLongitude) ->
                    formatCoord(fieldVisit.stationLongitude)
                else -> ""
            }
            val hasHeading = hasMeaningfulHeading(obs)
            val validTarget = obs.hasCoordinates && isValidCoord(obs.latitude, obs.longitude)

            rows.add(
                CsvSortableRow(
                    nightDate = nightDate,
                    time = time,
                    recordTypeOrder = 0,
                    columns = listOf(
                        StationVisitEntity.OUTCOME_OBSERVATION,
                        nightDate,
                        time,
                        obs.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        obs.stationUtmCode.ifBlank { obs.utmCode },
                        obs.utmQuadrant,
                        stationLat,
                        stationLon,
                        obs.observationCode,
                        obs.species,
                        obs.individualCount.coerceAtLeast(1).toString(),
                        obs.behaviorType.ifBlank { obs.observationType },
                        obs.triggerPhase,
                        if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else "",
                        if (obs.simultaneous) "true" else "false",
                        obs.simultaneousGroupId,
                        if (hasHeading) formatDecimal(obs.headingDegrees) else "",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) formatDecimal(obs.distanceMeters) else "",
                        if (validTarget) formatCoord(obs.latitude) else "",
                        if (validTarget) formatCoord(obs.longitude) else "",
                        obs.temperatureC,
                        obs.precipitation,
                        obs.cloudCover,
                        obs.wind,
                        if (obs.windBeaufort >= 0) obs.windBeaufort.toString() else "",
                        obs.moonPhase,
                        obs.notes
                    )
                )
            )
        }

        nullVisits.forEach { visit ->
            val refMillis = visit.startedAtMillis.takeIf { it > 0 } ?: visit.createdAtMillis
            val nightDate = visit.surveyDate.ifBlank {
                if (refMillis > 0) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val time = formatTime(refMillis)
            val validCoords = isValidNonZeroCoord(visit.latitude, visit.longitude)

            rows.add(
                CsvSortableRow(
                    nightDate = nightDate,
                    time = time,
                    recordTypeOrder = 1,
                    columns = listOf(
                        visit.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE },
                        nightDate,
                        time,
                        visit.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        visit.utmCode,
                        visit.quadrant,
                        if (validCoords) formatCoord(visit.latitude) else "",
                        if (validCoords) formatCoord(visit.longitude) else "",
                        "",
                        "",
                        "0",
                        "",
                        "",
                        "",
                        "false",
                        "",
                        "",
                        "",
                        "",
                        "",
                        visit.temperatureC,
                        visit.precipitation,
                        visit.cloudCover,
                        visit.wind,
                        if (visit.windBeaufort >= 0) visit.windBeaufort.toString() else "",
                        visit.moonPhase,
                        visit.notes
                    )
                )
            )
        }

        rows.sortWith(
            compareBy<CsvSortableRow>({ it.nightDate }, { it.time }, { it.recordTypeOrder })
        )

        return buildString {
            append(UTF8_BOM)
            appendCsvRow(CSV_HEADERS)
            rows.forEach { row ->
                appendCsvRow(row.columns)
            }
        }
    }

    fun buildCoordinatorCsv(
        data: CoordinatorExportSourceData,
        nullVisits: List<UnifiedStationVisitRecord>
    ): String {
        val rows = ArrayList<CsvSortableRow>(data.observations.size + nullVisits.size)

        data.observations.forEach { obs ->
            val validStation = obs.hasObserverCoordinates && isValidCoord(obs.observerLatitude, obs.observerLongitude)
            val validTarget = obs.hasCoordinates && isValidCoord(obs.latitude, obs.longitude)
            rows.add(
                CsvSortableRow(
                    nightDate = obs.nightDate,
                    time = obs.time,
                    recordTypeOrder = 0,
                    columns = listOf(
                        obs.observerName,
                        StationVisitEntity.OUTCOME_OBSERVATION,
                        obs.nightDate,
                        obs.time,
                        obs.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        obs.stationUtmCode.ifBlank { obs.utmCode },
                        obs.utmQuadrant,
                        if (validStation) formatCoord(obs.observerLatitude) else "",
                        if (validStation) formatCoord(obs.observerLongitude) else "",
                        obs.observationCode,
                        obs.species,
                        obs.individualCount.coerceAtLeast(1).toString(),
                        obs.behaviorType.ifBlank { obs.observationType },
                        obs.triggerPhase,
                        if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else "",
                        if (obs.simultaneous) "true" else "false",
                        obs.simultaneousGroupId,
                        if (obs.hasHeading) formatDecimal(obs.headingDegrees) else "",
                        if (obs.hasDistance && obs.distanceMeters.isFinite()) formatDecimal(obs.distanceMeters) else "",
                        if (validTarget) formatCoord(obs.latitude) else "",
                        if (validTarget) formatCoord(obs.longitude) else "",
                        obs.temperatureC,
                        obs.precipitation,
                        obs.cloudCover,
                        obs.wind,
                        if (obs.windBeaufort >= 0) obs.windBeaufort.toString() else "",
                        obs.moonPhase,
                        obs.notes
                    )
                )
            )
        }

        nullVisits.forEach { visit ->
            val validCoords = isValidNonZeroCoord(visit.latitude, visit.longitude)
            rows.add(
                CsvSortableRow(
                    nightDate = visit.nightDate,
                    time = visit.time,
                    recordTypeOrder = 1,
                    columns = listOf(
                        visit.observerName,
                        visit.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE },
                        visit.nightDate,
                        visit.time,
                        visit.roundNumber.takeIf { it > 0 }?.toString().orEmpty(),
                        visit.utmCode,
                        visit.quadrant,
                        if (validCoords) formatCoord(visit.latitude) else "",
                        if (validCoords) formatCoord(visit.longitude) else "",
                        "",
                        "",
                        "0",
                        "",
                        "",
                        "",
                        "false",
                        "",
                        "",
                        "",
                        "",
                        "",
                        visit.temperatureC,
                        visit.precipitation,
                        visit.cloudCover,
                        visit.wind,
                        if (visit.windBeaufort >= 0) visit.windBeaufort.toString() else "",
                        visit.moonPhase,
                        visit.notes
                    )
                )
            )
        }

        rows.sortWith(
            compareBy<CsvSortableRow>(
                { it.nightDate },
                { it.time },
                { it.columns.firstOrNull().orEmpty() },
                { it.recordTypeOrder }
            )
        )

        return buildString {
            append(UTF8_BOM)
            appendCsvRow(COORDINATOR_CSV_HEADERS)
            rows.forEach { row ->
                appendCsvRow(row.columns)
            }
        }
    }

    internal fun resolveObservationNightDate(
        obs: ObservationEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
        roundsById: Map<String, SurveyRoundEntity>
    ): String {
        obs.visitId?.let { fieldVisitsById[it]?.surveyDate }
            ?.takeIf(String::isNotBlank)
            ?.let { return it }
        val refMillis = obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis
        if (refMillis > 0) {
            return SurveyNightClock.surveyNightDate(refMillis)
        }
        return roundsById[obs.roundId]?.surveyDate.orEmpty()
    }

    internal fun hasMeaningfulHeading(obs: ObservationEntity): Boolean =
        obs.headingDegrees.isFinite() &&
            (obs.hasDistance || obs.headingDegrees != 0.0 || obs.directionAndDistance.isNotBlank())

    internal fun formatTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        val dt = Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
    }

    internal fun isValidCoord(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lat in -90.0..90.0 && lon.isFinite() && lon in -180.0..180.0

    internal fun isValidNonZeroCoord(lat: Double, lon: Double): Boolean =
        isValidCoord(lat, lon) && (lat != 0.0 || lon != 0.0)

    private fun formatCoord(value: Double): String = formatFixed(value, 6)

    private fun formatDecimal(value: Double): String = formatFixed(value, 1)

    private fun formatFixed(value: Double, decimals: Int): String {
        if (!value.isFinite()) return ""
        var factor = 1L
        repeat(decimals) { factor *= 10L }
        val scaled = (value * factor).roundToLong()
        val negative = scaled < 0L
        val absScaled = abs(scaled)
        val whole = absScaled / factor
        val frac = (absScaled % factor).toString().padStart(decimals, '0')
        return if (negative) "-$whole.$frac" else "$whole.$frac"
    }

    private fun StringBuilder.appendCsvRow(columns: List<String>) {
        columns.forEachIndexed { index, value ->
            if (index > 0) append(CSV_DELIMITER)
            append(escapeCsv(value))
        }
        append(CSV_CRLF)
    }

    private fun escapeCsv(raw: String): String {
        val needsQuoting = raw.any {
            it == CSV_DELIMITER || it == '"' || it == '\n' || it == '\r'
        }
        if (!needsQuoting) return raw
        return buildString(raw.length + 2) {
            append('"')
            raw.forEach { ch ->
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }
}
