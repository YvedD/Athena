package be.npmiddenkust.athena.data

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

const val ATHENA_DATABASE_NAME: String = "athena-surveys.db"

expect class AthenaDatabaseFactory {
    fun createBuilder(): RoomDatabase.Builder<AthenaDatabase>
}

fun AthenaDatabaseFactory.buildDatabase(): AthenaDatabase =
    createBuilder()
        .addMigrations(*AthenaMigrations.all)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
