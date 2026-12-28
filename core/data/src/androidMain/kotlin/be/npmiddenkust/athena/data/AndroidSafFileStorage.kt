package be.npmiddenkust.athena.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStreamWriter

/**
 * Android SAF-implementatie van [AthenaFileStorage] voor
 * `Documents/Athena/{sounds,maps,logs,imports,exports,errors,assets,results}`.
 */
class AndroidSafFileStorage(context: Context) : AthenaFileStorage {

    private val appContext: Context = context.applicationContext ?: context

    val initialPickerUri: Uri =
        DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Documents"
        )

    fun createPickerIntent(): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialPickerUri)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        }

    fun hasPersistedAccess(): Boolean {
        val saved = savedTreeUri() ?: return false
        return appContext.contentResolver.persistedUriPermissions.any {
            it.uri == saved && it.isReadPermission && it.isWritePermission
        }
    }

    fun onTreePicked(uri: Uri): Boolean {
        return try {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TREE_URI, uri.toString())
                .apply()
            ensureStructureBlocking()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun onTreePickedSuspend(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        onTreePicked(uri)
    }

    fun ensureStructureBlocking(): Boolean {
        return try {
            val athena = athenaRoot() ?: return false
            val existingDirs = athena.listFiles()
                .asSequence()
                .filter { it.isDirectory }
                .mapNotNull { it.name }
                .toSet()
            subFolders.all { name ->
                name in existingDirs || athena.createDirectory(name) != null
            }
        } catch (_: Exception) {
            false
        }
    }

    fun athenaRoot(): DocumentFile? {
        val uri = savedTreeUri() ?: return null
        val picked = DocumentFile.fromTreeUri(appContext, uri) ?: return null
        if (!picked.exists() || !picked.canWrite()) return null
        return if (picked.name == rootName) picked else childDir(picked, rootName)
    }

    fun folder(name: String): DocumentFile? {
        require(name in subFolders) { "Onbekende map: $name" }
        return athenaRoot()?.let { childDir(it, name) }
    }

    fun savedTreeUri(): Uri? =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE_URI, null)?.let(Uri::parse)

    override suspend fun isStorageReady(): Boolean = withContext(Dispatchers.IO) {
        hasPersistedAccess() && ensureStructureBlocking()
    }

    override suspend fun ensureStructure(): Boolean = withContext(Dispatchers.IO) {
        ensureStructureBlocking()
    }

    override suspend fun listFiles(folder: String): List<StoredFileInfo> = withContext(Dispatchers.IO) {
        if (!hasPersistedAccess()) return@withContext emptyList()
        val dir = folder(folder) ?: return@withContext emptyList()
        dir.listFiles()
            .filter { it.isFile }
            .map { file ->
                StoredFileInfo(
                    id = file.uri.toString(),
                    name = file.name.orEmpty(),
                    sizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMillis }
    }

    override suspend fun readText(folder: String, fileName: String): String? = withContext(Dispatchers.IO) {
        if (!hasPersistedAccess()) return@withContext null
        val dir = folder(folder) ?: return@withContext null
        val file = dir.findFile(fileName) ?: return@withContext null
        appContext.contentResolver.openInputStream(file.uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }
    }

    override suspend fun writeText(
        folder: String,
        fileName: String,
        content: String,
        mimeType: String,
        atomic: Boolean
    ): String? = withContext(Dispatchers.IO) {
        if (!hasPersistedAccess()) return@withContext null
        val dir = folder(folder) ?: return@withContext null
        if (!dir.canWrite()) return@withContext null
        if (atomic) {
            writeAtomic(dir, fileName, content, mimeType)
            "Documents/$rootName/$folder/$fileName"
        } else {
            dir.findFile(fileName)?.delete()
            val target = dir.createFile(mimeType, fileName) ?: return@withContext null
            val stream = try {
                appContext.contentResolver.openOutputStream(target.uri, "wt")
                    ?: appContext.contentResolver.openOutputStream(target.uri)
            } catch (_: Exception) {
                appContext.contentResolver.openOutputStream(target.uri)
            } ?: return@withContext null
            stream.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            }
            "Documents/$rootName/$folder/${target.name ?: fileName}"
        }
    }

    override suspend fun deleteFile(folder: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        if (!hasPersistedAccess()) return@withContext false
        val dir = folder(folder) ?: return@withContext false
        dir.findFile(fileName)?.delete() == true
    }

    override suspend fun exists(folder: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        if (!hasPersistedAccess()) return@withContext false
        val dir = folder(folder) ?: return@withContext false
        dir.findFile(fileName)?.exists() == true
    }

    override fun currentStorageToken(): String? = savedTreeUri()?.toString()

    private fun writeAtomic(
        dir: DocumentFile,
        fileName: String,
        content: String,
        mimeType: String
    ) {
        val base = fileName.substringBeforeLast('.')
        val tempName = "$base.tmp"
        val backupName = "$base.backup"

        dir.findFile(tempName)?.let {
            if (!it.delete()) throw IOException("Tijdelijk bestand kon niet worden verwijderd.")
        }
        val temporary = dir.createFile(mimeType, tempName)
            ?: throw IOException("Tijdelijk bestand kon niet worden aangemaakt.")
        try {
            val output = appContext.contentResolver.openOutputStream(temporary.uri, "wt")
                ?: throw IOException("Bestand kon niet worden geopend.")
            OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }

            dir.findFile(backupName)?.let {
                if (!it.delete()) throw IOException("Oud reservebestand kon niet worden vervangen.")
            }
            val oldDocument = dir.findFile(fileName)
            if (oldDocument != null && !oldDocument.renameTo(backupName)) {
                throw IOException("Bestaand bestand kon niet veilig worden vervangen.")
            }
            if (!temporary.renameTo(fileName)) {
                dir.findFile(backupName)?.renameTo(fileName)
                throw IOException("Nieuw bestand kon niet op zijn plaats worden gezet.")
            }
            dir.findFile(backupName)?.delete()
        } finally {
            dir.findFile(tempName)?.delete()
        }
    }

    private fun childDir(parent: DocumentFile, name: String): DocumentFile? {
        parent.findFile(name)?.let { if (it.isDirectory) return it }
        return parent.createDirectory(name)
    }

    companion object {
        private const val PREFS = "athena_storage"
        private const val KEY_TREE_URI = "tree_uri"
    }
}
