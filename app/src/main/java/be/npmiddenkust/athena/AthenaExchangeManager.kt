package be.npmiddenkust.athena

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal enum class ExportScope {
    FULL,
    PARTIAL
}

internal data class ExchangeFilter(
    val scope: ExportScope = ExportScope.FULL,
    val surveyYear: Int? = null,
    val roundNumbers: Set<Int> = emptySet(),
    val utmCodes: Set<String> = emptySet()
)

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

internal data class ExchangePreviewStats(
    val observationCount: Int,
    val stationVisitCount: Int,
    val nullVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCodes: Set<String>
)

internal data class ExchangeFilterOptions(
    val availableYears: List<Int>,
    val availableRounds: List<Int>,
    val availableUtmCodes: List<String>
)

internal data class ExchangeSourceSnapshot(
    val profile: UserProfile,
    val rounds: List<SurveyRoundEntity>,
    val fieldVisits: List<FieldSurveyVisitEntity>,
    val stationVisits: List<StationVisitEntity>,
    val observations: List<ObservationEntity>,
    val simultaneousLinks: List<SimultaneousLinkEntity>
)

internal object AthenaExchangeManager {
    const val MIME_TYPE_JSON = "application/json"
    private const val TAG = "AthenaExchangeManager"
    private const val SCHEMA_NAME = "be.npmiddenkust.athena.project-data"
    private const val SCHEMA_VERSION = 3
    private const val CACHE_SUBDIR = "exports"
    private const val CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
    private const val PROJECT_DATA_PREFS = "project_data_json"
    private const val DATA_SET_ID = "data_set_id"
    private const val DATA_SET_CREATED_AT = "data_set_created_at"

    private data class FilteredDataset(
        val rounds: List<SurveyRoundEntity>,
        val fieldVisits: List<FieldSurveyVisitEntity>,
        val stationVisits: List<StationVisitEntity>,
        val observations: List<ObservationEntity>,
        val simultaneousLinks: List<SimultaneousLinkEntity>,
        val countedUtmCodes: Set<String>,
        val nullVisitCount: Int
    )

