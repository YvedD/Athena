package be.npmiddenkust.athena.data

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

actual class AthenaDatabaseFactory {
    actual fun createBuilder(): RoomDatabase.Builder<AthenaDatabase> {
        val dbFilePath = appSupportDirectory() + "/" + ATHENA_DATABASE_NAME
        return Room.databaseBuilder<AthenaDatabase>(
            name = dbFilePath,
        )
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun appSupportDirectory(): String {
        val fileManager = NSFileManager.defaultManager
        val dirUrl = fileManager.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
        val path = requireNotNull(dirUrl?.path) {
            "Kon iOS Application Support-map niet bepalen voor AthenaDatabase."
        }
        if (!fileManager.fileExistsAtPath(path)) {
            fileManager.createDirectoryAtPath(
                path = path,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        return path
    }
}
