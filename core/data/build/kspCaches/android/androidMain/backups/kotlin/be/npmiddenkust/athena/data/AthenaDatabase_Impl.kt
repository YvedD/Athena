package be.npmiddenkust.athena.`data`

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegate
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.room.util.TableInfo
import androidx.room.util.TableInfo.Companion.read
import androidx.room.util.dropFtsSyncTriggers
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import javax.`annotation`.processing.Generated
import kotlin.Lazy
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.MutableList
import kotlin.collections.MutableMap
import kotlin.collections.MutableSet
import kotlin.collections.Set
import kotlin.collections.mutableListOf
import kotlin.collections.mutableMapOf
import kotlin.collections.mutableSetOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class AthenaDatabase_Impl : AthenaDatabase() {
  private val _surveyDao: Lazy<SurveyDao> = lazy {
    SurveyDao_Impl(this)
  }

  private val _coordinatorDao: Lazy<CoordinatorDao> = lazy {
    CoordinatorDao_Impl(this)
  }

  protected override fun createOpenDelegate(): RoomOpenDelegate {
    val _openDelegate: RoomOpenDelegate = object : RoomOpenDelegate(8, "7fd2cbe8c91b07d27fe010078ea04f26", "392a32e624ccc380da5dda056652a9bf") {
      public override fun createAllTables(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `survey_rounds` (`id` TEXT NOT NULL, `surveyYear` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `observerName` TEXT NOT NULL, `organization` TEXT NOT NULL, `streetAddress` TEXT NOT NULL, `postalCode` TEXT NOT NULL DEFAULT '', `municipality` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `coObservers` TEXT NOT NULL, `surveyDate` TEXT NOT NULL, `mapSheetNumber` TEXT NOT NULL, `areaMunicipality` TEXT NOT NULL, `temperatureC` TEXT NOT NULL, `precipitation` TEXT NOT NULL, `cloudCover` TEXT NOT NULL, `moonPhase` TEXT NOT NULL, `wind` TEXT NOT NULL, `stationsJson` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_survey_rounds_surveyYear_roundNumber` ON `survey_rounds` (`surveyYear`, `roundNumber`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `survey_stations` (`id` TEXT NOT NULL, `roundId` TEXT NOT NULL, `sequenceNumber` INTEGER NOT NULL, `stationCode` TEXT NOT NULL, `cassetteStartTime` TEXT NOT NULL, `observationNumber1` TEXT NOT NULL, `callFrom1` TEXT NOT NULL, `observationNumber2` TEXT NOT NULL, `callFrom2` TEXT NOT NULL, `observationNumber3` TEXT NOT NULL, `callFrom3` TEXT NOT NULL, `hasCoordinates` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `utmCode` TEXT NOT NULL, `utmQuadrant` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`roundId`) REFERENCES `survey_rounds`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_stations_roundId` ON `survey_stations` (`roundId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_stations_roundId_stationCode` ON `survey_stations` (`roundId`, `stationCode`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `field_survey_visits` (`id` TEXT NOT NULL, `surveyYear` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `utmCode` TEXT NOT NULL, `surveyDate` TEXT NOT NULL, `stationLatitude` REAL NOT NULL, `stationLongitude` REAL NOT NULL, `startedAtMillis` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_field_survey_visits_surveyYear_utmCode_surveyDate` ON `field_survey_visits` (`surveyYear`, `utmCode`, `surveyDate`)")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_field_survey_visits_surveyYear_utmCode_roundNumber` ON `field_survey_visits` (`surveyYear`, `utmCode`, `roundNumber`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `station_visits` (`id` TEXT NOT NULL, `visitId` TEXT, `surveyYear` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `utmCode` TEXT NOT NULL, `quadrant` TEXT NOT NULL, `surveyDate` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `startedAtMillis` INTEGER NOT NULL, `endedAtMillis` INTEGER NOT NULL, `playbackDurationSeconds` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `temperatureC` TEXT NOT NULL, `precipitation` TEXT NOT NULL, `cloudCover` TEXT NOT NULL, `wind` TEXT NOT NULL, `windBeaufort` INTEGER NOT NULL, `windSpeedMs` REAL NOT NULL, `moonPhase` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`visitId`) REFERENCES `field_survey_visits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_station_visits_visitId` ON `station_visits` (`visitId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_station_visits_surveyYear_utmCode_quadrant` ON `station_visits` (`surveyYear`, `utmCode`, `quadrant`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `planned_stations` (`id` TEXT NOT NULL, `utmCode` TEXT NOT NULL, `quadrant` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `mgrs` TEXT NOT NULL, `source` TEXT NOT NULL, `gpsAccuracyMeters` REAL NOT NULL, `displacementFromGpsMeters` REAL NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_planned_stations_utmCode_quadrant` ON `planned_stations` (`utmCode`, `quadrant`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `observations` (`id` TEXT NOT NULL, `roundId` TEXT NOT NULL, `visitId` TEXT, `roundNumber` INTEGER NOT NULL, `observationCode` TEXT NOT NULL, `observationTime` TEXT NOT NULL, `observationType` TEXT NOT NULL, `simultaneous` INTEGER NOT NULL, `directionAndDistance` TEXT NOT NULL, `hasDistance` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, `headingDegrees` REAL NOT NULL, `notes` TEXT NOT NULL, `species` TEXT NOT NULL, `stationCode` TEXT NOT NULL, `hasCoordinates` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `hasObserverCoordinates` INTEGER NOT NULL, `observerLatitude` REAL NOT NULL, `observerLongitude` REAL NOT NULL, `utmCode` TEXT NOT NULL, `utmQuadrant` TEXT NOT NULL, `mgrs` TEXT NOT NULL, `utmEasting` REAL NOT NULL, `utmNorthing` REAL NOT NULL, `coordinateSource` TEXT NOT NULL, `temperatureC` TEXT NOT NULL, `precipitation` TEXT NOT NULL, `cloudCover` TEXT NOT NULL, `moonPhase` TEXT NOT NULL, `wind` TEXT NOT NULL, `observedAtMillis` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `stationUtmCode` TEXT NOT NULL DEFAULT '', `triggerPhase` TEXT NOT NULL DEFAULT '', `responseLatencySeconds` INTEGER NOT NULL DEFAULT -1, `behaviorType` TEXT NOT NULL DEFAULT '', `individualCount` INTEGER NOT NULL DEFAULT 1, `simultaneousGroupId` TEXT NOT NULL DEFAULT '', `windBeaufort` INTEGER NOT NULL DEFAULT -1, `windSpeedMs` REAL NOT NULL DEFAULT -1.0, PRIMARY KEY(`id`), FOREIGN KEY(`roundId`) REFERENCES `survey_rounds`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`visitId`) REFERENCES `field_survey_visits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_observations_roundId` ON `observations` (`roundId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_observations_createdAtMillis` ON `observations` (`createdAtMillis`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_observations_visitId` ON `observations` (`visitId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_observations_stationUtmCode` ON `observations` (`stationUtmCode`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_observations_stationUtmCode_observedAtMillis` ON `observations` (`stationUtmCode`, `observedAtMillis`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `simultaneous_links` (`id` TEXT NOT NULL, `simultaneousGroupId` TEXT NOT NULL, `visitId` TEXT, `fromObservationId` TEXT NOT NULL, `toObservationId` TEXT NOT NULL, `fromLatitude` REAL NOT NULL, `fromLongitude` REAL NOT NULL, `toLatitude` REAL NOT NULL, `toLongitude` REAL NOT NULL, `distanceMeters` REAL NOT NULL, `linkStyle` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`fromObservationId`) REFERENCES `observations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`toObservationId`) REFERENCES `observations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_simultaneous_links_simultaneousGroupId` ON `simultaneous_links` (`simultaneousGroupId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_simultaneous_links_fromObservationId` ON `simultaneous_links` (`fromObservationId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_simultaneous_links_toObservationId` ON `simultaneous_links` (`toObservationId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_simultaneous_links_visitId` ON `simultaneous_links` (`visitId`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `coordinator_submissions` (`observerKey` TEXT NOT NULL, `dataSetId` TEXT NOT NULL, `observerName` TEXT NOT NULL, `observerEmail` TEXT NOT NULL, `observerPhone` TEXT NOT NULL, `municipality` TEXT NOT NULL, `exportScope` TEXT NOT NULL, `exportedAtMillis` INTEGER NOT NULL, `importedAtMillis` INTEGER NOT NULL, `sourceFileName` TEXT NOT NULL, `assignedUtmBlocksJson` TEXT NOT NULL, `countedUtmBlocksJson` TEXT NOT NULL, `observationCount` INTEGER NOT NULL, `nullVisitCount` INTEGER NOT NULL, PRIMARY KEY(`observerKey`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `coordinator_observations` (`id` TEXT NOT NULL, `observerKey` TEXT NOT NULL, `originalObservationId` TEXT NOT NULL, `observerName` TEXT NOT NULL, `surveyYear` INTEGER NOT NULL, `surveyDate` TEXT NOT NULL, `roundNumber` INTEGER NOT NULL, `observationCode` TEXT NOT NULL, `observationTime` TEXT NOT NULL, `observedAtMillis` INTEGER NOT NULL, `species` TEXT NOT NULL, `individualCount` INTEGER NOT NULL, `behaviorType` TEXT NOT NULL, `observationType` TEXT NOT NULL, `simultaneous` INTEGER NOT NULL, `simultaneousGroupId` TEXT NOT NULL, `triggerPhase` TEXT NOT NULL, `responseLatencySeconds` INTEGER NOT NULL, `hasCoordinates` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `hasObserverCoordinates` INTEGER NOT NULL, `observerLatitude` REAL NOT NULL, `observerLongitude` REAL NOT NULL, `utmCode` TEXT NOT NULL, `utmQuadrant` TEXT NOT NULL, `stationUtmCode` TEXT NOT NULL, `headingDegrees` REAL NOT NULL, `distanceMeters` REAL NOT NULL, `hasDistance` INTEGER NOT NULL, `directionAndDistance` TEXT NOT NULL, `temperatureC` TEXT NOT NULL, `precipitation` TEXT NOT NULL, `cloudCover` TEXT NOT NULL, `wind` TEXT NOT NULL, `windBeaufort` INTEGER NOT NULL, `windSpeedMs` REAL NOT NULL, `moonPhase` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observerKey`) REFERENCES `coordinator_submissions`(`observerKey`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_observations_observerKey` ON `coordinator_observations` (`observerKey`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_observations_stationUtmCode` ON `coordinator_observations` (`stationUtmCode`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_observations_surveyYear` ON `coordinator_observations` (`surveyYear`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `coordinator_station_visits` (`id` TEXT NOT NULL, `observerKey` TEXT NOT NULL, `originalVisitId` TEXT NOT NULL, `observerName` TEXT NOT NULL, `surveyYear` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `utmCode` TEXT NOT NULL, `quadrant` TEXT NOT NULL, `surveyDate` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `startedAtMillis` INTEGER NOT NULL, `endedAtMillis` INTEGER NOT NULL, `playbackDurationSeconds` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `temperatureC` TEXT NOT NULL, `precipitation` TEXT NOT NULL, `cloudCover` TEXT NOT NULL, `wind` TEXT NOT NULL, `windBeaufort` INTEGER NOT NULL, `windSpeedMs` REAL NOT NULL, `moonPhase` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observerKey`) REFERENCES `coordinator_submissions`(`observerKey`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_station_visits_observerKey` ON `coordinator_station_visits` (`observerKey`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_station_visits_utmCode` ON `coordinator_station_visits` (`utmCode`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_station_visits_surveyYear` ON `coordinator_station_visits` (`surveyYear`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `coordinator_simultaneous_links` (`id` TEXT NOT NULL, `observerKey` TEXT NOT NULL, `originalLinkId` TEXT NOT NULL, `simultaneousGroupId` TEXT NOT NULL, `fromObservationId` TEXT NOT NULL, `toObservationId` TEXT NOT NULL, `fromLatitude` REAL NOT NULL, `fromLongitude` REAL NOT NULL, `toLatitude` REAL NOT NULL, `toLongitude` REAL NOT NULL, `distanceMeters` REAL NOT NULL, `linkStyle` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observerKey`) REFERENCES `coordinator_submissions`(`observerKey`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_simultaneous_links_observerKey` ON `coordinator_simultaneous_links` (`observerKey`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_coordinator_simultaneous_links_simultaneousGroupId` ON `coordinator_simultaneous_links` (`simultaneousGroupId`)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '7fd2cbe8c91b07d27fe010078ea04f26')")
      }

      public override fun dropAllTables(connection: SQLiteConnection) {
        connection.execSQL("DROP TABLE IF EXISTS `survey_rounds`")
        connection.execSQL("DROP TABLE IF EXISTS `survey_stations`")
        connection.execSQL("DROP TABLE IF EXISTS `field_survey_visits`")
        connection.execSQL("DROP TABLE IF EXISTS `station_visits`")
        connection.execSQL("DROP TABLE IF EXISTS `planned_stations`")
        connection.execSQL("DROP TABLE IF EXISTS `observations`")
        connection.execSQL("DROP TABLE IF EXISTS `simultaneous_links`")
        connection.execSQL("DROP TABLE IF EXISTS `coordinator_submissions`")
        connection.execSQL("DROP TABLE IF EXISTS `coordinator_observations`")
        connection.execSQL("DROP TABLE IF EXISTS `coordinator_station_visits`")
        connection.execSQL("DROP TABLE IF EXISTS `coordinator_simultaneous_links`")
      }

      public override fun onCreate(connection: SQLiteConnection) {
      }

      public override fun onOpen(connection: SQLiteConnection) {
        connection.execSQL("PRAGMA foreign_keys = ON")
        internalInitInvalidationTracker(connection)
      }

      public override fun onPreMigrate(connection: SQLiteConnection) {
        dropFtsSyncTriggers(connection)
      }

      public override fun onPostMigrate(connection: SQLiteConnection) {
      }

      public override fun onValidateSchema(connection: SQLiteConnection): RoomOpenDelegate.ValidationResult {
        val _columnsSurveyRounds: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsSurveyRounds.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("surveyYear", TableInfo.Column("surveyYear", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("observerName", TableInfo.Column("observerName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("organization", TableInfo.Column("organization", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("streetAddress", TableInfo.Column("streetAddress", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("postalCode", TableInfo.Column("postalCode", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("municipality", TableInfo.Column("municipality", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("phone", TableInfo.Column("phone", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("email", TableInfo.Column("email", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("coObservers", TableInfo.Column("coObservers", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("surveyDate", TableInfo.Column("surveyDate", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("mapSheetNumber", TableInfo.Column("mapSheetNumber", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("areaMunicipality", TableInfo.Column("areaMunicipality", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("temperatureC", TableInfo.Column("temperatureC", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("precipitation", TableInfo.Column("precipitation", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("cloudCover", TableInfo.Column("cloudCover", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("moonPhase", TableInfo.Column("moonPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("wind", TableInfo.Column("wind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("stationsJson", TableInfo.Column("stationsJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyRounds.put("updatedAtMillis", TableInfo.Column("updatedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysSurveyRounds: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesSurveyRounds: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesSurveyRounds.add(TableInfo.Index("index_survey_rounds_surveyYear_roundNumber", true, listOf("surveyYear", "roundNumber"), listOf("ASC", "ASC")))
        val _infoSurveyRounds: TableInfo = TableInfo("survey_rounds", _columnsSurveyRounds, _foreignKeysSurveyRounds, _indicesSurveyRounds)
        val _existingSurveyRounds: TableInfo = read(connection, "survey_rounds")
        if (!_infoSurveyRounds.equals(_existingSurveyRounds)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |survey_rounds(be.npmiddenkust.athena.data.SurveyRoundEntity).
              | Expected:
              |""".trimMargin() + _infoSurveyRounds + """
              |
              | Found:
              |""".trimMargin() + _existingSurveyRounds)
        }
        val _columnsSurveyStations: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsSurveyStations.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("roundId", TableInfo.Column("roundId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("sequenceNumber", TableInfo.Column("sequenceNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("stationCode", TableInfo.Column("stationCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("cassetteStartTime", TableInfo.Column("cassetteStartTime", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("observationNumber1", TableInfo.Column("observationNumber1", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("callFrom1", TableInfo.Column("callFrom1", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("observationNumber2", TableInfo.Column("observationNumber2", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("callFrom2", TableInfo.Column("callFrom2", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("observationNumber3", TableInfo.Column("observationNumber3", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("callFrom3", TableInfo.Column("callFrom3", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("hasCoordinates", TableInfo.Column("hasCoordinates", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("utmQuadrant", TableInfo.Column("utmQuadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSurveyStations.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysSurveyStations: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysSurveyStations.add(TableInfo.ForeignKey("survey_rounds", "CASCADE", "NO ACTION", listOf("roundId"), listOf("id")))
        val _indicesSurveyStations: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesSurveyStations.add(TableInfo.Index("index_survey_stations_roundId", false, listOf("roundId"), listOf("ASC")))
        _indicesSurveyStations.add(TableInfo.Index("index_survey_stations_roundId_stationCode", false, listOf("roundId", "stationCode"), listOf("ASC", "ASC")))
        val _infoSurveyStations: TableInfo = TableInfo("survey_stations", _columnsSurveyStations, _foreignKeysSurveyStations, _indicesSurveyStations)
        val _existingSurveyStations: TableInfo = read(connection, "survey_stations")
        if (!_infoSurveyStations.equals(_existingSurveyStations)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |survey_stations(be.npmiddenkust.athena.data.SurveyStationEntity).
              | Expected:
              |""".trimMargin() + _infoSurveyStations + """
              |
              | Found:
              |""".trimMargin() + _existingSurveyStations)
        }
        val _columnsFieldSurveyVisits: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsFieldSurveyVisits.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("surveyYear", TableInfo.Column("surveyYear", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("surveyDate", TableInfo.Column("surveyDate", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("stationLatitude", TableInfo.Column("stationLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("stationLongitude", TableInfo.Column("stationLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("startedAtMillis", TableInfo.Column("startedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFieldSurveyVisits.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysFieldSurveyVisits: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesFieldSurveyVisits: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesFieldSurveyVisits.add(TableInfo.Index("index_field_survey_visits_surveyYear_utmCode_surveyDate", false, listOf("surveyYear", "utmCode", "surveyDate"), listOf("ASC", "ASC", "ASC")))
        _indicesFieldSurveyVisits.add(TableInfo.Index("index_field_survey_visits_surveyYear_utmCode_roundNumber", true, listOf("surveyYear", "utmCode", "roundNumber"), listOf("ASC", "ASC", "ASC")))
        val _infoFieldSurveyVisits: TableInfo = TableInfo("field_survey_visits", _columnsFieldSurveyVisits, _foreignKeysFieldSurveyVisits, _indicesFieldSurveyVisits)
        val _existingFieldSurveyVisits: TableInfo = read(connection, "field_survey_visits")
        if (!_infoFieldSurveyVisits.equals(_existingFieldSurveyVisits)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |field_survey_visits(be.npmiddenkust.athena.data.FieldSurveyVisitEntity).
              | Expected:
              |""".trimMargin() + _infoFieldSurveyVisits + """
              |
              | Found:
              |""".trimMargin() + _existingFieldSurveyVisits)
        }
        val _columnsStationVisits: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsStationVisits.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("visitId", TableInfo.Column("visitId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("surveyYear", TableInfo.Column("surveyYear", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("quadrant", TableInfo.Column("quadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("surveyDate", TableInfo.Column("surveyDate", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("startedAtMillis", TableInfo.Column("startedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("endedAtMillis", TableInfo.Column("endedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("playbackDurationSeconds", TableInfo.Column("playbackDurationSeconds", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("outcome", TableInfo.Column("outcome", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("temperatureC", TableInfo.Column("temperatureC", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("precipitation", TableInfo.Column("precipitation", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("cloudCover", TableInfo.Column("cloudCover", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("wind", TableInfo.Column("wind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("windBeaufort", TableInfo.Column("windBeaufort", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("windSpeedMs", TableInfo.Column("windSpeedMs", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("moonPhase", TableInfo.Column("moonPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("notes", TableInfo.Column("notes", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsStationVisits.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysStationVisits: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysStationVisits.add(TableInfo.ForeignKey("field_survey_visits", "CASCADE", "NO ACTION", listOf("visitId"), listOf("id")))
        val _indicesStationVisits: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesStationVisits.add(TableInfo.Index("index_station_visits_visitId", false, listOf("visitId"), listOf("ASC")))
        _indicesStationVisits.add(TableInfo.Index("index_station_visits_surveyYear_utmCode_quadrant", false, listOf("surveyYear", "utmCode", "quadrant"), listOf("ASC", "ASC", "ASC")))
        val _infoStationVisits: TableInfo = TableInfo("station_visits", _columnsStationVisits, _foreignKeysStationVisits, _indicesStationVisits)
        val _existingStationVisits: TableInfo = read(connection, "station_visits")
        if (!_infoStationVisits.equals(_existingStationVisits)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |station_visits(be.npmiddenkust.athena.data.StationVisitEntity).
              | Expected:
              |""".trimMargin() + _infoStationVisits + """
              |
              | Found:
              |""".trimMargin() + _existingStationVisits)
        }
        val _columnsPlannedStations: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsPlannedStations.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("quadrant", TableInfo.Column("quadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("mgrs", TableInfo.Column("mgrs", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("source", TableInfo.Column("source", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("gpsAccuracyMeters", TableInfo.Column("gpsAccuracyMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("displacementFromGpsMeters", TableInfo.Column("displacementFromGpsMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPlannedStations.put("updatedAtMillis", TableInfo.Column("updatedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysPlannedStations: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesPlannedStations: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesPlannedStations.add(TableInfo.Index("index_planned_stations_utmCode_quadrant", true, listOf("utmCode", "quadrant"), listOf("ASC", "ASC")))
        val _infoPlannedStations: TableInfo = TableInfo("planned_stations", _columnsPlannedStations, _foreignKeysPlannedStations, _indicesPlannedStations)
        val _existingPlannedStations: TableInfo = read(connection, "planned_stations")
        if (!_infoPlannedStations.equals(_existingPlannedStations)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |planned_stations(be.npmiddenkust.athena.data.PlannedStationEntity).
              | Expected:
              |""".trimMargin() + _infoPlannedStations + """
              |
              | Found:
              |""".trimMargin() + _existingPlannedStations)
        }
        val _columnsObservations: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsObservations.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("roundId", TableInfo.Column("roundId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("visitId", TableInfo.Column("visitId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observationCode", TableInfo.Column("observationCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observationTime", TableInfo.Column("observationTime", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observationType", TableInfo.Column("observationType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("simultaneous", TableInfo.Column("simultaneous", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("directionAndDistance", TableInfo.Column("directionAndDistance", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("hasDistance", TableInfo.Column("hasDistance", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("distanceMeters", TableInfo.Column("distanceMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("headingDegrees", TableInfo.Column("headingDegrees", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("notes", TableInfo.Column("notes", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("species", TableInfo.Column("species", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("stationCode", TableInfo.Column("stationCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("hasCoordinates", TableInfo.Column("hasCoordinates", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("hasObserverCoordinates", TableInfo.Column("hasObserverCoordinates", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observerLatitude", TableInfo.Column("observerLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observerLongitude", TableInfo.Column("observerLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("utmQuadrant", TableInfo.Column("utmQuadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("mgrs", TableInfo.Column("mgrs", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("utmEasting", TableInfo.Column("utmEasting", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("utmNorthing", TableInfo.Column("utmNorthing", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("coordinateSource", TableInfo.Column("coordinateSource", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("temperatureC", TableInfo.Column("temperatureC", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("precipitation", TableInfo.Column("precipitation", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("cloudCover", TableInfo.Column("cloudCover", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("moonPhase", TableInfo.Column("moonPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("wind", TableInfo.Column("wind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("observedAtMillis", TableInfo.Column("observedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("stationUtmCode", TableInfo.Column("stationUtmCode", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("triggerPhase", TableInfo.Column("triggerPhase", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("responseLatencySeconds", TableInfo.Column("responseLatencySeconds", "INTEGER", true, 0, "-1", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("behaviorType", TableInfo.Column("behaviorType", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("individualCount", TableInfo.Column("individualCount", "INTEGER", true, 0, "1", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("simultaneousGroupId", TableInfo.Column("simultaneousGroupId", "TEXT", true, 0, "''", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("windBeaufort", TableInfo.Column("windBeaufort", "INTEGER", true, 0, "-1", TableInfo.CREATED_FROM_ENTITY))
        _columnsObservations.put("windSpeedMs", TableInfo.Column("windSpeedMs", "REAL", true, 0, "-1.0", TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysObservations: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysObservations.add(TableInfo.ForeignKey("survey_rounds", "CASCADE", "NO ACTION", listOf("roundId"), listOf("id")))
        _foreignKeysObservations.add(TableInfo.ForeignKey("field_survey_visits", "CASCADE", "NO ACTION", listOf("visitId"), listOf("id")))
        val _indicesObservations: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesObservations.add(TableInfo.Index("index_observations_roundId", false, listOf("roundId"), listOf("ASC")))
        _indicesObservations.add(TableInfo.Index("index_observations_createdAtMillis", false, listOf("createdAtMillis"), listOf("ASC")))
        _indicesObservations.add(TableInfo.Index("index_observations_visitId", false, listOf("visitId"), listOf("ASC")))
        _indicesObservations.add(TableInfo.Index("index_observations_stationUtmCode", false, listOf("stationUtmCode"), listOf("ASC")))
        _indicesObservations.add(TableInfo.Index("index_observations_stationUtmCode_observedAtMillis", false, listOf("stationUtmCode", "observedAtMillis"), listOf("ASC", "ASC")))
        val _infoObservations: TableInfo = TableInfo("observations", _columnsObservations, _foreignKeysObservations, _indicesObservations)
        val _existingObservations: TableInfo = read(connection, "observations")
        if (!_infoObservations.equals(_existingObservations)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |observations(be.npmiddenkust.athena.data.ObservationEntity).
              | Expected:
              |""".trimMargin() + _infoObservations + """
              |
              | Found:
              |""".trimMargin() + _existingObservations)
        }
        val _columnsSimultaneousLinks: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsSimultaneousLinks.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("simultaneousGroupId", TableInfo.Column("simultaneousGroupId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("visitId", TableInfo.Column("visitId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("fromObservationId", TableInfo.Column("fromObservationId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("toObservationId", TableInfo.Column("toObservationId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("fromLatitude", TableInfo.Column("fromLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("fromLongitude", TableInfo.Column("fromLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("toLatitude", TableInfo.Column("toLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("toLongitude", TableInfo.Column("toLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("distanceMeters", TableInfo.Column("distanceMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("linkStyle", TableInfo.Column("linkStyle", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsSimultaneousLinks.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysSimultaneousLinks: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysSimultaneousLinks.add(TableInfo.ForeignKey("observations", "CASCADE", "NO ACTION", listOf("fromObservationId"), listOf("id")))
        _foreignKeysSimultaneousLinks.add(TableInfo.ForeignKey("observations", "CASCADE", "NO ACTION", listOf("toObservationId"), listOf("id")))
        val _indicesSimultaneousLinks: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesSimultaneousLinks.add(TableInfo.Index("index_simultaneous_links_simultaneousGroupId", false, listOf("simultaneousGroupId"), listOf("ASC")))
        _indicesSimultaneousLinks.add(TableInfo.Index("index_simultaneous_links_fromObservationId", false, listOf("fromObservationId"), listOf("ASC")))
        _indicesSimultaneousLinks.add(TableInfo.Index("index_simultaneous_links_toObservationId", false, listOf("toObservationId"), listOf("ASC")))
        _indicesSimultaneousLinks.add(TableInfo.Index("index_simultaneous_links_visitId", false, listOf("visitId"), listOf("ASC")))
        val _infoSimultaneousLinks: TableInfo = TableInfo("simultaneous_links", _columnsSimultaneousLinks, _foreignKeysSimultaneousLinks, _indicesSimultaneousLinks)
        val _existingSimultaneousLinks: TableInfo = read(connection, "simultaneous_links")
        if (!_infoSimultaneousLinks.equals(_existingSimultaneousLinks)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |simultaneous_links(be.npmiddenkust.athena.data.SimultaneousLinkEntity).
              | Expected:
              |""".trimMargin() + _infoSimultaneousLinks + """
              |
              | Found:
              |""".trimMargin() + _existingSimultaneousLinks)
        }
        val _columnsCoordinatorSubmissions: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsCoordinatorSubmissions.put("observerKey", TableInfo.Column("observerKey", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("dataSetId", TableInfo.Column("dataSetId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("observerName", TableInfo.Column("observerName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("observerEmail", TableInfo.Column("observerEmail", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("observerPhone", TableInfo.Column("observerPhone", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("municipality", TableInfo.Column("municipality", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("exportScope", TableInfo.Column("exportScope", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("exportedAtMillis", TableInfo.Column("exportedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("importedAtMillis", TableInfo.Column("importedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("sourceFileName", TableInfo.Column("sourceFileName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("assignedUtmBlocksJson", TableInfo.Column("assignedUtmBlocksJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("countedUtmBlocksJson", TableInfo.Column("countedUtmBlocksJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("observationCount", TableInfo.Column("observationCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSubmissions.put("nullVisitCount", TableInfo.Column("nullVisitCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysCoordinatorSubmissions: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesCoordinatorSubmissions: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoCoordinatorSubmissions: TableInfo = TableInfo("coordinator_submissions", _columnsCoordinatorSubmissions, _foreignKeysCoordinatorSubmissions, _indicesCoordinatorSubmissions)
        val _existingCoordinatorSubmissions: TableInfo = read(connection, "coordinator_submissions")
        if (!_infoCoordinatorSubmissions.equals(_existingCoordinatorSubmissions)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |coordinator_submissions(be.npmiddenkust.athena.data.CoordinatorSubmissionEntity).
              | Expected:
              |""".trimMargin() + _infoCoordinatorSubmissions + """
              |
              | Found:
              |""".trimMargin() + _existingCoordinatorSubmissions)
        }
        val _columnsCoordinatorObservations: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsCoordinatorObservations.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observerKey", TableInfo.Column("observerKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("originalObservationId", TableInfo.Column("originalObservationId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observerName", TableInfo.Column("observerName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("surveyYear", TableInfo.Column("surveyYear", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("surveyDate", TableInfo.Column("surveyDate", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observationCode", TableInfo.Column("observationCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observationTime", TableInfo.Column("observationTime", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observedAtMillis", TableInfo.Column("observedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("species", TableInfo.Column("species", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("individualCount", TableInfo.Column("individualCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("behaviorType", TableInfo.Column("behaviorType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observationType", TableInfo.Column("observationType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("simultaneous", TableInfo.Column("simultaneous", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("simultaneousGroupId", TableInfo.Column("simultaneousGroupId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("triggerPhase", TableInfo.Column("triggerPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("responseLatencySeconds", TableInfo.Column("responseLatencySeconds", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("hasCoordinates", TableInfo.Column("hasCoordinates", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("hasObserverCoordinates", TableInfo.Column("hasObserverCoordinates", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observerLatitude", TableInfo.Column("observerLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("observerLongitude", TableInfo.Column("observerLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("utmQuadrant", TableInfo.Column("utmQuadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("stationUtmCode", TableInfo.Column("stationUtmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("headingDegrees", TableInfo.Column("headingDegrees", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("distanceMeters", TableInfo.Column("distanceMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("hasDistance", TableInfo.Column("hasDistance", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("directionAndDistance", TableInfo.Column("directionAndDistance", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("temperatureC", TableInfo.Column("temperatureC", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("precipitation", TableInfo.Column("precipitation", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("cloudCover", TableInfo.Column("cloudCover", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("wind", TableInfo.Column("wind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("windBeaufort", TableInfo.Column("windBeaufort", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("windSpeedMs", TableInfo.Column("windSpeedMs", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("moonPhase", TableInfo.Column("moonPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorObservations.put("notes", TableInfo.Column("notes", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysCoordinatorObservations: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysCoordinatorObservations.add(TableInfo.ForeignKey("coordinator_submissions", "CASCADE", "NO ACTION", listOf("observerKey"), listOf("observerKey")))
        val _indicesCoordinatorObservations: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesCoordinatorObservations.add(TableInfo.Index("index_coordinator_observations_observerKey", false, listOf("observerKey"), listOf("ASC")))
        _indicesCoordinatorObservations.add(TableInfo.Index("index_coordinator_observations_stationUtmCode", false, listOf("stationUtmCode"), listOf("ASC")))
        _indicesCoordinatorObservations.add(TableInfo.Index("index_coordinator_observations_surveyYear", false, listOf("surveyYear"), listOf("ASC")))
        val _infoCoordinatorObservations: TableInfo = TableInfo("coordinator_observations", _columnsCoordinatorObservations, _foreignKeysCoordinatorObservations, _indicesCoordinatorObservations)
        val _existingCoordinatorObservations: TableInfo = read(connection, "coordinator_observations")
        if (!_infoCoordinatorObservations.equals(_existingCoordinatorObservations)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |coordinator_observations(be.npmiddenkust.athena.data.CoordinatorObservationEntity).
              | Expected:
              |""".trimMargin() + _infoCoordinatorObservations + """
              |
              | Found:
              |""".trimMargin() + _existingCoordinatorObservations)
        }
        val _columnsCoordinatorStationVisits: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsCoordinatorStationVisits.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("observerKey", TableInfo.Column("observerKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("originalVisitId", TableInfo.Column("originalVisitId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("observerName", TableInfo.Column("observerName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("surveyYear", TableInfo.Column("surveyYear", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("roundNumber", TableInfo.Column("roundNumber", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("utmCode", TableInfo.Column("utmCode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("quadrant", TableInfo.Column("quadrant", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("surveyDate", TableInfo.Column("surveyDate", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("latitude", TableInfo.Column("latitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("longitude", TableInfo.Column("longitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("startedAtMillis", TableInfo.Column("startedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("endedAtMillis", TableInfo.Column("endedAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("playbackDurationSeconds", TableInfo.Column("playbackDurationSeconds", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("outcome", TableInfo.Column("outcome", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("temperatureC", TableInfo.Column("temperatureC", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("precipitation", TableInfo.Column("precipitation", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("cloudCover", TableInfo.Column("cloudCover", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("wind", TableInfo.Column("wind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("windBeaufort", TableInfo.Column("windBeaufort", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("windSpeedMs", TableInfo.Column("windSpeedMs", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("moonPhase", TableInfo.Column("moonPhase", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorStationVisits.put("notes", TableInfo.Column("notes", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysCoordinatorStationVisits: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysCoordinatorStationVisits.add(TableInfo.ForeignKey("coordinator_submissions", "CASCADE", "NO ACTION", listOf("observerKey"), listOf("observerKey")))
        val _indicesCoordinatorStationVisits: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesCoordinatorStationVisits.add(TableInfo.Index("index_coordinator_station_visits_observerKey", false, listOf("observerKey"), listOf("ASC")))
        _indicesCoordinatorStationVisits.add(TableInfo.Index("index_coordinator_station_visits_utmCode", false, listOf("utmCode"), listOf("ASC")))
        _indicesCoordinatorStationVisits.add(TableInfo.Index("index_coordinator_station_visits_surveyYear", false, listOf("surveyYear"), listOf("ASC")))
        val _infoCoordinatorStationVisits: TableInfo = TableInfo("coordinator_station_visits", _columnsCoordinatorStationVisits, _foreignKeysCoordinatorStationVisits, _indicesCoordinatorStationVisits)
        val _existingCoordinatorStationVisits: TableInfo = read(connection, "coordinator_station_visits")
        if (!_infoCoordinatorStationVisits.equals(_existingCoordinatorStationVisits)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |coordinator_station_visits(be.npmiddenkust.athena.data.CoordinatorStationVisitEntity).
              | Expected:
              |""".trimMargin() + _infoCoordinatorStationVisits + """
              |
              | Found:
              |""".trimMargin() + _existingCoordinatorStationVisits)
        }
        val _columnsCoordinatorSimultaneousLinks: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsCoordinatorSimultaneousLinks.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("observerKey", TableInfo.Column("observerKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("originalLinkId", TableInfo.Column("originalLinkId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("simultaneousGroupId", TableInfo.Column("simultaneousGroupId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("fromObservationId", TableInfo.Column("fromObservationId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("toObservationId", TableInfo.Column("toObservationId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("fromLatitude", TableInfo.Column("fromLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("fromLongitude", TableInfo.Column("fromLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("toLatitude", TableInfo.Column("toLatitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("toLongitude", TableInfo.Column("toLongitude", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("distanceMeters", TableInfo.Column("distanceMeters", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("linkStyle", TableInfo.Column("linkStyle", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoordinatorSimultaneousLinks.put("createdAtMillis", TableInfo.Column("createdAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysCoordinatorSimultaneousLinks: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        _foreignKeysCoordinatorSimultaneousLinks.add(TableInfo.ForeignKey("coordinator_submissions", "CASCADE", "NO ACTION", listOf("observerKey"), listOf("observerKey")))
        val _indicesCoordinatorSimultaneousLinks: MutableSet<TableInfo.Index> = mutableSetOf()
        _indicesCoordinatorSimultaneousLinks.add(TableInfo.Index("index_coordinator_simultaneous_links_observerKey", false, listOf("observerKey"), listOf("ASC")))
        _indicesCoordinatorSimultaneousLinks.add(TableInfo.Index("index_coordinator_simultaneous_links_simultaneousGroupId", false, listOf("simultaneousGroupId"), listOf("ASC")))
        val _infoCoordinatorSimultaneousLinks: TableInfo = TableInfo("coordinator_simultaneous_links", _columnsCoordinatorSimultaneousLinks, _foreignKeysCoordinatorSimultaneousLinks, _indicesCoordinatorSimultaneousLinks)
        val _existingCoordinatorSimultaneousLinks: TableInfo = read(connection, "coordinator_simultaneous_links")
        if (!_infoCoordinatorSimultaneousLinks.equals(_existingCoordinatorSimultaneousLinks)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |coordinator_simultaneous_links(be.npmiddenkust.athena.data.CoordinatorSimultaneousLinkEntity).
              | Expected:
              |""".trimMargin() + _infoCoordinatorSimultaneousLinks + """
              |
              | Found:
              |""".trimMargin() + _existingCoordinatorSimultaneousLinks)
        }
        return RoomOpenDelegate.ValidationResult(true, null)
      }
    }
    return _openDelegate
  }

  protected override fun createInvalidationTracker(): InvalidationTracker {
    val _shadowTablesMap: MutableMap<String, String> = mutableMapOf()
    val _viewTables: MutableMap<String, Set<String>> = mutableMapOf()
    return InvalidationTracker(this, _shadowTablesMap, _viewTables, "survey_rounds", "survey_stations", "field_survey_visits", "station_visits", "planned_stations", "observations", "simultaneous_links", "coordinator_submissions", "coordinator_observations", "coordinator_station_visits", "coordinator_simultaneous_links")
  }

  public override fun clearAllTables() {
    super.performClear(true, "survey_rounds", "survey_stations", "field_survey_visits", "station_visits", "planned_stations", "observations", "simultaneous_links", "coordinator_submissions", "coordinator_observations", "coordinator_station_visits", "coordinator_simultaneous_links")
  }

  protected override fun getRequiredTypeConverterClasses(): Map<KClass<*>, List<KClass<*>>> {
    val _typeConvertersMap: MutableMap<KClass<*>, List<KClass<*>>> = mutableMapOf()
    _typeConvertersMap.put(SurveyDao::class, SurveyDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(CoordinatorDao::class, CoordinatorDao_Impl.getRequiredConverters())
    return _typeConvertersMap
  }

  public override fun getRequiredAutoMigrationSpecClasses(): Set<KClass<out AutoMigrationSpec>> {
    val _autoMigrationSpecsSet: MutableSet<KClass<out AutoMigrationSpec>> = mutableSetOf()
    return _autoMigrationSpecsSet
  }

  public override fun createAutoMigrations(autoMigrationSpecs: Map<KClass<out AutoMigrationSpec>, AutoMigrationSpec>): List<Migration> {
    val _autoMigrations: MutableList<Migration> = mutableListOf()
    return _autoMigrations
  }

  public override fun surveyDao(): SurveyDao = _surveyDao.value

  public override fun coordinatorDao(): CoordinatorDao = _coordinatorDao.value
}
