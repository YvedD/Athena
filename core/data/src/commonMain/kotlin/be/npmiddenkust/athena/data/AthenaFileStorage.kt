package be.npmiddenkust.athena.data

data class StoredFileInfo(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

/**
 * Platformonafhankelijke bestandsopslag voor Athena.
 * Android gebruikt SAF (Documents/Athena/{sounds,maps,...}), iOS gebruikt Documents/Athena.
 */
interface AthenaFileStorage {
    val rootName: String
        get() = ROOT_NAME

    val subFolders: List<String>
        get() = SUB_FOLDERS

    suspend fun isStorageReady(): Boolean
    suspend fun ensureStructure(): Boolean
    suspend fun listFiles(folder: String): List<StoredFileInfo>
    suspend fun readText(folder: String, fileName: String): String?
    suspend fun writeText(
        folder: String,
        fileName: String,
        content: String,
        mimeType: String = "application/json",
        atomic: Boolean = false
    ): String?

    suspend fun deleteFile(folder: String, fileName: String): Boolean
    suspend fun exists(folder: String, fileName: String): Boolean

    /** Stabiel opslagtoken (bv. SAF tree URI of pad) voor cache-invalidatie. */
    fun currentStorageToken(): String?

    companion object {
        const val ROOT_NAME = "Athena"
        val SUB_FOLDERS = listOf(
            "sounds", "maps", "logs", "imports", "exports", "errors", "assets", "results"
        )
    }
}
