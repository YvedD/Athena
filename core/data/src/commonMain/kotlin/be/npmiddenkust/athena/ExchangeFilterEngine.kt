package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity

/**
 * Pure KMP filter- en statistiek-engine voor uitwisselingspakketten (volledig of deel-export
 * op jaar, telronde en UTM-hok).
 */
object ExchangeFilterEngine {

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

    fun filterDataset(
        snapshot: ExchangeSourceSnapshot,
        filter: ExchangeFilter
    ): FilteredExchangeDataset {
        val fieldVisitsById = snapshot.fieldVisits.associateBy { it.id }
        val roundsById = snapshot.rounds.associateBy { it.id }

        if (filter.scope == ExportScope.FULL) {
            val obsIds = snapshot.observations.map { it.id }.toSet()
            val links = snapshot.simultaneousLinks.filter {
                it.fromObservationId in obsIds && it.toObservationId in obsIds
            }
            val countedUtms = computeCountedUtmCodes(
                snapshot.observations,
                snapshot.stationVisits,
                fieldVisitsById
            )
            val nullVisitCount = snapshot.stationVisits.count {
                it.outcome != StationVisitEntity.OUTCOME_OBSERVATION
            }
            return FilteredExchangeDataset(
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

        return FilteredExchangeDataset(
            rounds = filteredRounds,
            fieldVisits = filteredFieldVisits,
            stationVisits = filteredStationVisits,
            observations = filteredObservations,
            simultaneousLinks = filteredSimultaneousLinks,
            countedUtmCodes = countedUtms,
            nullVisitCount = nullVisitCount
        )
    }

    fun computeCountedUtmCodes(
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
                .ifBlank {
                    sv.visitId?.let { fieldVisitsById[it]?.utmCode }
                        ?.let(::normalizeUtmDisplayCode).orEmpty()
                }
            if (code.isNotEmpty()) codes += code
        }
        return codes.sorted().toCollection(LinkedHashSet())
    }

    fun normalizeUtmDisplayCode(raw: String): String {
        val cleaned = raw.trim().uppercase().filterNot(Char::isWhitespace)
        if (cleaned.isEmpty()) return ""
        return UtmUtil.parseAssignedBlock(cleaned)?.displayCode ?: cleaned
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
}
