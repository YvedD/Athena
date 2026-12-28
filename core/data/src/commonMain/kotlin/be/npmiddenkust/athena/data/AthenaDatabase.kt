package be.npmiddenkust.athena.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [
        SurveyRoundEntity::class,
        SurveyStationEntity::class,
        FieldSurveyVisitEntity::class,
        StationVisitEntity::class,
        ObservationEntity::class,
        SimultaneousLinkEntity::class,
        CoordinatorSubmissionEntity::class,
        CoordinatorObservationEntity::class,
        CoordinatorStationVisitEntity::class,
        CoordinatorSimultaneousLinkEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@ConstructedBy(AthenaDatabaseConstructor::class)
abstract class AthenaDatabase : RoomDatabase() {
    abstract fun surveyDao(): SurveyDao
    abstract fun coordinatorDao(): CoordinatorDao
}

// Room KSP generates the `actual` implementations per platform target.
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object AthenaDatabaseConstructor : RoomDatabaseConstructor<AthenaDatabase> {
    override fun initialize(): AthenaDatabase
}
