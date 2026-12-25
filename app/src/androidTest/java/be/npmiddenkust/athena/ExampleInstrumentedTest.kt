package be.npmiddenkust.athena

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.room.Room
import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SurveyRoundEntity

import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.*
import java.util.UUID

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("be.npmiddenkust.athena", appContext.packageName)
    }

    @Test
    fun updatingRoundPreservesItsObservations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AthenaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.surveyDao()
            val round = SurveyRoundEntity().apply {
                id = UUID.randomUUID().toString()
                surveyYear = 2027
                roundNumber = 1
            }
            dao.saveRound(round)
            dao.insertObservation(ObservationEntity().apply {
                id = UUID.randomUUID().toString()
                roundId = round.id
                roundNumber = round.roundNumber
            })

            round.observerName = "Gewijzigde waarnemer"
            assertEquals(1, dao.updateRound(round))
            assertEquals(1, dao.countObservationsForRound(round.id))
        } finally {
            database.close()
        }
    }
}