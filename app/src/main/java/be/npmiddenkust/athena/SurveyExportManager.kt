package be.npmiddenkust.athena

import android.content.Context
import android.net.Uri
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Dunne Android-facade bovenop [SurveyExportCoordinator], [CsvSurveyExporter]
 * en [GeoJsonSurveyExporter] (`:core:data`).
 */
internal object SurveyExportManager {

    private fun coordinator(context: Context): SurveyExportCoordinator {
        val appContext = context.applicationContext ?: context
        return SurveyExportCoordinator(
            database = SurveyDatabaseProvider.database(appContext),
            userProfileRepository = UserProfileStore.repository(appContext),
            fileStorage = AthenaStorage.fileStorage(appContext)
        )
    }

    suspend fun export(
        context: Context,
        format: SurveyExportFormat
    ): SurveyExportResult = coordinator(context).export(format)

    suspend fun exportCoordinatorDataset(
        context: Context,
        format: SurveyExportFormat,
        includeOwnData: Boolean
    ): SurveyExportResult = coordinator(context).exportCoordinatorDataset(format, includeOwnData)

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        content: String
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val stream = try {
            appContext.contentResolver.openOutputStream(uri, "wt")
                ?: appContext.contentResolver.openOutputStream(uri)
        } catch (_: Exception) {
            appContext.contentResolver.openOutputStream(uri)
        } ?: throw IOException("Kon het exportbestand niet openen om te schrijven.")

        stream.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }
}
