package be.npmiddenkust.athena.data

internal object FieldSurveyRoundPolicy {
    fun roundForDate(roundsByDate: Map<String, Int>, surveyDate: String): Int? =
        roundsByDate[surveyDate] ?: (roundsByDate.size + 1).takeIf { it in 1..3 }
}
