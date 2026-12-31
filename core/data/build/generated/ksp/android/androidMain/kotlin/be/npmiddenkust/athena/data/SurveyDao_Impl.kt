package be.npmiddenkust.athena.`data`

import androidx.room.EntityDeleteOrUpdateAdapter
import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.getTotalChangedRows
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import javax.`annotation`.processing.Generated
import kotlin.Boolean
import kotlin.Double
import kotlin.Float
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class SurveyDao_Impl(
  __db: RoomDatabase,
) : SurveyDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfSurveyRoundEntity: EntityInsertAdapter<SurveyRoundEntity>

  private val __insertAdapterOfFieldSurveyVisitEntity: EntityInsertAdapter<FieldSurveyVisitEntity>

  private val __insertAdapterOfSurveyStationEntity: EntityInsertAdapter<SurveyStationEntity>

  private val __insertAdapterOfObservationEntity: EntityInsertAdapter<ObservationEntity>

  private val __insertAdapterOfStationVisitEntity: EntityInsertAdapter<StationVisitEntity>

  private val __insertAdapterOfSimultaneousLinkEntity: EntityInsertAdapter<SimultaneousLinkEntity>

  private val __insertAdapterOfPlannedStationEntity: EntityInsertAdapter<PlannedStationEntity>

  private val __updateAdapterOfSurveyRoundEntity: EntityDeleteOrUpdateAdapter<SurveyRoundEntity>

  private val __updateAdapterOfFieldSurveyVisitEntity:
      EntityDeleteOrUpdateAdapter<FieldSurveyVisitEntity>

  private val __updateAdapterOfObservationEntity: EntityDeleteOrUpdateAdapter<ObservationEntity>

  private val __updateAdapterOfStationVisitEntity: EntityDeleteOrUpdateAdapter<StationVisitEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfSurveyRoundEntity = object : EntityInsertAdapter<SurveyRoundEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `survey_rounds` (`id`,`surveyYear`,`roundNumber`,`observerName`,`organization`,`streetAddress`,`postalCode`,`municipality`,`phone`,`email`,`coObservers`,`surveyDate`,`mapSheetNumber`,`areaMunicipality`,`temperatureC`,`precipitation`,`cloudCover`,`moonPhase`,`wind`,`stationsJson`,`createdAtMillis`,`updatedAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: SurveyRoundEntity) {
        statement.bindText(1, entity.id)
        statement.bindLong(2, entity.surveyYear.toLong())
        statement.bindLong(3, entity.roundNumber.toLong())
        statement.bindText(4, entity.observerName)
        statement.bindText(5, entity.organization)
        statement.bindText(6, entity.streetAddress)
        statement.bindText(7, entity.postalCode)
        statement.bindText(8, entity.municipality)
        statement.bindText(9, entity.phone)
        statement.bindText(10, entity.email)
        statement.bindText(11, entity.coObservers)
        statement.bindText(12, entity.surveyDate)
        statement.bindText(13, entity.mapSheetNumber)
        statement.bindText(14, entity.areaMunicipality)
        statement.bindText(15, entity.temperatureC)
        statement.bindText(16, entity.precipitation)
        statement.bindText(17, entity.cloudCover)
        statement.bindText(18, entity.moonPhase)
        statement.bindText(19, entity.wind)
        statement.bindText(20, entity.stationsJson)
        statement.bindLong(21, entity.createdAtMillis)
        statement.bindLong(22, entity.updatedAtMillis)
      }
    }
    this.__insertAdapterOfFieldSurveyVisitEntity = object : EntityInsertAdapter<FieldSurveyVisitEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `field_survey_visits` (`id`,`surveyYear`,`roundNumber`,`utmCode`,`surveyDate`,`stationLatitude`,`stationLongitude`,`startedAtMillis`,`createdAtMillis`) VALUES (?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: FieldSurveyVisitEntity) {
        statement.bindText(1, entity.id)
        statement.bindLong(2, entity.surveyYear.toLong())
        statement.bindLong(3, entity.roundNumber.toLong())
        statement.bindText(4, entity.utmCode)
        statement.bindText(5, entity.surveyDate)
        statement.bindDouble(6, entity.stationLatitude)
        statement.bindDouble(7, entity.stationLongitude)
        statement.bindLong(8, entity.startedAtMillis)
        statement.bindLong(9, entity.createdAtMillis)
      }
    }
    this.__insertAdapterOfSurveyStationEntity = object : EntityInsertAdapter<SurveyStationEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `survey_stations` (`id`,`roundId`,`sequenceNumber`,`stationCode`,`cassetteStartTime`,`observationNumber1`,`callFrom1`,`observationNumber2`,`callFrom2`,`observationNumber3`,`callFrom3`,`hasCoordinates`,`latitude`,`longitude`,`utmCode`,`utmQuadrant`,`createdAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: SurveyStationEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.roundId)
        statement.bindLong(3, entity.sequenceNumber.toLong())
        statement.bindText(4, entity.stationCode)
        statement.bindText(5, entity.cassetteStartTime)
        statement.bindText(6, entity.observationNumber1)
        statement.bindText(7, entity.callFrom1)
        statement.bindText(8, entity.observationNumber2)
        statement.bindText(9, entity.callFrom2)
        statement.bindText(10, entity.observationNumber3)
        statement.bindText(11, entity.callFrom3)
        val _tmp: Int = if (entity.hasCoordinates) 1 else 0
        statement.bindLong(12, _tmp.toLong())
        statement.bindDouble(13, entity.latitude)
        statement.bindDouble(14, entity.longitude)
        statement.bindText(15, entity.utmCode)
        statement.bindText(16, entity.utmQuadrant)
        statement.bindLong(17, entity.createdAtMillis)
      }
    }
    this.__insertAdapterOfObservationEntity = object : EntityInsertAdapter<ObservationEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `observations` (`id`,`roundId`,`visitId`,`roundNumber`,`observationCode`,`observationTime`,`observationType`,`simultaneous`,`directionAndDistance`,`hasDistance`,`distanceMeters`,`headingDegrees`,`notes`,`species`,`stationCode`,`hasCoordinates`,`latitude`,`longitude`,`hasObserverCoordinates`,`observerLatitude`,`observerLongitude`,`utmCode`,`utmQuadrant`,`mgrs`,`utmEasting`,`utmNorthing`,`coordinateSource`,`temperatureC`,`precipitation`,`cloudCover`,`moonPhase`,`wind`,`observedAtMillis`,`createdAtMillis`,`stationUtmCode`,`triggerPhase`,`responseLatencySeconds`,`behaviorType`,`individualCount`,`simultaneousGroupId`,`windBeaufort`,`windSpeedMs`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: ObservationEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.roundId)
        val _tmpVisitId: String? = entity.visitId
        if (_tmpVisitId == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpVisitId)
        }
        statement.bindLong(4, entity.roundNumber.toLong())
        statement.bindText(5, entity.observationCode)
        statement.bindText(6, entity.observationTime)
        statement.bindText(7, entity.observationType)
        val _tmp: Int = if (entity.simultaneous) 1 else 0
        statement.bindLong(8, _tmp.toLong())
        statement.bindText(9, entity.directionAndDistance)
        val _tmp_1: Int = if (entity.hasDistance) 1 else 0
        statement.bindLong(10, _tmp_1.toLong())
        statement.bindDouble(11, entity.distanceMeters)
        statement.bindDouble(12, entity.headingDegrees)
        statement.bindText(13, entity.notes)
        statement.bindText(14, entity.species)
        statement.bindText(15, entity.stationCode)
        val _tmp_2: Int = if (entity.hasCoordinates) 1 else 0
        statement.bindLong(16, _tmp_2.toLong())
        statement.bindDouble(17, entity.latitude)
        statement.bindDouble(18, entity.longitude)
        val _tmp_3: Int = if (entity.hasObserverCoordinates) 1 else 0
        statement.bindLong(19, _tmp_3.toLong())
        statement.bindDouble(20, entity.observerLatitude)
        statement.bindDouble(21, entity.observerLongitude)
        statement.bindText(22, entity.utmCode)
        statement.bindText(23, entity.utmQuadrant)
        statement.bindText(24, entity.mgrs)
        statement.bindDouble(25, entity.utmEasting)
        statement.bindDouble(26, entity.utmNorthing)
        statement.bindText(27, entity.coordinateSource)
        statement.bindText(28, entity.temperatureC)
        statement.bindText(29, entity.precipitation)
        statement.bindText(30, entity.cloudCover)
        statement.bindText(31, entity.moonPhase)
        statement.bindText(32, entity.wind)
        statement.bindLong(33, entity.observedAtMillis)
        statement.bindLong(34, entity.createdAtMillis)
        statement.bindText(35, entity.stationUtmCode)
        statement.bindText(36, entity.triggerPhase)
        statement.bindLong(37, entity.responseLatencySeconds.toLong())
        statement.bindText(38, entity.behaviorType)
        statement.bindLong(39, entity.individualCount.toLong())
        statement.bindText(40, entity.simultaneousGroupId)
        statement.bindLong(41, entity.windBeaufort.toLong())
        statement.bindDouble(42, entity.windSpeedMs)
      }
    }
    this.__insertAdapterOfStationVisitEntity = object : EntityInsertAdapter<StationVisitEntity>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `station_visits` (`id`,`visitId`,`surveyYear`,`roundNumber`,`utmCode`,`quadrant`,`surveyDate`,`latitude`,`longitude`,`startedAtMillis`,`endedAtMillis`,`playbackDurationSeconds`,`outcome`,`temperatureC`,`precipitation`,`cloudCover`,`wind`,`windBeaufort`,`windSpeedMs`,`moonPhase`,`notes`,`createdAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: StationVisitEntity) {
        statement.bindText(1, entity.id)
        val _tmpVisitId: String? = entity.visitId
        if (_tmpVisitId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpVisitId)
        }
        statement.bindLong(3, entity.surveyYear.toLong())
        statement.bindLong(4, entity.roundNumber.toLong())
        statement.bindText(5, entity.utmCode)
        statement.bindText(6, entity.quadrant)
        statement.bindText(7, entity.surveyDate)
        statement.bindDouble(8, entity.latitude)
        statement.bindDouble(9, entity.longitude)
        statement.bindLong(10, entity.startedAtMillis)
        statement.bindLong(11, entity.endedAtMillis)
        statement.bindLong(12, entity.playbackDurationSeconds.toLong())
        statement.bindText(13, entity.outcome)
        statement.bindText(14, entity.temperatureC)
        statement.bindText(15, entity.precipitation)
        statement.bindText(16, entity.cloudCover)
        statement.bindText(17, entity.wind)
        statement.bindLong(18, entity.windBeaufort.toLong())
        statement.bindDouble(19, entity.windSpeedMs)
        statement.bindText(20, entity.moonPhase)
        statement.bindText(21, entity.notes)
        statement.bindLong(22, entity.createdAtMillis)
      }
    }
    this.__insertAdapterOfSimultaneousLinkEntity = object : EntityInsertAdapter<SimultaneousLinkEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `simultaneous_links` (`id`,`simultaneousGroupId`,`visitId`,`fromObservationId`,`toObservationId`,`fromLatitude`,`fromLongitude`,`toLatitude`,`toLongitude`,`distanceMeters`,`linkStyle`,`createdAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: SimultaneousLinkEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.simultaneousGroupId)
        val _tmpVisitId: String? = entity.visitId
        if (_tmpVisitId == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpVisitId)
        }
        statement.bindText(4, entity.fromObservationId)
        statement.bindText(5, entity.toObservationId)
        statement.bindDouble(6, entity.fromLatitude)
        statement.bindDouble(7, entity.fromLongitude)
        statement.bindDouble(8, entity.toLatitude)
        statement.bindDouble(9, entity.toLongitude)
        statement.bindDouble(10, entity.distanceMeters)
        statement.bindText(11, entity.linkStyle)
        statement.bindLong(12, entity.createdAtMillis)
      }
    }
    this.__insertAdapterOfPlannedStationEntity = object : EntityInsertAdapter<PlannedStationEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `planned_stations` (`id`,`utmCode`,`quadrant`,`latitude`,`longitude`,`mgrs`,`source`,`gpsAccuracyMeters`,`displacementFromGpsMeters`,`createdAtMillis`,`updatedAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PlannedStationEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.utmCode)
        statement.bindText(3, entity.quadrant)
        statement.bindDouble(4, entity.latitude)
        statement.bindDouble(5, entity.longitude)
        statement.bindText(6, entity.mgrs)
        statement.bindText(7, entity.source)
        statement.bindDouble(8, entity.gpsAccuracyMeters.toDouble())
        statement.bindDouble(9, entity.displacementFromGpsMeters)
        statement.bindLong(10, entity.createdAtMillis)
        statement.bindLong(11, entity.updatedAtMillis)
      }
    }
    this.__updateAdapterOfSurveyRoundEntity = object : EntityDeleteOrUpdateAdapter<SurveyRoundEntity>() {
      protected override fun createQuery(): String = "UPDATE OR ABORT `survey_rounds` SET `id` = ?,`surveyYear` = ?,`roundNumber` = ?,`observerName` = ?,`organization` = ?,`streetAddress` = ?,`postalCode` = ?,`municipality` = ?,`phone` = ?,`email` = ?,`coObservers` = ?,`surveyDate` = ?,`mapSheetNumber` = ?,`areaMunicipality` = ?,`temperatureC` = ?,`precipitation` = ?,`cloudCover` = ?,`moonPhase` = ?,`wind` = ?,`stationsJson` = ?,`createdAtMillis` = ?,`updatedAtMillis` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: SurveyRoundEntity) {
        statement.bindText(1, entity.id)
        statement.bindLong(2, entity.surveyYear.toLong())
        statement.bindLong(3, entity.roundNumber.toLong())
        statement.bindText(4, entity.observerName)
        statement.bindText(5, entity.organization)
        statement.bindText(6, entity.streetAddress)
        statement.bindText(7, entity.postalCode)
        statement.bindText(8, entity.municipality)
        statement.bindText(9, entity.phone)
        statement.bindText(10, entity.email)
        statement.bindText(11, entity.coObservers)
        statement.bindText(12, entity.surveyDate)
        statement.bindText(13, entity.mapSheetNumber)
        statement.bindText(14, entity.areaMunicipality)
        statement.bindText(15, entity.temperatureC)
        statement.bindText(16, entity.precipitation)
        statement.bindText(17, entity.cloudCover)
        statement.bindText(18, entity.moonPhase)
        statement.bindText(19, entity.wind)
        statement.bindText(20, entity.stationsJson)
        statement.bindLong(21, entity.createdAtMillis)
        statement.bindLong(22, entity.updatedAtMillis)
        statement.bindText(23, entity.id)
      }
    }
    this.__updateAdapterOfFieldSurveyVisitEntity = object : EntityDeleteOrUpdateAdapter<FieldSurveyVisitEntity>() {
      protected override fun createQuery(): String = "UPDATE OR ABORT `field_survey_visits` SET `id` = ?,`surveyYear` = ?,`roundNumber` = ?,`utmCode` = ?,`surveyDate` = ?,`stationLatitude` = ?,`stationLongitude` = ?,`startedAtMillis` = ?,`createdAtMillis` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: FieldSurveyVisitEntity) {
        statement.bindText(1, entity.id)
        statement.bindLong(2, entity.surveyYear.toLong())
        statement.bindLong(3, entity.roundNumber.toLong())
        statement.bindText(4, entity.utmCode)
        statement.bindText(5, entity.surveyDate)
        statement.bindDouble(6, entity.stationLatitude)
        statement.bindDouble(7, entity.stationLongitude)
        statement.bindLong(8, entity.startedAtMillis)
        statement.bindLong(9, entity.createdAtMillis)
        statement.bindText(10, entity.id)
      }
    }
    this.__updateAdapterOfObservationEntity = object : EntityDeleteOrUpdateAdapter<ObservationEntity>() {
      protected override fun createQuery(): String = "UPDATE OR ABORT `observations` SET `id` = ?,`roundId` = ?,`visitId` = ?,`roundNumber` = ?,`observationCode` = ?,`observationTime` = ?,`observationType` = ?,`simultaneous` = ?,`directionAndDistance` = ?,`hasDistance` = ?,`distanceMeters` = ?,`headingDegrees` = ?,`notes` = ?,`species` = ?,`stationCode` = ?,`hasCoordinates` = ?,`latitude` = ?,`longitude` = ?,`hasObserverCoordinates` = ?,`observerLatitude` = ?,`observerLongitude` = ?,`utmCode` = ?,`utmQuadrant` = ?,`mgrs` = ?,`utmEasting` = ?,`utmNorthing` = ?,`coordinateSource` = ?,`temperatureC` = ?,`precipitation` = ?,`cloudCover` = ?,`moonPhase` = ?,`wind` = ?,`observedAtMillis` = ?,`createdAtMillis` = ?,`stationUtmCode` = ?,`triggerPhase` = ?,`responseLatencySeconds` = ?,`behaviorType` = ?,`individualCount` = ?,`simultaneousGroupId` = ?,`windBeaufort` = ?,`windSpeedMs` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: ObservationEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.roundId)
        val _tmpVisitId: String? = entity.visitId
        if (_tmpVisitId == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpVisitId)
        }
        statement.bindLong(4, entity.roundNumber.toLong())
        statement.bindText(5, entity.observationCode)
        statement.bindText(6, entity.observationTime)
        statement.bindText(7, entity.observationType)
        val _tmp: Int = if (entity.simultaneous) 1 else 0
        statement.bindLong(8, _tmp.toLong())
        statement.bindText(9, entity.directionAndDistance)
        val _tmp_1: Int = if (entity.hasDistance) 1 else 0
        statement.bindLong(10, _tmp_1.toLong())
        statement.bindDouble(11, entity.distanceMeters)
        statement.bindDouble(12, entity.headingDegrees)
        statement.bindText(13, entity.notes)
        statement.bindText(14, entity.species)
        statement.bindText(15, entity.stationCode)
        val _tmp_2: Int = if (entity.hasCoordinates) 1 else 0
        statement.bindLong(16, _tmp_2.toLong())
        statement.bindDouble(17, entity.latitude)
        statement.bindDouble(18, entity.longitude)
        val _tmp_3: Int = if (entity.hasObserverCoordinates) 1 else 0
        statement.bindLong(19, _tmp_3.toLong())
        statement.bindDouble(20, entity.observerLatitude)
        statement.bindDouble(21, entity.observerLongitude)
        statement.bindText(22, entity.utmCode)
        statement.bindText(23, entity.utmQuadrant)
        statement.bindText(24, entity.mgrs)
        statement.bindDouble(25, entity.utmEasting)
        statement.bindDouble(26, entity.utmNorthing)
        statement.bindText(27, entity.coordinateSource)
        statement.bindText(28, entity.temperatureC)
        statement.bindText(29, entity.precipitation)
        statement.bindText(30, entity.cloudCover)
        statement.bindText(31, entity.moonPhase)
        statement.bindText(32, entity.wind)
        statement.bindLong(33, entity.observedAtMillis)
        statement.bindLong(34, entity.createdAtMillis)
        statement.bindText(35, entity.stationUtmCode)
        statement.bindText(36, entity.triggerPhase)
        statement.bindLong(37, entity.responseLatencySeconds.toLong())
        statement.bindText(38, entity.behaviorType)
        statement.bindLong(39, entity.individualCount.toLong())
        statement.bindText(40, entity.simultaneousGroupId)
        statement.bindLong(41, entity.windBeaufort.toLong())
        statement.bindDouble(42, entity.windSpeedMs)
        statement.bindText(43, entity.id)
      }
    }
    this.__updateAdapterOfStationVisitEntity = object : EntityDeleteOrUpdateAdapter<StationVisitEntity>() {
      protected override fun createQuery(): String = "UPDATE OR ABORT `station_visits` SET `id` = ?,`visitId` = ?,`surveyYear` = ?,`roundNumber` = ?,`utmCode` = ?,`quadrant` = ?,`surveyDate` = ?,`latitude` = ?,`longitude` = ?,`startedAtMillis` = ?,`endedAtMillis` = ?,`playbackDurationSeconds` = ?,`outcome` = ?,`temperatureC` = ?,`precipitation` = ?,`cloudCover` = ?,`wind` = ?,`windBeaufort` = ?,`windSpeedMs` = ?,`moonPhase` = ?,`notes` = ?,`createdAtMillis` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: StationVisitEntity) {
        statement.bindText(1, entity.id)
        val _tmpVisitId: String? = entity.visitId
        if (_tmpVisitId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpVisitId)
        }
        statement.bindLong(3, entity.surveyYear.toLong())
        statement.bindLong(4, entity.roundNumber.toLong())
        statement.bindText(5, entity.utmCode)
        statement.bindText(6, entity.quadrant)
        statement.bindText(7, entity.surveyDate)
        statement.bindDouble(8, entity.latitude)
        statement.bindDouble(9, entity.longitude)
        statement.bindLong(10, entity.startedAtMillis)
        statement.bindLong(11, entity.endedAtMillis)
        statement.bindLong(12, entity.playbackDurationSeconds.toLong())
        statement.bindText(13, entity.outcome)
        statement.bindText(14, entity.temperatureC)
        statement.bindText(15, entity.precipitation)
        statement.bindText(16, entity.cloudCover)
        statement.bindText(17, entity.wind)
        statement.bindLong(18, entity.windBeaufort.toLong())
        statement.bindDouble(19, entity.windSpeedMs)
        statement.bindText(20, entity.moonPhase)
        statement.bindText(21, entity.notes)
        statement.bindLong(22, entity.createdAtMillis)
        statement.bindText(23, entity.id)
      }
    }
  }

  public override suspend fun saveRound(round: SurveyRoundEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfSurveyRoundEntity.insert(_connection, round)
  }

  public override suspend fun insertFieldSurveyVisit(visit: FieldSurveyVisitEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfFieldSurveyVisitEntity.insert(_connection, visit)
  }

  public override suspend fun saveStations(stations: List<SurveyStationEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfSurveyStationEntity.insert(_connection, stations)
  }

  public override suspend fun insertObservation(observation: ObservationEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfObservationEntity.insert(_connection, observation)
  }

  public override suspend fun insertStationVisit(visit: StationVisitEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfStationVisitEntity.insert(_connection, visit)
  }

  public override suspend fun insertSimultaneousLinks(links: List<SimultaneousLinkEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfSimultaneousLinkEntity.insert(_connection, links)
  }

  public override suspend fun upsertPlannedStation(station: PlannedStationEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfPlannedStationEntity.insert(_connection, station)
  }

  public override suspend fun updateRound(round: SurveyRoundEntity): Int = performSuspending(__db, false, true) { _connection ->
    var _result: Int = 0
    _result += __updateAdapterOfSurveyRoundEntity.handle(_connection, round)
    _result
  }

  public override suspend fun updateFieldSurveyVisit(visit: FieldSurveyVisitEntity): Int = performSuspending(__db, false, true) { _connection ->
    var _result: Int = 0
    _result += __updateAdapterOfFieldSurveyVisitEntity.handle(_connection, visit)
    _result
  }

  public override suspend fun updateObservation(observation: ObservationEntity): Int = performSuspending(__db, false, true) { _connection ->
    var _result: Int = 0
    _result += __updateAdapterOfObservationEntity.handle(_connection, observation)
    _result
  }

  public override suspend fun updateStationVisit(visit: StationVisitEntity): Int = performSuspending(__db, false, true) { _connection ->
    var _result: Int = 0
    _result += __updateAdapterOfStationVisitEntity.handle(_connection, visit)
    _result
  }

  public override suspend fun findRound(year: Int, number: Int): SurveyRoundEntity? {
    val _sql: String = "SELECT * FROM survey_rounds WHERE surveyYear = ? AND roundNumber = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        _argIndex = 2
        _stmt.bindLong(_argIndex, number.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfOrganization: Int = getColumnIndexOrThrow(_stmt, "organization")
        val _columnIndexOfStreetAddress: Int = getColumnIndexOrThrow(_stmt, "streetAddress")
        val _columnIndexOfPostalCode: Int = getColumnIndexOrThrow(_stmt, "postalCode")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfPhone: Int = getColumnIndexOrThrow(_stmt, "phone")
        val _columnIndexOfEmail: Int = getColumnIndexOrThrow(_stmt, "email")
        val _columnIndexOfCoObservers: Int = getColumnIndexOrThrow(_stmt, "coObservers")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfMapSheetNumber: Int = getColumnIndexOrThrow(_stmt, "mapSheetNumber")
        val _columnIndexOfAreaMunicipality: Int = getColumnIndexOrThrow(_stmt, "areaMunicipality")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfStationsJson: Int = getColumnIndexOrThrow(_stmt, "stationsJson")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: SurveyRoundEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpOrganization: String
          _tmpOrganization = _stmt.getText(_columnIndexOfOrganization)
          val _tmpStreetAddress: String
          _tmpStreetAddress = _stmt.getText(_columnIndexOfStreetAddress)
          val _tmpPostalCode: String
          _tmpPostalCode = _stmt.getText(_columnIndexOfPostalCode)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpPhone: String
          _tmpPhone = _stmt.getText(_columnIndexOfPhone)
          val _tmpEmail: String
          _tmpEmail = _stmt.getText(_columnIndexOfEmail)
          val _tmpCoObservers: String
          _tmpCoObservers = _stmt.getText(_columnIndexOfCoObservers)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpMapSheetNumber: String
          _tmpMapSheetNumber = _stmt.getText(_columnIndexOfMapSheetNumber)
          val _tmpAreaMunicipality: String
          _tmpAreaMunicipality = _stmt.getText(_columnIndexOfAreaMunicipality)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpStationsJson: String
          _tmpStationsJson = _stmt.getText(_columnIndexOfStationsJson)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _result = SurveyRoundEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpObserverName,_tmpOrganization,_tmpStreetAddress,_tmpPostalCode,_tmpMunicipality,_tmpPhone,_tmpEmail,_tmpCoObservers,_tmpSurveyDate,_tmpMapSheetNumber,_tmpAreaMunicipality,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpStationsJson,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getRoundsForYear(year: Int): List<SurveyRoundEntity> {
    val _sql: String = "SELECT * FROM survey_rounds WHERE surveyYear = ? ORDER BY roundNumber"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfOrganization: Int = getColumnIndexOrThrow(_stmt, "organization")
        val _columnIndexOfStreetAddress: Int = getColumnIndexOrThrow(_stmt, "streetAddress")
        val _columnIndexOfPostalCode: Int = getColumnIndexOrThrow(_stmt, "postalCode")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfPhone: Int = getColumnIndexOrThrow(_stmt, "phone")
        val _columnIndexOfEmail: Int = getColumnIndexOrThrow(_stmt, "email")
        val _columnIndexOfCoObservers: Int = getColumnIndexOrThrow(_stmt, "coObservers")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfMapSheetNumber: Int = getColumnIndexOrThrow(_stmt, "mapSheetNumber")
        val _columnIndexOfAreaMunicipality: Int = getColumnIndexOrThrow(_stmt, "areaMunicipality")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfStationsJson: Int = getColumnIndexOrThrow(_stmt, "stationsJson")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: MutableList<SurveyRoundEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SurveyRoundEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpOrganization: String
          _tmpOrganization = _stmt.getText(_columnIndexOfOrganization)
          val _tmpStreetAddress: String
          _tmpStreetAddress = _stmt.getText(_columnIndexOfStreetAddress)
          val _tmpPostalCode: String
          _tmpPostalCode = _stmt.getText(_columnIndexOfPostalCode)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpPhone: String
          _tmpPhone = _stmt.getText(_columnIndexOfPhone)
          val _tmpEmail: String
          _tmpEmail = _stmt.getText(_columnIndexOfEmail)
          val _tmpCoObservers: String
          _tmpCoObservers = _stmt.getText(_columnIndexOfCoObservers)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpMapSheetNumber: String
          _tmpMapSheetNumber = _stmt.getText(_columnIndexOfMapSheetNumber)
          val _tmpAreaMunicipality: String
          _tmpAreaMunicipality = _stmt.getText(_columnIndexOfAreaMunicipality)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpStationsJson: String
          _tmpStationsJson = _stmt.getText(_columnIndexOfStationsJson)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _item = SurveyRoundEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpObserverName,_tmpOrganization,_tmpStreetAddress,_tmpPostalCode,_tmpMunicipality,_tmpPhone,_tmpEmail,_tmpCoObservers,_tmpSurveyDate,_tmpMapSheetNumber,_tmpAreaMunicipality,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpStationsJson,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllSurveyRounds(): List<SurveyRoundEntity> {
    val _sql: String = "SELECT * FROM survey_rounds ORDER BY surveyYear, roundNumber"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfOrganization: Int = getColumnIndexOrThrow(_stmt, "organization")
        val _columnIndexOfStreetAddress: Int = getColumnIndexOrThrow(_stmt, "streetAddress")
        val _columnIndexOfPostalCode: Int = getColumnIndexOrThrow(_stmt, "postalCode")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfPhone: Int = getColumnIndexOrThrow(_stmt, "phone")
        val _columnIndexOfEmail: Int = getColumnIndexOrThrow(_stmt, "email")
        val _columnIndexOfCoObservers: Int = getColumnIndexOrThrow(_stmt, "coObservers")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfMapSheetNumber: Int = getColumnIndexOrThrow(_stmt, "mapSheetNumber")
        val _columnIndexOfAreaMunicipality: Int = getColumnIndexOrThrow(_stmt, "areaMunicipality")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfStationsJson: Int = getColumnIndexOrThrow(_stmt, "stationsJson")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: MutableList<SurveyRoundEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SurveyRoundEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpOrganization: String
          _tmpOrganization = _stmt.getText(_columnIndexOfOrganization)
          val _tmpStreetAddress: String
          _tmpStreetAddress = _stmt.getText(_columnIndexOfStreetAddress)
          val _tmpPostalCode: String
          _tmpPostalCode = _stmt.getText(_columnIndexOfPostalCode)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpPhone: String
          _tmpPhone = _stmt.getText(_columnIndexOfPhone)
          val _tmpEmail: String
          _tmpEmail = _stmt.getText(_columnIndexOfEmail)
          val _tmpCoObservers: String
          _tmpCoObservers = _stmt.getText(_columnIndexOfCoObservers)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpMapSheetNumber: String
          _tmpMapSheetNumber = _stmt.getText(_columnIndexOfMapSheetNumber)
          val _tmpAreaMunicipality: String
          _tmpAreaMunicipality = _stmt.getText(_columnIndexOfAreaMunicipality)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpStationsJson: String
          _tmpStationsJson = _stmt.getText(_columnIndexOfStationsJson)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _item = SurveyRoundEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpObserverName,_tmpOrganization,_tmpStreetAddress,_tmpPostalCode,_tmpMunicipality,_tmpPhone,_tmpEmail,_tmpCoObservers,_tmpSurveyDate,_tmpMapSheetNumber,_tmpAreaMunicipality,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpStationsJson,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllSurveyRounds(): Flow<List<SurveyRoundEntity>> {
    val _sql: String = "SELECT * FROM survey_rounds ORDER BY surveyYear, roundNumber"
    return createFlow(__db, false, arrayOf("survey_rounds")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfOrganization: Int = getColumnIndexOrThrow(_stmt, "organization")
        val _columnIndexOfStreetAddress: Int = getColumnIndexOrThrow(_stmt, "streetAddress")
        val _columnIndexOfPostalCode: Int = getColumnIndexOrThrow(_stmt, "postalCode")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfPhone: Int = getColumnIndexOrThrow(_stmt, "phone")
        val _columnIndexOfEmail: Int = getColumnIndexOrThrow(_stmt, "email")
        val _columnIndexOfCoObservers: Int = getColumnIndexOrThrow(_stmt, "coObservers")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfMapSheetNumber: Int = getColumnIndexOrThrow(_stmt, "mapSheetNumber")
        val _columnIndexOfAreaMunicipality: Int = getColumnIndexOrThrow(_stmt, "areaMunicipality")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfStationsJson: Int = getColumnIndexOrThrow(_stmt, "stationsJson")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: MutableList<SurveyRoundEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SurveyRoundEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpOrganization: String
          _tmpOrganization = _stmt.getText(_columnIndexOfOrganization)
          val _tmpStreetAddress: String
          _tmpStreetAddress = _stmt.getText(_columnIndexOfStreetAddress)
          val _tmpPostalCode: String
          _tmpPostalCode = _stmt.getText(_columnIndexOfPostalCode)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpPhone: String
          _tmpPhone = _stmt.getText(_columnIndexOfPhone)
          val _tmpEmail: String
          _tmpEmail = _stmt.getText(_columnIndexOfEmail)
          val _tmpCoObservers: String
          _tmpCoObservers = _stmt.getText(_columnIndexOfCoObservers)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpMapSheetNumber: String
          _tmpMapSheetNumber = _stmt.getText(_columnIndexOfMapSheetNumber)
          val _tmpAreaMunicipality: String
          _tmpAreaMunicipality = _stmt.getText(_columnIndexOfAreaMunicipality)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpStationsJson: String
          _tmpStationsJson = _stmt.getText(_columnIndexOfStationsJson)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _item = SurveyRoundEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpObserverName,_tmpOrganization,_tmpStreetAddress,_tmpPostalCode,_tmpMunicipality,_tmpPhone,_tmpEmail,_tmpCoObservers,_tmpSurveyDate,_tmpMapSheetNumber,_tmpAreaMunicipality,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpStationsJson,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findFieldSurveyVisitById(visitId: String): FieldSurveyVisitEntity? {
    val _sql: String = "SELECT * FROM field_survey_visits WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, visitId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: FieldSurveyVisitEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _result = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findFieldSurveyVisit(
    year: Int,
    utmCode: String,
    surveyDate: String,
  ): FieldSurveyVisitEntity? {
    val _sql: String = "SELECT * FROM field_survey_visits WHERE surveyYear = ? AND utmCode = ? AND surveyDate = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        _argIndex = 2
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 3
        _stmt.bindText(_argIndex, surveyDate)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: FieldSurveyVisitEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _result = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findFieldSurveyVisitByRound(
    year: Int,
    utmCode: String,
    roundNumber: Int,
  ): FieldSurveyVisitEntity? {
    val _sql: String = "SELECT * FROM field_survey_visits WHERE surveyYear = ? AND utmCode = ? AND roundNumber = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        _argIndex = 2
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 3
        _stmt.bindLong(_argIndex, roundNumber.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: FieldSurveyVisitEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _result = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getFieldSurveyVisitsForUtm(year: Int, utmCode: String): List<FieldSurveyVisitEntity> {
    val _sql: String = "SELECT * FROM field_survey_visits WHERE surveyYear = ? AND utmCode = ? ORDER BY roundNumber"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        _argIndex = 2
        _stmt.bindText(_argIndex, utmCode)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<FieldSurveyVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FieldSurveyVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllFieldSurveyVisits(): List<FieldSurveyVisitEntity> {
    val _sql: String = "SELECT * FROM field_survey_visits ORDER BY surveyYear, utmCode, surveyDate"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<FieldSurveyVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FieldSurveyVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllFieldSurveyVisits(): Flow<List<FieldSurveyVisitEntity>> {
    val _sql: String = "SELECT * FROM field_survey_visits ORDER BY surveyYear, utmCode, surveyDate"
    return createFlow(__db, false, arrayOf("field_survey_visits")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfStationLatitude: Int = getColumnIndexOrThrow(_stmt, "stationLatitude")
        val _columnIndexOfStationLongitude: Int = getColumnIndexOrThrow(_stmt, "stationLongitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<FieldSurveyVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: FieldSurveyVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpStationLatitude: Double
          _tmpStationLatitude = _stmt.getDouble(_columnIndexOfStationLatitude)
          val _tmpStationLongitude: Double
          _tmpStationLongitude = _stmt.getDouble(_columnIndexOfStationLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = FieldSurveyVisitEntity(_tmpId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpSurveyDate,_tmpStationLatitude,_tmpStationLongitude,_tmpStartedAtMillis,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getStationsForRound(roundId: String): List<SurveyStationEntity> {
    val _sql: String = "SELECT * FROM survey_stations WHERE roundId = ? ORDER BY sequenceNumber"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfSequenceNumber: Int = getColumnIndexOrThrow(_stmt, "sequenceNumber")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfCassetteStartTime: Int = getColumnIndexOrThrow(_stmt, "cassetteStartTime")
        val _columnIndexOfObservationNumber1: Int = getColumnIndexOrThrow(_stmt, "observationNumber1")
        val _columnIndexOfCallFrom1: Int = getColumnIndexOrThrow(_stmt, "callFrom1")
        val _columnIndexOfObservationNumber2: Int = getColumnIndexOrThrow(_stmt, "observationNumber2")
        val _columnIndexOfCallFrom2: Int = getColumnIndexOrThrow(_stmt, "callFrom2")
        val _columnIndexOfObservationNumber3: Int = getColumnIndexOrThrow(_stmt, "observationNumber3")
        val _columnIndexOfCallFrom3: Int = getColumnIndexOrThrow(_stmt, "callFrom3")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<SurveyStationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SurveyStationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpSequenceNumber: Int
          _tmpSequenceNumber = _stmt.getLong(_columnIndexOfSequenceNumber).toInt()
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpCassetteStartTime: String
          _tmpCassetteStartTime = _stmt.getText(_columnIndexOfCassetteStartTime)
          val _tmpObservationNumber1: String
          _tmpObservationNumber1 = _stmt.getText(_columnIndexOfObservationNumber1)
          val _tmpCallFrom1: String
          _tmpCallFrom1 = _stmt.getText(_columnIndexOfCallFrom1)
          val _tmpObservationNumber2: String
          _tmpObservationNumber2 = _stmt.getText(_columnIndexOfObservationNumber2)
          val _tmpCallFrom2: String
          _tmpCallFrom2 = _stmt.getText(_columnIndexOfCallFrom2)
          val _tmpObservationNumber3: String
          _tmpObservationNumber3 = _stmt.getText(_columnIndexOfObservationNumber3)
          val _tmpCallFrom3: String
          _tmpCallFrom3 = _stmt.getText(_columnIndexOfCallFrom3)
          val _tmpHasCoordinates: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = SurveyStationEntity(_tmpId,_tmpRoundId,_tmpSequenceNumber,_tmpStationCode,_tmpCassetteStartTime,_tmpObservationNumber1,_tmpCallFrom1,_tmpObservationNumber2,_tmpCallFrom2,_tmpObservationNumber3,_tmpCallFrom3,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findStation(roundId: String, stationCode: String): SurveyStationEntity? {
    val _sql: String = "SELECT * FROM survey_stations WHERE roundId = ? AND stationCode = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        _argIndex = 2
        _stmt.bindText(_argIndex, stationCode)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfSequenceNumber: Int = getColumnIndexOrThrow(_stmt, "sequenceNumber")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfCassetteStartTime: Int = getColumnIndexOrThrow(_stmt, "cassetteStartTime")
        val _columnIndexOfObservationNumber1: Int = getColumnIndexOrThrow(_stmt, "observationNumber1")
        val _columnIndexOfCallFrom1: Int = getColumnIndexOrThrow(_stmt, "callFrom1")
        val _columnIndexOfObservationNumber2: Int = getColumnIndexOrThrow(_stmt, "observationNumber2")
        val _columnIndexOfCallFrom2: Int = getColumnIndexOrThrow(_stmt, "callFrom2")
        val _columnIndexOfObservationNumber3: Int = getColumnIndexOrThrow(_stmt, "observationNumber3")
        val _columnIndexOfCallFrom3: Int = getColumnIndexOrThrow(_stmt, "callFrom3")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: SurveyStationEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpSequenceNumber: Int
          _tmpSequenceNumber = _stmt.getLong(_columnIndexOfSequenceNumber).toInt()
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpCassetteStartTime: String
          _tmpCassetteStartTime = _stmt.getText(_columnIndexOfCassetteStartTime)
          val _tmpObservationNumber1: String
          _tmpObservationNumber1 = _stmt.getText(_columnIndexOfObservationNumber1)
          val _tmpCallFrom1: String
          _tmpCallFrom1 = _stmt.getText(_columnIndexOfCallFrom1)
          val _tmpObservationNumber2: String
          _tmpObservationNumber2 = _stmt.getText(_columnIndexOfObservationNumber2)
          val _tmpCallFrom2: String
          _tmpCallFrom2 = _stmt.getText(_columnIndexOfCallFrom2)
          val _tmpObservationNumber3: String
          _tmpObservationNumber3 = _stmt.getText(_columnIndexOfObservationNumber3)
          val _tmpCallFrom3: String
          _tmpCallFrom3 = _stmt.getText(_columnIndexOfCallFrom3)
          val _tmpHasCoordinates: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _result = SurveyStationEntity(_tmpId,_tmpRoundId,_tmpSequenceNumber,_tmpStationCode,_tmpCassetteStartTime,_tmpObservationNumber1,_tmpCallFrom1,_tmpObservationNumber2,_tmpCallFrom2,_tmpObservationNumber3,_tmpCallFrom3,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpCreatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findObservation(observationId: String): ObservationEntity? {
    val _sql: String = "SELECT * FROM observations WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observationId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: ObservationEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _result = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllObservations(): List<ObservationEntity> {
    val _sql: String = "SELECT * FROM observations ORDER BY createdAtMillis DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllObservations(): Flow<List<ObservationEntity>> {
    val _sql: String = "SELECT * FROM observations ORDER BY createdAtMillis DESC"
    return createFlow(__db, false, arrayOf("observations")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationsForRound(roundId: String): List<ObservationEntity> {
    val _sql: String = "SELECT * FROM observations WHERE roundId = ? ORDER BY createdAtMillis DESC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun countObservationsForRound(roundId: String): Int {
    val _sql: String = "SELECT COUNT(*) FROM observations WHERE roundId = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationCodesForRound(roundId: String): List<String> {
    val _sql: String = "SELECT observationCode FROM observations WHERE roundId = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        val _result: MutableList<String> = mutableListOf()
        while (_stmt.step()) {
          val _item: String
          _item = _stmt.getText(0)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationCodesForVisit(visitId: String): List<String> {
    val _sql: String = "SELECT observationCode FROM observations WHERE visitId = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, visitId)
        val _result: MutableList<String> = mutableListOf()
        while (_stmt.step()) {
          val _item: String
          _item = _stmt.getText(0)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationsForVisit(visitId: String): List<ObservationEntity> {
    val _sql: String = "SELECT * FROM observations WHERE visitId = ? ORDER BY createdAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, visitId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationsForStationUtm(utmCode: String): List<ObservationEntity> {
    val _sql: String = "SELECT * FROM observations WHERE stationUtmCode = ? OR (stationUtmCode = '' AND utmCode = ?)"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 2
        _stmt.bindText(_argIndex, utmCode)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationCodesForStationUtmInRange(
    utmCode: String,
    startMillis: Long,
    endMillis: Long,
  ): List<String> {
    val _sql: String = "SELECT observationCode FROM observations WHERE (stationUtmCode = ? OR (stationUtmCode = '' AND utmCode = ?)) AND observedAtMillis >= ? AND observedAtMillis < ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 2
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 3
        _stmt.bindLong(_argIndex, startMillis)
        _argIndex = 4
        _stmt.bindLong(_argIndex, endMillis)
        val _result: MutableList<String> = mutableListOf()
        while (_stmt.step()) {
          val _item: String
          _item = _stmt.getText(0)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun countObservations(): Int {
    val _sql: String = "SELECT COUNT(*) FROM observations"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findStationVisit(stationVisitId: String): StationVisitEntity? {
    val _sql: String = "SELECT * FROM station_visits WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, stationVisitId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfEndedAtMillis: Int = getColumnIndexOrThrow(_stmt, "endedAtMillis")
        val _columnIndexOfPlaybackDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "playbackDurationSeconds")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: StationVisitEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpEndedAtMillis: Long
          _tmpEndedAtMillis = _stmt.getLong(_columnIndexOfEndedAtMillis)
          val _tmpPlaybackDurationSeconds: Int
          _tmpPlaybackDurationSeconds = _stmt.getLong(_columnIndexOfPlaybackDurationSeconds).toInt()
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _result = StationVisitEntity(_tmpId,_tmpVisitId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes,_tmpCreatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getStationVisitsForVisit(visitId: String): List<StationVisitEntity> {
    val _sql: String = "SELECT * FROM station_visits WHERE visitId = ? ORDER BY startedAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, visitId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfEndedAtMillis: Int = getColumnIndexOrThrow(_stmt, "endedAtMillis")
        val _columnIndexOfPlaybackDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "playbackDurationSeconds")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<StationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: StationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpEndedAtMillis: Long
          _tmpEndedAtMillis = _stmt.getLong(_columnIndexOfEndedAtMillis)
          val _tmpPlaybackDurationSeconds: Int
          _tmpPlaybackDurationSeconds = _stmt.getLong(_columnIndexOfPlaybackDurationSeconds).toInt()
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = StationVisitEntity(_tmpId,_tmpVisitId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getStationVisitsForDate(year: Int, surveyDate: String): List<StationVisitEntity> {
    val _sql: String = "SELECT * FROM station_visits WHERE surveyYear = ? AND surveyDate = ? ORDER BY startedAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, year.toLong())
        _argIndex = 2
        _stmt.bindText(_argIndex, surveyDate)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfEndedAtMillis: Int = getColumnIndexOrThrow(_stmt, "endedAtMillis")
        val _columnIndexOfPlaybackDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "playbackDurationSeconds")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<StationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: StationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpEndedAtMillis: Long
          _tmpEndedAtMillis = _stmt.getLong(_columnIndexOfEndedAtMillis)
          val _tmpPlaybackDurationSeconds: Int
          _tmpPlaybackDurationSeconds = _stmt.getLong(_columnIndexOfPlaybackDurationSeconds).toInt()
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = StationVisitEntity(_tmpId,_tmpVisitId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllStationVisits(): List<StationVisitEntity> {
    val _sql: String = "SELECT * FROM station_visits ORDER BY surveyYear, surveyDate, startedAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfEndedAtMillis: Int = getColumnIndexOrThrow(_stmt, "endedAtMillis")
        val _columnIndexOfPlaybackDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "playbackDurationSeconds")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<StationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: StationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpEndedAtMillis: Long
          _tmpEndedAtMillis = _stmt.getLong(_columnIndexOfEndedAtMillis)
          val _tmpPlaybackDurationSeconds: Int
          _tmpPlaybackDurationSeconds = _stmt.getLong(_columnIndexOfPlaybackDurationSeconds).toInt()
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = StationVisitEntity(_tmpId,_tmpVisitId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllStationVisits(): Flow<List<StationVisitEntity>> {
    val _sql: String = "SELECT * FROM station_visits ORDER BY surveyYear, surveyDate, startedAtMillis"
    return createFlow(__db, false, arrayOf("station_visits")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfStartedAtMillis: Int = getColumnIndexOrThrow(_stmt, "startedAtMillis")
        val _columnIndexOfEndedAtMillis: Int = getColumnIndexOrThrow(_stmt, "endedAtMillis")
        val _columnIndexOfPlaybackDurationSeconds: Int = getColumnIndexOrThrow(_stmt, "playbackDurationSeconds")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<StationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: StationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpStartedAtMillis: Long
          _tmpStartedAtMillis = _stmt.getLong(_columnIndexOfStartedAtMillis)
          val _tmpEndedAtMillis: Long
          _tmpEndedAtMillis = _stmt.getLong(_columnIndexOfEndedAtMillis)
          val _tmpPlaybackDurationSeconds: Int
          _tmpPlaybackDurationSeconds = _stmt.getLong(_columnIndexOfPlaybackDurationSeconds).toInt()
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = StationVisitEntity(_tmpId,_tmpVisitId,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getSimultaneousLinksForGroup(groupId: String): List<SimultaneousLinkEntity> {
    val _sql: String = "SELECT * FROM simultaneous_links WHERE simultaneousGroupId = ? ORDER BY createdAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, groupId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<SimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpFromObservationId: String
          _tmpFromObservationId = _stmt.getText(_columnIndexOfFromObservationId)
          val _tmpToObservationId: String
          _tmpToObservationId = _stmt.getText(_columnIndexOfToObservationId)
          val _tmpFromLatitude: Double
          _tmpFromLatitude = _stmt.getDouble(_columnIndexOfFromLatitude)
          val _tmpFromLongitude: Double
          _tmpFromLongitude = _stmt.getDouble(_columnIndexOfFromLongitude)
          val _tmpToLatitude: Double
          _tmpToLatitude = _stmt.getDouble(_columnIndexOfToLatitude)
          val _tmpToLongitude: Double
          _tmpToLongitude = _stmt.getDouble(_columnIndexOfToLongitude)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpLinkStyle: String
          _tmpLinkStyle = _stmt.getText(_columnIndexOfLinkStyle)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = SimultaneousLinkEntity(_tmpId,_tmpSimultaneousGroupId,_tmpVisitId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllSimultaneousLinks(): List<SimultaneousLinkEntity> {
    val _sql: String = "SELECT * FROM simultaneous_links ORDER BY createdAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<SimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpFromObservationId: String
          _tmpFromObservationId = _stmt.getText(_columnIndexOfFromObservationId)
          val _tmpToObservationId: String
          _tmpToObservationId = _stmt.getText(_columnIndexOfToObservationId)
          val _tmpFromLatitude: Double
          _tmpFromLatitude = _stmt.getDouble(_columnIndexOfFromLatitude)
          val _tmpFromLongitude: Double
          _tmpFromLongitude = _stmt.getDouble(_columnIndexOfFromLongitude)
          val _tmpToLatitude: Double
          _tmpToLatitude = _stmt.getDouble(_columnIndexOfToLatitude)
          val _tmpToLongitude: Double
          _tmpToLongitude = _stmt.getDouble(_columnIndexOfToLongitude)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpLinkStyle: String
          _tmpLinkStyle = _stmt.getText(_columnIndexOfLinkStyle)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = SimultaneousLinkEntity(_tmpId,_tmpSimultaneousGroupId,_tmpVisitId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllSimultaneousLinks(): Flow<List<SimultaneousLinkEntity>> {
    val _sql: String = "SELECT * FROM simultaneous_links ORDER BY createdAtMillis"
    return createFlow(__db, false, arrayOf("simultaneous_links")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<SimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: SimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpFromObservationId: String
          _tmpFromObservationId = _stmt.getText(_columnIndexOfFromObservationId)
          val _tmpToObservationId: String
          _tmpToObservationId = _stmt.getText(_columnIndexOfToObservationId)
          val _tmpFromLatitude: Double
          _tmpFromLatitude = _stmt.getDouble(_columnIndexOfFromLatitude)
          val _tmpFromLongitude: Double
          _tmpFromLongitude = _stmt.getDouble(_columnIndexOfFromLongitude)
          val _tmpToLatitude: Double
          _tmpToLatitude = _stmt.getDouble(_columnIndexOfToLatitude)
          val _tmpToLongitude: Double
          _tmpToLongitude = _stmt.getDouble(_columnIndexOfToLongitude)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpLinkStyle: String
          _tmpLinkStyle = _stmt.getText(_columnIndexOfLinkStyle)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          _item = SimultaneousLinkEntity(_tmpId,_tmpSimultaneousGroupId,_tmpVisitId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationsInSimultaneousGroup(groupId: String): List<ObservationEntity> {
    val _sql: String = "SELECT * FROM observations WHERE simultaneousGroupId = ? ORDER BY createdAtMillis"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, groupId)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfRoundId: Int = getColumnIndexOrThrow(_stmt, "roundId")
        val _columnIndexOfVisitId: Int = getColumnIndexOrThrow(_stmt, "visitId")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfStationCode: Int = getColumnIndexOrThrow(_stmt, "stationCode")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfUtmEasting: Int = getColumnIndexOrThrow(_stmt, "utmEasting")
        val _columnIndexOfUtmNorthing: Int = getColumnIndexOrThrow(_stmt, "utmNorthing")
        val _columnIndexOfCoordinateSource: Int = getColumnIndexOrThrow(_stmt, "coordinateSource")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _result: MutableList<ObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpRoundId: String
          _tmpRoundId = _stmt.getText(_columnIndexOfRoundId)
          val _tmpVisitId: String?
          if (_stmt.isNull(_columnIndexOfVisitId)) {
            _tmpVisitId = null
          } else {
            _tmpVisitId = _stmt.getText(_columnIndexOfVisitId)
          }
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
          val _tmpHasDistance: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_1 != 0
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpNotes: String
          _tmpNotes = _stmt.getText(_columnIndexOfNotes)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpStationCode: String
          _tmpStationCode = _stmt.getText(_columnIndexOfStationCode)
          val _tmpHasCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_2 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_3 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpUtmEasting: Double
          _tmpUtmEasting = _stmt.getDouble(_columnIndexOfUtmEasting)
          val _tmpUtmNorthing: Double
          _tmpUtmNorthing = _stmt.getDouble(_columnIndexOfUtmNorthing)
          val _tmpCoordinateSource: String
          _tmpCoordinateSource = _stmt.getText(_columnIndexOfCoordinateSource)
          val _tmpTemperatureC: String
          _tmpTemperatureC = _stmt.getText(_columnIndexOfTemperatureC)
          val _tmpPrecipitation: String
          _tmpPrecipitation = _stmt.getText(_columnIndexOfPrecipitation)
          val _tmpCloudCover: String
          _tmpCloudCover = _stmt.getText(_columnIndexOfCloudCover)
          val _tmpMoonPhase: String
          _tmpMoonPhase = _stmt.getText(_columnIndexOfMoonPhase)
          val _tmpWind: String
          _tmpWind = _stmt.getText(_columnIndexOfWind)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpWindBeaufort: Int
          _tmpWindBeaufort = _stmt.getLong(_columnIndexOfWindBeaufort).toInt()
          val _tmpWindSpeedMs: Double
          _tmpWindSpeedMs = _stmt.getDouble(_columnIndexOfWindSpeedMs)
          _item = ObservationEntity(_tmpId,_tmpRoundId,_tmpVisitId,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservationType,_tmpSimultaneous,_tmpDirectionAndDistance,_tmpHasDistance,_tmpDistanceMeters,_tmpHeadingDegrees,_tmpNotes,_tmpSpecies,_tmpStationCode,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpMgrs,_tmpUtmEasting,_tmpUtmNorthing,_tmpCoordinateSource,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpMoonPhase,_tmpWind,_tmpObservedAtMillis,_tmpCreatedAtMillis,_tmpStationUtmCode,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpBehaviorType,_tmpIndividualCount,_tmpSimultaneousGroupId,_tmpWindBeaufort,_tmpWindSpeedMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findPlannedStationById(id: String): PlannedStationEntity? {
    val _sql: String = "SELECT * FROM planned_stations WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfGpsAccuracyMeters: Int = getColumnIndexOrThrow(_stmt, "gpsAccuracyMeters")
        val _columnIndexOfDisplacementFromGpsMeters: Int = getColumnIndexOrThrow(_stmt, "displacementFromGpsMeters")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: PlannedStationEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpGpsAccuracyMeters: Float
          _tmpGpsAccuracyMeters = _stmt.getDouble(_columnIndexOfGpsAccuracyMeters).toFloat()
          val _tmpDisplacementFromGpsMeters: Double
          _tmpDisplacementFromGpsMeters = _stmt.getDouble(_columnIndexOfDisplacementFromGpsMeters)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _result = PlannedStationEntity(_tmpId,_tmpUtmCode,_tmpQuadrant,_tmpLatitude,_tmpLongitude,_tmpMgrs,_tmpSource,_tmpGpsAccuracyMeters,_tmpDisplacementFromGpsMeters,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findPlannedStationByUtmQuadrant(utmCode: String, quadrant: String): PlannedStationEntity? {
    val _sql: String = "SELECT * FROM planned_stations WHERE utmCode = ? AND quadrant = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, utmCode)
        _argIndex = 2
        _stmt.bindText(_argIndex, quadrant)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfGpsAccuracyMeters: Int = getColumnIndexOrThrow(_stmt, "gpsAccuracyMeters")
        val _columnIndexOfDisplacementFromGpsMeters: Int = getColumnIndexOrThrow(_stmt, "displacementFromGpsMeters")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: PlannedStationEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpGpsAccuracyMeters: Float
          _tmpGpsAccuracyMeters = _stmt.getDouble(_columnIndexOfGpsAccuracyMeters).toFloat()
          val _tmpDisplacementFromGpsMeters: Double
          _tmpDisplacementFromGpsMeters = _stmt.getDouble(_columnIndexOfDisplacementFromGpsMeters)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _result = PlannedStationEntity(_tmpId,_tmpUtmCode,_tmpQuadrant,_tmpLatitude,_tmpLongitude,_tmpMgrs,_tmpSource,_tmpGpsAccuracyMeters,_tmpDisplacementFromGpsMeters,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllPlannedStations(): List<PlannedStationEntity> {
    val _sql: String = "SELECT * FROM planned_stations ORDER BY utmCode, quadrant"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfGpsAccuracyMeters: Int = getColumnIndexOrThrow(_stmt, "gpsAccuracyMeters")
        val _columnIndexOfDisplacementFromGpsMeters: Int = getColumnIndexOrThrow(_stmt, "displacementFromGpsMeters")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: MutableList<PlannedStationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlannedStationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpGpsAccuracyMeters: Float
          _tmpGpsAccuracyMeters = _stmt.getDouble(_columnIndexOfGpsAccuracyMeters).toFloat()
          val _tmpDisplacementFromGpsMeters: Double
          _tmpDisplacementFromGpsMeters = _stmt.getDouble(_columnIndexOfDisplacementFromGpsMeters)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _item = PlannedStationEntity(_tmpId,_tmpUtmCode,_tmpQuadrant,_tmpLatitude,_tmpLongitude,_tmpMgrs,_tmpSource,_tmpGpsAccuracyMeters,_tmpDisplacementFromGpsMeters,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllPlannedStations(): Flow<List<PlannedStationEntity>> {
    val _sql: String = "SELECT * FROM planned_stations ORDER BY utmCode, quadrant"
    return createFlow(__db, false, arrayOf("planned_stations")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfQuadrant: Int = getColumnIndexOrThrow(_stmt, "quadrant")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfMgrs: Int = getColumnIndexOrThrow(_stmt, "mgrs")
        val _columnIndexOfSource: Int = getColumnIndexOrThrow(_stmt, "source")
        val _columnIndexOfGpsAccuracyMeters: Int = getColumnIndexOrThrow(_stmt, "gpsAccuracyMeters")
        val _columnIndexOfDisplacementFromGpsMeters: Int = getColumnIndexOrThrow(_stmt, "displacementFromGpsMeters")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _columnIndexOfUpdatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "updatedAtMillis")
        val _result: MutableList<PlannedStationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlannedStationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpQuadrant: String
          _tmpQuadrant = _stmt.getText(_columnIndexOfQuadrant)
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpMgrs: String
          _tmpMgrs = _stmt.getText(_columnIndexOfMgrs)
          val _tmpSource: String
          _tmpSource = _stmt.getText(_columnIndexOfSource)
          val _tmpGpsAccuracyMeters: Float
          _tmpGpsAccuracyMeters = _stmt.getDouble(_columnIndexOfGpsAccuracyMeters).toFloat()
          val _tmpDisplacementFromGpsMeters: Double
          _tmpDisplacementFromGpsMeters = _stmt.getDouble(_columnIndexOfDisplacementFromGpsMeters)
          val _tmpCreatedAtMillis: Long
          _tmpCreatedAtMillis = _stmt.getLong(_columnIndexOfCreatedAtMillis)
          val _tmpUpdatedAtMillis: Long
          _tmpUpdatedAtMillis = _stmt.getLong(_columnIndexOfUpdatedAtMillis)
          _item = PlannedStationEntity(_tmpId,_tmpUtmCode,_tmpQuadrant,_tmpLatitude,_tmpLongitude,_tmpMgrs,_tmpSource,_tmpGpsAccuracyMeters,_tmpDisplacementFromGpsMeters,_tmpCreatedAtMillis,_tmpUpdatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteStationsForRound(roundId: String) {
    val _sql: String = "DELETE FROM survey_stations WHERE roundId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, roundId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteObservation(observationId: String): Int {
    val _sql: String = "DELETE FROM observations WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observationId)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteStationVisit(stationVisitId: String): Int {
    val _sql: String = "DELETE FROM station_visits WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, stationVisitId)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteSimultaneousLinksForGroup(groupId: String) {
    val _sql: String = "DELETE FROM simultaneous_links WHERE simultaneousGroupId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, groupId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteSimultaneousLinksForObservation(observationId: String) {
    val _sql: String = "DELETE FROM simultaneous_links WHERE fromObservationId = ? OR toObservationId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observationId)
        _argIndex = 2
        _stmt.bindText(_argIndex, observationId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deletePlannedStation(id: String): Int {
    val _sql: String = "DELETE FROM planned_stations WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllPlannedStations() {
    val _sql: String = "DELETE FROM planned_stations"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllSimultaneousLinks() {
    val _sql: String = "DELETE FROM simultaneous_links"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllObservations() {
    val _sql: String = "DELETE FROM observations"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllStationVisits() {
    val _sql: String = "DELETE FROM station_visits"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllSurveyStations() {
    val _sql: String = "DELETE FROM survey_stations"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllFieldSurveyVisits() {
    val _sql: String = "DELETE FROM field_survey_visits"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllSurveyRounds() {
    val _sql: String = "DELETE FROM survey_rounds"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
