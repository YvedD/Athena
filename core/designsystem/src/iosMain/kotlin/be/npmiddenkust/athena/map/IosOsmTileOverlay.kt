package be.npmiddenkust.athena.map

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDirectoryEnumerationSkipsHiddenFiles
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLCache
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/**
 * Lokale schijfcache voor kaarttegels in `NSCachesDirectory/athena_map_tiles/`.
 * Gebruikt door [IosMapRuntimeBridge] (MapLibre Compose op iOS).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosLocalTileCache(
    private val cacheFolderName: String = DEFAULT_CACHE_FOLDER_NAME,
) {
    private val fileManager: NSFileManager = NSFileManager.defaultManager

    fun cacheRootPath(): String? {
        val cachesUrl = fileManager.URLForDirectory(
            directory = NSCachesDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
        val base = cachesUrl?.path ?: return null
        val root = "$base/$cacheFolderName"
        if (!fileManager.fileExistsAtPath(root)) {
            fileManager.createDirectoryAtPath(
                path = root,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        return root
    }

    fun hasCachedTileByUrl(url: String): Boolean {
        val path = urlCacheFilePath(url) ?: return false
        return fileManager.fileExistsAtPath(path)
    }

    fun readCachedTileByUrl(url: String): ByteArray? {
        val path = urlCacheFilePath(url) ?: return null
        if (!fileManager.fileExistsAtPath(path)) return null
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        return data.toByteArray()
    }

    fun writeCachedTileByUrl(url: String, bytes: ByteArray): Boolean {
        val path = urlCacheFilePath(url) ?: return false
        val parentDir = path.substringBeforeLast('/')
        if (!fileManager.fileExistsAtPath(parentDir)) {
            fileManager.createDirectoryAtPath(
                path = parentDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        val nsData = bytes.toNSData()
        return nsData.writeToFile(path = path, atomically = true)
    }

    fun clearCache(): Boolean {
        NSURLCache.sharedURLCache.removeAllCachedResponses()
        val root = cacheRootPath() ?: return false
        if (!fileManager.fileExistsAtPath(root)) return true
        val removed = fileManager.removeItemAtPath(root, error = null)
        fileManager.createDirectoryAtPath(
            path = root,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        return removed
    }

    fun cacheSizeBytes(): Long {
        val root = cacheRootPath() ?: return 0L
        val rootUrl = NSURL.fileURLWithPath(root)
        val enumerator = fileManager.enumeratorAtURL(
            url = rootUrl,
            includingPropertiesForKeys = listOf(NSFileSize),
            options = NSDirectoryEnumerationSkipsHiddenFiles,
            errorHandler = null,
        ) ?: return 0L

        var total = 0L
        while (true) {
            val next = enumerator.nextObject() ?: break
            val url = next as? NSURL ?: continue
            val path = url.path ?: continue
            val attrs = fileManager.attributesOfItemAtPath(path, error = null)
            val size = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
            total += size
        }
        return total
    }

    private fun urlCacheFilePath(url: String): String? {
        val root = cacheRootPath() ?: return null
        val sanitized = url
            .removePrefix("https://")
            .removePrefix("http://")
            .replace(Regex("[^A-Za-z0-9._/-]"), "_")
        return "$root/url_cache/$sanitized"
    }

    companion object {
        const val DEFAULT_CACHE_FOLDER_NAME: String = "athena_map_tiles"
        const val ATHENA_USER_AGENT: String = "Athena-Steenuil/iOS (Natuurpunt Middenkust)"
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val bytes = ByteArray(size)
    val src = this.bytes ?: return ByteArray(0)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), src, length)
    }
    return bytes
}
