package be.npmiddenkust.athena.`data`

import androidx.room.RoomDatabaseConstructor

public actual object AthenaDatabaseConstructor : RoomDatabaseConstructor<AthenaDatabase> {
  actual override fun initialize(): AthenaDatabase = be.npmiddenkust.athena.`data`.AthenaDatabase_Impl()
}
