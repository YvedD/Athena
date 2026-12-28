package be.npmiddenkust.athena

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Kopieert het gebundelde standaardprotocol (Verwaerde et al., 1999) off-main naar de
 * FileProvider-cachemap en opent het rechtstreeks in een PDF-viewer op het toestel.
 */
object ProtocolDocumentOpener {
    private const val TAG = "ProtocolDocumentOpener"
    private const val ASSET_NAME = "verwaerde_et_al_1999_steenuil_protocol.pdf"
    private const val CACHE_DIR_NAME = "docs"
    private const val CACHED_FILE_NAME = "Verwaerde-et-al-1999-Steenuilprotocol-Oriolus.pdf"
    private const val MIME_PDF = "application/pdf"

    fun open(activity: Activity, triggerView: View? = null) {
        if (activity.isFinishing || activity.isDestroyed) return
        val componentActivity = activity as? ComponentActivity
        if (componentActivity != null) {
            triggerView?.isEnabled = false
            componentActivity.lifecycleScope.launch {
                try {
                    val pdfFile = withContext(Dispatchers.IO) {
                        ensureCachedPdf(activity.applicationContext)
                    }
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        launchPdfViewer(activity, pdfFile)
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "Protocol-PDF voorbereiden mislukt", error)
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        Toast.makeText(
                            activity,
                            activity.getString(R.string.protocol_pdf_open_failed_toast),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } finally {
                    triggerView?.isEnabled = true
                }
            }
            return
        }

        try {
            val pdfFile = ensureCachedPdf(activity.applicationContext)
            launchPdfViewer(activity, pdfFile)
        } catch (error: Exception) {
            Log.e(TAG, "Protocol-PDF openen mislukt", error)
            Toast.makeText(
                activity,
                activity.getString(R.string.protocol_pdf_open_failed_toast),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun ensureCachedPdf(appContext: Context): File {
        val docsDir = File(appContext.cacheDir, CACHE_DIR_NAME)
        if (!docsDir.exists() && !docsDir.mkdirs()) {
            throw IOException("Cachemap voor protocol-PDF kon niet worden aangemaakt")
        }
        val targetFile = File(docsDir, CACHED_FILE_NAME)
        val expectedSize = try {
            appContext.assets.openFd(ASSET_NAME).use { it.length }
        } catch (_: Exception) {
            -1L
        }
        if (targetFile.isFile && targetFile.length() > 0L &&
            (expectedSize <= 0L || targetFile.length() == expectedSize)
        ) {
            return targetFile
        }

        val tempFile = File(docsDir, "$CACHED_FILE_NAME.tmp")
        try {
            appContext.assets.open(ASSET_NAME).use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (targetFile.exists() && !targetFile.delete()) {
                throw IOException("Bestaande protocol-PDF kon niet worden vernieuwd")
            }
            if (!tempFile.renameTo(targetFile)) {
                throw IOException("Protocol-PDF kon niet worden opgeslagen in cache")
            }
            return targetFile
        } catch (error: Exception) {
            tempFile.delete()
            throw error
        }
    }

    private fun launchPdfViewer(activity: Activity, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            pdfFile
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, MIME_PDF)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(
                activity.getString(R.string.welcome_protocol_source_title),
                uri
            )
        }
        try {
            val chooser = Intent.createChooser(
                viewIntent,
                activity.getString(R.string.protocol_pdf_chooser_title)
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                activity,
                activity.getString(R.string.protocol_pdf_no_viewer_toast),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
