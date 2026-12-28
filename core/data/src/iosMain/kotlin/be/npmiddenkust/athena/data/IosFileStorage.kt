package be.npmiddenkust.athena.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/**
 * Basis iOS-implementatie van [AthenaFileStorage] onder `Documents/Athena/{sounds,maps,...}`.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosFileStorage : AthenaFileStorage {

    private val fileManager: NSFileManager = NSFileManager.defaultManager

    private fun rootPath(): String? {
        val docsUrl = fileManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null
        )
        val docsPath = docsUrl?.path ?: return null
        return "$docsPath/$rootName"
    }

    private fun folderPath(folder: String): String? {
        require(folder in subFolders) { "Onbekende map: $folder" }
        val root = rootPath() ?: return null
        return "$root/$folder"
    }

    override suspend fun isStorageReady(): Boolean = ensureStructure()

    override suspend fun ensureStructure(): Boolean = withContext(Dispatchers.IO) {
        val root = rootPath() ?: return@withContext false
        fileManager.createDirectoryAtPath(
            path = root,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
        subFolders.all { name ->
            fileManager.createDirectoryAtPath(
                path = "$root/$name",
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }
    }

    override suspend fun listFiles(folder: String): List<StoredFileInfo> = withContext(Dispatchers.IO) {
        val dirPath = folderPath(folder) ?: return@withContext emptyList()
        val entries = fileManager.contentsOfDirectoryAtPath(dirPath, error = null) ?: return@withContext emptyList()
        entries.mapNotNull { entry ->
            val name = entry as? String ?: return@mapNotNull null
            val fullPath = "$dirPath/$name"
            val attrs = fileManager.attributesOfItemAtPath(fullPath, error = null)
            val size = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
            val modDate = attrs?.get(NSFileModificationDate) as? NSDate
            val modMillis = modDate?.let { (it.timeIntervalSince1970 * 1000.0).toLong() } ?: 0L
            StoredFileInfo(
                id = fullPath,
                name = name,
                sizeBytes = size,
                lastModifiedMillis = modMillis
            )
        }.sortedByDescending { it.lastModifiedMillis }
    }

    override suspend fun readText(folder: String, fileName: String): String? = withContext(Dispatchers.IO) {
        val dirPath = folderPath(folder) ?: return@withContext null
        val fullPath = "$dirPath/$fileName"
        if (!fileManager.fileExistsAtPath(fullPath)) return@withContext null
        NSString.stringWithContentsOfFile(
            path = fullPath,
            encoding = NSUTF8StringEncoding,
            error = null
        )
    }

    override suspend fun writeText(
        folder: String,
        fileName: String,
        content: String,
        mimeType: String,
        atomic: Boolean
    ): String? = withContext(Dispatchers.IO) {
        ensureStructure()
        val dirPath = folderPath(folder) ?: return@withContext null
        val fullPath = "$dirPath/$fileName"
        val nsString = NSString.create(string = content)
        val ok = nsString.writeToFile(
            path = fullPath,
            atomically = atomic,
            encoding = NSUTF8StringEncoding,
            error = null
        )
        if (ok) "Documents/$rootName/$folder/$fileName" else null
    }

    override suspend fun deleteFile(folder: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        val dirPath = folderPath(folder) ?: return@withContext false
        val fullPath = "$dirPath/$fileName"
        if (!fileManager.fileExistsAtPath(fullPath)) return@withContext false
        fileManager.removeItemAtPath(fullPath, error = null)
    }

    override suspend fun exists(folder: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        val dirPath = folderPath(folder) ?: return@withContext false
        fileManager.fileExistsAtPath("$dirPath/$fileName")
    }

    override fun currentStorageToken(): String? = rootPath()
}
