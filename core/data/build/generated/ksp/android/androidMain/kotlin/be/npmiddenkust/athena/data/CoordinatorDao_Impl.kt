package be.npmiddenkust.athena.`data`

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
public class CoordinatorDao_Impl(
  __db: RoomDatabase,
) : CoordinatorDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfCoordinatorSubmissionEntity:
      EntityInsertAdapter<CoordinatorSubmissionEntity>

  private val __insertAdapterOfCoordinatorObservationEntity:
      EntityInsertAdapter<CoordinatorObservationEntity>

  private val __insertAdapterOfCoordinatorStationVisitEntity:
      EntityInsertAdapter<CoordinatorStationVisitEntity>

  private val __insertAdapterOfCoordinatorSimultaneousLinkEntity:
      EntityInsertAdapter<CoordinatorSimultaneousLinkEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfCoordinatorSubmissionEntity = object : EntityInsertAdapter<CoordinatorSubmissionEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `coordinator_submissions` (`observerKey`,`dataSetId`,`observerName`,`observerEmail`,`observerPhone`,`municipality`,`exportScope`,`exportedAtMillis`,`importedAtMillis`,`sourceFileName`,`assignedUtmBlocksJson`,`countedUtmBlocksJson`,`observationCount`,`nullVisitCount`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: CoordinatorSubmissionEntity) {
        statement.bindText(1, entity.observerKey)
        statement.bindText(2, entity.dataSetId)
        statement.bindText(3, entity.observerName)
        statement.bindText(4, entity.observerEmail)
        statement.bindText(5, entity.observerPhone)
        statement.bindText(6, entity.municipality)
        statement.bindText(7, entity.exportScope)
        statement.bindLong(8, entity.exportedAtMillis)
        statement.bindLong(9, entity.importedAtMillis)
        statement.bindText(10, entity.sourceFileName)
        statement.bindText(11, entity.assignedUtmBlocksJson)
        statement.bindText(12, entity.countedUtmBlocksJson)
        statement.bindLong(13, entity.observationCount.toLong())
        statement.bindLong(14, entity.nullVisitCount.toLong())
      }
    }
    this.__insertAdapterOfCoordinatorObservationEntity = object : EntityInsertAdapter<CoordinatorObservationEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `coordinator_observations` (`id`,`observerKey`,`originalObservationId`,`observerName`,`surveyYear`,`surveyDate`,`roundNumber`,`observationCode`,`observationTime`,`observedAtMillis`,`species`,`individualCount`,`behaviorType`,`observationType`,`simultaneous`,`simultaneousGroupId`,`triggerPhase`,`responseLatencySeconds`,`hasCoordinates`,`latitude`,`longitude`,`hasObserverCoordinates`,`observerLatitude`,`observerLongitude`,`utmCode`,`utmQuadrant`,`stationUtmCode`,`headingDegrees`,`distanceMeters`,`hasDistance`,`directionAndDistance`,`temperatureC`,`precipitation`,`cloudCover`,`wind`,`windBeaufort`,`windSpeedMs`,`moonPhase`,`notes`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: CoordinatorObservationEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.observerKey)
        statement.bindText(3, entity.originalObservationId)
        statement.bindText(4, entity.observerName)
        statement.bindLong(5, entity.surveyYear.toLong())
        statement.bindText(6, entity.surveyDate)
        statement.bindLong(7, entity.roundNumber.toLong())
        statement.bindText(8, entity.observationCode)
        statement.bindText(9, entity.observationTime)
        statement.bindLong(10, entity.observedAtMillis)
        statement.bindText(11, entity.species)
        statement.bindLong(12, entity.individualCount.toLong())
        statement.bindText(13, entity.behaviorType)
        statement.bindText(14, entity.observationType)
        val _tmp: Int = if (entity.simultaneous) 1 else 0
        statement.bindLong(15, _tmp.toLong())
        statement.bindText(16, entity.simultaneousGroupId)
        statement.bindText(17, entity.triggerPhase)
        statement.bindLong(18, entity.responseLatencySeconds.toLong())
        val _tmp_1: Int = if (entity.hasCoordinates) 1 else 0
        statement.bindLong(19, _tmp_1.toLong())
        statement.bindDouble(20, entity.latitude)
        statement.bindDouble(21, entity.longitude)
        val _tmp_2: Int = if (entity.hasObserverCoordinates) 1 else 0
        statement.bindLong(22, _tmp_2.toLong())
        statement.bindDouble(23, entity.observerLatitude)
        statement.bindDouble(24, entity.observerLongitude)
        statement.bindText(25, entity.utmCode)
        statement.bindText(26, entity.utmQuadrant)
        statement.bindText(27, entity.stationUtmCode)
        statement.bindDouble(28, entity.headingDegrees)
        statement.bindDouble(29, entity.distanceMeters)
        val _tmp_3: Int = if (entity.hasDistance) 1 else 0
        statement.bindLong(30, _tmp_3.toLong())
        statement.bindText(31, entity.directionAndDistance)
        statement.bindText(32, entity.temperatureC)
        statement.bindText(33, entity.precipitation)
        statement.bindText(34, entity.cloudCover)
        statement.bindText(35, entity.wind)
        statement.bindLong(36, entity.windBeaufort.toLong())
        statement.bindDouble(37, entity.windSpeedMs)
        statement.bindText(38, entity.moonPhase)
        statement.bindText(39, entity.notes)
      }
    }
    this.__insertAdapterOfCoordinatorStationVisitEntity = object : EntityInsertAdapter<CoordinatorStationVisitEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `coordinator_station_visits` (`id`,`observerKey`,`originalVisitId`,`observerName`,`surveyYear`,`roundNumber`,`utmCode`,`quadrant`,`surveyDate`,`latitude`,`longitude`,`startedAtMillis`,`endedAtMillis`,`playbackDurationSeconds`,`outcome`,`temperatureC`,`precipitation`,`cloudCover`,`wind`,`windBeaufort`,`windSpeedMs`,`moonPhase`,`notes`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: CoordinatorStationVisitEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.observerKey)
        statement.bindText(3, entity.originalVisitId)
        statement.bindText(4, entity.observerName)
        statement.bindLong(5, entity.surveyYear.toLong())
        statement.bindLong(6, entity.roundNumber.toLong())
        statement.bindText(7, entity.utmCode)
        statement.bindText(8, entity.quadrant)
        statement.bindText(9, entity.surveyDate)
        statement.bindDouble(10, entity.latitude)
        statement.bindDouble(11, entity.longitude)
        statement.bindLong(12, entity.startedAtMillis)
        statement.bindLong(13, entity.endedAtMillis)
        statement.bindLong(14, entity.playbackDurationSeconds.toLong())
        statement.bindText(15, entity.outcome)
        statement.bindText(16, entity.temperatureC)
        statement.bindText(17, entity.precipitation)
        statement.bindText(18, entity.cloudCover)
        statement.bindText(19, entity.wind)
        statement.bindLong(20, entity.windBeaufort.toLong())
        statement.bindDouble(21, entity.windSpeedMs)
        statement.bindText(22, entity.moonPhase)
        statement.bindText(23, entity.notes)
      }
    }
    this.__insertAdapterOfCoordinatorSimultaneousLinkEntity = object : EntityInsertAdapter<CoordinatorSimultaneousLinkEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `coordinator_simultaneous_links` (`id`,`observerKey`,`originalLinkId`,`simultaneousGroupId`,`fromObservationId`,`toObservationId`,`fromLatitude`,`fromLongitude`,`toLatitude`,`toLongitude`,`distanceMeters`,`linkStyle`,`createdAtMillis`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: CoordinatorSimultaneousLinkEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.observerKey)
        statement.bindText(3, entity.originalLinkId)
        statement.bindText(4, entity.simultaneousGroupId)
        statement.bindText(5, entity.fromObservationId)
        statement.bindText(6, entity.toObservationId)
        statement.bindDouble(7, entity.fromLatitude)
        statement.bindDouble(8, entity.fromLongitude)
        statement.bindDouble(9, entity.toLatitude)
        statement.bindDouble(10, entity.toLongitude)
        statement.bindDouble(11, entity.distanceMeters)
        statement.bindText(12, entity.linkStyle)
        statement.bindLong(13, entity.createdAtMillis)
      }
    }
  }

  public override suspend fun upsertSubmission(submission: CoordinatorSubmissionEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfCoordinatorSubmissionEntity.insert(_connection, submission)
  }

  public override suspend fun upsertObservations(observations: List<CoordinatorObservationEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfCoordinatorObservationEntity.insert(_connection, observations)
  }

  public override suspend fun upsertStationVisits(visits: List<CoordinatorStationVisitEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfCoordinatorStationVisitEntity.insert(_connection, visits)
  }

  public override suspend fun upsertSimultaneousLinks(links: List<CoordinatorSimultaneousLinkEntity>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfCoordinatorSimultaneousLinkEntity.insert(_connection, links)
  }

  public override suspend fun getAllSubmissions(): List<CoordinatorSubmissionEntity> {
    val _sql: String = "SELECT * FROM coordinator_submissions ORDER BY importedAtMillis DESC, observerName ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfDataSetId: Int = getColumnIndexOrThrow(_stmt, "dataSetId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfObserverEmail: Int = getColumnIndexOrThrow(_stmt, "observerEmail")
        val _columnIndexOfObserverPhone: Int = getColumnIndexOrThrow(_stmt, "observerPhone")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfExportScope: Int = getColumnIndexOrThrow(_stmt, "exportScope")
        val _columnIndexOfExportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "exportedAtMillis")
        val _columnIndexOfImportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "importedAtMillis")
        val _columnIndexOfSourceFileName: Int = getColumnIndexOrThrow(_stmt, "sourceFileName")
        val _columnIndexOfAssignedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "assignedUtmBlocksJson")
        val _columnIndexOfCountedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "countedUtmBlocksJson")
        val _columnIndexOfObservationCount: Int = getColumnIndexOrThrow(_stmt, "observationCount")
        val _columnIndexOfNullVisitCount: Int = getColumnIndexOrThrow(_stmt, "nullVisitCount")
        val _result: MutableList<CoordinatorSubmissionEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorSubmissionEntity
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpDataSetId: String
          _tmpDataSetId = _stmt.getText(_columnIndexOfDataSetId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpObserverEmail: String
          _tmpObserverEmail = _stmt.getText(_columnIndexOfObserverEmail)
          val _tmpObserverPhone: String
          _tmpObserverPhone = _stmt.getText(_columnIndexOfObserverPhone)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpExportScope: String
          _tmpExportScope = _stmt.getText(_columnIndexOfExportScope)
          val _tmpExportedAtMillis: Long
          _tmpExportedAtMillis = _stmt.getLong(_columnIndexOfExportedAtMillis)
          val _tmpImportedAtMillis: Long
          _tmpImportedAtMillis = _stmt.getLong(_columnIndexOfImportedAtMillis)
          val _tmpSourceFileName: String
          _tmpSourceFileName = _stmt.getText(_columnIndexOfSourceFileName)
          val _tmpAssignedUtmBlocksJson: String
          _tmpAssignedUtmBlocksJson = _stmt.getText(_columnIndexOfAssignedUtmBlocksJson)
          val _tmpCountedUtmBlocksJson: String
          _tmpCountedUtmBlocksJson = _stmt.getText(_columnIndexOfCountedUtmBlocksJson)
          val _tmpObservationCount: Int
          _tmpObservationCount = _stmt.getLong(_columnIndexOfObservationCount).toInt()
          val _tmpNullVisitCount: Int
          _tmpNullVisitCount = _stmt.getLong(_columnIndexOfNullVisitCount).toInt()
          _item = CoordinatorSubmissionEntity(_tmpObserverKey,_tmpDataSetId,_tmpObserverName,_tmpObserverEmail,_tmpObserverPhone,_tmpMunicipality,_tmpExportScope,_tmpExportedAtMillis,_tmpImportedAtMillis,_tmpSourceFileName,_tmpAssignedUtmBlocksJson,_tmpCountedUtmBlocksJson,_tmpObservationCount,_tmpNullVisitCount)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllSubmissions(): Flow<List<CoordinatorSubmissionEntity>> {
    val _sql: String = "SELECT * FROM coordinator_submissions ORDER BY importedAtMillis DESC, observerName ASC"
    return createFlow(__db, false, arrayOf("coordinator_submissions")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfDataSetId: Int = getColumnIndexOrThrow(_stmt, "dataSetId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfObserverEmail: Int = getColumnIndexOrThrow(_stmt, "observerEmail")
        val _columnIndexOfObserverPhone: Int = getColumnIndexOrThrow(_stmt, "observerPhone")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfExportScope: Int = getColumnIndexOrThrow(_stmt, "exportScope")
        val _columnIndexOfExportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "exportedAtMillis")
        val _columnIndexOfImportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "importedAtMillis")
        val _columnIndexOfSourceFileName: Int = getColumnIndexOrThrow(_stmt, "sourceFileName")
        val _columnIndexOfAssignedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "assignedUtmBlocksJson")
        val _columnIndexOfCountedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "countedUtmBlocksJson")
        val _columnIndexOfObservationCount: Int = getColumnIndexOrThrow(_stmt, "observationCount")
        val _columnIndexOfNullVisitCount: Int = getColumnIndexOrThrow(_stmt, "nullVisitCount")
        val _result: MutableList<CoordinatorSubmissionEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorSubmissionEntity
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpDataSetId: String
          _tmpDataSetId = _stmt.getText(_columnIndexOfDataSetId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpObserverEmail: String
          _tmpObserverEmail = _stmt.getText(_columnIndexOfObserverEmail)
          val _tmpObserverPhone: String
          _tmpObserverPhone = _stmt.getText(_columnIndexOfObserverPhone)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpExportScope: String
          _tmpExportScope = _stmt.getText(_columnIndexOfExportScope)
          val _tmpExportedAtMillis: Long
          _tmpExportedAtMillis = _stmt.getLong(_columnIndexOfExportedAtMillis)
          val _tmpImportedAtMillis: Long
          _tmpImportedAtMillis = _stmt.getLong(_columnIndexOfImportedAtMillis)
          val _tmpSourceFileName: String
          _tmpSourceFileName = _stmt.getText(_columnIndexOfSourceFileName)
          val _tmpAssignedUtmBlocksJson: String
          _tmpAssignedUtmBlocksJson = _stmt.getText(_columnIndexOfAssignedUtmBlocksJson)
          val _tmpCountedUtmBlocksJson: String
          _tmpCountedUtmBlocksJson = _stmt.getText(_columnIndexOfCountedUtmBlocksJson)
          val _tmpObservationCount: Int
          _tmpObservationCount = _stmt.getLong(_columnIndexOfObservationCount).toInt()
          val _tmpNullVisitCount: Int
          _tmpNullVisitCount = _stmt.getLong(_columnIndexOfNullVisitCount).toInt()
          _item = CoordinatorSubmissionEntity(_tmpObserverKey,_tmpDataSetId,_tmpObserverName,_tmpObserverEmail,_tmpObserverPhone,_tmpMunicipality,_tmpExportScope,_tmpExportedAtMillis,_tmpImportedAtMillis,_tmpSourceFileName,_tmpAssignedUtmBlocksJson,_tmpCountedUtmBlocksJson,_tmpObservationCount,_tmpNullVisitCount)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findSubmissionByKey(observerKey: String): CoordinatorSubmissionEntity? {
    val _sql: String = "SELECT * FROM coordinator_submissions WHERE observerKey = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfDataSetId: Int = getColumnIndexOrThrow(_stmt, "dataSetId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfObserverEmail: Int = getColumnIndexOrThrow(_stmt, "observerEmail")
        val _columnIndexOfObserverPhone: Int = getColumnIndexOrThrow(_stmt, "observerPhone")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfExportScope: Int = getColumnIndexOrThrow(_stmt, "exportScope")
        val _columnIndexOfExportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "exportedAtMillis")
        val _columnIndexOfImportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "importedAtMillis")
        val _columnIndexOfSourceFileName: Int = getColumnIndexOrThrow(_stmt, "sourceFileName")
        val _columnIndexOfAssignedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "assignedUtmBlocksJson")
        val _columnIndexOfCountedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "countedUtmBlocksJson")
        val _columnIndexOfObservationCount: Int = getColumnIndexOrThrow(_stmt, "observationCount")
        val _columnIndexOfNullVisitCount: Int = getColumnIndexOrThrow(_stmt, "nullVisitCount")
        val _result: CoordinatorSubmissionEntity?
        if (_stmt.step()) {
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpDataSetId: String
          _tmpDataSetId = _stmt.getText(_columnIndexOfDataSetId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpObserverEmail: String
          _tmpObserverEmail = _stmt.getText(_columnIndexOfObserverEmail)
          val _tmpObserverPhone: String
          _tmpObserverPhone = _stmt.getText(_columnIndexOfObserverPhone)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpExportScope: String
          _tmpExportScope = _stmt.getText(_columnIndexOfExportScope)
          val _tmpExportedAtMillis: Long
          _tmpExportedAtMillis = _stmt.getLong(_columnIndexOfExportedAtMillis)
          val _tmpImportedAtMillis: Long
          _tmpImportedAtMillis = _stmt.getLong(_columnIndexOfImportedAtMillis)
          val _tmpSourceFileName: String
          _tmpSourceFileName = _stmt.getText(_columnIndexOfSourceFileName)
          val _tmpAssignedUtmBlocksJson: String
          _tmpAssignedUtmBlocksJson = _stmt.getText(_columnIndexOfAssignedUtmBlocksJson)
          val _tmpCountedUtmBlocksJson: String
          _tmpCountedUtmBlocksJson = _stmt.getText(_columnIndexOfCountedUtmBlocksJson)
          val _tmpObservationCount: Int
          _tmpObservationCount = _stmt.getLong(_columnIndexOfObservationCount).toInt()
          val _tmpNullVisitCount: Int
          _tmpNullVisitCount = _stmt.getLong(_columnIndexOfNullVisitCount).toInt()
          _result = CoordinatorSubmissionEntity(_tmpObserverKey,_tmpDataSetId,_tmpObserverName,_tmpObserverEmail,_tmpObserverPhone,_tmpMunicipality,_tmpExportScope,_tmpExportedAtMillis,_tmpImportedAtMillis,_tmpSourceFileName,_tmpAssignedUtmBlocksJson,_tmpCountedUtmBlocksJson,_tmpObservationCount,_tmpNullVisitCount)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun findSubmissionByDataSetId(dataSetId: String): CoordinatorSubmissionEntity? {
    val _sql: String = "SELECT * FROM coordinator_submissions WHERE dataSetId = ? AND dataSetId != '' LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, dataSetId)
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfDataSetId: Int = getColumnIndexOrThrow(_stmt, "dataSetId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfObserverEmail: Int = getColumnIndexOrThrow(_stmt, "observerEmail")
        val _columnIndexOfObserverPhone: Int = getColumnIndexOrThrow(_stmt, "observerPhone")
        val _columnIndexOfMunicipality: Int = getColumnIndexOrThrow(_stmt, "municipality")
        val _columnIndexOfExportScope: Int = getColumnIndexOrThrow(_stmt, "exportScope")
        val _columnIndexOfExportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "exportedAtMillis")
        val _columnIndexOfImportedAtMillis: Int = getColumnIndexOrThrow(_stmt, "importedAtMillis")
        val _columnIndexOfSourceFileName: Int = getColumnIndexOrThrow(_stmt, "sourceFileName")
        val _columnIndexOfAssignedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "assignedUtmBlocksJson")
        val _columnIndexOfCountedUtmBlocksJson: Int = getColumnIndexOrThrow(_stmt, "countedUtmBlocksJson")
        val _columnIndexOfObservationCount: Int = getColumnIndexOrThrow(_stmt, "observationCount")
        val _columnIndexOfNullVisitCount: Int = getColumnIndexOrThrow(_stmt, "nullVisitCount")
        val _result: CoordinatorSubmissionEntity?
        if (_stmt.step()) {
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpDataSetId: String
          _tmpDataSetId = _stmt.getText(_columnIndexOfDataSetId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpObserverEmail: String
          _tmpObserverEmail = _stmt.getText(_columnIndexOfObserverEmail)
          val _tmpObserverPhone: String
          _tmpObserverPhone = _stmt.getText(_columnIndexOfObserverPhone)
          val _tmpMunicipality: String
          _tmpMunicipality = _stmt.getText(_columnIndexOfMunicipality)
          val _tmpExportScope: String
          _tmpExportScope = _stmt.getText(_columnIndexOfExportScope)
          val _tmpExportedAtMillis: Long
          _tmpExportedAtMillis = _stmt.getLong(_columnIndexOfExportedAtMillis)
          val _tmpImportedAtMillis: Long
          _tmpImportedAtMillis = _stmt.getLong(_columnIndexOfImportedAtMillis)
          val _tmpSourceFileName: String
          _tmpSourceFileName = _stmt.getText(_columnIndexOfSourceFileName)
          val _tmpAssignedUtmBlocksJson: String
          _tmpAssignedUtmBlocksJson = _stmt.getText(_columnIndexOfAssignedUtmBlocksJson)
          val _tmpCountedUtmBlocksJson: String
          _tmpCountedUtmBlocksJson = _stmt.getText(_columnIndexOfCountedUtmBlocksJson)
          val _tmpObservationCount: Int
          _tmpObservationCount = _stmt.getLong(_columnIndexOfObservationCount).toInt()
          val _tmpNullVisitCount: Int
          _tmpNullVisitCount = _stmt.getLong(_columnIndexOfNullVisitCount).toInt()
          _result = CoordinatorSubmissionEntity(_tmpObserverKey,_tmpDataSetId,_tmpObserverName,_tmpObserverEmail,_tmpObserverPhone,_tmpMunicipality,_tmpExportScope,_tmpExportedAtMillis,_tmpImportedAtMillis,_tmpSourceFileName,_tmpAssignedUtmBlocksJson,_tmpCountedUtmBlocksJson,_tmpObservationCount,_tmpNullVisitCount)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAllCoordinatorObservations(): List<CoordinatorObservationEntity> {
    val _sql: String = "SELECT * FROM coordinator_observations ORDER BY surveyDate, observationTime, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalObservationId: Int = getColumnIndexOrThrow(_stmt, "originalObservationId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _result: MutableList<CoordinatorObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalObservationId: String
          _tmpOriginalObservationId = _stmt.getText(_columnIndexOfOriginalObservationId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpHasCoordinates: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_1 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_2 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHasDistance: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_3 != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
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
          _item = CoordinatorObservationEntity(_tmpId,_tmpObserverKey,_tmpOriginalObservationId,_tmpObserverName,_tmpSurveyYear,_tmpSurveyDate,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservedAtMillis,_tmpSpecies,_tmpIndividualCount,_tmpBehaviorType,_tmpObservationType,_tmpSimultaneous,_tmpSimultaneousGroupId,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpStationUtmCode,_tmpHeadingDegrees,_tmpDistanceMeters,_tmpHasDistance,_tmpDirectionAndDistance,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllCoordinatorObservations(): Flow<List<CoordinatorObservationEntity>> {
    val _sql: String = "SELECT * FROM coordinator_observations ORDER BY surveyDate, observationTime, id"
    return createFlow(__db, false, arrayOf("coordinator_observations")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalObservationId: Int = getColumnIndexOrThrow(_stmt, "originalObservationId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _result: MutableList<CoordinatorObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalObservationId: String
          _tmpOriginalObservationId = _stmt.getText(_columnIndexOfOriginalObservationId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpHasCoordinates: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_1 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_2 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHasDistance: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_3 != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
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
          _item = CoordinatorObservationEntity(_tmpId,_tmpObserverKey,_tmpOriginalObservationId,_tmpObserverName,_tmpSurveyYear,_tmpSurveyDate,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservedAtMillis,_tmpSpecies,_tmpIndividualCount,_tmpBehaviorType,_tmpObservationType,_tmpSimultaneous,_tmpSimultaneousGroupId,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpStationUtmCode,_tmpHeadingDegrees,_tmpDistanceMeters,_tmpHasDistance,_tmpDirectionAndDistance,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getObservationsForObserver(observerKey: String): List<CoordinatorObservationEntity> {
    val _sql: String = "SELECT * FROM coordinator_observations WHERE observerKey = ? ORDER BY surveyDate, observationTime, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalObservationId: Int = getColumnIndexOrThrow(_stmt, "originalObservationId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
        val _columnIndexOfSurveyYear: Int = getColumnIndexOrThrow(_stmt, "surveyYear")
        val _columnIndexOfSurveyDate: Int = getColumnIndexOrThrow(_stmt, "surveyDate")
        val _columnIndexOfRoundNumber: Int = getColumnIndexOrThrow(_stmt, "roundNumber")
        val _columnIndexOfObservationCode: Int = getColumnIndexOrThrow(_stmt, "observationCode")
        val _columnIndexOfObservationTime: Int = getColumnIndexOrThrow(_stmt, "observationTime")
        val _columnIndexOfObservedAtMillis: Int = getColumnIndexOrThrow(_stmt, "observedAtMillis")
        val _columnIndexOfSpecies: Int = getColumnIndexOrThrow(_stmt, "species")
        val _columnIndexOfIndividualCount: Int = getColumnIndexOrThrow(_stmt, "individualCount")
        val _columnIndexOfBehaviorType: Int = getColumnIndexOrThrow(_stmt, "behaviorType")
        val _columnIndexOfObservationType: Int = getColumnIndexOrThrow(_stmt, "observationType")
        val _columnIndexOfSimultaneous: Int = getColumnIndexOrThrow(_stmt, "simultaneous")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfTriggerPhase: Int = getColumnIndexOrThrow(_stmt, "triggerPhase")
        val _columnIndexOfResponseLatencySeconds: Int = getColumnIndexOrThrow(_stmt, "responseLatencySeconds")
        val _columnIndexOfHasCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasCoordinates")
        val _columnIndexOfLatitude: Int = getColumnIndexOrThrow(_stmt, "latitude")
        val _columnIndexOfLongitude: Int = getColumnIndexOrThrow(_stmt, "longitude")
        val _columnIndexOfHasObserverCoordinates: Int = getColumnIndexOrThrow(_stmt, "hasObserverCoordinates")
        val _columnIndexOfObserverLatitude: Int = getColumnIndexOrThrow(_stmt, "observerLatitude")
        val _columnIndexOfObserverLongitude: Int = getColumnIndexOrThrow(_stmt, "observerLongitude")
        val _columnIndexOfUtmCode: Int = getColumnIndexOrThrow(_stmt, "utmCode")
        val _columnIndexOfUtmQuadrant: Int = getColumnIndexOrThrow(_stmt, "utmQuadrant")
        val _columnIndexOfStationUtmCode: Int = getColumnIndexOrThrow(_stmt, "stationUtmCode")
        val _columnIndexOfHeadingDegrees: Int = getColumnIndexOrThrow(_stmt, "headingDegrees")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfHasDistance: Int = getColumnIndexOrThrow(_stmt, "hasDistance")
        val _columnIndexOfDirectionAndDistance: Int = getColumnIndexOrThrow(_stmt, "directionAndDistance")
        val _columnIndexOfTemperatureC: Int = getColumnIndexOrThrow(_stmt, "temperatureC")
        val _columnIndexOfPrecipitation: Int = getColumnIndexOrThrow(_stmt, "precipitation")
        val _columnIndexOfCloudCover: Int = getColumnIndexOrThrow(_stmt, "cloudCover")
        val _columnIndexOfWind: Int = getColumnIndexOrThrow(_stmt, "wind")
        val _columnIndexOfWindBeaufort: Int = getColumnIndexOrThrow(_stmt, "windBeaufort")
        val _columnIndexOfWindSpeedMs: Int = getColumnIndexOrThrow(_stmt, "windSpeedMs")
        val _columnIndexOfMoonPhase: Int = getColumnIndexOrThrow(_stmt, "moonPhase")
        val _columnIndexOfNotes: Int = getColumnIndexOrThrow(_stmt, "notes")
        val _result: MutableList<CoordinatorObservationEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorObservationEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalObservationId: String
          _tmpOriginalObservationId = _stmt.getText(_columnIndexOfOriginalObservationId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
          val _tmpSurveyYear: Int
          _tmpSurveyYear = _stmt.getLong(_columnIndexOfSurveyYear).toInt()
          val _tmpSurveyDate: String
          _tmpSurveyDate = _stmt.getText(_columnIndexOfSurveyDate)
          val _tmpRoundNumber: Int
          _tmpRoundNumber = _stmt.getLong(_columnIndexOfRoundNumber).toInt()
          val _tmpObservationCode: String
          _tmpObservationCode = _stmt.getText(_columnIndexOfObservationCode)
          val _tmpObservationTime: String
          _tmpObservationTime = _stmt.getText(_columnIndexOfObservationTime)
          val _tmpObservedAtMillis: Long
          _tmpObservedAtMillis = _stmt.getLong(_columnIndexOfObservedAtMillis)
          val _tmpSpecies: String
          _tmpSpecies = _stmt.getText(_columnIndexOfSpecies)
          val _tmpIndividualCount: Int
          _tmpIndividualCount = _stmt.getLong(_columnIndexOfIndividualCount).toInt()
          val _tmpBehaviorType: String
          _tmpBehaviorType = _stmt.getText(_columnIndexOfBehaviorType)
          val _tmpObservationType: String
          _tmpObservationType = _stmt.getText(_columnIndexOfObservationType)
          val _tmpSimultaneous: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfSimultaneous).toInt()
          _tmpSimultaneous = _tmp != 0
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
          val _tmpTriggerPhase: String
          _tmpTriggerPhase = _stmt.getText(_columnIndexOfTriggerPhase)
          val _tmpResponseLatencySeconds: Int
          _tmpResponseLatencySeconds = _stmt.getLong(_columnIndexOfResponseLatencySeconds).toInt()
          val _tmpHasCoordinates: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfHasCoordinates).toInt()
          _tmpHasCoordinates = _tmp_1 != 0
          val _tmpLatitude: Double
          _tmpLatitude = _stmt.getDouble(_columnIndexOfLatitude)
          val _tmpLongitude: Double
          _tmpLongitude = _stmt.getDouble(_columnIndexOfLongitude)
          val _tmpHasObserverCoordinates: Boolean
          val _tmp_2: Int
          _tmp_2 = _stmt.getLong(_columnIndexOfHasObserverCoordinates).toInt()
          _tmpHasObserverCoordinates = _tmp_2 != 0
          val _tmpObserverLatitude: Double
          _tmpObserverLatitude = _stmt.getDouble(_columnIndexOfObserverLatitude)
          val _tmpObserverLongitude: Double
          _tmpObserverLongitude = _stmt.getDouble(_columnIndexOfObserverLongitude)
          val _tmpUtmCode: String
          _tmpUtmCode = _stmt.getText(_columnIndexOfUtmCode)
          val _tmpUtmQuadrant: String
          _tmpUtmQuadrant = _stmt.getText(_columnIndexOfUtmQuadrant)
          val _tmpStationUtmCode: String
          _tmpStationUtmCode = _stmt.getText(_columnIndexOfStationUtmCode)
          val _tmpHeadingDegrees: Double
          _tmpHeadingDegrees = _stmt.getDouble(_columnIndexOfHeadingDegrees)
          val _tmpDistanceMeters: Double
          _tmpDistanceMeters = _stmt.getDouble(_columnIndexOfDistanceMeters)
          val _tmpHasDistance: Boolean
          val _tmp_3: Int
          _tmp_3 = _stmt.getLong(_columnIndexOfHasDistance).toInt()
          _tmpHasDistance = _tmp_3 != 0
          val _tmpDirectionAndDistance: String
          _tmpDirectionAndDistance = _stmt.getText(_columnIndexOfDirectionAndDistance)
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
          _item = CoordinatorObservationEntity(_tmpId,_tmpObserverKey,_tmpOriginalObservationId,_tmpObserverName,_tmpSurveyYear,_tmpSurveyDate,_tmpRoundNumber,_tmpObservationCode,_tmpObservationTime,_tmpObservedAtMillis,_tmpSpecies,_tmpIndividualCount,_tmpBehaviorType,_tmpObservationType,_tmpSimultaneous,_tmpSimultaneousGroupId,_tmpTriggerPhase,_tmpResponseLatencySeconds,_tmpHasCoordinates,_tmpLatitude,_tmpLongitude,_tmpHasObserverCoordinates,_tmpObserverLatitude,_tmpObserverLongitude,_tmpUtmCode,_tmpUtmQuadrant,_tmpStationUtmCode,_tmpHeadingDegrees,_tmpDistanceMeters,_tmpHasDistance,_tmpDirectionAndDistance,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun countObservationsForObserver(observerKey: String): Int {
    val _sql: String = "SELECT COUNT(*) FROM coordinator_observations WHERE observerKey = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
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

  public override suspend fun getAllCoordinatorStationVisits(): List<CoordinatorStationVisitEntity> {
    val _sql: String = "SELECT * FROM coordinator_station_visits ORDER BY surveyYear, surveyDate, startedAtMillis, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalVisitId: Int = getColumnIndexOrThrow(_stmt, "originalVisitId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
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
        val _result: MutableList<CoordinatorStationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorStationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalVisitId: String
          _tmpOriginalVisitId = _stmt.getText(_columnIndexOfOriginalVisitId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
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
          _item = CoordinatorStationVisitEntity(_tmpId,_tmpObserverKey,_tmpOriginalVisitId,_tmpObserverName,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllCoordinatorStationVisits(): Flow<List<CoordinatorStationVisitEntity>> {
    val _sql: String = "SELECT * FROM coordinator_station_visits ORDER BY surveyYear, surveyDate, startedAtMillis, id"
    return createFlow(__db, false, arrayOf("coordinator_station_visits")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalVisitId: Int = getColumnIndexOrThrow(_stmt, "originalVisitId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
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
        val _result: MutableList<CoordinatorStationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorStationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalVisitId: String
          _tmpOriginalVisitId = _stmt.getText(_columnIndexOfOriginalVisitId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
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
          _item = CoordinatorStationVisitEntity(_tmpId,_tmpObserverKey,_tmpOriginalVisitId,_tmpObserverName,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getStationVisitsForObserver(observerKey: String): List<CoordinatorStationVisitEntity> {
    val _sql: String = "SELECT * FROM coordinator_station_visits WHERE observerKey = ? ORDER BY surveyYear, surveyDate, startedAtMillis, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalVisitId: Int = getColumnIndexOrThrow(_stmt, "originalVisitId")
        val _columnIndexOfObserverName: Int = getColumnIndexOrThrow(_stmt, "observerName")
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
        val _result: MutableList<CoordinatorStationVisitEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorStationVisitEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalVisitId: String
          _tmpOriginalVisitId = _stmt.getText(_columnIndexOfOriginalVisitId)
          val _tmpObserverName: String
          _tmpObserverName = _stmt.getText(_columnIndexOfObserverName)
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
          _item = CoordinatorStationVisitEntity(_tmpId,_tmpObserverKey,_tmpOriginalVisitId,_tmpObserverName,_tmpSurveyYear,_tmpRoundNumber,_tmpUtmCode,_tmpQuadrant,_tmpSurveyDate,_tmpLatitude,_tmpLongitude,_tmpStartedAtMillis,_tmpEndedAtMillis,_tmpPlaybackDurationSeconds,_tmpOutcome,_tmpTemperatureC,_tmpPrecipitation,_tmpCloudCover,_tmpWind,_tmpWindBeaufort,_tmpWindSpeedMs,_tmpMoonPhase,_tmpNotes)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun countStationVisitsForObserver(observerKey: String): Int {
    val _sql: String = "SELECT COUNT(*) FROM coordinator_station_visits WHERE observerKey = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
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

  public override suspend fun getAllCoordinatorSimultaneousLinks(): List<CoordinatorSimultaneousLinkEntity> {
    val _sql: String = "SELECT * FROM coordinator_simultaneous_links ORDER BY observerKey, simultaneousGroupId, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalLinkId: Int = getColumnIndexOrThrow(_stmt, "originalLinkId")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<CoordinatorSimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorSimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalLinkId: String
          _tmpOriginalLinkId = _stmt.getText(_columnIndexOfOriginalLinkId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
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
          _item = CoordinatorSimultaneousLinkEntity(_tmpId,_tmpObserverKey,_tmpOriginalLinkId,_tmpSimultaneousGroupId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeAllCoordinatorSimultaneousLinks(): Flow<List<CoordinatorSimultaneousLinkEntity>> {
    val _sql: String = "SELECT * FROM coordinator_simultaneous_links ORDER BY observerKey, simultaneousGroupId, id"
    return createFlow(__db, false, arrayOf("coordinator_simultaneous_links")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalLinkId: Int = getColumnIndexOrThrow(_stmt, "originalLinkId")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<CoordinatorSimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorSimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalLinkId: String
          _tmpOriginalLinkId = _stmt.getText(_columnIndexOfOriginalLinkId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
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
          _item = CoordinatorSimultaneousLinkEntity(_tmpId,_tmpObserverKey,_tmpOriginalLinkId,_tmpSimultaneousGroupId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getSimultaneousLinksForObserver(observerKey: String): List<CoordinatorSimultaneousLinkEntity> {
    val _sql: String = "SELECT * FROM coordinator_simultaneous_links WHERE observerKey = ? ORDER BY simultaneousGroupId, id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfObserverKey: Int = getColumnIndexOrThrow(_stmt, "observerKey")
        val _columnIndexOfOriginalLinkId: Int = getColumnIndexOrThrow(_stmt, "originalLinkId")
        val _columnIndexOfSimultaneousGroupId: Int = getColumnIndexOrThrow(_stmt, "simultaneousGroupId")
        val _columnIndexOfFromObservationId: Int = getColumnIndexOrThrow(_stmt, "fromObservationId")
        val _columnIndexOfToObservationId: Int = getColumnIndexOrThrow(_stmt, "toObservationId")
        val _columnIndexOfFromLatitude: Int = getColumnIndexOrThrow(_stmt, "fromLatitude")
        val _columnIndexOfFromLongitude: Int = getColumnIndexOrThrow(_stmt, "fromLongitude")
        val _columnIndexOfToLatitude: Int = getColumnIndexOrThrow(_stmt, "toLatitude")
        val _columnIndexOfToLongitude: Int = getColumnIndexOrThrow(_stmt, "toLongitude")
        val _columnIndexOfDistanceMeters: Int = getColumnIndexOrThrow(_stmt, "distanceMeters")
        val _columnIndexOfLinkStyle: Int = getColumnIndexOrThrow(_stmt, "linkStyle")
        val _columnIndexOfCreatedAtMillis: Int = getColumnIndexOrThrow(_stmt, "createdAtMillis")
        val _result: MutableList<CoordinatorSimultaneousLinkEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoordinatorSimultaneousLinkEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpObserverKey: String
          _tmpObserverKey = _stmt.getText(_columnIndexOfObserverKey)
          val _tmpOriginalLinkId: String
          _tmpOriginalLinkId = _stmt.getText(_columnIndexOfOriginalLinkId)
          val _tmpSimultaneousGroupId: String
          _tmpSimultaneousGroupId = _stmt.getText(_columnIndexOfSimultaneousGroupId)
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
          _item = CoordinatorSimultaneousLinkEntity(_tmpId,_tmpObserverKey,_tmpOriginalLinkId,_tmpSimultaneousGroupId,_tmpFromObservationId,_tmpToObservationId,_tmpFromLatitude,_tmpFromLongitude,_tmpToLatitude,_tmpToLongitude,_tmpDistanceMeters,_tmpLinkStyle,_tmpCreatedAtMillis)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun countSimultaneousLinksForObserver(observerKey: String): Int {
    val _sql: String = "SELECT COUNT(*) FROM coordinator_simultaneous_links WHERE observerKey = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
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

  public override suspend fun deleteSubmissionByKey(observerKey: String): Int {
    val _sql: String = "DELETE FROM coordinator_submissions WHERE observerKey = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteSimultaneousLinksForObserverGroup(observerKey: String, groupId: String) {
    val _sql: String = "DELETE FROM coordinator_simultaneous_links WHERE observerKey = ? AND simultaneousGroupId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, observerKey)
        _argIndex = 2
        _stmt.bindText(_argIndex, groupId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllSimultaneousLinks() {
    val _sql: String = "DELETE FROM coordinator_simultaneous_links"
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
    val _sql: String = "DELETE FROM coordinator_observations"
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
    val _sql: String = "DELETE FROM coordinator_station_visits"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteAllSubmissions() {
    val _sql: String = "DELETE FROM coordinator_submissions"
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
