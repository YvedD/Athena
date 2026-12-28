package be.npmiddenkust.athena.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

actual class AthenaDatabaseFactory(private val context: Context) {
    actual fun createBuilder(): RoomDatabase.Builder<AthenaDatabase> {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(ATHENA_DATABASE_NAME)
        return Room.databaseBuilder<AthenaDatabase>(
            context = appContext,
            name = dbFile.absolutePath,
        )
    }
}
