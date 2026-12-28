package be.npmiddenkust.athena.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    private val migration3To4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN stationUtmCode TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN triggerPhase TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN responseLatencySeconds INTEGER NOT NULL DEFAULT -1"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN behaviorType TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN individualCount INTEGER NOT NULL DEFAULT 1"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN simultaneousGroupId TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN windBeaufort INTEGER NOT NULL DEFAULT -1"
            )
            db.execSQL(
                "ALTER TABLE observations ADD COLUMN windSpeedMs REAL NOT NULL DEFAULT -1.0"
            )
            db.execSQL(
                """
                UPDATE observations
                SET stationUtmCode = (
                    SELECT utmCode FROM field_survey_visits
                    WHERE field_survey_visits.id = observations.visitId
                )
                WHERE stationUtmCode = ''
                  AND visitId IS NOT NULL
                  AND EXISTS (
                      SELECT 1 FROM field_survey_visits
                      WHERE field_survey_visits.id = observations.visitId
                        AND utmCode != ''
                  )
                """.trimIndent()
            )
            db.execSQL(
                "UPDATE observations SET stationUtmCode = utmCode WHERE stationUtmCode = ''"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_observations_stationUtmCode ON observations(stationUtmCode)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_observations_stationUtmCode_observedAtMillis ON observations(stationUtmCode, observedAtMillis)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS station_visits (
                    id TEXT NOT NULL,
                    visitId TEXT NOT NULL,
                    surveyYear INTEGER NOT NULL,
                    roundNumber INTEGER NOT NULL,
                    utmCode TEXT NOT NULL,
                    quadrant TEXT NOT NULL,
                    surveyDate TEXT NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    endedAtMillis INTEGER NOT NULL,
                    playbackDurationSeconds INTEGER NOT NULL,
                    outcome TEXT NOT NULL,
                    temperatureC TEXT NOT NULL,
                    precipitation TEXT NOT NULL,
                    cloudCover TEXT NOT NULL,
                    wind TEXT NOT NULL,
                    windBeaufort INTEGER NOT NULL,
                    windSpeedMs REAL NOT NULL,
                    moonPhase TEXT NOT NULL,
                    notes TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(visitId) REFERENCES field_survey_visits(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_station_visits_visitId ON station_visits(visitId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_station_visits_surveyYear_utmCode_quadrant ON station_visits(surveyYear, utmCode, quadrant)"
            )
        }
    }

    private val migration4To5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS simultaneous_links (
                    id TEXT NOT NULL,
                    simultaneousGroupId TEXT NOT NULL,
                    visitId TEXT,
                    fromObservationId TEXT NOT NULL,
                    toObservationId TEXT NOT NULL,
                    fromLatitude REAL NOT NULL,
                    fromLongitude REAL NOT NULL,
                    toLatitude REAL NOT NULL,
                    toLongitude REAL NOT NULL,
                    distanceMeters REAL NOT NULL,
                    linkStyle TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(fromObservationId) REFERENCES observations(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(toObservationId) REFERENCES observations(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_simultaneous_links_simultaneousGroupId " +
                    "ON simultaneous_links(simultaneousGroupId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_simultaneous_links_fromObservationId " +
                    "ON simultaneous_links(fromObservationId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_simultaneous_links_toObservationId " +
                    "ON simultaneous_links(toObservationId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_simultaneous_links_visitId " +
                    "ON simultaneous_links(visitId)"
            )
        }
    }

    private val migration5To6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS coordinator_submissions (
                    observerKey TEXT NOT NULL,
                    dataSetId TEXT NOT NULL,
                    observerName TEXT NOT NULL,
                    observerEmail TEXT NOT NULL,
                    observerPhone TEXT NOT NULL,
                    municipality TEXT NOT NULL,
                    exportScope TEXT NOT NULL,
                    exportedAtMillis INTEGER NOT NULL,
                    importedAtMillis INTEGER NOT NULL,
                    sourceFileName TEXT NOT NULL,
                    assignedUtmBlocksJson TEXT NOT NULL,
                    countedUtmBlocksJson TEXT NOT NULL,
                    observationCount INTEGER NOT NULL,
                    nullVisitCount INTEGER NOT NULL,
                    PRIMARY KEY(observerKey)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS coordinator_observations (
                    id TEXT NOT NULL,
                    observerKey TEXT NOT NULL,
                    originalObservationId TEXT NOT NULL,
                    observerName TEXT NOT NULL,
                    surveyYear INTEGER NOT NULL,
                    surveyDate TEXT NOT NULL,
                    roundNumber INTEGER NOT NULL,
                    observationCode TEXT NOT NULL,
                    observationTime TEXT NOT NULL,
                    observedAtMillis INTEGER NOT NULL,
                    species TEXT NOT NULL,
                    individualCount INTEGER NOT NULL,
                    behaviorType TEXT NOT NULL,
                    observationType TEXT NOT NULL,
                    simultaneous INTEGER NOT NULL,
                    simultaneousGroupId TEXT NOT NULL,
                    triggerPhase TEXT NOT NULL,
                    responseLatencySeconds INTEGER NOT NULL,
                    hasCoordinates INTEGER NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    hasObserverCoordinates INTEGER NOT NULL,
                    observerLatitude REAL NOT NULL,
                    observerLongitude REAL NOT NULL,
                    utmCode TEXT NOT NULL,
                    utmQuadrant TEXT NOT NULL,
                    stationUtmCode TEXT NOT NULL,
                    headingDegrees REAL NOT NULL,
                    distanceMeters REAL NOT NULL,
                    hasDistance INTEGER NOT NULL,
                    directionAndDistance TEXT NOT NULL,
                    temperatureC TEXT NOT NULL,
                    precipitation TEXT NOT NULL,
                    cloudCover TEXT NOT NULL,
                    wind TEXT NOT NULL,
                    windBeaufort INTEGER NOT NULL,
                    windSpeedMs REAL NOT NULL,
                    moonPhase TEXT NOT NULL,
                    notes TEXT NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(observerKey) REFERENCES coordinator_submissions(observerKey) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_observations_observerKey " +
                    "ON coordinator_observations(observerKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_observations_stationUtmCode " +
                    "ON coordinator_observations(stationUtmCode)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_observations_surveyYear " +
                    "ON coordinator_observations(surveyYear)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS coordinator_station_visits (
                    id TEXT NOT NULL,
                    observerKey TEXT NOT NULL,
                    originalVisitId TEXT NOT NULL,
                    observerName TEXT NOT NULL,
                    surveyYear INTEGER NOT NULL,
                    roundNumber INTEGER NOT NULL,
                    utmCode TEXT NOT NULL,
                    quadrant TEXT NOT NULL,
                    surveyDate TEXT NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    endedAtMillis INTEGER NOT NULL,
                    playbackDurationSeconds INTEGER NOT NULL,
                    outcome TEXT NOT NULL,
                    temperatureC TEXT NOT NULL,
                    precipitation TEXT NOT NULL,
                    cloudCover TEXT NOT NULL,
                    wind TEXT NOT NULL,
                    windBeaufort INTEGER NOT NULL,
                    windSpeedMs REAL NOT NULL,
                    moonPhase TEXT NOT NULL,
                    notes TEXT NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(observerKey) REFERENCES coordinator_submissions(observerKey) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_station_visits_observerKey " +
                    "ON coordinator_station_visits(observerKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_station_visits_utmCode " +
                    "ON coordinator_station_visits(utmCode)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_station_visits_surveyYear " +
                    "ON coordinator_station_visits(surveyYear)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS coordinator_simultaneous_links (
                    id TEXT NOT NULL,
                    observerKey TEXT NOT NULL,
                    originalLinkId TEXT NOT NULL,
                    simultaneousGroupId TEXT NOT NULL,
                    fromObservationId TEXT NOT NULL,
                    toObservationId TEXT NOT NULL,
                    fromLatitude REAL NOT NULL,
                    fromLongitude REAL NOT NULL,
                    toLatitude REAL NOT NULL,
                    toLongitude REAL NOT NULL,
                    distanceMeters REAL NOT NULL,
                    linkStyle TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(observerKey) REFERENCES coordinator_submissions(observerKey) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_simultaneous_links_observerKey " +
                    "ON coordinator_simultaneous_links(observerKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_coordinator_simultaneous_links_simultaneousGroupId " +
                    "ON coordinator_simultaneous_links(simultaneousGroupId)"
            )
        }
    }

    private val migration6To7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Teldatum per UTM-hok is niet langer uniek: rondes worden expliciet per waarneming gekozen.
            db.execSQL(
                "DROP INDEX IF EXISTS index_field_survey_visits_surveyYear_utmCode_surveyDate"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_field_survey_visits_surveyYear_utmCode_surveyDate " +
                    "ON field_survey_visits(surveyYear, utmCode, surveyDate)"
            )

            // Maak station_visits.visitId nullable zodat een lopend protocol-standplaatsbezoek
            // nog geen automatisch gekozen ronde of veldbezoek hoeft te hebben.
            db.execSQL(
                """
                CREATE TABLE station_visits_new (
                    id TEXT NOT NULL,
                    visitId TEXT,
                    surveyYear INTEGER NOT NULL,
                    roundNumber INTEGER NOT NULL,
                    utmCode TEXT NOT NULL,
                    quadrant TEXT NOT NULL,
                    surveyDate TEXT NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    endedAtMillis INTEGER NOT NULL,
                    playbackDurationSeconds INTEGER NOT NULL,
                    outcome TEXT NOT NULL,
                    temperatureC TEXT NOT NULL,
                    precipitation TEXT NOT NULL,
                    cloudCover TEXT NOT NULL,
                    wind TEXT NOT NULL,
                    windBeaufort INTEGER NOT NULL,
                    windSpeedMs REAL NOT NULL,
                    moonPhase TEXT NOT NULL,
                    notes TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(visitId) REFERENCES field_survey_visits(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO station_visits_new (
                    id, visitId, surveyYear, roundNumber, utmCode, quadrant, surveyDate,
                    latitude, longitude, startedAtMillis, endedAtMillis, playbackDurationSeconds,
                    outcome, temperatureC, precipitation, cloudCover, wind, windBeaufort,
                    windSpeedMs, moonPhase, notes, createdAtMillis
                )
                SELECT
                    id,
                    CASE WHEN visitId = '' THEN NULL ELSE visitId END,
                    surveyYear, roundNumber, utmCode, quadrant, surveyDate,
                    latitude, longitude, startedAtMillis, endedAtMillis, playbackDurationSeconds,
                    outcome, temperatureC, precipitation, cloudCover, wind, windBeaufort,
                    windSpeedMs, moonPhase, notes, createdAtMillis
                FROM station_visits
                """.trimIndent()
            )
            db.execSQL("DROP TABLE station_visits")
            db.execSQL("ALTER TABLE station_visits_new RENAME TO station_visits")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_station_visits_visitId ON station_visits(visitId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_station_visits_surveyYear_utmCode_quadrant " +
                    "ON station_visits(surveyYear, utmCode, quadrant)"
            )
        }
    }

    fun database(context: Context): AthenaDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AthenaDatabase::class.java,
                "athena-surveys.db"
            ).addMigrations(
                migration1To2,
                migration2To3,
                migration3To4,
                migration4To5,
                migration5To6,
                migration6To7
            )
                .build().also { instance = it }
        }

    suspend fun <T> withDb(context: Context, block: (AthenaDatabase) -> T): T =
        withContext(Dispatchers.IO) {
            check(!isClosing) { "Database is shutting down" }
            block(database(context))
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

    fun ensureOpen() {
        synchronized(this) {
            if (closing && ioExecutor.isTerminated) {
                ioExecutor = Executors.newSingleThreadExecutor()
                instance = null
                closing = false
            }
        }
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
