package be.npmiddenkust.athena.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

@Database(
    entities = [
        SurveyRoundEntity::class,
        SurveyStationEntity::class,
        FieldSurveyVisitEntity::class,
        StationVisitEntity::class,
        PlannedStationEntity::class,
        ObservationEntity::class,
        SimultaneousLinkEntity::class,
        CoordinatorSubmissionEntity::class,
        CoordinatorObservationEntity::class,
        CoordinatorStationVisitEntity::class,
        CoordinatorSimultaneousLinkEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
@ConstructedBy(AthenaDatabaseConstructor::class)
abstract class AthenaDatabase : RoomDatabase() {
    abstract fun surveyDao(): SurveyDao
    abstract fun coordinatorDao(): CoordinatorDao
}

/**
 * Leegt alle tabellen in een enkele schrijftransactie (KMP-compatibel met BundledSQLiteDriver).
 */
suspend fun AthenaDatabase.clearAllAthenaTables() {
    useWriterConnection { transactor ->
        transactor.immediateTransaction {
            surveyDao().deleteAllSimultaneousLinks()
            surveyDao().deleteAllObservations()
            surveyDao().deleteAllStationVisits()
            surveyDao().deleteAllPlannedStations()
            surveyDao().deleteAllSurveyStations()
            surveyDao().deleteAllFieldSurveyVisits()
            surveyDao().deleteAllSurveyRounds()
            coordinatorDao().deleteAllSimultaneousLinks()
            coordinatorDao().deleteAllObservations()
            coordinatorDao().deleteAllStationVisits()
            coordinatorDao().deleteAllSubmissions()
        }
    }
}

// Room KSP generates the `actual` implementations per platform target.
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object AthenaDatabaseConstructor : RoomDatabaseConstructor<AthenaDatabase> {
    override fun initialize(): AthenaDatabase
}
