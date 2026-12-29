package be.npmiddenkust.athena

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class ExchangePackageResult(
    val file: File,
    val uri: Uri,
    val fileName: String,
    val scope: ExportScope,
    val observationCount: Int,
    val nullVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCodes: Set<String>,
    val summaryText: String,
    val stationVisitCount: Int = nullVisitCount,
    val archiveSavedPath: String? = null
)

/**
 * Dunne Android-facade bovenop [ExchangeFilterEngine] en [ExchangePackageBuilder] (`:core:data`).
 * Verantwoordelijk voor Android-specifieke FileProvider-URI's, cachebeheer en e-mailintents.
 */
internal object AthenaExchangeManager {
    const val MIME_TYPE_JSON = ExchangePackageBuilder.MIME_TYPE_JSON
    private const val TAG = "AthenaExchangeManager"
    private const val CACHE_SUBDIR = "exports"
    private const val CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

    private fun builder(context: Context): ExchangePackageBuilder {
        val appContext = context.applicationContext ?: context
        val prefs = AthenaPreferencesProvider(appContext)
        return ExchangePackageBuilder(
            database = SurveyDatabaseProvider.database(appContext),
            userProfileRepository = UserProfileRepository(prefs.userProfileDataStore),
            identityRepository = ProjectDataIdentityRepository(prefs.projectDataMetaDataStore),
            fileStorage = AthenaStorage.fileStorage(appContext)
        )
    }

    suspend fun loadSourceSnapshot(context: Context): ExchangeSourceSnapshot =
        builder(context).loadSourceSnapshot()

    fun extractFilterOptions(snapshot: ExchangeSourceSnapshot): ExchangeFilterOptions =
        ExchangeFilterEngine.extractFilterOptions(snapshot)

    fun computePreviewStats(
        snapshot: ExchangeSourceSnapshot,
        filter: ExchangeFilter
    ): ExchangePreviewStats = ExchangeFilterEngine.computePreviewStats(snapshot, filter)

    internal fun normalizeUtmDisplayCode(raw: String): String =
        ExchangeFilterEngine.normalizeUtmDisplayCode(raw)

    suspend fun buildExchangePackage(
        context: Context,
        filter: ExchangeFilter = ExchangeFilter(),
        writeArchiveToSaf: Boolean = true
    ): ExchangePackageResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val built = builder(appContext).buildPackage(
            filter = filter,
            writeArchive = writeArchiveToSaf
        )
        cacheBuiltPackage(appContext, built)
    }

    suspend fun cacheBuiltPackage(
        context: Context,
        built: BuiltExchangePackage
    ): ExchangePackageResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val exportsCacheDir = File(appContext.cacheDir, CACHE_SUBDIR).apply {
            if (!exists() && !mkdirs()) {
                throw IOException("Kon de tijdelijke exportmap niet aanmaken.")
            }
        }
        cleanupOldCachedExports(exportsCacheDir, now)

        val targetFile = File(exportsCacheDir, built.fileName)
        targetFile.writeText(built.jsonContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            targetFile
        )

        ExchangePackageResult(
            file = targetFile,
            uri = uri,
            fileName = built.fileName,
            scope = built.scope,
            observationCount = built.observationCount,
            nullVisitCount = built.nullVisitCount,
            simultaneousLinkCount = built.simultaneousLinkCount,
            countedUtmCodes = built.countedUtmCodes,
            summaryText = built.summaryText,
            stationVisitCount = built.stationVisitCount,
            archiveSavedPath = built.archiveSavedPath
        )
    }

    suspend fun writePackageToUri(
        context: Context,
        sourceFile: File,
        destinationUri: Uri
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val stream = try {
            appContext.contentResolver.openOutputStream(destinationUri, "wt")
                ?: appContext.contentResolver.openOutputStream(destinationUri)
        } catch (_: Exception) {
            appContext.contentResolver.openOutputStream(destinationUri)
        } ?: throw IOException("Kon het gekozen uitwisselingsbestand niet openen om te schrijven.")

        stream.use { output ->
            sourceFile.inputStream().use { input ->
                input.copyTo(output)
            }
            output.flush()
        }
    }

    fun createEmailIntent(
        context: Context,
        profile: UserProfile,
        pkg: ExchangePackageResult
    ): Intent = buildRawSendIntent(context, profile, pkg, attachMailtoSelector = true)

    fun launchEmailIntent(
        context: Context,
        profile: UserProfile,
        pkg: ExchangePackageResult
    ): Boolean {
        val primary = createEmailIntent(context, profile, pkg)
        return try {
            context.startActivity(primary)
            true
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent.createChooser(
                buildRawSendIntent(context, profile, pkg, attachMailtoSelector = false),
                context.getString(R.string.admin_email_chooser_title)
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(fallback)
                true
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "Geen e-mail- of deelapp beschikbaar voor verzending", e)
                false
            }
        }
    }

    private fun buildRawSendIntent(
        context: Context,
        profile: UserProfile,
        pkg: ExchangePackageResult,
        attachMailtoSelector: Boolean
    ): Intent {
        val observerName = profile.fullName.trim().ifBlank {
            context.getString(R.string.admin_default_observer_name)
        }
        val scopeLabel = if (pkg.scope == ExportScope.FULL) {
            context.getString(R.string.admin_scope_label_full)
        } else {
            context.getString(R.string.admin_scope_label_partial)
        }
        val dateLabel = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val subject = context.getString(
            R.string.admin_email_subject_format,
            observerName,
            scopeLabel,
            dateLabel
        )
        val recipientEmail = profile.coordinatorEmail.trim()

        return Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE_JSON
            if (recipientEmail.isNotEmpty()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            }
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, pkg.summaryText)
            putExtra(Intent.EXTRA_STREAM, pkg.uri)
            clipData = ClipData.newRawUri(pkg.fileName, pkg.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (attachMailtoSelector) {
                selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            }
        }
    }

    private fun cleanupOldCachedExports(exportsDir: File, nowMillis: Long) {
        val files = exportsDir.listFiles() ?: return
        val cutoff = nowMillis - CACHE_MAX_AGE_MS
        files.forEach { file ->
            if (file.isFile && file.lastModified() in 1 until cutoff) {
                runCatching { file.delete() }
            }
        }
    }
}