    suspend fun loadSourceSnapshot(context: Context): ExchangeSourceSnapshot =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            val profile = UserProfileStore.read(appContext)
            SurveyDatabaseProvider.withDb(appContext) { db ->
                val dao = db.surveyDao()
                ExchangeSourceSnapshot(
                    profile = profile,
                    rounds = dao.getAllSurveyRounds(),
                    fieldVisits = dao.getAllFieldSurveyVisits(),
                    stationVisits = dao.getAllStationVisits(),
                    observations = dao.getAllObservations(),
                    simultaneousLinks = dao.getAllSimultaneousLinks()
                )
            }
        }

    fun extractFilterOptions(snapshot: ExchangeSourceSnapshot): ExchangeFilterOptions {
        val fieldVisitsById = snapshot.fieldVisits.associateBy { it.id }
        val roundsById = snapshot.rounds.associateBy { it.id }

        val years = mutableSetOf<Int>()
        val rounds = mutableSetOf<Int>()
        val utms = mutableSetOf<String>()

        snapshot.rounds.forEach { round ->
            if (round.surveyYear > 0) years += round.surveyYear
            if (round.roundNumber > 0) rounds += round.roundNumber
        }
        snapshot.fieldVisits.forEach { visit ->
            if (visit.surveyYear > 0) years += visit.surveyYear
            if (visit.roundNumber > 0) rounds += visit.roundNumber
            normalizeUtmDisplayCode(visit.utmCode).takeIf { it.isNotEmpty() }?.let { utms += it }
        }
        snapshot.stationVisits.forEach { sv ->
            resolveStationVisitYear(sv, fieldVisitsById)?.let { years += it }
            resolveStationVisitRound(sv, fieldVisitsById)?.takeIf { it > 0 }?.let { rounds += it }
            normalizeUtmDisplayCode(sv.utmCode).takeIf { it.isNotEmpty() }?.let { utms += it }
        }
        snapshot.observations.forEach { obs ->
            resolveObservationYear(obs, fieldVisitsById, roundsById)?.let { years += it }
            resolveObservationRound(obs, fieldVisitsById, roundsById)?.takeIf { it > 0 }?.let { rounds += it }
            resolveObservationPrimaryUtm(obs, fieldVisitsById).takeIf { it.isNotEmpty() }?.let { utms += it }
        }
        snapshot.profile.assignedUtmBlocks.forEach { block ->
            normalizeUtmDisplayCode(block).takeIf { it.isNotEmpty() }?.let { utms += it }
        }

        return ExchangeFilterOptions(
            availableYears = years.sortedDescending(),
            availableRounds = rounds.sorted(),
            availableUtmCodes = utms.sorted()
        )
    }

    fun computePreviewStats(
        snapshot: ExchangeSourceSnapshot,
        filter: ExchangeFilter
    ): ExchangePreviewStats {
        val filtered = filterDataset(snapshot, filter)
        return ExchangePreviewStats(
            observationCount = filtered.observations.size,
            stationVisitCount = filtered.stationVisits.size,
            nullVisitCount = filtered.nullVisitCount,
            simultaneousLinkCount = filtered.simultaneousLinks.size,
            countedUtmCodes = filtered.countedUtmCodes
        )
    }

    suspend fun buildExchangePackage(
        context: Context,
        filter: ExchangeFilter = ExchangeFilter(),
        writeArchiveToSaf: Boolean = true
    ): ExchangePackageResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val snapshot = loadSourceSnapshot(appContext)
        val filtered = filterDataset(snapshot, filter)

        val now = System.currentTimeMillis()
        val jsonContent = buildExchangeJson(
            context = appContext,
            profile = snapshot.profile,
            filtered = filtered,
            filter = filter,
            nowMillis = now
        )

        val exportsCacheDir = File(appContext.cacheDir, CACHE_SUBDIR).apply {
            if (!exists() && !mkdirs()) {
                throw IOException("Kon de tijdelijke exportmap niet aanmaken.")
            }
        }
        cleanupOldCachedExports(exportsCacheDir, now)

        val fileName = buildFileName(snapshot.profile, filter.scope, now)
        val targetFile = File(exportsCacheDir, fileName)
        targetFile.writeText(jsonContent, Charsets.UTF_8)

        val archivePath = if (writeArchiveToSaf) {
            tryWriteSafArchiveCopy(appContext, fileName, jsonContent)
        } else {
            null
        }

        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            targetFile
        )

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

        ExchangePackageResult(
            file = targetFile,
            uri = uri,
            fileName = fileName,
            scope = filter.scope,
            observationCount = filtered.observations.size,
            nullVisitCount = filtered.nullVisitCount,
            simultaneousLinkCount = filtered.simultaneousLinks.size,
            countedUtmCodes = filtered.countedUtmCodes,
            summaryText = summaryText,
            stationVisitCount = filtered.stationVisits.size,
            archiveSavedPath = archivePath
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

    /**
     * Bouwt een betrouwbare Android e-mailintent met JSON-bijlage.
     * Gebruikt altijd ACTION_SEND (nooit ACTION_SENDTO met EXTRA_STREAM) en probeert eerst
     * te filteren op e-mailapps via selector("mailto:"). Valt automatisch terug op een algemene
     * chooser wanneer geen enkele app op selector matcht.
     */
    fun createEmailIntent(
        context: Context,
        profile: UserProfile,
        pkg: ExchangePackageResult
    ): Intent {
        val selectorIntent = buildRawSendIntent(context, profile, pkg, attachMailtoSelector = true)
        return if (selectorIntent.resolveActivity(context.packageManager) != null) {
            selectorIntent
        } else {
            val fallbackIntent = buildRawSendIntent(context, profile, pkg, attachMailtoSelector = false)
            Intent.createChooser(
                fallbackIntent,
                context.getString(R.string.admin_email_chooser_title)
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    /**
     * Start de e-mailapp met automatische fallback naar een chooser bij ActivityNotFoundException.
     */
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

    private fun filterDataset(
        snapshot: ExchangeSourceSnapshot,
        filter: ExchangeFilter
    ): FilteredDataset {
        val fieldVisitsById = snapshot.fieldVisits.associateBy { it.id }
        val roundsById = snapshot.rounds.associateBy { it.id }

        if (filter.scope == ExportScope.FULL) {
            val obsIds = snapshot.observations.map { it.id }.toSet()
            val links = snapshot.simultaneousLinks.filter {
                it.fromObservationId in obsIds && it.toObservationId in obsIds
            }
            val countedUtms = computeCountedUtmCodes(snapshot.observations, snapshot.stationVisits, fieldVisitsById)
            val nullVisitCount = snapshot.stationVisits.count {
                it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
            }
            return FilteredDataset(
                rounds = snapshot.rounds,
                fieldVisits = snapshot.fieldVisits,
                stationVisits = snapshot.stationVisits,
                observations = snapshot.observations,
                simultaneousLinks = links,
                countedUtmCodes = countedUtms,
                nullVisitCount = nullVisitCount
            )
        }

        val normalizedUtmFilter = filter.utmCodes
            .map(::normalizeUtmDisplayCode)
            .filter { it.isNotEmpty() }
            .toSet()

        val filteredObservations = snapshot.observations.filter { obs ->
            val yearOk = filter.surveyYear == null ||
                resolveObservationYear(obs, fieldVisitsById, roundsById) == filter.surveyYear
            val roundOk = filter.roundNumbers.isEmpty() ||
                resolveObservationRound(obs, fieldVisitsById, roundsById) in filter.roundNumbers
            val utmOk = normalizedUtmFilter.isEmpty() || run {
                val stationUtm = normalizeUtmDisplayCode(obs.stationUtmCode)
                val targetUtm = normalizeUtmDisplayCode(obs.utmCode)
                val visitUtm = obs.visitId?.let { fieldVisitsById[it]?.utmCode }
                    ?.let(::normalizeUtmDisplayCode).orEmpty()
                (stationUtm.isNotEmpty() && stationUtm in normalizedUtmFilter) ||
                    (targetUtm.isNotEmpty() && targetUtm in normalizedUtmFilter) ||
                    (visitUtm.isNotEmpty() && visitUtm in normalizedUtmFilter)
            }
            yearOk && roundOk && utmOk
        }

        val filteredStationVisits = snapshot.stationVisits.filter { sv ->
            val yearOk = filter.surveyYear == null ||
                resolveStationVisitYear(sv, fieldVisitsById) == filter.surveyYear
            val roundOk = filter.roundNumbers.isEmpty() ||
                resolveStationVisitRound(sv, fieldVisitsById) in filter.roundNumbers
            val utmOk = normalizedUtmFilter.isEmpty() || run {
                val svUtm = normalizeUtmDisplayCode(sv.utmCode)
                val visitUtm = sv.visitId?.let { fieldVisitsById[it]?.utmCode }
                    ?.let(::normalizeUtmDisplayCode).orEmpty()
                (svUtm.isNotEmpty() && svUtm in normalizedUtmFilter) ||
                    (visitUtm.isNotEmpty() && visitUtm in normalizedUtmFilter)
            }
            yearOk && roundOk && utmOk
        }

        val referencedVisitIds = buildSet {
            filteredObservations.mapNotNullTo(this) { it.visitId?.takeIf(String::isNotBlank) }
            filteredStationVisits.mapNotNullTo(this) { it.visitId?.takeIf(String::isNotBlank) }
        }
        val filteredFieldVisits = snapshot.fieldVisits.filter { fv ->
            fv.id in referencedVisitIds || run {
                val yearOk = filter.surveyYear == null || fv.surveyYear == filter.surveyYear
                val roundOk = filter.roundNumbers.isEmpty() || fv.roundNumber in filter.roundNumbers
                val utmOk = normalizedUtmFilter.isEmpty() ||
                    normalizeUtmDisplayCode(fv.utmCode) in normalizedUtmFilter
                yearOk && roundOk && utmOk
            }
        }

        val referencedRoundIds = filteredObservations.map { it.roundId }.toSet()
        val activeYearRoundPairs = buildSet {
            filteredFieldVisits.forEach { add(it.surveyYear to it.roundNumber) }
            filteredStationVisits.forEach { add(it.surveyYear to it.roundNumber) }
        }
        val filteredRounds = snapshot.rounds.filter { round ->
            round.id in referencedRoundIds || run {
                val yearOk = filter.surveyYear == null || round.surveyYear == filter.surveyYear
                val roundOk = filter.roundNumbers.isEmpty() || round.roundNumber in filter.roundNumbers
                val utmOk = normalizedUtmFilter.isEmpty() ||
                    (round.surveyYear to round.roundNumber) in activeYearRoundPairs
                yearOk && roundOk && utmOk
            }
        }

        val exportedObservationIds = filteredObservations.map { it.id }.toSet()
        val filteredSimultaneousLinks = snapshot.simultaneousLinks.filter { link ->
            link.fromObservationId in exportedObservationIds &&
                link.toObservationId in exportedObservationIds
        }

        val countedUtms = computeCountedUtmCodes(
            filteredObservations,
            filteredStationVisits,
            fieldVisitsById
        )
        val nullVisitCount = filteredStationVisits.count {
            it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
        }

        return FilteredDataset(
            rounds = filteredRounds,
            fieldVisits = filteredFieldVisits,
            stationVisits = filteredStationVisits,
            observations = filteredObservations,
            simultaneousLinks = filteredSimultaneousLinks,
            countedUtmCodes = countedUtms,
            nullVisitCount = nullVisitCount
        )
    }

    private fun computeCountedUtmCodes(
        observations: List<ObservationEntity>,
        stationVisits: List<StationVisitEntity>,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>
    ): Set<String> {
        val codes = linkedSetOf<String>()
        observations.forEach { obs ->
            val primary = resolveObservationPrimaryUtm(obs, fieldVisitsById)
            if (primary.isNotEmpty()) codes += primary
        }
        stationVisits.forEach { sv ->
            val code = normalizeUtmDisplayCode(sv.utmCode)
                .ifBlank { sv.visitId?.let { fieldVisitsById[it]?.utmCode }?.let(::normalizeUtmDisplayCode).orEmpty() }
            if (code.isNotEmpty()) codes += code
        }
        return codes.toSortedSet()
    }

    private fun buildExchangeJson(
        context: Context,
        profile: UserProfile,
        filtered: FilteredDataset,
        filter: ExchangeFilter,
        nowMillis: Long
    ): String {
        val normalizedUtmFilter = if (filter.scope == ExportScope.PARTIAL) {
            filter.utmCodes.map(::normalizeUtmDisplayCode).filter { it.isNotEmpty() }.toSet()
        } else {
            emptySet()
        }

        val allAssignedBlocks = profile.assignedUtmBlocks
            .mapNotNull(UtmUtil::parseAssignedBlock)
            .distinctBy { it.code }
            .sortedBy { it.code }
        val assignedBlocks = if (normalizedUtmFilter.isEmpty()) {
            allAssignedBlocks
        } else {
            allAssignedBlocks.filter {
                it.displayCode in normalizedUtmFilter || it.code in normalizedUtmFilter
            }
        }

        val centers = profile.assignedQuadrants.associateBy { it.blockCode to it.quadrant }
        // Route-standplaatsen ("ROUTE") uitsluiten, identiek aan ProjectDataJsonStore.
        val standplaatsen = profile.assignedStandplaatsen
            .filterNot { it.source == "ROUTE" }
            .associateBy { it.blockCode to it.quadrant }

        val quadrants = JSONArray()
        assignedBlocks.forEach { block ->
            (1..4).forEach { quadrantNumber ->
                val key = block.code to quadrantNumber
                val center = centers[key]
                val standplaats = standplaatsen[key]
                quadrants.put(
                    JSONObject()
                        .put("id", "${block.code}-Q$quadrantNumber")
                        .put("utmBlockCode", block.code)
                        .put("quadrantNumber", quadrantNumber)
                        .put(
                            "center",
                            center?.let { coordinateJson(it.latitude, it.longitude) }
                                ?: JSONObject.NULL
                        )
                        .put(
                            "standplaats",
                            standplaats?.let(::standplaatsJson) ?: JSONObject.NULL
                        )
                )
            }
        }

        val blockArray = JSONArray()
        assignedBlocks.forEach { block ->
            blockArray.put(
                JSONObject()
                    .put("code", block.code)
                    .put("displayCode", block.displayCode)
                    .put("zone", block.zone)
                    .put("hemisphere", block.hemisphere.name)
            )
        }

        val observationsJson = JSONArray()
        filtered.observations.forEach { observationsJson.put(observationJson(it)) }
        val roundsJson = JSONArray()
        filtered.rounds.forEach { roundsJson.put(surveyRoundJson(it)) }
        val visitsJson = JSONArray()
        filtered.fieldVisits.forEach { visitsJson.put(fieldVisitJson(it)) }
        val stationVisitsJson = JSONArray()
        filtered.stationVisits.forEach { stationVisitsJson.put(stationVisitJson(it)) }
        val simultaneousLinksJson = JSONArray()
        filtered.simultaneousLinks.forEach { simultaneousLinksJson.put(simultaneousLinkJson(it)) }

        val user = JSONObject()
            .put("fullName", profile.fullName)
            .put("email", profile.email)
            .put("phone", profile.phone)
            .put("role", profile.role.name)
            .put(
                "coordinator",
                JSONObject()
                    .put("name", profile.coordinatorName)
                    .put("email", profile.coordinatorEmail)
            )
            .put(
                "address",
                JSONObject()
                    .put("streetAndNumber", profile.streetAndNumber)
                    .put("postalCode", profile.postalCode)
                    .put("municipality", profile.municipality)
            )

        val survey = JSONObject()
            .put("assignedUtmBlocks", blockArray)
            .put("quadrants", quadrants)
            .put("surveyRounds", roundsJson)
            .put("fieldVisits", visitsJson)
            .put("stationVisits", stationVisitsJson)
            .put(
                "homeLocation",
                profile.homeLocation?.let {
                    JSONObject()
                        .put("addressLabel", it.addressLabel)
                        .put("location", coordinateJson(it.latitude, it.longitude))
                } ?: JSONObject.NULL
            )
            .put("observations", observationsJson)
            .put("simultaneousLinks", simultaneousLinksJson)

        val filterJson = JSONObject()
            .put(
                "surveyYear",
                if (filter.scope == ExportScope.PARTIAL && filter.surveyYear != null) {
                    filter.surveyYear
                } else {
                    JSONObject.NULL
                }
            )
            .put(
                "roundNumbers",
                JSONArray().apply {
                    if (filter.scope == ExportScope.PARTIAL) {
                        filter.roundNumbers.sorted().forEach { put(it) }
                    }
                }
            )
            .put(
                "utmCodes",
                JSONArray().apply {
                    if (filter.scope == ExportScope.PARTIAL) {
                        normalizedUtmFilter.sorted().forEach { put(it) }
                    }
                }
            )

        val countedUtmArray = JSONArray().apply {
            filtered.countedUtmCodes.sorted().forEach { put(it) }
        }

        val exchange = JSONObject()
            .put("exportScope", filter.scope.name)
            .put("exportedAt", iso8601(nowMillis))
            .put("filter", filterJson)
            .put("observerName", profile.fullName.trim())
            .put("observerEmail", profile.email.trim())
            .put("coordinatorName", profile.coordinatorName.trim())
            .put("coordinatorEmail", profile.coordinatorEmail.trim())
            .put("countedUtmCodes", countedUtmArray)

        val (dataSetId, createdAt) = dataSetIdentity(context, nowMillis)
        return JSONObject()
            .put("schema", SCHEMA_NAME)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("dataSetId", dataSetId)
            .put("createdAt", iso8601(createdAt))
            .put("updatedAt", iso8601(nowMillis))
            .put("user", user)
            .put("survey", survey)
            .put("exchange", exchange)
            .toString(2)
    }

    private fun buildSummaryText(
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
        val formattedDate = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(Date(nowMillis))
        val scopeDescription = if (filter.scope == ExportScope.FULL) {
            "Volledige dataset (vervangt/actualiseert eerdere inzendingen bij import)"
        } else {
            val parts = mutableListOf<String>()
            filter.surveyYear?.let { parts += "Jaar $it" }
            if (filter.roundNumbers.isNotEmpty()) {
                parts += "Rondes ${filter.roundNumbers.sorted().joinToString(", ") { "R$it" }}"
            }
            if (filter.utmCodes.isNotEmpty()) {
                val sortedUtms = filter.utmCodes.map(::normalizeUtmDisplayCode).filter { it.isNotEmpty() }.sorted()
                if (sortedUtms.isNotEmpty()) {
                    parts += "UTM ${sortedUtms.joinToString(", ")}"
                }
            }
            val detail = if (parts.isEmpty()) "alle geselecteerde records" else parts.joinToString(" • ")
            "Deelgegevens ($detail)"
        }
        val utmListText = if (countedUtmCodes.isEmpty()) {
            "Geen"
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

    private fun buildFileName(profile: UserProfile, scope: ExportScope, nowMillis: Long): String {
        val observerSlug = slugify(profile.fullName).ifBlank { "waarnemer" }
        val scopeSlug = if (scope == ExportScope.FULL) "volledig" else "deel"
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMillis))
        return "athena-inzending-$observerSlug-$scopeSlug-$timestamp.json"
    }

    private fun slugify(raw: String): String {
        if (raw.isBlank()) return ""
        val normalized = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return normalized
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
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

    private fun tryWriteSafArchiveCopy(
        context: Context,
        fileName: String,
        content: String
    ): String? {
        if (!AthenaStorage.hasPersistedAccess(context)) return null
        return try {
            val exportsFolder = AthenaStorage.folder(context, "exports") ?: return null
            if (!exportsFolder.canWrite()) return null
            exportsFolder.findFile(fileName)?.delete()
            val target = exportsFolder.createFile(MIME_TYPE_JSON, fileName) ?: return null
            val stream = try {
                context.contentResolver.openOutputStream(target.uri, "wt")
                    ?: context.contentResolver.openOutputStream(target.uri)
            } catch (_: Exception) {
                context.contentResolver.openOutputStream(target.uri)
            } ?: return null
            stream.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            }
            "Documents/Athena/exports/${target.name ?: fileName}"
        } catch (e: Exception) {
            Log.w(TAG, "Archiefkopie naar Documents/Athena/exports mislukt", e)
            null
        }
    }

    private fun resolveObservationYear(
        obs: ObservationEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
        roundsById: Map<String, SurveyRoundEntity>
    ): Int? {
        obs.visitId?.let { fieldVisitsById[it]?.surveyYear }?.takeIf { it > 0 }?.let { return it }
        roundsById[obs.roundId]?.surveyYear?.takeIf { it > 0 }?.let { return it }
        val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
        return refMillis.takeIf { it > 0L }?.let { SurveyNightClock.surveyNightYear(it) }
    }

    private fun resolveObservationRound(
        obs: ObservationEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>,
        roundsById: Map<String, SurveyRoundEntity>
    ): Int? {
        if (obs.roundNumber > 0) return obs.roundNumber
        obs.visitId?.let { fieldVisitsById[it]?.roundNumber }?.takeIf { it > 0 }?.let { return it }
        return roundsById[obs.roundId]?.roundNumber?.takeIf { it > 0 }
    }

    private fun resolveObservationPrimaryUtm(
        obs: ObservationEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>
    ): String {
        val stationUtm = normalizeUtmDisplayCode(obs.stationUtmCode)
        if (stationUtm.isNotEmpty()) return stationUtm
        val visitUtm = obs.visitId?.let { fieldVisitsById[it]?.utmCode }
            ?.let(::normalizeUtmDisplayCode).orEmpty()
        if (visitUtm.isNotEmpty()) return visitUtm
        return normalizeUtmDisplayCode(obs.utmCode)
    }

    private fun resolveStationVisitYear(
        sv: StationVisitEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>
    ): Int? {
        if (sv.surveyYear > 0) return sv.surveyYear
        sv.visitId?.let { fieldVisitsById[it]?.surveyYear }?.takeIf { it > 0 }?.let { return it }
        val refMillis = sv.startedAtMillis.takeIf { it > 0L } ?: sv.createdAtMillis
        return refMillis.takeIf { it > 0L }?.let { SurveyNightClock.surveyNightYear(it) }
    }

    private fun resolveStationVisitRound(
        sv: StationVisitEntity,
        fieldVisitsById: Map<String, FieldSurveyVisitEntity>
    ): Int? {
        if (sv.roundNumber > 0) return sv.roundNumber
        return sv.visitId?.let { fieldVisitsById[it]?.roundNumber }?.takeIf { it > 0 }
    }

    internal fun normalizeUtmDisplayCode(raw: String): String {
        val cleaned = raw.trim().uppercase(Locale.ROOT).filterNot(Char::isWhitespace)
        if (cleaned.isEmpty()) return ""
        return UtmUtil.parseAssignedBlock(cleaned)?.displayCode ?: cleaned
    }

    private fun dataSetIdentity(context: Context, now: Long): Pair<String, Long> {
        val preferences = context.getSharedPreferences(PROJECT_DATA_PREFS, Context.MODE_PRIVATE)
        val id = preferences.getString(DATA_SET_ID, null) ?: UUID.randomUUID().toString().also {
            preferences.edit()
                .putString(DATA_SET_ID, it)
                .putLong(DATA_SET_CREATED_AT, now)
                .apply()
        }
        val createdAt = preferences.getLong(DATA_SET_CREATED_AT, now).also {
            if (!preferences.contains(DATA_SET_CREATED_AT)) {
                preferences.edit().putLong(DATA_SET_CREATED_AT, it).apply()
            }
        }
        return id to createdAt
    }

    private fun standplaatsJson(standplaats: AssignedStandplaats): JSONObject {
        val gridCell = UtmUtil.cellFor(standplaats.latitude, standplaats.longitude)
        val location = coordinateJson(standplaats.latitude, standplaats.longitude)
        location.put(
            "utm",
            gridCell?.let {
                JSONObject()
                    .put("gridSquare", it.hok)
                    .put("quadrant", it.kwadrant)
                    .put("mgrs", it.mgrs)
                    .put("eastingMeters", it.easting)
                    .put("northingMeters", it.northing)
            } ?: JSONObject.NULL
        )
        return JSONObject()
            .put("location", location)
            .put("source", standplaats.source)
            .put(
                "updatedAt",
                if (standplaats.updatedAtMillis > 0) {
                    iso8601(standplaats.updatedAtMillis)
                } else {
                    JSONObject.NULL
                }
            )
    }

    private fun observationJson(observation: ObservationEntity): JSONObject =
        JSONObject()
            .put("id", observation.id)
            .put("roundId", observation.roundId)
            .put("visitId", observation.visitId ?: JSONObject.NULL)
            .put("roundNumber", observation.roundNumber)
            .put("observationCode", observation.observationCode)
            .put("species", observation.species)
            .put("observationType", observation.observationType)
            .put("stationCode", observation.stationCode)
            .put("observationTime", observation.observationTime)
            .put("simultaneous", observation.simultaneous)
            .put("notes", observation.notes)
            .put(
                "targetLocation",
                if (observation.hasCoordinates) {
                    coordinateJson(observation.latitude, observation.longitude)
                        .put(
                            "utm",
                            JSONObject()
                                .put("blockCode", observation.utmCode)
                                .put("quadrant", observation.utmQuadrant)
                                .put("mgrs", observation.mgrs)
                                .put("eastingMeters", observation.utmEasting)
                                .put("northingMeters", observation.utmNorthing)
                        )
                } else {
                    JSONObject.NULL
                }
            )
            .put(
                "observerLocation",
                if (observation.hasObserverCoordinates) {
                    coordinateJson(
                        observation.observerLatitude,
                        observation.observerLongitude
                    )
                } else {
                    JSONObject.NULL
                }
            )
            .put("directionAndDistance", observation.directionAndDistance)
            .put("hasDistance", observation.hasDistance)
            .put("distanceMeters", observation.distanceMeters)
            .put("headingDegrees", observation.headingDegrees)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", observation.temperatureC)
                    .put("precipitation", observation.precipitation)
                    .put("cloudCover", observation.cloudCover)
                    .put("wind", observation.wind)
                    .put("moonPhase", observation.moonPhase)
            )
            .put("coordinateSource", observation.coordinateSource)
            .put("stationUtmCode", observation.stationUtmCode)
            .put("triggerPhase", observation.triggerPhase)
            .put("responseLatencySeconds", observation.responseLatencySeconds)
            .put("behaviorType", observation.behaviorType)
            .put("individualCount", observation.individualCount)
            .put("simultaneousGroupId", observation.simultaneousGroupId)
            .put("windBeaufort", observation.windBeaufort)
            .put("windSpeedMs", observation.windSpeedMs)
            .put("observedAt", iso8601(observation.observedAtMillis))
            .put("createdAt", iso8601(observation.createdAtMillis))

    private fun surveyRoundJson(round: SurveyRoundEntity): JSONObject =
        JSONObject()
            .put("id", round.id)
            .put("year", round.surveyYear)
            .put("roundNumber", round.roundNumber)
            .put("observerName", round.observerName)
            .put("organization", round.organization)
            .put("streetAddress", round.streetAddress)
            .put("postalCode", round.postalCode)
            .put("municipality", round.municipality)
            .put("phone", round.phone)
            .put("email", round.email)
            .put("coObservers", round.coObservers)
            .put("surveyDate", round.surveyDate)
            .put("mapSheetNumber", round.mapSheetNumber)
            .put("areaMunicipality", round.areaMunicipality)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", round.temperatureC)
                    .put("precipitation", round.precipitation)
                    .put("cloudCover", round.cloudCover)
                    .put("moonPhase", round.moonPhase)
                    .put("wind", round.wind)
            )
            .put("stations", JSONArray(round.stationsJson))
            .put("createdAt", iso8601(round.createdAtMillis))
            .put("updatedAt", iso8601(round.updatedAtMillis))

    private fun fieldVisitJson(visit: FieldSurveyVisitEntity): JSONObject =
        JSONObject()
            .put("id", visit.id)
            .put("surveyYear", visit.surveyYear)
            .put("roundNumber", visit.roundNumber)
            .put("utmCode", visit.utmCode)
            .put("surveyDate", visit.surveyDate)
            .put(
                "stationLocation",
                coordinateJson(visit.stationLatitude, visit.stationLongitude)
            )
            .put("startedAt", iso8601(visit.startedAtMillis))
            .put("createdAt", iso8601(visit.createdAtMillis))

    private fun stationVisitJson(visit: StationVisitEntity): JSONObject =
        JSONObject()
            .put("id", visit.id)
            .put("visitId", visit.visitId ?: JSONObject.NULL)
            .put("surveyYear", visit.surveyYear)
            .put("roundNumber", visit.roundNumber)
            .put("utmCode", visit.utmCode)
            .put("quadrant", visit.quadrant)
            .put("surveyDate", visit.surveyDate)
            .put("location", coordinateJson(visit.latitude, visit.longitude))
            .put(
                "startedAt",
                if (visit.startedAtMillis > 0) iso8601(visit.startedAtMillis) else JSONObject.NULL
            )
            .put(
                "endedAt",
                if (visit.endedAtMillis > 0) iso8601(visit.endedAtMillis) else JSONObject.NULL
            )
            .put("playbackDurationSeconds", visit.playbackDurationSeconds)
            .put("outcome", visit.outcome)
            .put(
                "weather",
                JSONObject()
                    .put("temperatureC", visit.temperatureC)
                    .put("precipitation", visit.precipitation)
                    .put("cloudCover", visit.cloudCover)
                    .put("wind", visit.wind)
                    .put("windBeaufort", visit.windBeaufort)
                    .put("windSpeedMs", visit.windSpeedMs)
                    .put("moonPhase", visit.moonPhase)
            )
            .put("notes", visit.notes)
            .put("createdAt", iso8601(visit.createdAtMillis))

    private fun simultaneousLinkJson(link: SimultaneousLinkEntity): JSONObject =
        JSONObject()
            .put("id", link.id)
            .put("simultaneousGroupId", link.simultaneousGroupId)
            .put("visitId", link.visitId ?: JSONObject.NULL)
            .put("fromObservationId", link.fromObservationId)
            .put("toObservationId", link.toObservationId)
            .put("fromLocation", coordinateJson(link.fromLatitude, link.fromLongitude))
            .put("toLocation", coordinateJson(link.toLatitude, link.toLongitude))
            .put("distanceMeters", link.distanceMeters)
            .put(
                "linkStyle",
                link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW }
            )
            .put("createdAt", iso8601(link.createdAtMillis))

    private fun coordinateJson(latitude: Double, longitude: Double): JSONObject =
        JSONObject()
            .put("latitude", latitude)
            .put("longitude", longitude)
            .put("crs", "EPSG:4326")

    private fun iso8601(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(timestamp))
}
