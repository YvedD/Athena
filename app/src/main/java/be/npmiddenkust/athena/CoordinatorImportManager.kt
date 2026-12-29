package be.npmiddenkust.athena

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale

internal data class ScannedImportFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

internal data class ImportPreview(
    val sourceUri: Uri,
    val sourceFileName: String,
    val schemaVersion: Int,
    val candidateObserverKey: String,
    val dataSetId: String,
    val observerName: String,
    val observerEmail: String,
    val observerPhone: String,
    val municipality: String,
    val exportScope: String,
    val exportedAtMillis: Long,
    val assignedUtmCodes: List<String>,
    val countedUtmCodes: List<String>,
    val observations: List<ParsedObservationRecord>,
    val stationVisits: List<ParsedStationVisitRecord>,
    val simultaneousLinks: List<ParsedSimultaneousLinkRecord>,
    val nullVisitCount: Int,
    val existingSubmission: CoordinatorSubmissionEntity?,
    val existingStationVisitCount: Int,
    val existingSimultaneousLinkCount: Int,
    val existingCountedUtmCodes: List<String>,
    val matchedExistingByIdentity: Boolean
) {
    val isPartial: Boolean
        get() = exportScope.equals(CoordinatorSubmissionEntity.SCOPE_PARTIAL, ignoreCase = true)

    val isUpdate: Boolean
        get() = existingSubmission != null

    val observationCount: Int
        get() = observations.size

    val stationVisitCount: Int
        get() = stationVisits.size

    val simultaneousLinkCount: Int
        get() = simultaneousLinks.size

    internal fun toParsedSubmission(): ParsedImportSubmission = ParsedImportSubmission(
        sourceFileName = sourceFileName,
        schemaVersion = schemaVersion,
        candidateObserverKey = candidateObserverKey,
        dataSetId = dataSetId,
        observerName = observerName,
        observerEmail = observerEmail,
        observerPhone = observerPhone,
        municipality = municipality,
        exportScope = exportScope,
        exportedAtMillis = exportedAtMillis,
        assignedUtmCodes = assignedUtmCodes,
        countedUtmCodes = countedUtmCodes,
        observations = observations,
        stationVisits = stationVisits,
        simultaneousLinks = simultaneousLinks,
        nullVisitCount = nullVisitCount
    )
}

/**
 * Dunne Android-facade bovenop [CoordinatorImportRepository], [CoordinatorImportParser]
 * en [CoordinatorImportMatcher] (`:core:data`).
 */
internal object CoordinatorImportManager {

    private fun repository(context: Context): CoordinatorImportRepository =
        CoordinatorImportRepository(SurveyDatabaseProvider.database(context.applicationContext ?: context))

    suspend fun loadSubmissionOverviews(context: Context): List<CoordinatorSubmissionOverview> =
        repository(context).loadSubmissionOverviews()

    suspend fun deleteSubmission(context: Context, observerKey: String): Boolean =
        repository(context).deleteSubmission(observerKey)

    suspend fun scanImportsFolder(context: Context): List<ScannedImportFile> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            if (!AthenaStorage.hasPersistedAccess(appContext)) return@withContext emptyList()
            val importsFolder = AthenaStorage.folder(appContext, "imports") ?: return@withContext emptyList()
            if (!importsFolder.exists() || !importsFolder.canRead()) return@withContext emptyList()

            importsFolder.listFiles()
                .asSequence()
                .filter { file ->
                    file.isFile && (file.name?.lowercase(Locale.ROOT)?.endsWith(".json") == true)
                }
                .map { file ->
                    ScannedImportFile(
                        uri = file.uri,
                        displayName = file.name ?: "inzending.json",
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified()
                    )
                }
                .sortedWith(compareByDescending<ScannedImportFile> { it.lastModifiedMillis }.thenBy { it.displayName })
                .toList()
        }

    suspend fun previewImport(context: Context, uri: Uri): ImportPreview =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            val sourceFileName = resolveDisplayName(appContext, uri)
            val rawJson = readTextWithLimit(appContext, uri)
            val resolved = repository(appContext).previewFromJson(rawJson, sourceFileName)
            val parsed = resolved.parsed
            val match = resolved.match

            ImportPreview(
                sourceUri = uri,
                sourceFileName = parsed.sourceFileName,
                schemaVersion = parsed.schemaVersion,
                candidateObserverKey = parsed.candidateObserverKey,
                dataSetId = parsed.dataSetId,
                observerName = parsed.observerName,
                observerEmail = parsed.observerEmail,
                observerPhone = parsed.observerPhone,
                municipality = parsed.municipality,
                exportScope = parsed.exportScope,
                exportedAtMillis = parsed.exportedAtMillis,
                assignedUtmCodes = parsed.assignedUtmCodes,
                countedUtmCodes = parsed.countedUtmCodes,
                observations = parsed.observations,
                stationVisits = parsed.stationVisits,
                simultaneousLinks = parsed.simultaneousLinks,
                nullVisitCount = parsed.nullVisitCount,
                existingSubmission = match.existingSubmission,
                existingStationVisitCount = match.existingStationVisitCount,
                existingSimultaneousLinkCount = match.existingSimultaneousLinkCount,
                existingCountedUtmCodes = match.existingCountedUtmCodes,
                matchedExistingByIdentity = match.matchedByIdentity
            )
        }

    suspend fun commitImport(
        context: Context,
        preview: ImportPreview,
        strategy: ImportStrategy
    ): ImportCommitResult = repository(context).commitImport(
        parsed = preview.toParsedSubmission(),
        existingSubmission = preview.existingSubmission,
        strategy = strategy
    )

    internal fun parseStringArrayJson(raw: String?): List<String> =
        CoordinatorImportParser.parseStringArrayJson(raw)

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        }
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.trim()
        return segment?.takeIf { it.isNotEmpty() } ?: "inzending.json"
    }

    suspend fun readRawJsonFromUri(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        readTextWithLimit(context.applicationContext ?: context, uri)
    }

    private fun readTextWithLimit(context: Context, uri: Uri): String {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Kon het gekozen bestand niet openen.")
        inputStream.use { stream ->
            val buffer = ByteArray(16 * 1024)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > CoordinatorImportParser.MAX_IMPORT_BYTES) {
                    throw IllegalArgumentException(
                        "Bestand is groter dan 25 MB en kan niet als Athena-inzending worden geïmporteerd."
                    )
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }
}
