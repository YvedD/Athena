package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Beheert de SAF-mapstructuur Documents/Athena/{sounds,maps,...}.
 *
 * Android laat geen stille toegang tot "Documents" toe: de gebruiker kiest één keer
 * de map "Documents" (of "Athena"). Daarna wordt de toegang persistent bewaard en
 * worden alle submappen automatisch (idempotent) aangemaakt als ze ontbreken.
 */
object AthenaStorage {

    const val ROOT_NAME = "Athena"
    val SUB_FOLDERS = listOf(
        "sounds", "maps", "logs", "imports", "exports", "errors", "assets", "results"
    )

    private const val PREFS = "athena_storage"
    private const val KEY_TREE_URI = "tree_uri"

    /** Startpunt voor de mappenkiezer: Documents op primaire opslag. */
    val initialPickerUri: Uri =
        DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:Documents"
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

    /** Main-safe controle of opslagtoegang en volledige mappenstructuur gereed zijn. */
    suspend fun isStorageReady(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        hasPersistedAccess(appContext) && ensureStructure(appContext)
    }

    /** Main-safe verwerking van het resultaat van de mappenkiezer. */
    suspend fun onTreePickedSuspend(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        onTreePicked(appContext, uri)
    }

    /** True als er een bewaarde boom-URI is waarvoor we nog lees+schrijfrechten hebben. */
    fun hasPersistedAccess(context: Context): Boolean {
        val saved = savedTreeUri(context) ?: return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == saved && it.isReadPermission && it.isWritePermission
        }
    }

    /** Verwerkt het resultaat van de mappenkiezer en maakt de structuur aan. */
    fun onTreePicked(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit { putString(KEY_TREE_URI, uri.toString()) }
            ensureStructure(context)
        } catch (e: Exception) {
            false
        }
    }

    /** Maakt Athena + alle submappen aan indien ze ontbreken. Geeft true bij succes. */
    fun ensureStructure(context: Context): Boolean {
        return try {
            val athena = athenaRoot(context) ?: return false
            val existingDirs = athena.listFiles()
                .asSequence()
                .filter { it.isDirectory }
                .mapNotNull { it.name }
                .toSet()
            SUB_FOLDERS.all { name ->
                name in existingDirs || athena.createDirectory(name) != null
            }
        } catch (e: Exception) {
            false
        }
    }

    /** De map Documents/Athena (of null zonder toegang). */
    fun athenaRoot(context: Context): DocumentFile? {
        val uri = savedTreeUri(context) ?: return null
        val picked = DocumentFile.fromTreeUri(context, uri) ?: return null
        if (!picked.exists() || !picked.canWrite()) return null
        // Als de gebruiker direct "Athena" koos, gebruik die; anders maak Athena eronder.
        return if (picked.name == ROOT_NAME) picked else child(picked, ROOT_NAME)
    }

    /** Geeft submap (maakt ze aan indien nodig). */
    fun folder(context: Context, name: String): DocumentFile? {
        require(name in SUB_FOLDERS) { "Onbekende map: $name" }
        return athenaRoot(context)?.let { child(it, name) }
    }

    private fun child(parent: DocumentFile, name: String): DocumentFile? {
        parent.findFile(name)?.let { if (it.isDirectory) return it }
        return parent.createDirectory(name)
    }

    internal fun savedTreeUri(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE_URI, null)?.let(Uri::parse)
}
