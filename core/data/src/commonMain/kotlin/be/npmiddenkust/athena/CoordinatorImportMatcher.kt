package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.CoordinatorDao
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class CoordinatorMatchResult(
    val existingSubmission: CoordinatorSubmissionEntity?,
    val matchedByIdentity: Boolean,
    val existingStationVisitCount: Int,
    val existingSimultaneousLinkCount: Int,
    val existingCountedUtmCodes: List<String>
)

/**
 * Koppelt binnenkomende inzendingen deterministisch aan bestaande waarnemers
 * op basis van `dataSetId` (exact), e-mailadres of genormaliseerde naam.
 */
@OptIn(ExperimentalUuidApi::class)
object CoordinatorImportMatcher {

    fun findMatchingSubmission(
        existing: List<CoordinatorSubmissionEntity>,
        dataSetId: String,
        observerEmail: String,
        observerName: String
    ): Pair<CoordinatorSubmissionEntity?, Boolean> {
        if (dataSetId.isNotBlank()) {
            val exact = existing.firstOrNull {
                it.dataSetId == dataSetId || it.observerKey == dataSetId
            }
            if (exact != null) {
                return exact to false
            }
        }

        val normalizedEmail = normalizeEmail(observerEmail)
        if (normalizedEmail.isNotEmpty()) {
            val emailMatch = existing.firstOrNull {
                normalizeEmail(it.observerEmail) == normalizedEmail
            }
            if (emailMatch != null) {
                return emailMatch to true
            }
        }

        val normalizedName = normalizeName(observerName)
        if (normalizedName.isNotEmpty() &&
            normalizedName != normalizeName(CoordinatorImportParser.UNKNOWN_OBSERVER_NAME)
        ) {
            val nameMatch = existing.firstOrNull {
                normalizeName(it.observerName) == normalizedName
            }
            if (nameMatch != null) {
                return nameMatch to true
            }
        }

        return null to false
    }

    suspend fun lookupMatch(
        dao: CoordinatorDao,
        dataSetId: String,
        observerEmail: String,
        observerName: String
    ): CoordinatorMatchResult {
        val allExisting = dao.getAllSubmissions()
        val resolved = findMatchingSubmission(
            existing = allExisting,
            dataSetId = dataSetId,
            observerEmail = observerEmail,
            observerName = observerName
        )
        val existingEntity = resolved.first
        val existingStationVisits = if (existingEntity != null) {
            dao.countStationVisitsForObserver(existingEntity.observerKey)
        } else {
            0
        }
        val existingLinks = if (existingEntity != null) {
            dao.countSimultaneousLinksForObserver(existingEntity.observerKey)
        } else {
            0
        }
        return CoordinatorMatchResult(
            existingSubmission = existingEntity,
            matchedByIdentity = resolved.second,
            existingStationVisitCount = existingStationVisits,
            existingSimultaneousLinkCount = existingLinks,
            existingCountedUtmCodes = existingEntity?.let {
                CoordinatorImportParser.parseStringArrayJson(it.countedUtmBlocksJson)
            }.orEmpty()
        )
    }

    suspend fun allocateUniqueObserverKey(
        dao: CoordinatorDao,
        baseKey: String
    ): String {
        val cleanBase = baseKey.ifBlank { "observer:${Uuid.random()}" }
        if (dao.findSubmissionByKey(cleanBase) == null) {
            return cleanBase
        }
        var suffix = 2
        while (true) {
            val candidate = "$cleanBase#$suffix"
            if (dao.findSubmissionByKey(candidate) == null) {
                return candidate
            }
            suffix++
        }
    }

    fun deriveCandidateObserverKey(
        dataSetId: String,
        observerEmail: String,
        observerName: String,
        sourceFileName: String
    ): String {
        if (dataSetId.isNotBlank()) return dataSetId
        val email = normalizeEmail(observerEmail)
        if (email.isNotEmpty()) return "email:$email"
        val name = normalizeName(observerName)
        if (name.isNotEmpty() && name != normalizeName(CoordinatorImportParser.UNKNOWN_OBSERVER_NAME)) {
            return "name:$name"
        }
        val cleanFile = sourceFileName.trim().lowercase().ifBlank { Uuid.random().toString() }
        return "file:$cleanFile"
    }

    private fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")
}
