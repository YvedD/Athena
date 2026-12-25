package be.npmiddenkust.athena.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

internal object SurveyDatabaseProvider {
    @Volatile
    private var ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var instance: AthenaDatabase? = null
    private var closing = false
    val isClosing: Boolean
        get() = synchronized(this) { closing }

    private val migration1To2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE survey_rounds ADD COLUMN postalCode TEXT NOT NULL DEFAULT ''"
            )
        }
    }

    private val migration2To3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS field_survey_visits (
                    id TEXT NOT NULL,
                    surveyYear INTEGER NOT NULL,
                    roundNumber INTEGER NOT NULL,
                    utmCode TEXT NOT NULL,
                    surveyDate TEXT NOT NULL,
                    stationLatitude REAL NOT NULL,
                    stationLongitude REAL NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_field_survey_visits_surveyYear_utmCode_surveyDate " +
                    "ON field_survey_visits(surveyYear, utmCode, surveyDate)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_field_survey_visits_surveyYear_utmCode_roundNumber " +
                    "ON field_survey_visits(surveyYear, utmCode, roundNumber)"
            )
            db.execSQL(
                """
                CREATE TABLE observations_new (
                    id TEXT NOT NULL,
                    roundId TEXT NOT NULL,
                    visitId TEXT,
                    roundNumber INTEGER NOT NULL,
                    observationCode TEXT NOT NULL,
                    observationTime TEXT NOT NULL,
                    observationType TEXT NOT NULL,
                    simultaneous INTEGER NOT NULL,
                    directionAndDistance TEXT NOT NULL,
                    hasDistance INTEGER NOT NULL,
                    distanceMeters REAL NOT NULL,
                    headingDegrees REAL NOT NULL,
                    notes TEXT NOT NULL,
                    species TEXT NOT NULL,
                    stationCode TEXT NOT NULL,
                    hasCoordinates INTEGER NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    hasObserverCoordinates INTEGER NOT NULL,
                    observerLatitude REAL NOT NULL,
                    observerLongitude REAL NOT NULL,
                    utmCode TEXT NOT NULL,
                    utmQuadrant TEXT NOT NULL,
                    mgrs TEXT NOT NULL,
                    utmEasting REAL NOT NULL,
                    utmNorthing REAL NOT NULL,
                    coordinateSource TEXT NOT NULL,
                    temperatureC TEXT NOT NULL,
                    precipitation TEXT NOT NULL,
                    cloudCover TEXT NOT NULL,
                    moonPhase TEXT NOT NULL,
                    wind TEXT NOT NULL,
                    observedAtMillis INTEGER NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(roundId) REFERENCES survey_rounds(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(visitId) REFERENCES field_survey_visits(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO observations_new (
                    id, roundId, roundNumber, observationCode, observationTime, observationType,
                    simultaneous, directionAndDistance, hasDistance, distanceMeters, headingDegrees,
                    notes, species, stationCode, hasCoordinates, latitude, longitude,
                    hasObserverCoordinates, observerLatitude, observerLongitude, utmCode,
                    utmQuadrant, mgrs, utmEasting, utmNorthing, coordinateSource,
                    temperatureC, precipitation, cloudCover, moonPhase, wind,
                    observedAtMillis, createdAtMillis, visitId
                )
                SELECT
                    id, roundId, roundNumber, observationCode, observationTime, observationType,
                    simultaneous, directionAndDistance, hasDistance, distanceMeters, headingDegrees,
                    notes, species, stationCode, hasCoordinates, latitude, longitude,
                    hasObserverCoordinates, observerLatitude, observerLongitude, utmCode,
                    utmQuadrant, mgrs, utmEasting, utmNorthing, coordinateSource,
                    '', '', '', '', '', observedAtMillis, createdAtMillis, NULL
                FROM observations
                """.trimIndent()
            )
            db.execSQL("DROP TABLE observations")
            db.execSQL("ALTER TABLE observations_new RENAME TO observations")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_roundId ON observations(roundId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_createdAtMillis ON observations(createdAtMillis)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_visitId ON observations(visitId)")
        }
    }

    fun database(context: Context): AthenaDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AthenaDatabase::class.java,
                "athena-surveys.db"
            ).addMigrations(migration1To2, migration2To3)
                .build().also { instance = it }
        }

    fun executeIo(task: () -> Unit) {
        synchronized(this) {
            check(!closing) { "Database is shutting down" }
            ioExecutor.execute(task)
        }
    }

    fun flushAndClose() {
        val executor: ExecutorService
        val closeTask: Future<*>
        synchronized(this) {
            check(!closing) { "Database shutdown is already in progress" }
            closing = true
            executor = ioExecutor
            closeTask = executor.submit {
                val database = instance
                try {
                    database?.close()
                } finally {
                    instance = null
                }
            }
            executor.shutdown()
        }

        var failure: Throwable? = null
        try {
            closeTask.get()
        } catch (error: Exception) {
            failure = error.cause ?: error
        }
        executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
        failure?.let { throw IllegalStateException("Room kon niet veilig worden gesloten", it) }
    }

    fun resumeAfterFailedClose() {
        synchronized(this) {
            if (closing) {
                if (ioExecutor.isShutdown) ioExecutor = Executors.newSingleThreadExecutor()
                instance = null
                closing = false
            }
        }
    }

    fun onMain(block: () -> Unit) {
        mainHandler.post(block)
    }
}
