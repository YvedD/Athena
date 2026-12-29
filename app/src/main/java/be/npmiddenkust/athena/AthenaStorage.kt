package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import be.npmiddenkust.athena.data.AndroidSafFileStorage
import be.npmiddenkust.athena.data.AthenaFileStorage

/**
 * Dunne Android-facade bovenop [AndroidSafFileStorage] (`:core:data`) zodat bestaande
 * Android-schermen ongewijzigd kunnen blijven werken met SAF `Documents/Athena/{sounds,maps,...}`.
 */
object AthenaStorage {

    const val ROOT_NAME = AthenaFileStorage.ROOT_NAME
    val SUB_FOLDERS: List<String> = AthenaFileStorage.SUB_FOLDERS

    val initialPickerUri: Uri =
        DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Documents"
        )

    fun fileStorage(context: Context): AndroidSafFileStorage =
        AndroidSafFileStorage(context.applicationContext ?: context)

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

    suspend fun isStorageReady(context: Context): Boolean =
        fileStorage(context).isStorageReady()

    suspend fun onTreePickedSuspend(context: Context, uri: Uri): Boolean =
        fileStorage(context).onTreePickedSuspend(uri)

    fun hasPersistedAccess(context: Context): Boolean =
        fileStorage(context).hasPersistedAccess()

    fun onTreePicked(context: Context, uri: Uri): Boolean =
        fileStorage(context).onTreePicked(uri)

    fun ensureStructure(context: Context): Boolean =
        fileStorage(context).ensureStructureBlocking()

    fun athenaRoot(context: Context): DocumentFile? =
        fileStorage(context).athenaRoot()

    fun folder(context: Context, name: String): DocumentFile? =
        fileStorage(context).folder(name)

    internal fun savedTreeUri(context: Context): Uri? =
        fileStorage(context).savedTreeUri()
}
