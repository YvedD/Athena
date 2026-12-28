package be.npmiddenkust.athena.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Ornithologische nachtklok voor steenuilinventarisaties (Verwaerde et al., 1999).
 * Tijdstippen vóór 12:00 lokale tijd behoren tot de inventarisatienacht van de voorgaande kalenderdag,
 * zodat een telnacht die over middernacht loopt één en dezelfde teldatum behoudt (o.a. voor simultane
 * koppelingen en rapportage). De telronde (Ronde 1, 2 of 3) wordt altijd expliciet door de gebruiker gekozen.
 */
internal object SurveyNightClock {
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val NIGHT_BOUNDARY: LocalTime = LocalTime.NOON

    fun surveyNightLocalDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        val localDateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
        val date = localDateTime.toLocalDate()
        return if (localDateTime.hour < 12) date.minusDays(1) else date
    }

    fun surveyNightDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = surveyNightLocalDate(epochMillis, zoneId).format(DATE_FORMAT)

    fun surveyNightYear(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int = surveyNightLocalDate(epochMillis, zoneId).year

    /**
     * Geeft het halfopen tijdvenster [startMillis, endMillis) terug voor een inventarisatienacht:
     * van `surveyDate 12:00` lokale tijd tot `surveyDate+1 12:00` lokale tijd.
     * Veilig bij zomertijdovergang (CET <-> CEST).
     */
    fun nightWindowMillis(
        surveyDate: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val date = try {
            LocalDate.parse(surveyDate, DATE_FORMAT)
        } catch (error: DateTimeParseException) {
            throw IllegalArgumentException("Ongeldige teldatum: $surveyDate", error)
        }
        val startMillis = date.atTime(NIGHT_BOUNDARY).atZone(zoneId).toInstant().toEpochMilli()
        val endMillis = date.plusDays(1).atTime(NIGHT_BOUNDARY).atZone(zoneId).toInstant().toEpochMilli()
        return startMillis to endMillis
    }
}
