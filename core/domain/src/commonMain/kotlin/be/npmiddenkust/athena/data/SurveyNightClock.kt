package be.npmiddenkust.athena.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Ornithologische nachtklok voor steenuilinventarisaties (Verwaerde et al., 1999).
 * Tijdstippen vóór 12:00 lokale tijd behoren tot de inventarisatienacht van de voorgaande kalenderdag,
 * zodat een telnacht die over middernacht loopt één en dezelfde teldatum behoudt (o.a. voor simultane
 * koppelingen en rapportage). De telronde (Ronde 1, 2 of 3) wordt altijd expliciet door de gebruiker gekozen.
 */
@OptIn(ExperimentalTime::class)
object SurveyNightClock {
    private val NIGHT_BOUNDARY = LocalTime(hour = 12, minute = 0, second = 0)

    fun surveyNightLocalDate(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): LocalDate {
        val localDateTime = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
        val date = localDateTime.date
        return if (localDateTime.hour < 12) date.minus(1, DateTimeUnit.DAY) else date
    }

    fun surveyNightDate(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): String = surveyNightLocalDate(epochMillis, timeZone).toString()

    fun surveyNightYear(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): Int = surveyNightLocalDate(epochMillis, timeZone).year

    /**
     * Geeft het halfopen tijdvenster [startMillis, endMillis) terug voor een inventarisatienacht:
     * van `surveyDate 12:00` lokale tijd tot `surveyDate+1 12:00` lokale tijd.
     * Veilig bij zomertijdovergang (CET <-> CEST).
     */
    fun nightWindowMillis(
        surveyDate: String,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): Pair<Long, Long> {
        val date = try {
            LocalDate.parse(surveyDate)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("Ongeldige teldatum: $surveyDate", error)
        }
        val startMillis = LocalDateTime(date, NIGHT_BOUNDARY).toInstant(timeZone).toEpochMilliseconds()
        val endMillis = LocalDateTime(date.plus(1, DateTimeUnit.DAY), NIGHT_BOUNDARY)
            .toInstant(timeZone)
            .toEpochMilliseconds()
        return startMillis to endMillis
    }
}
