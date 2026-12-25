package be.npmiddenkust.athena.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldSurveyRoundPolicyTest {
    @Test
    fun sameUtmDateReusesItsRound() {
        val rounds = mapOf("2027-03-01" to 1)

        assertEquals(1, FieldSurveyRoundPolicy.roundForDate(rounds, "2027-03-01"))
    }

    @Test
    fun newDateUsesNextRoundAndOtherUtmStartsIndependently() {
        val firstUtmRounds = mapOf("2027-03-01" to 1)
        val secondUtmRounds = emptyMap<String, Int>()

        assertEquals(2, FieldSurveyRoundPolicy.roundForDate(firstUtmRounds, "2027-04-01"))
        assertEquals(1, FieldSurveyRoundPolicy.roundForDate(secondUtmRounds, "2027-04-01"))
    }

    @Test
    fun doesNotAssignMoreThanThreeDatesToAnUtm() {
        val rounds = mapOf(
            "2027-03-01" to 1,
            "2027-04-01" to 2,
            "2027-05-01" to 3
        )

        assertNull(FieldSurveyRoundPolicy.roundForDate(rounds, "2027-06-01"))
    }
}
