package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaFileStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Multiplatform bouwer voor Athena-uitwisselingspakketten (`.json`, schemaVersion 3).
 */
@OptIn(ExperimentalTime::class)
class ExchangePackageBuilder(
    private val database: AthenaDatabase,
    private val userProfileRepository: UserProfileRepository,
    private val identityRepository: ProjectDataIdentityRepository,
    private val fileStorage: AthenaFileStorage? = null
) {
    suspend fun loadSourceSnapshot(): ExchangeSourceSnapshot = withContext(Dispatchers.IO) {
        val profile = userProfileRepository.read()
        val dao = database.surveyDao()
        ExchangeSourceSnapshot(
            profile = profile,
            rounds = dao.getAllSurveyRounds(),
            fieldVisits = dao.getAllFieldSurveyVisits(),
            stationVisits = dao.getAllStationVisits(),
            observations = dao.getAllObservations(),
            simultaneousLinks = dao.getAllSimultaneousLinks()
        )
    }

    suspend fun buildPackage(
        filter: ExchangeFilter = ExchangeFilter(),
        writeArchive: Boolean = true
    ): BuiltExchangePackage = withContext(Dispatchers.IO) {
        val snapshot = loadSourceSnapshot()
        val filtered = ExchangeFilterEngine.filterDataset(snapshot, filter)
        val now = Clock.System.now().toEpochMilliseconds()
        val identity = identityRepository.getOrCreate(now)
        val jsonContent = ProjectDataJsonSerializer.buildExchangeJson(
            profile = snapshot.profile,
            filtered = filtered,
            filter = filter,
            identity = identity,
            nowMillis = now
        )
        val fileName = buildFileName(snapshot.profile, filter.scope, now)
        val archivePath = if (writeArchive && fileStorage != null) {
            runCatching {
                fileStorage.writeText(
                    folder = "exports",
                    fileName = fileName,
                    content = jsonContent,
                    mimeType = MIME_TYPE_JSON,
                    atomic = false
                )
            }.getOrNull()
        } else {
            null
        }
        val summaryText = buildSummaryText(
            profile = snapshot.profile,
            filter = filter,
            observationCount = filtered.observations.size,
            stationVisitCount = filtered.stationVisits.size,
            nullVisitCount = filtered.nullVisitCount,
            simultaneousLinkCount = filtered.simultaneousLinks.size,
            countedUtmCodes = filtered.countedUtmCodes,
            nowMillis = now
        )
        BuiltExchangePackage(
            fileName = fileName,
            jsonContent = jsonContent,
            scope = filter.scope,
            observationCount = filtered.observations.size,
            stationVisitCount = filtered.stationVisits.size,
            nullVisitCount = filtered.nullVisitCount,
            simultaneousLinkCount = filtered.simultaneousLinks.size,
            countedUtmCodes = filtered.countedUtmCodes,
            summaryText = summaryText,
            archiveSavedPath = archivePath
        )
    }

    companion object {
        const val MIME_TYPE_JSON = "application/json"

        fun buildSummaryText(
            profile: UserProfile,
            filter: ExchangeFilter,
            observationCount: Int,
            stationVisitCount: Int,
            nullVisitCount: Int,
            simultaneousLinkCount: Int,
            countedUtmCodes: Set<String>,
            nowMillis: Long
        ): String {
            val observerName = profile.fullName.trim().ifBlank { "Waarnemer" }
            val coordinatorName = profile.coordinatorName.trim()
            val dt = Instant.fromEpochMilliseconds(nowMillis)
                .toLocalDateTime(TimeZone.currentSystemDefault())
            val formattedDate = buildString {
                append(dt.day.toString().padStart(2, '0'))
                append('/')
                append(dt.month.number.toString().padStart(2, '0'))
                append('/')
                append(dt.year.toString().padStart(4, '0'))
                append(' ')
                append(dt.hour.toString().padStart(2, '0'))
                append(':')
                append(dt.minute.toString().padStart(2, '0'))
            }

            val scopeDescription = if (filter.scope == ExportScope.FULL) {
                "Volledige dataset"
            } else {
                val parts = mutableListOf<String>()
                filter.surveyYear?.let { parts += "Jaar $it" }
                if (filter.roundNumbers.isNotEmpty()) {
                    parts += "Ronde ${filter.roundNumbers.sorted().joinToString(", ")}"
                }
                if (filter.utmCodes.isNotEmpty()) {
                    val normalized = filter.utmCodes
                        .map(ExchangeFilterEngine::normalizeUtmDisplayCode)
                        .filter { it.isNotEmpty() }
                        .sorted()
                    if (normalized.isNotEmpty()) {
                        parts += "UTM ${normalized.joinToString(", ")}"
                    }
                }
                if (parts.isEmpty()) "Deel-export" else "Deel-export (${parts.joinToString(" • ")})"
            }

            val utmListText = if (countedUtmCodes.isEmpty()) {
                "geen"
            } else {
                countedUtmCodes.sorted().joinToString(", ")
            }

            return buildString {
                if (coordinatorName.isNotEmpty()) {
                    appendLine("Beste $coordinatorName,")
                } else {
                    appendLine("Beste projectverantwoordelijke,")
                }
                appendLine()
                appendLine("In bijlage vind je het Athena-uitwisselingsbestand (.json) met mijn steenuilgegevens.")
                appendLine()
                appendLine("Overzicht inzending:")
                appendLine("• Waarnemer: $observerName")
                if (profile.email.isNotBlank()) {
                    appendLine("• E-mail waarnemer: ${profile.email.trim()}")
                }
                appendLine("• Datum export: $formattedDate")
                appendLine("• Bereik: $scopeDescription")
                appendLine("• Getelde UTM-hokken (${countedUtmCodes.size}): $utmListText")
                appendLine("• Waarnemingen: $observationCount")
                appendLine("• Standplaatsbezoeken: $stationVisitCount (waarvan $nullVisitCount nulbezoeken/zonder waarneming)")
                appendLine("• Simultane pijlen: $simultaneousLinkCount")
                appendLine()
                appendLine("Importeren in Athena:")
                appendLine("1. Sla de .json-bijlage op je toestel op.")
                appendLine("2. Open Athena als Projectverantwoordelijke en ga naar Administratie → Inzending(en) importeren.")
                appendLine("3. Selecteer dit bestand om alle waarnemingen, standplaatsen en simultane pijlen toe te voegen of bij te werken.")
                appendLine()
                append("Met vriendelijke groeten,\n$observerName")
            }
        }

        fun buildFileName(profile: UserProfile, scope: ExportScope, nowMillis: Long): String {
            val observerSlug = slugify(profile.fullName).ifBlank { "waarnemer" }
            val scopeSlug = if (scope == ExportScope.FULL) "volledig" else "deel"
            val dt = Instant.fromEpochMilliseconds(nowMillis)
                .toLocalDateTime(TimeZone.currentSystemDefault())
            val timestamp = buildString {
                append(dt.year.toString().padStart(4, '0'))
                append(dt.month.number.toString().padStart(2, '0'))
                append(dt.day.toString().padStart(2, '0'))
                append('-')
                append(dt.hour.toString().padStart(2, '0'))
                append(dt.minute.toString().padStart(2, '0'))
            }
            return "athena-inzending-$observerSlug-$scopeSlug-$timestamp.json"
        }

        fun slugify(raw: String): String {
            if (raw.isBlank()) return ""
            val folded = foldDiacritics(raw.trim().lowercase())
            return folded
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .take(40)
        }

        private fun foldDiacritics(input: String): String = buildString(input.length) {
            for (ch in input) {
                append(
                    when (ch) {
                        'á', 'à', 'â', 'ä', 'ã', 'å' -> 'a'
                        'é', 'è', 'ê', 'ë' -> 'e'
                        'í', 'ì', 'î', 'ï' -> 'i'
                        'ó', 'ò', 'ô', 'ö', 'õ', 'ø' -> 'o'
                        'ú', 'ù', 'û', 'ü' -> 'u'
                        'ý', 'ÿ' -> 'y'
                        'ñ' -> 'n'
                        'ç' -> 'c'
                        else -> ch
                    }
                )
            }
        }
    }
}
