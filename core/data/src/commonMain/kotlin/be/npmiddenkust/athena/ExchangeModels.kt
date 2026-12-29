package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyRoundEntity

enum class ExportScope {
    FULL,
    PARTIAL
}

data class ExchangeFilter(
    val scope: ExportScope = ExportScope.FULL,
    val surveyYear: Int? = null,
    val roundNumbers: Set<Int> = emptySet(),
    val utmCodes: Set<String> = emptySet()
)

data class ExchangePreviewStats(
    val observationCount: Int,
    val stationVisitCount: Int,
    val nullVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCodes: Set<String>
)

data class ExchangeFilterOptions(
    val availableYears: List<Int>,
    val availableRounds: List<Int>,
    val availableUtmCodes: List<String>
)

data class ExchangeSourceSnapshot(
    val profile: UserProfile,
    val rounds: List<SurveyRoundEntity>,
    val fieldVisits: List<FieldSurveyVisitEntity>,
    val stationVisits: List<StationVisitEntity>,
    val observations: List<ObservationEntity>,
    val simultaneousLinks: List<SimultaneousLinkEntity>
)

data class FilteredExchangeDataset(
    val rounds: List<SurveyRoundEntity>,
    val fieldVisits: List<FieldSurveyVisitEntity>,
    val stationVisits: List<StationVisitEntity>,
    val observations: List<ObservationEntity>,
    val simultaneousLinks: List<SimultaneousLinkEntity>,
    val countedUtmCodes: Set<String>,
    val nullVisitCount: Int
)

data class BuiltExchangePackage(
    val fileName: String,
    val jsonContent: String,
    val scope: ExportScope,
    val observationCount: Int,
    val stationVisitCount: Int,
    val nullVisitCount: Int,
    val simultaneousLinkCount: Int,
    val countedUtmCodes: Set<String>,
    val summaryText: String,
    val archiveSavedPath: String? = null
)
